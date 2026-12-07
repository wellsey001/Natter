package com.wellsey.natter.data

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.Base64
import androidx.core.content.FileProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.ByteArrayOutputStream
import java.io.File

/** Your own contact card ("My card"), with a big poster photo. Kept on the phone only. */
data class MyCard(
    val name: String = "",
    val phone: String = "",
    val email: String = "",
    val tagline: String = "",
    val photo: String? = null,
    val nameStyle: Int = 0,
    val nameColour: Int = 0,
)

object MyCardStore {
    private var prefs: SharedPreferences? = null
    private val _card = MutableStateFlow(MyCard())
    val card: StateFlow<MyCard> = _card

    fun init(ctx: Context) {
        if (prefs != null) return
        val p = ctx.getSharedPreferences("my_card", Context.MODE_PRIVATE)
        prefs = p
        _card.value = MyCard(
            name = p.getString("name", "") ?: "",
            phone = p.getString("phone", "") ?: "",
            email = p.getString("email", "") ?: "",
            tagline = p.getString("tagline", "") ?: "",
            photo = p.getString("photo", null),
            nameStyle = p.getInt("name_style", 0),
            nameColour = p.getInt("name_colour", 0),
        )
    }

    fun save(c: MyCard) {
        _card.value = c
        prefs?.edit()
            ?.putString("name", c.name.trim())
            ?.putString("phone", c.phone.trim())
            ?.putString("email", c.email.trim())
            ?.putString("tagline", c.tagline.trim())
            ?.putString("photo", c.photo)
            ?.putInt("name_style", c.nameStyle)
            ?.putInt("name_colour", c.nameColour)
            ?.apply()
    }

    private fun photoFile(ctx: Context) = File(ctx.filesDir, "my_card_photo.jpg")

    /** Copies a picked photo into Natter (upright and at most 1600px), and uses it on the card. Runs off the main thread. */
    fun setPhoto(ctx: Context, uri: Uri): Boolean = try {
        val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { decoder, info, _ ->
            val w = info.size.width
            val h = info.size.height
            val scale = minOf(1f, 1600f / maxOf(w, h))
            decoder.setTargetSize((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1))
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        photoFile(ctx).outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        // The query changes every time, so the new photo replaces any cached copy of the old one.
        save(_card.value.copy(photo = Uri.fromFile(photoFile(ctx)).toString() + "?v=" + System.currentTimeMillis()))
        true
    } catch (e: Exception) {
        false
    }

    fun removePhoto(ctx: Context) {
        photoFile(ctx).delete()
        save(_card.value.copy(photo = null))
    }

    private fun esc(s: String) = s.replace("\\", "\\\\").replace(",", "\\,").replace(";", "\\;").replace("\n", "\\n")

    /** vCard 3.0 text. Phone cameras offer to save it as a contact when it's in a QR code. */
    fun vcard(c: MyCard, photoJpeg: ByteArray? = null): String {
        val name = c.name.trim()
        val last = name.substringAfterLast(' ', "")
        val first = if (last.isEmpty()) name else name.substringBeforeLast(' ')
        val lines = mutableListOf("BEGIN:VCARD", "VERSION:3.0", "N:${esc(last)};${esc(first)};;;", "FN:${esc(name)}")
        if (c.phone.isNotBlank()) lines += "TEL;TYPE=CELL:${c.phone.trim()}"
        if (c.email.isNotBlank()) lines += "EMAIL:${c.email.trim()}"
        if (c.tagline.isNotBlank()) lines += "NOTE:${esc(c.tagline.trim())}"
        if (photoJpeg != null) {
            val b64 = Base64.encodeToString(photoJpeg, Base64.NO_WRAP)
            // Long lines are folded: a line break followed by a space.
            lines += ("PHOTO;ENCODING=b;TYPE=JPEG:$b64").chunked(74).joinToString("\r\n ")
        }
        lines += "END:VCARD"
        return lines.joinToString("\r\n") + "\r\n"
    }

    private fun smallPhoto(ctx: Context): ByteArray? {
        val f = photoFile(ctx)
        if (!f.exists()) return null
        return try {
            val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
            val b = BitmapFactory.decodeFile(f.path, opts) ?: return null
            val scale = minOf(1f, 400f / maxOf(b.width, b.height))
            val small = Bitmap.createScaledBitmap(b, (b.width * scale).toInt().coerceAtLeast(1), (b.height * scale).toInt().coerceAtLeast(1), true)
            ByteArrayOutputStream().also { small.compress(Bitmap.CompressFormat.JPEG, 80, it) }.toByteArray()
        } catch (e: Exception) {
            null
        }
    }

    /** A share sheet with your card as a .vcf contact file (photo included). Runs off the main thread. */
    fun shareIntent(ctx: Context): Intent {
        val c = _card.value
        val dir = File(ctx.cacheDir, "shared").apply { mkdirs() }
        val safe = c.name.trim().ifBlank { "My card" }.replace(Regex("[^\\p{L}\\p{N} ._-]"), "")
        val file = File(dir, "$safe.vcf")
        file.writeText(vcard(c, smallPhoto(ctx)))
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/x-vcard")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return Intent.createChooser(send, "Share my card").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
