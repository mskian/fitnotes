package com.santhoshveer.fitnotes.model

import androidx.compose.runtime.Immutable

enum class ThemeMode(val key: String, val label: String) {
    SYSTEM("system", "System"),
    LIGHT("light", "Light"),
    DARK("dark", "Dark"),
    AMOLED("amoled", "AMOLED")
}

enum class ReminderScheduleType(val key: String, val label: String) {
    DAILY("daily", "Daily"),
    DAYS("days", "Days"),
    CUSTOM_DATE("custom_date", "Custom Date");

    companion object {
        fun fromKey(key: String?): ReminderScheduleType =
            entries.firstOrNull { it.key == key } ?: DAILY
    }
}

enum class VibrationPriority(
    val level: Int,
    val pulses: Int,
    val label: String,
    val subtitle: String
) {
    LOW(1, 1, "Low", "1 gentle buzz"),
    MEDIUM(2, 2, "Medium", "2 steady buzzes"),
    HIGH(3, 3, "High", "3 strong buzzes");

    companion object {
        fun fromLevel(level: Int): VibrationPriority = when (level) {
            1 -> LOW
            2 -> MEDIUM
            3 -> HIGH
            else -> LOW
        }
    }
}

enum class ConnectionState(val label: String) {
    DISCONNECTED("Not Connected"),
    SCANNING("Finding Band…"),
    CONNECTING("Connecting…"),
    CONNECTED("Connected"),
    VIBRATING("Buzzing…"),
    BLUETOOTH_OFF("Bluetooth Off"),
    PERMISSION_REQUIRED("Permission Needed"),
    NO_DEVICE_FOUND("Band Not Found"),
    ERROR("Couldn’t Connect")
}

@Immutable
data class BondedDeviceInfo(
    val name: String,
    val address: String,
    val isFitbitMatch: Boolean
)

@Immutable
data class FitbitConnectionUiState(
    val state: ConnectionState = ConnectionState.DISCONNECTED,
    val deviceName: String? = null,
    val deviceAddress: String? = null,
    val statusDetail: String = "Tap Connect Fitbit to link your band.",
    val lastVerifiedMillis: Long? = null,
    val batteryPercent: Int? = null,
    val isCharging: Boolean? = null,
    val operationProgress: Float? = null,
    val operationStage: String = "",
    val activePulseStep: Int = 0,
    val totalPulseSteps: Int = 0,
    val hapticReady: Boolean = false,
    val isGoldenGateBand: Boolean = false,
    val diagnosticsLog: String = ""
)

@Immutable
data class FitNote(
    val id: Long = 0L,
    val title: String,
    val content: String,
    val notificationEnabled: Boolean,
    val scheduleType: ReminderScheduleType = ReminderScheduleType.DAILY,
    val reminderDaysMask: Int = ALL_DAYS_MASK,
    val reminderDateMillis: Long? = null,
    val reminderHour: Int,
    val reminderMinute: Int,
    val priority: VibrationPriority,
    val createdAt: Long,
    val updatedAt: Long
) {
    companion object {

        const val ALL_DAYS_MASK: Int = 0b1111111
        const val WEEKDAYS_MASK: Int = 0b0111110
        const val WEEKENDS_MASK: Int = 0b1000001
    }
}

@Immutable
data class PermissionSnapshot(
    val bluetoothGranted: Boolean,
    val notificationsGranted: Boolean,
    val exactAlarmGranted: Boolean,
    val batteryOptimizationIgnored: Boolean,
    val bluetoothEnabled: Boolean
)
