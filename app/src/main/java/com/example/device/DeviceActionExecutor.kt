package com.example.device

import android.app.KeyguardManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import com.example.data.ActionStatus
import com.example.data.ActionType
import com.example.data.DeviceAction
import com.example.data.DeviceStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.URLEncoder
import kotlin.math.roundToInt

private const val TAG = "DeviceActionExecutor"

class DeviceActionExecutor(private val context: Context) {

    private val appContext = context.applicationContext
    private val cameraManager = appContext.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val clipboardManager = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    private val connectivityManager = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val _torchState = MutableStateFlow(false)
    val torchState: StateFlow<Boolean> = _torchState.asStateFlow()

    private val torchCameraId: String? = findFlashCameraId()

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId == torchCameraId) {
                _torchState.value = enabled
            }
        }
    }

    init {
        try {
            cameraManager?.registerTorchCallback(torchCallback, Handler(Looper.getMainLooper()))
        } catch (e: Exception) {
            Log.w(TAG, "Unable to register torch callback", e)
        }
    }

    fun isDeviceLocked(): Boolean {
        val km = appContext.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        return km?.isKeyguardLocked == true
    }

    fun release() {
        try {
            cameraManager?.unregisterTorchCallback(torchCallback)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to unregister torch callback", e)
        }
    }

    private fun findFlashCameraId(): String? {
        val manager = cameraManager ?: return null
        return try {
            manager.cameraIdList.firstOrNull { id ->
                val chars = manager.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val isBack = chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
                hasFlash && isBack
            } ?: manager.cameraIdList.firstOrNull { id ->
                manager.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error inspecting cameras for flash", e)
            null
        }
    }

    fun readDeviceStatus(): DeviceStatus {
        val batteryIntent = appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val batteryPct = if (level >= 0 && scale > 0) ((level * 100f) / scale).roundToInt() else 0
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val (connected, netLabel) = readNetworkInfo()
        val (freeGb, totalGb) = readStorageInfo()

        val mediaPct = readStreamVolumePercent(AudioManager.STREAM_MUSIC)
        val ringPct = readStreamVolumePercent(AudioManager.STREAM_RING)
        val ringerLabel = when (audioManager?.ringerMode) {
            AudioManager.RINGER_MODE_SILENT -> "Silent"
            AudioManager.RINGER_MODE_VIBRATE -> "Vibrate"
            else -> "Normal"
        }

        return DeviceStatus(
            batteryPercent = batteryPct.coerceIn(0, 100),
            isCharging = isCharging,
            networkLabel = netLabel,
            isNetworkConnected = connected,
            storageFreeGb = freeGb,
            storageTotalGb = totalGb.coerceAtLeast(0.1f),
            mediaVolumePercent = mediaPct,
            ringVolumePercent = ringPct,
            isTorchOn = _torchState.value,
            isTorchAvailable = torchCameraId != null,
            ringerModeLabel = ringerLabel
        )
    }

    private fun readNetworkInfo(): Pair<Boolean, String> {
        val cm = connectivityManager ?: return false to "Unknown"
        return try {
            val active = cm.activeNetwork ?: return false to "Offline"
            val caps = cm.getNetworkCapabilities(active) ?: return false to "Offline"
            when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> true to "Wi-Fi"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> true to "Mobile Data"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> true to "Ethernet"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> true to "VPN"
                else -> true to "Connected"
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to read network capabilities", e)
            false to "Offline"
        }
    }

    private fun readStorageInfo(): Pair<Float, Float> {
        return try {
            val stat = StatFs(Environment.getDataDirectory().path)
            val freeGb = stat.availableBytes / (1024f * 1024f * 1024f)
            val totalGb = stat.totalBytes / (1024f * 1024f * 1024f)
            freeGb to totalGb
        } catch (e: Exception) {
            Log.w(TAG, "Unable to read storage stats", e)
            0f to 1f
        }
    }

    fun readStreamVolumePercent(streamType: Int): Int {
        val am = audioManager ?: return 0
        val max = am.getStreamMaxVolume(streamType).coerceAtLeast(1)
        val current = am.getStreamVolume(streamType)
        return ((current * 100f) / max).roundToInt().coerceIn(0, 100)
    }

    fun setStreamVolumePercent(streamType: Int, percent: Int, showUi: Boolean = false): Int {
        val am = audioManager ?: return 0
        val clamped = percent.coerceIn(0, 100)
        val max = am.getStreamMaxVolume(streamType).coerceAtLeast(1)
        val target = ((clamped / 100f) * max).roundToInt().coerceIn(0, max)
        return try {
            am.setStreamVolume(
                streamType,
                target,
                if (showUi) AudioManager.FLAG_SHOW_UI else 0
            )
            ((target * 100f) / max).roundToInt()
        } catch (e: SecurityException) {
            Log.w(TAG, "Volume change blocked by DND policy", e)
            readStreamVolumePercent(streamType)
        }
    }

    fun toggleFlashlight(desiredState: Boolean? = null): Pair<Boolean, String> {
        val manager = cameraManager
        val camId = torchCameraId
        if (manager == null || camId == null) {
            return false to "Is device par flashlight hardware available nahi hai."
        }
        val next = desiredState ?: !_torchState.value
        return try {
            manager.setTorchMode(camId, next)
            _torchState.value = next
            true to if (next) "Flashlight ON kar di gayi." else "Flashlight OFF kar di gayi."
        } catch (e: Exception) {
            Log.e(TAG, "Flashlight toggle failed", e)
            false to "Flashlight control failed: ${e.localizedMessage ?: "Camera busy"}"
        }
    }

    fun execute(action: DeviceAction): DeviceAction {
        val p = action.params
        return when (action.type) {
            ActionType.FLASHLIGHT -> {
                val mode = p["state"]?.lowercase()?.trim()
                val desired = when (mode) {
                    "on", "true", "enable", "start", "chalu", "jala" -> true
                    "off", "false", "disable", "stop", "band" -> false
                    else -> null
                }
                val (ok, msg) = toggleFlashlight(desired)
                action.copy(
                    status = if (ok) ActionStatus.EXECUTED else ActionStatus.FAILED,
                    resultMessage = msg,
                    subtitle = if (_torchState.value) "Torch is ON" else "Torch is OFF"
                )
            }

            ActionType.SET_VOLUME -> {
                val streamName = p["stream"]?.lowercase()?.trim().orEmpty()
                val streamType = when {
                    streamName.contains("ring") || streamName.contains("call") -> AudioManager.STREAM_RING
                    streamName.contains("alarm") -> AudioManager.STREAM_ALARM
                    streamName.contains("notif") -> AudioManager.STREAM_NOTIFICATION
                    else -> AudioManager.STREAM_MUSIC
                }
                val levelStr = p["level"]?.trim().orEmpty()
                val level = when (levelStr.lowercase()) {
                    "mute", "silent", "zero", "off" -> 0
                    "max", "full", "high" -> 100
                    "medium", "half", "mid" -> 50
                    "low", "soft" -> 25
                    else -> levelStr.replace("%", "").toIntOrNull()?.coerceIn(0, 100) ?: 60
                }
                val label = when (streamType) {
                    AudioManager.STREAM_RING -> "Ring"
                    AudioManager.STREAM_ALARM -> "Alarm"
                    AudioManager.STREAM_NOTIFICATION -> "Notification"
                    else -> "Media"
                }
                val applied = setStreamVolumePercent(streamType, level, showUi = true)
                action.copy(
                    status = ActionStatus.EXECUTED,
                    subtitle = "$label • $applied%",
                    resultMessage = "$label volume $applied% par set kar diya."
                )
            }

            ActionType.SET_ALARM -> {
                val hour = p["hour"]?.toIntOrNull()?.coerceIn(0, 23) ?: 7
                val minute = p["minute"]?.toIntOrNull()?.coerceIn(0, 59) ?: 0
                val label = p["label"].orEmpty().ifBlank { "Saathi Alarm" }
                val locked = isDeviceLocked()
                val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                    putExtra(AlarmClock.EXTRA_HOUR, hour)
                    putExtra(AlarmClock.EXTRA_MINUTES, minute)
                    putExtra(AlarmClock.EXTRA_MESSAGE, label)
                    // Schedule silently right from the lock screen without forcing Clock UI open
                    putExtra(AlarmClock.EXTRA_SKIP_UI, locked)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                val timeLabel = formatClock(hour, minute)
                launchIntent(
                    action = action.copy(subtitle = "$timeLabel • $label"),
                    intent = intent,
                    successStatus = if (locked) ActionStatus.EXECUTED else ActionStatus.OPENED,
                    successMessage = if (locked) {
                        "$timeLabel ($label) alarm lock screen se set kar diya."
                    } else {
                        "Alarm app $timeLabel ($label) ke liye khul gaya."
                    }
                )
            }

            ActionType.SET_TIMER -> {
                val seconds = p["seconds"]?.toIntOrNull()?.coerceAtLeast(1) ?: 300
                val label = p["label"].orEmpty().ifBlank { "Saathi Timer" }
                val locked = isDeviceLocked()
                val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                    putExtra(AlarmClock.EXTRA_LENGTH, seconds)
                    putExtra(AlarmClock.EXTRA_MESSAGE, label)
                    putExtra(AlarmClock.EXTRA_SKIP_UI, locked)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                val readable = formatDuration(seconds)
                launchIntent(
                    action = action.copy(subtitle = "$readable • $label"),
                    intent = intent,
                    successStatus = if (locked) ActionStatus.EXECUTED else ActionStatus.OPENED,
                    successMessage = if (locked) {
                        "$readable timer lock screen se start kar diya."
                    } else {
                        "$readable timer set karne ke liye Clock khul gaya."
                    }
                )
            }

            ActionType.CALL_DIAL -> {
                val rawPhone = p["phone"].orEmpty().trim()
                val cleanPhone = rawPhone.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }
                val uri = if (cleanPhone.isNotEmpty()) Uri.parse("tel:$cleanPhone") else Uri.parse("tel:")
                val intent = Intent(Intent.ACTION_DIAL, uri).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                launchIntent(
                    action = action.copy(subtitle = if (cleanPhone.isNotEmpty()) cleanPhone else "Phone Dialer"),
                    intent = intent,
                    successStatus = ActionStatus.OPENED,
                    successMessage = if (cleanPhone.isNotEmpty()) "Dialer $cleanPhone ke saath khul gaya." else "Phone dialer khul gaya."
                )
            }

            ActionType.SEND_SMS -> {
                val phone = p["phone"].orEmpty().filter { it.isDigit() || it == '+' }
                val body = p["message"].orEmpty()
                val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$phone")).apply {
                    putExtra("sms_body", body)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                launchIntent(
                    action = action.copy(subtitle = phone.ifBlank { "SMS Draft" }),
                    intent = intent,
                    successStatus = ActionStatus.OPENED,
                    successMessage = "SMS app draft message ke saath khul gaya."
                )
            }

            ActionType.SEND_WHATSAPP -> {
                val rawPhone = p["phone"].orEmpty().filter { it.isDigit() }
                val message = p["message"].orEmpty()
                val encodedMsg = URLEncoder.encode(message, "UTF-8")
                val url = if (rawPhone.isNotEmpty()) {
                    "https://api.whatsapp.com/send?phone=$rawPhone&text=$encodedMsg"
                } else {
                    "https://api.whatsapp.com/send?text=$encodedMsg"
                }
                val waIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    setPackage("com.whatsapp")
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                val fallbackIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                val opened = tryStart(waIntent) || tryStart(fallbackIntent)
                action.copy(
                    subtitle = rawPhone.ifBlank { "WhatsApp Message" },
                    status = if (opened) ActionStatus.OPENED else ActionStatus.FAILED,
                    resultMessage = if (opened) "WhatsApp chat draft ke saath khul gaya." else "WhatsApp ya browser available nahi mila."
                )
            }

            ActionType.SEND_EMAIL -> {
                val to = p["email"].orEmpty().trim()
                val subject = p["subject"].orEmpty()
                val body = p["body"].orEmpty()
                val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$to")).apply {
                    putExtra(Intent.EXTRA_SUBJECT, subject)
                    putExtra(Intent.EXTRA_TEXT, body)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                launchIntent(
                    action = action.copy(subtitle = to.ifBlank { subject.ifBlank { "Email Draft" } }),
                    intent = intent,
                    successStatus = ActionStatus.OPENED,
                    successMessage = "Email app draft ke saath khul gaya."
                )
            }

            ActionType.OPEN_APP -> {
                val appName = p["app"].orEmpty().trim()
                openInstalledApp(action, appName)
            }

            ActionType.OPEN_CAMERA -> {
                val locked = isDeviceLocked()
                val secureIntent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                val fallback = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                val opened = (locked && tryStart(secureIntent)) || tryStart(intent) || tryStart(fallback)
                action.copy(
                    subtitle = if (locked) "Secure Camera" else "Camera",
                    status = if (opened) ActionStatus.OPENED else ActionStatus.FAILED,
                    resultMessage = if (opened) {
                        if (locked) "Camera lock screen par open kar diya." else "Camera open kar diya gaya."
                    } else "Camera app nahi mila."
                )
            }

            ActionType.OPEN_SETTINGS -> {
                val target = p["setting"].orEmpty().lowercase().trim()
                val (settingsAction, label) = resolveSettingsAction(target)
                val intent = Intent(settingsAction).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                val fallback = Intent(Settings.ACTION_SETTINGS).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                val opened = tryStart(intent) || tryStart(fallback)
                action.copy(
                    subtitle = label,
                    status = if (opened) ActionStatus.OPENED else ActionStatus.FAILED,
                    resultMessage = if (opened) "$label settings khul gayi." else "Settings open nahi ho saki."
                )
            }

            ActionType.WEB_SEARCH -> {
                val query = p["query"].orEmpty().trim()
                val encoded = URLEncoder.encode(query, "UTF-8")
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=$encoded")).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                launchIntent(
                    action = action.copy(subtitle = query),
                    intent = intent,
                    successStatus = ActionStatus.OPENED,
                    successMessage = "Google par \"$query\" search khul gaya."
                )
            }

            ActionType.YOUTUBE_SEARCH -> {
                val query = p["query"].orEmpty().trim()
                val encoded = URLEncoder.encode(query, "UTF-8")
                val url = if (query.isNotEmpty()) {
                    "https://www.youtube.com/results?search_query=$encoded"
                } else {
                    "https://www.youtube.com"
                }
                val ytIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    setPackage("com.google.android.youtube")
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                val opened = tryStart(ytIntent) || tryStart(webIntent)
                action.copy(
                    subtitle = query.ifBlank { "YouTube" },
                    status = if (opened) ActionStatus.OPENED else ActionStatus.FAILED,
                    resultMessage = if (opened) "YouTube par \"$query\" khul gaya." else "YouTube open nahi ho saka."
                )
            }

            ActionType.MAPS_SEARCH -> {
                val query = p["query"].orEmpty().trim()
                val mode = p["mode"].orEmpty().lowercase()
                val encoded = URLEncoder.encode(query, "UTF-8")
                val uri = if (mode.contains("nav") || mode.contains("route") || mode.contains("direction")) {
                    Uri.parse("google.navigation:q=$encoded")
                } else {
                    Uri.parse("geo:0,0?q=$encoded")
                }
                val mapsIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                    setPackage("com.google.android.apps.maps")
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                val webIntent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.google.com/maps/search/?api=1&query=$encoded")
                ).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                val opened = tryStart(mapsIntent) || tryStart(webIntent)
                action.copy(
                    subtitle = query.ifBlank { "Google Maps" },
                    status = if (opened) ActionStatus.OPENED else ActionStatus.FAILED,
                    resultMessage = if (opened) "Maps par \"$query\" khul gaya." else "Maps open nahi ho saka."
                )
            }

            ActionType.OPEN_URL -> {
                val rawUrl = p["url"].orEmpty().trim()
                val safeUrl = when {
                    rawUrl.startsWith("https://", ignoreCase = true) ||
                        rawUrl.startsWith("http://", ignoreCase = true) -> rawUrl
                    rawUrl.contains('.') -> "https://$rawUrl"
                    else -> "https://www.google.com/search?q=${URLEncoder.encode(rawUrl, "UTF-8")}"
                }
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                launchIntent(
                    action = action.copy(subtitle = safeUrl),
                    intent = intent,
                    successStatus = ActionStatus.OPENED,
                    successMessage = "Browser mein link khul gaya."
                )
            }

            ActionType.CREATE_CALENDAR_EVENT -> {
                val title = p["title"].orEmpty().ifBlank { "Saathi Event" }
                val description = p["description"].orEmpty()
                val location = p["location"].orEmpty()
                val startMillis = p["start_millis"]?.toLongOrNull()
                    ?: (System.currentTimeMillis() + 3_600_000L)
                val endMillis = startMillis + 3_600_000L
                val intent = Intent(Intent.ACTION_INSERT).apply {
                    data = CalendarContract.Events.CONTENT_URI
                    putExtra(CalendarContract.Events.TITLE, title)
                    putExtra(CalendarContract.Events.DESCRIPTION, description)
                    putExtra(CalendarContract.Events.EVENT_LOCATION, location)
                    putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
                    putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMillis)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                launchIntent(
                    action = action.copy(subtitle = title),
                    intent = intent,
                    successStatus = ActionStatus.OPENED,
                    successMessage = "Calendar event \"$title\" ke liye khul gaya."
                )
            }

            ActionType.COPY_CLIPBOARD -> {
                val text = p["text"].orEmpty()
                if (text.isBlank()) {
                    action.copy(
                        status = ActionStatus.FAILED,
                        resultMessage = "Copy karne ke liye koi text nahi mila."
                    )
                } else {
                    clipboardManager?.setPrimaryClip(ClipData.newPlainText("Saathi AI", text))
                    action.copy(
                        subtitle = text.take(48),
                        status = ActionStatus.EXECUTED,
                        resultMessage = "Text clipboard par copy ho gaya."
                    )
                }
            }

            ActionType.SHARE_TEXT -> {
                val text = p["text"].orEmpty()
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, text)
                }
                val chooser = Intent.createChooser(sendIntent, "Share via Saathi AI").apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                launchIntent(
                    action = action.copy(subtitle = text.take(48)),
                    intent = chooser,
                    successStatus = ActionStatus.OPENED,
                    successMessage = "Share menu open ho gaya."
                )
            }

            ActionType.DEVICE_STATUS -> {
                val st = readDeviceStatus()
                val summary = buildString {
                    append("Battery ${st.batteryPercent}%")
                    if (st.isCharging) append(" (Charging)")
                    append(" • ${st.networkLabel}")
                    append(" • Media ${st.mediaVolumePercent}%")
                    append(" • Torch ${if (st.isTorchOn) "ON" else "OFF"}")
                }
                action.copy(
                    subtitle = String.format("%.1f / %.1f GB free", st.storageFreeGb, st.storageTotalGb),
                    status = ActionStatus.INFO,
                    resultMessage = summary
                )
            }
        }
    }

    private fun openInstalledApp(action: DeviceAction, requestedApp: String): DeviceAction {
        val query = requestedApp.lowercase().trim()
        if (query.isEmpty()) {
            return action.copy(status = ActionStatus.FAILED, resultMessage = "App ka naam specify karein.")
        }

        val knownPackages = mapOf(
            "youtube" to "com.google.android.youtube",
            "whatsapp" to "com.whatsapp",
            "instagram" to "com.instagram.android",
            "chrome" to "com.android.chrome",
            "gmail" to "com.google.android.gm",
            "maps" to "com.google.android.apps.maps",
            "google maps" to "com.google.android.apps.maps",
            "spotify" to "com.spotify.music",
            "telegram" to "org.telegram.messenger",
            "calculator" to "com.google.android.calculator",
            "play store" to "com.android.vending",
            "playstore" to "com.android.vending",
            "calendar" to "com.google.android.calendar",
            "clock" to "com.google.android.deskclock",
            "alarm" to "com.google.android.deskclock",
            "files" to "com.google.android.apps.nbu.files",
            "photos" to "com.google.android.apps.photos",
            "gallery" to "com.google.android.apps.photos",
            "settings" to "com.android.settings",
            "messages" to "com.google.android.apps.messaging",
            "sms" to "com.google.android.apps.messaging",
            "paytm" to "net.one97.paytm",
            "phonepe" to "com.phonepe.app",
            "gpay" to "com.google.android.apps.nbu.paisa.user",
            "google pay" to "com.google.android.apps.nbu.paisa.user"
        )

        val pm = appContext.packageManager
        val directPkg = knownPackages[query]
        if (directPkg != null) {
            val launch = pm.getLaunchIntentForPackage(directPkg)?.apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            if (launch != null && tryStart(launch)) {
                return action.copy(
                    subtitle = requestedApp,
                    status = ActionStatus.OPENED,
                    resultMessage = "$requestedApp open ho gaya."
                )
            }
        }

        // Special intent fallbacks for common built-in apps
        if (query in listOf("settings", "setting")) {
            return execute(action.copy(type = ActionType.OPEN_SETTINGS, params = mapOf("setting" to "main")))
        }
        if (query in listOf("camera", "cam")) {
            return execute(action.copy(type = ActionType.OPEN_CAMERA))
        }
        if (query in listOf("phone", "dialer", "call")) {
            return execute(action.copy(type = ActionType.CALL_DIAL))
        }
        if (query in listOf("calculator", "calc")) {
            val calcIntent = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            if (tryStart(calcIntent)) {
                return action.copy(subtitle = "Calculator", status = ActionStatus.OPENED, resultMessage = "Calculator open ho gaya.")
            }
        }

        // Search all launchable apps by label
        return try {
            val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolved = pm.queryIntentActivities(launcherIntent, PackageManager.MATCH_DEFAULT_ONLY)
            val match = resolved.firstOrNull { info ->
                val label = info.loadLabel(pm).toString().lowercase()
                label == query || label.contains(query) || query.contains(label)
            }
            if (match != null) {
                val launch = pm.getLaunchIntentForPackage(match.activityInfo.packageName)?.apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                if (launch != null && tryStart(launch)) {
                    val foundName = match.loadLabel(pm).toString()
                    return action.copy(
                        subtitle = foundName,
                        status = ActionStatus.OPENED,
                        resultMessage = "$foundName open ho gaya."
                    )
                }
            }
            action.copy(
                subtitle = requestedApp,
                status = ActionStatus.FAILED,
                resultMessage = "\"$requestedApp\" is phone par installed nahi mila."
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error resolving app $requestedApp", e)
            action.copy(
                subtitle = requestedApp,
                status = ActionStatus.FAILED,
                resultMessage = "\"$requestedApp\" open karne mein dikkat aayi."
            )
        }
    }

    private fun resolveSettingsAction(target: String): Pair<String, String> = when {
        target.contains("wifi") || target.contains("wi-fi") || target.contains("internet") ->
            Settings.ACTION_WIFI_SETTINGS to "Wi-Fi Settings"
        target.contains("bluetooth") || target.contains("bt") ->
            Settings.ACTION_BLUETOOTH_SETTINGS to "Bluetooth Settings"
        target.contains("airplane") || target.contains("flight") ->
            Settings.ACTION_AIRPLANE_MODE_SETTINGS to "Airplane Mode"
        target.contains("display") || target.contains("bright") || target.contains("screen") ->
            Settings.ACTION_DISPLAY_SETTINGS to "Display & Brightness"
        target.contains("sound") || target.contains("audio") || target.contains("volume") || target.contains("ring") ->
            Settings.ACTION_SOUND_SETTINGS to "Sound & Vibration"
        target.contains("battery") || target.contains("power") ->
            Intent.ACTION_POWER_USAGE_SUMMARY to "Battery Usage"
        target.contains("storage") || target.contains("memory") ->
            Settings.ACTION_INTERNAL_STORAGE_SETTINGS to "Storage Settings"
        target.contains("location") || target.contains("gps") ->
            Settings.ACTION_LOCATION_SOURCE_SETTINGS to "Location Settings"
        target.contains("app") ->
            Settings.ACTION_APPLICATION_SETTINGS to "Apps Settings"
        target.contains("data") || target.contains("mobile") || target.contains("sim") || target.contains("network") ->
            Settings.ACTION_DATA_ROAMING_SETTINGS to "Mobile Network"
        target.contains("security") || target.contains("lock") ->
            Settings.ACTION_SECURITY_SETTINGS to "Security Settings"
        target.contains("date") || target.contains("time") ->
            Settings.ACTION_DATE_SETTINGS to "Date & Time"
        target.contains("nfc") ->
            Settings.ACTION_NFC_SETTINGS to "NFC Settings"
        target.contains("accessib") ->
            Settings.ACTION_ACCESSIBILITY_SETTINGS to "Accessibility"
        target.contains("hotspot") || target.contains("tether") ->
            Settings.ACTION_WIRELESS_SETTINGS to "Network & Hotspot"
        else ->
            Settings.ACTION_SETTINGS to "Device Settings"
    }

    private fun launchIntent(
        action: DeviceAction,
        intent: Intent,
        successStatus: ActionStatus,
        successMessage: String
    ): DeviceAction {
        return if (tryStart(intent)) {
            action.copy(status = successStatus, resultMessage = successMessage)
        } else {
            action.copy(
                status = ActionStatus.FAILED,
                resultMessage = "Is kaam ke liye compatible app device par nahi mila."
            )
        }
    }

    private fun tryStart(intent: Intent): Boolean {
        return try {
            appContext.startActivity(intent)
            true
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "No activity for intent: ${intent.action}", e)
            false
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch intent: ${intent.action}", e)
            false
        }
    }

    private fun formatClock(hour24: Int, minute: Int): String {
        val amPm = if (hour24 >= 12) "PM" else "AM"
        val h12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        return String.format("%d:%02d %s", h12, minute, amPm)
    }

    private fun formatDuration(seconds: Int): String {
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return buildString {
            if (h > 0) append("${h}h ")
            if (m > 0) append("${m}m ")
            if (s > 0 || (h == 0 && m == 0)) append("${s}s")
        }.trim()
    }
}
