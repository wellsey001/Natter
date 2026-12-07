package com.wellsey.natter.calls

import android.annotation.SuppressLint
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.telecom.PhoneAccount
import android.telecom.TelecomManager
import android.widget.Toast
import com.wellsey.natter.data.Contact

object Dialer {
    @SuppressLint("MissingPermission")
    fun call(ctx: Context, number: String) {
        val n = number.trim()
        if (n.isEmpty()) return
        try {
            ctx.getSystemService(TelecomManager::class.java)
                .placeCall(Uri.fromParts(PhoneAccount.SCHEME_TEL, n, null), Bundle())
        } catch (e: SecurityException) {
            toast(ctx, "Natter needs the Phone permission to make calls")
        } catch (e: Exception) {
            toast(ctx, "Couldn't start the call")
        }
    }

    @SuppressLint("MissingPermission")
    fun voicemail(ctx: Context) {
        try {
            ctx.getSystemService(TelecomManager::class.java)
                .placeCall(Uri.fromParts(PhoneAccount.SCHEME_VOICEMAIL, "", null), Bundle())
        } catch (e: Exception) {
            toast(ctx, "No voicemail number is set up")
        }
    }

    fun message(ctx: Context, number: String) =
        start(ctx, Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)))

    fun addContact(ctx: Context, number: String?) {
        val i = Intent(ContactsContract.Intents.Insert.ACTION).setType(ContactsContract.RawContacts.CONTENT_TYPE)
        if (!number.isNullOrBlank()) i.putExtra(ContactsContract.Intents.Insert.PHONE, number)
        start(ctx, i)
    }

    fun editContact(ctx: Context, c: Contact) =
        start(ctx, Intent(Intent.ACTION_EDIT, ContactsContract.Contacts.getLookupUri(c.id, c.lookupKey)))

    fun isDefault(ctx: Context): Boolean =
        ctx.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_DIALER) == true

    private fun start(ctx: Context, i: Intent) {
        try {
            ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            toast(ctx, "No app on this phone can do that")
        }
    }

    fun toast(ctx: Context, text: String) = Toast.makeText(ctx, text, Toast.LENGTH_LONG).show()
}
