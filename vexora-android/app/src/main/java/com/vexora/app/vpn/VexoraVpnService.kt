package com.vexora.app.vpn

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.Process
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.vexora.app.R
import com.vexora.app.data.NetSpeed
import com.vexora.app.data.TraceLog
import com.vexora.app.data.VpnPrefs

class VexoraVpnService : VpnService() {

    private var core: LibboxCore? = null
    private var blackhole: ParcelFileDescriptor? = null
    private var connectedOnce = false
    private var serverName = ""
    private val handler = Handler(Looper.getMainLooper())
    private var tickerRunning = false

    private val ticker = object : Runnable {
        override fun run() {
            if (!tickerRunning) return
            updateNotification()
            handler.postDelayed(this, TICK_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.vpn_channel_name),
            NotificationManager.IMPORTANCE_LOW
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                serverName = intent.getStringExtra(EXTRA_NAME).orEmpty()
                startTunnel(intent.getStringExtra(EXTRA_CONFIG).orEmpty())
            }
            ACTION_STOP -> stopTunnel()
        }
        return START_NOT_STICKY
    }

    private fun startTunnel(config: String) {
        startForegroundCompat()
        cleanup()
        val c = LibboxCore(this)
        core = c
        // The core can block while it connects, so it starts on a background thread.
        Thread {
            val ok = runCatching { c.start(config) }
                .onFailure { TraceLog.log(this, "core error: ${it.stackTraceToString().take(900)}") }
                .getOrDefault(false)
            TraceLog.log(this, "core result: $ok")
            if (ok) {
                connectedOnce = true
                closeBlackhole()
                VpnStateBus.publish(this, VpnState.Connected)
                handler.post { startTicker() }
            } else {
                failWith()
            }
        }.start()
    }

    private fun cleanup() {
        stopTicker()
        core?.let { runCatching { it.stop() } }
        core = null
    }

    private fun failWith() {
        cleanup()
        val keepBlocked = connectedOnce && VpnPrefs.killSwitch(this)
        connectedOnce = false
        VpnStateBus.publish(this, VpnState.EngineUnavailable)
        if (keepBlocked && startBlackhole()) {
            // Kill switch: the VPN interface stays up with no working tunnel, so traffic is dropped.
            return
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        scheduleProcessExit()
    }

    private fun startBlackhole(): Boolean = runCatching {
        val pfd = Builder()
            .setSession("VEXORA kill switch")
            .setMtu(1500)
            .addAddress("172.19.0.1", 30)
            .addRoute("0.0.0.0", 0)
            .addAddress("fdfe:dcba:9876::1", 126)
            .addRoute("::", 0)
            .establish()
        closeBlackhole()
        blackhole = pfd
        pfd != null
    }.getOrDefault(false)

    private fun closeBlackhole() {
        blackhole?.close()
        blackhole = null
    }

    private fun stopTunnel() {
        cleanup()
        closeBlackhole()
        connectedOnce = false
        VpnStateBus.publish(this, VpnState.Disconnected)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        scheduleProcessExit()
    }

    private fun startTicker() {
        if (tickerRunning) return
        tickerRunning = true
        NetSpeed.reset()
        NetSpeed.delta()
        handler.postDelayed(ticker, TICK_MS)
    }

    private fun stopTicker() {
        tickerRunning = false
        handler.removeCallbacks(ticker)
    }

    /** Refreshes the notification with the server name and the current speed. */
    private fun updateNotification() {
        val (down, up) = NetSpeed.delta() ?: (0L to 0L)
        val seconds = TICK_MS / 1000.0
        val text = "↓ ${rate((down / seconds).toLong())}   ↑ ${rate((up / seconds).toLong())}"
        val title = if (serverName.isNotBlank()) "${getString(R.string.app_name)} • $serverName" else getString(R.string.app_name)
        getSystemService(NotificationManager::class.java).notify(NOTIF_ID, buildNotification(title, text))
    }

    private fun rate(bytesPerSecond: Long): String = when {
        bytesPerSecond >= 1024L * 1024L -> String.format("%.2f MB/s", bytesPerSecond / 1048576.0)
        bytesPerSecond >= 1024L -> String.format("%.1f KB/s", bytesPerSecond / 1024.0)
        else -> "$bytesPerSecond B/s"
    }

    private fun buildNotification(title: String, text: String) =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_stat_vexora)
            .setColor(0xFFE0202C.toInt())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                getString(R.string.notif_disconnect),
                stopPendingIntent()
            )
            .build()

    private fun stopPendingIntent(): PendingIntent {
        val intent = Intent(this, VexoraVpnService::class.java).setAction(ACTION_STOP)
        return PendingIntent.getService(this, 1, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun startForegroundCompat() {
        val notification = buildNotification(getString(R.string.app_name), getString(R.string.vpn_notification_text))
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    override fun onRevoke() {
        stopTunnel()
    }

    override fun onDestroy() {
        cleanup()
        closeBlackhole()
        super.onDestroy()
    }

    /** The next connection starts in a fresh process, so the native core is never restarted in the same one. */
    private fun scheduleProcessExit() {
        handler.postDelayed({ Process.killProcess(Process.myPid()) }, 800)
    }

    companion object {
        private const val CHANNEL_ID = "vexora_vpn"
        private const val NOTIF_ID = 1
        private const val TICK_MS = 2000L
        private const val ACTION_START = "com.vexora.app.action.START"
        private const val ACTION_STOP = "com.vexora.app.action.STOP"
        private const val EXTRA_CONFIG = "config"
        private const val EXTRA_NAME = "name"

        fun start(context: Context, config: String, name: String = "") {
            val intent = Intent(context, VexoraVpnService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_CONFIG, config)
                .putExtra(EXTRA_NAME, name)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.startService(Intent(context, VexoraVpnService::class.java).setAction(ACTION_STOP))
        }
    }
}
