package com.santhoshveer.fitnotes.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.DatabaseUtils
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.santhoshveer.fitnotes.model.FitNote
import com.santhoshveer.fitnotes.model.ReminderScheduleType
import com.santhoshveer.fitnotes.model.VibrationPriority
import com.santhoshveer.fitnotes.util.InputValidator

class FitNotesDatabase(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    DB_NAME,
    null,
    DB_VERSION
) {

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
        db.enableWriteAheadLogging()
        runCatching {
            db.rawQuery("PRAGMA secure_delete = ON", null).use { it.moveToFirst() }
            db.rawQuery("PRAGMA synchronous = NORMAL", null).use { it.moveToFirst() }
            db.rawQuery("PRAGMA temp_store = MEMORY", null).use { it.moveToFirst() }
            db.rawQuery("PRAGMA cache_size = -2000", null).use { it.moveToFirst() }
            db.rawQuery("PRAGMA busy_timeout = 3000", null).use { it.moveToFirst() }
        }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_NOTES (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_TITLE TEXT NOT NULL CHECK(length($COL_TITLE) > 0 AND length($COL_TITLE) <= ${InputValidator.MAX_TITLE_LENGTH}),
                $COL_CONTENT TEXT NOT NULL DEFAULT '' CHECK(length($COL_CONTENT) <= ${InputValidator.MAX_CONTENT_LENGTH}),
                $COL_NOTIFY INTEGER NOT NULL DEFAULT 0 CHECK($COL_NOTIFY IN (0, 1)),
                $COL_SCHEDULE_TYPE TEXT NOT NULL DEFAULT 'daily',
                $COL_REMINDER_DAYS INTEGER NOT NULL DEFAULT ${FitNote.ALL_DAYS_MASK},
                $COL_REMINDER_DATE INTEGER,
                $COL_HOUR INTEGER NOT NULL DEFAULT 9 CHECK($COL_HOUR BETWEEN 0 AND 23),
                $COL_MINUTE INTEGER NOT NULL DEFAULT 0 CHECK($COL_MINUTE BETWEEN 0 AND 59),
                $COL_PRIORITY INTEGER NOT NULL DEFAULT 1 CHECK($COL_PRIORITY IN (1, 2, 3)),
                $COL_CREATED_AT INTEGER NOT NULL,
                $COL_UPDATED_AT INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_notes_updated ON $TABLE_NOTES ($COL_UPDATED_AT DESC, $COL_ID DESC)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_notes_notify ON $TABLE_NOTES ($COL_NOTIFY)"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        val existingCols = HashSet<String>()
        db.rawQuery("PRAGMA table_info($TABLE_NOTES)", null).use { cursor ->
            val nameIdx = cursor.getColumnIndex("name")
            while (cursor.moveToNext()) {
                if (nameIdx >= 0) existingCols.add(cursor.getString(nameIdx))
            }
        }
        if (COL_SCHEDULE_TYPE !in existingCols) {
            db.execSQL("ALTER TABLE $TABLE_NOTES ADD COLUMN $COL_SCHEDULE_TYPE TEXT NOT NULL DEFAULT 'daily'")
        }
        if (COL_REMINDER_DAYS !in existingCols) {
            db.execSQL("ALTER TABLE $TABLE_NOTES ADD COLUMN $COL_REMINDER_DAYS INTEGER NOT NULL DEFAULT ${FitNote.ALL_DAYS_MASK}")
        }
        if (COL_REMINDER_DATE !in existingCols) {
            db.execSQL("ALTER TABLE $TABLE_NOTES ADD COLUMN $COL_REMINDER_DATE INTEGER")
        }
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_notes_updated ON $TABLE_NOTES ($COL_UPDATED_AT DESC, $COL_ID DESC)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_notes_notify ON $TABLE_NOTES ($COL_NOTIFY)"
        )
    }

    private fun readNote(cursor: Cursor): FitNote {
        val dateIdx = cursor.getColumnIndexOrThrow(COL_REMINDER_DATE)
        val dateMillis = if (cursor.isNull(dateIdx)) null else cursor.getLong(dateIdx)
        return FitNote(
            id = cursor.getLong(cursor.getColumnIndexOrThrow(COL_ID)),
            title = cursor.getString(cursor.getColumnIndexOrThrow(COL_TITLE)),
            content = cursor.getString(cursor.getColumnIndexOrThrow(COL_CONTENT)),
            notificationEnabled = cursor.getInt(cursor.getColumnIndexOrThrow(COL_NOTIFY)) == 1,
            scheduleType = ReminderScheduleType.fromKey(cursor.getString(cursor.getColumnIndexOrThrow(COL_SCHEDULE_TYPE))),
            reminderDaysMask = cursor.getInt(cursor.getColumnIndexOrThrow(COL_REMINDER_DAYS)) and FitNote.ALL_DAYS_MASK,
            reminderDateMillis = dateMillis,
            reminderHour = cursor.getInt(cursor.getColumnIndexOrThrow(COL_HOUR)).coerceIn(0, 23),
            reminderMinute = cursor.getInt(cursor.getColumnIndexOrThrow(COL_MINUTE)).coerceIn(0, 59),
            priority = VibrationPriority.fromLevel(cursor.getInt(cursor.getColumnIndexOrThrow(COL_PRIORITY))),
            createdAt = cursor.getLong(cursor.getColumnIndexOrThrow(COL_CREATED_AT)),
            updatedAt = cursor.getLong(cursor.getColumnIndexOrThrow(COL_UPDATED_AT))
        )
    }

    fun getNotesCount(): Int {
        return DatabaseUtils.queryNumEntries(readableDatabase, TABLE_NOTES).toInt()
    }

    fun getActiveAlertsCount(): Int {
        return DatabaseUtils.queryNumEntries(
            readableDatabase,
            TABLE_NOTES,
            "$COL_NOTIFY = ?",
            arrayOf("1")
        ).toInt()
    }

    fun getNoteAtPage(pageIndex: Int): FitNote? {
        val safeOffset = pageIndex.coerceAtLeast(0)
        readableDatabase.query(
            TABLE_NOTES,
            ALL_COLUMNS,
            null,
            null,
            null,
            null,
            "$COL_UPDATED_AT DESC, $COL_ID DESC",
            "$safeOffset, 1"
        ).use { cursor ->
            return if (cursor.moveToFirst()) readNote(cursor) else null
        }
    }

    fun getNoteById(noteId: Long): FitNote? {
        readableDatabase.query(
            TABLE_NOTES,
            ALL_COLUMNS,
            "$COL_ID = ?",
            arrayOf(noteId.toString()),
            null,
            null,
            null,
            "1"
        ).use { cursor ->
            return if (cursor.moveToFirst()) readNote(cursor) else null
        }
    }

    fun getEnabledNotificationNotes(): List<FitNote> {
        val results = ArrayList<FitNote>()
        readableDatabase.query(
            TABLE_NOTES,
            ALL_COLUMNS,
            "$COL_NOTIFY = ?",
            arrayOf("1"),
            null,
            null,
            "$COL_ID ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                results.add(readNote(cursor))
            }
        }
        return results
    }

    fun insertNote(note: FitNote): Long {
        val safeTitle = InputValidator.sanitizeSingleLine(note.title, InputValidator.MAX_TITLE_LENGTH)
        val safeContent = InputValidator.sanitizeMultiLine(note.content, InputValidator.MAX_CONTENT_LENGTH)
        val values = ContentValues(11).apply {
            put(COL_TITLE, safeTitle)
            put(COL_CONTENT, safeContent)
            put(COL_NOTIFY, if (note.notificationEnabled) 1 else 0)
            put(COL_SCHEDULE_TYPE, note.scheduleType.key)
            put(COL_REMINDER_DAYS, note.reminderDaysMask and FitNote.ALL_DAYS_MASK)
            if (note.reminderDateMillis != null) {
                put(COL_REMINDER_DATE, note.reminderDateMillis)
            } else {
                putNull(COL_REMINDER_DATE)
            }
            put(COL_HOUR, note.reminderHour.coerceIn(0, 23))
            put(COL_MINUTE, note.reminderMinute.coerceIn(0, 59))
            put(COL_PRIORITY, note.priority.level.coerceIn(1, 3))
            put(COL_CREATED_AT, note.createdAt)
            put(COL_UPDATED_AT, note.updatedAt)
        }
        val db = writableDatabase
        db.beginTransactionNonExclusive()
        return try {
            val id = db.insertOrThrow(TABLE_NOTES, null, values)
            db.setTransactionSuccessful()
            id
        } finally {
            db.endTransaction()
        }
    }

    fun updateNote(note: FitNote): Int {
        val safeTitle = InputValidator.sanitizeSingleLine(note.title, InputValidator.MAX_TITLE_LENGTH)
        val safeContent = InputValidator.sanitizeMultiLine(note.content, InputValidator.MAX_CONTENT_LENGTH)
        val values = ContentValues(10).apply {
            put(COL_TITLE, safeTitle)
            put(COL_CONTENT, safeContent)
            put(COL_NOTIFY, if (note.notificationEnabled) 1 else 0)
            put(COL_SCHEDULE_TYPE, note.scheduleType.key)
            put(COL_REMINDER_DAYS, note.reminderDaysMask and FitNote.ALL_DAYS_MASK)
            if (note.reminderDateMillis != null) {
                put(COL_REMINDER_DATE, note.reminderDateMillis)
            } else {
                putNull(COL_REMINDER_DATE)
            }
            put(COL_HOUR, note.reminderHour.coerceIn(0, 23))
            put(COL_MINUTE, note.reminderMinute.coerceIn(0, 59))
            put(COL_PRIORITY, note.priority.level.coerceIn(1, 3))
            put(COL_UPDATED_AT, note.updatedAt)
        }
        val db = writableDatabase
        db.beginTransactionNonExclusive()
        return try {
            val rows = db.update(
                TABLE_NOTES,
                values,
                "$COL_ID = ?",
                arrayOf(note.id.toString())
            )
            db.setTransactionSuccessful()
            rows
        } finally {
            db.endTransaction()
        }
    }

    fun disableNoteNotification(noteId: Long) {
        val values = ContentValues(1).apply {
            put(COL_NOTIFY, 0)
        }
        val db = writableDatabase
        db.beginTransactionNonExclusive()
        try {
            db.update(TABLE_NOTES, values, "$COL_ID = ?", arrayOf(noteId.toString()))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun deleteNote(noteId: Long): Int {
        val db = writableDatabase
        db.beginTransactionNonExclusive()
        return try {
            val rows = db.delete(
                TABLE_NOTES,
                "$COL_ID = ?",
                arrayOf(noteId.toString())
            )
            db.setTransactionSuccessful()
            rows
        } finally {
            db.endTransaction()
        }
    }

    fun clearAllNotes() {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete(TABLE_NOTES, null, null)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        runCatching { db.execSQL("VACUUM") }
    }

    override fun close() {
        runCatching {
            writableDatabase.rawQuery("PRAGMA optimize", null).use { it.moveToFirst() }
        }
        super.close()
    }

    companion object {
        private const val DB_NAME = "fitnotes.db"
        private const val DB_VERSION = 3

        private const val TABLE_NOTES = "fit_notes"
        private const val COL_ID = "id"
        private const val COL_TITLE = "title"
        private const val COL_CONTENT = "content"
        private const val COL_NOTIFY = "notification_enabled"
        private const val COL_SCHEDULE_TYPE = "schedule_type"
        private const val COL_REMINDER_DAYS = "reminder_days"
        private const val COL_REMINDER_DATE = "reminder_date_millis"
        private const val COL_HOUR = "reminder_hour"
        private const val COL_MINUTE = "reminder_minute"
        private const val COL_PRIORITY = "vibration_priority"
        private const val COL_CREATED_AT = "created_at"
        private const val COL_UPDATED_AT = "updated_at"

        private val ALL_COLUMNS = arrayOf(
            COL_ID,
            COL_TITLE,
            COL_CONTENT,
            COL_NOTIFY,
            COL_SCHEDULE_TYPE,
            COL_REMINDER_DAYS,
            COL_REMINDER_DATE,
            COL_HOUR,
            COL_MINUTE,
            COL_PRIORITY,
            COL_CREATED_AT,
            COL_UPDATED_AT
        )
    }
}
