package com.bandnav.app.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.bandnav.app.MainActivity
import com.bandnav.app.R
import com.bandnav.app.core.BandNotificationPayload
import java.util.concurrent.atomic.AtomicInteger

object BandNotificationDispatcher {
    const val CHANNEL_SILENT = "bandnav_nav_silent"
    const val CHANNEL_BAND_ALERT = "bandnav_band_alerts"
    const val CHANNEL_CALL_BRIDGE = "bandnav_call_bridge"

    const val ID_ONGOING = 1001
    private const val ID_ALERT_FIXED = 2001
    private const val ID_CALL_FIXED = 3001
    private val rollingAlertId = AtomicInteger(2100)

    private val BAND_VIBRATION = longArrayOf(0, 220, 110, 220)

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val silent = NotificationChannel(
            CHANNEL_SILENT,
            context.getString(R.string.channel_nav_silent_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.channel_nav_silent_desc)
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }

        val bandAlerts = NotificationChannel(
            CHANNEL_BAND_ALERT,
            context.getString(R.string.channel_band_alert_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.channel_band_alert_desc)
            enableVibration(true)
            vibrationPattern = BAND_VIBRATION
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setShowBadge(true)
        }

        val callBridge = NotificationChannel(
            CHANNEL_CALL_BRIDGE,
            context.getString(R.string.channel_call_bridge_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.channel_call_bridge_desc)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 350, 200, 350)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        nm.createNotificationChannel(silent)
        nm.createNotificationChannel(bandAlerts)
        nm.createNotificationChannel(callBridge)
    }

    fun buildOngoingNotification(
        context: Context,
        title: String,
        body: String,
        isSimulation: Boolean
    ): Notification {
        ensureChannels(context)
        val openIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            context,
            1,
            Intent(context, NavigationService::class.java).apply {
                action = NavigationService.ACTION_STOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val prefix = if (isSimulation) "[Simulasi] " else ""
        return NotificationCompat.Builder(context, CHANNEL_SILENT)
            .setSmallIcon(R.drawable.ic_stat_nav)
            .setContentTitle("$prefix$title")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setContentIntent(openIntent)
            .addAction(0, "Stop", stopIntent)
            .build()
    }

    fun postBandAlert(
        context: Context,
        payload: BandNotificationPayload,
        autoDismissPrevious: Boolean
    ): Boolean {
        if (!canPostNotifications(context)) return false
        ensureChannels(context)

        val nm = NotificationManagerCompat.from(context)
        val channel = if (payload.isCall) CHANNEL_CALL_BRIDGE else CHANNEL_BAND_ALERT
        val notifId = when {
            payload.isCall -> ID_CALL_FIXED
            autoDismissPrevious -> {
                nm.cancel(ID_ALERT_FIXED)
                ID_ALERT_FIXED
            }
            else -> {
                val next = rollingAlertId.incrementAndGet()
                if (next > 2150) rollingAlertId.set(2100)
                next
            }
        }

        val openIntent = PendingIntent.getActivity(
            context,
            2,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_nav)
            .setContentTitle(payload.title)
            .setContentText(payload.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(payload.body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(
                if (payload.isCall) NotificationCompat.CATEGORY_CALL
                else NotificationCompat.CATEGORY_NAVIGATION
            )
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .setVibrate(if (payload.shouldVibrate) BAND_VIBRATION else null)
            .setWhen(System.currentTimeMillis())
            .setShowWhen(true)
            .setContentIntent(openIntent)
            .build()

        return try {
            nm.notify(notifId, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun clearAlertCards(context: Context) {
        val nm = NotificationManagerCompat.from(context)
        nm.cancel(ID_ALERT_FIXED)
        nm.cancel(ID_ONGOING)
    }

    fun canPostNotifications(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }
}
