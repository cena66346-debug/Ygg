package com.minimal.countdown.notification

import android.Manifest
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
import com.minimal.countdown.MainActivity
import com.minimal.countdown.R
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

object NotificationHelper {

    const val CHANNEL_ID = "countdown_ongoing_channel"
    private const val NOTIFICATION_ID = 1001

    fun formatCountdownTitle(daysLeft: Long, eventName: String): String {
        val unit = if (daysLeft == 1L) "day" else "days"
        return "$daysLeft $unit left until $eventName"
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Active Countdown",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Persistent daily countdown notification"
                setShowBadge(false)
                enableLights(false)
                enableVibration(false)
            }
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun showOrUpdateNotification(
        context: Context,
        eventName: String,
        daysLeft: Long,
        targetDate: LocalDate
    ) {
        if (daysLeft <= 0L) {
            cancelNotification(context)
            return
        }

        if (!hasNotificationPermission(context)) {
            return
        }

        ensureChannel(context)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = formatCountdownTitle(daysLeft, eventName)
        val formattedDate = targetDate.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_countdown_notification)
            .setContentTitle(title)
            .setContentText("Target date: $formattedDate")
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(pendingIntent)
            .build()

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }

    fun cancelNotification(context: Context) {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }
}
