package com.example.device

import com.example.data.ActionType
import com.example.data.DeviceAction
import com.example.data.DeviceStatus
import java.util.Locale

data class FastMatchResult(
    val replyText: String,
    val actions: List<DeviceAction>
)

/**
 * Matches unambiguous single/simple mobile commands locally for instant (<10ms) execution
 * without waiting for a cloud LLM round-trip. Complex, multi-step, drafting, photo, or Q&A
 * prompts return null and are routed to Gemini via Firebase AI Logic.
 */
object FastCommandRouter {

    private val MULTI_CLAUSE_MARKERS = listOf(" aur ", " and ", " then ", " phir ", " uske baad ", ",")
    private val QUESTION_MARKERS = listOf("?", "kya", "kaise", "kyun", "why", "how", "what", "when", "who", "likh", "write", "batao", "explain", "translate", "draft", "summary")
    private val VOLUME_PERCENT_REGEX = Regex("(\\d{1,3})\\s*%?")
    private val TIMER_REGEX = Regex("(\\d{1,3})\\s*(sec|second|seconds|min|minute|minutes|hr|hour|hours|ghante|minat)")
    private val DIAL_NUMBER_REGEX = Regex("(?:call|dial|phone)\\s+([+\\d\\s-]{5,18})$")

    fun tryMatch(rawPrompt: String, status: DeviceStatus): FastMatchResult? {
        val text = rawPrompt.trim().lowercase(Locale.ROOT)
            .replace(Regex("[.!।]+$"), "")
            .trim()
        if (text.isEmpty() || text.length > 52) return null

        // Let multi-step or open-ended questions go to Gemini.
        if (MULTI_CLAUSE_MARKERS.any { text.contains(it) }) return null
        if (text.contains("?")) return null

        // 1. Torch / Flashlight
        if (matchesTorchOn(text)) {
            return FastMatchResult(
                replyText = "Flashlight ON kar raha hoon.",
                actions = listOf(
                    DeviceAction(
                        type = ActionType.FLASHLIGHT,
                        title = "Flashlight ON",
                        subtitle = "Instant command",
                        params = mapOf("state" to "on")
                    )
                )
            )
        }
        if (matchesTorchOff(text)) {
            return FastMatchResult(
                replyText = "Flashlight OFF kar raha hoon.",
                actions = listOf(
                    DeviceAction(
                        type = ActionType.FLASHLIGHT,
                        title = "Flashlight OFF",
                        subtitle = "Instant command",
                        params = mapOf("state" to "off")
                    )
                )
            )
        }
        if (text in setOf("torch", "flashlight", "torch toggle", "flashlight toggle")) {
            val next = !status.isTorchOn
            return FastMatchResult(
                replyText = if (next) "Flashlight ON kar raha hoon." else "Flashlight OFF kar raha hoon.",
                actions = listOf(
                    DeviceAction(
                        type = ActionType.FLASHLIGHT,
                        title = if (next) "Flashlight ON" else "Flashlight OFF",
                        params = mapOf("state" to if (next) "on" else "off")
                    )
                )
            )
        }

        // 2. Live Device Status
        if (text in setOf(
                "battery", "battery status", "battery status batao", "battery kitni hai",
                "phone status", "device status", "status", "status batao", "storage status",
                "network status"
            )
        ) {
            return FastMatchResult(
                replyText = "Battery ${status.batteryPercent}%${if (status.isCharging) " (Charging)" else ""}, ${status.networkLabel}, Media Volume ${status.mediaVolumePercent}%, aur ${String.format(Locale.US, "%.1f", status.storageFreeGb)} GB storage free hai.",
                actions = listOf(
                    DeviceAction(type = ActionType.DEVICE_STATUS, title = "Live Device Status")
                )
            )
        }

        // 3. Volume Controls
        if (text.contains("volume") || text.contains("awaz") || text.contains("sound") || text in setOf("mute", "mute karo", "silent", "silent karo", "unmute")) {
            val stream = when {
                text.contains("ring") || text.contains("call") -> "ring"
                text.contains("alarm") -> "alarm"
                text.contains("notif") -> "notification"
                else -> "media"
            }
            val level = when {
                text.contains("mute") || text.contains("silent") || text.contains("zero") -> "0"
                text.contains("unmute") -> "60"
                text.contains("full") || text.contains("max") -> "100"
                text.contains("half") || text.contains("aadha") || text.contains("medium") -> "50"
                text.contains("low") || text.contains("kam") -> "25"
                else -> {
                    val num = VOLUME_PERCENT_REGEX.find(text)?.groupValues?.get(1)?.toIntOrNull()
                    if (num != null && num in 0..100) num.toString() else null
                }
            }
            if (level != null) {
                val streamTitle = stream.replaceFirstChar { it.uppercase() }
                return FastMatchResult(
                    replyText = "$streamTitle volume $level% par set kar diya.",
                    actions = listOf(
                        DeviceAction(
                            type = ActionType.SET_VOLUME,
                            title = "$streamTitle Volume $level%",
                            params = mapOf("stream" to stream, "level" to level)
                        )
                    )
                )
            }
        }

        // 4. Quick Timer
        if (text.contains("timer")) {
            val match = TIMER_REGEX.find(text)
            if (match != null) {
                val amount = match.groupValues[1].toIntOrNull()
                val unit = match.groupValues[2]
                if (amount != null && amount > 0) {
                    val seconds = when {
                        unit.startsWith("hr") || unit.startsWith("hour") || unit.startsWith("ghante") -> amount * 3600
                        unit.startsWith("min") -> amount * 60
                        else -> amount
                    }
                    return FastMatchResult(
                        replyText = "$amount $unit ka timer set karne ke liye Clock khol raha hoon.",
                        actions = listOf(
                            DeviceAction(
                                type = ActionType.SET_TIMER,
                                title = "Set Timer",
                                subtitle = "$amount $unit",
                                params = mapOf("seconds" to seconds.toString(), "label" to "Saathi Timer")
                            )
                        )
                    )
                }
            }
        }

        // 5. Camera
        if (text in setOf("camera", "camera kholo", "camera open", "open camera", "camera on", "selfie", "photo khicho")) {
            return FastMatchResult(
                replyText = "Camera open kar raha hoon.",
                actions = listOf(DeviceAction(type = ActionType.OPEN_CAMERA, title = "Open Camera"))
            )
        }

        // 6. Direct Dial Number
        DIAL_NUMBER_REGEX.find(text)?.let { match ->
            val digits = match.groupValues[1].filter { it.isDigit() || it == '+' }
            if (digits.length >= 5) {
                return FastMatchResult(
                    replyText = "$digits ke liye dialer khol raha hoon.",
                    actions = listOf(
                        DeviceAction(
                            type = ActionType.CALL_DIAL,
                            title = "Dial $digits",
                            params = mapOf("phone" to digits)
                        )
                    )
                )
            }
        }

        // 7. Settings Shortcuts
        val settingTarget = mapOf(
            "wifi settings" to "wifi",
            "wifi settings kholo" to "wifi",
            "wifi settings khol do" to "wifi",
            "open wifi" to "wifi",
            "wifi kholo" to "wifi",
            "bluetooth settings" to "bluetooth",
            "bluetooth kholo" to "bluetooth",
            "open bluetooth" to "bluetooth",
            "airplane mode" to "airplane",
            "flight mode" to "airplane",
            "display settings" to "display",
            "brightness settings" to "display",
            "sound settings" to "sound",
            "battery settings" to "battery",
            "storage settings" to "storage",
            "location settings" to "location",
            "gps settings" to "location",
            "hotspot settings" to "hotspot",
            "settings" to "main",
            "settings kholo" to "main",
            "open settings" to "main"
        )[text]
        if (settingTarget != null) {
            val label = settingTarget.replaceFirstChar { it.uppercase() }
            return FastMatchResult(
                replyText = "$label settings khol raha hoon.",
                actions = listOf(
                    DeviceAction(
                        type = ActionType.OPEN_SETTINGS,
                        title = "$label Settings",
                        params = mapOf("setting" to settingTarget)
                    )
                )
            )
        }

        // 8. Simple App Open
        if (QUESTION_MARKERS.none { text.contains(it) }) {
            val appName = extractSimpleAppOpen(text)
            if (appName != null) {
                val pretty = appName.replaceFirstChar { it.uppercase() }
                return FastMatchResult(
                    replyText = "$pretty open kar raha hoon.",
                    actions = listOf(
                        DeviceAction(
                            type = ActionType.OPEN_APP,
                            title = "Open $pretty",
                            params = mapOf("app" to appName)
                        )
                    )
                )
            }
        }

        // 9. Instant Music / Song Play & YouTube / Google search
        if (text in setOf(
                "gana bajao", "gaana bajao", "koi gana bajao", "koi gaana bajao",
                "gana chalao", "gaana chalao", "song bajao", "song play karo",
                "play song", "play a song", "play music", "music bajao", "music chalao",
                "music play karo", "gane bajao", "gaane bajao", "play songs"
            )
        ) {
            return FastMatchResult(
                replyText = "YouTube par popular Hindi songs open kar raha hoon.",
                actions = listOf(
                    DeviceAction(
                        type = ActionType.YOUTUBE_SEARCH,
                        title = "Play Music on YouTube",
                        subtitle = "Popular Hindi songs",
                        params = mapOf("query" to "popular hindi songs")
                    )
                )
            )
        }
        val playMusicPrefix = listOf("play ", "gana bajao ", "song play ").firstOrNull { text.startsWith(it) }
        if (playMusicPrefix != null && (text.contains("youtube") || text.contains("song") || text.contains("gana") || text.contains("gaana") || text.contains("music"))) {
            val cleaned = text.removePrefix(playMusicPrefix)
                .replace("on youtube", "")
                .replace("youtube par", "")
                .trim()
            if (cleaned.length >= 2) {
                return FastMatchResult(
                    replyText = "YouTube par \"$cleaned\" play kar raha hoon.",
                    actions = listOf(
                        DeviceAction(
                            type = ActionType.YOUTUBE_SEARCH,
                            title = "YouTube Play",
                            subtitle = cleaned,
                            params = mapOf("query" to cleaned)
                        )
                    )
                )
            }
        }
        if (text.startsWith("youtube par ")) {
            val query = text.removePrefix("youtube par ")
                .removeSuffix(" search karo")
                .removeSuffix(" chalao")
                .removeSuffix(" bajao")
                .removeSuffix(" play karo")
                .trim()
            if (query.isNotEmpty()) {
                return FastMatchResult(
                    replyText = "YouTube par \"$query\" search kar raha hoon.",
                    actions = listOf(
                        DeviceAction(
                            type = ActionType.YOUTUBE_SEARCH,
                            title = "YouTube Search",
                            subtitle = query,
                            params = mapOf("query" to query)
                        )
                    )
                )
            }
        }
        if (text.startsWith("search ") || text.startsWith("google ")) {
            val query = text.removePrefix("search ").removePrefix("google ").trim()
            if (query.length >= 2) {
                return FastMatchResult(
                    replyText = "Google par \"$query\" search kar raha hoon.",
                    actions = listOf(
                        DeviceAction(
                            type = ActionType.WEB_SEARCH,
                            title = "Google Search",
                            subtitle = query,
                            params = mapOf("query" to query)
                        )
                    )
                )
            }
        }

        return null
    }

