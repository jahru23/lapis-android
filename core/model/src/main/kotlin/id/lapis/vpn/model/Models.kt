package id.lapis.vpn.model

import kotlinx.coroutines.flow.StateFlow

enum class ProfileType { XRAY, SSH }

enum class SshMode { DIRECT, PAYLOAD, SNI, PROXY }

enum class ProxyType(val label: String, val value: String) {
    HTTP("HTTP", "http"),
    SOCKS5("SOCKS5", "socks5"),
}

enum class XrayProtocol(val label: String) {
    VLESS("VLESS"),
    VMESS("VMess"),
    TROJAN("Trojan"),
}

enum class XrayNetwork(val label: String, val value: String) {
    TCP("TCP", "tcp"),
    WS("WebSocket", "ws"),
    GRPC("gRPC", "grpc"),
    HTTPUPGRADE("HTTPUpgrade", "httpupgrade"),
    XHTTP("XHTTP", "xhttp"),
    H2("HTTP/2", "h2"),
}

enum class XraySecurity(val label: String, val value: String) {
    NONE("None", ""),
    TLS("TLS", "tls"),
    REALITY("Reality", "reality"),
}

enum class LogLevel { INFO, OK, WARN, ERROR }

sealed interface Profile {
    val id: String
    val name: String
    val type: ProfileType
    val latencyMs: Int?
}

data class XrayProfile(
    override val id: String,
    override val name: String,
    val address: String,
    val port: Int,
    val protocol: XrayProtocol = XrayProtocol.VLESS,
    val uuid: String = "",
    val password: String = "",
    val encryption: String = "none",
    val vmessSecurity: String = "auto",
    val flow: String = "",
    val network: XrayNetwork = XrayNetwork.WS,
    val host: String = "",
    val path: String = "",
    val headerType: String = "none",
    val grpcMode: String = "gun",
    val serviceName: String = "",
    val authority: String = "",
    val xhttpMode: String = "auto",
    val security: XraySecurity = XraySecurity.TLS,
    val sni: String = "",
    val fingerprint: String = "chrome",
    val alpn: String = "",
    val allowInsecure: Boolean = false,
    val publicKey: String = "",
    val shortId: String = "",
    val spiderX: String = "",
    val mldsa65Verify: String = "",
    val muxEnabled: Boolean = false,
    val muxMaxInnerConns: Int = 8,
    val muxMaxReuseTimes: Int? = null,
    val muxXudpMaxInnerConns: Int = 8,
    val muxXudpMaxReuseTimes: Int? = null,
    val muxXudpProxyUdp443: String = "reject",
    override val latencyMs: Int? = null,
) : Profile {
    override val type: ProfileType get() = ProfileType.XRAY
}

data class SshProfile(
    override val id: String,
    override val name: String,
    val host: String,
    val port: Int = 443,
    val username: String,
    val password: String,
    val mode: SshMode = SshMode.DIRECT,
    val payload: String = ProfileRules.DEFAULT_PAYLOAD,
    val sni: String = "",
    val verifyCertificate: Boolean = false,
    val proxyType: ProxyType = ProxyType.HTTP,
    val proxy: String = "",
    override val latencyMs: Int? = null,
) : Profile {
    override val type: ProfileType get() = ProfileType.SSH
}

data class AppSettings(
    val proxyType: ProxyType = ProxyType.HTTP,
    val proxyDefault: String = "127.0.0.1:8080",
    val compressionEnabled: Boolean = true,
    val sshBits: Int = 0,
    val autoReconnect: Boolean = true,
    val autoConnect: Boolean = true,
    val killSwitch: Boolean = true,
    val udpgwEnabled: Boolean = false,
    val udpgwHost: String = "127.0.0.1",
    val udpgwPort: Int = 7300,
)

data class SessionStats(
    val durationSec: Long = 0,
    val downBps: Long = 0,
    val upBps: Long = 0,
    val totalBytes: Long = 0,
)

data class LogEntry(
    val timestampMs: Long,
    val level: LogLevel,
    val tag: String,
    val message: String,
)

sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data class Connecting(val profileName: String) : ConnectionState
    data class Connected(
        val profileId: String,
        val profileName: String,
        val modeLabel: String,
        val sinceEpochMs: Long,
    ) : ConnectionState

    data class Disconnecting(val profileName: String) : ConnectionState
    data class Failed(val profileName: String, val message: String) : ConnectionState
}

sealed interface ImportResult {
    data class Success(val profile: XrayProfile) : ImportResult
    data class Failure(val message: String) : ImportResult
}

interface ProfileRepository {
    val profiles: StateFlow<List<Profile>>
    val activeProfile: StateFlow<Profile?>
    suspend fun seedIfEmpty()
    suspend fun get(id: String): Profile?
    suspend fun upsert(profile: Profile)
    suspend fun delete(id: String)
    suspend fun setActive(id: String)
}

interface SettingsRepository {
    val settings: StateFlow<AppSettings>
    suspend fun update(transform: (AppSettings) -> AppSettings)
    suspend fun resetTunnelDefaults()
}

interface LogRepository {
    val entries: StateFlow<List<LogEntry>>
    fun append(level: LogLevel, tag: String, message: String)
    fun clear()
}

interface XrayImporter {
    fun parse(input: String, fallbackName: String = "SG Xray"): ImportResult
}

