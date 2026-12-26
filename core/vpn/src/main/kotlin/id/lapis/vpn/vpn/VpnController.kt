package id.lapis.vpn.vpn

import android.content.Context
import android.net.VpnService
import id.lapis.vpn.engine.EngineProvider
import id.lapis.vpn.engine.LogRedactor
import id.lapis.vpn.model.ConnectionManager
import id.lapis.vpn.model.ConnectionState
import id.lapis.vpn.model.LogRepository
import id.lapis.vpn.model.ProfileRepository
import id.lapis.vpn.model.SessionStats
import id.lapis.vpn.model.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Implementasi ConnectionManager untuk perangkat Android.
 * Logika state machine murni ada di VpnStateMachine (diuji di JVM);
 * kelas ini hanya merangkai Context/VpnService/Engine.
 */
class VpnController(
    context: Context,
    profiles: ProfileRepository,
    settings: SettingsRepository,
    logs: LogRepository,
) : ConnectionManager {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val machine = VpnStateMachine(
        profiles = profiles,
        settings = settings,
        logs = logs,
        engineFactory = { EngineProvider.create(appContext) },
        serviceStarter = AndroidServiceStarter(appContext),
        permissionChecker = VpnPermissionChecker { VpnService.prepare(appContext) != null },
        scope = scope,
    )

    init {
        VpnRuntime.logSink = { level, message ->
            logs.append(level, "vpn", LogRedactor.redact(message, profiles.activeProfile.value))
        }
        VpnRuntime.onStopRequested = {
            scope.launch { machine.disconnect() }
        }
    }

    override val state: StateFlow<ConnectionState> = machine.state
    override val stats: StateFlow<SessionStats> = machine.stats
    override val needsVpnPermission: StateFlow<Boolean> = machine.needsVpnPermission

    override suspend fun connect() = machine.connect()

    override suspend fun disconnect() = machine.disconnect()

    override suspend fun toggle() = machine.toggle()

    override fun onVpnPermissionResult(granted: Boolean) = machine.onVpnPermissionResult(granted)
}
