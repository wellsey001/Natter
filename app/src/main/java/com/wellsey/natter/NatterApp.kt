package com.wellsey.natter

import android.app.Application
import com.wellsey.natter.calls.CallNotifier
import com.wellsey.natter.data.MyCardStore
import com.wellsey.natter.data.Notes
import com.wellsey.natter.data.SettingsStore
import com.wellsey.natter.data.Spam
import com.wellsey.natter.data.WhatsAppCalls
import com.wellsey.natter.ui.theme.ThemeStore

class NatterApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Notes.init(this)
        Spam.init(this)
        ThemeStore.init(this)
        SettingsStore.init(this)
        WhatsAppCalls.init(this)
        MyCardStore.init(this)
        com.wellsey.natter.data.Birthdays.schedule(this)
        CallNotifier.createChannels(this)
        com.wellsey.natter.sms.MessageNotifier.createChannel(this)
    }
}
