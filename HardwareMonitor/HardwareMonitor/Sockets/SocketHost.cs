using System.Collections.Concurrent;
using System.Net;
using System.Net.Sockets;
using System.Text;
using HardwareMonitor.Monitor;
using Microsoft.Extensions.Logging;

namespace HardwareMonitor.Sockets;

/// <summary>
/// Thread-safe, loopback-only TCP server.
///
/// Protocol (both directions):
///   [int16 command][int32 payloadLength][payload]
///
/// The very first bytes sent by a client are the handshake:
///   "CM01" + [int16 tokenLength] + UTF-8 token
///
/// The previous implementation used BeginReceive/BeginAccept recursively and a
/// single shared 2048-byte buffer. A client disconnect made EndReceive return 0
/// while BeginReceive completed synchronously again, recursing until the process
/// died with a StackOverflowException. It also invoked OnClientData with a buffer
/// that was being overwritten by the next socket operation. This implementation
/// uses one async loop per client, a per-client buffer, and serialized sends.
/// </summary>
public sealed class SocketHost(ILogger logger)
{
    private const int MaxFrameSize = 8 * 1024 * 1024;
    private const int MaxClients = 16;
    private const int HandshakeTimeoutMs = 5000;

    private sealed class ClientState(TcpClient client, NetworkStream stream)
    {
        public TcpClient Client { get; } = client;
        public NetworkStream Stream { get; } = stream;
        public SemaphoreSlim SendLock { get; } = new(1, 1);
    }

    private readonly ConcurrentDictionary<TcpClient, ClientState> _clients = new();
    private TcpListener? _listener;
    private CancellationTokenSource? _cts;
    private Task? _acceptTask;
    private string? _token;

    public Action<short, byte[]>? OnClientData;
    public Action? OnClientConnected;

    public bool HasConnections() => !_clients.IsEmpty;

    public void StartServer(string token)
    {
        _token = token;

        var port = int.TryParse(Environment.GetEnvironmentVariable("CLEANMETER_PORT"), out var configuredPort)
            ? configuredPort
            : 31340;

        var localEndPoint = new IPEndPoint(IPAddress.Loopback, port);
        _listener = new TcpListener(localEndPoint);
        _listener.Start(32);

        _cts = new CancellationTokenSource();
        _acceptTask = Task.Run(() => AcceptLoopAsync(_cts.Token));

        logger.LogInformation("Listening for connections on {LocalEndPoint} (token protected)", localEndPoint);
    }

    private async Task AcceptLoopAsync(CancellationToken stoppingToken)
    {
        while (!stoppingToken.IsCancellationRequested)
        {
            TcpClient client;
            try
            {
                client = await _listener!.AcceptTcpClientAsync(stoppingToken).ConfigureAwait(false);
            }
            catch (OperationCanceledException)
            {
                break;
            }
            catch (ObjectDisposedException)
            {
                break;
            }
            catch (Exception ex)
            {
                logger.LogError(ex, "Error accepting client");
                await Task.Delay(250, stoppingToken).ConfigureAwait(false);
                continue;
            }

            if (_clients.Count >= MaxClients)
            {
                logger.LogWarning("Rejecting client {RemoteEndPoint}: too many connections", client.Client.RemoteEndPoint);
                client.Dispose();
                continue;
            }

            _ = Task.Run(() => HandleClientAsync(client, stoppingToken), stoppingToken);
        }
    }

    private async Task HandleClientAsync(TcpClient client, CancellationToken stoppingToken)
    {
        var remote = client.Client.RemoteEndPoint?.ToString() ?? "unknown";
        NetworkStream? stream = null;
        try
        {
            client.NoDelay = true;
            stream = client.GetStream();

            using var handshakeCts = CancellationTokenSource.CreateLinkedTokenSource(stoppingToken);
            handshakeCts.CancelAfter(HandshakeTimeoutMs);

            if (!await ReadHandshakeAsync(stream, handshakeCts.Token).ConfigureAwait(false))
            {
                logger.LogWarning("Rejected unauthenticated connection from {RemoteEndPoint}", remote);
                return;
            }

            var state = new ClientState(client, stream);
            if (!_clients.TryAdd(client, state))
            {
                return;
            }

            logger.LogInformation("Accepted authenticated connection from {RemoteEndPoint}", remote);
            OnClientConnected?.Invoke();

            var header = new byte[6];
            while (!stoppingToken.IsCancellationRequested)
            {
                await ReadExactlyAsync(stream, header, 0, header.Length, stoppingToken).ConfigureAwait(false);

                var command = BitConverter.ToInt16(header, 0);
                var length = BitConverter.ToInt32(header, 2);

                if (length is < 0 or > MaxFrameSize)
                {
                    logger.LogWarning("Invalid frame length {Length} from {RemoteEndPoint}", length, remote);
                    break;
                }

                var payload = length == 0 ? [] : new byte[length];
                if (length > 0)
                {
                    await ReadExactlyAsync(stream, payload, 0, length, stoppingToken).ConfigureAwait(false);
                }

                logger.LogInformation("Received command from client: {Command}", (MonitorPacketCommand)command);
                OnClientData?.Invoke(command, payload);
            }
        }
        catch (OperationCanceledException)
        {
            // normal shutdown
        }
        catch (EndOfStreamException)
        {
            logger.LogInformation("Connection from {RemoteEndPoint} closed remotely", remote);
        }
        catch (IOException)
        {
            logger.LogInformation("Connection from {RemoteEndPoint} closed", remote);
        }
        catch (Exception ex)
        {
            logger.LogError(ex, "Unexpected error while handling client {RemoteEndPoint}", remote);
        }
        finally
        {
            if (_clients.TryRemove(client, out var state))
            {
                state.SendLock.Dispose();
            }

            try
            {
                stream?.Dispose();
            }
            catch
            {
                // ignore
            }

            client.Dispose();
        }
    }

