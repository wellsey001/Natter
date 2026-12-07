package com.wellsey.natter

import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wellsey.natter.calls.Dialer
import com.wellsey.natter.ui.PhoneViewModel
import com.wellsey.natter.ui.screens.HomeScreen
import com.wellsey.natter.ui.screens.SetupScreen
import com.wellsey.natter.ui.theme.NatterTheme

/** A number to show on the keypad, e.g. after tapping a phone number in another app. */
data class DialRequest(val number: String, val id: Long = System.nanoTime())

class MainActivity : ComponentActivity() {
    companion object {
        const val EXTRA_OPEN_RECENTS = "com.wellsey.natter.OPEN_RECENTS"
    }

    private val vm: PhoneViewModel by viewModels()
    private var recentsRequest by mutableStateOf<Long?>(null)
    private var isDefault by mutableStateOf(false)
    private var hasPerms by mutableStateOf(false)
    private var skippedDefault by mutableStateOf(false)
    private var dialRequest by mutableStateOf<DialRequest?>(null)

    private val roleLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        checkState()
        if (!hasPerms) askPermissions()
    }

    private val permLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        checkState()
        vm.refresh()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        skippedDefault = getSharedPreferences("natter", MODE_PRIVATE).getBoolean("skipped_default", false)
        checkState()
        handleIntent(intent)
        setContent {
            NatterTheme {
                if ((!isDefault && !skippedDefault) || !hasPerms) {
                    SetupScreen(
                        isDefault = isDefault,
                        hasPerms = hasPerms,
                        onMakeDefault = ::requestRole,
                        onPermissions = ::askPermissions,
                        onSkip = {
                            skippedDefault = true
                            getSharedPreferences("natter", MODE_PRIVATE).edit().putBoolean("skipped_default", true).apply()
                        },
                        onOpenSettings = ::openDefaultAppsSettings,
                    )
                } else {
                    HomeScreen(
                        vm = vm,
                        isDefault = isDefault,
                        dialRequest = dialRequest,
                        recentsRequest = recentsRequest,
                        onMakeDefault = ::requestRole,
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val had = hasPerms
        checkState()
        if (hasPerms && !had) vm.refresh()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(i: Intent?) {
        if (i == null) return
        if (i.getBooleanExtra(EXTRA_OPEN_RECENTS, false)) {
            recentsRequest = System.nanoTime()
            return
        }
        if (i.action == Intent.ACTION_DIAL || i.action == Intent.ACTION_VIEW) {
            val number = if (i.data?.scheme == "tel") i.data?.schemeSpecificPart ?: "" else ""
            dialRequest = DialRequest(number)
        }
    }

    private fun checkState() {
        isDefault = Dialer.isDefault(this)
        hasPerms = listOf(Manifest.permission.READ_CONTACTS, Manifest.permission.READ_CALL_LOG, Manifest.permission.CALL_PHONE)
            .all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
    }

    private fun requestRole() {
        val rm = getSystemService(RoleManager::class.java)
        if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_DIALER) && !rm.isRoleHeld(RoleManager.ROLE_DIALER)) {
            try {
                roleLauncher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_DIALER))
                return
            } catch (_: Exception) {
            }
        }
        openDefaultAppsSettings()
    }

    private fun openDefaultAppsSettings() {
        try {
            startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
        } catch (_: Exception) {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    private fun askPermissions() {
        val perms = mutableListOf(
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.WRITE_CONTACTS,
            Manifest.permission.READ_CALL_LOG,
            Manifest.permission.WRITE_CALL_LOG,
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_PHONE_STATE,
        )
        if (Build.VERSION.SDK_INT >= 33) perms.add(Manifest.permission.POST_NOTIFICATIONS)
        permLauncher.launch(perms.toTypedArray())
    }
}
