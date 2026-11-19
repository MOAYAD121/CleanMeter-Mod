#pragma warning disable CS8601 // Possible null

using System.Globalization;
using System.Security.Cryptography;
using System.Text;
using HardwareMonitor.PresentMon;
using HardwareMonitor.SharedMemory;
using HardwareMonitor.Sockets;
using LibreHardwareMonitor.Hardware;
using Microsoft.Extensions.Hosting;
using Microsoft.Extensions.Logging;

namespace HardwareMonitor.Monitor;

public class MonitorPoller(
    IHostApplicationLifetime hostApplicationLifetime,
    ILogger<MonitorPoller> logger
) : BackgroundService
{
    private readonly Computer _computer = new()
    {
        IsCpuEnabled = true,
        IsGpuEnabled = true,
        IsMemoryEnabled = true,
        IsMotherboardEnabled = true,
        IsControllerEnabled = true,
        IsNetworkEnabled = true,
        IsPsuEnabled = true,
        IsBatteryEnabled = true,
        IsStorageEnabled = true,
    };

    private readonly SocketHost _socketHost = new(logger);
    private readonly PresentMonPoller _presentMonPoller = new(logger);

    private volatile int _pollingRate = 500;
    private const int MinimalPollingRate = 33;

    protected override async Task ExecuteAsync(CancellationToken stoppingToken)
    {
        logger.LogInformation("Starting monitor (LibreHardwareMonitor 0.9.7 / PawnIO)");

        try
        {
            _computer.Open();
            _computer.Accept(new UpdateVisitor());
        }
        catch (Exception ex)
        {
            logger.LogError(ex, "Could not initialise hardware sensors. Temperature sensors may be unavailable.");
        }

        var token = Environment.GetEnvironmentVariable("CLEANMETER_TOKEN");
        if (string.IsNullOrWhiteSpace(token))
        {
            var tokenFile = Environment.GetEnvironmentVariable("CLEANMETER_TOKEN_FILE");
            if (string.IsNullOrWhiteSpace(tokenFile))
            {
                tokenFile = Path.Combine(
                    Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
                    "CleanMeterFork", "ipc.token");
            }

            try
            {
                if (File.Exists(tokenFile))
                {
                    token = File.ReadAllText(tokenFile).Trim();
                }
            }
            catch (Exception ex)
            {
                logger.LogWarning(ex, "Could not read the IPC token file at {TokenFile}", tokenFile);
            }
        }

        if (string.IsNullOrWhiteSpace(token))
        {
            token = Convert.ToHexString(RandomNumberGenerator.GetBytes(24));
            logger.LogWarning("No IPC token was provided. Generated an ephemeral token for this run.");
            logger.LogInformation("Ephemeral token: {Token}", token);
        }

        // Start PresentMon without blocking the socket server. The original
        // awaited the poller, so a missing/blocked PresentMon kept the whole
        // monitor offline.
        _ = _presentMonPoller.StartAsync(stoppingToken);
        _presentMonPoller.OnUpdateApps += SendPresentMonAppsToClients;

        _socketHost.StartServer(token);
        _socketHost.OnClientData += OnClientData;
        _socketHost.OnClientConnected += OnClientConnected;

        var sharedMemoryData = QueryHardwareData();
        var accumulator = 0;

        while (!stoppingToken.IsCancellationRequested)
        {
            try
            {
                if (!_socketHost.HasConnections())
                {
                    await Task.Delay(250, stoppingToken);
                    continue;
                }

                foreach (var hardware in sharedMemoryData.Hardwares)
                {
                    try
                    {
                        hardware.Update();
                    }
                    catch (Exception ex)
                    {
                        hardware.StopUpdates();
                        logger.LogError(ex, "Stopping updates of {HardwareName} - {HardwareIdentifier}", hardware.Name, hardware.Identifier);
                    }
                }

                var payload = BuildDataPayload(sharedMemoryData);
                _socketHost.Broadcast((short)MonitorPacketCommand.Data, payload);

                // The original forced a full GC.Collect() roughly every second,
                // which caused visible CPU spikes at 33ms polling. Removed.
                accumulator += _pollingRate;
                if (accumulator >= 60_000)
                {
                    accumulator = 0;
                }

                await Task.Delay(_pollingRate, stoppingToken);
            }
            catch (OperationCanceledException)
            {
                break;
            }
            catch (Exception ex)
            {
                logger.LogError(ex, "Unexpected error in monitor poll loop");
                await Task.Delay(1000, stoppingToken);
            }
        }

        Stop();
        hostApplicationLifetime.StopApplication();
    }

    private static byte[] BuildDataPayload(SharedMemoryData sharedMemoryData)
    {
        using var memoryStream = new MemoryStream(64 * 1024);
        using var writer = new BinaryWriter(memoryStream, Encoding.UTF8, leaveOpen: true);

        writer.Write(sharedMemoryData.Hardwares.Count);
        writer.Write(sharedMemoryData.Sensors.Count);

        foreach (var hardware in sharedMemoryData.Hardwares)
        {
            var name = Encoding.UTF8.GetBytes(hardware.Name);
            var identifier = Encoding.UTF8.GetBytes(hardware.Identifier);
            writer.Write((short)name.Length);
            writer.Write((short)identifier.Length);
            writer.Write(name);
            writer.Write(identifier);
            writer.Write((int)hardware.HardwareType);
        }

        foreach (var sensor in sharedMemoryData.Sensors)
        {
            var value = sensor.HardwareSensor.Value ?? 0f;
            if (float.IsNaN(value) || float.IsInfinity(value))
            {
                value = 0f;
            }

            sensor.Value = value;

            var name = Encoding.UTF8.GetBytes(sensor.Name);
            var identifier = Encoding.UTF8.GetBytes(sensor.Identifier);
            var hardwareIdentifier = Encoding.UTF8.GetBytes(sensor.HardwareIdentifier);

            writer.Write((short)name.Length);
            writer.Write((short)identifier.Length);
            writer.Write((short)hardwareIdentifier.Length);
            writer.Write(name);
            writer.Write(identifier);
            writer.Write(hardwareIdentifier);
            writer.Write((int)sensor.SensorType);
            writer.Write(value);
        }

        writer.Flush();
        return memoryStream.ToArray();
    }

    private void OnClientConnected()
    {
        SendPresentMonAppsToClients();
    }

    private void OnClientData(short commandValue, byte[] data)
    {
        var cmd = (MonitorPacketCommand)commandValue;
        logger.LogInformation("Received command from client: {Command}", cmd);
        switch (cmd)
        {
            case MonitorPacketCommand.RefreshPresentMonApps:
                SendPresentMonAppsToClients();
                break;
            case MonitorPacketCommand.SelectPresentMonApp:
                SelectPresentMonApp(data);
                break;
            case MonitorPacketCommand.SelectPollingRate:
                SelectPollingRate(data);
                break;
            case MonitorPacketCommand.Data:
            case MonitorPacketCommand.PresentMonApps:
                break;
            default:
                logger.LogWarning("Ignoring unknown command {Command}", commandValue);
                break;
        }
    }

    private void SelectPollingRate(byte[] data)
    {
        if (data.Length < 2)
        {
            logger.LogWarning("Ignoring malformed SelectPollingRate command");
            return;
        }

        var pollingRate = BitConverter.ToInt16(data, 0);
        _pollingRate = Math.Max((int)pollingRate, MinimalPollingRate);
        logger.LogInformation("Selected polling rate of {PollingRate}", _pollingRate);
    }

    private void SelectPresentMonApp(byte[] data)
    {
        if (data.Length < 2)
        {
            logger.LogWarning("Ignoring malformed SelectPresentMonApp command");
            return;
        }

        var size = BitConverter.ToInt16(data, 0);
        if (size < 0 || size > data.Length - 2)
        {
            logger.LogWarning("Ignoring malformed SelectPresentMonApp name length {Size}", size);
            return;
        }

        var appName = Encoding.UTF8.GetString(data, 2, size);
        _presentMonPoller.SetSelectedApp(appName);
    }

    private void SendPresentMonAppsToClients()
    {
        try
        {
            using var memoryStream = new MemoryStream();
            using var writer = new BinaryWriter(memoryStream, Encoding.UTF8, leaveOpen: true);

            var apps = _presentMonPoller.CurrentApps.ToArray();
            writer.Write((short)apps.Length);
            foreach (var app in apps)
            {
                writer.Write(GetBytes(app, SharedMemoryConsts.NameSize));
            }

            writer.Flush();

            if (_socketHost.HasConnections())
            {
                _socketHost.Broadcast((short)MonitorPacketCommand.PresentMonApps, memoryStream.ToArray());
            }
            else
            {
                logger.LogInformation("No clients to send");
            }
        }
        catch (Exception ex)
        {
            logger.LogError(ex, "Could not send PresentMon app list");
        }
    }

    private SharedMemoryData QueryHardwareData()
    {
        var hardwareList = new List<SharedMemoryHardware>();
        var sensorList = new List<SharedMemorySensor>();
        var sharedMemoryData = new SharedMemoryData();

        foreach (var hardware in _computer.Hardware)
        {
            hardwareList.Add(MapHardware(hardware));
            foreach (var subHardware in hardware.SubHardware)
            {
                hardwareList.Add(MapHardware(subHardware));
            }
        }

        foreach (var hardware in _computer.Hardware)
        {
            foreach (var sensor in hardware.Sensors)
            {
                sensor.ValuesTimeWindow = TimeSpan.Zero;
                sensorList.Add(MapSensor(sensor));
            }

            foreach (var subHardware in hardware.SubHardware)
            {
                foreach (var sensor in subHardware.Sensors)
                {
                    sensor.ValuesTimeWindow = TimeSpan.Zero;
                    sensorList.Add(MapSensor(sensor));
                }
            }
        }

        sensorList.Add(MapSensor(_presentMonPoller.Displayed));
        sensorList.Add(MapSensor(_presentMonPoller.Presented));
        sensorList.Add(MapSensor(_presentMonPoller.Frametime));
        sensorList.Add(MapSensor(_presentMonPoller.Fps));

        sharedMemoryData.Sensors = sensorList;
        sharedMemoryData.Hardwares = hardwareList;

        return sharedMemoryData;
    }

    private void Stop()
    {
        try
        {
            _computer.Close();
        }
        catch (Exception ex)
        {
            logger.LogWarning(ex, "Error closing hardware monitor");
        }

        _presentMonPoller.Stop();
        _socketHost.Close();
        _socketHost.OnClientData -= OnClientData;
    }

    private static SharedMemoryHardware MapHardware(IHardware hardware) => new()
    {
        // Names are display text and are transported as length-prefixed UTF-8,
        // so they must be kept exactly as LibreHardwareMonitor reports them.
        // The old code ran them through RemoveSpecialCharacters, which turned
        // "Core (Tctl/Tdie)" into "Core _Tctl_Tdie_" and made every lookup of
        // the real sensor name fail (CPU temperature showed "—").
        Name = hardware.Name,
        Identifier = hardware.Identifier.ToString(),
        HardwareType = hardware.HardwareType,
        Hardware = hardware
    };

    private static SharedMemorySensor MapSensor(ISensor sensor) => new()
    {
        Name = sensor.Name,
        Identifier = sensor.Identifier.ToString(),
        SensorType = sensor.SensorType,
        Value = float.IsNaN(sensor.Value ?? 0f) ? 0f : (sensor.Value ?? 0f),
        HardwareIdentifier = sensor.Hardware.Identifier.ToString(),
        HardwareSensor = sensor
    };

    private static byte[] GetBytes(string str, int length)
    {
        var bytes = Encoding.UTF8.GetBytes(str.Length > length ? str[..length] : str);
        var result = new byte[length];
        Array.Copy(bytes, result, Math.Min(bytes.Length, length));
        return result;
    }
}
