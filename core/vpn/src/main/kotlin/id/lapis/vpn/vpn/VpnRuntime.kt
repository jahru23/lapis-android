package id.lapis.vpn.vpn

import id.lapis.vpn.model.AppSettings
import id.lapis.vpn.model.LogLevel
import id.lapis.vpn.model.Profile
import kotlinx.coroutines.CompletableDeferred

/**
 * Jembatan satu proses antara VpnController/AndroidServiceStarter dan LapisVpnService.
 * Service tidak punya repository; konfigurasi sesi aktif diletakkan di sini sebelum
 * startForegroundService dan hasil establish() dikembalikan lewat CompletableDeferred.
 */
object VpnRuntime {
    class StartRequest(
        val profile: Profile,
        val settings: AppSettings,
        val socksPort: Int,
        val result: CompletableDeferred<Result<Unit>> = CompletableDeferred(),
    )

    @Volatile
    var pending: StartRequest? = null

    /** Callback log dari service (mis. peringatan fallback tun2socks) ke LogRepository. */
    @Volatile
    var logSink: ((LogLevel, String) -> Unit)? = null

    /** Sumber statistik traffic dari TUN (hev TProxyGetStats), diisi LapisVpnService saat TUN aktif. */
    @Volatile
    var trafficSource: (() -> TrafficSnapshot?)? = null

    /** Dipanggil saat pengguna menekan aksi "Putuskan" di notifikasi. */
    @Volatile
    var onStopRequested: (() -> Unit)? = null

    fun begin(profile: Profile, settings: AppSettings, socksPort: Int): StartRequest {
        val request = StartRequest(profile, settings, socksPort)
        pending = request
        return request
    }

    fun clear() {
        pending = null
    }

    fun log(level: LogLevel, message: String) {
        try {
            logSink?.invoke(level, message)
        } catch (_: Throwable) {
        }
    }
}
