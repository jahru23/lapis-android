package id.lapis.vpn.vpn

import android.content.Context
import id.lapis.vpn.model.ConnectionManager
import id.lapis.vpn.model.ConnectionState
import id.lapis.vpn.model.LogRepository
import id.lapis.vpn.model.ProfileRepository
import id.lapis.vpn.model.ProfileRules
import id.lapis.vpn.model.SessionStats
import id.lapis.vpn.model.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * STUB sementara — diganti implementasi VpnService + Engine oleh Workstream E.
 */
class VpnController(
    @Suppress("UNUSED_PARAMETER") context: Context,
    private val profiles: ProfileRepository,
    private val settings: SettingsRepository,
    private val logs: LogRepository,
) : ConnectionManager {
    private val _state = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    override val state: StateFlow<ConnectionState> = _state.asStateFlow()
    private val _stats = MutableStateFlow(SessionStats())
    override val stats: StateFlow<SessionStats> = _stats.asStateFlow()
    private val _needsPermission = MutableStateFlow(false)
    override val needsVpnPermission: StateFlow<Boolean> = _needsPermission.asStateFlow()

    override suspend fun connect() {
        val p = profiles.activeProfile.value ?: return
        val label = when (p) {
            is id.lapis.vpn.model.SshProfile -> ProfileRules.modeLabel(p)
            else -> ProfileRules.summary(p)
        }
        _state.value = ConnectionState.Connected(p.id, p.name, label, System.currentTimeMillis())
        logs.append(id.lapis.vpn.model.LogLevel.OK, "vpn", "Tunnel aktif (stub)")
    }

    override suspend fun disconnect() {
        _state.value = ConnectionState.Disconnected
        _stats.value = SessionStats()
    }

    override suspend fun toggle() {
        if (_state.value is ConnectionState.Connected) disconnect() else connect()
    }

    override fun onVpnPermissionResult(granted: Boolean) {
        _needsPermission.value = false
    }
}
