package com.wellsey.natter.calls

import android.app.Notification
import android.app.Person
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.wellsey.natter.data.AppCall
import com.wellsey.natter.data.SettingsStore
import com.wellsey.natter.data.WhatsAppCalls

/**
 * Times WhatsApp calls from WhatsApp's own "ongoing call" notification: the call starts when
 * that notification shows that the call is connected, and ends when it goes away.
 * Only reads notifications from WhatsApp, and only while "Count WhatsApp calls" is on.
 */
class WhatsAppCallListener : NotificationListenerService() {
    private data class Live(val name: String, val start: Long, val video: Boolean)

    private val live = HashMap<String, Live>()
    private val packages = setOf("com.whatsapp", "com.whatsapp.w4b")

    override fun onListenerConnected() {
        // Pick up a call that was already going when Natter started listening.
        try {
            activeNotifications?.forEach { onNotificationPosted(it) }
        } catch (_: Exception) {
        }
    }

    @Suppress("DEPRECATION")
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName !in packages) return
        if (!SettingsStore.settings.value.countWhatsApp) return
        val n = sbn.notification ?: return
        val ex = n.extras ?: return
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val text = ex.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val callType = ex.getInt(Notification.EXTRA_CALL_TYPE, 0)
        val chronometer = ex.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER)
        val ongoingFlag = (n.flags and Notification.FLAG_ONGOING_EVENT) != 0

        val isCall = n.category == Notification.CATEGORY_CALL || callType != 0
        val connected = callType == Notification.CallStyle.CALL_TYPE_ONGOING ||
            (ongoingFlag && (chronometer || text.contains("ongoing", ignoreCase = true)))
        if (!isCall || !connected) return
        if (sbn.key in live) return

        val person = try {
            ex.getParcelable<Person>(Notification.EXTRA_CALL_PERSON)?.name?.toString()
        } catch (_: Exception) {
            null
        }
        val name = (person ?: title)?.takeIf { it.isNotBlank() } ?: return
        val now = System.currentTimeMillis()
        val start = if (chronometer && n.`when` in (now - 6 * 3600_000L)..now) n.`when` else now
        live[sbn.key] = Live(name, start, text.contains("video", ignoreCase = true))
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        val call = live.remove(sbn.key) ?: return
        val seconds = (System.currentTimeMillis() - call.start) / 1000
        if (seconds >= 3) WhatsAppCalls.add(applicationContext, AppCall(call.name, call.start, seconds, call.video))
    }
}
