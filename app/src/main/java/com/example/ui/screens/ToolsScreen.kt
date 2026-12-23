package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ActionType
import com.example.data.CustomShortcutEntity
import com.example.data.DeviceAction
import com.example.data.DeviceStatus
import com.example.device.VoiceMatchState
import com.example.ui.components.VoiceMatchCard
import com.example.ui.theme.CoralError
import com.example.ui.theme.DeepTealContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SlateCard
import com.example.ui.theme.SlateCardElevated
import com.example.ui.theme.VoidOnPrimary
import com.example.ui.theme.WarmAmber
import java.util.Locale

private data class QuickToolTile(
    val id: String,
    val label: String,
    val sub: String,
    val icon: ImageVector,
    val tint: Color,
    val action: DeviceAction
)

private val quickTools = listOf(
    QuickToolTile(
        "alarm", "Set Alarm", "7:00 AM", Icons.Rounded.Alarm, WarmAmber,
        DeviceAction(type = ActionType.SET_ALARM, title = "Morning Alarm", params = mapOf("hour" to "7", "minute" to "0", "label" to "Morning Alarm"))
    ),
    QuickToolTile(
        "timer", "5m Timer", "Clock", Icons.Rounded.Timer, WarmAmber,
        DeviceAction(type = ActionType.SET_TIMER, title = "5 Min Timer", params = mapOf("seconds" to "300", "label" to "Timer"))
    ),
    QuickToolTile(
        "camera", "Camera", "Launch", Icons.Rounded.CameraAlt, ElectricCyan,
        DeviceAction(type = ActionType.OPEN_CAMERA, title = "Open Camera")
    ),
    QuickToolTile(
        "dialer", "Phone Dialer", "Calls", Icons.Rounded.Call, EmeraldSuccess,
        DeviceAction(type = ActionType.CALL_DIAL, title = "Open Dialer")
    ),
    QuickToolTile(
        "whatsapp", "WhatsApp", "Draft", Icons.Rounded.Chat, EmeraldSuccess,
        DeviceAction(type = ActionType.SEND_WHATSAPP, title = "Open WhatsApp", params = mapOf("message" to ""))
    ),
    QuickToolTile(
        "email", "Email", "Compose", Icons.Rounded.Email, ElectricCyan,
        DeviceAction(type = ActionType.SEND_EMAIL, title = "Compose Email")
    ),
    QuickToolTile(
        "wifi", "Wi-Fi", "Settings", Icons.Rounded.Wifi, ElectricCyan,
        DeviceAction(type = ActionType.OPEN_SETTINGS, title = "Wi-Fi Settings", params = mapOf("setting" to "wifi"))
    ),
    QuickToolTile(
        "bluetooth", "Bluetooth", "Settings", Icons.Rounded.Bluetooth, ElectricCyan,
        DeviceAction(type = ActionType.OPEN_SETTINGS, title = "Bluetooth Settings", params = mapOf("setting" to "bluetooth"))
    ),
    QuickToolTile(
        "display", "Display", "Brightness", Icons.Rounded.Brightness6, WarmAmber,
        DeviceAction(type = ActionType.OPEN_SETTINGS, title = "Display Settings", params = mapOf("setting" to "display"))
    ),
    QuickToolTile(
        "youtube", "YouTube", "Open App", Icons.Rounded.PlayCircle, CoralError,
        DeviceAction(type = ActionType.YOUTUBE_SEARCH, title = "Open YouTube", params = mapOf("query" to ""))
    ),
    QuickToolTile(
        "maps", "Maps", "Explore", Icons.Rounded.Map, EmeraldSuccess,
        DeviceAction(type = ActionType.MAPS_SEARCH, title = "Open Maps", params = mapOf("query" to "nearby"))
    ),
    QuickToolTile(
        "calc", "Calculator", "Open App", Icons.Rounded.Calculate, ElectricCyan,
        DeviceAction(type = ActionType.OPEN_APP, title = "Calculator", params = mapOf("app" to "calculator"))
    ),
    QuickToolTile(
        "calendar", "New Event", "Schedule", Icons.Rounded.Event, WarmAmber,
        DeviceAction(type = ActionType.CREATE_CALENDAR_EVENT, title = "New Event", params = mapOf("title" to "Reminder"))
    ),
    QuickToolTile(
        "settings", "All Settings", "System", Icons.Rounded.Settings, ElectricCyan,
        DeviceAction(type = ActionType.OPEN_SETTINGS, title = "Settings", params = mapOf("setting" to "main"))
    )
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ToolsScreen(
    deviceStatus: DeviceStatus,
    shortcuts: List<CustomShortcutEntity>,
    isBackgroundRunning: Boolean,
    isWakeWordActive: Boolean,
    voiceMatchState: VoiceMatchState,
    liveMicLevel: Float,
    isVoiceBusy: Boolean,
    onToggleBackgroundMode: (Boolean) -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onToggleLockScreen: (Boolean) -> Unit,
    onToggleVoiceLock: (Boolean) -> Unit,
    onEnrollVoiceSample: () -> Unit,
    onTestVoiceMatch: () -> Unit,
    onVoiceThresholdChange: (Int) -> Unit,
    onClearVoiceprint: () -> Unit,
    onOpenDefaultAssistantSettings: () -> Unit,
    onRefreshStatus: () -> Unit,
    onToggleTorch: () -> Unit,
    onMediaVolumeChange: (Int) -> Unit,
    onRingVolumeChange: (Int) -> Unit,
    onQuickAction: (DeviceAction) -> Unit,
    onRunShortcut: (String) -> Unit,
    onAddShortcut: (String, String) -> Unit,
    onDeleteShortcut: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var showAddDialog by remember { mutableStateOf(false) }

    if (showAddDialog) {
        AddShortcutDialog(
            onDismiss = { showAddDialog = false },
            onSave = { title, cmd ->
                onAddShortcut(title, cmd)
                showAddDialog = false
            }
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF0C1628), ObsidianVoid, ObsidianVoid)
                )
            ),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Device Hub",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Direct phone controls & custom AI routines",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onRefreshStatus,
                        modifier = Modifier.testTag("refresh_status_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh device status",
                            tint = ElectricCyan,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            // Live Device Status Card
            item {
                LiveStatusCard(
                    status = deviceStatus,
                    onToggleTorch = onToggleTorch,
                    onMediaVolumeChange = onMediaVolumeChange,
                    onRingVolumeChange = onRingVolumeChange
                )
            }

            // Background & Hands-Free OK Google Mode Card
            item {
                BackgroundModeCard(
                    isRunning = isBackgroundRunning,
                    isWakeWordActive = isWakeWordActive,
                    onToggleBackground = onToggleBackgroundMode,
                    onToggleWakeWord = onToggleWakeWord,
                    onOpenDefaultAssistant = onOpenDefaultAssistantSettings
                )
            }

            // Lock Screen & Voice Match Studio Card
            item {
                VoiceMatchCard(
                    state = voiceMatchState,
                    liveMicLevel = liveMicLevel,
                    isBusy = isVoiceBusy,
                    onToggleLockScreen = onToggleLockScreen,
                    onToggleVoiceLock = onToggleVoiceLock,
                    onEnrollSample = onEnrollVoiceSample,
                    onTestMatch = onTestVoiceMatch,
                    onThresholdChange = onVoiceThresholdChange,
                    onClearVoiceprint = onClearVoiceprint
                )
            }

            // Quick Actions Grid Header
            item {
                Text(
                    text = stringResource(R.string.quick_actions_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            item {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    maxItemsInEachRow = 3
                ) {
                    quickTools.forEach { tile ->
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_tool_${tile.id}")
                                .clickable { onQuickAction(tile.action) },
                            shape = RoundedCornerShape(18.dp),
                            color = SlateCard,
                            border = BorderStroke(1.dp, HairlineBorder)
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 14.dp, horizontal = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(tile.tint.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = tile.icon,
                                        contentDescription = tile.label,
                                        tint = tile.tint,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Text(
                                    text = tile.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = tile.sub,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // Custom AI Shortcuts section
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.shortcuts_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { showAddDialog = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DeepTealContainer,
                            contentColor = ElectricCyan
                        ),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("add_shortcut_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.add_shortcut),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }

            if (shortcuts.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = SlateCard,
                        border = BorderStroke(1.dp, HairlineBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(WarmAmber.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Bolt,
                                    contentDescription = null,
                                    tint = WarmAmber,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.shortcut_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(shortcuts, key = { it.id }) { shortcut ->
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = SlateCardElevated,
                        border = BorderStroke(1.dp, HairlineBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("shortcut_card_${shortcut.id}")
                            .clickable { onRunShortcut(shortcut.commandPrompt) }
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(WarmAmber.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Run shortcut",
                                    tint = WarmAmber,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = shortcut.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = shortcut.commandPrompt,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { onDeleteShortcut(shortcut.id) },
                                modifier = Modifier.testTag("delete_shortcut_${shortcut.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = stringResource(R.string.delete),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun BackgroundModeCard(
    isRunning: Boolean,
    isWakeWordActive: Boolean,
    onToggleBackground: (Boolean) -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onOpenDefaultAssistant: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = if (isRunning || isWakeWordActive) DeepTealContainer.copy(alpha = 0.45f) else SlateCard,
        border = BorderStroke(
            1.dp,
            if (isWakeWordActive) WarmAmber.copy(alpha = 0.6f)
            else if (isRunning) ElectricCyan.copy(alpha = 0.55f)
            else HairlineBorder
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Row 1: Hands-free "Hey Saathi" wake word
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(
                            if (isWakeWordActive) WarmAmber.copy(alpha = 0.18f) else SlateCardElevated
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.NotificationsActive,
                        contentDescription = "Hey Saathi Hands-Free",
                        tint = if (isWakeWordActive) WarmAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "\"Hey Saathi\" Mode",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (isWakeWordActive) WarmAmber.copy(alpha = 0.2f) else SlateCardElevated
                        ) {
                            Text(
                                text = if (isWakeWordActive) "LISTENING" else "OFF",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isWakeWordActive) WarmAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = "OK Google ki tarah \"Hey Saathi torch on\" ya \"OK Saathi\" bolein",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = isWakeWordActive,
                    onCheckedChange = onToggleWakeWord,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = VoidOnPrimary,
                        checkedTrackColor = WarmAmber,
                        uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        uncheckedTrackColor = SlateCardElevated
                    ),
                    modifier = Modifier.testTag("wake_word_switch")
                )
            }

            // Row 2: Persistent Background Notification
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(
                            if (isRunning) ElectricCyan.copy(alpha = 0.18f) else SlateCardElevated
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = "Background Mode",
                        tint = if (isRunning) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Background Mode",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (isRunning) EmeraldSuccess.copy(alpha = 0.18f) else SlateCardElevated
                        ) {
                            Text(
                                text = if (isRunning) "ACTIVE" else "OFF",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isRunning) EmeraldSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = "Notification bar se inline command, Speak aur Torch chalayein",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = isRunning,
                    onCheckedChange = onToggleBackground,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = VoidOnPrimary,
                        checkedTrackColor = ElectricCyan,
                        uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        uncheckedTrackColor = SlateCardElevated
                    ),
                    modifier = Modifier.testTag("background_mode_switch")
                )
            }

            // Row 3: Set as Default Digital Assistant button
            Button(
                onClick = onOpenDefaultAssistant,
                colors = ButtonDefaults.buttonColors(
                    containerColor = SlateCardElevated,
                    contentColor = ElectricCyan
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("set_default_assistant_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Set as Default Assistant (Power/Home Button)",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun LiveStatusCard(
    status: DeviceStatus,
    onToggleTorch: () -> Unit,
    onMediaVolumeChange: (Int) -> Unit,
    onRingVolumeChange: (Int) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = SlateCard,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatusStatTile(
                    icon = if (status.isCharging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd,
                    label = stringResource(R.string.status_battery),
                    value = "${status.batteryPercent}%",
                    sub = if (status.isCharging) "Charging" else status.ringerModeLabel,
                    tint = if (status.batteryPercent > 25) EmeraldSuccess else CoralError,
                    modifier = Modifier.weight(1f)
                )
                StatusStatTile(
                    icon = Icons.Rounded.Wifi,
                    label = stringResource(R.string.status_network),
                    value = status.networkLabel,
                    sub = if (status.isNetworkConnected) "Active" else "Disconnected",
                    tint = if (status.isNetworkConnected) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
            }

            // Storage progress bar
            val usedFraction = ((status.storageTotalGb - status.storageFreeGb) / status.storageTotalGb)
                .coerceIn(0f, 1f)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Storage,
                        contentDescription = null,
                        tint = ElectricCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.status_storage),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = String.format(
                            Locale.US,
                            "%.1f GB free / %.0f GB",
                            status.storageFreeGb,
                            status.storageTotalGb
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                LinearProgressIndicator(
                    progress = { usedFraction },
                    color = ElectricCyan,
                    trackColor = SlateCardElevated,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
            }

            // Flashlight live toggle row
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (status.isTorchOn) WarmAmber.copy(alpha = 0.14f) else SlateCardElevated,
                border = BorderStroke(1.dp, if (status.isTorchOn) WarmAmber.copy(alpha = 0.55f) else HairlineBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (status.isTorchOn) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff,
                        contentDescription = null,
                        tint = if (status.isTorchOn) WarmAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.status_torch),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (status.isTorchOn) "Light is currently ON" else "Tap switch to turn ON",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = status.isTorchOn,
                        onCheckedChange = { onToggleTorch() },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = VoidOnPrimary,
                            checkedTrackColor = WarmAmber,
                            uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            uncheckedTrackColor = SlateCard
                        ),
                        modifier = Modifier.testTag("tools_torch_switch")
                    )
                }
            }

            // Volume sliders
            VolumeControlRow(
                icon = Icons.Rounded.VolumeUp,
                label = stringResource(R.string.status_media_vol),
                percent = status.mediaVolumePercent,
                tint = ElectricCyan,
                onChange = onMediaVolumeChange,
                tag = "media_volume_slider"
            )
            VolumeControlRow(
                icon = Icons.Rounded.NotificationsActive,
                label = stringResource(R.string.status_ring_vol),
                percent = status.ringVolumePercent,
                tint = EmeraldSuccess,
                onChange = onRingVolumeChange,
                tag = "ring_volume_slider"
            )
        }
    }
}

@Composable
private fun StatusStatTile(
    icon: ImageVector,
    label: String,
    value: String,
    sub: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = SlateCardElevated,
        border = BorderStroke(1.dp, HairlineBorder)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = sub,
                style = MaterialTheme.typography.bodySmall,
                color = tint
            )
        }
    }
}

@Composable
private fun VolumeControlRow(
    icon: ImageVector,
    label: String,
    percent: Int,
    tint: Color,
    onChange: (Int) -> Unit,
    tag: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "$percent%",
                style = MaterialTheme.typography.labelMedium,
                color = tint
            )
        }
        Slider(
            value = percent.toFloat(),
            onValueChange = { onChange(it.toInt()) },
            valueRange = 0f..100f,
            colors = SliderDefaults.colors(
                thumbColor = tint,
                activeTrackColor = tint,
                inactiveTrackColor = SlateCardElevated
            ),
            modifier = Modifier.testTag(tag)
        )
    }
}

@Composable
private fun AddShortcutDialog(
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var prompt by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SlateCardElevated,
        title = { Text("New Custom Shortcut") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Shortcut Name") },
                    placeholder = { Text("e.g. Night Mode") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricCyan,
                        cursorColor = ElectricCyan
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("shortcut_title_input")
                )
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    label = { Text("Command for Saathi") },
                    placeholder = { Text("e.g. Torch band karo aur volume 20% karo") },
                    minLines = 2,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricCyan,
                        cursorColor = ElectricCyan
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("shortcut_command_input")
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(title, prompt) },
                enabled = title.isNotBlank() && prompt.isNotBlank(),
                modifier = Modifier.testTag("save_shortcut_button")
            ) {
                Text(stringResource(R.string.save), color = ElectricCyan)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
