package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.ActionType
import com.example.data.DeviceAction
import com.example.data.DeviceStatus
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TAG = "SaathiAiEngine"
private const val FAST_TIMEOUT_MS = 18_000L
private const val FALLBACK_TIMEOUT_MS = 32_000L
private const val VISION_PRIMARY_TIMEOUT_MS = 25_000L
private const val VISION_FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

data class AssistantAiResponse(
    val replyText: String,
    val actions: List<DeviceAction>
)

class SaathiAiEngine {

    private val paramSchema = Schema.obj(
        properties = mapOf(
            "state" to Schema.string("on|off|toggle"),
            "stream" to Schema.string("media|ring|alarm|notification"),
            "level" to Schema.string("0-100|mute|low|medium|max"),
            "hour" to Schema.string("0-23"),
            "minute" to Schema.string("0-59"),
            "label" to Schema.string("Alarm/timer label"),
            "seconds" to Schema.string("Timer seconds"),
            "phone" to Schema.string("Phone digits"),
            "message" to Schema.string("SMS/WhatsApp text"),
            "email" to Schema.string("Recipient email"),
            "subject" to Schema.string("Email subject"),
            "body" to Schema.string("Email body"),
            "app" to Schema.string("App name"),
            "setting" to Schema.string("wifi|bluetooth|airplane|display|sound|battery|storage|location|apps|data|security|date|nfc|accessibility|hotspot|main"),
            "query" to Schema.string("Search query"),
            "mode" to Schema.string("search|navigate"),
            "url" to Schema.string("Website URL"),
            "title" to Schema.string("Event title"),
            "description" to Schema.string("Event description"),
            "location" to Schema.string("Event location"),
            "text" to Schema.string("Text to copy/share")
        ),
        optionalProperties = listOf(
            "state", "stream", "level", "hour", "minute", "label", "seconds",
            "phone", "message", "email", "subject", "body", "app", "setting",
            "query", "mode", "url", "title", "description", "location", "text"
        )
    )

    private val actionItemSchema = Schema.obj(
        properties = mapOf(
            "type" to Schema.enumeration(values = ActionType.entries.map { it.wireName }),
            "title" to Schema.string("Short title"),
            "subtitle" to Schema.string("Short detail"),
            "params" to paramSchema
        )
    )

    private val responseSchema = Schema.obj(
        properties = mapOf(
            "reply" to Schema.string("Short friendly reply matching user language"),
            "actions" to Schema.array(items = actionItemSchema)
        )
    )

    private val systemPrompt: Content = content("system") {
        text(
            """
            You are Saathi AI, a super-fast Android mobile assistant.
            Match the user's language (Hinglish->Hinglish, Hindi->Hindi, English->English). Keep replies crisp (1-2 sentences for tasks).
            Emit all requested phone actions in `actions` (multi-action supported):
            flashlight(state), set_volume(stream,level), set_alarm(hour,minute,label), set_timer(seconds,label),
            call_dial(phone), send_sms(phone,message), send_whatsapp(phone,message), send_email(email,subject,body),
            open_app(app), open_camera, open_settings(setting), web_search(query), youtube_search(query),
            maps_search(query,mode), open_url(url), create_calendar_event(title,description,location),
            copy_clipboard(text), share_text(text), device_status.
            For pure Q&A return empty `actions`. For drafts + send/copy/share, put the draft inside params AND mention briefly in `reply`.
            For attached photos, inspect carefully and emit helpful actions if requested.
            For unsupported direct OS toggles (like Wi-Fi/Bluetooth switch), open the matching Settings screen via open_settings and mention it briefly.
            """.trimIndent()
        )
    }

