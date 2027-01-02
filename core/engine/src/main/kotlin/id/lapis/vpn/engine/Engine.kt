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
        val appContext = context.applicationContext
        val debuggable = (appContext.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
        val knownHosts = java.io.File(appContext.filesDir, "ssh_known_hosts").absolutePath
        // Fallback loopback hanya untuk build debug; release gagal jujur bila native gagal.
        return NativeEngine(knownHostsFile = knownHosts, allowLoopbackFallback = debuggable)
    }
}
