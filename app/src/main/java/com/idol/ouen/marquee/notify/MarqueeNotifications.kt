package com.idol.ouen.marquee.notify

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.idol.ouen.marquee.R
import com.idol.ouen.marquee.ui.MainActivity

/**
 * 前台服务通知统一管理：适配 Android 8+ 通知渠道、Android 13+ 通知权限、
 * Android 12+ PendingIntent 不可变标志。
 */
object MarqueeNotifications {

    const val CHANNEL_WIDGET = "marquee_widget"
    const val CHANNEL_ISLAND = "marquee_island"
    const val NOTIF_WIDGET = 1001
    const val NOTIF_ISLAND = 1002

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_WIDGET) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_WIDGET,
                    context.getString(R.string.notif_channel_widget_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = context.getString(R.string.notif_channel_widget_desc)
                    setShowBadge(false)
                }
            )
        }
        if (nm.getNotificationChannel(CHANNEL_ISLAND) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ISLAND,
                    context.getString(R.string.notif_channel_island_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = context.getString(R.string.notif_channel_island_desc)
                    setShowBadge(false)
                }
            )
        }
    }

    fun build(context: Context, channelId: String, title: String, text: String): Notification {
        val openFlags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
        val openIntent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val contentIntent = PendingIntent.getActivity(
            context, channelId.hashCode(), openIntent, openFlags
        )
        return NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_marquee)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(contentIntent)
            .build()
    }
}
