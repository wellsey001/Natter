package com.wellsey.natter.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class GiphyGif(val id: String, val title: String, val preview: String, val full: String, val width: Int, val height: Int)

/** GIPHY search, using your own free API key (developers.giphy.com → Create an App → API). */
object Giphy {
    class NoKey : Exception("Add your GIPHY key first")

    suspend fun search(key: String, query: String, offset: Int = 0): List<GiphyGif> {
        if (key.isBlank()) throw NoKey()
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        val path = if (query.isBlank()) "trending?" else "search?q=$q&"
        return fetch("https://api.giphy.com/v1/gifs/${path}api_key=$key&limit=30&offset=$offset&rating=pg-13&bundle=messaging_non_clips")
    }

    private suspend fun fetch(url: String): List<GiphyGif> = withContext(Dispatchers.IO) {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 15_000
        try {
            val code = c.responseCode
            if (code == 401 || code == 403) throw IllegalStateException("GIPHY didn't accept that key. Check it in Settings.")
            if (code == 429) throw IllegalStateException("GIPHY's free key has hit its limit for now. Try again in a little while.")
            if (code !in 200..299) throw IllegalStateException("GIPHY replied $code")
            val o = JSONObject(c.inputStream.bufferedReader().readText())
            val a = o.optJSONArray("data") ?: return@withContext emptyList()
            (0 until a.length()).mapNotNull { i ->
                val g = a.getJSONObject(i)
                val img = g.optJSONObject("images") ?: return@mapNotNull null
                val small = img.optJSONObject("fixed_width_small") ?: img.optJSONObject("fixed_width")
                // A good-sized version for full screen, without being huge.
                val big = listOf("downsized_large", "downsized_medium", "original").firstNotNullOfOrNull { k ->
                    img.optJSONObject(k)?.optString("url")?.takeIf { it.isNotBlank() }
                } ?: return@mapNotNull null
                val prev = small?.optString("webp")?.takeIf { it.isNotBlank() } ?: small?.optString("url") ?: return@mapNotNull null
                GiphyGif(
                    g.optString("id"), g.optString("title"), prev, big,
                    small?.optString("width")?.toIntOrNull() ?: 100, small?.optString("height")?.toIntOrNull() ?: 100,
                )
            }
        } finally {
            c.disconnect()
        }
    }

    /** Downloads [url] to [target], stopping at [maxBytes]. */
    suspend fun download(url: String, target: File, maxBytes: Long = 30L * 1024 * 1024) = withContext(Dispatchers.IO) {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 30_000
        try {
            if (c.responseCode !in 200..299) throw IllegalStateException("Couldn't download that GIF")
            target.parentFile?.mkdirs()
            val tmp = File(target.path + ".part")
            var size = 0L
            c.inputStream.use { input ->
                tmp.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        size += n
                        if (size > maxBytes) throw IllegalStateException("That GIF is too big")
                        out.write(buf, 0, n)
                    }
                }
            }
            tmp.renameTo(target)
        } finally {
            c.disconnect()
        }
    }
}
