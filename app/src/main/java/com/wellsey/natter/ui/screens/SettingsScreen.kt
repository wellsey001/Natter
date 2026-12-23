package com.wellsey.natter.ui.screens

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.telecom.TelecomManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.wellsey.natter.calls.Dialer
import com.wellsey.natter.calls.WhatsAppCallListener
import com.wellsey.natter.data.WhatsAppCalls
import com.wellsey.natter.data.SettingsStore
import com.wellsey.natter.ui.components.GlassBackground
import com.wellsey.natter.ui.components.Palette
import com.wellsey.natter.ui.components.ScreenTitle
import com.wellsey.natter.ui.components.SectionHeader
import com.wellsey.natter.ui.components.ThemePickerDialog
import com.wellsey.natter.ui.components.blockTouches
import com.wellsey.natter.ui.components.glass
import com.wellsey.natter.ui.theme.ThemeStore

@Composable
fun SettingsScreen(isDefault: Boolean, onMakeDefault: () -> Unit, isSmsDefault: Boolean = false, onMakeSmsDefault: () -> Unit = {}, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val s by SettingsStore.settings.collectAsState()
    val theme by ThemeStore.choice.collectAsState()
    var themePicker by remember { mutableStateOf(false) }
    val waCalls by WhatsAppCalls.calls.collectAsState()
    var waAccess by remember { mutableStateOf(WhatsAppCalls.hasAccess(ctx)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { waAccess = WhatsAppCalls.hasAccess(ctx) }
    if (themePicker) ThemePickerDialog { themePicker = false }

    GlassBackground(Modifier.blockTouches()) {
        LazyColumn(
            Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 48.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                    IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, "Back", tint = Palette.Text) }
                }
                ScreenTitle("Settings", null, Modifier.padding(start = 4.dp))
                com.wellsey.natter.SeasonalSetting()
            }

            item { SectionHeader("Look") }
            item {
                Group {
                    LinkRow("Theme", theme.label) { themePicker = true }
                    Divider()
                    var opening by remember { mutableStateOf(com.wellsey.natter.Opening.isOn(ctx)) }
                    SwitchRow("Opening animation", "Plays when you open Natter", opening) {
                        opening = it
                        com.wellsey.natter.Opening.setOn(ctx, it)
                    }
                }
            }

            item { SectionHeader("Favourites") }
            item {
                Group {
                    SwitchRow(
                        "Overdue a natter",
                        "Nudges you about favourites and regulars you haven't rung for a while",
                        s.showOverdue
                    ) { on -> SettingsStore.update { it.copy(showOverdue = on) } }
                    AnimatedVisibility(visible = s.showOverdue) {
                        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) {
                            Text("Overdue after", color = Palette.Dim, fontSize = 13.sp)
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(1, 2, 3, 4).forEach { w ->
                                    Chip(if (w == 1) "1 week" else "$w weeks", s.overdueWeeks == w) {
                                        SettingsStore.update { it.copy(overdueWeeks = w) }
                                    }
                                }
                            }
                        }
                    }
                    Divider()
                    SwitchRow(
                        "Top natters this year",
                        "Ranks who you've talked to most",
                        s.showTopNatters
                    ) { on -> SettingsStore.update { it.copy(showTopNatters = on) } }
                }
            }

            item { SectionHeader("Calendar") }
            item {
                val askCalendar = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { ok ->
                    SettingsStore.update { it.copy(showPlans = ok) }
                }
                Group {
                    SwitchRow(
                        "Next plan with them",
                        "Shows what's next in your calendar with someone while you're on the phone to them",
                        s.showPlans && com.wellsey.natter.data.Plans.allowed(ctx)
                    ) { on ->
                        if (on && !com.wellsey.natter.data.Plans.allowed(ctx)) askCalendar.launch(android.Manifest.permission.READ_CALENDAR)
                        else SettingsStore.update { it.copy(showPlans = on) }
                    }
                    Divider()
                    SwitchRow(
                        "Birthdays",
                        "Tells you at 9am, with buttons to ring or text. Uses the birthdays in your contacts.",
                        s.birthdays
                    ) { on ->
                        SettingsStore.update { it.copy(birthdays = on) }
                        com.wellsey.natter.data.Birthdays.schedule(ctx)
                    }
                }
            }

            item { SectionHeader("Calls") }
            item {
                Group {
                    SwitchRow(
                        "Spam warnings",
                        "Flags numbers that look dodgy, based on your call history",
                        s.spamWarnings
                    ) { on -> SettingsStore.update { it.copy(spamWarnings = on) } }
                    Divider()
                    SwitchRow(
                        "Add a note after calls",
                        "Shows an \"Add a note\" button when a call ends",
                        s.noteAfterCalls
                    ) { on -> SettingsStore.update { it.copy(noteAfterCalls = on) } }
                    Divider()
                    SwitchRow(
                        "Keypad vibration",
                        "A little buzz when you tap a key",
                        s.keypadVibration
                    ) { on -> SettingsStore.update { it.copy(keypadVibration = on) } }
                }
            }

            item { SectionHeader("Incoming calls") }
            item {
                Group {
                    SwitchRow(
                        "Full-screen incoming calls",
                        "Calls take over the whole screen, even when you're using another app",
                        s.fullScreenCalls
                    ) { on -> SettingsStore.update { it.copy(fullScreenCalls = on) } }
                    Divider()
                    com.wellsey.natter.ui.components.GifPickerRow(
                        com.wellsey.natter.data.CallGifs.DEFAULT, "Call GIF",
                        "Pick a GIF to play behind incoming calls",
                        "Plays for everyone without their own GIF. Set one for someone on their contact page."
                    )
                    Divider()
                    LinkRow(
                        "GIPHY key",
                        if (s.giphyKey.isBlank()) "Not set: add one by tapping Search GIPHY above" else "Set · tap to remove it"
                    ) { if (s.giphyKey.isNotBlank()) SettingsStore.update { it.copy(giphyKey = "") } }
                    Divider()
                    LinkRow("Preview an incoming call", "See how a call looks, with your GIF and ringtone") {
                        com.wellsey.natter.calls.CallPreviewActivity.start(ctx, "Test caller", "07700 900123")
                    }
                    val nm = ctx.getSystemService(android.app.NotificationManager::class.java)
                    if (android.os.Build.VERSION.SDK_INT >= 34 && !nm.canUseFullScreenIntent()) {
                        Divider()
                        LinkRow("Allow full-screen calls", "Needed for calls to fill the screen when the phone is locked") {
                            try {
                                ctx.startActivity(
                                    Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, android.net.Uri.parse("package:${ctx.packageName}"))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            } catch (_: Exception) {
                                openNotificationSettings(ctx)
                            }
                        }
                    }
                }
            }

            item { SectionHeader("WhatsApp") }
            item {
                Group {
                    SwitchRow(
                        "Count WhatsApp calls",
                        when {
                            !s.countWhatsApp -> "Add WhatsApp calls to Top natters and Overdue. Only counts calls from now on."
                            !waAccess -> "Needs notification access. Tap here to allow it."
                            else -> "On · ${waCalls.size} WhatsApp ${if (waCalls.size == 1) "call" else "calls"} counted so far"
                        },
                        s.countWhatsApp
                    ) { on ->
                        SettingsStore.update { it.copy(countWhatsApp = on) }
                        if (on && !waAccess) openListenerSettings(ctx)
                    }
                    if (s.countWhatsApp && !waAccess) {
                        Divider()
                        LinkRow("Allow notification access", "Natter only reads WhatsApp's call notifications") { openListenerSettings(ctx) }
                    }
                }
            }

            item { SectionHeader("Phone") }
            item {
                Group {
                    LinkRow("Default phone app", if (isDefault) "Natter" else "Not Natter yet: tap to change", onClick = onMakeDefault)
                    Divider()
                    LinkRow(
                        "Default texting app",
                        if (isSmsDefault) "Natter. Tap to switch back to another app"
                        else "Not Natter yet: tap to change. Texts stay put; RCS features only work in Google Messages",
                        onClick = onMakeSmsDefault
                    )
                    Divider()
                    LinkRow("Blocked numbers", "Managed by Android") { openBlocked(ctx) }
                    Divider()
                    LinkRow("Notifications", "Turn on banners so incoming calls pop up") { openNotificationSettings(ctx) }
                }
            }

            item { SectionHeader("About") }
            item {
                Group {
                    LinkRow("Natter", "Version ${versionName(ctx)} · made by wellsey001", onClick = null)
                }
            }
        }
    }
}

