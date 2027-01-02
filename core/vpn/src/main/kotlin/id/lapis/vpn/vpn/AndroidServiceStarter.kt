package id.lapis.vpn.vpn

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import id.lapis.vpn.model.AppSettings
import id.lapis.vpn.model.Profile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Implementasi Android dari VpnServiceStarter: startForegroundService + tunggu TUN established. */
class AndroidServiceStarter(private val context: Context) : VpnServiceStarter {
    private val appContext = context.applicationContext

    override suspend fun start(profile: Profile, settings: AppSettings, socksPort: Int): Result<Unit> =
        withContext(Dispatchers.IO) {
            val request = VpnRuntime.begin(profile, settings, socksPort)
            val intent = Intent(appContext, LapisVpnService::class.java).setAction(LapisVpnService.ACTION_START)
            try {
                ContextCompat.startForegroundService(appContext, intent)
            } catch (t: Throwable) {
                VpnRuntime.clear()
                return@withContext Result.failure(t)
            }
            val result = withTimeoutOrNull(ESTABLISH_TIMEOUT_MS) { request.result.await() }
                ?: Result.failure(IllegalStateException("Service VPN tidak merespons"))
            if (result.isFailure) {
                VpnRuntime.clear()
            }
            result
        }

    override suspend fun stop() {
        withContext(Dispatchers.IO) {
            VpnRuntime.clear()
            VpnRuntime.trafficSource = null
            try {
                appContext.stopService(Intent(appContext, LapisVpnService::class.java))
            } catch (_: Throwable) {
            }
        }
    }

    override fun updateNotification(status: String) {
        try {
            val intent = Intent(appContext, LapisVpnService::class.java)
                .setAction(LapisVpnService.ACTION_STATUS)
                .putExtra(LapisVpnService.EXTRA_STATUS, status)
            appContext.startService(intent)
        } catch (_: Throwable) {
        }
    }

    private companion object {
        const val ESTABLISH_TIMEOUT_MS = 10_000L
    }
}