    private fun matchesTorchOn(text: String): Boolean = text in setOf(
        "torch on", "torch on karo", "torch jalao", "torch jala do", "torch chalu karo",
        "flashlight on", "flashlight on karo", "flashlight jalao", "light jalao", "light on",
        "turn on flashlight", "turn on torch", "on flashlight", "on torch"
    )

    private fun matchesTorchOff(text: String): Boolean = text in setOf(
        "torch off", "torch off karo", "torch band karo", "torch bujhao", "torch bujha do",
        "flashlight off", "flashlight off karo", "flashlight band karo", "light band karo", "light off",
        "turn off flashlight", "turn off torch", "off flashlight", "off torch"
    )

    private fun extractSimpleAppOpen(text: String): String? {
        val knownApps = setOf(
            "youtube", "whatsapp", "instagram", "chrome", "gmail", "maps", "google maps",
            "spotify", "telegram", "calculator", "play store", "playstore", "calendar",
            "clock", "files", "photos", "gallery", "messages", "paytm", "phonepe", "gpay",
            "google pay", "phone", "dialer"
        )
        if (text in knownApps) return text
        val candidate = when {
            text.startsWith("open ") -> text.removePrefix("open ").trim()
            text.endsWith(" kholo") -> text.removeSuffix(" kholo").trim()
            text.endsWith(" khol do") -> text.removeSuffix(" khol do").trim()
            text.endsWith(" open karo") -> text.removeSuffix(" open karo").trim()
            text.endsWith(" chalu karo") -> text.removeSuffix(" chalu karo").trim()
            else -> null
        }
        return candidate?.takeIf { it in knownApps }
    }
}
