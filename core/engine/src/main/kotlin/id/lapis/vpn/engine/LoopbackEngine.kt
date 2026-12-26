package id.lapis.vpn.engine

import id.lapis.vpn.model.AppSettings
import id.lapis.vpn.model.LogEntry
import id.lapis.vpn.model.LogLevel
import id.lapis.vpn.model.Profile
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.DataInputStream
import java.io.IOException
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.SocketTimeoutException
import kotlin.concurrent.thread

/**
 * Fallback jujur saat AAR Go belum tersedia / gagal dimuat.
 *
 * Membuka SOCKS5 minimal di 127.0.0.1:<port acak>. Handshake no-auth diterima,
 * lalu setiap permintaan CONNECT / UDP ASSOCIATE dijawab dengan balasan gagal
 * (reply code 0x01 general failure) dan socket ditutup. Tidak ada paket yang
 * diteruskan ke mana pun.
 */
class LoopbackEngine : Engine, TrafficMeter {
    private val _running = MutableStateFlow(false)
    override val running: StateFlow<Boolean> = _running.asStateFlow()
    private val _logs = MutableSharedFlow<LogEntry>(extraBufferCapacity = 64)
    override val logs: SharedFlow<LogEntry> = _logs.asSharedFlow()

    @Volatile
    override var socksPort: Int = 0
        private set

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var acceptThread: Thread? = null

    override fun totalBytes(): Long = 0L

    override suspend fun start(profile: Profile, settings: AppSettings): Result<Unit> {
        stopInternal(logStop = false)
        return try {
            val socket = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
            socket.soTimeout = 250
            serverSocket = socket
            socksPort = socket.localPort
            _running.value = true
            emit(LogLevel.WARN, "Engine native belum tersedia · mode loopback")
            emit(LogLevel.INFO, "Tipe koneksi: ${LogRedactor.connectionType(profile)}")
            emit(LogLevel.INFO, "SOCKS5 loopback 127.0.0.1:$socksPort")
            emit(LogLevel.WARN, "Paket tidak diteruskan · CONNECT akan ditolak")
            val t = thread(name = "lapis-loopback-socks", isDaemon = true) { acceptLoop(socket) }
            acceptThread = t
            Result.success(Unit)
        } catch (t: Throwable) {
            stopInternal(logStop = false)
            emit(LogLevel.ERROR, "Gagal membuka SOCKS5 loopback: ${t.message ?: t.javaClass.simpleName}")
            Result.failure(t)
        }
    }

    override suspend fun stop() {
        stopInternal(logStop = _running.value)
    }

    private fun stopInternal(logStop: Boolean) {
        _running.value = false
        val socket = serverSocket
        serverSocket = null
        try {
            socket?.close()
        } catch (_: IOException) {
        }
        val t = acceptThread
        acceptThread = null
        try {
            t?.join(1_000)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
        socksPort = 0
        if (logStop) {
            emit(LogLevel.INFO, "Engine loopback dihentikan")
        }
    }

    private fun acceptLoop(server: ServerSocket) {
        while (!server.isClosed) {
            val client = try {
                server.accept()
            } catch (_: SocketTimeoutException) {
                continue
            } catch (_: SocketException) {
                break
            } catch (_: IOException) {
                break
            }
            try {
                handleClient(client)
            } catch (_: Throwable) {
                // klien menutup lebih awal / data tidak valid
            } finally {
                try {
                    client.close()
                } catch (_: IOException) {
                }
            }
        }
    }

    private fun handleClient(client: Socket) {
        client.soTimeout = 5_000
        val input = DataInputStream(client.getInputStream())
        val output: OutputStream = client.getOutputStream()

        val ver = input.readUnsignedByte()
        val nMethods = input.readUnsignedByte()
        if (ver != SOCKS5_VERSION) {
            return
        }
        val methods = ByteArray(nMethods)
        input.readFully(methods)
        if (methods.none { it.toInt() and 0xFF == 0x00 }) {
            output.write(byteArrayOf(SOCKS5_VERSION.toByte(), 0xFF.toByte()))
            output.flush()
            return
        }
        output.write(byteArrayOf(SOCKS5_VERSION.toByte(), 0x00))
        output.flush()

        val rVer = input.readUnsignedByte()
        val cmd = input.readUnsignedByte()
        input.readUnsignedByte() // RSV
        val atyp = input.readUnsignedByte()
        if (rVer != SOCKS5_VERSION) return
        val host = when (atyp) {
            0x01 -> {
                val raw = ByteArray(4)
                input.readFully(raw)
                InetAddress.getByAddress(raw).hostAddress
            }
            0x03 -> {
                val len = input.readUnsignedByte()
                val raw = ByteArray(len)
                input.readFully(raw)
                String(raw, Charsets.UTF_8)
            }
            0x04 -> {
                val raw = ByteArray(16)
                input.readFully(raw)
                InetAddress.getByAddress(raw).hostAddress
            }
            else -> return
        }
        val port = input.readUnsignedShort()

        val label = when (cmd) {
            0x01 -> "CONNECT"
            0x02 -> "BIND"
            0x03 -> "UDP ASSOCIATE"
            else -> "CMD $cmd"
        }
        emit(LogLevel.WARN, "$label $host:$port ditolak · engine native belum tersedia")

        // Balasan SOCKS5: VER=5, REP=0x01 (general failure), RSV=0, ATYP=1, BND.ADDR=0.0.0.0, BND.PORT=0
        output.write(byteArrayOf(0x05, 0x01, 0x00, 0x01, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00))
        output.flush()
    }

    private fun emit(level: LogLevel, message: String) {
        _logs.tryEmit(LogEntry(System.currentTimeMillis(), level, "engine", LogRedactor.redact(message)))
    }

    private companion object {
        const val SOCKS5_VERSION = 0x05
    }
}
