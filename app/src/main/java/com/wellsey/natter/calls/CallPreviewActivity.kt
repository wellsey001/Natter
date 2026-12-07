package com.wellsey.natter.calls

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.wellsey.natter.ui.theme.NatterTheme

/** A pretend incoming call, so you can see your GIF and the call screen without anyone ringing. */
class CallPreviewActivity : ComponentActivity() {
    companion object {
        fun start(ctx: Context, name: String, number: String = "", lookupKey: String? = null, photoUri: String? = null) {
            ctx.startActivity(
                Intent(ctx, CallPreviewActivity::class.java)
                    .putExtra("name", name).putExtra("number", number)
                    .putExtra("lookup", lookupKey).putExtra("photo", photoUri)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val i = intent
        setContent {
            NatterTheme {
                CallPreview(
                    name = i.getStringExtra("name") ?: "Test caller",
                    number = i.getStringExtra("number") ?: "",
                    lookupKey = i.getStringExtra("lookup"),
                    photoUri = i.getStringExtra("photo"),
                    onClose = { finish() },
                )
            }
        }
    }
}
