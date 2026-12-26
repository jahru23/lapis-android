package id.lapis.vpn.engine

import android.content.Context
import id.lapis.vpn.model.AppSettings
import id.lapis.vpn.model.LogEntry
import id.lapis.vpn.model.LogLevel
import id.lapis.vpn.model.Profile
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Kontrak engine. Implementasi native ada di Workstream E (dibungkus dari AAR Go);
 * LoopbackEngine hanya fallback agar UI tetap berjalan saat AAR belum tersedia.
 */
interface Engine {
    val running: StateFlow<Boolean>
    val logs: SharedFlow<LogEntry>
    val socksPort: Int
    suspend fun start(profile: Profile, settings: AppSettings): Result<Unit>
    suspend fun stop()
}

object EngineProvider {
    fun create(@Suppress("UNUSED_PARAMETER") context: Context): Engine = LoopbackEngine()
}

class LoopbackEngine : Engine {
    private val _running = MutableStateFlow(false)
    override val running: StateFlow<Boolean> = _running.asStateFlow()
    private val _logs = MutableSharedFlow<LogEntry>(extraBufferCapacity = 64)
    override val logs: SharedFlow<LogEntry> = _logs.asSharedFlow()
    override var socksPort: Int = 0
        private set

    override suspend fun start(profile: Profile, settings: AppSettings): Result<Unit> {
        _running.value = true
        _logs.tryEmit(LogEntry(System.currentTimeMillis(), LogLevel.INFO, "engine", "Engine native belum tersedia · mode loopback"))
        return Result.success(Unit)
    }

    override suspend fun stop() {
        _running.value = false
    }
}
