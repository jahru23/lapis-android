package id.lapis.vpn.feature.session

import id.lapis.vpn.model.ConnectionState
import id.lapis.vpn.model.LogEntry
import id.lapis.vpn.model.LogLevel
import id.lapis.vpn.model.ProfileRules
import id.lapis.vpn.model.ProxyType
import id.lapis.vpn.model.SshMode
import id.lapis.vpn.model.SshProfile
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Label Indonesia untuk mode SSH. */
val SshMode.label: String
    get() = when (this) {
        SshMode.DIRECT -> "Direct"
        SshMode.PAYLOAD -> "Payload"
        SshMode.SNI -> "SNI"
        SshMode.PROXY -> "Proxy"
    }

fun sshModeFromLabel(label: String): SshMode =
    SshMode.entries.firstOrNull { it.label == label } ?: SshMode.DIRECT

/** Semua nilai form Impor SSH. */
data class SshFormInput(
    val name: String = "",
    val host: String = "",
    val portText: String = "443",
    val username: String = "",
    val password: String = "",
    val mode: SshMode = SshMode.PROXY,
    val payload: String = "",
    val sni: String = "",
    val verifyCertificate: Boolean = false,
    val proxyType: ProxyType = ProxyType.HTTP,
    val proxy: String = "",
)

data class SshValidationResult(
    val nameError: String? = null,
    val hostError: String? = null,
    val portError: String? = null,
    val usernameError: String? = null,
    val passwordError: String? = null,
    val sniError: String? = null,
    val proxyError: String? = null,
) {
    val isValid: Boolean
        get() = listOf(nameError, hostError, portError, usernameError, passwordError, sniError, proxyError)
            .all { it == null }
}

fun validateSshForm(input: SshFormInput): SshValidationResult {
    val port = input.portText.trim().toIntOrNull()
    val portValid = port != null && port in 1..65535
    val proxyTrim = input.proxy.trim()
    val proxyError = when {
        input.mode != SshMode.PROXY -> null
        proxyTrim.isEmpty() -> "Proxy / Bug host wajib diisi"
        parseProxyOrNull(proxyTrim) == null -> "Proxy / Bug host tidak valid"
        else -> null
    }
    return SshValidationResult(
        nameError = if (input.name.isBlank()) "Nama profil wajib diisi" else null,
        hostError = if (input.host.isBlank()) "Host atau IP wajib diisi" else null,
        portError = if (!portValid) "Port harus 1–65535" else null,
        usernameError = if (input.username.isBlank()) "Username wajib diisi" else null,
        passwordError = if (input.password.isEmpty()) "Password wajib diisi" else null,
        sniError = if (input.mode == SshMode.SNI && input.sni.isBlank()) "SNI / Bug host wajib diisi" else null,
        proxyError = proxyError,
    )
}

/**
 * Bangun [SshProfile] dari form yang sudah tervalidasi.
 * Payload kosong pada mode Payload/Proxy memakai [ProfileRules.DEFAULT_PAYLOAD].
 * Proxy dinormalisasi lewat [ProfileRules.normalizeProxy] (bug host → :8080).
 */
fun buildSshProfile(input: SshFormInput, id: String, latencyMs: Int? = null): SshProfile {
    val port = input.portText.trim().toIntOrNull()?.coerceIn(1, 65535) ?: 443
    val payload = when (input.mode) {
        SshMode.PAYLOAD, SshMode.PROXY -> input.payload.ifBlank { ProfileRules.DEFAULT_PAYLOAD }
        SshMode.DIRECT, SshMode.SNI -> ProfileRules.DEFAULT_PAYLOAD
    }
    val sni = when (input.mode) {
        SshMode.SNI, SshMode.PROXY, SshMode.PAYLOAD -> input.sni.trim()
        SshMode.DIRECT -> ""
    }
    val proxy = if (input.mode == SshMode.PROXY) ProfileRules.normalizeProxy(input.proxy) else ""
    return SshProfile(
        id = id,
        name = input.name.trim(),
        host = input.host.trim(),
        port = port,
        username = input.username.trim(),
        password = input.password,
        mode = input.mode,
        payload = payload,
        sni = sni,
        verifyCertificate = input.mode == SshMode.SNI && input.verifyCertificate,
        proxyType = input.proxyType,
        proxy = proxy,
        latencyMs = latencyMs,
    )
}

/**
 * Normalisasi + validasi proxy default/pengaturan.
 * Kosong atau tidak valid → null (jangan disimpan).
 */
fun parseProxyOrNull(input: String): String? {
    val normalized = ProfileRules.normalizeProxy(input)
    if (normalized.isEmpty()) return null
    val idx = normalized.lastIndexOf(':')
    if (idx <= 0 || idx >= normalized.length - 1) return null
    val host = normalized.substring(0, idx).trim()
    val portText = normalized.substring(idx + 1)
    if (host.isEmpty() || host.contains(':') || host.any { it.isWhitespace() }) return null
    if (!portText.all { it.isDigit() }) return null
    val port = portText.toIntOrNull() ?: return null
    if (port !in 1..65535) return null
    return "$host:$port"
}

/** Host UDPGW valid bila non-kosong setelah trim. */
fun validUdpgwHost(input: String): String? = input.trim().ifEmpty { null }

/** Port UDPGW valid bila 1..65535. */
fun validUdpgwPort(input: String): Int? = input.trim().toIntOrNull()?.takeIf { it in 1..65535 }

fun formatDuration(durationSec: Long): String {
    val total = durationSec.coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
}

/** Laju bps → "12,3 Mbps" / "0,0 Mbps". */
fun formatMbps(bps: Long): String {
    val mbps = bps.coerceAtLeast(0) / 1_000_000.0
    return String.format(Locale.US, "%.1f", mbps).replace('.', ',') + " Mbps"
}

private val fullTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss.SSS", Locale.US)
private val shortTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.US)

fun formatLogTimestamp(timestampMs: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    fullTimeFormatter.format(Instant.ofEpochMilli(timestampMs).atZone(zone))

fun formatShortTimestamp(timestampMs: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    shortTimeFormatter.format(Instant.ofEpochMilli(timestampMs).atZone(zone))

fun formatLogLine(entry: LogEntry, zone: ZoneId = ZoneId.systemDefault()): String =
    "${formatLogTimestamp(entry.timestampMs, zone)} ${entry.level.name} ${entry.tag} ${entry.message}"

fun formatLogsForCopy(entries: List<LogEntry>, zone: ZoneId = ZoneId.systemDefault()): String =
    entries.joinToString("\n") { formatLogLine(it, zone) }

fun isUdpgwWarning(entry: LogEntry): Boolean =
    entry.level == LogLevel.WARN && entry.message.contains("UDPGW", ignoreCase = true)

fun lastLogEntries(entries: List<LogEntry>, count: Int = 4): List<LogEntry> =
    entries.takeLast(count.coerceAtLeast(0))

fun stateStatusLabel(state: ConnectionState): String = when (state) {
    is ConnectionState.Connected -> "Tunnel aktif"
    is ConnectionState.Connecting -> "Menghubungkan…"
    is ConnectionState.Disconnecting -> "Memutuskan…"
    is ConnectionState.Failed -> "Gagal terhubung"
    ConnectionState.Disconnected -> "Belum terhubung"
}

fun udpgwStatusSubtitle(enabled: Boolean, host: String, port: Int): String =
    "${if (enabled) "Aktif" else "Nonaktif"} · $host:$port"
