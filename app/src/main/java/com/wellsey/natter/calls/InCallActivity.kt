package com.wellsey.natter.calls

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.PowerManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.wellsey.natter.ui.theme.NatterTheme

class InCallActivity : ComponentActivity() {
    companion object {
        const val ACTION_ANSWER = "com.wellsey.natter.ANSWER"

        fun start(ctx: Context) {
            try {
                ctx.startActivity(Intent(ctx, InCallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) {
                // If Android won't let us open it right now, the call notification still can.
            }
        }
    }

    private var proximity: PowerManager.WakeLock? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        enableEdgeToEdge()
        handle(intent)
        setContent {
            NatterTheme {
                InCallScreen(onFinish = { finishAndRemoveTask() }, onProximity = ::setProximity)
            }
        }
    }

    /** A volume button silences the ringing; the call (and its GIF) stays on screen. */
    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent?): Boolean {
        if ((keyCode == android.view.KeyEvent.KEYCODE_VOLUME_UP || keyCode == android.view.KeyEvent.KEYCODE_VOLUME_DOWN) &&
            CallManager.state.value.any { it.isRinging }
        ) {
            try {
                getSystemService(android.telecom.TelecomManager::class.java).silenceRinger()
                return true
            } catch (_: SecurityException) {
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(i: Intent?) {
        if (i?.action == ACTION_ANSWER) {
            CallManager.state.value.firstOrNull { it.isRinging }?.let { CallManager.answer(it) }
        }
    }

    /** Screen off while the phone is at your ear. */
    private fun setProximity(on: Boolean) {
        val pm = getSystemService(PowerManager::class.java)
        if (on) {
            if (proximity == null && pm.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)) {
                proximity = pm.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "natter:proximity").also {
                    it.acquire(4 * 60 * 60 * 1000L)
                }
            }
        } else {
            proximity?.let { if (it.isHeld) it.release(PowerManager.RELEASE_FLAG_WAIT_FOR_NO_PROXIMITY) }
            proximity = null
        }
    }

    override fun onDestroy() {
        setProximity(false)
        super.onDestroy()
    }
}
