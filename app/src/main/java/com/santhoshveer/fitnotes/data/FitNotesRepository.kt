package com.santhoshveer.fitnotes.data

import android.content.Context
import android.content.SharedPreferences
import com.santhoshveer.fitnotes.model.FitNote
import com.santhoshveer.fitnotes.model.ReminderScheduleType
import com.santhoshveer.fitnotes.model.ThemeMode
import com.santhoshveer.fitnotes.model.VibrationPriority
import com.santhoshveer.fitnotes.notifications.NoteReminderScheduler
import com.santhoshveer.fitnotes.util.InputValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

class FitNotesRepository(context: Context) {

    private val appContext = context.applicationContext
    private val db = FitNotesDatabase(appContext)
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _totalNotesCount = MutableStateFlow(0)
    val totalNotesCount: StateFlow<Int> = _totalNotesCount.asStateFlow()

    private val _activeAlertsCount = MutableStateFlow(0)
    val activeAlertsCount: StateFlow<Int> = _activeAlertsCount.asStateFlow()

    private val _currentPageIndex = MutableStateFlow(0)
    val currentPageIndex: StateFlow<Int> = _currentPageIndex.asStateFlow()

    private val _currentPageNote = MutableStateFlow<FitNote?>(null)
    val currentPageNote: StateFlow<FitNote?> = _currentPageNote.asStateFlow()

    private val _themeMode = MutableStateFlow(loadThemeMode())
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _dynamicColor = MutableStateFlow(prefs.getBoolean(KEY_DYNAMIC_COLOR, false))
    val dynamicColor: StateFlow<Boolean> = _dynamicColor.asStateFlow()

    private val _savedDeviceName = MutableStateFlow(prefs.getString(KEY_DEVICE_NAME, null))
    val savedDeviceName: StateFlow<String?> = _savedDeviceName.asStateFlow()

    private val _savedDeviceAddress = MutableStateFlow(prefs.getString(KEY_DEVICE_ADDRESS, null))
    val savedDeviceAddress: StateFlow<String?> = _savedDeviceAddress.asStateFlow()

