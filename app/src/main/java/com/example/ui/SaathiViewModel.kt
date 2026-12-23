package com.example.ui

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.SaathiAiEngine
import com.example.data.ActionStatus
import com.example.data.ActionType
import com.example.data.AssistantRepository
import com.example.data.ChatMessage
import com.example.data.CommandHistoryEntity
import com.example.data.CustomShortcutEntity
import com.example.data.DeviceAction
import com.example.data.DeviceStatus
import com.example.data.MessageRole
import com.example.data.SaathiDatabase
import com.example.device.DeviceActionExecutor
import com.example.device.FastCommandRouter
import com.example.device.PendingLockActionQueue
import com.example.device.VoiceManager
import com.example.device.VoiceMatchEngine
import com.example.device.VoiceMatchState
import com.example.service.SaathiBackgroundService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "SaathiViewModel"

sealed interface AssistantUiState {
    data object Idle : AssistantUiState
    data object Thinking : AssistantUiState
}

class SaathiViewModel(application: Application) : AndroidViewModel(application) {

    private val database = SaathiDatabase.getInstance(application)
    private val repository = AssistantRepository(database.assistantDao())
    private val actionExecutor = DeviceActionExecutor(application)
    private val voiceManager = VoiceManager(application)
    private val voiceMatchEngine = VoiceMatchEngine(application)
    private val aiEngine = SaathiAiEngine()

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _assistantState = MutableStateFlow<AssistantUiState>(AssistantUiState.Idle)
    val assistantState: StateFlow<AssistantUiState> = _assistantState.asStateFlow()

    private val _deviceStatus = MutableStateFlow(actionExecutor.readDeviceStatus())
    val deviceStatus: StateFlow<DeviceStatus> = _deviceStatus.asStateFlow()

    private val _ttsEnabled = MutableStateFlow(true)
    val ttsEnabled: StateFlow<Boolean> = _ttsEnabled.asStateFlow()

