package id.lapis.vpn.engine

import android.content.Context
import id.lapis.vpn.model.AppSettings
import id.lapis.vpn.model.LogEntry
import id.lapis.vpn.model.Profile
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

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

/** Sumber angka lalu lintas kumulatif (byte) untuk statistik sesi; opsional. */
interface TrafficMeter {
    fun totalBytes(): Long
}

object EngineProvider {
    fun create(context: Context): Engine {
        if (NativeEngine.isAvailable()) {
            return NativeEngine()
        }
        return LoopbackEngine()
    }
}
