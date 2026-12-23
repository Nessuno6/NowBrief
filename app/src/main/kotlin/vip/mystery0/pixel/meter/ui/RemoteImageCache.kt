package com.kakao.taxi.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Lightweight in-memory bitmap & Spotify oEmbed thumbnail cache for News favicons,
 * article thumbnails, and Spotify track/playlist cover artwork (zero extra dependencies).
 */
object RemoteImageCache {
    private val cache = object : LruCache<String, Bitmap>(64) {}
    private val oEmbedThumbCache = mutableMapOf<String, String>()

    fun get(url: String): Bitmap? = cache.get(url)

    suspend fun loadBitmap(url: String): Bitmap? {
        cache.get(url)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 6000
                    readTimeout = 6000
                    setRequestProperty("User-Agent", "NowBrief/3.6")
                    instanceFollowRedirects = true
                }
                if (conn.responseCode in 200..299) {
                    conn.inputStream.use { stream ->
                        BitmapFactory.decodeStream(stream)?.also { bmp -> cache.put(url, bmp) }
                    }
                } else null
            }.getOrNull()
        }
    }

    suspend fun resolveSpotifyOEmbedThumbnail(spotifyUrlOrUri: String): String? {
        val webUrl = toSpotifyWebUrl(spotifyUrlOrUri) ?: return null
        synchronized(oEmbedThumbCache) {
            oEmbedThumbCache[webUrl]?.let { return it }
        }
        return withContext(Dispatchers.IO) {
            runCatching {
                val enc = URLEncoder.encode(webUrl, "UTF-8")
                val conn = (URL("https://open.spotify.com/oembed?url=$enc").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5000
                    readTimeout = 5000
                    setRequestProperty("User-Agent", "NowBrief/3.6")
                }
                if (conn.responseCode in 200..299) {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val thumb = JSONObject(body).optString("thumbnail_url", "").trim()
                    if (thumb.isNotBlank()) {
                        synchronized(oEmbedThumbCache) { oEmbedThumbCache[webUrl] = thumb }
                        thumb
                    } else null
                } else null
            }.getOrNull()
        }
    }

    fun isSpotifyLink(raw: String): Boolean {
        val lower = raw.trim().lowercase()
        return lower.startsWith("spotify:") || lower.contains("open.spotify.com/")
    }

    fun toSpotifyNativeUri(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.startsWith("spotify:", ignoreCase = true)) return trimmed
        val match = Regex("""open\.spotify\.com/(?:intl-[a-z]{2}/)?(track|album|playlist|episode|show|artist)/([A-Za-z0-9]+)""")
            .find(trimmed) ?: return null
        return "spotify:${match.groupValues[1]}:${match.groupValues[2]}"
    }

    fun toSpotifyWebUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.startsWith("http", ignoreCase = true) && trimmed.contains("open.spotify.com/")) {
            return trimmed.substringBefore("?")
        }
        val match = Regex("""^spotify:(track|album|playlist|episode|show|artist):([A-Za-z0-9]+)""", RegexOption.IGNORE_CASE)
            .find(trimmed) ?: return null
        return "https://open.spotify.com/${match.groupValues[1].lowercase()}/${match.groupValues[2]}"
    }
}

@Composable
fun rememberRemoteBitmap(url: String?): Bitmap? {
    val clean = url?.trim().orEmpty()
    var bitmap by remember(clean) { mutableStateOf(if (clean.isNotBlank()) RemoteImageCache.get(clean) else null) }
    LaunchedEffect(clean) {
        if (clean.isNotBlank() && bitmap == null) {
            bitmap = RemoteImageCache.loadBitmap(clean)
        }
    }
    return bitmap
}