    private val _attachedImage = MutableStateFlow<Bitmap?>(null)
    val attachedImage: StateFlow<Bitmap?> = _attachedImage.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private val _unlockRequestEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 2)
    val unlockRequestEvents: SharedFlow<Unit> = _unlockRequestEvents.asSharedFlow()

    val isListening: StateFlow<Boolean> = voiceManager.isListening
    val partialVoiceText: StateFlow<String> = voiceManager.partialText
    val rmsLevel: StateFlow<Float> = voiceManager.rmsLevel
    val isBackgroundRunning: StateFlow<Boolean> = SaathiBackgroundService.isRunning
    val isWakeWordActive: StateFlow<Boolean> = SaathiBackgroundService.isWakeWordActive
    val voiceMatchState: StateFlow<VoiceMatchState> = voiceMatchEngine.state
    val liveEnrollMicLevel: StateFlow<Float> = voiceMatchEngine.liveMicLevel
    val pendingLockActions: StateFlow<List<DeviceAction>> = PendingLockActionQueue.pending

    private val _isVoiceBusy = MutableStateFlow(false)
    val isVoiceBusy: StateFlow<Boolean> = _isVoiceBusy.asStateFlow()

    val history: StateFlow<List<CommandHistoryEntity>> = repository.history
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val shortcuts: StateFlow<List<CustomShortcutEntity>> = repository.shortcuts
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    init {
        viewModelScope.launch {
            actionExecutor.torchState.collect {
                refreshDeviceStatus()
            }
        }
    }

    fun refreshDeviceStatus() {
        _deviceStatus.value = actionExecutor.readDeviceStatus()
    }

    fun toggleTts() {
        val next = !_ttsEnabled.value
        _ttsEnabled.value = next
        if (!next) voiceManager.stopSpeaking()
        emitMessage(if (next) "Voice reply ON" else "Voice reply muted")
    }

    fun setBackgroundMode(enabled: Boolean) {
        val ctx = getApplication<Application>()
        if (enabled) {
            SaathiBackgroundService.start(ctx)
            emitMessage("Saathi AI ab background mein active hai")
        } else {
            SaathiBackgroundService.stop(ctx)
            emitMessage("Background mode band kar diya")
        }
    }

    fun setWakeWordMode(enabled: Boolean) {
        val ctx = getApplication<Application>()
        if (enabled) {
            SaathiBackgroundService.startWakeWord(ctx)
            emitMessage("Hands-free ON: \"Hey Saathi\" bolein!")
        } else {
            SaathiBackgroundService.stopWakeWord(ctx)
            emitMessage("Hey Saathi wake word band kar diya")
        }
    }

    fun openDefaultAssistantSettings() {
        val ctx = getApplication<Application>()
        val candidates = listOf(
            Intent(Settings.ACTION_VOICE_INPUT_SETTINGS),
            Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS),
            Intent(Settings.ACTION_SETTINGS)
        )
        for (intent in candidates) {
            try {
                intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
                ctx.startActivity(intent)
                emitMessage("Default digital assistant mein Saathi AI select karein")
                return
            } catch (_: Exception) {
            }
        }
        emitMessage("Settings open nahi ho saki")
    }

    fun attachPhoto(uri: Uri) {
        viewModelScope.launch {
            try {
                val bitmap = withContext(Dispatchers.IO) {
                    loadScaledBitmap(uri, maxDim = 1024)
                }
                _attachedImage.value = bitmap
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load selected image", e)
                emitMessage("Photo load nahi ho saka.")
            }
        }
    }

    fun clearAttachedPhoto() {
        _attachedImage.value = null
    }

    fun setLockScreenMode(enabled: Boolean) {
        voiceMatchEngine.setLockScreenEnabled(enabled)
        emitMessage(
            if (enabled) "Lock Screen Mode ON" else "Lock Screen Mode OFF"
        )
    }

    fun setVoiceLockMode(enabled: Boolean) {
        voiceMatchEngine.setVoiceLockEnabled(enabled)
        emitMessage(voiceMatchEngine.state.value.statusMessage)
    }

    fun setVoiceMatchThreshold(percent: Int) {
        voiceMatchEngine.setThresholdPercent(percent)
    }

    fun clearVoiceprint() {
        voiceMatchEngine.clearVoiceprint()
        emitMessage("Saved voiceprint reset kar diya gaya")
    }

    fun recordVoiceEnrollmentSample() {
        if (_isVoiceBusy.value) return
        _isVoiceBusy.value = true
        emitMessage("Boliye: \"Hey Saathi\"…")
        viewModelScope.launch {
            try {
                val (_, msg) = voiceMatchEngine.recordEnrollmentSample()
                emitMessage(msg)
            } finally {
                _isVoiceBusy.value = false
            }
        }
    }

    fun testVoiceMatch() {
        if (_isVoiceBusy.value) return
        _isVoiceBusy.value = true
        emitMessage("Test ke liye 2 second bolein: \"Hey Saathi\"…")
        viewModelScope.launch {
            try {
                val result = voiceMatchEngine.recordAndVerify()
                emitMessage(result.message)
            } finally {
                _isVoiceBusy.value = false
            }
        }
    }

    fun startVoiceCapture(requireVoiceMatch: Boolean = false) {
        if (requireVoiceMatch && voiceMatchEngine.isVoiceLockActive()) {
            if (_isVoiceBusy.value) return
            _isVoiceBusy.value = true
            emitMessage("Voice verify kar raha hoon — \"Hey Saathi\" bolein…")
            viewModelScope.launch {
                val result = try {
                    voiceMatchEngine.recordAndVerify(durationMs = 2000L)
                } finally {
                    _isVoiceBusy.value = false
                }
                if (result.matched) {
                    emitMessage("Voice matched (${result.scorePercent}%) ✓")
                    voiceManager.startListening(
                        onFinalResult = { spoken -> sendCommand(spoken) },
                        onError = { message -> emitMessage(message) }
                    )
                } else {
                    emitMessage("Voice mismatch (${result.scorePercent}%) — command blocked!")
                }
            }
            return
        }

        voiceManager.startListening(
            onFinalResult = { spoken ->
                sendCommand(spoken)
            },
            onError = { message ->
                emitMessage(message)
            }
        )
    }

    fun stopVoiceCapture() {
        voiceManager.stopListening()
    }

    fun sendCommand(rawPrompt: String) {
        val prompt = rawPrompt.trim()
        val image = _attachedImage.value
        if (prompt.isEmpty() && image == null) return
        if (_assistantState.value is AssistantUiState.Thinking) return

        val effectivePrompt = prompt.ifEmpty { "Is photo ko dekho aur batao isme kya hai." }
        _attachedImage.value = null
        voiceManager.stopSpeaking()

        val userMsg = ChatMessage(
            role = MessageRole.USER,
            text = effectivePrompt,
            attachedImage = image
        )
        _messages.value = _messages.value + userMsg

        // Ultra-fast on-device path (<10ms) for unambiguous simple phone commands.
        if (image == null) {
            refreshDeviceStatus()
            val fastMatch = FastCommandRouter.tryMatch(effectivePrompt, _deviceStatus.value)
            if (fastMatch != null) {
                viewModelScope.launch {
                    var queuedAny = false
                    val executedActions = fastMatch.actions.map { action ->
                        val (executed, queued) = executeOrQueueIfLocked(effectivePrompt, action)
                        if (queued) queuedAny = true
                        executed
                    }
                    refreshDeviceStatus()
                    val reply = if (queuedAny) {
                        "${fastMatch.replyText} Unlock karte hi open kar dunga."
                    } else fastMatch.replyText
                    _messages.value = _messages.value + ChatMessage(
                        role = MessageRole.ASSISTANT,
                        text = reply,
                        actions = executedActions
                    )
                    if (_ttsEnabled.value) {
                        voiceManager.speak(reply)
                    }
                    if (queuedAny) _unlockRequestEvents.tryEmit(Unit)
                }
                return
            }
        }

        _assistantState.value = AssistantUiState.Thinking

        viewModelScope.launch {
            try {
                refreshDeviceStatus()
                val aiResponse = aiEngine.processCommand(
                    userPrompt = effectivePrompt,
                    deviceStatus = _deviceStatus.value,
                    attachedImage = image
                )

                var queuedAny = false
                val executedActions = aiResponse.actions.map { action ->
                    val (executed, queued) = executeOrQueueIfLocked(effectivePrompt, action)
                    if (queued) queuedAny = true
                    executed
                }

                if (executedActions.isEmpty()) {
                    repository.logCommand(
                        userCommand = effectivePrompt,
                        actionType = "assistant_chat",
                        actionTitle = "AI Reply",
                        resultSummary = aiResponse.replyText.take(120),
                        status = ActionStatus.INFO
                    )
                }

                refreshDeviceStatus()

                val finalReply = if (queuedAny) {
                    "${aiResponse.replyText} Unlock karte hi open kar dunga."
                } else aiResponse.replyText

                val assistantMsg = ChatMessage(
                    role = MessageRole.ASSISTANT,
                    text = finalReply,
                    actions = executedActions
                )
                _messages.value = _messages.value + assistantMsg

                if (_ttsEnabled.value) {
                    voiceManager.speak(finalReply)
                }
                if (queuedAny) _unlockRequestEvents.tryEmit(Unit)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI command timed out", e)
                appendError("AI response mein zyada time lag gaya. Dobara try karein.", effectivePrompt)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI command failed", e)
                val msg = e.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "Command process karne mein error aaya."
                appendError(msg, effectivePrompt)
            } finally {
                _assistantState.value = AssistantUiState.Idle
            }
        }
    }

    private fun appendError(message: String, retryPrompt: String) {
        _messages.value = _messages.value + ChatMessage(
            role = MessageRole.ERROR,
            text = message,
            userPromptRef = retryPrompt
        )
    }

    private suspend fun executeOrQueueIfLocked(
        userPrompt: String,
        action: DeviceAction
    ): Pair<DeviceAction, Boolean> {
        val locked = actionExecutor.isDeviceLocked()
        return if (locked && PendingLockActionQueue.requiresUnlockToShowUi(action.type)) {
            PendingLockActionQueue.enqueue(action)
            val queued = action.copy(
                status = ActionStatus.READY,
                resultMessage = "Queued — unlock karte hi open hoga"
            )
            repository.logCommand(
                userCommand = userPrompt,
                actionType = queued.type.wireName,
                actionTitle = queued.title,
                resultSummary = queued.resultMessage,
                status = ActionStatus.READY
            )
            queued to true
        } else {
            val executed = actionExecutor.execute(action)
            repository.logCommand(
                userCommand = userPrompt,
                actionType = executed.type.wireName,
                actionTitle = executed.title,
                resultSummary = executed.resultMessage.ifBlank { executed.subtitle },
                status = executed.status
            )
            executed to false
        }
    }

    fun flushPendingLockActions() {
        val queued = PendingLockActionQueue.drainAll()
        if (queued.isEmpty()) return
        viewModelScope.launch {
            for (action in queued) {
                val res = actionExecutor.execute(action)
                repository.logCommand(
                    userCommand = action.title,
                    actionType = res.type.wireName,
                    actionTitle = res.title,
                    resultSummary = res.resultMessage,
                    status = res.status
                )
                _messages.value = _messages.value.map { msg ->
                    if (msg.actions.any { it.id == action.id }) {
                        msg.copy(
                            actions = msg.actions.map { existing ->
                                if (existing.id == action.id) res else existing
                            }
                        )
                    } else msg
                }
            }
            refreshDeviceStatus()
            emitMessage("Unlocked! ${queued.size} pending command(s) executed.")
        }
    }

    fun rerunAction(action: DeviceAction) {
        if (actionExecutor.isDeviceLocked() && PendingLockActionQueue.requiresUnlockToShowUi(action.type)) {
            PendingLockActionQueue.enqueue(action)
            _unlockRequestEvents.tryEmit(Unit)
            emitMessage("Unlock karte hi ${action.title} chalega")
            return
        }
        val result = actionExecutor.execute(action)
        refreshDeviceStatus()
        _messages.value = _messages.value.map { msg ->
            if (msg.actions.any { it.id == action.id }) {
                msg.copy(
                    actions = msg.actions.map { existing ->
                        if (existing.id == action.id) result else existing
                    }
                )
            } else {
                msg
            }
        }
        viewModelScope.launch {
            repository.logCommand(
                userCommand = action.title,
                actionType = result.type.wireName,
                actionTitle = result.title,
                resultSummary = result.resultMessage,
                status = result.status
            )
        }
        emitMessage(result.resultMessage.ifBlank { "${result.title} executed" })
    }

    fun runQuickAction(action: DeviceAction) {
        if (actionExecutor.isDeviceLocked() && PendingLockActionQueue.requiresUnlockToShowUi(action.type)) {
            PendingLockActionQueue.enqueue(action)
            _unlockRequestEvents.tryEmit(Unit)
            emitMessage("Unlock karte hi ${action.title} chalega")
            return
        }
        val result = actionExecutor.execute(action)
        refreshDeviceStatus()
        viewModelScope.launch {
            repository.logCommand(
                userCommand = action.title,
                actionType = result.type.wireName,
                actionTitle = result.title,
                resultSummary = result.resultMessage,
                status = result.status
            )
        }
        emitMessage(result.resultMessage.ifBlank { result.title })
    }

    fun toggleTorchDirect() {
        val (_, msg) = actionExecutor.toggleFlashlight()
        refreshDeviceStatus()
        emitMessage(msg)
    }

    fun setMediaVolumeDirect(percent: Int) {
        actionExecutor.setStreamVolumePercent(AudioManager.STREAM_MUSIC, percent, showUi = false)
        refreshDeviceStatus()
    }

    fun setRingVolumeDirect(percent: Int) {
        actionExecutor.setStreamVolumePercent(AudioManager.STREAM_RING, percent, showUi = false)
        refreshDeviceStatus()
    }

    fun clearConversation() {
        voiceManager.stopSpeaking()
        aiEngine.clearConversation()
        _messages.value = emptyList()
        _attachedImage.value = null
        emitMessage("Conversation cleared")
    }

    fun addShortcut(title: String, prompt: String, iconKey: String = "bolt") {
        if (title.isBlank() || prompt.isBlank()) return
        viewModelScope.launch {
            repository.addShortcut(title, prompt, iconKey)
            emitMessage("Shortcut \"$title\" saved")
        }
    }

    fun deleteShortcut(id: Long) {
        viewModelScope.launch {
            repository.deleteShortcut(id)
        }
    }

    fun deleteHistoryItem(id: Long) {
        viewModelScope.launch {
            repository.deleteHistory(id)
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            repository.clearHistory()
            emitMessage("History cleared")
        }
    }

    fun emitMessage(text: String) {
        _snackbarEvents.tryEmit(text)
    }

    @Suppress("DEPRECATION")
    private fun loadScaledBitmap(uri: Uri, maxDim: Int): Bitmap {
        val resolver = getApplication<Application>().contentResolver
        val original = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(resolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val w = info.size.width
                val h = info.size.height
                val scale = maxOf(w, h) / maxDim.toFloat()
                if (scale > 1f) {
                    decoder.setTargetSize((w / scale).toInt().coerceAtLeast(1), (h / scale).toInt().coerceAtLeast(1))
                }
                decoder.isMutableRequired = true
            }
        } else {
            val bmp = MediaStore.Images.Media.getBitmap(resolver, uri)
            val max = maxOf(bmp.width, bmp.height)
            if (max > maxDim) {
                val ratio = maxDim.toFloat() / max
                Bitmap.createScaledBitmap(
                    bmp,
                    (bmp.width * ratio).toInt().coerceAtLeast(1),
                    (bmp.height * ratio).toInt().coerceAtLeast(1),
                    true
                )
            } else bmp
        }
        return original.copy(Bitmap.Config.ARGB_8888, false)
    }

    override fun onCleared() {
        super.onCleared()
        actionExecutor.release()
        voiceManager.release()
    }
}
