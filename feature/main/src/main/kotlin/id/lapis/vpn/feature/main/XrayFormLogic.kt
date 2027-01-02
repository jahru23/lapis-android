package id.lapis.vpn.feature.main

import id.lapis.vpn.model.ConnectionState
import id.lapis.vpn.model.ImportResult
import id.lapis.vpn.model.Profile
import id.lapis.vpn.model.ProfileRules
import id.lapis.vpn.model.SshProfile
import id.lapis.vpn.model.XrayImporter
import id.lapis.vpn.model.XrayNetwork
import id.lapis.vpn.model.XrayOptions
import id.lapis.vpn.model.XrayProfile
import id.lapis.vpn.model.XrayProtocol
import id.lapis.vpn.model.XraySecurity

/**
 * Semua logika murni layar 01–07 (tanpa Android/Compose) supaya bisa diuji di JVM.
 */
object XrayFormLogic {
    const val PART_DASAR = "dasar"
    const val PART_KEAMANAN = "keamanan"
    const val DEFAULT_NEW_NAME = "SG Xray"
    const val NEW_ID_PREFIX = "xray-"

    // ---- Visibilitas field berdasarkan protokol ----
    fun showEncryption(protocol: XrayProtocol): Boolean = protocol == XrayProtocol.VLESS
    fun showUuid(protocol: XrayProtocol): Boolean = protocol == XrayProtocol.VLESS || protocol == XrayProtocol.VMESS
    fun showPassword(protocol: XrayProtocol): Boolean = protocol == XrayProtocol.TROJAN
    fun showFlow(protocol: XrayProtocol): Boolean = protocol == XrayProtocol.VLESS
    fun showVmessSecurity(protocol: XrayProtocol): Boolean = protocol == XrayProtocol.VMESS
    fun showMux(protocol: XrayProtocol): Boolean = protocol != XrayProtocol.TROJAN

    // ---- Visibilitas field berdasarkan network ----
    fun showHost(network: XrayNetwork): Boolean = network in setOf(
        XrayNetwork.TCP,
        XrayNetwork.WS,
        XrayNetwork.HTTPUPGRADE,
        XrayNetwork.XHTTP,
        XrayNetwork.H2,
    )

    fun showPath(network: XrayNetwork): Boolean = showHost(network)
    fun showHeaderType(network: XrayNetwork): Boolean = network == XrayNetwork.TCP
    fun showGrpcFields(network: XrayNetwork): Boolean = network == XrayNetwork.GRPC
    fun showGrpcMode(network: XrayNetwork): Boolean = network == XrayNetwork.GRPC
    fun showAuthority(network: XrayNetwork): Boolean = network == XrayNetwork.GRPC
    fun showServiceName(network: XrayNetwork): Boolean = network == XrayNetwork.GRPC
    fun showXhttpMode(network: XrayNetwork): Boolean = network == XrayNetwork.XHTTP

    // ---- Visibilitas field berdasarkan security ----
    fun showSni(security: XraySecurity): Boolean = security != XraySecurity.NONE
    fun showFingerprint(security: XraySecurity): Boolean = security != XraySecurity.NONE
    fun showAlpn(security: XraySecurity): Boolean = security == XraySecurity.TLS
    // xray-core v1.260327 menghapus allowInsecure — opsi ini tidak pernah ditampilkan.
    fun showAllowInsecure(security: XraySecurity): Boolean = false
    fun showRealityFields(security: XraySecurity): Boolean = security == XraySecurity.REALITY

    // ---- State form edit ----
    data class XrayForm(
        val id: String = "",
        val name: String = "",
        val address: String = "",
        val port: String = "443",
        val protocol: XrayProtocol = XrayProtocol.VLESS,
        val encryption: String = "none",
        val uuid: String = "",
        val password: String = "",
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
        val muxMaxInnerConns: String = "8",
        val muxMaxReuseTimes: String = "",
        val muxXudpMaxInnerConns: String = "8",
        val muxXudpMaxReuseTimes: String = "",
        val muxUdp443: String = "reject",
        val latencyMs: Int? = null,
    )

    data class FormErrors(
        val name: String? = null,
        val address: String? = null,
        val port: String? = null,
        val credential: String? = null,
        val network: String? = null,
        val mux: String? = null,
    ) {
        val isValid: Boolean
            get() = name == null && address == null && port == null && credential == null &&
                network == null && mux == null
        val hasDasarErrors: Boolean
            get() = name != null || address != null || port != null || credential != null || network != null
    }

