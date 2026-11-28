package com.santhoshveer.fitnotes.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.santhoshveer.fitnotes.data.FitNotesDatabase
import com.santhoshveer.fitnotes.model.FitNote
import com.santhoshveer.fitnotes.model.ReminderScheduleType
import com.santhoshveer.fitnotes.util.InputValidator
import java.util.Calendar

object NoteReminderScheduler {

    const val ACTION_NOTE_REMINDER = "com.santhoshveer.fitnotes.ACTION_NOTE_REMINDER"
    const val EXTRA_NOTE_ID = "extra_note_id"

    fun scheduleNote(context: Context, note: FitNote) {
        if (!note.notificationEnabled || note.id <= 0L) {
            cancelNote(context, note.id)
            return
        }

        val triggerAtMillis = nextTriggerMillis(note)
        if (triggerAtMillis == null) {
            cancelNote(context, note.id)
            return
        }

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pendingIntent = buildPendingIntent(context, note.id)

        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

        runCatching {
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            }
        }
    }

    fun cancelNote(context: Context, noteId: Long) {
        if (noteId <= 0L) return
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pendingIntent = buildPendingIntent(context, noteId)
        runCatching { alarmManager.cancel(pendingIntent) }
        pendingIntent.cancel()
    }

    fun rescheduleAllEnabled(context: Context) {
        val db = FitNotesDatabase(context)
        try {
            val enabled = db.getEnabledNotificationNotes()
            enabled.forEach { note ->
                if (nextTriggerMillis(note) == null && note.scheduleType == ReminderScheduleType.CUSTOM_DATE) {
                    db.disableNoteNotification(note.id)
                    cancelNote(context, note.id)
                } else {
                    scheduleNote(context, note)
                }
            }
        } finally {
            runCatching { db.close() }
        }
    }

    private fun buildPendingIntent(context: Context, noteId: Long): PendingIntent {
        val intent = Intent(context, NoteReminderReceiver::class.java).apply {
            action = ACTION_NOTE_REMINDER
            putExtra(EXTRA_NOTE_ID, noteId)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCodeFor(noteId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun requestCodeFor(noteId: Long): Int = 30000 + (noteId % 20000L).toInt()

    fun nextTriggerMillis(note: FitNote): Long? {
        val nowMillis = System.currentTimeMillis()
        val hour = note.reminderHour.coerceIn(0, 23)
        val minute = note.reminderMinute.coerceIn(0, 59)

        return when (note.scheduleType) {
            ReminderScheduleType.DAILY -> {
                val target = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, hour)
                    set(Calendar.MINUTE, minute)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                if (target.timeInMillis <= nowMillis + 1_500L) {
                    target.add(Calendar.DAY_OF_YEAR, 1)
                }
                target.timeInMillis
            }

            ReminderScheduleType.DAYS -> {
                val mask = note.reminderDaysMask and FitNote.ALL_DAYS_MASK
                if (mask == 0) return null
                for (dayOffset in 0..7) {
                    val candidate = Calendar.getInstance().apply {
                        add(Calendar.DAY_OF_YEAR, dayOffset)
                        set(Calendar.HOUR_OF_DAY, hour)
                        set(Calendar.MINUTE, minute)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }

                    val bitIndex = (candidate.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY).coerceIn(0, 6)
                    val isDaySelected = (mask and (1 shl bitIndex)) != 0
                    if (isDaySelected && candidate.timeInMillis > nowMillis + 1_500L) {
                        return candidate.timeInMillis
                    }
                }
                null
            }

            ReminderScheduleType.CUSTOM_DATE -> {
                val utcMillis = note.reminderDateMillis ?: return null
                val targetMillis = InputValidator.buildLocalTriggerFromUtcDate(utcMillis, hour, minute)
                if (targetMillis > nowMillis + 1_500L) targetMillis else null
            }
        }
    }
}
