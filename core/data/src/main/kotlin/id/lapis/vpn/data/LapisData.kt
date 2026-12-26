package id.lapis.vpn.data

import android.content.Context
import id.lapis.vpn.model.AppSettings
import id.lapis.vpn.model.ImportResult
import id.lapis.vpn.model.LogEntry
import id.lapis.vpn.model.LogLevel
import id.lapis.vpn.model.LogRepository
import id.lapis.vpn.model.Profile
import id.lapis.vpn.model.ProfileRepository
import id.lapis.vpn.model.ProfileRules
import id.lapis.vpn.model.SettingsRepository
import id.lapis.vpn.model.SshMode
import id.lapis.vpn.model.SshProfile
import id.lapis.vpn.model.XrayImporter
import id.lapis.vpn.model.XrayNetwork
import id.lapis.vpn.model.XrayProfile
import id.lapis.vpn.model.XrayProtocol
import id.lapis.vpn.model.XraySecurity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * STUB sementara — diganti implementasi Room/DataStore oleh Workstream B.
 * Kontrak publik yang dipakai :app: `LapisData(context)` + properti di bawah + `seedIfNeeded()`.
 */
class LapisData(@Suppress("UNUSED_PARAMETER") context: Context) {
    val logs: LogRepository = StubLogs()
    val settings: SettingsRepository = StubSettings()
    val importer: XrayImporter = StubImporter()
    val profiles: ProfileRepository = StubProfiles()

    suspend fun seedIfNeeded() {
        profiles.seedIfEmpty()
    }
}

private class StubLogs : LogRepository {
    private val _entries = MutableStateFlow<List<LogEntry>>(emptyList())
    override val entries: StateFlow<List<LogEntry>> = _entries.asStateFlow()
    override fun append(level: LogLevel, tag: String, message: String) {
        _entries.update { (it + LogEntry(System.currentTimeMillis(), level, tag, message)).takeLast(500) }
    }
    override fun clear() { _entries.value = emptyList() }
}

private class StubSettings : SettingsRepository {
    private val _settings = MutableStateFlow(AppSettings())
    override val settings: StateFlow<AppSettings> = _settings.asStateFlow()
    override suspend fun update(transform: (AppSettings) -> AppSettings) { _settings.update(transform) }
    override suspend fun resetTunnelDefaults() {
        _settings.update { it.copy(proxyType = AppSettings().proxyType, proxyDefault = AppSettings().proxyDefault, compressionEnabled = true, sshBits = 0, autoReconnect = true) }
    }
}

private class StubImporter : XrayImporter {
    override fun parse(input: String, fallbackName: String): ImportResult =
        ImportResult.Failure("Parser belum diimplementasikan")
}

private class StubProfiles : ProfileRepository {
    private val seed = listOf<Profile>(
        SshProfile(
            id = "sg-inject", name = "SG Inject", host = "sg01.lapis.net", port = 443,
            username = "lapis-sg", password = "rahasia123", mode = SshMode.PROXY,
            payload = ProfileRules.DEFAULT_PAYLOAD, proxy = "m.facebook.com:8080", latencyMs = 24,
        ),
        XrayProfile(
            id = "sg-xray", name = "SG Xray", address = "sg01.lapis.net", port = 443,
            protocol = XrayProtocol.VLESS, uuid = "8f3c2a1e-4b7d-4e2a-9c1f-6a2b7d8e9f01",
            network = XrayNetwork.WS, host = "sg01.lapis.net", path = "/ws",
            security = XraySecurity.TLS, sni = "www.cloudflare.com", latencyMs = 28,
        ),
        SshProfile(
            id = "sg-sni", name = "SG SNI", host = "sg01.lapis.net", port = 443,
            username = "lapis-sg", password = "rahasia123", mode = SshMode.SNI, sni = "m.facebook.com", latencyMs = 42,
        ),
    )
    private val _profiles = MutableStateFlow(seed)
    private val _activeId = MutableStateFlow("sg-inject")
    override val profiles: StateFlow<List<Profile>> = _profiles.asStateFlow()
    override val activeProfile: StateFlow<Profile?> = MutableStateFlow(seed.first())
    override suspend fun seedIfEmpty() {}
    override suspend fun get(id: String): Profile? = _profiles.value.firstOrNull { it.id == id }
    override suspend fun upsert(profile: Profile) {
        _profiles.update { list -> if (list.any { it.id == profile.id }) list.map { if (it.id == profile.id) profile else it } else list + profile }
    }
    override suspend fun delete(id: String) { _profiles.update { list -> list.filterNot { it.id == id } } }
    override suspend fun setActive(id: String) { _activeId.value = id }
}
