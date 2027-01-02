package id.lapis.vpn.vpn

import id.lapis.vpn.engine.Engine
import id.lapis.vpn.engine.LogRedactor
import id.lapis.vpn.engine.TrafficMeter
import id.lapis.vpn.model.AppSettings
import id.lapis.vpn.model.ConnectionManager
import id.lapis.vpn.model.ConnectionState
import id.lapis.vpn.model.LogLevel
import id.lapis.vpn.model.LogRepository
import id.lapis.vpn.model.Profile
import id.lapis.vpn.model.ProfileRepository
import id.lapis.vpn.model.ProfileRules
import id.lapis.vpn.model.SessionStats
import id.lapis.vpn.model.SettingsRepository
import id.lapis.vpn.model.SshMode
import id.lapis.vpn.model.SshProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Abstraksi start/stop LapisVpnService agar state machine bisa diuji di JVM. */
interface VpnServiceStarter {
    suspend fun start(profile: Profile, settings: AppSettings, socksPort: Int): Result<Unit>
    suspend fun stop()
    fun updateNotification(status: String) {}
}

fun interface VpnPermissionChecker {
    fun needsPermission(): Boolean
}

/**
 * State machine koneksi Lapis tanpa ketergantungan Android Context/VpnService.
 * Dipakai oleh VpnController di perangkat dan diuji dengan fake di JVM.
 */