    private fun buildConfig(level: ThinkingLevel, tokenBudget: Int) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = this@SaathiAiEngine.responseSchema
        maxOutputTokens = tokenBudget
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    // Ultra-fast default model for interactive mobile commands (minimal thinking latency).
    private val fastPrimaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL, tokenBudget = 2048),
            systemInstruction = systemPrompt
        )
    }

    // Stronger model for failover and multimodal photo reasoning (LOW avoids HIGH tail latency).
    private val strongModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW, tokenBudget = 4096),
            systemInstruction = systemPrompt
        )
    }

    private val history = mutableListOf<Content>()

    fun clearConversation() {
        history.clear()
    }

    suspend fun processCommand(
        userPrompt: String,
        deviceStatus: DeviceStatus,
        attachedImage: Bitmap? = null
    ): AssistantAiResponse {
        val now = SimpleDateFormat("EEE dd MMM HH:mm", Locale.getDefault()).format(Date())
        val contextHeader =
            "[t:$now bat:${deviceStatus.batteryPercent}%${if (deviceStatus.isCharging) "+" else ""} " +
                "net:${deviceStatus.networkLabel} mVol:${deviceStatus.mediaVolumePercent}% " +
                "torch:${if (deviceStatus.isTorchOn) "1" else "0"}]\n$userPrompt"

        val currentContent = content("user") {
            text(contextHeader)
            if (attachedImage != null) {
                image(attachedImage)
            }
        }

        val isVision = attachedImage != null
        val historySnapshot = history.toList()
        val hasFirebase = try {
            com.google.firebase.FirebaseApp.getInstance()
            true
        } catch (_: IllegalStateException) {
            false
        }
        if (!hasFirebase) {
            throw IllegalStateException(
                "AI setup adhura hai — GitHub build me GOOGLE_SERVICES_JSON secret missing tha. Secret add karke latest APK install karein."
            )
        }
        val rawJson = runWithFallback(
            primary = if (isVision) strongModel else fastPrimaryModel,
            fallback = if (isVision) fastPrimaryModel else strongModel,
            primaryTimeoutMs = if (isVision) VISION_PRIMARY_TIMEOUT_MS else FAST_TIMEOUT_MS,
            fallbackTimeoutMs = if (isVision) VISION_FALLBACK_TIMEOUT_MS else FALLBACK_TIMEOUT_MS
        ) { model ->
            val buffer = StringBuilder()
            val stream = if (historySnapshot.isNotEmpty() && !isVision) {
                val chat = model.startChat(history = historySnapshot)
                chat.sendMessageStream(currentContent)
            } else {
                model.generateContentStream(currentContent)
            }
            stream.collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("AI ne blank response diya. Dubara try karein.")
        }

        val parsed = parseStructuredResponse(rawJson)

        history.add(content("user") { text(userPrompt) })
        history.add(content("model") { text(rawJson) })
        while (history.size > 10) {
            history.removeAt(0)
        }

        return parsed
    }

    private fun parseStructuredResponse(jsonString: String): AssistantAiResponse {
        val root = JSONObject(jsonString)
        val reply = root.optString("reply").trim().ifBlank { "Kaam ho gaya." }
        val actionsArray = root.optJSONArray("actions")
        val actions = mutableListOf<DeviceAction>()

        if (actionsArray != null) {
            for (i in 0 until actionsArray.length()) {
                val item = actionsArray.optJSONObject(i) ?: continue
                val typeWire = item.optString("type")
                val actionType = ActionType.fromWire(typeWire) ?: continue
                val title = item.optString("title").ifBlank { actionType.wireName }
                val subtitle = item.optString("subtitle")
                val paramsObj = item.optJSONObject("params")
                val paramsMap = mutableMapOf<String, String>()
                if (paramsObj != null) {
                    val keys = paramsObj.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        val value = paramsObj.optString(key).trim()
                        if (value.isNotEmpty() && value != "null") {
                            paramsMap[key] = value
                        }
                    }
                }
                actions.add(
                    DeviceAction(
                        type = actionType,
                        title = title,
                        subtitle = subtitle,
                        params = paramsMap
                    )
                )
            }
        }

        return AssistantAiResponse(replyText = reply, actions = actions)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        primaryTimeoutMs: Long,
        fallbackTimeoutMs: Long,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(primaryTimeoutMs) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${primaryTimeoutMs}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(fallbackTimeoutMs) { block(fallback) }
    }
}
