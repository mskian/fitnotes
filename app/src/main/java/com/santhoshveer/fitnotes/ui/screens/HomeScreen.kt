package com.santhoshveer.fitnotes.ui.screens

import android.Manifest
import android.os.Build

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Battery0Bar
import androidx.compose.material.icons.rounded.Battery1Bar
import androidx.compose.material.icons.rounded.Battery2Bar
import androidx.compose.material.icons.rounded.Battery3Bar
import androidx.compose.material.icons.rounded.Battery4Bar
import androidx.compose.material.icons.rounded.Battery5Bar
import androidx.compose.material.icons.rounded.Battery6Bar
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DevicesOther
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.santhoshveer.fitnotes.ble.FitbitBleManager
import com.santhoshveer.fitnotes.notifications.NotificationHelper
import com.santhoshveer.fitnotes.data.FitNotesRepository
import com.santhoshveer.fitnotes.model.BondedDeviceInfo
import com.santhoshveer.fitnotes.model.ConnectionState
import com.santhoshveer.fitnotes.model.VibrationPriority
import com.santhoshveer.fitnotes.ui.components.ExpressiveLoadingIndicator
import com.santhoshveer.fitnotes.ui.components.ExpressiveWavyProgressBar
import com.santhoshveer.fitnotes.util.PermissionHelper
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@Composable
fun HomeScreen(
    repository: FitNotesRepository,
    bleManager: FitbitBleManager,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val connectionUi by bleManager.uiState.collectAsState()
    val savedName by repository.savedDeviceName.collectAsState()
    val savedAddress by repository.savedDeviceAddress.collectAsState()
    val activeAlertsCount by repository.activeAlertsCount.collectAsState()

    var selectedPriorityLevel by rememberSaveable { mutableIntStateOf(1) }
    val selectedPriority = remember(selectedPriorityLevel) {
        VibrationPriority.fromLevel(selectedPriorityLevel)
    }

    var showDevicePicker by remember { mutableStateOf(false) }
    var showActivityDialog by remember { mutableStateOf(false) }
    var bondedDevices by remember { mutableStateOf<List<BondedDeviceInfo>>(emptyList()) }
    var pendingActionAfterPermission by remember { mutableStateOf<(() -> Unit)?>(null) }

    val bluetoothPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = result.values.all { it } || PermissionHelper.hasBluetoothPermissions(context)
        bleManager.refreshAvailabilityState(savedName, savedAddress)
        if (granted) {
            pendingActionAfterPermission?.invoke()
            pendingActionAfterPermission = null
        } else {
            pendingActionAfterPermission = null
            onShowMessage("Allow Nearby Devices permission to connect your Fitbit Air.")
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted || PermissionHelper.hasNotificationPermission(context)) {
            NotificationHelper.postTestNotification(context, selectedPriority)
                .onSuccess { onShowMessage("Test notification sent") }
                .onFailure { err -> onShowMessage(err.message ?: "Couldn’t send test notification.") }
        } else {
            onShowMessage("Allow Notifications in App Settings to test reminders.")
        }
    }

    DisposableEffect(lifecycleOwner, savedName, savedAddress) {
        bleManager.refreshAvailabilityState(savedName, savedAddress)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                bleManager.refreshAvailabilityState(savedName, savedAddress)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun runWithBluetoothPermission(action: () -> Unit) {
        if (PermissionHelper.hasBluetoothPermissions(context)) {
            action()
        } else {
            val required = PermissionHelper.requiredBluetoothPermissions()
            if (required.isEmpty()) {
                action()
            } else {
                pendingActionAfterPermission = action
                bluetoothPermissionLauncher.launch(required)
            }
        }
    }

    fun connectFitbit() {
        runWithBluetoothPermission {
            if (!PermissionHelper.isBluetoothEnabled(context)) {
                bleManager.refreshAvailabilityState(savedName, savedAddress)
                onShowMessage("Turn on Bluetooth first.")
                return@runWithBluetoothPermission
            }
            scope.launch {
                val result = bleManager.connectToSavedOrAuto(savedAddress, savedName)
                result.onSuccess { device ->
                    repository.savePairedDevice(device.name, device.address)
                    onShowMessage("Connected to ${device.name}")
                }.onFailure { err ->
                    val bonded = bleManager.listBondedDevices().getOrDefault(emptyList())
                    if (bonded.isNotEmpty() && connectionUi.state == ConnectionState.NO_DEVICE_FOUND) {
                        bondedDevices = bonded
                        showDevicePicker = true
                    } else {
                        onShowMessage(err.message ?: "Couldn’t connect to your Fitbit Air.")
                    }
                }
            }
        }
    }

    fun openDevicePicker() {
        runWithBluetoothPermission {
            if (!PermissionHelper.isBluetoothEnabled(context)) {
                onShowMessage("Turn on Bluetooth to see paired devices.")
                return@runWithBluetoothPermission
            }
            val listResult = bleManager.listBondedDevices()
            listResult.onSuccess { devices ->
                if (devices.isEmpty()) {
                    onShowMessage("No paired devices found. Pair your Fitbit Air in Google Health first.")
                } else {
                    bondedDevices = devices
                    showDevicePicker = true
                }
            }.onFailure { err ->
                onShowMessage(err.message ?: "Couldn’t load paired devices.")
            }
        }
    }

    fun triggerTestVibration() {
        runWithBluetoothPermission {
            if (!PermissionHelper.isBluetoothEnabled(context)) {
                bleManager.refreshAvailabilityState(savedName, savedAddress)
                onShowMessage("Turn on Bluetooth to buzz your Fitbit Air.")
                return@runWithBluetoothPermission
            }
            scope.launch {
                val res = bleManager.sendVibration(
                    priority = selectedPriority,
                    preferredAddress = savedAddress,
                    preferredName = savedName,
                    disconnectAfter = false
                )
                res.onSuccess {
                    val buzzLabel = "${selectedPriority.pulses} ${if (selectedPriority.pulses == 1) "buzz" else "buzzes"}"
                    onShowMessage("Fitbit Air buzzed ($buzzLabel)")
                }.onFailure { err ->
                    onShowMessage(err.message ?: "Couldn’t buzz your Fitbit Air.")
                }
            }
        }
    }

    fun triggerTestNotification() {
        if (PermissionHelper.hasNotificationPermission(context)) {
            NotificationHelper.postTestNotification(context, selectedPriority)
                .onSuccess { onShowMessage("Test notification sent") }
                .onFailure { err -> onShowMessage(err.message ?: "Couldn’t send test notification.") }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            PermissionHelper.openNotificationSettings(context)
            onShowMessage("Enable Notifications in settings to test alerts.")
        }
    }

    val isBusy = connectionUi.state == ConnectionState.SCANNING ||
        connectionUi.state == ConnectionState.CONNECTING ||
        connectionUi.state == ConnectionState.VIBRATING

    val isConnected = connectionUi.state == ConnectionState.CONNECTED ||
        connectionUi.state == ConnectionState.VIBRATING

    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {

            AnimatedContent(
                targetState = isBusy,
                transitionSpec = {
                    fadeIn(tween(200, easing = FastOutSlowInEasing)) togetherWith
                        fadeOut(tween(150))
                },
                label = "hero_emblem"
            ) { busy ->
                if (busy) {
                    ExpressiveLoadingIndicator(
                        containerSize = 84.dp,
                        contentDescriptionText = connectionUi.state.label
                    )
                } else {
                    val containerColor = when (connectionUi.state) {
                        ConnectionState.CONNECTED -> MaterialTheme.colorScheme.primaryContainer
                        ConnectionState.ERROR,
                        ConnectionState.BLUETOOTH_OFF,
                        ConnectionState.PERMISSION_REQUIRED -> MaterialTheme.colorScheme.errorContainer
                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                    }
                    val iconTint = when (connectionUi.state) {
                        ConnectionState.CONNECTED -> MaterialTheme.colorScheme.primary
                        ConnectionState.ERROR,
                        ConnectionState.BLUETOOTH_OFF,
                        ConnectionState.PERMISSION_REQUIRED -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    val heroIcon = when (connectionUi.state) {
                        ConnectionState.CONNECTED -> Icons.Rounded.BluetoothConnected
                        ConnectionState.BLUETOOTH_OFF -> Icons.Rounded.BluetoothDisabled
                        ConnectionState.ERROR,
                        ConnectionState.PERMISSION_REQUIRED -> Icons.Rounded.ErrorOutline
                        else -> Icons.Rounded.Watch
                    }
                    Box(
                        modifier = Modifier
                            .size(84.dp)
                            .clip(CircleShape)
                            .background(containerColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = heroIcon,
                            contentDescription = connectionUi.state.label,
                            tint = iconTint,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "fitnotes",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "$activeAlertsCount active ${if (activeAlertsCount == 1) "reminder" else "reminders"} • Fitbit Air Companion",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Watch,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "My Band",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        StatusBadge(state = connectionUi.state)
                    }

                    val displayName = connectionUi.deviceName ?: savedName ?: "Fitbit Air"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = displayName,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (connectionUi.lastVerifiedMillis != null) {
                                val formattedTime = remember(connectionUi.lastVerifiedMillis) {
                                    DateFormat.getTimeInstance(DateFormat.SHORT)
                                        .format(Date(connectionUi.lastVerifiedMillis!!))
                                }
                                Text(
                                    text = "Last checked at $formattedTime",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        val validBattery = connectionUi.batteryPercent?.takeIf { it in 0..100 }
                        if (isConnected && validBattery != null) {
                            BatteryChip(
                                percent = validBattery,
                                isCharging = connectionUi.isCharging
                            )
                        }
                    }

                    Text(
                        text = connectionUi.statusDetail,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    AnimatedVisibility(
                        visible = isBusy,
                        enter = fadeIn(tween(160)) + expandVertically(),
                        exit = fadeOut(tween(140)) + shrinkVertically()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ExpressiveWavyProgressBar(
                                progress = connectionUi.operationProgress,
                                contentDescriptionText = connectionUi.operationStage.ifBlank { connectionUi.state.label }
                            )
                            if (connectionUi.operationStage.isNotBlank()) {
                                Text(
                                    text = connectionUi.operationStage,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { connectFitbit() },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(vertical = 14.dp, horizontal = 18.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bluetooth,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isConnected) "Refresh" else "Connect Fitbit",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (isConnected) {
                            if (connectionUi.diagnosticsLog.isNotBlank()) {
                                OutlinedButton(
                                    onClick = { showActivityDialog = true },
                                    enabled = !isBusy,
                                    shape = RoundedCornerShape(50),
                                    contentPadding = PaddingValues(vertical = 14.dp, horizontal = 12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.History,
                                        contentDescription = "Activity log",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        bleManager.disconnect()
                                        onShowMessage("Band disconnected")
                                    }
                                },
                                enabled = !isBusy,
                                shape = RoundedCornerShape(50),
                                contentPadding = PaddingValues(vertical = 14.dp, horizontal = 14.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LinkOff,
                                    contentDescription = "Disconnect",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        } else {
                            FilledTonalButton(
                                onClick = { openDevicePicker() },
                                enabled = !isBusy,
                                shape = RoundedCornerShape(50),
                                contentPadding = PaddingValues(vertical = 14.dp, horizontal = 16.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DevicesOther,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Paired")
                            }
                        }
                    }

                    if (connectionUi.state == ConnectionState.BLUETOOTH_OFF) {
                        OutlinedButton(
                            onClick = { PermissionHelper.openBluetoothSettings(context) },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Open Bluetooth Settings")
                        }
                    }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Vibration,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Test Vibration",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Text(
                                text = selectedPriority.subtitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        VibrationPriority.entries.forEach { priority ->
                            val selected = priority == selectedPriority
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable(enabled = !isBusy) {
                                        selectedPriorityLevel = priority.level
                                    },
                                shape = RoundedCornerShape(18.dp),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                border = if (selected) {
                                    BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                } else {
                                    null
                                }
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "${priority.pulses}x",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                    Text(
                                        text = priority.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                        }
                    }

                    FilledTonalButton(
                        onClick = { triggerTestVibration() },
                        enabled = !isBusy,
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(vertical = 14.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Vibration,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Buzz Fitbit Air (${selectedPriority.pulses} ${if (selectedPriority.pulses == 1) "Buzz" else "Buzzes"})")
                    }

                    OutlinedButton(
                        onClick = { triggerTestNotification() },
                        enabled = !isBusy,
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(vertical = 13.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Notifications,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Test Notification")
                    }
                }
            }
        }
    }

    if (showActivityDialog) {
        AlertDialog(
            onDismissRequest = { showActivityDialog = false },
            title = { Text("Recent Activity") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = connectionUi.diagnosticsLog.ifBlank { "No recent activity yet." },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showActivityDialog = false }) {
                    Text("Close")
                }
            }
        )
    }

    if (showDevicePicker) {
        AlertDialog(
            onDismissRequest = { showDevicePicker = false },
            title = { Text("Paired Devices") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    bondedDevices.forEach { device ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    showDevicePicker = false
                                    scope.launch {
                                        val res = bleManager.connectToDevice(device)
                                        res.onSuccess {
                                            repository.savePairedDevice(it.name, it.address)
                                            onShowMessage("Connected to ${it.name}")
                                        }.onFailure { err ->
                                            onShowMessage(err.message ?: "Couldn’t connect to ${device.name}")
                                        }
                                    }
                                },
                            shape = RoundedCornerShape(16.dp),
                            color = if (device.isFitbitMatch) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = device.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (device.isFitbitMatch) "Fitbit Band" else "Paired Bluetooth device",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (device.isFitbitMatch) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = "Fitbit match",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDevicePicker = false }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun BatteryChip(percent: Int, isCharging: Boolean?) {
    val validPercent = percent.coerceIn(0, 100)
    val icon: ImageVector = when {
        isCharging == true -> Icons.Rounded.BatteryChargingFull
        validPercent >= 95 -> Icons.Rounded.BatteryFull
        validPercent >= 80 -> Icons.Rounded.Battery6Bar
        validPercent >= 65 -> Icons.Rounded.Battery5Bar
        validPercent >= 50 -> Icons.Rounded.Battery4Bar
        validPercent >= 35 -> Icons.Rounded.Battery3Bar
        validPercent >= 20 -> Icons.Rounded.Battery2Bar
        validPercent >= 10 -> Icons.Rounded.Battery1Bar
        else -> Icons.Rounded.Battery0Bar
    }

    val isLow = validPercent <= 20 && isCharging != true
    val bg = if (isLow) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        MaterialTheme.colorScheme.secondaryContainer
    }
    val fg = if (isLow) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onSecondaryContainer
    }
    val label = if (isCharging == true) "$validPercent% • Charging" else "$validPercent%"

    Surface(
        shape = RoundedCornerShape(50),
        color = bg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = "Battery $label",
                tint = fg,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = fg
            )
        }
    }
}

@Composable
private fun StatusBadge(state: ConnectionState) {
    val bg = when (state) {
        ConnectionState.CONNECTED,
        ConnectionState.VIBRATING -> MaterialTheme.colorScheme.primaryContainer
        ConnectionState.ERROR,
        ConnectionState.BLUETOOTH_OFF,
        ConnectionState.PERMISSION_REQUIRED -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val fg = when (state) {
        ConnectionState.CONNECTED,
        ConnectionState.VIBRATING -> MaterialTheme.colorScheme.onPrimaryContainer
        ConnectionState.ERROR,
        ConnectionState.BLUETOOTH_OFF,
        ConnectionState.PERMISSION_REQUIRED -> MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = RoundedCornerShape(50),
        color = bg
    ) {
        Text(
            text = state.label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}
