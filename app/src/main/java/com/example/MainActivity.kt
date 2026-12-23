package com.example

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.example.device.VoiceMatchEngine
import com.example.firebase.configureAppCheck
import com.example.service.EXTRA_AUTO_START_VOICE
import com.example.service.EXTRA_EXECUTE_PENDING
import com.example.ui.SaathiApp
import com.example.ui.theme.SaathiTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    private val voiceTriggerNonce = MutableStateFlow(0)
    private val unlockExecuteNonce = MutableStateFlow(0)
    private val isDeviceLocked = MutableStateFlow(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // MUST run first with launch intent before Compose UI, ViewModels, or Firebase AI calls.
        configureAppCheck(this, intent)

        applyLockScreenFlags()
        refreshKeyguardState()
        handleAssistantIntent(intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb())
        )

        setContent {
            val trigger by voiceTriggerNonce.collectAsState()
            val unlockExec by unlockExecuteNonce.collectAsState()
            val locked by isDeviceLocked.collectAsState()
            SaathiTheme {
                SaathiApp(
                    voiceTriggerNonce = trigger,
                    unlockExecuteNonce = unlockExec,
                    isDeviceLocked = locked,
                    onRequestUnlockAndRun = { onUnlocked ->
                        requestDeviceUnlock(onUnlocked)
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        applyLockScreenFlags()
        refreshKeyguardState()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        applyLockScreenFlags()
        refreshKeyguardState()
        handleAssistantIntent(intent)
    }

    private fun requestDeviceUnlock(onUnlocked: () -> Unit) {
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (km == null || !km.isKeyguardLocked) {
            isDeviceLocked.value = false
            onUnlocked()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            km.requestDismissKeyguard(
                this,
                object : KeyguardManager.KeyguardDismissCallback() {
                    override fun onDismissSucceeded() {
                        isDeviceLocked.value = false
                        onUnlocked()
                    }
                }
            )
        } else {
            onUnlocked()
        }
    }

    @Suppress("DEPRECATION")
    private fun applyLockScreenFlags() {
        val enabled = VoiceMatchEngine(this).isLockScreenEnabled()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(enabled)
            setTurnScreenOn(enabled)
        } else {
            if (enabled) {
                window.addFlags(
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                )
            } else {
                window.clearFlags(
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                )
            }
        }
    }

    private fun refreshKeyguardState() {
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        isDeviceLocked.value = km?.isKeyguardLocked == true
    }

    private fun handleAssistantIntent(incoming: Intent?) {
        if (incoming == null) return
        val fromAssistantTrigger =
            incoming.getBooleanExtra(EXTRA_AUTO_START_VOICE, false) ||
                incoming.action == Intent.ACTION_ASSIST ||
                incoming.action == Intent.ACTION_VOICE_COMMAND
        if (fromAssistantTrigger) {
            voiceTriggerNonce.value += 1
            incoming.removeExtra(EXTRA_AUTO_START_VOICE)
        }
        if (incoming.getBooleanExtra(EXTRA_EXECUTE_PENDING, false)) {
            unlockExecuteNonce.value += 1
            incoming.removeExtra(EXTRA_EXECUTE_PENDING)
        }
    }
}