    fun validate(form: XrayForm): FormErrors {
        val nameError = if (form.name.isBlank()) "Nama profil wajib diisi" else null
        val addressError = if (form.address.isBlank()) "Alamat wajib diisi" else null
        val portValue = form.port.trim().toIntOrNull()
        val portError = if (portValue == null || portValue !in 1..65535) "Port harus 1–65535" else null
        val credentialError = when {
            showUuid(form.protocol) && form.uuid.isBlank() -> "UUID wajib diisi"
            showPassword(form.protocol) && form.password.isBlank() -> "Password wajib diisi"
            else -> null
        }
        val networkError = if (form.network == XrayNetwork.H2) {
            "HTTP/2 tidak didukung Xray-core — pilih XHTTP atau WebSocket"
        } else {
            null
        }
        val muxError = if (showMux(form.protocol) && form.muxEnabled) {
            val innerBad = listOf(form.muxMaxInnerConns, form.muxXudpMaxInnerConns).any { raw ->
                raw.isNotBlank() && (raw.trim().toIntOrNull()?.let { it <= 0 } != false)
            }
            val reuseBad = listOf(form.muxMaxReuseTimes, form.muxXudpMaxReuseTimes).any { raw ->
                raw.isNotBlank() && (raw.trim().toIntOrNull()?.let { it < 0 } != false)
            }
            when {
                innerBad -> "Max inner harus angka > 0"
                reuseBad -> "Max reuse harus angka ≥ 0"
                else -> null
            }
        } else {
            null
        }
        return FormErrors(nameError, addressError, portError, credentialError, networkError, muxError)
    }

    fun fromProfile(p: XrayProfile): XrayForm = XrayForm(
        id = p.id,
        name = p.name,
        address = p.address,
        port = p.port.toString(),
        protocol = p.protocol,
        encryption = p.encryption.ifBlank { "none" },
        uuid = p.uuid,
        password = p.password,
        vmessSecurity = p.vmessSecurity.ifBlank { "auto" },
        flow = normalizeOption(p.flow),
        network = p.network,
        host = p.host,
        path = p.path,
        headerType = p.headerType.ifBlank { "none" },
        grpcMode = p.grpcMode.ifBlank { "gun" },
        serviceName = p.serviceName,
        authority = p.authority,
        xhttpMode = p.xhttpMode.ifBlank { "auto" },
        security = p.security,
        sni = p.sni,
        fingerprint = p.fingerprint.ifBlank { "chrome" },
        alpn = normalizeOption(p.alpn),
        allowInsecure = p.allowInsecure,
        publicKey = p.publicKey,
        shortId = p.shortId,
        spiderX = p.spiderX,
        mldsa65Verify = p.mldsa65Verify,
        muxEnabled = p.muxEnabled,
        muxMaxInnerConns = p.muxMaxInnerConns.toString(),
        muxMaxReuseTimes = p.muxMaxReuseTimes?.toString() ?: "",
        muxXudpMaxInnerConns = p.muxXudpMaxInnerConns.toString(),
        muxXudpMaxReuseTimes = p.muxXudpMaxReuseTimes?.toString() ?: "",
        muxUdp443 = p.muxXudpProxyUdp443.ifBlank { "reject" },
        latencyMs = p.latencyMs,
    )

