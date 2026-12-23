package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ActionStatus
import com.example.data.ActionType
import com.example.data.DeviceAction
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralError
import com.example.ui.theme.DeepTealContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.SlateCardElevated
import com.example.ui.theme.WarmAmber

fun iconForAction(type: ActionType): ImageVector = when (type) {
    ActionType.FLASHLIGHT -> Icons.Rounded.FlashlightOn
    ActionType.SET_VOLUME -> Icons.Rounded.VolumeUp
    ActionType.SET_ALARM -> Icons.Rounded.Alarm
    ActionType.SET_TIMER -> Icons.Rounded.Timer
    ActionType.CALL_DIAL -> Icons.Rounded.Call
    ActionType.SEND_SMS -> Icons.Rounded.Sms
    ActionType.SEND_WHATSAPP -> Icons.Rounded.Chat
    ActionType.SEND_EMAIL -> Icons.Rounded.Email
    ActionType.OPEN_APP -> Icons.Rounded.Apps
    ActionType.OPEN_CAMERA -> Icons.Rounded.CameraAlt
    ActionType.OPEN_SETTINGS -> Icons.Rounded.Settings
    ActionType.WEB_SEARCH -> Icons.Rounded.Public
    ActionType.YOUTUBE_SEARCH -> Icons.Rounded.PlayCircle
    ActionType.MAPS_SEARCH -> Icons.Rounded.Map
    ActionType.OPEN_URL -> Icons.Rounded.Language
    ActionType.CREATE_CALENDAR_EVENT -> Icons.Rounded.Event
    ActionType.COPY_CLIPBOARD -> Icons.Rounded.ContentCopy
    ActionType.SHARE_TEXT -> Icons.Rounded.Share
    ActionType.DEVICE_STATUS -> Icons.Rounded.BatteryChargingFull
}

fun accentForAction(type: ActionType): Color = when (type) {
    ActionType.FLASHLIGHT, ActionType.SET_ALARM, ActionType.SET_TIMER -> WarmAmber
    ActionType.CALL_DIAL, ActionType.SEND_SMS, ActionType.SEND_WHATSAPP, ActionType.DEVICE_STATUS -> EmeraldSuccess
    ActionType.YOUTUBE_SEARCH -> CoralError
    else -> ElectricCyan
}

@Composable
fun ActionExecutionCard(
    action: DeviceAction,
    onRunAgain: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = accentForAction(action.type)
    val (badgeText, badgeBg, badgeFg) = when (action.status) {
        ActionStatus.EXECUTED -> Triple(stringResource(R.string.action_status_executed), EmeraldContainer, EmeraldSuccess)
        ActionStatus.OPENED -> Triple(stringResource(R.string.action_status_opened), DeepTealContainer, ElectricCyan)
        ActionStatus.INFO -> Triple(stringResource(R.string.action_status_info), AmberContainer, WarmAmber)
        ActionStatus.FAILED -> Triple(stringResource(R.string.action_status_failed), CoralContainer, CoralError)
        ActionStatus.READY -> Triple(stringResource(R.string.action_status_ready), DeepTealContainer, ElectricCyan)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("action_card_${action.type.wireName}")
            .clickable(onClick = onRunAgain),
        shape = RoundedCornerShape(18.dp),
        color = SlateCardElevated,
        border = BorderStroke(
            width = 1.dp,
            color = if (action.status == ActionStatus.FAILED) CoralError.copy(alpha = 0.45f) else HairlineBorder
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = iconForAction(action.type),
                    contentDescription = action.title,
                    tint = accent,
                    modifier = Modifier.size(21.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = action.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        color = badgeBg,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeFg,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                val detail = action.resultMessage.ifBlank { action.subtitle }
                if (detail.isNotBlank()) {
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (action.status == ActionStatus.OPENED) {
                        Icons.AutoMirrored.Rounded.OpenInNew
                    } else {
                        Icons.Rounded.Refresh
                    },
                    contentDescription = stringResource(R.string.run_again),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
