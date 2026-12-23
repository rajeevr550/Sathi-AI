package com.example.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.ai.SaathiAiEngine
import com.example.data.ActionStatus
import com.example.data.AssistantRepository
import com.example.data.SaathiDatabase
import com.example.device.DeviceActionExecutor
import com.example.device.FastCommandRouter
import com.example.device.PendingLockActionQueue
import com.example.device.VoiceManager
import com.example.device.VoiceMatchEngine
import com.example.device.WakeWordDetector
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val TAG = "SaathiBgService"
private const val CHANNEL_ID = "saathi_assistant_bg_channel"
private const val NOTIFICATION_ID = 4041
private const val KEY_TEXT_REPLY = "saathi_inline_command"

const val ACTION_START_BG = "com.example.action.START_BG"
const val ACTION_STOP_BG = "com.example.action.STOP_BG"
const val ACTION_START_WAKE = "com.example.action.START_WAKE"
const val ACTION_STOP_WAKE = "com.example.action.STOP_WAKE"
const val ACTION_TOGGLE_TORCH = "com.example.action.TOGGLE_TORCH"
const val ACTION_INLINE_COMMAND = "com.example.action.INLINE_COMMAND"
const val EXTRA_AUTO_START_VOICE = "com.example.extra.AUTO_START_VOICE"
const val EXTRA_EXECUTE_PENDING = "com.example.extra.EXECUTE_PENDING"

class SaathiBackgroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var actionExecutor: DeviceActionExecutor
    private lateinit var voiceManager: VoiceManager
    private lateinit var voiceMatchEngine: VoiceMatchEngine
    private lateinit var aiEngine: SaathiAiEngine
    private lateinit var repository: AssistantRepository

    private var wakeRecognizer: SpeechRecognizer? = null
    private var voiceGateJob: Job? = null
    private var wakeEnabled = false
    private var awaitingFollowUpCommand = false
    private var isRestartScheduled = false
    private var lastStatusLine: String = "Bolo ya reply karke command dein"

    private val restartWakeRunnable = Runnable {
        isRestartScheduled = false
        if (wakeEnabled) {
            beginWakeCycle()
        }
    }

    companion object {
        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _isWakeWordActive = MutableStateFlow(false)
        val isWakeWordActive: StateFlow<Boolean> = _isWakeWordActive.asStateFlow()

        fun start(context: Context) {
            val intent = Intent(context, SaathiBackgroundService::class.java).apply {
                action = ACTION_START_BG
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, SaathiBackgroundService::class.java).apply {
                action = ACTION_STOP_BG
            }
            context.startService(intent)
        }

        fun startWakeWord(context: Context) {
            val intent = Intent(context, SaathiBackgroundService::class.java).apply {
                action = ACTION_START_WAKE
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stopWakeWord(context: Context) {
            val intent = Intent(context, SaathiBackgroundService::class.java).apply {
                action = ACTION_STOP_WAKE
            }
            context.startService(intent)
        }
    }

    override fun onCreate() {
        super.onCreate()
        actionExecutor = DeviceActionExecutor(applicationContext)
        voiceManager = VoiceManager(applicationContext)
        voiceMatchEngine = VoiceMatchEngine(applicationContext)
        aiEngine = SaathiAiEngine()
        repository = AssistantRepository(SaathiDatabase.getInstance(applicationContext).assistantDao())
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_BG -> {
                stopWakeListeningLoop()
                _isRunning.value = false
                setBackgroundPreference(this, false)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_START_WAKE -> {
                if (!hasMicPermission()) {
                    lastStatusLine = "Hey Saathi ke liye Mic permission dein"
                    ensureForeground(includeMic = false)
                    updateNotification()
                    return START_STICKY
                }
                ensureForeground(includeMic = true)
                startWakeListeningLoop()
                return START_STICKY
            }

            ACTION_STOP_WAKE -> {
                stopWakeListeningLoop()
                lastStatusLine = "Bolo ya reply karke command dein"
                ensureForeground(includeMic = false)
                updateNotification()
                return START_STICKY
            }

            ACTION_TOGGLE_TORCH -> {
                ensureForeground(includeMic = wakeEnabled && hasMicPermission())
                val (_, msg) = actionExecutor.toggleFlashlight()
                lastStatusLine = msg
                updateNotification()
                return START_STICKY
            }

            ACTION_INLINE_COMMAND -> {
                ensureForeground(includeMic = wakeEnabled && hasMicPermission())
                val replyBundle = RemoteInput.getResultsFromIntent(intent)
                val command = replyBundle?.getCharSequence(KEY_TEXT_REPLY)?.toString()?.trim().orEmpty()
                if (command.isNotEmpty()) {
                    executeCommand(command)
                }
                return START_STICKY
            }

            else -> {
                ensureForeground(includeMic = wakeEnabled && hasMicPermission())
                return START_STICKY
            }
        }
    }

    private fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    private fun ensureForeground(includeMic: Boolean) {
        val notification = buildNotification(lastStatusLine)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val types = if (includeMic && hasMicPermission()) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE or
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                } else {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                }
                ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, types)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            _isRunning.value = true
            setBackgroundPreference(this, true)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to enter foreground mode", e)
            _isRunning.value = false
            _isWakeWordActive.value = false
            stopSelf()
        }
    }

    private fun startWakeListeningLoop() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            lastStatusLine = "Is device par SpeechRecognizer available nahi hai"
            _isWakeWordActive.value = false
            updateNotification()
            return
        }
        wakeEnabled = true
        awaitingFollowUpCommand = false
        _isWakeWordActive.value = true
        lastStatusLine = if (voiceMatchEngine.isVoiceLockActive()) {
            "Locked to YOUR voice • \"Hey Saathi\"…"
        } else {
            "Listening for \"Hey Saathi\"…"
        }
        updateNotification()
        scheduleWakeRestart(delayMs = 200L)
    }

    private fun stopWakeListeningLoop() {
        wakeEnabled = false
        awaitingFollowUpCommand = false
        _isWakeWordActive.value = false
        mainHandler.removeCallbacks(restartWakeRunnable)
        isRestartScheduled = false
        voiceGateJob?.cancel()
        voiceGateJob = null
        destroyWakeRecognizer()
    }

    private fun scheduleWakeRestart(delayMs: Long) {
        if (!wakeEnabled || isRestartScheduled) return
        isRestartScheduled = true
        mainHandler.postDelayed(restartWakeRunnable, delayMs)
    }

    private fun destroyWakeRecognizer() {
        try {
            wakeRecognizer?.cancel()
            wakeRecognizer?.destroy()
        } catch (e: Exception) {
            Log.w(TAG, "Error destroying wake recognizer", e)
        } finally {
            wakeRecognizer = null
        }
    }

    /**
     * When Voice Match Lock is enabled and a voiceprint is enrolled, verify speaker timbre
     * using real on-device AudioRecord PCM BEFORE invoking SpeechRecognizer.
     */
    private fun beginWakeCycle() {
        if (!wakeEnabled || !hasMicPermission()) return
        if (voiceMatchEngine.isVoiceLockActive()) {
            startVoiceMatchGate()
        } else {
            beginSpeechRecognition(verifiedByVoiceMatch = false)
        }
    }

    private fun startVoiceMatchGate() {
        destroyWakeRecognizer()
        voiceGateJob?.cancel()
        voiceGateJob = serviceScope.launch(Dispatchers.IO) {
            val pcm = voiceMatchEngine.captureNextSpeechBurst(
                shouldContinue = { isActive && wakeEnabled && voiceMatchEngine.isVoiceLockActive() },
                maxCaptureMs = 2100L
            )
            if (!isActive || !wakeEnabled) return@launch
            if (pcm == null) {
                mainHandler.post { scheduleWakeRestart(300L) }
                return@launch
            }
            val result = voiceMatchEngine.verifyPcm(pcm)
            mainHandler.post {
                if (!wakeEnabled) return@post
                if (!result.hasSpeech) {
                    scheduleWakeRestart(300L)
                } else if (result.matched) {
                    lastStatusLine = "Voice matched (${result.scorePercent}%) • Sun raha hoon…"
                    updateNotification()
                    voiceManager.speak("Haan, boliye?")
                    mainHandler.postDelayed({
                        if (wakeEnabled) beginSpeechRecognition(verifiedByVoiceMatch = true)
                    }, 900L)
                } else {
                    lastStatusLine = "Voice mismatch (${result.scorePercent}%) — blocked"
                    updateNotification()
                    scheduleWakeRestart(900L)
                }
            }
        }
    }

    private fun beginSpeechRecognition(verifiedByVoiceMatch: Boolean) {
        if (!wakeEnabled || !hasMicPermission()) return
        destroyWakeRecognizer()

        try {
            val recognizer = SpeechRecognizer.createSpeechRecognizer(applicationContext)
            wakeRecognizer = recognizer
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}

                override fun onError(error: Int) {
                    if (!wakeEnabled) return
                    when (error) {
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                            stopWakeListeningLoop()
                            lastStatusLine = "Mic permission chahiye — app kholkar enable karein"
                            updateNotification()
                        }
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> scheduleWakeRestart(2200L)
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                            scheduleWakeRestart(3500L)
                        else -> scheduleWakeRestart(900L)
                    }
                }

                override fun onResults(results: Bundle?) {
                    if (!wakeEnabled) return
                    val spoken = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        .orEmpty()
                        .trim()

                    if (spoken.isEmpty()) {
                        scheduleWakeRestart(600L)
                        return
                    }

                    // If speaker ALREADY passed Voice Match Lock, execute their command directly!
                    if (verifiedByVoiceMatch) {
                        val stripped = WakeWordDetector.detect(spoken)
                        val cmd = if (stripped.detected && stripped.trailingCommand.isNotBlank()) {
                            stripped.trailingCommand
                        } else if (stripped.detected) {
                            ""
                        } else spoken
                        if (cmd.isNotBlank()) {
                            executeCommand(cmd, resumeWakeAfter = true)
                        } else {
                            scheduleWakeRestart(600L)
                        }
                        return
                    }

                    if (awaitingFollowUpCommand) {
                        awaitingFollowUpCommand = false
                        executeCommand(spoken, resumeWakeAfter = true)
                        return
                    }

                    val detection = WakeWordDetector.detect(spoken)
                    if (detection.detected) {
                        if (detection.trailingCommand.isNotBlank()) {
                            executeCommand(detection.trailingCommand, resumeWakeAfter = true)
                        } else {
                            awaitingFollowUpCommand = true
                            lastStatusLine = "Haan, boliye?"
                            updateNotification()
                            voiceManager.speak("Haan, boliye?")
                            scheduleWakeRestart(1200L)
                        }
                    } else {
                        scheduleWakeRestart(600L)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "hi-IN")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            recognizer.startListening(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start wake listener", e)
            scheduleWakeRestart(2500L)
        }
    }

    private fun executeCommand(command: String, resumeWakeAfter: Boolean = false) {
        lastStatusLine = "Running: $command"
        updateNotification()

        serviceScope.launch {
            val status = actionExecutor.readDeviceStatus()
            val fast = FastCommandRouter.tryMatch(command, status)
            if (fast != null) {
                var queuedAny = false
                val messages = fast.actions.map { action ->
                    val (msg, queued) = runOrQueueOnLockScreen(command, action)
                    if (queued) queuedAny = true
                    msg
                }
                val summary = messages.firstOrNull().orEmpty().ifBlank { fast.replyText }
                lastStatusLine = summary
                updateNotification()
                voiceManager.speak(
                    if (queuedAny) "Phone unlock karte hi open kar raha hoon." else fast.replyText
                )
                if (resumeWakeAfter && wakeEnabled) scheduleWakeRestart(1800L)
                return@launch
            }

            try {
                val response = aiEngine.processCommand(
                    userPrompt = command,
                    deviceStatus = status,
                    attachedImage = null
                )
                var queuedAny = false
                for (action in response.actions) {
                    val (_, queued) = runOrQueueOnLockScreen(command, action)
                    if (queued) queuedAny = true
                }
                if (response.actions.isEmpty()) {
                    repository.logCommand(
                        userCommand = command,
                        actionType = "background_ai",
                        actionTitle = "Voice Reply",
                        resultSummary = response.replyText.take(120),
                        status = ActionStatus.INFO
                    )
                }
                lastStatusLine = if (queuedAny) {
                    "Unlock karke run karein: ${response.actions.firstOrNull()?.title ?: command}"
                } else {
                    response.replyText
                }
                updateNotification()
                voiceManager.speak(
                    if (queuedAny) "${response.replyText} Phone unlock karte hi open kar dunga." else response.replyText
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Background AI command failed", e)
                lastStatusLine = "Error: ${e.localizedMessage ?: "App kholkar try karein."}"
                updateNotification()
            } finally {
                if (resumeWakeAfter && wakeEnabled) scheduleWakeRestart(2200L)
            }
        }
    }

    private suspend fun runOrQueueOnLockScreen(
        command: String,
        action: com.example.data.DeviceAction
    ): Pair<String, Boolean> {
        val locked = actionExecutor.isDeviceLocked()
        return if (locked && PendingLockActionQueue.requiresUnlockToShowUi(action.type)) {
            PendingLockActionQueue.enqueue(action)
            val msg = "Queued — unlock karke chalega: ${action.title}"
            repository.logCommand(
                userCommand = command,
                actionType = action.type.wireName,
                actionTitle = action.title,
                resultSummary = msg,
                status = ActionStatus.READY
            )
            msg to true
        } else {
            val executed = actionExecutor.execute(action)
            repository.logCommand(
                userCommand = command,
                actionType = executed.type.wireName,
                actionTitle = executed.title,
                resultSummary = executed.resultMessage.ifBlank { executed.subtitle },
                status = executed.status
            )
            executed.resultMessage.ifBlank { executed.title } to false
        }
    }

    private fun updateNotification() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        manager?.notify(NOTIFICATION_ID, buildNotification(lastStatusLine))
    }

    private fun buildNotification(contentText: String): Notification {
        val hasPending = PendingLockActionQueue.pending.value.isNotEmpty()
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (hasPending) putExtra(EXTRA_EXECUTE_PENDING, true)
        }
        val openAppPending = PendingIntent.getActivity(
            this,
            100,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val voiceIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_AUTO_START_VOICE, true)
        }
        val voicePending = PendingIntent.getActivity(
            this,
            101,
            voiceIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val torchIntent = Intent(this, SaathiBackgroundService::class.java).apply {
            action = ACTION_TOGGLE_TORCH
        }
        val torchPending = PendingIntent.getService(
            this,
            102,
            torchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val remoteInput = RemoteInput.Builder(KEY_TEXT_REPLY)
            .setLabel("Command likhein (e.g. Torch on, Volume 50%)")
            .build()
        val replyIntent = Intent(this, SaathiBackgroundService::class.java).apply {
            action = ACTION_INLINE_COMMAND
        }
        val replyFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val replyPending = PendingIntent.getService(this, 104, replyIntent, replyFlags)

        val replyAction = NotificationCompat.Action.Builder(
            android.R.drawable.ic_menu_send,
            "Command",
            replyPending
        )
            .addRemoteInput(remoteInput)
            .setAllowGeneratedReplies(true)
            .build()

        val torchOn = actionExecutor.torchState.value
        val voiceLocked = voiceMatchEngine.isVoiceLockActive()
        val title = when {
            hasPending -> "Saathi AI • Tap to Unlock & Run (${PendingLockActionQueue.pending.value.size})"
            wakeEnabled && voiceLocked -> "Saathi AI • Voice Lock Active"
            wakeEnabled -> "Saathi AI • \"Hey Saathi\" Active"
            else -> "Saathi AI • Active on Lock Screen"
        }

        val visibility = if (voiceMatchEngine.isLockScreenEnabled()) {
            NotificationCompat.VISIBILITY_PUBLIC
        } else {
            NotificationCompat.VISIBILITY_PRIVATE
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
            .setVisibility(visibility)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openAppPending)
            .addAction(replyAction)
            .addAction(android.R.drawable.ic_btn_speak_now, "Speak", voicePending)
            .addAction(
                android.R.drawable.ic_menu_compass,
                if (torchOn) "Torch OFF" else "Torch ON",
                torchPending
            )
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Saathi AI Background Mode",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Saathi AI ko lock screen aur background mein active rakhta hai voice lock, inline reply aur torch ke liye."
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setShowBadge(false)
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            manager?.createNotificationChannel(channel)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopWakeListeningLoop()
        _isRunning.value = false
        serviceScope.cancel()
        actionExecutor.release()
        voiceManager.release()
        super.onDestroy()
    }
}

private const val PREFS_NAME = "saathi_prefs"
private const val KEY_BG_ENABLED = "bg_mode_enabled"

fun setBackgroundPreference(context: Context, enabled: Boolean) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putBoolean(KEY_BG_ENABLED, enabled)
        .apply()
}

fun isBackgroundPreferenceEnabled(context: Context): Boolean {
    return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .getBoolean(KEY_BG_ENABLED, false)
}