    /**
     * Mapping form → XrayProfile. Field yang tidak relevan dengan protokol/network/security
     * dikosongkan (atau dikembalikan ke default model) sehingga tidak ikut tersimpan.
     */
    fun toProfile(
        form: XrayForm,
        existing: XrayProfile? = null,
        nowMs: Long = System.currentTimeMillis(),
    ): XrayProfile {
        val protocol = form.protocol
        val network = form.network
        val security = form.security
        val hostRelevant = showHost(network)
        val pathRelevant = showPath(network)
        val tcp = showHeaderType(network)
        val grpc = showGrpcFields(network)
        val xhttp = showXhttpMode(network)
        val sniRelevant = showSni(security)
        val tls = showAlpn(security)
        val reality = showRealityFields(security)
        val muxOn = showMux(protocol) && form.muxEnabled

        return XrayProfile(
            id = existing?.id ?: form.id.ifBlank { "$NEW_ID_PREFIX$nowMs" },
            name = form.name.trim(),
            address = form.address.trim(),
            port = form.port.trim().toIntOrNull() ?: 443,
            protocol = protocol,
            uuid = if (showUuid(protocol)) form.uuid.trim() else "",
            password = if (showPassword(protocol)) form.password else "",
            encryption = if (showEncryption(protocol)) form.encryption.trim().ifEmpty { "none" } else "none",
            vmessSecurity = if (showVmessSecurity(protocol)) form.vmessSecurity.trim().ifEmpty { "auto" } else "auto",
            flow = if (showFlow(protocol)) normalizeOption(form.flow) else "",
            network = network,
            host = if (hostRelevant) form.host.trim() else "",
            path = if (pathRelevant) form.path.trim() else "",
            headerType = if (tcp) form.headerType.trim().ifEmpty { "none" } else "none",
            grpcMode = if (grpc) form.grpcMode.trim().ifEmpty { "gun" } else "gun",
            serviceName = if (grpc) form.serviceName.trim() else "",
            authority = if (grpc) form.authority.trim() else "",
            xhttpMode = if (xhttp) form.xhttpMode.trim().ifEmpty { "auto" } else "auto",
            security = security,
            sni = if (sniRelevant) form.sni.trim() else "",
            fingerprint = if (sniRelevant) form.fingerprint.trim().ifEmpty { "chrome" } else "chrome",
            alpn = if (tls) normalizeOption(form.alpn) else "",
            // allowInsecure sudah dihapus dari xray-core v1.260327; selalu false.
            allowInsecure = false,
            publicKey = if (reality) form.publicKey.trim() else "",
            shortId = if (reality) form.shortId.trim() else "",
            spiderX = if (reality) form.spiderX.trim() else "",
            mldsa65Verify = if (reality) form.mldsa65Verify.trim() else "",
            muxEnabled = muxOn,
            muxMaxInnerConns = if (muxOn) form.muxMaxInnerConns.trim().toIntOrNull()?.takeIf { it > 0 } ?: 8 else 8,
            muxMaxReuseTimes = if (muxOn) form.muxMaxReuseTimes.trim().toIntOrNull()?.takeIf { it >= 0 } else null,
            muxXudpMaxInnerConns = if (muxOn) form.muxXudpMaxInnerConns.trim().toIntOrNull()?.takeIf { it > 0 } ?: 8 else 8,
            muxXudpMaxReuseTimes = if (muxOn) form.muxXudpMaxReuseTimes.trim().toIntOrNull()?.takeIf { it >= 0 } else null,
            muxXudpProxyUdp443 = if (muxOn && form.muxUdp443 in XrayOptions.muxUdp443) form.muxUdp443 else "reject",
            latencyMs = existing?.latencyMs ?: form.latencyMs,
        )
    }

    // ---- Layar 04: parsing draft impor ----
    sealed interface ImportParseState {
        data object Empty : ImportParseState
        data class Invalid(val message: String) : ImportParseState
        data class Valid(val profile: XrayProfile, val chips: List<String>) : ImportParseState
    }

    fun parseImportDraft(
        text: String,
        importer: XrayImporter,
        fallbackName: String = DEFAULT_NEW_NAME,
    ): ImportParseState {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return ImportParseState.Empty
        return when (val result = importer.parse(trimmed, fallbackName)) {
            is ImportResult.Success -> ImportParseState.Valid(
                profile = result.profile,
                chips = validationChips(result.profile),
            )
            is ImportResult.Failure -> ImportParseState.Invalid(
                result.message.ifBlank { "Konfigurasi tidak valid" },
            )
        }
    }

    fun validationChips(profile: XrayProfile): List<String> {
        val chips = mutableListOf(
            "Xray",
            profile.protocol.label,
            ProfileRules.shortNetwork(profile.network),
            profile.security.label,
        )
        if (showSni(profile.security)) {
            val sni = profile.sni.trim()
            if (sni.isNotEmpty()) {
                chips += if (sni.length > 28) sni.take(27) + "…" else sni
            }
        }
        return chips
    }

    fun buildImportedProfile(
        parsed: XrayProfile,
        name: String,
        existingId: String? = null,
        nowMs: Long = System.currentTimeMillis(),
    ): XrayProfile = parsed.copy(
        id = existingId ?: "$NEW_ID_PREFIX$nowMs",
        name = name.trim().ifEmpty { DEFAULT_NEW_NAME },
    )

