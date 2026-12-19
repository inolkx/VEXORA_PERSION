package com.vexora.app.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.vexora.app.MainActivity
import com.vexora.app.R

/** Warns about subscriptions that are about to expire, have expired, or are almost out of data. */
object ExpiryAlerts {
    private const val CHANNEL_ID = "vexora_alerts"
    private const val SOON_DAYS = 3
    private const val LOW_DATA_FRACTION = 0.10
    private const val LOW_DATA_MIN_BYTES = 500L * 1024L * 1024L

    /** Each kind of alert is shown at most once a day for each subscription. */
    fun check(context: Context, subs: List<Subscription>) {
        if (subs.isEmpty()) return
        val now = System.currentTimeMillis() / 1000
        val today = now / 86400
        val prefs = context.getSharedPreferences("vexora_alerts", Context.MODE_PRIVATE)
        for (sub in subs) {
            val messages = mutableListOf<Pair<String, String>>()
            if (sub.expire in 1..now) {
                messages.add("expired" to context.getString(R.string.alert_expired, sub.name))
            } else if (sub.expire > now) {
                val days = ((sub.expire - now) / 86400).toInt()
                if (days <= SOON_DAYS) {
                    messages.add("soon" to context.getString(R.string.alert_expiring, sub.name, days))
                }
            }
            if (sub.total > 0) {
                val remaining = (sub.total - sub.upload - sub.download).coerceAtLeast(0L)
                val limit = maxOf((sub.total * LOW_DATA_FRACTION).toLong(), LOW_DATA_MIN_BYTES)
                if (remaining <= limit) {
                    messages.add("data" to context.getString(R.string.alert_low_data, sub.name, sizeText(remaining)))
                }
            }
            for ((type, text) in messages) {
                val key = "${sub.id}:$type"
                if (prefs.getLong(key, -1L) == today) continue
                if (show(context, key.hashCode(), text)) {
                    prefs.edit().putLong(key, today).apply()
                }
            }
        }
    }

    private fun show(context: Context, id: Int, text: String): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, context.getString(R.string.alert_channel), NotificationManager.IMPORTANCE_DEFAULT)
        )
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_vexora)
            .setColor(0xFFE0202C.toInt())
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        manager.notify(id, notification)
        return true
    }

    private fun sizeText(bytes: Long): String = when {
        bytes >= 1024L * 1024L * 1024L -> String.format("%.2f GB", bytes / 1073741824.0)
        bytes >= 1024L * 1024L -> String.format("%.0f MB", bytes / 1048576.0)
        else -> "$bytes B"
    }
}