interface ConnectionManager {
    val state: StateFlow<ConnectionState>
    val stats: StateFlow<SessionStats>
    val needsVpnPermission: StateFlow<Boolean>
    suspend fun connect()
    suspend fun disconnect()
    suspend fun toggle()
    fun onVpnPermissionResult(granted: Boolean)
}

data class LapisDeps(
    val profiles: ProfileRepository,
    val settings: SettingsRepository,
    val logs: LogRepository,
    val connection: ConnectionManager,
    val importer: XrayImporter,
)

object Routes {
    const val BERANDA = "beranda"
    const val SERVER = "server"
    const val IMPOR = "impor"
    const val IMPOR_XRAY = "impor_xray"
    const val TINJAU_XRAY = "tinjau_xray/{profileId}"
    fun tinjauXray(profileId: String) = "tinjau_xray/$profileId"
    const val EDIT_XRAY = "edit_xray/{profileId}/{part}"
    fun editXray(profileId: String, part: String = "dasar") = "edit_xray/$profileId/$part"
    const val IMPOR_SSH = "impor_ssh"
    const val TERHUBUNG = "terhubung"
    const val LOG = "log"
    const val PROFIL = "profil"
    const val PENGATURAN = "pengaturan"
    const val PROXY_OPSI = "proxy_opsi"
    const val UDPGW = "udpgw"

    val rootRoutes = setOf(BERANDA, SERVER, IMPOR, LOG, PROFIL)
}

object XrayOptions {
    val flows = listOf("none", "xtls-rprx-vision", "xtls-rprx-vision-udp443")
    val vmessSecurities = listOf("auto", "aes-128-gcm", "chacha20-poly1305", "none", "zero")
    val fingerprints = listOf("chrome", "firefox", "safari", "ios", "android", "edge", "360", "qq", "random", "randomized")
    val alpns = listOf("none", "h3", "h2", "http/1.1", "h3,h2,http/1.1", "h3,h2", "h2,http/1.1")
    val headerTypes = listOf("none", "http")
    val grpcModes = listOf("gun", "multi")
    val xhttpModes = listOf("auto", "packet-up", "stream-up", "stream-one")
    val muxUdp443 = listOf("reject", "allow", "skip")
}

object ProfileRules {
    const val DEFAULT_PROXY_PORT = 8080
    const val DEFAULT_PAYLOAD =
        "CONNECT [host_port] HTTP/1.1[crlf]\nHost: [host][crlf]\nUser-Agent: [ua][crlf]\nConnection: Keep-Alive[crlf][crlf]"
    const val UDPGW_COMMAND =
        "badvpn-udpgw --listen-addr 127.0.0.1:7300 --max-clients 1000 --max-connections-for-client 100"

    /**
     * Menerima `bug:port` atau bug host saja. Tanpa port valid → tambah `:8080`.
     * Input kosong tetap kosong.
     */
    fun normalizeProxy(input: String): String {
        val s = input.trim()
        if (s.isEmpty()) return ""
        val idx = s.lastIndexOf(':')
        if (idx > 0 && idx == s.indexOf(':') && idx < s.length - 1 && s.substring(idx + 1).all { it.isDigit() }) {
            return s
        }
        return "$s:$DEFAULT_PROXY_PORT"
    }

    fun effectiveProxyHostPort(profile: SshProfile, settings: AppSettings): String {
        val own = normalizeProxy(profile.proxy)
        return own.ifEmpty { normalizeProxy(settings.proxyDefault) }
    }

    fun modeLabel(profile: SshProfile): String = when (profile.mode) {
        SshMode.DIRECT -> "SSH · Direct"
        SshMode.PAYLOAD -> "SSH · Payload"
        SshMode.SNI -> "SSH · SNI"
        SshMode.PROXY -> "SSH · Proxy"
    }

    fun summary(profile: Profile): String = when (profile) {
        is SshProfile -> when (profile.mode) {
            SshMode.DIRECT -> "SSH · Direct"
            SshMode.PAYLOAD -> "SSH · Payload"
            SshMode.SNI -> "SSH · SNI"
            SshMode.PROXY -> "SSH · Proxy · Payload"
        }
        is XrayProfile -> "Xray · ${profile.protocol.label} · ${shortNetwork(profile.network)}/${securityShort(profile.security)}"
    }

    fun transportLabel(profile: XrayProfile): String = profile.network.label

    fun securityLabel(profile: XrayProfile): String = when (profile.security) {
        XraySecurity.NONE -> "None"
        XraySecurity.TLS -> "TLS 1.3"
        XraySecurity.REALITY -> "Reality"
    }

    fun shortNetwork(network: XrayNetwork): String = when (network) {
        XrayNetwork.TCP -> "TCP"
        XrayNetwork.WS -> "WS"
        XrayNetwork.GRPC -> "gRPC"
        XrayNetwork.HTTPUPGRADE -> "HTTPUpgrade"
        XrayNetwork.XHTTP -> "XHTTP"
        XrayNetwork.H2 -> "HTTP/2"
    }

    fun securityShort(security: XraySecurity): String = when (security) {
        XraySecurity.NONE -> "none"
        XraySecurity.TLS -> "TLS"
        XraySecurity.REALITY -> "Reality"
    }

    fun maskUuid(uuid: String): String =
        if (uuid.length <= 9) uuid else uuid.take(4) + "…" + uuid.takeLast(4)
}