    // ---- Layar 05: ringkasan detail koneksi ----
    fun detailRows(profile: XrayProfile): List<Pair<String, String>> {
        val rows = mutableListOf<Pair<String, String>>()
        rows += "Alamat" to profile.address
        rows += "Port" to profile.port.toString()
        rows += "Protokol" to profile.protocol.label
        rows += "Transport" to ProfileRules.transportLabel(profile)
        rows += "Keamanan" to ProfileRules.securityLabel(profile)
        if (showSni(profile.security)) {
            rows += "SNI" to profile.sni.ifBlank { "—" }
        }
        if (showHost(profile.network) && profile.host.isNotBlank()) {
            rows += "Host" to profile.host
        }
        when (profile.network) {
            XrayNetwork.GRPC -> rows += "ServiceName" to profile.serviceName.ifBlank { "—" }
            XrayNetwork.TCP, XrayNetwork.WS, XrayNetwork.HTTPUPGRADE, XrayNetwork.XHTTP, XrayNetwork.H2 ->
                rows += "Path" to profile.path.ifBlank { "—" }
        }
        if (showHeaderType(profile.network) && profile.headerType.isNotBlank() && profile.headerType != "none") {
            rows += "Header type" to profile.headerType
        }
        if (showGrpcFields(profile.network)) {
            if (profile.grpcMode.isNotBlank()) rows += "Mode" to profile.grpcMode
            if (profile.authority.isNotBlank()) rows += "Authority" to profile.authority
        }
        if (showXhttpMode(profile.network) && profile.xhttpMode.isNotBlank()) {
            rows += "Mode" to profile.xhttpMode
        }
        if (showFlow(profile.protocol) && profile.flow.isNotBlank()) {
            rows += "Flow" to profile.flow
        }
        if (showAlpn(profile.security) && profile.alpn.isNotBlank()) {
            rows += "ALPN" to profile.alpn
        }
        if (showRealityFields(profile.security)) {
            rows += "Public key" to profile.publicKey.let { ProfileRules.maskUuid(it).ifBlank { "—" } }
            if (profile.shortId.isNotBlank()) rows += "Short ID" to profile.shortId
            if (profile.spiderX.isNotBlank()) rows += "SpiderX" to profile.spiderX
        }
        if (showUuid(profile.protocol)) {
            rows += "UUID" to ProfileRules.maskUuid(profile.uuid)
        }
        if (showPassword(profile.protocol)) {
            rows += "Password" to ProfileRules.maskUuid(profile.password)
        }
        if (showMux(profile.protocol) && profile.muxEnabled) {
            rows += "Mux" to "Aktif"
        }
        return rows
    }

    fun detailClipboardText(profile: XrayProfile): String =
        detailRows(profile).joinToString("\n") { "${it.first}: ${it.second}" }

    // ---- Layar 01: status beranda ----
    data class HomeStatus(val label: String, val connected: Boolean, val connecting: Boolean)

    fun homeStatus(state: ConnectionState): HomeStatus = when (state) {
        ConnectionState.Disconnected -> HomeStatus("Belum terhubung", connected = false, connecting = false)
        is ConnectionState.Connecting -> HomeStatus("Menghubungkan…", connected = false, connecting = true)
        is ConnectionState.Connected -> HomeStatus("Terlindungi", connected = true, connecting = false)
        is ConnectionState.Disconnecting -> HomeStatus("Memutuskan…", connected = true, connecting = true)
        is ConnectionState.Failed -> HomeStatus("Belum terhubung", connected = false, connecting = false)
    }

    // ---- Layar 02: filter & flag ----
    enum class ServerFilter(val label: String) {
        ALL("Semua"),
        XRAY("Xray"),
        SSH("SSH"),
        FAVORIT("Favorit"),
    }

    fun profileHost(profile: Profile): String = when (profile) {
        is XrayProfile -> profile.address
        is SshProfile -> profile.host
    }

    fun filterProfiles(profiles: List<Profile>, query: String, filter: ServerFilter): List<Profile> {
        val q = query.trim().lowercase()
        return profiles.filter { p ->
            val matchesFilter = when (filter) {
                ServerFilter.ALL -> true
                ServerFilter.XRAY -> p is XrayProfile
                ServerFilter.SSH -> p is SshProfile
                ServerFilter.FAVORIT -> p.latencyMs != null
            }
            val matchesQuery = q.isEmpty() ||
                p.name.lowercase().contains(q) ||
                profileHost(p).lowercase().contains(q)
            matchesFilter && matchesQuery
        }
    }

    fun flagCodeFor(profile: Profile): String {
        val key = "${profile.id} ${profile.name}".lowercase()
        return when {
            key.contains("frankfurt") -> "DE"
            key.contains("tokyo") -> "JP"
            key.contains("sg") || key.contains("singapore") ||
                key.contains("jakarta") || key.contains("rumah") || key.contains("indonesia") -> "ID"
            else -> "ID"
        }
    }

    // ---- Util ----
    private fun normalizeOption(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed.equals("none", ignoreCase = true)) "" else trimmed
    }
}