    private async Task<bool> ReadHandshakeAsync(NetworkStream stream, CancellationToken token)
    {
        var magic = new byte[4];
        await ReadExactlyAsync(stream, magic, 0, magic.Length, token).ConfigureAwait(false);
        if (Encoding.ASCII.GetString(magic) != "CM01")
        {
            return false;
        }

        var lengthBytes = new byte[2];
        await ReadExactlyAsync(stream, lengthBytes, 0, 2, token).ConfigureAwait(false);
        var length = BitConverter.ToInt16(lengthBytes, 0);
        if (length is <= 0 or > 512)
        {
            return false;
        }

        var receivedToken = new byte[length];
        await ReadExactlyAsync(stream, receivedToken, 0, length, token).ConfigureAwait(false);

        var supplied = Encoding.UTF8.GetString(receivedToken);
        return CryptographicEquals(supplied, _token ?? string.Empty);
    }

    private static bool CryptographicEquals(string left, string right)
    {
        if (left.Length != right.Length)
        {
            return false;
        }

        var diff = 0;
        for (var i = 0; i < left.Length; i++)
        {
            diff |= left[i] ^ right[i];
        }

        return diff == 0;
    }

    private static async Task ReadExactlyAsync(NetworkStream stream, byte[] buffer, int offset, int count, CancellationToken token)
    {
        var read = 0;
        while (read < count)
        {
            var n = await stream.ReadAsync(buffer.AsMemory(offset + read, count - read), token).ConfigureAwait(false);
            if (n <= 0)
            {
                throw new EndOfStreamException("The remote side closed the connection");
            }

            read += n;
        }
    }

    public void Broadcast(short command, byte[] payload)
    {
        if (_clients.IsEmpty)
        {
            return;
        }

        var frame = new byte[6 + payload.Length];
        BitConverter.GetBytes(command).CopyTo(frame, 0);
        BitConverter.GetBytes(payload.Length).CopyTo(frame, 2);
        payload.CopyTo(frame, 6);

        foreach (var pair in _clients)
        {
            _ = SendToClientAsync(pair.Value, frame);
        }
    }

    private async Task SendToClientAsync(ClientState state, byte[] frame)
    {
        try
        {
            await state.SendLock.WaitAsync().ConfigureAwait(false);
            try
            {
                await state.Stream.WriteAsync(frame).ConfigureAwait(false);
            }
            finally
            {
                state.SendLock.Release();
            }
        }
        catch (Exception ex)
        {
            logger.LogInformation("Removing disconnected client: {Message}", ex.Message);
            if (_clients.TryRemove(state.Client, out var removed))
            {
                removed.SendLock.Dispose();
                removed.Client.Dispose();
            }
        }
    }

    public void Close()
    {
        logger.LogInformation("Closing all connections");

        try
        {
            _cts?.Cancel();
        }
        catch
        {
            // ignore
        }

        try
        {
            _listener?.Stop();
        }
        catch
        {
            // ignore
        }

        foreach (var pair in _clients)
        {
            if (_clients.TryRemove(pair.Key, out var state))
            {
                try
                {
                    state.Client.Dispose();
                    state.SendLock.Dispose();
                }
                catch
                {
                    // ignore
                }
            }
        }

        try
        {
            _acceptTask?.Wait(TimeSpan.FromSeconds(2));
        }
        catch
        {
            // ignore
        }

        _listener = null;
        _cts?.Dispose();
        _cts = null;
    }
}