@Composable
private fun Group(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().glass(), content = content)
}

@Composable
private fun Divider() {
    HorizontalDivider(Modifier.padding(horizontal = 16.dp), thickness = 1.dp, color = Palette.Wash.copy(alpha = 0.08f))
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Palette.Text, fontWeight = FontWeight.Medium, fontSize = 16.sp)
            Text(subtitle, color = Palette.Dim, fontSize = 13.sp)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Palette.OnAccent,
                checkedTrackColor = Palette.Mint,
                checkedBorderColor = Color.Transparent,
                uncheckedThumbColor = Palette.Dim,
                uncheckedTrackColor = Palette.Wash.copy(alpha = 0.10f),
                uncheckedBorderColor = Color.Transparent,
            )
        )
    }
}

@Composable
private fun LinkRow(title: String, value: String, onClick: (() -> Unit)?) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Palette.Text, fontWeight = FontWeight.Medium, fontSize = 16.sp)
            Text(value, color = Palette.Dim, fontSize = 13.sp)
        }
        if (onClick != null) Icon(Icons.Rounded.ChevronRight, null, tint = Palette.Faint)
    }
}

@Composable
private fun Chip(label: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (on) Palette.Mint else Palette.Wash.copy(alpha = 0.08f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Text(label, color = if (on) Palette.OnAccent else Palette.Text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

private fun openListenerSettings(ctx: Context) {
    try {
        ctx.startActivity(
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
                Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                ComponentName(ctx, WhatsAppCallListener::class.java).flattenToString()
            )
        )
    } catch (e: Exception) {
        try {
            ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        } catch (_: Exception) {
            Dialer.toast(ctx, "Couldn't open notification access settings")
        }
    }
}

private fun openBlocked(ctx: Context) {
    try {
        ctx.startActivity(ctx.getSystemService(TelecomManager::class.java).createManageBlockedNumbersIntent())
    } catch (e: Exception) {
        Dialer.toast(ctx, "Couldn't open blocked numbers")
    }
}

private fun openNotificationSettings(ctx: Context) {
    try {
        ctx.startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
        )
    } catch (e: Exception) {
        Dialer.toast(ctx, "Couldn't open notification settings")
    }
}

private fun versionName(ctx: Context): String = try {
    ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "?"
} catch (e: Exception) {
    "?"
}
