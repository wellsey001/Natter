package com.wellsey.natter.calls

import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService

/** Android binds to this once Natter is the default phone app, and passes it every call. */
class NatterInCallService : InCallService() {
    override fun onCreate() {
        super.onCreate()
        CallManager.service = this
    }

    override fun onDestroy() {
        if (CallManager.service === this) CallManager.service = null
        super.onDestroy()
    }

    override fun onCallAdded(call: Call) {
        CallManager.onAdded(this, call)
    }

    override fun onCallRemoved(call: Call) {
        CallManager.onRemoved(call)
    }

    @Deprecated("Deprecated in Java")
    override fun onCallAudioStateChanged(audioState: CallAudioState) {
        CallManager.onAudio(audioState)
    }
}
