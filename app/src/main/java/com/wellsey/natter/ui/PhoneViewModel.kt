package com.wellsey.natter.ui

import android.app.Application
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.CallLog
import android.provider.ContactsContract
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.wellsey.natter.data.CallEntry
import com.wellsey.natter.data.Contact
import com.wellsey.natter.data.PhoneData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PhoneViewModel(app: Application) : AndroidViewModel(app) {
    private val _contacts = MutableStateFlow<List<Contact>>(emptyList())
    val contacts: StateFlow<List<Contact>> = _contacts

    private val _calls = MutableStateFlow<List<CallEntry>>(emptyList())
    val calls: StateFlow<List<CallEntry>> = _calls

    private var observing = false
    private var job: Job? = null

    // Reloads whenever contacts or the call log change, e.g. right after a call ends.
    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            refresh()
        }
    }

    init {
        refresh()
    }

    fun refresh() {
        observe()
        job?.cancel()
        job = viewModelScope.launch {
            delay(150)
            val ctx = getApplication<Application>()
            val (c, l) = withContext(Dispatchers.IO) { PhoneData.loadContacts(ctx) to PhoneData.loadCalls(ctx) }
            _contacts.value = c
            _calls.value = l
        }
    }

    private fun observe() {
        if (observing) return
        val cr = getApplication<Application>().contentResolver
        try {
            cr.registerContentObserver(ContactsContract.Contacts.CONTENT_URI, true, observer)
            cr.registerContentObserver(CallLog.Calls.CONTENT_URI, true, observer)
            observing = true
        } catch (e: Exception) {
            try {
                cr.unregisterContentObserver(observer)
            } catch (_: Exception) {
            }
        }
    }

    fun setStarred(c: Contact, starred: Boolean) {
        _contacts.value = _contacts.value.map { if (it.id == c.id) it.copy(starred = starred) else it }
        viewModelScope.launch(Dispatchers.IO) { PhoneData.setStarred(getApplication<Application>(), c.id, starred) }
    }

    override fun onCleared() {
        getApplication<Application>().contentResolver.unregisterContentObserver(observer)
    }
}
