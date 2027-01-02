package id.lapis.vpn.vpn

import android.content.Context
import hev.htproxy.TProxyService
import java.io.File

/** Byte kumulatif dari TUN: tx = perangkat → tunnel (upload), rx = tunnel → perangkat (download). */
data class TrafficSnapshot(val txBytes: Long, val rxBytes: Long)

/** Abstraksi TUN→SOCKS5 agar service tidak terikat langsung pada native library. */
interface Tun2Socks {
    val name: String
    fun start(tunFd: Int, socksPort: Int): Boolean
    fun stop()
    /** Statistik kumulatif dari hev-socks5-tunnel; null bila tidak tersedia. */
    fun stats(): TrafficSnapshot? = null
}

/**
 * Implementasi hev-socks5-tunnel via JNI (libhev-socks5-tunnel.so).
 * Konfigurasi YAML ditulis ke cacheDir dan dibaca hev dari path tersebut.
 */
class HevTun2Socks(private val context: Context) : Tun2Socks {
    override val name: String = "hev-socks5-tunnel"

    @Volatile
    private var configFile: File? = null

    override fun start(tunFd: Int, socksPort: Int): Boolean {
        return try {
            if (TProxyService.TProxyIsRunning()) {
                TProxyService.TProxyStopService()
            }
            val config = """
                tunnel:
                  name: tun0
                  mtu: 8500
                  multi-queue: false
                  ipv4: 10.10.0.2
                  ipv6: 'fd00::2'
                socks5:
                  port: $socksPort
                  address: 127.0.0.1
                  udp: 'udp'
                  pipeline: false
                misc:
                  log-level: warn
            """.trimIndent() + "\n"
            val file = File(context.cacheDir, "hev-socks5-tunnel.yml")
            file.writeText(config)
            configFile = file
            TProxyService.TProxyStartService(file.absolutePath, tunFd)
        } catch (_: Throwable) {
            false
        }
    }

    override fun stats(): TrafficSnapshot? = try {
        if (!TProxyService.TProxyIsRunning()) {
            null
        } else {
            // TProxyGetStats() → [tx_packets, tx_bytes, rx_packets, rx_bytes]
            val s = TProxyService.TProxyGetStats()
            if (s != null && s.size >= 4) TrafficSnapshot(txBytes = s[1].coerceAtLeast(0L), rxBytes = s[3].coerceAtLeast(0L)) else null
        }
    } catch (_: Throwable) {
        null
    }

    override fun stop() {
        try {
            if (TProxyService.TProxyIsRunning()) {
                TProxyService.TProxyStopService()
            }
        } catch (_: Throwable) {
        }
        try {
            configFile?.delete()
        } catch (_: Throwable) {
        }
        configFile = null
    }

    companion object {
        fun isAvailable(): Boolean = try {
            Class.forName("hev.htproxy.TProxyService")
            TProxyService.TProxyIsRunning()
            true
        } catch (_: Throwable) {
            false
        }
    }
}

/** Fallback jujur bila native library hev tidak bisa dimuat: TUN berdiri tetapi paket tidak diteruskan. */
class NoopTun2Socks : Tun2Socks {
    override val name: String = "noop"

    @Volatile
    var started: Boolean = false
        private set

    override fun start(tunFd: Int, socksPort: Int): Boolean {
        started = true
        return false
    }

    override fun stop() {
        started = false
    }
}

object Tun2SocksProvider {
    fun create(context: Context): Tun2Socks =
        if (HevTun2Socks.isAvailable()) HevTun2Socks(context) else NoopTun2Socks()
}
