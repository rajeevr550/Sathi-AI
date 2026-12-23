package com.example.device

import com.example.data.ActionType
import com.example.data.DeviceAction
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * In-memory queue for external app-launch commands requested while the phone is locked.
 * Hardware, audio, alarm, timer, status, clipboard, and secure camera commands execute immediately
 * on the lock screen; app-UI actions (WhatsApp, YouTube, Maps, Settings, Dialer, etc.) are queued
 * and executed automatically the instant the user unlocks with fingerprint/face/PIN.
 */
object PendingLockActionQueue {
    private val _pending = MutableStateFlow<List<DeviceAction>>(emptyList())
    val pending: StateFlow<List<DeviceAction>> = _pending.asStateFlow()

    fun enqueue(action: DeviceAction) {
        _pending.value = (_pending.value + action).takeLast(6)
    }

    fun drainAll(): List<DeviceAction> {
        val current = _pending.value
        _pending.value = emptyList()
        return current
    }

    fun clear() {
        _pending.value = emptyList()
    }

    fun requiresUnlockToShowUi(type: ActionType): Boolean = when (type) {
        ActionType.FLASHLIGHT,
        ActionType.SET_VOLUME,
        ActionType.DEVICE_STATUS,
        ActionType.COPY_CLIPBOARD,
        ActionType.SET_ALARM,
        ActionType.SET_TIMER,
        ActionType.OPEN_CAMERA -> false
        ActionType.CALL_DIAL,
        ActionType.SEND_SMS,
        ActionType.SEND_WHATSAPP,
        ActionType.SEND_EMAIL,
        ActionType.OPEN_APP,
        ActionType.OPEN_SETTINGS,
        ActionType.WEB_SEARCH,
        ActionType.YOUTUBE_SEARCH,
        ActionType.MAPS_SEARCH,
        ActionType.OPEN_URL,
        ActionType.CREATE_CALENDAR_EVENT,
        ActionType.SHARE_TEXT -> true
    }
}
