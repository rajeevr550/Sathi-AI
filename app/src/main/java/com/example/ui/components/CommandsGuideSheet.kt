package com.example.ui.components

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.DeepTealContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.SlateCard
import com.example.ui.theme.SlateCardElevated
import com.example.ui.theme.WarmAmber

private data class CommandCategory(
    val title: String,
    val badge: String,
    val badgeIsInstant: Boolean,
    val icon: ImageVector,
    val tint: Color,
    val examples: List<String>
)

private val commandCategories = listOf(
    CommandCategory(
        title = "Torch & Status",
        badge = "INSTANT",
        badgeIsInstant = true,
        icon = Icons.Rounded.FlashlightOn,
        tint = WarmAmber,
        examples = listOf("Torch on", "Torch off", "Battery status", "Phone status")
    ),
    CommandCategory(
        title = "Volume & Audio",
        badge = "INSTANT",
        badgeIsInstant = true,
        icon = Icons.Rounded.VolumeUp,
        tint = ElectricCyan,
        examples = listOf("Volume 70%", "Volume full", "Ring volume 50%", "Mute karo")
    ),
    CommandCategory(
        title = "Apps & Camera",
        badge = "INSTANT",
        badgeIsInstant = true,
        icon = Icons.Rounded.Apps,
        tint = EmeraldSuccess,
        examples = listOf("Camera kholo", "YouTube kholo", "WhatsApp kholo", "Calculator kholo")
    ),
    CommandCategory(
        title = "Settings",
        badge = "INSTANT",
        badgeIsInstant = true,
        icon = Icons.Rounded.Settings,
        tint = ElectricCyan,
        examples = listOf("Wi-Fi settings", "Bluetooth settings", "Display settings", "Airplane mode")
    ),
    CommandCategory(
        title = "Alarm & Timer",
        badge = "FAST",
        badgeIsInstant = true,
        icon = Icons.Rounded.Alarm,
        tint = WarmAmber,
        examples = listOf("5 minute timer", "Subah 7 baje alarm laga do", "Kal 6:30 AM gym alarm")
    ),
    CommandCategory(
        title = "Call, SMS & WhatsApp",
        badge = "AI",
        badgeIsInstant = false,
        icon = Icons.Rounded.Call,
        tint = EmeraldSuccess,
        examples = listOf(
            "Call 9876543210",
            "WhatsApp message draft karo ki main 10 min mein aa raha hoon",
            "Boss ko sick leave email likho"
        )
    ),
    CommandCategory(
        title = "Maps, YouTube & Web",
        badge = "AI",
        badgeIsInstant = false,
        icon = Icons.Rounded.Map,
        tint = ElectricCyan,
        examples = listOf(
            "YouTube par lofi study music search karo",
            "Google Maps par nearest hospital dikhao",
            "Search today weather in Delhi"
        )
    ),
    CommandCategory(
        title = "Multi-Task & Smart AI",
        badge = "AI",
        badgeIsInstant = false,
        icon = Icons.Rounded.AutoAwesome,
        tint = WarmAmber,
        examples = listOf(
            "Torch on karo aur volume 50% kar do",
            "Mera battery aur storage check karo aur calculator kholo",
            "Photo attach karke pucho: isme kya likha hai?"
        )
    )
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CommandsGuideSheet(
    onDismiss: () -> Unit,
    onSelectCommand: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianSurface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(DeepTealContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = null,
                        tint = ElectricCyan,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Kya Command Dein?",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Kisi bhi command par tap karein — turant chalega",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_commands_sheet")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            LazyColumn(
                contentPadding = PaddingValues(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(commandCategories, key = { it.title }) { cat ->
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = SlateCard,
                        border = BorderStroke(1.dp, HairlineBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = cat.icon,
                                    contentDescription = null,
                                    tint = cat.tint,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = cat.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (cat.badgeIsInstant) EmeraldContainer else DeepTealContainer
                                ) {
                                    Text(
                                        text = cat.badge,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (cat.badgeIsInstant) EmeraldSuccess else ElectricCyan,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                cat.examples.forEach { cmd ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = SlateCardElevated,
                                        border = BorderStroke(1.dp, HairlineBorder),
                                        modifier = Modifier
                                            .testTag("guide_cmd_${cmd.lowercase().replace(" ", "_").take(24)}")
                                            .clickable {
                                                onDismiss()
                                                onSelectCommand(cmd)
                                            }
                                    ) {
                                        Text(
                                            text = cmd,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
