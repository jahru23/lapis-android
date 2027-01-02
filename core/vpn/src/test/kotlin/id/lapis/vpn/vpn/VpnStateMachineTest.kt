package id.lapis.vpn.vpn

import id.lapis.vpn.engine.Engine
import id.lapis.vpn.engine.TrafficMeter
import id.lapis.vpn.model.AppSettings
import id.lapis.vpn.model.ConnectionState
import id.lapis.vpn.model.LogEntry
import id.lapis.vpn.model.LogLevel
import id.lapis.vpn.model.LogRepository
import id.lapis.vpn.model.Profile
import id.lapis.vpn.model.ProfileRepository
import id.lapis.vpn.model.ProfileRules
import id.lapis.vpn.model.SessionStats
import id.lapis.vpn.model.SettingsRepository
import id.lapis.vpn.model.SshMode
import id.lapis.vpn.model.SshProfile
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class VpnStateMachineTest {
    private val ssh = SshProfile(
        id = "sg-inject",
        name = "SG Inject",
        host = "sg01.lapis.net",
        port = 443,
        username = "lapis-sg",
        password = "rahasia123",
        mode = SshMode.PROXY,
        proxy = "m.facebook.com:8080",
        latencyMs = 24,
    )

    private class FakeProfiles(initial: Profile?) : ProfileRepository {
        private val list = MutableStateFlow(listOfNotNull(initial))
        private val active = MutableStateFlow(initial)
        override val profiles: StateFlow<List<Profile>> = list
        override val activeProfile: StateFlow<Profile?> = active
        override suspend fun seedIfEmpty() = Unit
        override suspend fun get(id: String): Profile? = list.value.firstOrNull { it.id == id }
        override suspend fun upsert(profile: Profile) {
            list.value = list.value.filterNot { it.id == profile.id } + profile
        }
        override suspend fun delete(id: String) {
            list.value = list.value.filterNot { it.id == id }
        }
        override suspend fun setActive(id: String) {
            active.value = list.value.firstOrNull { it.id == id }
        }
    }

    private class FakeSettings(initial: AppSettings) : SettingsRepository {
        private val flow = MutableStateFlow(initial)
        override val settings: StateFlow<AppSettings> = flow
        override suspend fun update(transform: (AppSettings) -> AppSettings) {
            flow.value = transform(flow.value)
        }
        override suspend fun resetTunnelDefaults() {
            flow.value = AppSettings()
        }
    }

    private class FakeLogs : LogRepository {
        private val flow = MutableStateFlow<List<LogEntry>>(emptyList())
        override val entries: StateFlow<List<LogEntry>> = flow
        override fun append(level: LogLevel, tag: String, message: String) {
            flow.value = flow.value + LogEntry(System.currentTimeMillis(), level, tag, message)
        }
        override fun clear() {
            flow.value = emptyList()
        }
        val messages: List<String> get() = flow.value.map { it.message }
        val allText: String get() = flow.value.joinToString("\n") { it.message }
    }

    private class FakeEngine : Engine, TrafficMeter {
        private val _running = MutableStateFlow(false)
        override val running: StateFlow<Boolean> = _running
        private val _logs = MutableSharedFlow<LogEntry>(extraBufferCapacity = 64)
        override val logs: SharedFlow<LogEntry> = _logs
        override var socksPort: Int = 1080
            private set
        var startFailuresRemaining = 0
        var startCount = 0
        var stopCount = 0
        var traffic = 0L

        override suspend fun start(profile: Profile, settings: AppSettings): Result<Unit> {
            startCount += 1
            if (startFailuresRemaining > 0) {
                startFailuresRemaining -= 1
                _running.value = false
                return Result.failure(IllegalStateException("mock engine gagal"))
            }
            socksPort = 20000 + startCount
            _running.value = true
            return Result.success(Unit)
        }

        override suspend fun stop() {
            stopCount += 1
            _running.value = false
        }

        fun drop() {
            _running.value = false
        }

        fun emitLog(level: LogLevel, message: String) {
            _logs.tryEmit(LogEntry(0L, level, "engine", message))
        }

        override fun totalBytes(): Long = traffic
    }

    private class FakeServiceStarter : VpnServiceStarter {
        var startFailuresRemaining = 0
        var startCount = 0
        var stopCount = 0
        var notificationUpdates = 0
        var lastSocksPort = 0

        override suspend fun start(profile: Profile, settings: AppSettings, socksPort: Int): Result<Unit> {
            startCount += 1
            lastSocksPort = socksPort
            if (startFailuresRemaining > 0) {
                startFailuresRemaining -= 1
                return Result.failure(IllegalStateException("mock service gagal"))
            }
            return Result.success(Unit)
        }

        override suspend fun stop() {
            stopCount += 1
        }

        override fun updateNotification(status: String) {
            notificationUpdates += 1
        }
    }

    private class FakePermission(var granted: Boolean = true) : VpnPermissionChecker {
        override fun needsPermission(): Boolean = !granted
    }

    private data class Harness(
        val machine: VpnStateMachine,
        val engine: FakeEngine,
        val starter: FakeServiceStarter,
        val permission: FakePermission,
        val logs: FakeLogs,
        val settings: FakeSettings,
    )

    private fun TestScope.harness(
        profile: Profile? = ssh,
        settings: AppSettings = AppSettings(),
        engine: FakeEngine = FakeEngine(),
        starter: FakeServiceStarter = FakeServiceStarter(),
        permission: FakePermission = FakePermission(),
    ): Harness {
        val logs = FakeLogs()
        val settingsRepo = FakeSettings(settings)
        val machine = VpnStateMachine(
            profiles = FakeProfiles(profile),
            settings = settingsRepo,
            logs = logs,
            engineFactory = { engine },
            serviceStarter = starter,
            permissionChecker = permission,
            scope = backgroundScope,
        )
        return Harness(machine, engine, starter, permission, logs, settingsRepo)
    }

    @Test
    fun permissionDeniedDoesNotStickInConnecting() = runTest {
        val h = harness(permission = FakePermission(granted = false))
        h.machine.connect()
        assertTrue(h.machine.needsVpnPermission.value)
        assertEquals(ConnectionState.Disconnected, h.machine.state.value)
        assertEquals(0, h.engine.startCount)
        assertEquals(0, h.starter.startCount)

        h.machine.onVpnPermissionResult(false)
        assertFalse(h.machine.needsVpnPermission.value)
        val state = h.machine.state.value
        assertTrue(state is ConnectionState.Failed)
        assertEquals("Izin VPN ditolak", (state as ConnectionState.Failed).message)
        assertEquals(0, h.engine.startCount)
    }

    @Test
    fun permissionGrantedContinuesToConnected() = runTest {
        val h = harness(permission = FakePermission(granted = false))
        h.machine.connect()
        assertTrue(h.machine.needsVpnPermission.value)
        h.permission.granted = true
        h.machine.onVpnPermissionResult(true)
        runCurrent()
        assertFalse(h.machine.needsVpnPermission.value)
        assertTrue(h.machine.state.value is ConnectionState.Connected)
        assertEquals(1, h.starter.startCount)
        assertEquals(20001, h.starter.lastSocksPort)
        h.machine.disconnect()
    }

    @Test
    fun connectSuccessThenStatsTickAndDisconnectResets() = runTest {
        val h = harness()
        h.machine.connect()
        val connected = h.machine.state.value as ConnectionState.Connected
        assertEquals("sg-inject", connected.profileId)
        assertEquals("SG Inject", connected.profileName)
        assertEquals("SSH · Proxy", connected.modeLabel)
        assertTrue(connected.sinceEpochMs > 0)
        assertEquals(1, h.engine.startCount)
        assertEquals(1, h.starter.startCount)
        assertEquals(0, h.engine.stopCount)
        runCurrent()

        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(1L, h.machine.stats.value.durationSec)

        h.engine.traffic = 4_096
        advanceTimeBy(1_000)
        runCurrent()
        val stats = h.machine.stats.value
        assertEquals(2L, stats.durationSec)
        assertEquals(4_096L, stats.totalBytes)
        assertEquals(4_096L, stats.downBps)
        assertEquals(0L, stats.upBps)

        h.machine.disconnect()
        assertEquals(ConnectionState.Disconnected, h.machine.state.value)
        assertEquals(SessionStats(), h.machine.stats.value)
        assertEquals(1, h.engine.stopCount)
        assertEquals(1, h.starter.stopCount)
    }

    @Test
    fun statsUseHevTrafficWhenAvailable() = runTest {
        val h = harness()
        var snap = TrafficSnapshot(txBytes = 1_000, rxBytes = 5_000)
        VpnRuntime.trafficSource = { snap }
        try {
            h.machine.connect()
            runCurrent()
            advanceTimeBy(1_000)
            runCurrent()
            var stats = h.machine.stats.value
            assertEquals(1L, stats.durationSec)
            assertEquals(5_000L, stats.downBps)
            assertEquals(1_000L, stats.upBps)
            assertEquals(6_000L, stats.totalBytes)

            snap = TrafficSnapshot(txBytes = 1_500, rxBytes = 8_000)
            advanceTimeBy(1_000)
            runCurrent()
            stats = h.machine.stats.value
            assertEquals(3_000L, stats.downBps)
            assertEquals(500L, stats.upBps)
            assertEquals(9_500L, stats.totalBytes)

            h.machine.disconnect()
            assertEquals(SessionStats(), h.machine.stats.value)
        } finally {
            VpnRuntime.trafficSource = null
        }
    }

    @Test
    fun logsAreRealisticAndRedacted() = runTest {
        val h = harness()
        h.machine.connect()
        runCurrent()
        val text = h.logs.allText
        assertTrue(text.contains("Memuat profil SG Inject"))
        assertTrue(text.contains("Tipe koneksi: SSH Proxy"))
        assertTrue(text.contains("Proxy m.facebook.com:8080"))
        assertTrue(text.contains("SSH sg01.lapis.net:443"))
        assertTrue(text.contains("Tunnel aktif · 24 ms"))
        assertFalse(text.contains("rahasia123"))
        assertFalse(text.contains(ProfileRules.DEFAULT_PAYLOAD))

        h.engine.emitLog(
            LogLevel.INFO,
            "auth password=rahasia123 uuid=8f3c2a1e-4b7d-4e2a-9c1f-6a2b7d8e9f01 payload=${ProfileRules.DEFAULT_PAYLOAD}",
        )
        runCurrent()
        val after = h.logs.allText
        assertFalse(after.contains("rahasia123"))
        assertFalse(after.contains("8f3c2a1e-4b7d-4e2a-9c1f-6a2b7d8e9f01"))
        assertFalse(after.contains("CONNECT [host_port]"))
        assertTrue(after.contains("***"))
        h.machine.disconnect()
    }

    @Test
    fun serviceStartFailureFailsWithoutStuckConnecting() = runTest {
        val h = harness(settings = AppSettings(autoReconnect = false))
        h.starter.startFailuresRemaining = 1
        h.machine.connect()
        val state = h.machine.state.value
        assertTrue(state is ConnectionState.Failed)
        assertTrue((state as ConnectionState.Failed).message.contains("Service VPN gagal dimulai"))
        assertEquals(1, h.engine.stopCount)
        assertEquals(ConnectionState.Failed::class, h.machine.state.value::class)
    }

    @Test
    fun engineStartFailureFailsAndAutoReconnectBacksOffThenSucceeds() = runTest {
        val h = harness(settings = AppSettings(autoReconnect = true))
        h.engine.startFailuresRemaining = 2
        h.machine.connect()
        assertTrue(h.machine.state.value is ConnectionState.Failed)
        assertEquals(1, h.engine.startCount)
        assertTrue(h.logs.allText.contains("Menyambung ulang dalam 1 detik"))
        runCurrent()

        advanceTimeBy(999)
        runCurrent()
        assertEquals(1, h.engine.startCount)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(2, h.engine.startCount)
        assertTrue(h.machine.state.value is ConnectionState.Failed)
        assertTrue(h.logs.allText.contains("Menyambung ulang dalam 2 detik"))

        advanceTimeBy(1_999)
        runCurrent()
        assertEquals(2, h.engine.startCount)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(3, h.engine.startCount)
        assertTrue(h.machine.state.value is ConnectionState.Connected)
        assertEquals(1, h.starter.startCount)
        h.machine.disconnect()
    }

    @Test
    fun disconnectStopsAutoReconnectRetries() = runTest {
        val h = harness(settings = AppSettings(autoReconnect = true))
        h.engine.startFailuresRemaining = 5
        h.machine.connect()
        runCurrent()
        assertEquals(1, h.engine.startCount)
        h.machine.disconnect()
        advanceTimeBy(60_000)
        runCurrent()
        assertEquals(1, h.engine.startCount)
        assertEquals(ConnectionState.Disconnected, h.machine.state.value)
    }

    @Test
    fun killSwitchKeepsServiceAliveWhenEngineDrops() = runTest {
        val h = harness(settings = AppSettings(killSwitch = true, autoReconnect = false))
        h.machine.connect()
        runCurrent()
        h.engine.drop()
        runCurrent()
        val state = h.machine.state.value
        assertTrue(state is ConnectionState.Failed)
        assertTrue((state as ConnectionState.Failed).message.contains("kill switch"))
        assertEquals(0, h.starter.stopCount)
        assertEquals(1, h.starter.notificationUpdates)
        assertTrue(h.logs.allText.contains("Kill switch aktif"))

        h.machine.disconnect()
        assertEquals(1, h.starter.stopCount)
        assertEquals(ConnectionState.Disconnected, h.machine.state.value)
    }

    @Test
    fun withoutKillSwitchDropStopsService() = runTest {
        val h = harness(settings = AppSettings(killSwitch = false, autoReconnect = false))
        h.machine.connect()
        runCurrent()
        h.engine.drop()
        runCurrent()
        assertTrue(h.machine.state.value is ConnectionState.Failed)
        assertEquals(1, h.starter.stopCount)
    }

    @Test
    fun killSwitchWithAutoReconnectReconnectsWhileTunStays() = runTest {
        val h = harness(settings = AppSettings(killSwitch = true, autoReconnect = true))
        h.machine.connect()
        runCurrent()
        h.engine.drop()
        runCurrent()
        assertTrue(h.machine.state.value is ConnectionState.Failed)
        assertEquals(0, h.starter.stopCount)
        advanceTimeBy(1_000)
        runCurrent()
        assertTrue(h.machine.state.value is ConnectionState.Connected)
        assertEquals(2, h.engine.startCount)
        assertEquals(2, h.starter.startCount)
        assertEquals(0, h.starter.stopCount)
        h.machine.disconnect()
    }

    @Test
    fun toggleConnectsAndDisconnects() = runTest {
        val h = harness()
        h.machine.toggle()
        assertTrue(h.machine.state.value is ConnectionState.Connected)
        h.machine.toggle()
        assertEquals(ConnectionState.Disconnected, h.machine.state.value)
    }

    @Test
    fun missingActiveProfileFailsWithoutStuckConnecting() = runTest {
        val h = harness(profile = null)
        h.machine.connect()
        val state = h.machine.state.value
        assertTrue(state is ConnectionState.Failed)
        assertEquals("Belum ada profil aktif", (state as ConnectionState.Failed).message)
    }
}
