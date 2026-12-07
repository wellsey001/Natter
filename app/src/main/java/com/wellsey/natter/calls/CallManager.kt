package com.wellsey.natter.calls

import android.annotation.SuppressLint
import android.content.Context
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telecom.VideoProfile
import com.wellsey.natter.data.Spam
import com.wellsey.natter.data.SpamInfo
import com.wellsey.natter.util.Fmt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A snapshot of one call, so the UI redraws whenever anything about it changes. */
data class CallUi(
    val call: Call,
    val state: Int,
    val number: String,
    val name: String?,
    val restricted: Boolean,
    val connectTime: Long,
    val canHold: Boolean,
    val accounts: List<PhoneAccountHandle>,
    val disconnectLabel: String?,
    val spam: SpamInfo? = null,
    val endedAt: Long = 0,
) {
    val title: String
        get() = name?.takeIf { it.isNotBlank() }
            ?: if (restricted || number.isBlank()) "Private number" else Fmt.pretty(number)

    val isRinging: Boolean
        get() = state == Call.STATE_RINGING || state == Call.STATE_SIMULATED_RINGING
}

/** Holds the live calls that Android hands to Natter, and does things to them. */
object CallManager {
    private val calls = mutableListOf<Call>()

    private val _state = MutableStateFlow<List<CallUi>>(emptyList())
    val state: StateFlow<List<CallUi>> = _state

    private val _audio = MutableStateFlow<CallAudioState?>(null)
    val audio: StateFlow<CallAudioState?> = _audio

    /** The last call to finish, for the "Call ended" screen. */
    private val _ended = MutableStateFlow<CallUi?>(null)
    val ended: StateFlow<CallUi?> = _ended

    @SuppressLint("StaticFieldLeak")
    var service: InCallService? = null

    @SuppressLint("StaticFieldLeak")
    private var appContext: Context? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val spamByCall = HashMap<Call, SpamInfo>()

    private val callback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            publish()
        }

        override fun onDetailsChanged(call: Call, details: Call.Details) {
            publish()
        }
    }

    @Suppress("DEPRECATION")
    fun onAdded(service: InCallService, call: Call) {
        appContext = service.applicationContext
        calls.add(call)
        call.registerCallback(callback)
        _ended.value = null
        service.callAudioState?.let { _audio.value = it }
        publish()
        // Check the number against your call history in the background, then update the screen and notification.
        val number = call.details.handle?.schemeSpecificPart ?: ""
        val ctx = service.applicationContext
        if (number.isNotBlank()) {
            scope.launch {
                val s = withContext(Dispatchers.IO) { Spam.check(ctx, number) }
                if (s != null && call in calls) {
                    spamByCall[call] = s
                    publish()
                }
            }
        }
        val st = call.details.state
        // Outgoing calls open the call screen straight away. Incoming ones do too when full-screen calls
        // are on (Android lets the default phone app do that); otherwise they pop up as a notification.
        val ringing = st == Call.STATE_RINGING || st == Call.STATE_SIMULATED_RINGING
        if (!ringing || com.wellsey.natter.data.SettingsStore.settings.value.fullScreenCalls) InCallActivity.start(service)
    }

    fun onRemoved(call: Call) {
        call.unregisterCallback(callback)
        val last = snapshot(call).copy(endedAt = System.currentTimeMillis())
        calls.remove(call)
        spamByCall.remove(call)
        if (calls.isEmpty()) _ended.value = last
        publish()
    }

    fun onAudio(state: CallAudioState) {
        _audio.value = state
    }

    private fun publish() {
        val list = calls.map(::snapshot)
        _state.value = list
        appContext?.let { CallNotifier.update(it, list) }
    }

    private fun snapshot(call: Call): CallUi {
        val d = call.details
        val number = d.handle?.schemeSpecificPart ?: ""
        val name = d.contactDisplayName
            ?: d.callerDisplayName?.takeIf { d.callerDisplayNamePresentation == TelecomManager.PRESENTATION_ALLOWED }
        return CallUi(
            call = call,
            state = d.state,
            number = number,
            name = name,
            restricted = d.handlePresentation == TelecomManager.PRESENTATION_RESTRICTED,
            connectTime = d.connectTimeMillis,
            canHold = d.can(Call.Details.CAPABILITY_HOLD),
            accounts = accountsFor(call),
            disconnectLabel = d.disconnectCause?.label?.toString(),
            spam = spamByCall[call],
        )
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private fun accountsFor(call: Call): List<PhoneAccountHandle> {
        val d = call.details
        if (d.state != Call.STATE_SELECT_PHONE_ACCOUNT) return emptyList()
        val fromExtras = d.intentExtras?.getParcelableArrayList<PhoneAccountHandle>(Call.AVAILABLE_PHONE_ACCOUNTS)
            ?: d.extras?.getParcelableArrayList<PhoneAccountHandle>(Call.AVAILABLE_PHONE_ACCOUNTS)
        if (!fromExtras.isNullOrEmpty()) return fromExtras
        val ctx = appContext ?: return emptyList()
        return try {
            ctx.getSystemService(TelecomManager::class.java).callCapablePhoneAccounts
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** The call the screen should be about: ringing first, then one being set up, then the live one. */
    fun primary(list: List<CallUi>): CallUi? {
        val live = list.filter { it.state != Call.STATE_DISCONNECTED }
        return live.firstOrNull { it.isRinging }
            ?: live.firstOrNull { it.state == Call.STATE_SELECT_PHONE_ACCOUNT }
            ?: live.firstOrNull {
                it.state == Call.STATE_DIALING || it.state == Call.STATE_CONNECTING ||
                    it.state == Call.STATE_NEW || it.state == Call.STATE_PULLING_CALL
            }
            ?: live.firstOrNull { it.state == Call.STATE_ACTIVE }
            ?: live.firstOrNull()
    }

    fun answer(c: CallUi) = c.call.answer(VideoProfile.STATE_AUDIO_ONLY)
    fun decline(c: CallUi) = c.call.reject(false, null)
    fun declineWithMessage(c: CallUi, message: String) = c.call.reject(true, message)
    fun hangup(c: CallUi) = c.call.disconnect()
    fun toggleHold(c: CallUi) = if (c.state == Call.STATE_HOLDING) c.call.unhold() else c.call.hold()

    /** Switch to the call on hold; the network puts the current one on hold. */
    fun swapTo(held: CallUi) = held.call.unhold()

    fun selectAccount(c: CallUi, handle: PhoneAccountHandle) = c.call.phoneAccountSelected(handle, false)
    fun startTone(c: CallUi, digit: Char) = c.call.playDtmfTone(digit)
    fun stopTone(c: CallUi) = c.call.stopDtmfTone()

    fun setMuted(muted: Boolean) {
        service?.setMuted(muted)
    }

    @Suppress("DEPRECATION")
    fun setRoute(route: Int) {
        service?.setAudioRoute(route)
    }
}
