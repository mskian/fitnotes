package com.santhoshveer.fitnotes.notifications

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import com.santhoshveer.fitnotes.util.PermissionHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class FitbitAlertService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val noteId = intent?.getLongExtra(NoteReminderScheduler.EXTRA_NOTE_ID, -1L) ?: -1L
        if (noteId <= 0L) {
            stopSelf(startId)
            return START_NOT_STICKY
        }

        val notification = NotificationHelper.buildDeliveryForegroundNotification(
            applicationContext,
            "Sending reminder to your Fitbit Air…"
        )

        val startedForeground = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceCompat.startForeground(
                    this,
                    NotificationHelper.FOREGROUND_SERVICE_NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
                )
            } else {
                startForeground(NotificationHelper.FOREGROUND_SERVICE_NOTIFICATION_ID, notification)
            }
            true
        }.getOrDefault(false)

        serviceScope.launch {
            try {
                FitbitAlertDelivery.deliverNoteAlert(applicationContext, noteId)
            } finally {
                if (startedForeground) {
                    runCatching {
                        ServiceCompat.stopForeground(
                            this@FitbitAlertService,
                            ServiceCompat.STOP_FOREGROUND_REMOVE
                        )
                    }
                }
                stopSelf(startId)
            }
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        fun enqueue(context: Context, noteId: Long): Boolean {
            if (noteId <= 0L) return false
            val appContext = context.applicationContext
            val intent = Intent(appContext, FitbitAlertService::class.java).apply {
                putExtra(NoteReminderScheduler.EXTRA_NOTE_ID, noteId)
            }

            if (PermissionHelper.hasBluetoothPermissions(appContext)) {
                val startedFgs = runCatching {
                    appContext.startForegroundService(intent)
                    true
                }.getOrDefault(false)
                if (startedFgs) {
                    return true
                }
            }

            return FitbitAlertJobService.schedule(appContext, noteId)
        }
    }
}
