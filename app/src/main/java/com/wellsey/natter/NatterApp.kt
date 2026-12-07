package com.wellsey.natter

import android.app.Application
import com.wellsey.natter.calls.CallNotifier
import com.wellsey.natter.data.Notes

class NatterApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Notes.init(this)
        CallNotifier.createChannels(this)
    }
}
