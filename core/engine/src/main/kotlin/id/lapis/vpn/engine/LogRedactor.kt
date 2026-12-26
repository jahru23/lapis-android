package id.lapis.vpn.engine

import id.lapis.vpn.model.Profile
import id.lapis.vpn.model.SshMode
import id.lapis.vpn.model.SshProfile
import id.lapis.vpn.model.XrayProfile
import id.lapis.vpn.model.XraySecurity

/**
 * Redaksi log: password SSH, UUID, isi payload, dan nilai rahasia lain tidak boleh
 * pernah masuk ke LogRepository. Semua log dari engine maupun VpnController lewat sini.
 */
object LogRedactor {
    private val UUID_RE = Regex(
        "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}",
    )
    private val SECRET_KV_RE = Regex(
        "(?i)\\b(password|passwd|pass|uuid|token|secret|authorization)\\b\\s*[=:]\\s*\\S+",
    )
    private val LINK_RE = Regex("(?i)\\b(vless|vmess|trojan)://\\S+")
    private val AUTH_HEADER_RE = Regex("(?i)(proxy-authorization|authorization)\\s*:\\s*[^\\r\\n]+")

    fun connectionType(profile: Profile): String = when (profile) {
        is SshProfile -> when (profile.mode) {
            SshMode.DIRECT -> "SSH Direct"
            SshMode.PAYLOAD -> "SSH Payload"
            SshMode.SNI -> "SSH SNI"
            SshMode.PROXY -> "SSH Proxy"
        }
        is XrayProfile -> "Xray ${profile.protocol.label} · ${profile.network.label}/${profile.security.label}"
    }

    fun secretsOf(profile: Profile?): List<String> {
        if (profile == null) return emptyList()
        val out = mutableListOf<String>()
        when (profile) {
            is SshProfile -> {
                out += profile.password
                out += profile.payload
                profile.payload.lineSequence().forEach { out += it }
            }
            is XrayProfile -> {
                out += profile.uuid
                out += profile.password
            }
        }
        return out.filter { it.isNotBlank() && it.length >= 3 }.distinct().sortedByDescending { it.length }
    }

    fun redact(message: String, profile: Profile? = null, extraSecrets: List<String> = emptyList()): String {
        var out = message
        val secrets = (secretsOf(profile) + extraSecrets.filter { it.isNotBlank() && it.length >= 3 })
            .distinct()
            .sortedByDescending { it.length }
        for (secret in secrets) {
            out = out.replace(secret, "***")
        }
        out = LINK_RE.replace(out) { m -> "${m.groupValues[1].lowercase()}://***" }
        out = AUTH_HEADER_RE.replace(out) { m -> "${m.groupValues[1]}: ***" }
        out = UUID_RE.replace(out, "***")
        out = SECRET_KV_RE.replace(out) { m -> "${m.groupValues[1]}=***" }
        return out
    }

    /** Ringkasan metadata profil yang aman untuk log (tanpa password/UUID/payload). */
    fun describeProfile(profile: Profile): List<String> = buildList {
        add("Tipe koneksi: ${connectionType(profile)}")
        when (profile) {
            is SshProfile -> {
                add("SSH ${profile.host}:${profile.port}")
                when (profile.mode) {
                    SshMode.SNI -> if (profile.sni.isNotBlank()) add("SNI ${profile.sni}")
                    SshMode.PAYLOAD -> add("Payload HTTP aktif")
                    SshMode.DIRECT, SshMode.PROXY -> Unit
                }
            }
            is XrayProfile -> {
                add("Server ${profile.address}:${profile.port}")
                val tls = if (profile.security == XraySecurity.NONE) "tanpa TLS" else profile.security.label
                add("Transport ${profile.network.label} · $tls")
            }
        }
    }
}
