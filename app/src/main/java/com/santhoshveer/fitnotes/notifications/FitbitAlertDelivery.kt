package com.santhoshveer.fitnotes.notifications

import android.content.Context
import com.santhoshveer.fitnotes.ble.FitbitBleManager
import com.santhoshveer.fitnotes.data.FitNotesDatabase
import com.santhoshveer.fitnotes.data.FitNotesRepository
import com.santhoshveer.fitnotes.model.ReminderScheduleType
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

object FitbitAlertDelivery {

    private val deliveryMutex = Mutex()

    suspend fun deliverNoteAlert(
        context: Context,
        noteId: Long,
        bleTimeoutMs: Long? = null
    ) = deliveryMutex.withLock {
        val appContext = context.applicationContext
        val db = FitNotesDatabase(appContext)
        val repo = FitNotesRepository(appContext)
        val bleManager = FitbitBleManager(appContext)
        try {
            val note = db.getNoteById(noteId)
            if (note != null && note.notificationEnabled) {
                val savedAddr = repo.getSavedDeviceAddressSync()
                val bandDelivered = if (bleTimeoutMs != null) {
                    withTimeoutOrNull(bleTimeoutMs) {
                        bleManager.sendVibration(
                            priority = note.priority,
                            preferredAddress = savedAddr,
                            disconnectAfter = true
                        )
                    }?.isSuccess == true
                } else {
                    bleManager.sendVibration(
                        priority = note.priority,
                        preferredAddress = savedAddr,
                        disconnectAfter = true
                    ).isSuccess
                }

                NotificationHelper.postNoteNotification(
                    context = appContext,
                    noteId = note.id,
                    title = note.title,
                    body = note.content,
                    priority = note.priority,
                    bandDelivered = bandDelivered
                )

                if (note.scheduleType == ReminderScheduleType.CUSTOM_DATE) {
                    db.disableNoteNotification(note.id)
                    NoteReminderScheduler.cancelNote(appContext, note.id)
                } else {
                    NoteReminderScheduler.scheduleNote(appContext, note)
                }
            }
        } finally {
            withContext(NonCancellable) {
                runCatching { bleManager.disconnect() }
            }
            runCatching { db.close() }
            runCatching { repo.close() }
        }
    }
}
