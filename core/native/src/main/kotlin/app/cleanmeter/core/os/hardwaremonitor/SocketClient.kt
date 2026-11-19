package app.cleanmeter.core.os.hardwaremonitor

import app.cleanmeter.core.os.PREFERENCE_PERMISSION_CONSENT
import app.cleanmeter.core.os.PreferencesRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.EOFException
import java.io.InputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder

private const val DEFAULT_PORT = 31340
private const val MAGIC = "CM01"
private const val HEADER_SIZE = 6
private const val MAX_FRAME_SIZE = 8 * 1024 * 1024
private const val CONNECT_TIMEOUT_MS = 3000
private const val RECONNECT_DELAY_MS = 1000L

/**
 * Wire protocol (little endian, both directions):
 *   [int16 command][int32 payloadLength][payload]
 *
 * Before any frame the client sends the handshake:
 *   "CM01" + [int16 tokenLength] + UTF-8 token
 *
 * The original implementation treated the command and payload as two separate
 * unauthenticated messages, used a shared socket without write serialization,
 * and reconnected in a busy loop. This version uses an explicit handshake,
 * serializes writes, validates every length and reconnects with a delay.
 */
sealed class Packet {
    abstract val command: Command
    abstract fun payload(): ByteArray

    data class Data(val data: ByteArray) : Packet() {
        override val command: Command = Command.Data
        override fun payload(): ByteArray = data
    }

    data class PresentMonApps(val data: ByteArray) : Packet() {
        override val command: Command = Command.PresentMonApps
        override fun payload(): ByteArray = data
    }

    data class SelectPresentMonApp(val name: String) : Packet() {
        override val command: Command = Command.SelectPresentMonApp
        override fun payload(): ByteArray {
            val nameBytes = name.toByteArray(Charsets.UTF_8)
            return ByteBuffer.allocate(2 + nameBytes.size)
                .order(ByteOrder.LITTLE_ENDIAN)
                .putShort(nameBytes.size.toShort())
                .put(nameBytes)
                .array()
        }
    }

    data class SelectPollingRate(val interval: Short) : Packet() {
        override val command: Command = Command.SelectPollingRate
        override fun payload(): ByteArray = ByteBuffer.allocate(2)
            .order(ByteOrder.LITTLE_ENDIAN)
            .putShort(interval)
            .array()
    }
}

object SocketClient {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sendLock = Any()
    private val packetChannel = Channel<Packet>(Channel.CONFLATED)
    private val _connectionState = MutableStateFlow(false)

    @Volatile
    private var socket: Socket? = null

    @Volatile
    private var pollingRate: Long = 500L

    private var connectionJob: Job? = null

    val packetFlow: Flow<Packet> = packetChannel.receiveAsFlow()
    val connectionState: StateFlow<Boolean> = _connectionState.asStateFlow()

    init {
        if (PreferencesRepository.getPreferenceBoolean(PREFERENCE_PERMISSION_CONSENT, false)) {
            start()
        }
    }

    @Synchronized
    fun start() {
        if (connectionJob?.isActive == true) return
        connectionJob = scope.launch { connectionLoop() }
    }

    @Synchronized
    fun stop() {
        connectionJob?.cancel()
        connectionJob = null
        closeSocket()
    }

    fun setPollingRate(pollingRate: Long) {
        this.pollingRate = pollingRate.coerceAtLeast(33L)
    }

    fun sendPacket(packet: Packet) {
        val current = socket ?: return
        val payload = packet.payload()
        if (payload.size > MAX_FRAME_SIZE) return

        val frame = ByteBuffer.allocate(HEADER_SIZE + payload.size)
            .order(ByteOrder.LITTLE_ENDIAN)
            .putShort(packet.command.value)
            .putInt(payload.size)
            .put(payload)
            .array()

        synchronized(sendLock) {
            try {
                current.getOutputStream().apply {
                    write(frame)
                    flush()
                }
            } catch (_: Exception) {
                closeSocket()
            }
        }
    }

    private suspend fun connectionLoop() {
        while (scope.isActive) {
            var candidate: Socket? = null
            try {
                candidate = Socket().apply {
                    tcpNoDelay = true
                    connect(
                        InetSocketAddress(InetAddress.getLoopbackAddress(), port()),
                        CONNECT_TIMEOUT_MS
                    )
                }

                performHandshake(candidate)
                socket = candidate
                _connectionState.value = true

                // Ask for the current present-mon app list as soon as we are in.
                sendPacket(Packet.SelectPollingRate(pollingRate.toShort()))
                sendRefreshRequest()

                readFrames(candidate)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // The monitor is starting, restarting, or was stopped. Retry.
            } finally {
                _connectionState.value = false
                socket = null
                runCatching { candidate?.close() }
            }

            delay(RECONNECT_DELAY_MS)
        }
    }

    private fun port(): Int =
        System.getenv("CLEANMETER_PORT")?.toIntOrNull() ?: DEFAULT_PORT

    private fun performHandshake(target: Socket) {
        val token = IpcToken.ensure().toByteArray(Charsets.UTF_8)
        require(token.size in 1..512) { "Invalid IPC token length" }

        val tokenLength = ByteBuffer.allocate(2)
            .order(ByteOrder.LITTLE_ENDIAN)
            .putShort(token.size.toShort())
            .array()

        target.getOutputStream().apply {
            write(MAGIC.toByteArray(Charsets.US_ASCII))
            write(tokenLength)
            write(token)
            flush()
        }
    }

    private fun sendRefreshRequest() {
        val frame = ByteBuffer.allocate(HEADER_SIZE)
            .order(ByteOrder.LITTLE_ENDIAN)
            .putShort(Command.RefreshPresentMonApps.value)
            .putInt(0)
            .array()
        runCatching {
            socket?.getOutputStream()?.apply {
                write(frame)
                flush()
            }
        }
    }

    private fun readFrames(target: Socket) {
        val input = target.getInputStream()
        val header = ByteArray(HEADER_SIZE)

        while (!target.isClosed) {
            readFully(input, header)

            val buffer = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
            val command = Command.fromValue(buffer.short) ?: continue
            val length = buffer.int

            if (length < 0 || length > MAX_FRAME_SIZE) {
                throw IllegalStateException("Invalid frame length: $length")
            }

            val payload = ByteArray(length)
            if (length > 0) {
                readFully(input, payload)
            }

            when (command) {
                Command.Data -> packetChannel.trySend(Packet.Data(payload))
                Command.PresentMonApps -> packetChannel.trySend(Packet.PresentMonApps(payload))
                Command.RefreshPresentMonApps,
                Command.SelectPresentMonApp,
                Command.SelectPollingRate -> Unit
            }
        }
    }

    private fun readFully(input: InputStream, buffer: ByteArray) {
        var offset = 0
        while (offset < buffer.size) {
            val read = input.read(buffer, offset, buffer.size - offset)
            if (read < 0) throw EOFException("Hardware monitor closed the connection")
            offset += read
        }
    }

    private fun closeSocket() {
        val current = socket
        socket = null
        runCatching { current?.close() }
    }
}
