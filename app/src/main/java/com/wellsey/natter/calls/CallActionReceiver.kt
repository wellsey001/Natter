package com.wellsey.natter.calls

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class CallActionReceiver : BroadcastReceiver() {
    companion object {
        const val HANG_UP = "com.wellsey.natter.HANG_UP"
        const val DECLINE = "com.wellsey.natter.DECLINE"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val c = CallManager.primary(CallManager.state.value) ?: return
        when (intent.action) {
            HANG_UP -> CallManager.hangup(c)
            DECLINE -> if (c.isRinging) CallManager.decline(c)
        }
    }
}
