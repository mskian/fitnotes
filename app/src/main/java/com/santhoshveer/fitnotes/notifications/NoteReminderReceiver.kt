package com.santhoshveer.fitnotes.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.runBlocking

class NoteReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val appContext = context.applicationContext
        when (action) {
            NoteReminderScheduler.ACTION_NOTE_REMINDER -> {
                val noteId = intent.getLongExtra(NoteReminderScheduler.EXTRA_NOTE_ID, -1L)
                if (noteId > 0L) {
                    val enqueued = FitbitAlertService.enqueue(appContext, noteId)
                    if (!enqueued) {
                        val pending = goAsync()
                        Thread {
                            try {
                                runBlocking {
                                    FitbitAlertDelivery.deliverNoteAlert(
                                        context = appContext,
                                        noteId = noteId,
                                        bleTimeoutMs = 8_000L
                                    )
                                }
                            } finally {
                                pending.finish()
                            }
                        }.start()
                    }
                }
            }
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED" -> {
                val pending = goAsync()
                Thread {
                    try {
                        NoteReminderScheduler.rescheduleAllEnabled(appContext)
                    } finally {
                        pending.finish()
                    }
                }.start()
            }
        }
    }
}
