package com.santhoshveer.fitnotes.util

import com.santhoshveer.fitnotes.model.FitNote
import com.santhoshveer.fitnotes.model.ReminderScheduleType
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object InputValidator {
    const val MAX_TITLE_LENGTH = 80
    const val MAX_CONTENT_LENGTH = 500

    private val MAC_REGEX = Regex("""^([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}$""")
    private val HTML_TAG_REGEX = Regex("""<[^>]*>""")
    private val SCRIPT_BLOCK_REGEX = Regex("""(?is)<(script|style|iframe|object|embed)[^>]*>.*?</\1>""")
    private val DANGEROUS_SCHEME_REGEX = Regex("""(?i)\b(javascript|vbscript|data\s*:\s*text/html)\s*:""")
    private val INLINE_EVENT_REGEX = Regex("""(?i)\bon[a-z]{2,20}\s*=""")

    private val DAY_SHORT_NAMES = arrayOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")

    private fun stripUnsafeMarkupAndBidi(raw: String): String {
        var text = raw.replace("\u0000", "")
        text = SCRIPT_BLOCK_REGEX.replace(text, "")
        text = HTML_TAG_REGEX.replace(text, "")
        text = DANGEROUS_SCHEME_REGEX.replace(text, "")
        text = INLINE_EVENT_REGEX.replace(text, "")
        return buildString(text.length) {
            for (ch in text) {
                val code = ch.code
                val isBidiOrZeroWidth = (code in 0x200B..0x200F) ||
                    (code in 0x202A..0x202E) ||
                    (code in 0x2066..0x2069) ||
                    code == 0xFEFF
                if (!isBidiOrZeroWidth && ch != '<' && ch != '>') {
                    append(ch)
                }
            }
        }
    }

    fun sanitizeSingleLine(raw: String, maxLen: Int): String {
        val safe = stripUnsafeMarkupAndBidi(raw)
        val cleaned = buildString(safe.length.coerceAtMost(maxLen)) {
            var prevSpace = false
            for (ch in safe) {
                if (ch.isISOControl()) {
                    if (!prevSpace && isNotEmpty()) {
                        append(' ')
                        prevSpace = true
                    }
                    continue
                }
                if (ch.isWhitespace()) {
                    if (!prevSpace && isNotEmpty()) {
                        append(' ')
                        prevSpace = true
                    }
                } else {
                    append(ch)
                    prevSpace = false
                }
                if (length >= maxLen) break
            }
        }
        return cleaned.trim()
    }

    fun sanitizeMultiLine(raw: String, maxLen: Int): String {
        val normalized = stripUnsafeMarkupAndBidi(
            raw.replace("\r\n", "\n").replace("\r", "\n")
        )
        val cleaned = buildString(normalized.length.coerceAtMost(maxLen)) {
            for (ch in normalized) {
                if (ch == '\n' || !ch.isISOControl()) {
                    append(ch)
                    if (length >= maxLen) break
                }
            }
        }
        return cleaned.trim()
    }

    fun validateNoteInput(title: String, content: String): String? {
        val cleanTitle = sanitizeSingleLine(title, MAX_TITLE_LENGTH)
        if (cleanTitle.isEmpty()) {
            return "Please enter a note title."
        }
        if (cleanTitle.length > MAX_TITLE_LENGTH) {
            return "Title must be $MAX_TITLE_LENGTH characters or fewer."
        }
        val cleanContent = sanitizeMultiLine(content, MAX_CONTENT_LENGTH)
        if (cleanContent.length > MAX_CONTENT_LENGTH) {
            return "Details must be $MAX_CONTENT_LENGTH characters or fewer."
        }
        return null
    }

    fun validateReminderSchedule(
        enabled: Boolean,
        scheduleType: ReminderScheduleType,
        daysMask: Int,
        customDateUtcMillis: Long?,
        hour: Int,
        minute: Int
    ): String? {
        if (!enabled) return null
        return when (scheduleType) {
            ReminderScheduleType.DAILY -> null
            ReminderScheduleType.DAYS -> {
                if ((daysMask and FitNote.ALL_DAYS_MASK) == 0) {
                    "Pick at least one day of the week."
                } else {
                    null
                }
            }
            ReminderScheduleType.CUSTOM_DATE -> {
                if (customDateUtcMillis == null || customDateUtcMillis <= 0L) {
                    return "Pick a date for your reminder."
                }
                val targetMillis = buildLocalTriggerFromUtcDate(customDateUtcMillis, hour, minute)
                if (targetMillis <= System.currentTimeMillis() + 5_000L) {
                    "Choose a future date and time."
                } else {
                    null
                }
            }
        }
    }

    fun todayUtcMidnightMillis(): Long {
        val local = Calendar.getInstance()
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(
                local.get(Calendar.YEAR),
                local.get(Calendar.MONTH),
                local.get(Calendar.DAY_OF_MONTH),
                0,
                0,
                0
            )
        }
        return utc.timeInMillis
    }

    fun buildLocalTriggerFromUtcDate(utcDateMillis: Long, hour24: Int, minute: Int): Long {
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = utcDateMillis
        }
        val local = Calendar.getInstance().apply {
            set(Calendar.YEAR, utc.get(Calendar.YEAR))
            set(Calendar.MONTH, utc.get(Calendar.MONTH))
            set(Calendar.DAY_OF_MONTH, utc.get(Calendar.DAY_OF_MONTH))
            set(Calendar.HOUR_OF_DAY, hour24.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return local.timeInMillis
    }

    fun formatDateShort(utcDateMillis: Long?): String {
        if (utcDateMillis == null || utcDateMillis <= 0L) return "Select date"
        val fmt = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return fmt.format(Date(utcDateMillis))
    }

    fun formatDaysSummary(mask: Int): String {
        val clean = mask and FitNote.ALL_DAYS_MASK
        return when (clean) {
            0 -> "No days selected"
            FitNote.ALL_DAYS_MASK -> "Every day"
            FitNote.WEEKDAYS_MASK -> "Mon – Fri"
            FitNote.WEEKENDS_MASK -> "Sat & Sun"
            else -> buildList {
                for (bit in 0..6) {
                    if ((clean and (1 shl bit)) != 0) add(DAY_SHORT_NAMES[bit])
                }
            }.joinToString(", ")
        }
    }

    fun formatScheduleSummary(note: FitNote): String {
        val timeText = formatTime12Hour(note.reminderHour, note.reminderMinute)
        val repeatText = when (note.scheduleType) {
            ReminderScheduleType.DAILY -> "Daily"
            ReminderScheduleType.DAYS -> formatDaysSummary(note.reminderDaysMask)
            ReminderScheduleType.CUSTOM_DATE -> formatDateShort(note.reminderDateMillis)
        }
        return "$repeatText • $timeText"
    }

    fun isValidMacAddress(address: String?): Boolean {
        if (address.isNullOrBlank()) return false
        return MAC_REGEX.matches(address.trim())
    }

    fun formatTime12Hour(hour24: Int, minute: Int): String {
        val safeHour = hour24.coerceIn(0, 23)
        val safeMin = minute.coerceIn(0, 59)
        val period = if (safeHour < 12) "AM" else "PM"
        val displayHour = when {
            safeHour == 0 -> 12
            safeHour > 12 -> safeHour - 12
            else -> safeHour
        }
        return String.format(Locale.getDefault(), "%d:%02d %s", displayHour, safeMin, period)
    }
}
