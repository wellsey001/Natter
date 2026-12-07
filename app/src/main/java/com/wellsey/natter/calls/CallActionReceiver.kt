package com.wellsey.natter.calls

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.wellsey.natter.data.Spam

class CallActionReceiver : BroadcastReceiver() {
    companion object {
        const val HANG_UP = "com.wellsey.natter.HANG_UP"
        const val DECLINE = "com.wellsey.natter.DECLINE"
        const val CALL_BACK = "com.wellsey.natter.CALL_BACK"
        const val BLOCK = "com.wellsey.natter.BLOCK"
        const val CLEAR_MISSED = "com.wellsey.natter.CLEAR_MISSED"
        const val EXTRA_NUMBER = "number"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val number = intent.getStringExtra(EXTRA_NUMBER) ?: ""
        when (intent.action) {
            CALL_BACK -> {
                MissedCalls.clear(context)
                Dialer.call(context, number)
            }
            BLOCK -> {
                MissedCalls.clear(context)
                val blocked = Spam.mark(context, number)
                Dialer.toast(context, if (blocked) "Blocked and marked as spam" else "Marked as spam")
            }
            CLEAR_MISSED -> MissedCalls.clear(context)
            HANG_UP -> CallManager.primary(CallManager.state.value)?.let { CallManager.hangup(it) }
            DECLINE -> CallManager.primary(CallManager.state.value)?.let { if (it.isRinging) CallManager.decline(it) }
        }
    }
}
