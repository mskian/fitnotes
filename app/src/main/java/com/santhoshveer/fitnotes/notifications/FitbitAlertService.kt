package com.santhoshveer.fitnotes.notifications

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import com.santhoshveer.fitnotes.ble.FitbitBleManager
import com.santhoshveer.fitnotes.data.FitNotesDatabase
import com.santhoshveer.fitnotes.data.FitNotesRepository
import com.santhoshveer.fitnotes.model.ReminderScheduleType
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
            val db = FitNotesDatabase(applicationContext)
            val repo = FitNotesRepository(applicationContext)
            val bleManager = FitbitBleManager(applicationContext)
            try {
                val note = db.getNoteById(noteId)
                if (note != null && note.notificationEnabled) {
                    val savedAddr = repo.getSavedDeviceAddressSync()
                    val bandResult = bleManager.sendVibration(
                        priority = note.priority,
                        preferredAddress = savedAddr,
                        disconnectAfter = true
                    )
                    NotificationHelper.postNoteNotification(
                        context = applicationContext,
                        noteId = note.id,
                        title = note.title,
                        body = note.content,
                        priority = note.priority,
                        bandDelivered = bandResult.isSuccess
                    )
                    if (note.scheduleType == ReminderScheduleType.CUSTOM_DATE) {
                        db.disableNoteNotification(note.id)
                        NoteReminderScheduler.cancelNote(applicationContext, note.id)
                    } else {
                        NoteReminderScheduler.scheduleNote(applicationContext, note)
                    }
                }
            } finally {
                runCatching { bleManager.disconnect() }
                runCatching { db.close() }
                runCatching { repo.close() }
                if (startedForeground) {
                    runCatching {
                        ServiceCompat.stopForeground(this@FitbitAlertService, ServiceCompat.STOP_FOREGROUND_REMOVE)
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
        fun enqueue(context: Context, noteId: Long) {
            val intent = Intent(context, FitbitAlertService::class.java).apply {
                putExtra(NoteReminderScheduler.EXTRA_NOTE_ID, noteId)
            }
            runCatching {
                context.startForegroundService(intent)
            }.onFailure {
                val db = FitNotesDatabase(context)
                try {
                    val note = db.getNoteById(noteId)
                    if (note != null && note.notificationEnabled) {
                        NotificationHelper.postNoteNotification(
                            context = context,
                            noteId = note.id,
                            title = note.title,
                            body = note.content,
                            priority = note.priority,
                            bandDelivered = false
                        )
                        if (note.scheduleType == ReminderScheduleType.CUSTOM_DATE) {
                            db.disableNoteNotification(note.id)
                            NoteReminderScheduler.cancelNote(context, note.id)
                        } else {
                            NoteReminderScheduler.scheduleNote(context, note)
                        }
                    }
                } finally {
                    runCatching { db.close() }
                }
            }
        }
    }
}
