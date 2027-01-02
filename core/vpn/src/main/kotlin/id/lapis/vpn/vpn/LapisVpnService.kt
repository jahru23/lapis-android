package id.lapis.vpn.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import id.lapis.vpn.model.LogLevel

/**
 * VpnService foreground Lapis.
 *
 * - Membangun TUN: IPv4 10.10.0.2/30 + route 0.0.0.0/0, IPv6 fd00::2/126 + route ::/0
 *   (bila didukung), DNS 1.1.1.1 / 1.0.0.1, setMetered(false), setSession("Lapis"),
 *   setBlocking(false), addDisallowedApplication(packageName).
 * - Menjalankan Tun2Socks (hev-socks5-tunnel via JNI; fallback NoopTun2Socks).
 * - Fail-closed: bila engine putus dan killSwitch aktif, service ini sengaja TIDAK
 *   dihentikan oleh VpnController sehingga TUN tetap berdiri sampai pengguna disconnect.
 */
class LapisVpnService : VpnService() {
    private var tunPfd: ParcelFileDescriptor? = null
    private var tun2socks: Tun2Socks? = null

    @Volatile
    private var foregroundStarted = false

    @Volatile
    private var currentStatus = "Menyambung"

    @Volatile
    private var currentProfileName = "Vexo Tunnel"

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                cleanupTunnel()
                stopForegroundCompat()
                stopSelf()
                try {
                    VpnRuntime.onStopRequested?.invoke()
                } catch (_: Throwable) {
                }
                return START_NOT_STICKY
            }
            ACTION_STATUS -> {
                currentStatus = intent.getStringExtra(EXTRA_STATUS) ?: currentStatus
                updateNotification()
                return START_NOT_STICKY
            }
            else -> {
                val request = VpnRuntime.pending
                if (request == null) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                currentProfileName = request.profile.name
                currentStatus = "Menyambung"
                startForegroundCompat(buildNotification(currentStatus, currentProfileName))
                val result = try {
                    startTunnel(request.socksPort)
                } catch (t: Throwable) {
                    Result.failure(t)
                }
                if (result.isSuccess) {
                    currentStatus = "Terhubung"
                    updateNotification()
                    request.result.complete(Result.success(Unit))
                } else {
                    cleanupTunnel()
                    val error = result.exceptionOrNull() ?: IllegalStateException("TUN gagal dibuat")
                    VpnRuntime.log(LogLevel.ERROR, "TUN gagal dibuat: ${error.message ?: error.javaClass.simpleName}")
                    request.result.complete(Result.failure(error))
                    stopForegroundCompat()
                    stopSelf()
                }
                return START_NOT_STICKY
            }
        }
    }

    override fun onDestroy() {
        cleanupTunnel()
        super.onDestroy()
    }

    private fun startTunnel(socksPort: Int): Result<Unit> {
        cleanupTunnel()
        val builder = Builder()
            .setSession("Vexo Tunnel")
            .setMetered(false)
            .setBlocking(false)
            .addAddress("10.10.0.2", 30)
            .addRoute("0.0.0.0/0", 0)
            .addDnsServer("1.1.1.1")
            .addDnsServer("1.0.0.1")
        try {
            builder.addAddress("fd00::2", 126)
            builder.addRoute("::/0", 0)
        } catch (_: Throwable) {
            // perangkat tanpa dukungan IPv6 pada VpnService
        }
        try {
            builder.addDisallowedApplication(packageName)
        } catch (_: Exception) {
            // NameNotFoundException: paket sendiri tidak ditemukan (jarang)
        }
        val pfd = builder.establish() ?: error("establish() mengembalikan null")
        tunPfd = pfd

        val t2s = Tun2SocksProvider.create(applicationContext)
        tun2socks = t2s
        val started = try {
            t2s.start(pfd.fd, socksPort)
        } catch (t: Throwable) {
            VpnRuntime.log(LogLevel.ERROR, "Tun2Socks error: ${t.message ?: t.javaClass.simpleName}")
            false
        }
        if (!started) {
            // Termasuk NoopTun2Socks (hev tidak tersedia): jangan pernah lapor "Terhubung"
            // bila paket tidak diteruskan.
            cleanupTunnel()
            return Result.failure(IllegalStateException("hev-socks5-tunnel tidak tersedia atau gagal dimulai"))
        }
        VpnRuntime.trafficSource = { tun2socks?.stats() }
        VpnRuntime.log(LogLevel.INFO, "TUN aktif · ${t2s.name} → SOCKS5 127.0.0.1:$socksPort")
        return Result.success(Unit)
    }

    private fun cleanupTunnel() {
        VpnRuntime.trafficSource = null
        val t2s = tun2socks
        tun2socks = null
        try {
            t2s?.stop()
        } catch (_: Throwable) {
        }
        val pfd = tunPfd
        tunPfd = null
        try {
            pfd?.close()
        } catch (_: Throwable) {
        }
    }

    private fun ensureChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Vexo Tunnel",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Status koneksi VPN Vexo Tunnel"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(status: String, profileName: String): Notification {
        val stopIntent = Intent(this, LapisVpnService::class.java).setAction(ACTION_STOP)
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle("Vexo Tunnel · $status")
            .setContentText(profileName)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, android.R.drawable.ic_menu_close_clear_cancel),
                    "Putuskan",
                    stopPending,
                ).build(),
            )
        packageManager.getLaunchIntentForPackage(packageName)?.let { launch ->
            val contentPending = PendingIntent.getActivity(
                this,
                2,
                launch,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.setContentIntent(contentPending)
        }
        return builder.build()
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        foregroundStarted = true
    }

    private fun updateNotification() {
        if (!foregroundStarted) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        try {
            manager.notify(NOTIFICATION_ID, buildNotification(currentStatus, currentProfileName))
        } catch (_: Throwable) {
        }
    }

    private fun stopForegroundCompat() {
        try {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } catch (_: Throwable) {
        }
        foregroundStarted = false
    }

    companion object {
        const val CHANNEL_ID = "lapis"
        const val NOTIFICATION_ID = 1001
        const val ACTION_START = "id.lapis.vpn.action.START"
        const val ACTION_STOP = "id.lapis.vpn.action.STOP"
        const val ACTION_STATUS = "id.lapis.vpn.action.STATUS"
        const val EXTRA_STATUS = "status"
    }
}
