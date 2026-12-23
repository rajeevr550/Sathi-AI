package com.example.data

import android.graphics.Bitmap
import androidx.compose.runtime.Immutable
import java.util.UUID

enum class ActionType(val wireName: String, val category: String) {
    FLASHLIGHT("flashlight", "Hardware"),
    SET_VOLUME("set_volume", "Audio"),
    SET_ALARM("set_alarm", "Clock"),
    SET_TIMER("set_timer", "Clock"),
    CALL_DIAL("call_dial", "Comms"),
    SEND_SMS("send_sms", "Comms"),
    SEND_WHATSAPP("send_whatsapp", "Comms"),
    SEND_EMAIL("send_email", "Comms"),
    OPEN_APP("open_app", "Apps"),
    OPEN_CAMERA("open_camera", "Media"),
    OPEN_SETTINGS("open_settings", "System"),
    WEB_SEARCH("web_search", "Web"),
    YOUTUBE_SEARCH("youtube_search", "Media"),
    MAPS_SEARCH("maps_search", "Travel"),
    OPEN_URL("open_url", "Web"),
    CREATE_CALENDAR_EVENT("create_calendar_event", "Schedule"),
    COPY_CLIPBOARD("copy_clipboard", "Utility"),
    SHARE_TEXT("share_text", "Utility"),
    DEVICE_STATUS("device_status", "System");

    companion object {
        fun fromWire(value: String): ActionType? {
            val normalized = value.trim().lowercase()
            return entries.firstOrNull { it.wireName == normalized }
        }
    }
}

enum class ActionStatus {
    READY,
    EXECUTED,
    OPENED,
    INFO,
    FAILED
}

@Immutable
data class DeviceAction(
    val id: String = UUID.randomUUID().toString(),
    val type: ActionType,
    val title: String,
    val subtitle: String = "",
    val params: Map<String, String> = emptyMap(),
    val status: ActionStatus = ActionStatus.READY,
    val resultMessage: String = ""
)

@Immutable
data class DeviceStatus(
    val batteryPercent: Int = 0,
    val isCharging: Boolean = false,
    val networkLabel: String = "Checking…",
    val isNetworkConnected: Boolean = false,
    val storageFreeGb: Float = 0f,
    val storageTotalGb: Float = 1f,
    val mediaVolumePercent: Int = 0,
    val ringVolumePercent: Int = 0,
    val isTorchOn: Boolean = false,
    val isTorchAvailable: Boolean = true,
    val ringerModeLabel: String = "Normal"
)

enum class MessageRole {
    USER,
    ASSISTANT,
    ERROR
}

@Immutable
data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: MessageRole,
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val actions: List<DeviceAction> = emptyList(),
    val attachedImage: Bitmap? = null,
    val userPromptRef: String? = null
)

@Immutable
data class QuickSuggestion(
    val label: String,
    val prompt: String
)

enum class AppDestination {
    ASSISTANT,
    TOOLS,
    HISTORY
}
