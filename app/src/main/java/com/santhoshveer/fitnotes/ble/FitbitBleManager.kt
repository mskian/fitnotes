package com.santhoshveer.fitnotes.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import com.santhoshveer.fitnotes.ble.airbuzz.AirBand
import com.santhoshveer.fitnotes.ble.airbuzz.AirBattery
import com.santhoshveer.fitnotes.ble.airbuzz.AirHaptics
import com.santhoshveer.fitnotes.ble.airbuzz.BandCommand
import com.santhoshveer.fitnotes.ble.airbuzz.BandResult
import com.santhoshveer.fitnotes.model.BondedDeviceInfo
import com.santhoshveer.fitnotes.model.ConnectionState
import com.santhoshveer.fitnotes.model.FitbitConnectionUiState
import com.santhoshveer.fitnotes.model.VibrationPriority
import com.santhoshveer.fitnotes.util.PermissionHelper
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

class FitbitBleManager(context: Context) {

    private val appContext = context.applicationContext
    private val operationMutex = Mutex()
    private val logLines = ArrayDeque<String>(MAX_LOG_LINES)

    private val _uiState = MutableStateFlow(FitbitConnectionUiState())
    val uiState: StateFlow<FitbitConnectionUiState> = _uiState.asStateFlow()

    @Volatile
    private var lastBatteryPercent: Int? = null

    @Volatile
    private var lastIsCharging: Boolean? = null

    private val airBand: AirBand by lazy {
        AirBand(appContext) { line -> appendLog(line) }.apply {
            keepLinkOpen = false

            wantBattery = { lastBatteryPercent == null }
            onBattery = { reading: AirBattery.Reading ->
                val validPercent = reading.percent.takeIf { it in 0..100 }
                if (validPercent != null) {
                    lastBatteryPercent = validPercent
                    lastIsCharging = reading.onCharger
                    val chargeText = if (reading.onCharger == true) " (charging)" else ""
                    appendLog("Band battery: $validPercent%$chargeText")
                    _uiState.update { state ->
                        state.copy(
                            batteryPercent = validPercent,
                            isCharging = reading.onCharger,
                            diagnosticsLog = snapshotLogs()
                        )
                    }
                }
            }
            onLink = { up ->
                appendLog(if (up) "Band link ready" else "Band link closed")
            }
            onHealthSync = { syncing ->
                if (syncing) {
                    appendLog("Google Health is syncing with the band")
                }
            }
        }
    }

    private fun appendLog(line: String) {
        val clean = line.trim()
        if (clean.isEmpty()) return
        synchronized(logLines) {
            if (logLines.size >= MAX_LOG_LINES) {
                logLines.removeFirst()
            }
            logLines.addLast(clean)
        }
    }

    private fun snapshotLogs(): String = synchronized(logLines) {
        logLines.joinToString("\n")
    }

    private fun bluetoothAdapter(): BluetoothAdapter? {
        val manager = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return manager?.adapter
    }

    private fun mapPhaseToProgress(phases: Map<String, Long>, isVibration: Boolean): Pair<Float, String> {
        val keys = phases.keys
        return if (isVibration) {
            when {
                "battery" in keys -> 0.92f to "Reading band battery…"
                "buzzed" in keys -> 0.84f to "Fitbit Air vibrated, finishing up…"
                "session" in keys -> 0.68f to "Sending buzz to Fitbit Air…"
                "quiet" in keys -> 0.48f to "Opening link to band…"
                "subscribed" in keys -> 0.34f to "Waiting for band channel…"
                "connected" in keys -> 0.22f to "Connected, preparing buzz…"
                else -> 0.14f to "Reaching your Fitbit Air…"
            }
        } else {
            when {
                "battery" in keys -> 0.88f to "Checking band battery…"
                "session" in keys -> 0.70f to "Verifying band connection…"
                "quiet" in keys -> 0.50f to "Opening secure link…"
                "subscribed" in keys -> 0.34f to "Waiting for band channel…"
                "connected" in keys -> 0.22f to "Connected, verifying band…"
                else -> 0.14f to "Connecting to your Fitbit Air…"
            }
        }
    }