    private fun loadThemeMode(): ThemeMode {
        val raw = prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.key)
        return ThemeMode.entries.firstOrNull { it.key == raw } ?: ThemeMode.SYSTEM
    }

    private fun reloadPageSync(requestedPage: Int) {
        val total = runCatching { db.getNotesCount() }.getOrDefault(0)
        val active = runCatching { db.getActiveAlertsCount() }.getOrDefault(0)
        val clampedPage = if (total <= 0) 0 else requestedPage.coerceIn(0, total - 1)
        val note = if (total > 0) runCatching { db.getNoteAtPage(clampedPage) }.getOrNull() else null

        _totalNotesCount.value = total
        _activeAlertsCount.value = active
        _currentPageIndex.value = clampedPage
        _currentPageNote.value = note
    }

    suspend fun refreshNotes() = withContext(Dispatchers.IO) {
        reloadPageSync(_currentPageIndex.value)
    }

    suspend fun loadPage(pageIndex: Int) = withContext(Dispatchers.IO) {
        reloadPageSync(pageIndex)
    }

    suspend fun addNote(
        title: String,
        content: String,
        notificationEnabled: Boolean,
        scheduleType: ReminderScheduleType,
        reminderDaysMask: Int,
        reminderDateMillis: Long?,
        hour: Int,
        minute: Int,
        priority: VibrationPriority
    ): Result<FitNote> = withContext(Dispatchers.IO) {
        val textError = InputValidator.validateNoteInput(title, content)
        if (textError != null) {
            return@withContext Result.failure(IllegalArgumentException(textError))
        }
        val scheduleError = InputValidator.validateReminderSchedule(
            enabled = notificationEnabled,
            scheduleType = scheduleType,
            daysMask = reminderDaysMask,
            customDateUtcMillis = reminderDateMillis,
            hour = hour,
            minute = minute
        )
        if (scheduleError != null) {
            return@withContext Result.failure(IllegalArgumentException(scheduleError))
        }
        runCatching {
            val now = System.currentTimeMillis()
            val cleanNote = FitNote(
                id = 0L,
                title = InputValidator.sanitizeSingleLine(title, InputValidator.MAX_TITLE_LENGTH),
                content = InputValidator.sanitizeMultiLine(content, InputValidator.MAX_CONTENT_LENGTH),
                notificationEnabled = notificationEnabled,
                scheduleType = scheduleType,
                reminderDaysMask = reminderDaysMask and FitNote.ALL_DAYS_MASK,
                reminderDateMillis = if (scheduleType == ReminderScheduleType.CUSTOM_DATE) reminderDateMillis else null,
                reminderHour = hour.coerceIn(0, 23),
                reminderMinute = minute.coerceIn(0, 59),
                priority = priority,
                createdAt = now,
                updatedAt = now
            )
            val newId = db.insertNote(cleanNote)
            val persisted = cleanNote.copy(id = newId)
            if (persisted.notificationEnabled) {
                NoteReminderScheduler.scheduleNote(appContext, persisted)
            } else {
                NoteReminderScheduler.cancelNote(appContext, persisted.id)
            }
            reloadPageSync(0)
            persisted
        }
    }

    suspend fun updateNote(
        existing: FitNote,
        title: String,
        content: String,
        notificationEnabled: Boolean,
        scheduleType: ReminderScheduleType,
        reminderDaysMask: Int,
        reminderDateMillis: Long?,
        hour: Int,
        minute: Int,
        priority: VibrationPriority
    ): Result<FitNote> = withContext(Dispatchers.IO) {
        val textError = InputValidator.validateNoteInput(title, content)
        if (textError != null) {
            return@withContext Result.failure(IllegalArgumentException(textError))
        }
        val scheduleError = InputValidator.validateReminderSchedule(
            enabled = notificationEnabled,
            scheduleType = scheduleType,
            daysMask = reminderDaysMask,
            customDateUtcMillis = reminderDateMillis,
            hour = hour,
            minute = minute
        )
        if (scheduleError != null) {
            return@withContext Result.failure(IllegalArgumentException(scheduleError))
        }
        runCatching {
            val updated = existing.copy(
                title = InputValidator.sanitizeSingleLine(title, InputValidator.MAX_TITLE_LENGTH),
                content = InputValidator.sanitizeMultiLine(content, InputValidator.MAX_CONTENT_LENGTH),
                notificationEnabled = notificationEnabled,
                scheduleType = scheduleType,
                reminderDaysMask = reminderDaysMask and FitNote.ALL_DAYS_MASK,
                reminderDateMillis = if (scheduleType == ReminderScheduleType.CUSTOM_DATE) reminderDateMillis else null,
                reminderHour = hour.coerceIn(0, 23),
                reminderMinute = minute.coerceIn(0, 59),
                priority = priority,
                updatedAt = System.currentTimeMillis()
            )
            db.updateNote(updated)
            if (updated.notificationEnabled) {
                NoteReminderScheduler.scheduleNote(appContext, updated)
            } else {
                NoteReminderScheduler.cancelNote(appContext, updated.id)
            }
            reloadPageSync(0)
            updated
        }
    }

    suspend fun toggleNoteNotification(note: FitNote, enabled: Boolean): Result<FitNote> =
        updateNote(
            existing = note,
            title = note.title,
            content = note.content,
            notificationEnabled = enabled,
            scheduleType = note.scheduleType,
            reminderDaysMask = note.reminderDaysMask,
            reminderDateMillis = note.reminderDateMillis,
            hour = note.reminderHour,
            minute = note.reminderMinute,
            priority = note.priority
        )

    suspend fun deleteNote(noteId: Long): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            NoteReminderScheduler.cancelNote(appContext, noteId)
            db.deleteNote(noteId)
            reloadPageSync(_currentPageIndex.value)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.key).apply()
        _themeMode.value = mode
    }

    fun setDynamicColor(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DYNAMIC_COLOR, enabled).apply()
        _dynamicColor.value = enabled
    }

    fun savePairedDevice(name: String, address: String) {
        if (!InputValidator.isValidMacAddress(address)) return
        val cleanName = InputValidator.sanitizeSingleLine(name, 48).ifEmpty { "Fitbit Air" }
        prefs.edit()
            .putString(KEY_DEVICE_NAME, cleanName)
            .putString(KEY_DEVICE_ADDRESS, address.trim())
            .apply()
        _savedDeviceName.value = cleanName
        _savedDeviceAddress.value = address.trim()
    }

    fun getSavedDeviceAddressSync(): String? = prefs.getString(KEY_DEVICE_ADDRESS, null)

    suspend fun clearAllData(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val enabled = db.getEnabledNotificationNotes()
            enabled.forEach { NoteReminderScheduler.cancelNote(appContext, it.id) }
            db.clearAllNotes()
            prefs.edit().clear().apply()
            _totalNotesCount.value = 0
            _activeAlertsCount.value = 0
            _currentPageIndex.value = 0
            _currentPageNote.value = null
            _themeMode.value = ThemeMode.SYSTEM
            _dynamicColor.value = false
            _savedDeviceName.value = null
            _savedDeviceAddress.value = null
        }
    }

    fun close() {
        runCatching { db.close() }
    }

    companion object {
        private const val PREFS_NAME = "fitnotes_prefs"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_DYNAMIC_COLOR = "dynamic_color"
        private const val KEY_DEVICE_NAME = "saved_device_name"
        private const val KEY_DEVICE_ADDRESS = "saved_device_address"
    }
}
