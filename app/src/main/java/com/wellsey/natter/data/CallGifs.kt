package com.wellsey.natter.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File

/**
 * The GIFs that play when someone rings: one default, and optionally one per contact.
 * Each is copied into Natter's own storage so it keeps working if the original is moved or deleted.
 */
object CallGifs {
    private const val MAX_BYTES = 30L * 1024 * 1024
    const val DEFAULT = "default"

    /** Goes up whenever a GIF is added or removed, so screens can refresh. */
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version

    private fun dir(ctx: Context) = File(ctx.filesDir, "call_gifs").apply { mkdirs() }

    /** Contacts are keyed by their lookup key, which survives edits and syncs. */
    private fun safe(key: String) = key.replace(Regex("[^A-Za-z0-9._-]"), "_").take(120)

    fun file(ctx: Context, key: String): File? = File(dir(ctx), safe(key) + ".gif").takeIf { it.exists() && it.length() > 0 }

    /** The GIF for this caller: theirs if they have one, otherwise the default. */
    fun forCaller(ctx: Context, lookupKey: String?): File? =
        lookupKey?.let { file(ctx, it) } ?: file(ctx, DEFAULT)

    /** Copies a picked GIF in. Returns an error message, or null if it worked. */
    suspend fun save(ctx: Context, key: String, uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val target = File(dir(ctx), safe(key) + ".gif")
            val tmp = File(dir(ctx), safe(key) + ".tmp")
            var size = 0L
            ctx.contentResolver.openInputStream(uri)?.use { input ->
                tmp.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        size += n
                        if (size > MAX_BYTES) throw IllegalStateException("too big")
                        out.write(buf, 0, n)
                    }
                }
            } ?: return@withContext "Couldn't open that file"
            tmp.renameTo(target)
            _version.value++
            null
        } catch (e: IllegalStateException) {
            File(dir(ctx), safe(key) + ".tmp").delete()
            "That GIF is over 30 MB. Try a smaller one."
        } catch (e: Exception) {
            "Couldn't save that GIF"
        }
    }

    /** Downloads a GIF (e.g. from GIPHY) straight in. Returns an error message, or null if it worked. */
    suspend fun saveFromUrl(ctx: Context, key: String, url: String): String? = try {
        Giphy.download(url, File(dir(ctx), safe(key) + ".gif"), MAX_BYTES)
        _version.value++
        null
    } catch (e: Exception) {
        e.message ?: "Couldn't download that GIF"
    }

    fun remove(ctx: Context, key: String) {
        File(dir(ctx), safe(key) + ".gif").delete()
        _version.value++
    }
}