    fun refreshAvailabilityState(savedName: String?, savedAddress: String?) {
        if (!PermissionHelper.hasBluetoothPermissions(appContext)) {
            _uiState.update {
                it.copy(
                    state = ConnectionState.PERMISSION_REQUIRED,
                    deviceName = savedName ?: it.deviceName,
                    deviceAddress = savedAddress ?: it.deviceAddress,
                    statusDetail = "Allow Nearby Devices permission to connect your Fitbit Air.",
                    operationProgress = null,
                    operationStage = "",
                    hapticReady = false
                )
            }
            return
        }
        val adapter = bluetoothAdapter()
        if (adapter == null || !adapter.isEnabled) {
            _uiState.update {
                it.copy(
                    state = ConnectionState.BLUETOOTH_OFF,
                    deviceName = savedName ?: it.deviceName,
                    deviceAddress = savedAddress ?: it.deviceAddress,
                    statusDetail = "Turn on Bluetooth to connect your Fitbit Air.",
                    batteryPercent = null,
                    isCharging = null,
                    operationProgress = null,
                    operationStage = "",
                    hapticReady = false
                )
            }
            return
        }
        val current = _uiState.value
        if (current.state == ConnectionState.CONNECTED ||
            current.state == ConnectionState.CONNECTING ||
            current.state == ConnectionState.VIBRATING
        ) {
            return
        }
        val bondedAir = runCatching { airBand.findBondedAir() }.getOrNull()
        if (bondedAir != null) {
            val name = runCatching { bondedAir.name }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: savedName ?: "Fitbit Air"
            _uiState.update {
                it.copy(
                    state = ConnectionState.DISCONNECTED,
                    deviceName = name,
                    deviceAddress = bondedAir.address ?: savedAddress,
                    statusDetail = "Found $name. Tap Connect Fitbit to check connection and battery.",
                    batteryPercent = lastBatteryPercent,
                    isCharging = lastIsCharging,
                    operationProgress = null,
                    operationStage = "",
                    hapticReady = true,
                    isGoldenGateBand = true,
                    diagnosticsLog = snapshotLogs()
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    state = ConnectionState.DISCONNECTED,
                    deviceName = savedName ?: it.deviceName,
                    deviceAddress = savedAddress ?: it.deviceAddress,
                    statusDetail = "Pair your Fitbit Air in Google Health first, then tap Connect Fitbit.",
                    batteryPercent = null,
                    isCharging = null,
                    operationProgress = null,
                    operationStage = "",
                    hapticReady = false
                )
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun listBondedDevices(): Result<List<BondedDeviceInfo>> {
        if (!PermissionHelper.hasBluetoothPermissions(appContext)) {
            return Result.failure(SecurityException("Nearby Devices permission is required."))
        }
        val adapter = bluetoothAdapter()
        if (adapter == null || !adapter.isEnabled) {
            return Result.failure(IllegalStateException("Bluetooth is currently turned off."))
        }
        return runCatching {
            val bonded = adapter.bondedDevices.orEmpty()
            bonded.mapNotNull { device ->
                val address = device.address ?: return@mapNotNull null
                val rawName = runCatching { device.name }.getOrNull()?.trim().orEmpty()
                val displayName = rawName.ifEmpty { "Bluetooth Device" }
                val lower = displayName.lowercase(Locale.US)
                val isFitbit = lower.contains("fitbit air") ||
                    lower.contains("fitbit") ||
                    lower.contains("air")
                BondedDeviceInfo(
                    name = displayName,
                    address = address,
                    isFitbitMatch = isFitbit
                )
            }.sortedWith(
                compareByDescending<BondedDeviceInfo> { it.isFitbitMatch }
                    .thenBy { it.name.lowercase(Locale.US) }
            )
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun connectToSavedOrAuto(
        preferredAddress: String?,
        preferredName: String? = null
    ): Result<BondedDeviceInfo> = operationMutex.withLock {
        if (!PermissionHelper.hasBluetoothPermissions(appContext)) {
            _uiState.update {
                it.copy(
                    state = ConnectionState.PERMISSION_REQUIRED,
                    statusDetail = "Allow Nearby Devices permission to connect.",
                    operationProgress = null,
                    operationStage = "",
                    hapticReady = false
                )
            }
            return@withLock Result.failure(SecurityException("Nearby Devices permission is required."))
        }

        val adapter = bluetoothAdapter()
        if (adapter == null || !adapter.isEnabled) {
            _uiState.update {
                it.copy(
                    state = ConnectionState.BLUETOOTH_OFF,
                    statusDetail = "Turn on Bluetooth and try again.",
                    operationProgress = null,
                    operationStage = "",
                    hapticReady = false
                )
            }
            return@withLock Result.failure(IllegalStateException("Bluetooth is turned off."))
        }

        _uiState.update {
            it.copy(
                state = ConnectionState.SCANNING,
                statusDetail = "Looking for your paired Fitbit Air…",
                operationProgress = 0.08f,
                operationStage = "Finding paired band…"
            )
        }

        val bondedAir = runCatching { airBand.findBondedAir() }.getOrNull()
        if (bondedAir == null) {
            _uiState.update {
                it.copy(
                    state = ConnectionState.NO_DEVICE_FOUND,
                    statusDetail = "No paired Fitbit Air found. Pair it in Google Health first.",
                    operationProgress = null,
                    operationStage = "",
                    hapticReady = false
                )
            }
            return@withLock Result.failure(IllegalStateException("No paired Fitbit Air found."))
        }

        val name = runCatching { bondedAir.name }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: preferredName ?: "Fitbit Air"
        val address = bondedAir.address ?: preferredAddress.orEmpty()
        val info = BondedDeviceInfo(name = name, address = address, isFitbitMatch = true)

        _uiState.update {
            it.copy(
                state = ConnectionState.CONNECTING,
                deviceName = name,
                deviceAddress = address,
                statusDetail = "Testing connection to $name and checking battery…",
                operationProgress = 0.16f,
                operationStage = "Connecting to $name…"
            )
        }

        val result = runAirBandCommand(
            cmd = BandCommand.Battery,
            keepOpenAfter = true,
            isVibration = false
        )

        if (result != null && result.ok) {
            _uiState.update {
                it.copy(
                    state = ConnectionState.CONNECTED,
                    deviceName = name,
                    deviceAddress = address,
                    lastVerifiedMillis = System.currentTimeMillis(),
                    batteryPercent = lastBatteryPercent,
                    isCharging = lastIsCharging,
                    operationProgress = null,
                    operationStage = "",
                    hapticReady = true,
                    isGoldenGateBand = true,
                    diagnosticsLog = snapshotLogs(),
                    statusDetail = "Connected and ready for wrist alerts."
                )
            }
            Result.success(info)
        } else {
            val friendlyError = friendlyErrorMessage(result?.message)
            _uiState.update {
                it.copy(
                    state = ConnectionState.ERROR,
                    deviceName = name,
                    deviceAddress = address,
                    operationProgress = null,
                    operationStage = "",
                    hapticReady = false,
                    diagnosticsLog = snapshotLogs(),
                    statusDetail = friendlyError
                )
            }
            Result.failure(IllegalStateException(friendlyError))
        }
    }

    suspend fun connectToDevice(deviceInfo: BondedDeviceInfo): Result<BondedDeviceInfo> =
        connectToSavedOrAuto(deviceInfo.address, deviceInfo.name)

    @SuppressLint("MissingPermission")
    suspend fun sendVibration(
        priority: VibrationPriority,
        preferredAddress: String? = null,
        preferredName: String? = null,
        disconnectAfter: Boolean = false
    ): Result<Unit> = operationMutex.withLock {
        val totalPulses = priority.pulses.coerceIn(1, 3)
        val buzzWord = if (totalPulses == 1) "buzz" else "buzzes"

        if (!PermissionHelper.hasBluetoothPermissions(appContext)) {
            val msg = "Allow Nearby Devices permission to buzz your Fitbit Air."
            _uiState.update {
                it.copy(
                    state = ConnectionState.PERMISSION_REQUIRED,
                    operationProgress = null,
                    operationStage = "",
                    statusDetail = msg
                )
            }
            return@withLock Result.failure(SecurityException(msg))
        }

        if (bluetoothAdapter()?.isEnabled != true) {
            val msg = "Turn on Bluetooth to buzz your Fitbit Air."
            _uiState.update {
                it.copy(
                    state = ConnectionState.BLUETOOTH_OFF,
                    operationProgress = null,
                    operationStage = "",
                    statusDetail = msg
                )
            }
            return@withLock Result.failure(IllegalStateException(msg))
        }

        val bondedAir = runCatching { airBand.findBondedAir() }.getOrNull()
        if (bondedAir == null) {
            val msg = "No paired Fitbit Air found. Pair it in Google Health first."
            _uiState.update {
                it.copy(
                    state = ConnectionState.NO_DEVICE_FOUND,
                    operationProgress = null,
                    operationStage = "",
                    statusDetail = msg
                )
            }
            return@withLock Result.failure(IllegalStateException(msg))
        }

        val name = runCatching { bondedAir.name }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: preferredName ?: "Fitbit Air"
        val prevConnected = _uiState.value.state == ConnectionState.CONNECTED ||
            _uiState.value.lastVerifiedMillis != null

        _uiState.update {
            it.copy(
                state = ConnectionState.VIBRATING,
                deviceName = name,
                deviceAddress = bondedAir.address ?: preferredAddress,
                activePulseStep = 0,
                totalPulseSteps = totalPulses,
                operationProgress = 0.14f,
                operationStage = "Reaching $name…",
                statusDetail = "Sending $totalPulses $buzzWord to $name…"
            )
        }

        val bandResult = runAirBandCommand(
            cmd = BandCommand.Taps(count = totalPulses, strength = AirHaptics.HIGH),
            keepOpenAfter = !disconnectAfter,
            isVibration = true
        )

        if (bandResult != null && bandResult.ok) {
            val secondsLabel = bandResult.firstBuzzMs?.let {
                String.format(Locale.getDefault(), " in %.1fs", it / 1000.0)
            } ?: ""
            _uiState.update {
                it.copy(
                    state = if (disconnectAfter) ConnectionState.DISCONNECTED else ConnectionState.CONNECTED,
                    activePulseStep = 0,
                    totalPulseSteps = 0,
                    operationProgress = null,
                    operationStage = "",
                    lastVerifiedMillis = System.currentTimeMillis(),
                    batteryPercent = lastBatteryPercent,
                    isCharging = lastIsCharging,
                    hapticReady = true,
                    isGoldenGateBand = true,
                    diagnosticsLog = snapshotLogs(),
                    statusDetail = "Sent $totalPulses $buzzWord to your Fitbit Air$secondsLabel."
                )
            }
            Result.success(Unit)
        } else {
            val friendlyError = friendlyErrorMessage(bandResult?.message)
            _uiState.update {
                it.copy(
                    state = when {
                        disconnectAfter -> ConnectionState.DISCONNECTED
                        prevConnected -> ConnectionState.CONNECTED
                        else -> ConnectionState.ERROR
                    },
                    activePulseStep = 0,
                    totalPulseSteps = 0,
                    operationProgress = null,
                    operationStage = "",
                    diagnosticsLog = snapshotLogs(),
                    statusDetail = friendlyError
                )
            }
            Result.failure(IllegalStateException(friendlyError))
        }
    }

    private suspend fun runAirBandCommand(
        cmd: BandCommand,
        keepOpenAfter: Boolean,
        isVibration: Boolean
    ): BandResult? {
        val deferred = CompletableDeferred<BandResult>()
        try {
            withContext(Dispatchers.Main) {
                airBand.keepLinkOpen = keepOpenAfter
                airBand.wantBattery = { isVibration && lastBatteryPercent == null }
                airBand.onPhase = {
                    val (progress, stage) = mapPhaseToProgress(airBand.phasesSoFar, isVibration)
                    _uiState.update { state ->
                        state.copy(
                            operationProgress = progress,
                            operationStage = stage,
                            diagnosticsLog = snapshotLogs()
                        )
                    }
                }
                airBand.checkStuck()
                if (airBand.busy) {
                    deferred.complete(
                        BandResult(
                            ok = false,
                            message = "Band is busy right now. Try again in a moment.",
                            firstBuzzMs = null,
                            totalMs = 0L,
                            taps = 0,
                            handshakes = 0,
                            wrongKeys = 0,
                            lostRaces = 0,
                            link = "busy",
                            phases = emptyMap()
                        )
                    )
                } else {
                    airBand.run(
                        cmd = cmd,
                        buzzed = {
                            _uiState.update { state ->
                                state.copy(
                                    activePulseStep = state.totalPulseSteps.coerceAtLeast(1),
                                    operationProgress = 0.88f,
                                    operationStage = "Fitbit Air vibrated!",
                                    diagnosticsLog = snapshotLogs()
                                )
                            }
                        },
                        done = { res ->
                            if (!deferred.isCompleted) {
                                deferred.complete(res)
                            }
                        }
                    )
                }
            }
            val awaited = withTimeoutOrNull(COMMAND_TIMEOUT_MS) { deferred.await() }
            if (awaited == null) {
                withContext(Dispatchers.Main) {
                    runCatching { airBand.stopRing() }
                }
            }
            return awaited
        } finally {
            withContext(Dispatchers.Main) {
                airBand.onPhase = {}
            }
        }
    }

    private fun friendlyErrorMessage(raw: String?): String {
        if (raw.isNullOrBlank()) return "Could not reach your Fitbit Air. Try again in a moment."
        val lower = raw.lowercase(Locale.US)
        return when {
            "google health" in lower -> "Google Health is syncing right now. Try again in a few seconds."
            "didn’t answer" in lower || "didn't answer" in lower -> "Your Fitbit Air didn’t respond. Make sure it’s nearby."
            "disconnected" in lower -> "Band disconnected. Tap Connect Fitbit to retry."
            "paired" in lower -> "Pair your Fitbit Air in Google Health first."
            "busy" in lower -> "Your band is busy right now. Try again shortly."
            else -> raw
        }
    }

    suspend fun disconnect() = operationMutex.withLock {
        withContext(Dispatchers.Main) {
            airBand.keepLinkOpen = false
            airBand.onPhase = {}
            airBand.shutdown()
        }
        _uiState.update {
            it.copy(
                state = ConnectionState.DISCONNECTED,
                activePulseStep = 0,
                totalPulseSteps = 0,
                operationProgress = null,
                operationStage = "",
                hapticReady = false,
                diagnosticsLog = snapshotLogs(),
                statusDetail = "Disconnected. Your band is free for Google Health."
            )
        }
    }

    companion object {
        private const val COMMAND_TIMEOUT_MS = 70_000L
        private const val MAX_LOG_LINES = 60
    }
}
