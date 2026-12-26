package com.kakao.taxi.media

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.util.Log
import androidx.browser.customtabs.CustomTabsIntent
import com.kakao.taxi.data.model.MediaAccountsState
import com.kakao.taxi.data.model.MusicRecommendation
import com.kakao.taxi.data.model.SystemIntelligenceSnapshot
import com.kakao.taxi.data.model.YouTubeChannelRef
import com.kakao.taxi.data.model.YouTubePick
import com.kakao.taxi.data.repository.DataStoreRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * Manages real OAuth 2.0 PKCE sign-in and personalized recommendations for
 * **Spotify** and **YouTube**, plus instant zero-login taste/channel fallbacks.
 *
 * - Spotify OAuth PKCE redirect URI: `nowbrief://callback/spotify`
 * - YouTube (Google Android OAuth) PKCE redirect URI: `com.kakao.taxi:/oauth2redirect`
 */
class MediaAccountsManager(
    private val context: Context,
    private val dataStore: DataStoreRepository,
) {
    private val prefs by lazy {
        context.getSharedPreferences(PREFS_OAUTH, Context.MODE_PRIVATE)
    }

    private val _lastAuthMessage = MutableStateFlow<String?>(null)
    val lastAuthMessage: StateFlow<String?> = _lastAuthMessage.asStateFlow()

    fun clearAuthMessage() {
        _lastAuthMessage.value = null
    }

    // ── OAuth PKCE Launchers ─────────────────────────────────────────

    fun startSpotifyLogin(activityContext: Context, clientId: String): Result<Unit> {
        val cleanId = clientId.trim()
        if (cleanId.isBlank()) {
            return Result.failure(IllegalArgumentException("Enter your Spotify Client ID first"))
        }
        val verifier = generateCodeVerifier()
        val challenge = generateCodeChallenge(verifier)
        val state = generateRandomState()

        prefs.edit()
            .putString(KEY_PENDING_PROVIDER, PROVIDER_SPOTIFY)
            .putString(KEY_PENDING_VERIFIER, verifier)
            .putString(KEY_PENDING_STATE, state)
            .putString(KEY_PENDING_CLIENT_ID, cleanId)
            .apply()

        val uri = Uri.parse(SPOTIFY_AUTH_URL).buildUpon()
            .appendQueryParameter("client_id", cleanId)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("redirect_uri", SPOTIFY_REDIRECT_URI)
            .appendQueryParameter("scope", SPOTIFY_SCOPES)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("state", state)
            .appendQueryParameter("show_dialog", "true")
            .build()

        return launchBrowserAuth(activityContext, uri)
    }

    fun startYouTubeLogin(activityContext: Context, clientId: String): Result<Unit> {
        val cleanId = clientId.trim()
        if (cleanId.isBlank()) {
            return Result.failure(IllegalArgumentException("Enter your Google Android OAuth Client ID first"))
        }
        val verifier = generateCodeVerifier()
        val challenge = generateCodeChallenge(verifier)
        val state = generateRandomState()

        prefs.edit()
            .putString(KEY_PENDING_PROVIDER, PROVIDER_YOUTUBE)
            .putString(KEY_PENDING_VERIFIER, verifier)
            .putString(KEY_PENDING_STATE, state)
            .putString(KEY_PENDING_CLIENT_ID, cleanId)
            .apply()

        val uri = Uri.parse(GOOGLE_AUTH_URL).buildUpon()
            .appendQueryParameter("client_id", cleanId)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("redirect_uri", YOUTUBE_REDIRECT_URI)
            .appendQueryParameter("scope", YOUTUBE_SCOPES)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("access_type", "offline")
            .appendQueryParameter("prompt", "consent")
            .appendQueryParameter("state", state)
            .build()

        return launchBrowserAuth(activityContext, uri)
    }

    private fun launchBrowserAuth(activityContext: Context, uri: Uri): Result<Unit> = runCatching {
        CustomTabsIntent.Builder()
            .setShowTitle(true)
            .build()
            .launchUrl(activityContext, uri)
    }

    // ── OAuth Callback Handler ───────────────────────────────────────

    suspend fun handleOAuthRedirect(callbackUri: Uri): Result<String> = withContext(Dispatchers.IO) {
        val error = callbackUri.getQueryParameter("error")
        if (!error.isNullOrBlank()) {
            val desc = callbackUri.getQueryParameter("error_description").orEmpty()
            val msg = "Sign-in cancelled: $error${if (desc.isNotBlank()) " ($desc)" else ""}"
            _lastAuthMessage.value = msg
            return@withContext Result.failure(IllegalStateException(msg))
        }

        val code = callbackUri.getQueryParameter("code")
        val returnedState = callbackUri.getQueryParameter("state")
        val expectedState = prefs.getString(KEY_PENDING_STATE, null)
        val verifier = prefs.getString(KEY_PENDING_VERIFIER, null)
        val clientId = prefs.getString(KEY_PENDING_CLIENT_ID, null)
        val provider = when {
            callbackUri.scheme.equals("nowbrief", ignoreCase = true) -> PROVIDER_SPOTIFY
            callbackUri.scheme.equals(context.packageName, ignoreCase = true) -> PROVIDER_YOUTUBE
            else -> prefs.getString(KEY_PENDING_PROVIDER, null)
        }

        if (code.isNullOrBlank() || verifier.isNullOrBlank() || clientId.isNullOrBlank() || provider.isNullOrBlank()) {
            val msg = "Incomplete OAuth callback — please retry sign-in"
            _lastAuthMessage.value = msg
            return@withContext Result.failure(IllegalStateException(msg))
        }
        if (!expectedState.isNullOrBlank() && returnedState != expectedState) {
            val msg = "OAuth state mismatch — sign-in aborted"
            _lastAuthMessage.value = msg
            return@withContext Result.failure(SecurityException(msg))
        }

        prefs.edit().clear().apply()

        val result = when (provider) {
            PROVIDER_SPOTIFY -> exchangeSpotifyCode(clientId, code, verifier)
            PROVIDER_YOUTUBE -> exchangeYouTubeCode(clientId, code, verifier)
            else -> Result.failure(IllegalStateException("Unknown OAuth provider"))
        }
        result.onSuccess { _lastAuthMessage.value = it }
            .onFailure { _lastAuthMessage.value = it.message ?: "Sign-in failed" }
        result
    }

    private suspend fun exchangeSpotifyCode(
        clientId: String,
        code: String,
        verifier: String,
    ): Result<String> = runCatching {
        val body = formEncode(
            mapOf(
                "grant_type" to "authorization_code",
                "code" to code,
                "redirect_uri" to SPOTIFY_REDIRECT_URI,
                "client_id" to clientId,
                "code_verifier" to verifier,
            )
        )
        val json = JSONObject(httpPostForm(SPOTIFY_TOKEN_URL, body))
        val access = json.getString("access_token")
        val refresh = json.optString("refresh_token", "")
        val expiresIn = json.optLong("expires_in", 3600L)
        val expiresAt = System.currentTimeMillis() + (expiresIn - 60L).coerceAtLeast(60L) * 1000L

        val displayName = runCatching {
            val me = JSONObject(httpGetAuth("https://api.spotify.com/v1/me", access))
            me.optString("display_name", "").ifBlank { me.optString("id", "") }
        }.getOrDefault("")

        dataStore.setSpotifyClientId(clientId)
        dataStore.saveSpotifyTokens(access, refresh.ifBlank { null }, expiresAt, displayName)
        if (displayName.isNotBlank()) "Connected to Spotify as $displayName"
        else "Connected to Spotify"
    }

    private suspend fun exchangeYouTubeCode(
        clientId: String,
        code: String,
        verifier: String,
    ): Result<String> = runCatching {
        val body = formEncode(
            mapOf(
                "grant_type" to "authorization_code",
                "code" to code,
                "redirect_uri" to YOUTUBE_REDIRECT_URI,
                "client_id" to clientId,
                "code_verifier" to verifier,
            )
        )
        val json = JSONObject(httpPostForm(GOOGLE_TOKEN_URL, body))
        val access = json.getString("access_token")
        val refresh = json.optString("refresh_token", "")
        val expiresIn = json.optLong("expires_in", 3600L)
        val expiresAt = System.currentTimeMillis() + (expiresIn - 60L).coerceAtLeast(60L) * 1000L

        dataStore.setYouTubeClientId(clientId)
        dataStore.saveYouTubeTokens(access, refresh.ifBlank { null }, expiresAt)

        val (channelTitle, subsCount) = syncYouTubeSubscriptionsWithToken(access)
        if (!channelTitle.isNullOrBlank()) {
            dataStore.saveYouTubeTokens(access, null, expiresAt, channelTitle)
        }
        "Connected to YouTube${if (!channelTitle.isNullOrBlank()) " ($channelTitle)" else ""} · synced $subsCount subscriptions"
    }

    // ── Token Refresh Helpers ────────────────────────────────────────

    private suspend fun getValidSpotifyToken(state: MediaAccountsState): String? {
        val sp = state.spotify
        if (!sp.isSignedIn) return null
        if (sp.accessToken.isNotBlank() && System.currentTimeMillis() < sp.expiresAtMs) {
            return sp.accessToken
        }
        if (sp.refreshToken.isBlank() || sp.clientId.isBlank()) return sp.accessToken.takeIf { it.isNotBlank() }

        return runCatching {
            val body = formEncode(
                mapOf(
                    "grant_type" to "refresh_token",
                    "refresh_token" to sp.refreshToken,
                    "client_id" to sp.clientId,
                )
            )
            val json = JSONObject(httpPostForm(SPOTIFY_TOKEN_URL, body))
            val access = json.getString("access_token")
            val newRefresh = json.optString("refresh_token", "").ifBlank { sp.refreshToken }
            val expiresIn = json.optLong("expires_in", 3600L)
            val expiresAt = System.currentTimeMillis() + (expiresIn - 60L).coerceAtLeast(60L) * 1000L
            dataStore.saveSpotifyTokens(access, newRefresh, expiresAt)
            access
        }.onFailure { Log.w(TAG, "Spotify token refresh failed: ${it.message}") }.getOrNull()
    }

    private suspend fun getValidYouTubeToken(state: MediaAccountsState): String? {
        val yt = state.youtube
        if (!yt.isSignedIn) return null
        if (yt.accessToken.isNotBlank() && System.currentTimeMillis() < yt.expiresAtMs) {
            return yt.accessToken
        }
        if (yt.refreshToken.isBlank() || yt.clientId.isBlank()) return yt.accessToken.takeIf { it.isNotBlank() }

        return runCatching {
            val body = formEncode(
                mapOf(
                    "grant_type" to "refresh_token",
                    "refresh_token" to yt.refreshToken,
                    "client_id" to yt.clientId,
                )
            )
            val json = JSONObject(httpPostForm(GOOGLE_TOKEN_URL, body))
            val access = json.getString("access_token")
            val expiresIn = json.optLong("expires_in", 3600L)
            val expiresAt = System.currentTimeMillis() + (expiresIn - 60L).coerceAtLeast(60L) * 1000L
            dataStore.saveYouTubeTokens(access, null, expiresAt)
            access
        }.onFailure { Log.w(TAG, "YouTube token refresh failed: ${it.message}") }.getOrNull()
    }

    // ── Personalized Spotify Picks ───────────────────────────────────

    suspend fun fetchPersonalizedSpotifyPick(
        hour: Int,
        siSnap: SystemIntelligenceSnapshot = SystemIntelligenceSnapshot(),
    ): MusicRecommendation? = withContext(Dispatchers.IO) {
        val state = runCatching { dataStore.mediaAccounts.first() }.getOrDefault(MediaAccountsState())
        val moodLabel = moodForHour(hour)
        val slotSeed = Calendar.getInstance().get(Calendar.DAY_OF_YEAR) * 6 + (hour / 4)

        // 1. Primary: real Spotify OAuth account (Top Tracks + Recently Played)
        val token = getValidSpotifyToken(state)
        if (!token.isNullOrBlank()) {
            val tracks = mutableListOf<MusicRecommendation>()

            runCatching {
                val topJson = JSONObject(httpGetAuth("https://api.spotify.com/v1/me/top/tracks?time_range=short_term&limit=15", token))
                val items = topJson.optJSONArray("items")
                if (items != null) {
                    for (i in 0 until items.length()) {
                        parseSpotifyTrackObject(items.optJSONObject(i), moodLabel, "From your Spotify top tracks")
                            ?.let { tracks.add(it) }
                    }
                }
            }.onFailure { Log.w(TAG, "Spotify top tracks failed: ${it.message}") }

            runCatching {
                val recentJson = JSONObject(httpGetAuth("https://api.spotify.com/v1/me/player/recently-played?limit=15", token))
                val items = recentJson.optJSONArray("items")
                if (items != null) {
                    for (i in 0 until items.length()) {
                        val trackObj = items.optJSONObject(i)?.optJSONObject("track")
                        parseSpotifyTrackObject(trackObj, moodLabel, "Recently played on your Spotify")
                            ?.let { tracks.add(it) }
                    }
                }
            }.onFailure { Log.w(TAG, "Spotify recently played failed: ${it.message}") }

            val distinct = tracks.distinctBy { "${it.title.lowercase()}|${it.artist.lowercase()}" }
            if (distinct.isNotEmpty()) {
                return@withContext distinct[slotSeed % distinct.size]
            }
        }

        // 2. Secondary (zero-login): user-added Spotify playlists via oEmbed
        val playlists = state.spotify.favoritePlaylists
        if (playlists.isNotEmpty() && (state.spotify.favoriteArtists.isEmpty() || slotSeed % 2 == 0)) {
            val url = playlists[slotSeed % playlists.size]
            val fromPlaylist = runCatching { fetchSpotifyOEmbedCard(url, moodLabel) }.getOrNull()
            if (fromPlaylist != null) return@withContext fromPlaylist
        }

        // 3. Tertiary (zero-login): user-added favorite artists or recent Spotify notifications
        val artists = state.spotify.favoriteArtists.ifEmpty {
            extractSpotifyHintsFromNotifications(siSnap)
        }
        if (artists.isNotEmpty()) {
            val artist = artists[slotSeed % artists.size]
            val fromArtist = runCatching { fetchTrackForArtist(artist, moodLabel, slotSeed) }.getOrNull()
            if (fromArtist != null) return@withContext fromArtist
        }

        null
    }

    private fun parseSpotifyTrackObject(
        obj: JSONObject?,
        mood: String,
        reason: String,
    ): MusicRecommendation? {
        if (obj == null) return null
        val id = obj.optString("id", "").trim()
        val title = obj.optString("name", "").trim()
        if (title.isBlank()) return null
        val artistsArr = obj.optJSONArray("artists")
        val artist = buildString {
            if (artistsArr != null) {
                for (i in 0 until minOf(2, artistsArr.length())) {
                    val n = artistsArr.optJSONObject(i)?.optString("name", "").orEmpty()
                    if (n.isNotBlank()) {
                        if (isNotEmpty()) append(", ")
                        append(n)
                    }
                }
            }
        }.ifBlank { "Spotify" }
        val images = obj.optJSONObject("album")?.optJSONArray("images")
        val thumb = images?.optJSONObject(0)?.optString("url", "")?.takeIf { it.startsWith("http") }
        val uri = obj.optString("uri", "").ifBlank { if (id.isNotBlank()) "spotify:track:$id" else "" }
        val web = obj.optJSONObject("external_urls")?.optString("spotify", "")
            ?.ifBlank { if (id.isNotBlank()) "https://open.spotify.com/track/$id" else "" }
            .orEmpty()

        return MusicRecommendation(
            title = title,
            artist = artist,
            mood = mood,
            thumbnailUrl = thumb,
            reason = reason,
            spotifyUri = uri,
            spotifyWebUrl = web,
            isPersonalized = true,
            sourceLabel = "Your Spotify",
        )
    }

    private fun fetchSpotifyOEmbedCard(rawUrl: String, mood: String): MusicRecommendation? {
        val cleanUrl = rawUrl.trim()
        if (!cleanUrl.contains("spotify.com", ignoreCase = true)) return null
        val enc = URLEncoder.encode(cleanUrl, "UTF-8")
        val json = JSONObject(httpGetPlain("https://open.spotify.com/oembed?url=$enc"))
        val title = json.optString("title", "").trim().ifBlank { return null }
        val thumb = json.optString("thumbnail_url", "").takeIf { it.startsWith("http") }
        val spotifyUri = Regex("""open\.spotify\.com/(track|playlist|album|episode|artist)/([A-Za-z0-9]+)""")
            .find(cleanUrl)
            ?.let { "spotify:${it.groupValues[1]}:${it.groupValues[2]}" }
            .orEmpty()
        return MusicRecommendation(
            title = title,
            artist = "Your saved Spotify playlist",
            mood = mood,
            thumbnailUrl = thumb,
            reason = "From your saved Spotify picks",
            spotifyUri = spotifyUri,
            spotifyWebUrl = cleanUrl,
            isPersonalized = true,
            sourceLabel = "Your playlist",
        )
    }

    private fun fetchTrackForArtist(artist: String, mood: String, seed: Int): MusicRecommendation? {
        val enc = URLEncoder.encode(artist, "UTF-8")
        val json = JSONObject(httpGetPlain("https://itunes.apple.com/search?term=$enc&entity=song&limit=10"))
        val results = json.optJSONArray("results") ?: return null
        if (results.length() == 0) return null
        val chosen = results.optJSONObject(seed % results.length()) ?: return null
        val trackName = chosen.optString("trackName", "").trim().ifBlank { return null }
        val artistName = chosen.optString("artistName", artist).trim()
        val artwork = chosen.optString("artworkUrl100", "")
            .replace("100x100bb", "600x600bb")
            .takeIf { it.startsWith("http") }
        val searchEnc = URLEncoder.encode("$trackName $artistName", "UTF-8")
        return MusicRecommendation(
            title = trackName,
            artist = artistName,
            mood = mood,
            thumbnailUrl = artwork,
            reason = "Based on your favorite artists",
            spotifyUri = "spotify:search:$searchEnc",
            spotifyWebUrl = "https://open.spotify.com/search/$searchEnc",
            isPersonalized = true,
            sourceLabel = "Your artists",
        )
    }

    private fun extractSpotifyHintsFromNotifications(siSnap: SystemIntelligenceSnapshot): List<String> {
        return siSnap.recentNotifications
            .filter {
                val hay = "${it.subtitle} ${it.tags} ${it.bodyText}".lowercase()
                hay.contains("spotify")
            }
            .mapNotNull { it.subtitle.split("·", "•", "-").firstOrNull()?.trim() }
            .filter { it.length in 2..36 && !it.equals("spotify", ignoreCase = true) }
            .distinct()
            .take(5)
    }

    // ── Personalized YouTube Subscriptions & Channel Videos ──────────

    suspend fun syncYouTubeSubscriptions(): Result<Int> = withContext(Dispatchers.IO) {
        val state = dataStore.mediaAccounts.first()
        val token = getValidYouTubeToken(state)
            ?: return@withContext Result.failure(IllegalStateException("YouTube is not signed in"))
        runCatching {
            val (channelTitle, count) = syncYouTubeSubscriptionsWithToken(token)
            if (!channelTitle.isNullOrBlank()) {
                dataStore.saveYouTubeTokens(token, null, state.youtube.expiresAtMs, channelTitle)
            }
            count
        }
    }

    private suspend fun syncYouTubeSubscriptionsWithToken(accessToken: String): Pair<String?, Int> {
        val myTitle = runCatching {
            val ch = JSONObject(httpGetAuth("https://www.googleapis.com/youtube/v3/channels?part=snippet&mine=true", accessToken))
            ch.optJSONArray("items")?.optJSONObject(0)?.optJSONObject("snippet")?.optString("title", "")
                ?.takeIf { it.isNotBlank() }
        }.getOrNull()

        val subJson = JSONObject(
            httpGetAuth(
                "https://www.googleapis.com/youtube/v3/subscriptions?part=snippet&mine=true&maxResults=25&order=relevance",
                accessToken,
            )
        )
        val items = subJson.optJSONArray("items")
        val channels = mutableListOf<YouTubeChannelRef>()
        if (items != null) {
            for (i in 0 until items.length()) {
                val snippet = items.optJSONObject(i)?.optJSONObject("snippet") ?: continue
                val id = snippet.optJSONObject("resourceId")?.optString("channelId", "").orEmpty().trim()
                val title = snippet.optString("title", "").trim()
                if (id.isNotBlank()) {
                    channels.add(YouTubeChannelRef(channelId = id, title = title.ifBlank { id }, fromOAuth = true))
                }
            }
        }
        dataStore.mergeYouTubeChannels(channels, replaceOAuth = true)
        return myTitle to channels.size
    }

    /**
     * Resolves a YouTube `@handle`, channel URL, or `UC...` ID into a real [YouTubeChannelRef]
     * without requiring any Google API key or login, then stores it in DataStore.
     */
    suspend fun resolveAndAddYouTubeChannel(rawInput: String): Result<YouTubeChannelRef> = withContext(Dispatchers.IO) {
        val clean = rawInput.trim()
        if (clean.isBlank()) return@withContext Result.failure(IllegalArgumentException("Enter a YouTube @handle or channel URL"))

        runCatching {
            val directId = Regex("""(UC[A-Za-z0-9_-]{20,})""").find(clean)?.groupValues?.get(1)
            val resolved = if (directId != null) {
                val title = fetchChannelTitleFromFeed(directId) ?: clean
                YouTubeChannelRef(channelId = directId, title = title, handle = "", fromOAuth = false)
            } else {
                val handle = when {
                    clean.contains("youtube.com/@", ignoreCase = true) ->
                        "@" + clean.substringAfter("@").substringBefore("/").substringBefore("?")
                    clean.startsWith("@") -> clean.substringBefore("/").substringBefore(" ")
                    else -> "@" + clean.replace(" ", "")
                }
                val pageUrl = "https://www.youtube.com/$handle"
                val html = httpGetPlain(
                    url = pageUrl,
                    headers = mapOf(
                        "User-Agent" to "Mozilla/5.0 (Linux; Android 16) AppleWebKit/537.36 Chrome/131.0 Mobile Safari/537.36",
                        "Cookie" to "CONSENT=YES+cb.20210328-17-p0.en+FX+667",
                        "Accept-Language" to "en-US,en;q=0.9",
                    ),
                )
                val channelId = Regex(""""externalId"\s*:\s*"(UC[A-Za-z0-9_-]{20,})"""").find(html)?.groupValues?.get(1)
                    ?: Regex("""channel_id=(UC[A-Za-z0-9_-]{20,})""").find(html)?.groupValues?.get(1)
                    ?: Regex(""""browseId"\s*:\s*"(UC[A-Za-z0-9_-]{20,})"""").find(html)?.groupValues?.get(1)
                    ?: throw IllegalStateException("Could not find channel for $handle")
                val feedTitle = fetchChannelTitleFromFeed(channelId)
                    ?: Regex("""<title>(.*?)\s*-\s*YouTube</title>""", RegexOption.IGNORE_CASE).find(html)?.groupValues?.get(1)?.trim()
                    ?: handle
                YouTubeChannelRef(channelId = channelId, title = decodeXmlEntities(feedTitle), handle = handle, fromOAuth = false)
            }
            dataStore.mergeYouTubeChannels(listOf(resolved), replaceOAuth = false)
            resolved
        }
    }

    /**
     * Fetches the freshest real videos from the user's OAuth-synced subscriptions and/or
     * manually followed YouTube channels using official zero-quota YouTube Atom RSS feeds.
     */
    suspend fun fetchPersonalizedYouTubePicks(maxResults: Int = 3): List<YouTubePick> = withContext(Dispatchers.IO) {
        val state = runCatching { dataStore.mediaAccounts.first() }.getOrDefault(MediaAccountsState())
        val channels = state.youtube.channels
        if (channels.isEmpty()) return@withContext emptyList()

        // Sample up to 10 channels in parallel so refreshes stay fast (<2s)
        val dayOffset = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
        val sampled = if (channels.size <= 10) channels else {
            val rotated = channels.indices.map { i -> channels[(i + dayOffset) % channels.size] }
            rotated.take(10)
        }

        val entries = withTimeoutOrNull(6_000L) {
            coroutineScope {
                sampled.map { ch ->
                    async { fetchLatestVideosFromChannelFeed(ch) }
                }.awaitAll().flatten()
            }
        }.orEmpty()

        // Sort newest-first and pick at most 1 video per channel so the card stays varied
        entries
            .sortedByDescending { it.publishedMs }
            .distinctBy { it.pick.channel.lowercase() }
            .take(maxResults)
            .map { it.pick }
    }

    private data class TimestampedYouTubePick(val pick: YouTubePick, val publishedMs: Long)

    private fun fetchLatestVideosFromChannelFeed(channel: YouTubeChannelRef): List<TimestampedYouTubePick> {
        return runCatching {
            val xml = httpGetPlain("https://www.youtube.com/feeds/videos.xml?channel_id=${channel.channelId}")
            val entryRegex = Regex("""<entry>(.*?)</entry>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
            val results = mutableListOf<TimestampedYouTubePick>()
            for (m in entryRegex.findAll(xml)) {
                val block = m.groupValues[1]
                val videoId = extractXmlTag(block, "yt:videoId").ifBlank { continue }
                val title = decodeXmlEntities(extractXmlTag(block, "title")).ifBlank { continue }
                val author = decodeXmlEntities(extractXmlTag(block, "name")).ifBlank { channel.title }
                val publishedRaw = extractXmlTag(block, "published")
                val publishedMs = parseIso8601(publishedRaw)
                val thumb = Regex("""<media:thumbnail[^>]*url=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                    .find(block)?.groupValues?.get(1)
                    ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
                results.add(
                    TimestampedYouTubePick(
                        pick = YouTubePick(
                            title = title,
                            channel = author,
                            query = "$title $author",
                            videoId = videoId,
                            videoUrl = "https://www.youtube.com/watch?v=$videoId",
                            thumbnailUrl = thumb,
                            publishedAt = formatRelativeTime(publishedMs),
                            isPersonalized = true,
                        ),
                        publishedMs = publishedMs,
                    )
                )
                if (results.size >= 2) break
            }
            results
        }.onFailure { Log.w(TAG, "YouTube feed failed for ${channel.channelId}: ${it.message}") }.getOrDefault(emptyList())
    }

    private fun fetchChannelTitleFromFeed(channelId: String): String? = runCatching {
        val xml = httpGetPlain("https://www.youtube.com/feeds/videos.xml?channel_id=$channelId")
        val head = xml.substringBefore("<entry>")
        extractXmlTag(head, "title").takeIf { it.isNotBlank() }?.let(::decodeXmlEntities)
    }.getOrNull()

    // ── Live APK Signing SHA-1 (for 1-tap Google Cloud Android OAuth setup) ──

    fun getAppSigningSha1(): String = runCatching {
        val pm = context.packageManager
        val certBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            val sigs = info.signingInfo?.apkContentsSigners ?: info.signingInfo?.signingCertificateHistory
            sigs?.firstOrNull()?.toByteArray()
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures?.firstOrNull()?.toByteArray()
        } ?: return@runCatching "Unavailable"
        val digest = MessageDigest.getInstance("SHA-1").digest(certBytes)
        digest.joinToString(":") { "%02X".format(it) }
    }.getOrDefault("Unavailable")

    // ── Crypto, HTTP & XML helpers ───────────────────────────────────

    private fun generateCodeVerifier(): String {
        val bytes = ByteArray(48)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    private fun generateCodeChallenge(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    private fun generateRandomState(): String {
        val bytes = ByteArray(18)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    private fun formEncode(params: Map<String, String>): String =
        params.entries.joinToString("&") { (k, v) ->
            "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
        }

    private fun httpPostForm(url: String, formBody: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            setRequestProperty("Accept", "application/json")
        }
        OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(formBody) }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (code !in 200..299) {
            val detail = runCatching { JSONObject(text).optString("error_description", text.take(120)) }.getOrDefault(text.take(120))
            throw IllegalStateException("HTTP $code: $detail")
        }
        return text
    }

    private fun httpGetAuth(url: String, bearerToken: String): String =
        httpGetPlain(url, mapOf("Authorization" to "Bearer $bearerToken", "Accept" to "application/json"))

    private fun httpGetPlain(url: String, headers: Map<String, String> = emptyMap()): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 7000
            readTimeout = 7000
            setRequestProperty("User-Agent", "NowBrief/3.15")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        val code = conn.responseCode
        if (code !in 200..299) throw IllegalStateException("HTTP $code")
        return conn.inputStream.bufferedReader().use { it.readText() }
    }

    private fun extractXmlTag(block: String, tagName: String): String {
        val pattern = Regex("""<$tagName[^>]*>(?:<!\[CDATA\[)?(.*?)(?:]]>)?</$tagName>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        return pattern.find(block)?.groupValues?.get(1)?.trim().orEmpty()
    }

    private fun decodeXmlEntities(raw: String): String = raw
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
        .replace("&nbsp;", " ")
        .trim()

    private fun parseIso8601(raw: String): Long {
        if (raw.isBlank()) return 0L
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ssZ",
        )
        for (p in patterns) {
            val parsed = runCatching {
                SimpleDateFormat(p, Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.parse(raw)?.time
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return 0L
    }

    private fun formatRelativeTime(timestampMs: Long): String {
        if (timestampMs <= 0L) return ""
        val diffMin = ((System.currentTimeMillis() - timestampMs) / 60_000L).coerceAtLeast(0L)
        return when {
            diffMin < 60L -> "${diffMin.coerceAtLeast(1L)}m ago"
            diffMin < 24L * 60L -> "${diffMin / 60L}h ago"
            diffMin < 7L * 24L * 60L -> "${diffMin / (24L * 60L)}d ago"
            else -> "${diffMin / (7L * 24L * 60L)}w ago"
        }
    }

    private fun moodForHour(hour: Int): String = when {
        hour < 6 -> "Late night"
        hour < 12 -> "Morning"
        hour < 17 -> "Afternoon"
        hour < 21 -> "Evening"
        else -> "Night"
    }

    companion object {
        private const val TAG = "MediaAccountsManager"
        private const val PREFS_OAUTH = "nowbrief_oauth_pending"
        private const val KEY_PENDING_PROVIDER = "provider"
        private const val KEY_PENDING_VERIFIER = "verifier"
        private const val KEY_PENDING_STATE = "state"
        private const val KEY_PENDING_CLIENT_ID = "client_id"

        private const val PROVIDER_SPOTIFY = "spotify"
        private const val PROVIDER_YOUTUBE = "youtube"

        const val SPOTIFY_REDIRECT_URI = "nowbrief://callback/spotify"
        const val SPOTIFY_AUTH_URL = "https://accounts.spotify.com/authorize"
        const val SPOTIFY_TOKEN_URL = "https://accounts.spotify.com/api/token"
        const val SPOTIFY_SCOPES = "user-top-read user-read-recently-played playlist-read-private"

        const val YOUTUBE_REDIRECT_URI = "com.kakao.taxi:/oauth2redirect"
        const val GOOGLE_AUTH_URL = "https://accounts.google.com/o/oauth2/v2/auth"
        const val GOOGLE_TOKEN_URL = "https://oauth2.googleapis.com/token"
        const val YOUTUBE_SCOPES = "https://www.googleapis.com/auth/youtube.readonly"
    }
}
