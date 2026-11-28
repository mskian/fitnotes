package com.santhoshveer.fitnotes.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class NoteReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        when (action) {
            NoteReminderScheduler.ACTION_NOTE_REMINDER -> {
                val noteId = intent.getLongExtra(NoteReminderScheduler.EXTRA_NOTE_ID, -1L)
                if (noteId > 0L) {
                    FitbitAlertService.enqueue(context.applicationContext, noteId)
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
                        NoteReminderScheduler.rescheduleAllEnabled(context.applicationContext)
                    } finally {
                        pending.finish()
                    }
                }.start()
            }
        }
    }
}
