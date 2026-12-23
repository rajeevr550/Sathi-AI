package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.data.AppDestination
import com.example.ui.components.ComposerBar
import com.example.ui.screens.AssistantScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.ToolsScreen
import com.example.ui.theme.DeepTealContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SlateCardElevated

@Composable
fun SaathiApp(
    voiceTriggerNonce: Int = 0,
    unlockExecuteNonce: Int = 0,
    isDeviceLocked: Boolean = false,
    onRequestUnlockAndRun: (() -> Unit) -> Unit = { it() },
    viewModel: SaathiViewModel = viewModel()
) {
    val context = LocalContext.current
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val assistantState by viewModel.assistantState.collectAsStateWithLifecycle()
    val deviceStatus by viewModel.deviceStatus.collectAsStateWithLifecycle()
    val ttsEnabled by viewModel.ttsEnabled.collectAsStateWithLifecycle()
    val attachedImage by viewModel.attachedImage.collectAsStateWithLifecycle()
    val isListening by viewModel.isListening.collectAsStateWithLifecycle()
    val partialVoiceText by viewModel.partialVoiceText.collectAsStateWithLifecycle()
    val rmsLevel by viewModel.rmsLevel.collectAsStateWithLifecycle()
    val isBackgroundRunning by viewModel.isBackgroundRunning.collectAsStateWithLifecycle()
    val isWakeWordActive by viewModel.isWakeWordActive.collectAsStateWithLifecycle()
    val voiceMatchState by viewModel.voiceMatchState.collectAsStateWithLifecycle()
    val liveEnrollMicLevel by viewModel.liveEnrollMicLevel.collectAsStateWithLifecycle()
    val isVoiceBusy by viewModel.isVoiceBusy.collectAsStateWithLifecycle()
    val pendingLockActions by viewModel.pendingLockActions.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val shortcuts by viewModel.shortcuts.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(AppDestination.ASSISTANT) }
    var inputText by rememberSaveable { mutableStateOf("") }
    val snackbarHostState = remember { SnackbarHostState() }

    BackHandler(enabled = currentTab != AppDestination.ASSISTANT) {
        currentTab = AppDestination.ASSISTANT
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.unlockRequestEvents.collect {
            onRequestUnlockAndRun { viewModel.flushPendingLockActions() }
        }
    }

    LaunchedEffect(unlockExecuteNonce) {
        if (unlockExecuteNonce > 0) {
            currentTab = AppDestination.ASSISTANT
            onRequestUnlockAndRun { viewModel.flushPendingLockActions() }
        }
    }

    LaunchedEffect(isDeviceLocked, pendingLockActions.size) {
        if (!isDeviceLocked && pendingLockActions.isNotEmpty()) {
            viewModel.flushPendingLockActions()
        }
    }

    // Zero-permission Photo Picker
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.attachPhoto(uri)
        }
    }

    // Runtime permission for RECORD_AUDIO (voice commands)
    val micPermissionDeniedMsg = stringResource(R.string.mic_permission_denied)
    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startVoiceCapture(requireVoiceMatch = isDeviceLocked)
        } else {
            viewModel.emitMessage(micPermissionDeniedMsg)
        }
    }

    // Track pending enroll/test action when asking RECORD_AUDIO from Tools tab
    var pendingMicAction by remember { mutableStateOf<String?>(null) }
    val voiceToolPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val action = pendingMicAction
        pendingMicAction = null
        if (granted) {
            when (action) {
                "enroll" -> viewModel.recordVoiceEnrollmentSample()
                "test" -> viewModel.testVoiceMatch()
            }
        } else {
            viewModel.emitMessage(micPermissionDeniedMsg)
        }
    }

    // Runtime permission for POST_NOTIFICATIONS (Android 13+ background mode notification)
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.setBackgroundMode(true)
        } else {
            viewModel.emitMessage("Background notification ke liye permission zaroori hai.")
        }
    }

    // Multiple permissions launcher for Hands-Free "Hey Saathi" mode
    val wakePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val micOk = result[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (micOk) {
            viewModel.setWakeWordMode(true)
        } else {
            viewModel.emitMessage("Hey Saathi ke liye Microphone permission zaroori hai.")
        }
    }

    val handleMicClick: () -> Unit = {
        if (isListening) {
            viewModel.stopVoiceCapture()
        } else {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                viewModel.startVoiceCapture(requireVoiceMatch = isDeviceLocked)
            } else {
                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    // Trigger voice listening automatically when launched from notification "Speak" / Assistant button
    LaunchedEffect(voiceTriggerNonce) {
        if (voiceTriggerNonce > 0) {
            currentTab = AppDestination.ASSISTANT
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                viewModel.startVoiceCapture(requireVoiceMatch = isDeviceLocked)
            } else {
                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    val runWithMicPermission: (String, () -> Unit) -> Unit = { tag, action ->
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            action()
        } else {
            pendingMicAction = tag
            voiceToolPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val handleBackgroundToggle: (Boolean) -> Unit = { enable ->
        if (!enable) {
            viewModel.setBackgroundMode(false)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                viewModel.setBackgroundMode(true)
            } else {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            viewModel.setBackgroundMode(true)
        }
    }

    val handleWakeWordToggle: (Boolean) -> Unit = { enable ->
        if (!enable) {
            viewModel.setWakeWordMode(false)
        } else {
            val missing = mutableListOf<String>()
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                missing.add(Manifest.permission.RECORD_AUDIO)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                missing.add(Manifest.permission.POST_NOTIFICATIONS)
            }
            if (missing.isEmpty()) {
                viewModel.setWakeWordMode(true)
            } else {
                wakePermissionLauncher.launch(missing.toTypedArray())
            }
        }
    }

    val submitCurrentInput: () -> Unit = {
        val toSend = inputText
        inputText = ""
        viewModel.sendCommand(toSend)
    }

    val runAndSwitchToAssistant: (String) -> Unit = { prompt ->
        currentTab = AppDestination.ASSISTANT
        viewModel.sendCommand(prompt)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = ObsidianVoid,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = SlateCardElevated,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                }
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = ObsidianSurface,
                        tonalElevation = 0.dp,
                        modifier = Modifier.navigationBarsPadding()
                    ) {
                        AppDestination.entries.forEach { dest ->
                            val selected = currentTab == dest
                            val (labelRes, selectedIcon, unselectedIcon, tag) = navMeta(dest)
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    currentTab = dest
                                    if (dest == AppDestination.TOOLS) viewModel.refreshDeviceStatus()
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) selectedIcon else unselectedIcon,
                                        contentDescription = stringResource(labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(labelRes),
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ElectricCyan,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = DeepTealContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag(tag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = ObsidianSurface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        AppDestination.entries.forEach { dest ->
                            val selected = currentTab == dest
                            val (labelRes, selectedIcon, unselectedIcon, tag) = navMeta(dest)
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    currentTab = dest
                                    if (dest == AppDestination.TOOLS) viewModel.refreshDeviceStatus()
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) selectedIcon else unselectedIcon,
                                        contentDescription = stringResource(labelRes)
                                    )
                                },
                                label = { Text(stringResource(labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = ElectricCyan,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = DeepTealContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag(tag)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .imePadding()
                ) {
                    when (currentTab) {
                        AppDestination.ASSISTANT -> {
                            AssistantScreen(
                                messages = messages,
                                assistantState = assistantState,
                                deviceStatus = deviceStatus,
                                ttsEnabled = ttsEnabled,
                                isDeviceLocked = isDeviceLocked,
                                isVoiceLockEnabled = voiceMatchState.isVoiceLockEnabled,
                                pendingLockCount = pendingLockActions.size,
                                onUnlockAndRun = {
                                    onRequestUnlockAndRun { viewModel.flushPendingLockActions() }
                                },
                                onToggleTts = viewModel::toggleTts,
                                onClearChat = viewModel::clearConversation,
                                onSuggestionClick = { viewModel.sendCommand(it) },
                                onRerunAction = viewModel::rerunAction,
                                onToggleTorch = viewModel::toggleTorchDirect,
                                onRetryError = { viewModel.sendCommand(it) },
                                composerContent = {
                                    ComposerBar(
                                        inputText = inputText,
                                        onInputChange = { inputText = it },
                                        isListening = isListening,
                                        partialVoiceText = partialVoiceText,
                                        rmsLevel = rmsLevel,
                                        isThinking = assistantState is AssistantUiState.Thinking,
                                        attachedImage = attachedImage,
                                        onAttachPhoto = {
                                            photoPickerLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        onRemovePhoto = viewModel::clearAttachedPhoto,
                                        onMicClick = handleMicClick,
                                        onSendClick = submitCurrentInput
                                    )
                                }
                            )
                        }

                        AppDestination.TOOLS -> {
                            ToolsScreen(
                                deviceStatus = deviceStatus,
                                shortcuts = shortcuts,
                                isBackgroundRunning = isBackgroundRunning,
                                isWakeWordActive = isWakeWordActive,
                                voiceMatchState = voiceMatchState,
                                liveMicLevel = liveEnrollMicLevel,
                                isVoiceBusy = isVoiceBusy,
                                onToggleBackgroundMode = handleBackgroundToggle,
                                onToggleWakeWord = handleWakeWordToggle,
                                onToggleLockScreen = viewModel::setLockScreenMode,
                                onToggleVoiceLock = viewModel::setVoiceLockMode,
                                onEnrollVoiceSample = {
                                    runWithMicPermission("enroll") { viewModel.recordVoiceEnrollmentSample() }
                                },
                                onTestVoiceMatch = {
                                    runWithMicPermission("test") { viewModel.testVoiceMatch() }
                                },
                                onVoiceThresholdChange = viewModel::setVoiceMatchThreshold,
                                onClearVoiceprint = viewModel::clearVoiceprint,
                                onOpenDefaultAssistantSettings = viewModel::openDefaultAssistantSettings,
                                onRefreshStatus = viewModel::refreshDeviceStatus,
                                onToggleTorch = viewModel::toggleTorchDirect,
                                onMediaVolumeChange = viewModel::setMediaVolumeDirect,
                                onRingVolumeChange = viewModel::setRingVolumeDirect,
                                onQuickAction = viewModel::runQuickAction,
                                onRunShortcut = runAndSwitchToAssistant,
                                onAddShortcut = { t, p -> viewModel.addShortcut(t, p) },
                                onDeleteShortcut = viewModel::deleteShortcut
                            )
                        }

                        AppDestination.HISTORY -> {
                            HistoryScreen(
                                history = history,
                                onRerunCommand = runAndSwitchToAssistant,
                                onDeleteItem = viewModel::deleteHistoryItem,
                                onClearAll = viewModel::clearAllHistory
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class NavMeta(
    val labelRes: Int,
    val selectedIcon: androidx.compose.ui.graphics.vector.ImageVector,
    val unselectedIcon: androidx.compose.ui.graphics.vector.ImageVector,
    val testTag: String
)

private fun navMeta(dest: AppDestination): NavMeta = when (dest) {
    AppDestination.ASSISTANT -> NavMeta(
        R.string.nav_assistant, Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_assistant"
    )
    AppDestination.TOOLS -> NavMeta(
        R.string.nav_tools, Icons.Rounded.Dashboard, Icons.Outlined.Dashboard, "nav_tools"
    )
    AppDestination.HISTORY -> NavMeta(
        R.string.nav_history, Icons.Rounded.History, Icons.Outlined.History, "nav_history"
    )
}
