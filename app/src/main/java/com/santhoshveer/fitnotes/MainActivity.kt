package com.santhoshveer.fitnotes

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.santhoshveer.fitnotes.ble.FitbitBleManager
import com.santhoshveer.fitnotes.data.FitNotesRepository
import com.santhoshveer.fitnotes.notifications.NoteReminderScheduler
import com.santhoshveer.fitnotes.notifications.NotificationHelper
import com.santhoshveer.fitnotes.ui.screens.AboutScreen
import com.santhoshveer.fitnotes.ui.screens.HomeScreen
import com.santhoshveer.fitnotes.ui.screens.NotesScreen
import com.santhoshveer.fitnotes.ui.theme.FitNotesTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private lateinit var repository: FitNotesRepository
    private lateinit var bleManager: FitbitBleManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        NotificationHelper.ensureChannels(applicationContext)
        repository = FitNotesRepository(applicationContext)
        bleManager = FitbitBleManager(applicationContext)

        setContent {
            val themeMode by repository.themeMode.collectAsState()
            val dynamicColor by repository.dynamicColor.collectAsState()

            FitNotesTheme(
                themeMode = themeMode,
                dynamicColor = dynamicColor
            ) {
                FitNotesApp(
                    repository = repository,
                    bleManager = bleManager
                )
            }
        }
    }

    override fun onDestroy() {
        if (isFinishing) {
            runCatching { repository.close() }
        }
        super.onDestroy()
    }
}

@Composable
private fun FitNotesApp(
    repository: FitNotesRepository,
    bleManager: FitbitBleManager
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var navBarVisible by remember { mutableStateOf(false) }

    val appContext = LocalContext.current.applicationContext
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        navBarVisible = true
        repository.refreshNotes()
        withContext(Dispatchers.IO) {
            NoteReminderScheduler.rescheduleAllEnabled(appContext)
        }
    }

    val showMessage = remember(scope, snackbarHostState) {
        { message: String ->
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(message)
            }
            Unit
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            AnimatedVisibility(
                visible = navBarVisible,
                enter = slideInVertically(
                    animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                    initialOffsetY = { it / 2 }
                ) + fadeIn(animationSpec = tween(durationMillis = 180))
            ) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    tonalElevation = 0.dp
                ) {
                    NavigationBarItem(
                        selected = selectedTab == 0,
                        onClick = { if (selectedTab != 0) selectedTab = 0 },
                        icon = { Icon(Icons.Rounded.Home, contentDescription = "Home") },
                        label = { Text("Home") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 1,
                        onClick = { if (selectedTab != 1) selectedTab = 1 },
                        icon = { Icon(Icons.AutoMirrored.Rounded.Notes, contentDescription = "Notes") },
                        label = { Text("Notes") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 2,
                        onClick = { if (selectedTab != 2) selectedTab = 2 },
                        icon = { Icon(Icons.Rounded.Info, contentDescription = "About") },
                        label = { Text("About") }
                    )
                }
            }
        }
    ) { innerPadding ->
        AnimatedContent(
            targetState = selectedTab,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding(),
            transitionSpec = {
                fadeIn(animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)) togetherWith
                    fadeOut(animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing))
            },
            label = "fitnotes_tabs"
        ) { tab ->
            when (tab) {
                0 -> HomeScreen(
                    repository = repository,
                    bleManager = bleManager,
                    onShowMessage = showMessage
                )
                1 -> NotesScreen(
                    repository = repository,
                    bleManager = bleManager,
                    onShowMessage = showMessage
                )
                else -> AboutScreen(
                    repository = repository,
                    bleManager = bleManager,
                    onShowMessage = showMessage
                )
            }
        }
    }
}
