package com.santhoshveer.fitnotes.notifications

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.santhoshveer.fitnotes.MainActivity
import com.santhoshveer.fitnotes.R
import com.santhoshveer.fitnotes.model.VibrationPriority
import com.santhoshveer.fitnotes.util.PermissionHelper

object NotificationHelper {
    const val CHANNEL_NOTE_ALERTS = "fitnotes_note_alerts"
    const val CHANNEL_BLE_DELIVERY = "fitnotes_ble_delivery"
    const val FOREGROUND_SERVICE_NOTIFICATION_ID = 41001
    private const val TEST_NOTIFICATION_ID = 41099
    private const val NOTIFICATION_ACCENT_COLOR = 0xFF0E6E6E.toInt()

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        val alertsChannel = NotificationChannel(
            CHANNEL_NOTE_ALERTS,
            "Note Reminders",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Scheduled note reminders paired with Fitbit vibration alerts"
            enableVibration(false)
        }

        val deliveryChannel = NotificationChannel(
            CHANNEL_BLE_DELIVERY,
            "Band Vibration Delivery",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Shown briefly while sending a vibration to your Fitbit band"
            setShowBadge(false)
        }

        manager.createNotificationChannel(alertsChannel)
        manager.createNotificationChannel(deliveryChannel)
    }

    fun buildDeliveryForegroundNotification(context: Context, noteTitle: String): Notification {
        ensureChannels(context)
        return NotificationCompat.Builder(context, CHANNEL_BLE_DELIVERY)
            .setSmallIcon(R.drawable.ic_stat_fitnotes)
            .setColor(NOTIFICATION_ACCENT_COLOR)
            .setContentTitle("Sending buzz to Fitbit")
            .setContentText(noteTitle.ifBlank { "Delivering your scheduled reminder…" })
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    @SuppressLint("MissingPermission")
    fun postTestNotification(
        context: Context,
        priority: VibrationPriority
    ): Result<Unit> {
        if (!PermissionHelper.hasNotificationPermission(context)) {
            return Result.failure(SecurityException("Notifications permission is turned off."))
        }
        ensureChannels(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            TEST_NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val buzzText = "${priority.pulses} ${if (priority.pulses == 1) "buzz" else "buzzes"}"
        val bodyText = "Notifications are working properly (${priority.label} priority • $buzzText)."

        val notification = NotificationCompat.Builder(context, CHANNEL_NOTE_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_fitnotes)
            .setColor(NOTIFICATION_ACCENT_COLOR)
            .setContentTitle("FitNotes Test Notification")
            .setContentText(bodyText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(TEST_NOTIFICATION_ID, notification)
        }
    }

    @SuppressLint("MissingPermission")
    fun postNoteNotification(
        context: Context,
        noteId: Long,
        title: String,
        body: String,
        priority: VibrationPriority,
        bandDelivered: Boolean
    ) {
        if (!PermissionHelper.hasNotificationPermission(context)) return
        ensureChannels(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            noteId.toInt(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val buzzText = "${priority.pulses} ${if (priority.pulses == 1) "buzz" else "buzzes"}"
        val statusSuffix = if (bandDelivered) {
            "Fitbit buzzed ($buzzText)"
        } else {
            "Fitbit band could not be reached"
        }

        val displayBody = if (body.isNotBlank()) "$body\n$statusSuffix" else statusSuffix

        val notification = NotificationCompat.Builder(context, CHANNEL_NOTE_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_fitnotes)
            .setColor(NOTIFICATION_ACCENT_COLOR)
            .setContentTitle(title.ifBlank { "FitNotes Reminder" })
            .setContentText(body.ifBlank { statusSuffix })
            .setStyle(NotificationCompat.BigTextStyle().bigText(displayBody))
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setPriority(
                when (priority) {
                    VibrationPriority.HIGH -> NotificationCompat.PRIORITY_HIGH
                    VibrationPriority.MEDIUM -> NotificationCompat.PRIORITY_DEFAULT
                    VibrationPriority.LOW -> NotificationCompat.PRIORITY_LOW
                }
            )
            .build()

        runCatching {
            NotificationManagerCompat.from(context)
                .notify(20000 + (noteId % 10000L).toInt(), notification)
        }
    }
}
