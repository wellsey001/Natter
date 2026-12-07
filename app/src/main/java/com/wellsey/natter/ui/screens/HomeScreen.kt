package com.wellsey.natter.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wellsey.natter.DialRequest
import com.wellsey.natter.calls.Dialer
import com.wellsey.natter.data.Contact
import com.wellsey.natter.data.PhoneData
import com.wellsey.natter.data.SettingsStore
import com.wellsey.natter.data.WhatsAppCalls
import androidx.compose.runtime.collectAsState
import com.wellsey.natter.ui.PhoneViewModel
import com.wellsey.natter.ui.components.GlassBackground
import com.wellsey.natter.ui.components.Palette
import com.wellsey.natter.ui.components.glass

enum class HomeTab(val label: String, val icon: ImageVector) {
    Favourites("Favourites", Icons.Rounded.Star),
    Recents("Recents", Icons.Rounded.History),
    Contacts("Contacts", Icons.Rounded.People),
    Keypad("Keypad", Icons.Rounded.Dialpad),
}

/** Who a contact page is about: a saved contact, or just a number. */
data class DetailTarget(val contact: Contact?, val number: String)

@Composable
fun HomeScreen(
    vm: PhoneViewModel,
    isDefault: Boolean,
    dialRequest: DialRequest?,
    recentsRequest: Long?,
    onMakeDefault: () -> Unit,
) {
    val ctx = LocalContext.current
    val contacts by vm.contacts.collectAsStateWithLifecycle()
    val calls by vm.calls.collectAsStateWithLifecycle()
    val byKey = remember(contacts) { PhoneData.indexByNumber(contacts) }
    val settings by SettingsStore.settings.collectAsState()
    val waCalls by WhatsAppCalls.calls.collectAsState()
    // Phone calls plus WhatsApp calls, for Favourites stats and contact pages (Recents stays phone-only).
    val allCalls = remember(calls, contacts, waCalls, settings.countWhatsApp) {
        if (settings.countWhatsApp) WhatsAppCalls.merge(calls, contacts, waCalls) else calls
    }
    var tab by rememberSaveable { mutableStateOf(HomeTab.Favourites) }
    var dialText by rememberSaveable { mutableStateOf("") }
    var detail by remember { mutableStateOf<DetailTarget?>(null) }
    var shownDetail by remember { mutableStateOf<DetailTarget?>(null) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var myCardOpen by rememberSaveable { mutableStateOf(false) }
    var myCardQr by remember { mutableStateOf(false) }

    LaunchedEffect(dialRequest) {
        if (dialRequest != null) {
            dialText = dialRequest.number
            tab = HomeTab.Keypad
            detail = null
        }
    }
    LaunchedEffect(recentsRequest) {
        if (recentsRequest != null) {
            tab = HomeTab.Recents
            detail = null
        }
    }
    BackHandler(enabled = myCardOpen) { myCardOpen = false }
    BackHandler(enabled = settingsOpen && !myCardOpen) { settingsOpen = false }
    BackHandler(enabled = detail != null && !settingsOpen) { detail = null }
    BackHandler(enabled = detail == null && !settingsOpen && tab != HomeTab.Favourites) { tab = HomeTab.Favourites }

    val onCall: (String) -> Unit = { Dialer.call(ctx, it) }
    val onOpen: (DetailTarget) -> Unit = {
        shownDetail = it
        detail = it
    }

    GlassBackground {
        AnimatedContent(
            targetState = tab,
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(150)) },
            label = "tabs"
        ) { t ->
            when (t) {
                HomeTab.Favourites -> FavouritesScreen(contacts, allCalls, byKey, isDefault, onMakeDefault, { settingsOpen = true }, onCall, onOpen)
                HomeTab.Recents -> RecentsScreen(calls, byKey, onCall, onOpen)
                HomeTab.Contacts -> ContactsScreen(contacts, onOpen) { qr ->
                    myCardQr = qr
                    myCardOpen = true
                }
                HomeTab.Keypad -> KeypadScreen(dialText, { dialText = it }, contacts, calls, onCall)
            }
        }
        BottomBar(tab, onSelect = { tab = it }, modifier = Modifier.align(Alignment.BottomCenter))

        AnimatedVisibility(
            visible = detail != null,
            enter = slideInHorizontally { it } + fadeIn(),
            exit = slideOutHorizontally { it } + fadeOut(),
        ) {
            shownDetail?.let { d ->
                DetailScreen(d, contacts, allCalls, byKey, vm, onBack = { detail = null }, onCall = onCall)
            }
        }

        AnimatedVisibility(
            visible = settingsOpen,
            enter = slideInHorizontally { it } + fadeIn(),
            exit = slideOutHorizontally { it } + fadeOut(),
        ) {
            SettingsScreen(isDefault = isDefault, onMakeDefault = onMakeDefault, onBack = { settingsOpen = false })
        }

        AnimatedVisibility(
            visible = myCardOpen,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
        ) {
            MyCardScreen(startWithQr = myCardQr, onBack = { myCardOpen = false })
        }
    }
}

@Composable
private fun BottomBar(selected: HomeTab, onSelect: (HomeTab) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .navigationBarsPadding()
            .padding(bottom = 12.dp)
            .glass(RoundedCornerShape(32.dp), fill = Palette.Bar)
            .padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        HomeTab.entries.forEach { t ->
            val on = t == selected
            val bg by animateColorAsState(if (on) Palette.Wash.copy(alpha = 0.14f) else Color.Transparent, label = "tabBg")
            val fg by animateColorAsState(if (on) Palette.Text else Palette.Faint, label = "tabFg")
            Column(
                Modifier
                    .clip(RoundedCornerShape(26.dp))
                    .background(bg)
                    .clickable { onSelect(t) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(t.icon, null, tint = fg, modifier = Modifier.size(22.dp))
                Text(t.label, color = fg, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}