class VpnStateMachine(
    private val profiles: ProfileRepository,
    private val settings: SettingsRepository,
    private val logs: LogRepository,
    private val engineFactory: () -> Engine,
    private val serviceStarter: VpnServiceStarter,
    private val permissionChecker: VpnPermissionChecker,
    private val scope: CoroutineScope,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val reconnectDelaysMs: List<Long> = DEFAULT_RECONNECT_DELAYS,
) : ConnectionManager {
    private val _state = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    override val state: StateFlow<ConnectionState> = _state.asStateFlow()
    private val _stats = MutableStateFlow(SessionStats())
    override val stats: StateFlow<SessionStats> = _stats.asStateFlow()
    private val _needsVpnPermission = MutableStateFlow(false)
    override val needsVpnPermission: StateFlow<Boolean> = _needsVpnPermission.asStateFlow()

    private val sessionMutex = Mutex()
    private var engine: Engine? = null
    private var engineObserverJob: Job? = null
    private var statsJob: Job? = null
    private var reconnectJob: Job? = null
    private var sessionProfile: Profile? = null
    private var pendingPermissionProfile: Profile? = null
    private var userWantsConnection = false
    private var reconnectAttempt = 0
    private var connectedAtMs = 0L
    private var elapsedSec = 0L
    private var lastTrafficBytes = 0L
    private var lastRxBytes = 0L
    private var lastTxBytes = 0L

    @Volatile
    private var redactionProfile: Profile? = null

    override suspend fun connect() {
        val profile = profiles.activeProfile.value
        if (profile == null) {
            log(LogLevel.WARN, "Belum ada profil aktif")
            _state.value = ConnectionState.Failed("-", "Belum ada profil aktif")
            return
        }
        val current = _state.value
        if (current is ConnectionState.Connected || current is ConnectionState.Connecting) return
        if (permissionChecker.needsPermission()) {
            pendingPermissionProfile = profile
            _needsVpnPermission.value = true
            log(LogLevel.INFO, "Menunggu izin VPN")
            return
        }
        cancelReconnect()
        reconnectAttempt = 0
        userWantsConnection = true
        startSession(profile)
    }

    override suspend fun disconnect() {
        userWantsConnection = false
        cancelReconnect()
        reconnectAttempt = 0
        pendingPermissionProfile = null
        _needsVpnPermission.value = false
        sessionMutex.withLock {
            val previous = _state.value
            val name = profileNameOf(previous)
            if (previous !is ConnectionState.Disconnected) {
                _state.value = ConnectionState.Disconnecting(name)
                log(LogLevel.INFO, "Memutuskan koneksi")
            }
            statsJob?.cancel()
            statsJob = null
            val eng = engine
            if (eng != null) {
                try {
                    eng.stop()
                } catch (_: Throwable) {
                }
            }
            try {
                serviceStarter.stop()
            } catch (_: Throwable) {
            }
            elapsedSec = 0
            lastTrafficBytes = 0
            lastRxBytes = 0
            lastTxBytes = 0
            sessionProfile = null
            _stats.value = SessionStats()
            _state.value = ConnectionState.Disconnected
            redactionProfile = null
            if (previous !is ConnectionState.Disconnected) {
                log(LogLevel.INFO, "Terputus")
            }
        }
    }

    override suspend fun toggle() {
        when (_state.value) {
            is ConnectionState.Connected, is ConnectionState.Connecting -> disconnect()
            else -> connect()
        }
    }

    override fun onVpnPermissionResult(granted: Boolean) {
        _needsVpnPermission.value = false
        val profile = pendingPermissionProfile ?: profiles.activeProfile.value
        pendingPermissionProfile = null
        if (granted) {
            if (profile == null) return
            scope.launch {
                cancelReconnect()
                reconnectAttempt = 0
                userWantsConnection = true
                startSession(profile)
            }
        } else {
            val name = profile?.name ?: "-"
            log(LogLevel.WARN, "Izin VPN ditolak")
            _state.value = ConnectionState.Failed(name, "Izin VPN ditolak")
        }
    }

    private suspend fun startSession(profile: Profile) {
        sessionMutex.withLock {
            if (!userWantsConnection) return
            redactionProfile = profile
            _state.value = ConnectionState.Connecting(profile.name)
            log(LogLevel.INFO, "Memuat profil ${profile.name}")
            val currentSettings = settings.settings.value
            LogRedactor.describeProfile(profile).forEach { log(LogLevel.INFO, it) }
            if (profile is SshProfile && profile.mode == SshMode.PROXY) {
                log(LogLevel.INFO, "Proxy ${ProfileRules.effectiveProxyHostPort(profile, currentSettings)}")
            }
            if (profile is SshProfile && currentSettings.udpgwEnabled) {
                log(LogLevel.INFO, "UDPGW ${currentSettings.udpgwHost}:${currentSettings.udpgwPort}")
            }

            val eng = ensureEngine()
            val startResult = try {
                eng.start(profile, currentSettings)
            } catch (t: Throwable) {
                Result.failure(t)
            }
            if (startResult.isFailure) {
                val reason = startResult.exceptionOrNull()?.message ?: "tidak diketahui"
                failSession(profile, "Engine gagal dimulai: $reason")
                return
            }
            val serviceResult = try {
                serviceStarter.start(profile, currentSettings, eng.socksPort)
            } catch (t: Throwable) {
                Result.failure(t)
            }
            if (serviceResult.isFailure) {
                try {
                    eng.stop()
                } catch (_: Throwable) {
                }
                val reason = serviceResult.exceptionOrNull()?.message ?: "tidak diketahui"
                failSession(profile, "Service VPN gagal dimulai: $reason")
                return
            }

            sessionProfile = profile
            connectedAtMs = clock()
            elapsedSec = 0
            lastTrafficBytes = 0
            lastRxBytes = 0
            lastTxBytes = 0
            reconnectAttempt = 0
            _stats.value = SessionStats()
            _state.value = ConnectionState.Connected(
                profileId = profile.id,
                profileName = profile.name,
                modeLabel = modeLabel(profile),
                sinceEpochMs = connectedAtMs,
            )
            val latency = profile.latencyMs
            log(LogLevel.OK, if (latency != null) "Tunnel aktif · $latency ms" else "Tunnel aktif")
            startStatsTicker()
        }
    }

    private fun failSession(profile: Profile, message: String) {
        _state.value = ConnectionState.Failed(profile.name, message)
        log(LogLevel.ERROR, message)
        if (userWantsConnection && settings.settings.value.autoReconnect) {
            scheduleReconnect(profile)
        }
    }

    private fun scheduleReconnect(profile: Profile) {
        if (reconnectJob?.isActive == true) return
        val index = reconnectAttempt.coerceIn(0, reconnectDelaysMs.lastIndex)
        val delayMs = reconnectDelaysMs[index]
        reconnectAttempt += 1
        log(LogLevel.WARN, "Menyambung ulang dalam ${delayMs / 1000} detik")
        reconnectJob = scope.launch {
            delay(delayMs)
            reconnectJob = null
            if (!userWantsConnection) return@launch
            val active = profiles.activeProfile.value ?: profile
            log(LogLevel.INFO, "Menyambung ulang ke ${active.name}")
            startSession(active)
        }
    }

    private fun cancelReconnect() {
        reconnectJob?.cancel()
        reconnectJob = null
    }

    private fun ensureEngine(): Engine {
        engine?.let { return it }
        val created = engineFactory()
        engine = created
        engineObserverJob?.cancel()
        engineObserverJob = scope.launch {
            launch {
                created.logs.collect { entry ->
                    val profile = redactionProfile ?: profiles.activeProfile.value
                    logs.append(entry.level, entry.tag, LogRedactor.redact(entry.message, profile))
                }
            }
            launch {
                var wasRunning = created.running.value
                created.running.collect { nowRunning ->
                    if (wasRunning && !nowRunning) {
                        onEngineDropped()
                    }
                    wasRunning = nowRunning
                }
            }
        }
        return created
    }

    private fun onEngineDropped() {
        val current = _state.value
        if (current !is ConnectionState.Connected) return
        if (!userWantsConnection) return
        val profile = sessionProfile ?: profiles.activeProfile.value ?: return
        statsJob?.cancel()
        statsJob = null
        log(LogLevel.WARN, "Koneksi terputus mendadak")
        val killSwitch = settings.settings.value.killSwitch
        if (killSwitch) {
            log(LogLevel.WARN, "Kill switch aktif · TUN ditahan sampai Anda memutuskan")
            serviceStarter.updateNotification("Koneksi terputus · kill switch aktif")
            _state.value = ConnectionState.Failed(profile.name, "Koneksi terputus · kill switch aktif")
        } else {
            _state.value = ConnectionState.Failed(profile.name, "Koneksi terputus")
            scope.launch {
                try {
                    serviceStarter.stop()
                } catch (_: Throwable) {
                }
            }
        }
        if (settings.settings.value.autoReconnect) {
            scheduleReconnect(profile)
        }
    }

    private fun startStatsTicker() {
        statsJob?.cancel()
        statsJob = scope.launch {
            while (isActive) {
                delay(STATS_INTERVAL_MS)
                if (_state.value !is ConnectionState.Connected) continue
                elapsedSec += 1
                // Utamakan statistik TUN dari hev-socks5-tunnel (rx = download, tx = upload).
                val snap = try {
                    VpnRuntime.trafficSource?.invoke()
                } catch (_: Throwable) {
                    null
                }
                if (snap != null) {
                    val dDown = (snap.rxBytes - lastRxBytes).coerceAtLeast(0L)
                    val dUp = (snap.txBytes - lastTxBytes).coerceAtLeast(0L)
                    lastRxBytes = snap.rxBytes
                    lastTxBytes = snap.txBytes
                    _stats.value = SessionStats(
                        durationSec = elapsedSec,
                        downBps = dDown,
                        upBps = dUp,
                        totalBytes = snap.rxBytes + snap.txBytes,
                    )
                } else {
                    val total = try {
                        (engine as? TrafficMeter)?.totalBytes()?.coerceAtLeast(0L) ?: 0L
                    } catch (_: Throwable) {
                        lastTrafficBytes
                    }
                    val delta = (total - lastTrafficBytes).coerceAtLeast(0L)
                    lastTrafficBytes = total
                    _stats.value = SessionStats(
                        durationSec = elapsedSec,
                        downBps = delta,
                        upBps = 0L,
                        totalBytes = total,
                    )
                }
            }
        }
    }

    private fun profileNameOf(state: ConnectionState): String = when (state) {
        is ConnectionState.Connected -> state.profileName
        is ConnectionState.Connecting -> state.profileName
        is ConnectionState.Disconnecting -> state.profileName
        is ConnectionState.Failed -> state.profileName
        ConnectionState.Disconnected -> profiles.activeProfile.value?.name ?: "-"
    }

    private fun modeLabel(profile: Profile): String = when (profile) {
        is SshProfile -> ProfileRules.modeLabel(profile)
        else -> ProfileRules.summary(profile)
    }

    private fun log(level: LogLevel, message: String) {
        val profile = redactionProfile ?: profiles.activeProfile.value
        logs.append(level, "vpn", LogRedactor.redact(message, profile))
    }

    companion object {
        const val STATS_INTERVAL_MS = 1_000L
        val DEFAULT_RECONNECT_DELAYS: List<Long> = listOf(1_000L, 2_000L, 4_000L, 8_000L, 16_000L, 30_000L)
    }
}
