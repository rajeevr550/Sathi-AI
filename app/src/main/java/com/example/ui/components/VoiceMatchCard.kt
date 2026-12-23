package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.device.VoiceMatchState
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralError
import com.example.ui.theme.DeepTealContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.SlateCard
import com.example.ui.theme.SlateCardElevated
import com.example.ui.theme.VoidOnPrimary
import com.example.ui.theme.WarmAmber

@Composable
fun VoiceMatchCard(
    state: VoiceMatchState,
    liveMicLevel: Float,
    isBusy: Boolean,
    onToggleLockScreen: (Boolean) -> Unit,
    onToggleVoiceLock: (Boolean) -> Unit,
    onEnrollSample: () -> Unit,
    onTestMatch: () -> Unit,
    onThresholdChange: (Int) -> Unit,
    onClearVoiceprint: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = SlateCard,
        border = BorderStroke(
            1.dp,
            if (state.isVoiceLockEnabled) EmeraldSuccess.copy(alpha = 0.55f) else HairlineBorder
        ),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header + Lock Screen Mode toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(
                            if (state.isLockScreenEnabled) DeepTealContainer else SlateCardElevated
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "Lock Screen Mode",
                        tint = if (state.isLockScreenEnabled) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant,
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
                            text = "Lock Screen Mode",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (state.isLockScreenEnabled) DeepTealContainer else SlateCardElevated
                        ) {
                            Text(
                                text = if (state.isLockScreenEnabled) "ON" else "OFF",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (state.isLockScreenEnabled) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = "Phone lock hone par bhi Saathi AI aur controls chalayein",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = state.isLockScreenEnabled,
                    onCheckedChange = onToggleLockScreen,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = VoidOnPrimary,
                        checkedTrackColor = ElectricCyan,
                        uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        uncheckedTrackColor = SlateCardElevated
                    ),
                    modifier = Modifier.testTag("lock_screen_switch")
                )
            }

            // Voice Match Lock toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(
                            if (state.isVoiceLockEnabled) EmeraldContainer else SlateCardElevated
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VerifiedUser,
                        contentDescription = "Voice Match Lock",
                        tint = if (state.isVoiceLockEnabled) EmeraldSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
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
                            text = "Voice Match Lock",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val badgeLabel = when {
                            state.isVoiceLockEnabled -> "LOCKED"
                            state.isEnrolled -> "READY"
                            else -> "ENROLL"
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = when {
                                state.isVoiceLockEnabled -> EmeraldContainer
                                state.isEnrolled -> DeepTealContainer
                                else -> WarmAmber.copy(alpha = 0.2f)
                            }
                        ) {
                            Text(
                                text = badgeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = when {
                                    state.isVoiceLockEnabled -> EmeraldSuccess
                                    state.isEnrolled -> ElectricCyan
                                    else -> WarmAmber
                                },
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = "Sirf aapki awaaz match hone par hi commands execute hongi",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = state.isVoiceLockEnabled,
                    onCheckedChange = onToggleVoiceLock,
                    enabled = state.isEnrolled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = VoidOnPrimary,
                        checkedTrackColor = EmeraldSuccess,
                        uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        uncheckedTrackColor = SlateCardElevated
                    ),
                    modifier = Modifier.testTag("voice_match_lock_switch")
                )
            }

            // Live recording level bar when enrolling or testing
            if (isBusy) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ElectricCyan.copy(alpha = 0.1f),
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        LinearProgressIndicator(
                            progress = { liveMicLevel.coerceIn(0.08f, 1f) },
                            color = ElectricCyan,
                            trackColor = SlateCardElevated,
                            modifier = Modifier
                                .weight(1f)
                                .height(6.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                        Text(
                            text = "Speak now",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan
                        )
                    }
                }
            }

            // Last verification result banner
            if (state.lastScorePercent != null && state.lastMatched != null) {
                val ok = state.lastMatched
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (ok) EmeraldContainer else CoralContainer
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (ok) {
                                "Last Check: ${state.lastScorePercent}% MATCHED"
                            } else {
                                "Last Check: ${state.lastScorePercent}% MISMATCH — BLOCKED"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (ok) EmeraldSuccess else CoralError,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "Min ${state.thresholdPercent}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Enroll & Test buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onEnrollSample,
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (state.isEnrolled) DeepTealContainer else WarmAmber,
                        contentColor = if (state.isEnrolled) ElectricCyan else VoidOnPrimary
                    ),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("enroll_voice_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Mic,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = when {
                            state.isEnrolled -> "Re-Enroll (3/3)"
                            state.enrolledSamples > 0 -> "Sample ${state.enrolledSamples + 1}/3"
                            else -> "Enroll Voice (3x)"
                        },
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                if (state.isEnrolled) {
                    OutlinedButton(
                        onClick = onTestMatch,
                        enabled = !isBusy,
                        border = BorderStroke(1.dp, EmeraldSuccess.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("test_voice_match_button")
                    ) {
                        Text(
                            text = "Test",
                            style = MaterialTheme.typography.labelLarge,
                            color = EmeraldSuccess
                        )
                    }

                    IconButton(
                        onClick = onClearVoiceprint,
                        enabled = !isBusy,
                        modifier = Modifier.testTag("reset_voiceprint_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Reset voiceprint",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Threshold slider when enrolled
            if (state.isEnrolled) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Match Strictness",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${state.thresholdPercent}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = EmeraldSuccess
                        )
                    }
                    Slider(
                        value = state.thresholdPercent.toFloat(),
                        onValueChange = { onThresholdChange(it.toInt()) },
                        valueRange = 55f..90f,
                        colors = SliderDefaults.colors(
                            thumbColor = EmeraldSuccess,
                            activeTrackColor = EmeraldSuccess,
                            inactiveTrackColor = SlateCardElevated
                        ),
                        modifier = Modifier.testTag("voice_threshold_slider")
                    )
                }
            }

            Text(
                text = "Note: On-device voice matching personalization ke liye hai (private, locally saved). Bank/sensitive unlock ke liye Android PIN/fingerprint hi use karein.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
            )
        }
    }
}
