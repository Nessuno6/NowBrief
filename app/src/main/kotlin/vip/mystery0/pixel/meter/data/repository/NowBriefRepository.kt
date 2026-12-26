package com.kakao.taxi.data.repository

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.util.Log
import androidx.core.content.ContextCompat
import com.kakao.taxi.ai.AiCoreBriefEngine
import com.kakao.taxi.ai.AiCoreStatus
import com.kakao.taxi.data.model.*
import com.kakao.taxi.media.MediaAccountsManager
import com.kakao.taxi.si.SystemIntelligenceClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.*
import kotlin.coroutines.resume

class NowBriefRepository(
    private val context: Context,
    private val dataStore: DataStoreRepository,
    private val aiCoreEngine: AiCoreBriefEngine,
    private val siClient: SystemIntelligenceClient,
    private val telemetryCollector: BriefTelemetryCollector,
    private val healthAggregator: HealthAggregator,
    private val mediaAccounts: MediaAccountsManager,
) {
    companion object {
        private const val TAG = "NowBriefRepository"

        // ── Keyless RSS feeds — zero API keys, zero quota, unlimited ─────────
        private val RSS_GLOBAL = listOf(
            "World"         to "https://feeds.bbci.co.uk/news/world/rss.xml",
            "World"         to "https://feeds.npr.org/1004/rss.xml",
            "Technology"    to "https://feeds.bbci.co.uk/news/technology/rss.xml",
            "Technology"    to "https://techcrunch.com/feed/",
            "Business"      to "https://feeds.bbci.co.uk/news/business/rss.xml",
            "Science"       to "https://feeds.bbci.co.uk/news/science_and_environment/rss.xml",
            "Health"        to "https://feeds.bbci.co.uk/news/health/rss.xml",
            "Entertainment" to "https://feeds.bbci.co.uk/news/entertainment_and_arts/rss.xml",
            "Sports"        to "https://feeds.bbci.co.uk/sport/rss.xml"
        )

        // Google News localised RSS — keyless, adapts to any country/language
        fun googleNewsRss(cc: String, lang: String) =
            "https://news.google.com/rss?hl=$lang-${cc.uppercase()}&gl=${cc.uppercase()}&ceid=${cc.uppercase()}:$lang"

        // Google News topic / custom interest RSS search — 100% keyless
        fun googleNewsSearchRss(query: String, cc: String, lang: String): String {
            val encoded = java.net.URLEncoder.encode(query.trim(), "UTF-8")
            return "https://news.google.com/rss/search?q=$encoded&hl=$lang-${cc.uppercase()}&gl=${cc.uppercase()}&ceid=${cc.uppercase()}:$lang"
        }

        // Country-specific trusted local RSS feeds (all keyless)
        private val RSS_LOCAL_BY_COUNTRY = mapOf(
            "in" to listOf(
                "General" to "https://feeds.feedburner.com/ndtvnews-top-stories",
                "General" to "https://timesofindia.indiatimes.com/rssfeedstopstories.cms",
            ),
            "us" to listOf(
                "General" to "https://rss.nytimes.com/services/xml/rss/nyt/HomePage.xml",
                "General" to "https://feeds.npr.org/1001/rss.xml",
            ),
            "gb" to listOf(
                "General" to "https://feeds.bbci.co.uk/news/uk/rss.xml",
                "General" to "https://www.theguardian.com/uk/rss",
            ),
            "it" to listOf(
                "General" to "https://www.ansa.it/sito/ansait_rss.xml",
                "General" to "https://www.repubblica.it/rss/homepage/rss2.0.xml",
            ),
            "au" to listOf("General" to "https://www.abc.net.au/news/feed/51120/rss.xml"),
            "ca" to listOf("General" to "https://www.cbc.ca/cmlink/rss-topstories"),
            "de" to listOf("General" to "https://www.spiegel.de/schlagzeilen/tops/index.rss"),
            "fr" to listOf("General" to "https://www.lemonde.fr/rss/une.xml"),
            "es" to listOf("General" to "https://feeds.elpais.com/mrss-s/pages/ep/site/elpais.com/portada"),
            "sg" to listOf("General" to "https://www.straitstimes.com/news/singapore/rss.xml"),
            "pk" to listOf("General" to "https://www.dawn.com/feeds/home"),
            "ng" to listOf("General" to "https://guardian.ng/feed/"),
            "za" to listOf("General" to "https://www.news24.com/rss"),
            "jp" to listOf("General" to "https://www3.nhk.or.jp/rss/news/cat0.xml"),
            "kr" to listOf("General" to "https://koreajoongangdaily.joins.com/section/rss/all.xml"),
            "br" to listOf("General" to "https://g1.globo.com/rss/g1/"),
        )

        private val COUNTRY_LANGUAGE_MAP = mapOf(
            "kr" to "ko", "jp" to "ja", "cn" to "zh",
            "de" to "de", "fr" to "fr", "es" to "es",
            "pt" to "pt", "it" to "it", "ru" to "ru",
            "ar" to "ar", "sa" to "ar", "eg" to "ar",
            "tr" to "tr", "nl" to "nl", "pl" to "pl",
            "se" to "sv", "no" to "no", "dk" to "da",
            "th" to "th", "vn" to "vi", "id" to "id",
            "bd" to "bn", "pk" to "ur", "np" to "ne"
        )

        fun languageForCountry(countryCode: String): String =
            COUNTRY_LANGUAGE_MAP[countryCode] ?: "en"

        private val COUNTRY_CODE_MAP = mapOf(
            "india" to "in", "united states" to "us", "us" to "us", "usa" to "us",
            "united kingdom" to "gb", "uk" to "gb", "australia" to "au",
            "canada" to "ca", "germany" to "de", "france" to "fr", "japan" to "jp",
            "china" to "cn", "brazil" to "br", "russia" to "ru", "italy" to "it",
            "spain" to "es", "mexico" to "mx", "south korea" to "kr", "korea" to "kr", "indonesia" to "id",
            "netherlands" to "nl", "sweden" to "se", "norway" to "no", "denmark" to "dk",
            "singapore" to "sg", "pakistan" to "pk", "bangladesh" to "bd",
            "sri lanka" to "lk", "nepal" to "np", "thailand" to "th",
            "malaysia" to "my", "philippines" to "ph", "vietnam" to "vn",
            "south africa" to "za", "nigeria" to "ng", "kenya" to "ke",
            "egypt" to "eg", "turkey" to "tr", "saudi arabia" to "sa",
            "uae" to "ae", "united arab emirates" to "ae", "israel" to "il",
            "argentina" to "ar", "colombia" to "co", "chile" to "cl"
        )

        fun countryCodeForName(countryName: String): String =
            COUNTRY_CODE_MAP[countryName.lowercase().trim()]
                ?: Locale.getDefault().country.lowercase().takeIf { it.isNotBlank() }
                ?: "us"

        internal fun extractJsonSlice(raw: String): String? {
            val s = raw.indexOf('{')
            val e = raw.lastIndexOf('}')
            if (s < 0 || e <= s) return null
            return raw.substring(s, e + 1)
        }

        internal fun extractJsonObject(raw: String): JSONObject? {
            val slice = extractJsonSlice(raw) ?: return null
            return runCatching { JSONObject(slice) }.getOrNull()
        }
    }

    private val _briefState = MutableStateFlow(BriefState(isLoading = false))
    val briefState: StateFlow<BriefState> = _briefState.asStateFlow()

    val aiCoreStatus: StateFlow<AiCoreStatus> = aiCoreEngine.status

    private var cachedLocation: Triple<Double, Double, String>? = null
    private var cachedCountryCode: String =
        Locale.getDefault().country.lowercase().takeIf { it.isNotBlank() } ?: "us"

    private var quoteIndex = (0..99).random()
    private val quotePool = listOf(
        "The best way to predict the future is to create it. — Abraham Lincoln",
        "It always seems impossible until it's done. — Nelson Mandela",
        "Do what you can, with what you have, where you are. — Theodore Roosevelt",
        "In the middle of difficulty lies opportunity. — Albert Einstein",
        "The journey of a thousand miles begins with one step. — Lao Tzu",
        "Whether you think you can or you think you can't, you're right. — Henry Ford",
        "The only way to do great work is to love what you do. — Steve Jobs",
        "Simplicity is the ultimate sophistication. — Leonardo da Vinci",
        "Stay hungry, stay foolish. — Steve Jobs",
        "Be yourself; everyone else is already taken. — Oscar Wilde",
        "Live as if you were to die tomorrow. Learn as if you were to live forever. — Mahatma Gandhi",
        "The secret of getting ahead is getting started. — Mark Twain",
        "It does not matter how slowly you go as long as you do not stop. — Confucius",
        "Everything you've ever wanted is on the other side of fear. — George Addair",
        "Happiness is not something ready made. It comes from your own actions. — Dalai Lama",
        "Not how long, but how well you have lived is the main thing. — Seneca",
        "Knowing yourself is the beginning of all wisdom. — Aristotle",
        "We are what we repeatedly do. Excellence is not an act, but a habit. — Aristotle",
        "Yesterday is history, tomorrow is a mystery, today is a gift. — Eleanor Roosevelt",
        "Fall seven times, stand up eight. — Japanese Proverb",
        "You are never too old to set another goal or to dream a new dream. — C.S. Lewis",
        "Energy and persistence conquer all things. — Benjamin Franklin",
        "Creativity is intelligence having fun. — Albert Einstein",
        "Courage is not the absence of fear, but the triumph over it. — Nelson Mandela",
        "Very little is needed to make a happy life; it is all within yourself. — Marcus Aurelius",
        "You have power over your mind — not outside events. — Marcus Aurelius",
        "The future depends on what you do today. — Mahatma Gandhi",
        "Any sufficiently advanced technology is indistinguishable from magic. — Arthur C. Clarke",
        "Less is more. — Ludwig Mies van der Rohe",
        "Act as if what you do makes a difference. It does. — William James",
    ).shuffled().toMutableList()

    fun getNextQuote(): String = quotePool[quoteIndex++ % quotePool.size]

    fun clearLocationCache() {
        cachedLocation = null
    }

    fun close() {
        aiCoreEngine.close()
    }

    fun unloadAiModel(reason: String = "ui_background") {
        aiCoreEngine.unloadAsync(reason)
    }

    suspend fun refreshAiCoreStatus(): AiCoreStatus {
        val status = aiCoreEngine.inspectStatus()
        _briefState.value = _briefState.value.copy(aiCoreStatus = status)
        return status
    }

    suspend fun downloadAiCoreModel(): Result<Unit> {
        val res = aiCoreEngine.downloadModelIfNeeded()
        _briefState.value = _briefState.value.copy(aiCoreStatus = aiCoreEngine.status.value)
        if (res.isSuccess) {
            refreshAll()
        }
        return res
    }

    suspend fun refreshSystemIntelligenceOnly(): SystemIntelligenceSnapshot {
        val snap = siClient.fetchBriefSnapshot()
        _briefState.value = _briefState.value.copy(siSnapshot = snap)
        return snap
    }

    /** Fast news-only refresh used immediately after the user edits News interests. */
    suspend fun refreshNewsOnly(): List<NewsArticle> {
        val news = withTimeoutOrNull(12_000L) { fetchNews() } ?: _briefState.value.news
        val current = _briefState.value
        val topTitles = news.take(2).joinToString(" · ") { it.title }
        val updatedSummary = if (topTitles.isNotBlank()) {
            current.summary.copy(newsSummary = topTitles)
        } else current.summary
        val updated = current.copy(
            news = news,
            summary = updatedSummary,
            lastUpdated = if (current.lastUpdated == 0L) System.currentTimeMillis() else current.lastUpdated,
        )
        _briefState.value = updated
        return news
    }

    /** Fast media-only refresh used right after connecting/updating Spotify or YouTube. */
    suspend fun refreshMediaOnly() {
        val current = _briefState.value
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val spotifyPick = withTimeoutOrNull(6_000L) {
            mediaAccounts.fetchPersonalizedSpotifyPick(hour, current.siSnapshot)
        }
        val youtubePicks = withTimeoutOrNull(7_000L) {
            mediaAccounts.fetchPersonalizedYouTubePicks(maxResults = 3)
        }.orEmpty()

        val updatedMusic = spotifyPick ?: current.summary.music
        val updatedTelemetry = if (youtubePicks.isNotEmpty()) {
            current.telemetry.copy(youtubePicks = youtubePicks)
        } else {
            current.telemetry
        }
        _briefState.value = current.copy(
            summary = current.summary.copy(music = updatedMusic),
            telemetry = updatedTelemetry,
            lastUpdated = if (current.lastUpdated == 0L) System.currentTimeMillis() else current.lastUpdated,
        )
    }

    fun getContextualGreeting(): String {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val greetings = when {
            hour < 5  -> listOf("Still up? Rest well 🌙", "Burning the midnight oil 🌙", "Late night, take care 🌙")
            hour < 12 -> listOf("Good morning", "Rise and shine ☀️", "Morning! Let's make it great", "Good morning! Ready for today?")
            hour < 17 -> listOf("Good afternoon", "Hope your day's going well", "Afternoon! Keep the momentum 🌤️")
            hour < 21 -> listOf("Good evening", "Evening! Time to unwind 🌅", "Good evening! How was your day?")
            else      -> listOf("Time to relax 🌙", "Good night! Rest up 🌙", "Winding down for the night 🌙")
        }
        return greetings.random()
    }

    suspend fun refreshAll() {
        _briefState.value = _briefState.value.copy(isLoading = true, error = null)
        try {
            coroutineScope {
                val weatherJob = async {
                    withTimeoutOrNull(12_000L) { fetchWeather() }
                        ?: _briefState.value.weather
                }
                val siJob = async {
                    withTimeoutOrNull(8_000L) { siClient.fetchBriefSnapshot() }
                        ?: _briefState.value.siSnapshot
                }
                val aiStatusJob = async {
                    withTimeoutOrNull(6_000L) { aiCoreEngine.inspectStatus() }
                }
                val healthJob = async {
                    withTimeoutOrNull(6_000L) {
                        runCatching { healthAggregator.getBestHealthSnapshot() }.getOrNull()
                    }
                }
                val weather = weatherJob.await()
                val newsJob = async {
                    withTimeoutOrNull(12_000L) { fetchNews() } ?: _briefState.value.news
                }
                val siSnap = siJob.await()
                aiStatusJob.await()
                val healthSnap = healthJob.await()

                val telemetry = withTimeoutOrNull(6_000L) {
                    telemetryCollector.collect(siSnap, weather, triggerBesRefresh = true)
                } ?: _briefState.value.telemetry
                val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                val quickFallback = buildDeterministicFallbackSummary(weather, _briefState.value.news, siSnap, hour)

                // Stage 1 (fast): emit Weather, Events, BES batteries & Wellbeing immediately while News + Gemini Nano finish
                if (_briefState.value.lastUpdated == 0L) {
                    _briefState.value = BriefState(
                        summary = quickFallback,
                        weather = weather,
                        news = _briefState.value.news,
                        siSnapshot = siSnap,
                        telemetry = telemetry,
                        aiCoreStatus = aiCoreEngine.status.value,
                        aiEngineLabel = "Gemini Nano · AICore",
                        isLoading = true,
                        lastUpdated = System.currentTimeMillis(),
                    )
                }

                // Stage 2: finish RSS News + single On-Device AICore summary + Spotify artwork,
                // then IMMEDIATELY unload the AICore model so zero NPU/RAM stays pinned while idle.
                val news = newsJob.await()
                val (summary, engineLabel) = try {
                    generateOnDeviceBrief(weather, news, siSnap)
                } finally {
                    aiCoreEngine.unload("brief generation complete")
                }
                val timeOfDay = when {
                    hour < 12 -> "morning"
                    hour < 17 -> "afternoon"
                    else -> "evening"
                }
                val focus = buildFallbackFocus(weather, siSnap, timeOfDay)

                val newState = BriefState(
                    summary = summary.copy(focus = focus),
                    weather = weather,
                    news = news,
                    siSnapshot = siSnap,
                    telemetry = telemetry,
                    aiCoreStatus = aiCoreEngine.status.value,
                    aiEngineLabel = engineLabel,
                    isLoading = false,
                    lastUpdated = System.currentTimeMillis(),
                )
                _briefState.value = newState
                runCatching {
                    val enabledCats = dataStore.enabledBriefCategories.first()
                    com.kakao.taxi.widget.NowBriefWidgetCache.saveFromBriefState(
                        context = context,
                        state = newState,
                        enabledCategories = enabledCats,
                        health = healthSnap,
                    )
                    com.kakao.taxi.widget.NowBriefWidgetUpdater.updateAll(context)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "refreshAll error", e)
            _briefState.value = _briefState.value.copy(
                isLoading = false,
                error = e.message ?: "Failed to load data",
            )
        }
    }

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

    /**
     * Runs on-device inference with a zero-API-key fallback chain:
     * 1. Direct Android AICore (ML Kit GenAI Prompt API — Gemini Nano)
     * 2. System Intelligence local LLM bridge (`run_local_llm`, e.g. Gemini Nano or LiteRT-LM Qwen)
     */
    private suspend fun runOnDeviceInference(
        systemInstruction: String,
        prompt: String,
        siSnap: SystemIntelligenceSnapshot,
        temperature: Float = 0.25f,
        maxOutputTokens: Int = 512,
    ): Pair<String, String>? {
        // 1. Primary: Direct Android AICore (Gemini Nano)
        val direct = aiCoreEngine.generate(
            systemInstruction = systemInstruction,
            prompt = prompt,
            temperature = temperature,
            topK = 10,
            maxOutputTokens = maxOutputTokens,
        )
        if (direct.isSuccess) {
            return direct.getOrThrow() to "Gemini Nano · AICore"
        }

        // 2. Secondary: System Intelligence on-device LLM bridge (still 100% local, zero API keys)
        if (siSnap.status == SiConnectionStatus.CONNECTED && siSnap.localLlmReady) {
            val viaSi = siClient.runLocalLlm(systemInstruction, prompt)
            if (viaSi.isSuccess) {
                val (reply, modelName) = viaSi.getOrThrow()
                return reply to "System Intelligence · $modelName"
            }
        }

        Log.w(TAG, "No on-device AI engine ready: ${direct.exceptionOrNull()?.message}")
        return null
    }

    private fun buildSystemIntelligencePromptBlock(siSnap: SystemIntelligenceSnapshot): String {
        if (siSnap.status != SiConnectionStatus.CONNECTED || !siSnap.hasPersonalContext) return ""
        return buildString {
            if (siSnap.calendarEvents.isNotEmpty()) {
                appendLine("<calendar>")
                siSnap.calendarEvents.take(4).forEach { ev ->
                    val time = formatShortTimestamp(ev.timestampMs)
                    val detail = ev.subtitle.ifBlank { ev.shortDescription }.take(70)
                    appendLine("- ${if (time.isNotBlank()) "[$time] " else ""}${ev.title.take(80)}${if (detail.isNotBlank()) " ($detail)" else ""}")
                }
                appendLine("</calendar>")
            }
            if (siSnap.recentNotifications.isNotEmpty()) {
                appendLine("<notifications>")
                siSnap.recentNotifications.take(4).forEach { n ->
                    val body = n.shortDescription.ifBlank { n.subtitle }.take(70)
                    appendLine("- ${n.title.take(60)}${if (body.isNotBlank()) ": $body" else ""}")
                }
                appendLine("</notifications>")
            }
            if (siSnap.recentFiles.isNotEmpty()) {
                appendLine("<recent_files>")
                siSnap.recentFiles.take(2).forEach { f ->
                    appendLine("- ${f.title.take(60)}")
                }
                appendLine("</recent_files>")
            }
        }.trim()
    }

    private suspend fun generateDailyFocus(
        weather: WeatherData,
        siSnap: SystemIntelligenceSnapshot,
    ): DailyFocus = withContext(Dispatchers.IO) {
        try {
            val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            val timeOfDay = when {
                hour < 12 -> "morning"
                hour < 17 -> "afternoon"
                else -> "evening"
            }
            val nextEvent = siSnap.calendarEvents.firstOrNull()?.title?.take(60).orEmpty()
            val system = "Return ONLY a valid JSON object with keys goal and steps. No markdown."
            val prompt = buildString {
                appendLine("Generate one focus goal for this $timeOfDay.")
                appendLine("Rules:")
                appendLine("- goal: max 8 words.")
                appendLine("- steps: 2 short micro-actions separated by a period (max 8 words each).")
                appendLine("Example output: {\"goal\":\"Prepare for team sync and hydrate\",\"steps\":\"Review meeting notes early. Drink a glass of water\"}")
                appendLine("<context>")
                appendLine("Weather: ${weather.condition} ${weather.temperature.toInt()}C in ${weather.cityName}, UV ${weather.uvIndex}, AQI ${weather.airQualityLabel.ifBlank { "Good" }}")
                if (nextEvent.isNotBlank()) appendLine("Next event: $nextEvent")
                appendLine("</context>")
            }

            val result = runOnDeviceInference(system, prompt, siSnap, temperature = 0.35f, maxOutputTokens = 140)
            val json = result?.first?.let { extractJsonObject(it) }
            if (json != null) {
                val goal = json.optString("goal", "").trim()
                val steps = json.optString("steps", "").trim()
                if (goal.isNotBlank()) return@withContext DailyFocus(goal = goal, steps = steps)
            }
            buildFallbackFocus(weather, siSnap, timeOfDay)
        } catch (e: Exception) {
            Log.e(TAG, "generateDailyFocus error: ${e.message}")
            buildFallbackFocus(weather, siSnap, "day")
        }
    }

    private fun buildFallbackFocus(
        weather: WeatherData,
        siSnap: SystemIntelligenceSnapshot,
        timeOfDay: String,
    ): DailyFocus {
        val nextEvent = siSnap.calendarEvents.firstOrNull()
        if (nextEvent != null) {
            val time = formatShortTimestamp(nextEvent.timestampMs)
            return DailyFocus(
                goal = "Stay ready for ${nextEvent.title.take(36)}",
                steps = buildString {
                    append(if (time.isNotBlank()) "Check details before $time." else "Review event notes ahead of time.")
                    append(" Take a short break right after.")
                },
            )
        }
        return when {
            weather.rainChance >= 50 -> DailyFocus(
                goal = "Plan a smooth rainy $timeOfDay",
                steps = "Pack an umbrella before heading out. Group errands indoors.",
            )
            else -> DailyFocus(
                goal = "Finish one high-impact task this $timeOfDay",
                steps = "Pick your top priority first. Protect 30 minutes of deep focus.",
            )
        }
    }

    /** Refreshes quote and music using on-device AICore without reloading weather/news. */
    suspend fun refreshQuoteAndMusic() = withContext(Dispatchers.IO) {
        try {
            val current = _briefState.value
            val weather = current.weather
            if (weather.cityName == "Unknown" && weather.temperature == 0.0) return@withContext

            val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            val timeOfDay = when {
                hour < 12 -> "morning"
                hour < 17 -> "afternoon"
                hour < 21 -> "evening"
                else -> "night"
            }

            val system = "Return ONLY a valid JSON object. No markdown."
            val prompt = """
Pick 1 inspiring quote and 1 real song for a $timeOfDay mood.
<context>
Weather: ${weather.condition} ${weather.temperature.toInt()}C in ${weather.cityName}
</context>
JSON keys: quote, musicTitle, musicArtist, musicMoodTags (array of 2 words), musicReason (max 8 words).
""".trimIndent()

            val result = try {
                runOnDeviceInference(system, prompt, current.siSnapshot, temperature = 0.5f, maxOutputTokens = 200)
            } finally {
                aiCoreEngine.unload("quote/music refresh complete")
            }
            val data = result?.first?.let { extractJsonObject(it) }

            val moodTagsArr = data?.optJSONArray("musicMoodTags")
            val moodTags = if (moodTagsArr != null && moodTagsArr.length() >= 2) {
                listOf(moodTagsArr.getString(0), moodTagsArr.getString(1))
            } else {
                listOf("Uplifting", "Fresh")
            }

            val fallbackMusic = defaultMusicForHour(hour)
            val newSummary = current.summary.copy(
                quote = data?.optString("quote", "")?.takeIf { it.isNotBlank() } ?: getNextQuote(),
                music = MusicRecommendation(
                    title = data?.optString("musicTitle", "")?.takeIf { it.isNotBlank() }
                        ?: current.summary.music?.title ?: fallbackMusic.title,
                    artist = data?.optString("musicArtist", "")?.takeIf { it.isNotBlank() }
                        ?: current.summary.music?.artist ?: fallbackMusic.artist,
                    mood = moodTags.joinToString(" · "),
                    reason = data?.optString("musicReason", "")?.takeIf { it.isNotBlank() }
                        ?: fallbackMusic.reason,
                ),
            )
            _briefState.value = current.copy(summary = newSummary)
        } catch (e: Exception) {
            Log.e(TAG, "refreshQuoteAndMusic error", e)
        }
    }

    // ── LOCATION ────────────────────────────────────────────────────

    private suspend fun getLocation(): Triple<Double, Double, String> {
        cachedLocation?.let { return it }

        return withContext(Dispatchers.IO) {
            val fresh = tryGetFreshLocation()
            if (fresh != null) {
                val city = reverseGeocode(fresh.first, fresh.second)
                val result = Triple(fresh.first, fresh.second, city)
                cachedLocation = result
                try { dataStore.saveLocation(fresh.first, fresh.second, city) } catch (_: Exception) {}
                return@withContext result
            }

            val persisted = try { dataStore.loadLocation() } catch (_: Exception) { null }
            if (persisted != null) {
                cachedLocation = persisted
                return@withContext persisted
            }

            Triple(41.9028, 12.4964, "Your City")
        }
    }

    private suspend fun tryGetFreshLocation(): Pair<Double, Double>? {
        if (ContextCompat.checkSelfPermission(
                context, Manifest.permission.ACCESS_COARSE_LOCATION
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            Log.w(TAG, "Location permission not granted")
            return null
        }

        return withContext(Dispatchers.IO) {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

            val enabledProviders = try { lm.getProviders(true) } catch (_: Exception) { emptyList() }
            var best: android.location.Location? = null
            for (provider in enabledProviders) {
                val loc = try { lm.getLastKnownLocation(provider) } catch (_: Exception) { null } ?: continue
                if (best == null || loc.accuracy < best.accuracy) best = loc
            }
            if (best != null && (System.currentTimeMillis() - best.time) < 30 * 60 * 1000L) {
                return@withContext Pair(best.latitude, best.longitude)
            }

            val freshLoc = withTimeoutOrNull(12_000L) {
                suspendCancellableCoroutine<android.location.Location?> { cont ->
                    val handlerThread = android.os.HandlerThread("LocationFix").also { it.start() }

                    val listener = object : LocationListener {
                        override fun onLocationChanged(loc: android.location.Location) {
                            lm.removeUpdates(this)
                            handlerThread.quit()
                            if (cont.isActive) cont.resume(loc)
                        }
                        @Deprecated("Deprecated in Java")
                        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
                    }

                    cont.invokeOnCancellation {
                        try { lm.removeUpdates(listener) } catch (_: Exception) {}
                        handlerThread.quit()
                    }

                    val provider = when {
                        lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
                        lm.isProviderEnabled(LocationManager.GPS_PROVIDER)     -> LocationManager.GPS_PROVIDER
                        else -> null
                    }

                    if (provider != null) {
                        try {
                            lm.requestLocationUpdates(provider, 0L, 0f, listener, handlerThread.looper)
                        } catch (e: Exception) {
                            Log.e(TAG, "requestLocationUpdates failed: ${e.message}")
                            handlerThread.quit()
                            cont.resume(null)
                        }
                    } else {
                        handlerThread.quit()
                        cont.resume(null)
                    }
                }
            }

            val result = freshLoc ?: best
            result?.let { Pair(it.latitude, it.longitude) }
        }
    }

    private fun reverseGeocode(lat: Double, lon: Double): String {
        return try {
            val url = "https://nominatim.openstreetmap.org/reverse?lat=$lat&lon=$lon&format=json&zoom=10&accept-language=en"
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.setRequestProperty("User-Agent", "NowBriefApp/3.2 (open-source)")
            conn.setRequestProperty("Accept-Language", "en")
            val code = conn.responseCode
            val body = if (code in 200..299) conn.inputStream.bufferedReader().use { it.readText() }
            else return "Your City"
            val json = JSONObject(body)
            val addr = json.optJSONObject("address")

            val countryCode = addr?.optString("country_code", "")?.lowercase() ?: ""
            if (countryCode.isNotBlank()) {
                cachedCountryCode = countryCode
            } else {
                val country = addr?.optString("country") ?: ""
                if (country.isNotBlank()) cachedCountryCode = countryCodeForName(country)
            }

            addr?.optString("city")?.takeIf { it.isNotBlank() }
                ?: addr?.optString("town")?.takeIf { it.isNotBlank() }
                ?: addr?.optString("municipality")?.takeIf { it.isNotBlank() }
                ?: addr?.optString("village")?.takeIf { it.isNotBlank() }
                ?: addr?.optString("suburb")?.takeIf { it.isNotBlank() }
                ?: addr?.optString("district")?.takeIf { it.isNotBlank() }
                ?: addr?.optString("county")?.takeIf { it.isNotBlank() }
                ?: addr?.optString("state")?.takeIf { it.isNotBlank() }
                ?: json.optString("display_name").split(",").firstOrNull()?.trim()
                ?: "Your City"
        } catch (e: Exception) {
            Log.e(TAG, "reverseGeocode error", e)
            "Your City"
        }
    }

    // ── WEATHER (100% keyless Open-Meteo) ────────────────────────────

    private suspend fun fetchWeather(): WeatherData = withContext(Dispatchers.IO) {
        try {
            val (lat, lon, city) = getLocation()
            val url = "https://api.open-meteo.com/v1/forecast?" +
                "latitude=$lat&longitude=$lon" +
                "&current=temperature_2m,relative_humidity_2m,apparent_temperature," +
                "weather_code,wind_speed_10m,precipitation_probability,uv_index,visibility" +
                "&hourly=temperature_2m,weather_code" +
                "&daily=sunrise,sunset,temperature_2m_max,temperature_2m_min,weather_code" +
                "&timezone=auto&past_days=1&forecast_days=2"
            val json = JSONObject(httpGet(url))
            val current = json.getJSONObject("current")
            val daily = json.getJSONObject("daily")
            val weatherCode = current.getInt("weather_code")
            val (condition, icon) = wmoToCondition(weatherCode)

            // Parse next 6 hourly forecast slots for the Samsung Now Brief hourly strip
            val hourlySlots = mutableListOf<HourlyWeatherSlot>()
            val hourlyObj = json.optJSONObject("hourly")
            val hTimes = hourlyObj?.optJSONArray("time")
            val hTemps = hourlyObj?.optJSONArray("temperature_2m")
            val hCodes = hourlyObj?.optJSONArray("weather_code")
            if (hTimes != null && hTemps != null && hCodes != null) {
                val nowPrefix = SimpleDateFormat("yyyy-MM-dd'T'HH", Locale.US).format(Date())
                var startIdx = 0
                for (i in 0 until hTimes.length()) {
                    if (hTimes.optString(i, "").startsWith(nowPrefix)) {
                        startIdx = i
                        break
                    }
                }
                for (offset in 0 until 6) {
                    val idx = startIdx + offset
                    if (idx >= hTimes.length()) break
                    val rawT = hTimes.optString(idx, "")
                    val hhmm = rawT.substringAfter('T', "").take(5)
                    if (hhmm.isNotBlank()) {
                        hourlySlots.add(
                            HourlyWeatherSlot(
                                hourLabel = hhmm,
                                tempC = hTemps.optDouble(idx, current.getDouble("temperature_2m")).toInt(),
                                condition = wmoToCondition(hCodes.optInt(idx, weatherCode)).first,
                            )
                        )
                    }
                }
            }

            // With past_days=1 & forecast_days=2: index 0 = yesterday, index 1 = today, index 2 = tomorrow
            val maxArr = daily.optJSONArray("temperature_2m_max")
            val minArr = daily.optJSONArray("temperature_2m_min")
            val codeArr = daily.optJSONArray("weather_code")
            val sunriseArr = daily.optJSONArray("sunrise")
            val sunsetArr = daily.optJSONArray("sunset")
            val todayIdx = if ((maxArr?.length() ?: 0) >= 2) 1 else 0
            val tomorrowIdx = todayIdx + 1

            val todayHigh = maxArr?.optDouble(todayIdx, current.getDouble("temperature_2m")) ?: current.getDouble("temperature_2m")
            val todayLow = minArr?.optDouble(todayIdx, current.getDouble("temperature_2m") - 4.0) ?: (current.getDouble("temperature_2m") - 4.0)
            val yesterdayHigh = if (todayIdx == 1 && maxArr != null && !maxArr.isNull(0)) maxArr.optDouble(0) else null
            val tomorrowHigh = if (maxArr != null && maxArr.length() > tomorrowIdx && !maxArr.isNull(tomorrowIdx)) maxArr.optDouble(tomorrowIdx) else null
            val tomorrowLow = if (minArr != null && minArr.length() > tomorrowIdx && !minArr.isNull(tomorrowIdx)) minArr.optDouble(tomorrowIdx) else null
            val tomorrowCond = if (codeArr != null && codeArr.length() > tomorrowIdx && !codeArr.isNull(tomorrowIdx)) {
                wmoToCondition(codeArr.optInt(tomorrowIdx, 0)).first
            } else ""

            var aqiValue = 0
            var aqiLabel = ""
            var aqiEmoji = "🟢"
            try {
                val aqiUrl = "https://air-quality-api.open-meteo.com/v1/air-quality?" +
                    "latitude=$lat&longitude=$lon&current=european_aqi"
                val aqiJson = JSONObject(httpGet(aqiUrl))
                aqiValue = aqiJson.optJSONObject("current")?.optInt("european_aqi", 0) ?: 0
                val (label, emoji) = when {
                    aqiValue <= 20  -> "Good"      to "🟢"
                    aqiValue <= 40  -> "Fair"      to "🟡"
                    aqiValue <= 60  -> "Moderate"  to "🟠"
                    aqiValue <= 80  -> "Poor"      to "🔴"
                    aqiValue <= 100 -> "Very Poor" to "🟣"
                    else            -> "Hazardous" to "⚫"
                }
                aqiLabel = label
                aqiEmoji = emoji
            } catch (e: Exception) {
                Log.w(TAG, "AQI fetch failed (non-critical): ${e.message}")
            }

            WeatherData(
                condition = condition,
                weatherCode = weatherCode,
                temperature = current.getDouble("temperature_2m"),
                feelsLike = current.getDouble("apparent_temperature"),
                highTemp = todayHigh,
                lowTemp = todayLow,
                yesterdayHighTemp = yesterdayHigh,
                tomorrowCondition = tomorrowCond,
                tomorrowHighTemp = tomorrowHigh,
                tomorrowLowTemp = tomorrowLow,
                humidity = current.getInt("relative_humidity_2m"),
                windSpeed = current.getDouble("wind_speed_10m"),
                cityName = city,
                icon = icon,
                uvIndex = current.optInt("uv_index", 0),
                visibility = current.optDouble("visibility", 10000.0) / 1000,
                rainChance = current.optInt("precipitation_probability", 0),
                sunrise = formatTime(sunriseArr?.optString(todayIdx, "6:00 AM") ?: "6:00 AM"),
                sunset = formatTime(sunsetArr?.optString(todayIdx, "6:00 PM") ?: "6:00 PM"),
                airQualityIndex = aqiValue,
                airQualityLabel = aqiLabel,
                airQualityEmoji = aqiEmoji,
                hourlyForecast = hourlySlots,
            )
        } catch (e: Exception) {
            Log.e(TAG, "fetchWeather error", e)
            WeatherData(condition = "Clear", temperature = 16.0, highTemp = 19.0, lowTemp = 9.0, cityName = "Your City", icon = "☀️")
        }
    }

    // ── NEWS (100% keyless RSS — zero API keys) ──────────────────────

    private data class RssItem(
        val title: String,
        val description: String,
        val link: String,
        val pubDate: String,
        val source: String,
        val sourceDomain: String,
        val category: String,
        val imageUrl: String?,
    )

    private fun fetchRss(
        url: String,
        defaultCategory: String,
        sourceName: String,
        forceCategory: Boolean = false,
    ): List<RssItem> {
        return try {
            val xml = httpGetSafe(url, mapOf("User-Agent" to "NowBriefApp/3.6 RSS reader"))
            parseRssXml(xml, defaultCategory, sourceName, forceCategory)
        } catch (e: Exception) {
            Log.w(TAG, "RSS fetch failed $url: ${e.message}")
            emptyList()
        }
    }

    private fun parseRssXml(
        xml: String,
        defaultCategory: String,
        sourceName: String,
        forceCategory: Boolean = false,
    ): List<RssItem> {
        val items = mutableListOf<RssItem>()
        val itemPattern = Regex("""<(?:item|entry)[^>]*>(.*?)</(?:item|entry)>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        fun tag(block: String, name: String): String {
            val pattern = Regex("""<$name[^>]*>(?:<!\[CDATA\[)?(.*?)(?:]]>)?</$name>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
            return pattern.find(block)?.groupValues?.get(1)?.trim()
                ?.replace("&nbsp;", " ")?.replace("&#160;", " ")
                ?.replace("&amp;", "&")?.replace("&lt;", "<")?.replace("&gt;", ">")
                ?.replace("&quot;", "\"")?.replace("&#39;", "'")?.replace("&apos;", "'")
                ?.replace("&#8217;", "’")?.replace("&#8216;", "‘")
                ?.replace("&#8220;", "“")?.replace("&#8221;", "”")
                ?.replace("&#8211;", "–")?.replace("&#8212;", "—")
                ?.replace(Regex("<[^>]+>"), " ")
                ?.replace(Regex("\\s+"), " ")
                ?.trim() ?: ""
        }
        fun attrOrTag(block: String, tagName: String, attr: String): String {
            val attrVal = Regex("""<$tagName[^>]*$attr=["']([^"']+)["']""", RegexOption.IGNORE_CASE).find(block)?.groupValues?.get(1) ?: ""
            return attrVal.ifBlank { tag(block, tagName) }
        }
        fun extractImageUrl(block: String): String? {
            val patterns = listOf(
                Regex("""<media:thumbnail[^>]*url=["']([^"']+)["']""", RegexOption.IGNORE_CASE),
                Regex("""<media:content[^>]*url=["']([^"']+)["']""", RegexOption.IGNORE_CASE),
                Regex("""<enclosure[^>]*url=["']([^"']+\.(?:jpg|jpeg|png|webp)[^"']*)["']""", RegexOption.IGNORE_CASE),
            )
            for (p in patterns) {
                val found = p.find(block)?.groupValues?.get(1)?.replace("&amp;", "&")?.trim()
                if (!found.isNullOrBlank() && found.startsWith("http")) return found
            }
            return null
        }

        for (match in itemPattern.findAll(xml)) {
            val block = match.groupValues[1]
            val title = tag(block, "title").take(200).ifBlank { continue }
            val link = attrOrTag(block, "link", "href").ifBlank { tag(block, "guid") }
            val desc = tag(block, "description").ifBlank { tag(block, "summary") }.ifBlank { tag(block, "content") }.take(300)
            val date = tag(block, "pubDate").ifBlank { tag(block, "published") }.ifBlank { tag(block, "updated") }
            val cat = if (forceCategory) defaultCategory else tag(block, "category").ifBlank { defaultCategory }

            // Google News RSS includes <source url="https://www.bbc.co.uk">BBC News</source>
            val rssSourceTag = tag(block, "source")
            val rssSourceUrl = Regex("""<source[^>]*url=["']([^"']+)["']""", RegexOption.IGNORE_CASE).find(block)?.groupValues?.get(1).orEmpty()
            val domainHost = runCatching {
                URL(rssSourceUrl.ifBlank { link }).host.removePrefix("www.").removePrefix("feeds.").lowercase()
            }.getOrDefault("")
            val prettySource = rssSourceTag.ifBlank {
                sourceName.takeIf { it.isNotBlank() && !it.startsWith("Google News") } ?: prettyPublisherName(domainHost)
            }
            val cleanTitle = if (rssSourceTag.isNotBlank() && title.endsWith(" - $rssSourceTag")) {
                title.removeSuffix(" - $rssSourceTag").trim()
            } else title

            items.add(
                RssItem(
                    title = cleanTitle,
                    description = desc,
                    link = link,
                    pubDate = date,
                    source = prettySource.ifBlank { domainHost.ifBlank { "News" } },
                    sourceDomain = domainHost,
                    category = cat.replaceFirstChar { it.uppercaseChar() },
                    imageUrl = extractImageUrl(block),
                )
            )
            if (items.size >= 8) break
        }
        return items
    }

    private fun prettyPublisherName(domain: String): String = when {
        domain.contains("bbc.") -> "BBC News"
        domain.contains("ansa.it") -> "ANSA"
        domain.contains("repubblica.it") -> "la Repubblica"
        domain.contains("corriere.it") -> "Corriere"
        domain.contains("npr.org") -> "NPR"
        domain.contains("techcrunch.com") -> "TechCrunch"
        domain.contains("theguardian.com") -> "The Guardian"
        domain.contains("nytimes.com") -> "NY Times"
        domain.contains("spiegel.de") -> "Der Spiegel"
        domain.contains("lemonde.fr") -> "Le Monde"
        domain.contains("elpais.com") -> "El País"
        domain.contains("abc.net.au") -> "ABC News"
        domain.contains("cbc.ca") -> "CBC News"
        domain.contains("nhk.or.jp") -> "NHK World"
        else -> domain.substringBefore('.').replaceFirstChar { it.uppercaseChar() }
    }

    private fun RssItem.toArticle() = NewsArticle(
        title = title,
        description = description,
        source = source,
        url = link,
        publishedAt = formatNewsDate(pubDate),
        category = category,
        imageUrl = imageUrl,
        sourceDomain = sourceDomain,
        faviconUrl = sourceDomain.takeIf { it.isNotBlank() }?.let { "https://www.google.com/s2/favicons?sz=64&domain=$it" },
    )

    private suspend fun fetchNews(): List<NewsArticle> = withContext(Dispatchers.IO) {
        val cc = cachedCountryCode.lowercase()
        val lang = languageForCountry(cc)
        val interests = runCatching { dataStore.newsInterests.first() }
            .getOrDefault(NewsInterestsConfig())

        val activeTopics = interests.selectedTopicEnums.ifEmpty {
            if (interests.customTopics.isEmpty()) listOf(NewsInterestTopic.LOCAL_TOP, NewsInterestTopic.WORLD)
            else emptyList()
        }

        val rssArticles = coroutineScope {
            val jobs = mutableListOf<kotlinx.coroutines.Deferred<List<RssItem>>>()

            // Custom user-defined topics first (Google News keyless search RSS)
            interests.customTopics.forEach { customTopic ->
                jobs.add(
                    async {
                        fetchRss(
                            url = googleNewsSearchRss(customTopic, cc, lang),
                            defaultCategory = customTopic,
                            sourceName = "",
                            forceCategory = true,
                        )
                    }
                )
            }

            // Selected built-in interest topics
            activeTopics.forEach { topic ->
                when {
                    topic == NewsInterestTopic.LOCAL_TOP -> {
                        jobs.add(async { fetchRss(googleNewsRss(cc, lang), "General", "Google News ${cc.uppercase()}", forceCategory = true) })
                        RSS_LOCAL_BY_COUNTRY[cc]?.forEach { (cat, url) ->
                            jobs.add(async { fetchRss(url, cat, "", forceCategory = true) })
                        }
                    }
                    topic.searchQuery != null -> {
                        jobs.add(
                            async {
                                fetchRss(
                                    url = googleNewsSearchRss(topic.searchQuery, cc, lang),
                                    defaultCategory = topic.categoryName,
                                    sourceName = "",
                                    forceCategory = true,
                                )
                            }
                        )
                    }
                    else -> {
                        RSS_GLOBAL.filter { (cat, _) -> cat.equals(topic.categoryName, ignoreCase = true) }
                            .forEach { (cat, url) ->
                                jobs.add(async { fetchRss(url, cat, "", forceCategory = true) })
                            }
                    }
                }
            }

            jobs.flatMap { it.await() }
        }

        // Deduplicate & interleave across interests so custom/niche topics aren't drowned out by high-volume feeds
        val deduped = rssArticles.distinctBy { it.title.lowercase().take(55) }
        val customSet = interests.customTopics.map { it.lowercase() }.toSet()
        val buckets = deduped
            .groupBy { it.category }
            .entries
            .sortedByDescending { (cat, _) -> if (cat.lowercase() in customSet) 1 else 0 }
            .map { (_, list) -> list.sortedByDescending { parseRssDateMs(it.pubDate) } }

        val interleaved = mutableListOf<RssItem>()
        var round = 0
        while (interleaved.size < 36) {
            var addedAny = false
            for (bucket in buckets) {
                if (round < bucket.size) {
                    interleaved.add(bucket[round])
                    addedAny = true
                    if (interleaved.size >= 36) break
                }
            }
            if (!addedAny) break
            round++
        }

        val combined = interleaved.map { it.toArticle() }
        if (combined.isNotEmpty()) return@withContext combined

        val now = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())
        buildOfflineNews(Locale.getDefault().displayCountry.ifBlank { "your region" }, now)
    }

    private fun parseRssDateMs(raw: String): Long {
        if (raw.isBlank()) return 0L
        return try {
            listOf(
                "EEE, dd MMM yyyy HH:mm:ss Z",
                "EEE, dd MMM yyyy HH:mm:ss zzz",
                "yyyy-MM-dd'T'HH:mm:ss'Z'",
                "yyyy-MM-dd'T'HH:mm:ssZ",
                "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
                "yyyy-MM-dd HH:mm:ss"
            ).firstNotNullOfOrNull { fmt ->
                try { SimpleDateFormat(fmt, Locale.US).also { it.timeZone = TimeZone.getTimeZone("UTC") }.parse(raw)?.time }
                catch (_: Exception) { null }
            } ?: 0L
        } catch (_: Exception) { 0L }
    }

    private fun buildOfflineNews(country: String, time: String): List<NewsArticle> = listOf(
        NewsArticle(
            "News unavailable — tap ↻ to retry",
            "Could not reach RSS feeds. Check your internet connection and refresh.",
            "NowBrief", "", time, "System",
        ),
        NewsArticle(
            "Keyless RSS Feeds",
            "NowBrief fetches open RSS feeds for $country without any third-party API keys.",
            "NowBrief", "", time, "System",
        ),
    )

    // ── ON-DEVICE AICORE SUMMARY (Zero API keys) ─────────────────────

    private suspend fun generateOnDeviceBrief(
        weather: WeatherData,
        news: List<NewsArticle>,
        siSnap: SystemIntelligenceSnapshot,
    ): Pair<NowBriefSummary, String> = withContext(Dispatchers.IO) {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val timeOfDay = when {
            hour < 12 -> "morning"
            hour < 17 -> "afternoon"
            hour < 21 -> "evening"
            else -> "night"
        }
        val today = SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(Date())
        val newsTitles = news.take(4).mapIndexed { i, a -> "${i + 1}. ${a.title.take(100)}" }.joinToString("\n")
        val siBlock = buildSystemIntelligencePromptBlock(siSnap)

        val systemInstruction =
            "You are Samsung Now Brief. Reply using ONLY the labeled lines below. Keep each line short and calm."

        val prompt = buildString {
            appendLine("Write a concise $timeOfDay brief using the context below.")
            appendLine("Output EXACTLY these 7 lines:")
            appendLine("VIBE: <4-6 word calm poetic phrase matching weather and $timeOfDay, e.g. Clouds bring a tranquil vibe.>")
            appendLine("DAY: <1-2 calm sentences combining weather and schedule>")
            appendLine("PERSONAL: <1 short sentence about calendar events or notifications, or NONE>")
            appendLine("NEWS: <1-2 concise sentences summarizing the top 2 headlines>")
            appendLine("ADVICE: <1 short practical sentence about clothing or weather>")
            appendLine("SONG: <Song Title> - <Artist>")
            appendLine("TIP: <1 short actionable tip under 10 words>")
            appendLine()
            appendLine("<meta>Date: $today ($timeOfDay)</meta>")
            appendLine("<weather>${weather.condition}, ${weather.temperature.toInt()}C (high ${weather.highTemp.toInt()}C, low ${weather.lowTemp.toInt()}C), rain ${weather.rainChance}%, city ${weather.cityName}</weather>")
            if (siBlock.isNotBlank()) {
                appendLine("<system_intelligence>")
                appendLine(siBlock)
                appendLine("</system_intelligence>")
            }
            if (newsTitles.isNotBlank()) {
                appendLine("<headlines>")
                appendLine(newsTitles)
                appendLine("</headlines>")
            }
        }

        val inference = runOnDeviceInference(
            systemInstruction = systemInstruction,
            prompt = prompt,
            siSnap = siSnap,
            temperature = 0.3f,
            maxOutputTokens = 320,
        )

        val personalizedMusic = withTimeoutOrNull(6_000L) {
            mediaAccounts.fetchPersonalizedSpotifyPick(hour, siSnap)
        }

        val fallback = buildDeterministicFallbackSummary(weather, news, siSnap, hour)
        if (inference == null) {
            val resolvedMusic = personalizedMusic ?: fallback.music?.let { enrichMusicForSpotify(it) }
            val enrichedFallback = fallback.copy(music = resolvedMusic)
            return@withContext enrichedFallback to "On-Device Summary (AICore standby)"
        }

        val rawText = inference.first
        val json = extractJsonObject(rawText)
        fun lineValue(prefix: String): String {
            val regex = Regex("(?im)^\\s*\\**$prefix\\**\\s*[:\\-]\\s*(.+)$")
            return regex.find(rawText)?.groupValues?.get(1)?.trim()?.trim('"', '*')
                ?.takeUnless { it.equals("NONE", ignoreCase = true) }
                .orEmpty()
        }

        val vibeLine = json?.optString("vibe", "")?.trim()?.ifBlank { "" }
            ?: lineValue("VIBE")
        val dayLine = json?.optString("daySummary", "")?.trim()?.ifBlank { "" }
            ?: lineValue("DAY")
        val personalLine = json?.optString("personalSummary", "")?.trim()?.ifBlank { "" }
            ?: lineValue("PERSONAL")
        val newsLine = json?.optString("newsSummary", "")?.trim()?.ifBlank { "" }
            ?: lineValue("NEWS")
        val adviceLine = json?.optString("weatherAdvice", "")?.trim()?.ifBlank { "" }
            ?: lineValue("ADVICE")
        val songRaw = lineValue("SONG")
        val tipLine = lineValue("TIP")

        val rawMusic = if (songRaw.contains(" - ")) {
            val parts = songRaw.split(" - ", limit = 2)
            MusicRecommendation(
                title = parts[0].trim().trim('"', '\'', '“', '”', '*'),
                artist = parts[1].trim().trim('"', '\'', '“', '”', '*'),
                mood = timeOfDay.replaceFirstChar { it.uppercaseChar() },
                reason = "Curated on-device for your $timeOfDay",
            )
        } else {
            fallback.music
        }
        val music = personalizedMusic ?: rawMusic?.let { enrichMusicForSpotify(it) }

        val summary = NowBriefSummary(
            greeting = vibeLine.ifBlank { fallback.greeting },
            weatherSummary = fallback.weatherSummary,
            weatherAdvice = adviceLine.ifBlank { fallback.weatherAdvice },
            daySummary = dayLine.ifBlank { fallback.daySummary },
            newsSummary = newsLine.ifBlank { fallback.newsSummary },
            personalSummary = personalLine.ifBlank { fallback.personalSummary },
            quote = getNextQuote(),
            tips = listOfNotNull(
                tipLine.takeIf { it.isNotBlank() },
                adviceLine.takeIf { it.isNotBlank() && it != tipLine },
            ).ifEmpty { fallback.tips },
            tip = tipLine.ifBlank { fallback.tip },
            musicMood = timeOfDay,
            music = music,
        )
        summary to inference.second
    }

    private fun buildDeterministicFallbackSummary(
        weather: WeatherData,
        news: List<NewsArticle>,
        siSnap: SystemIntelligenceSnapshot,
        hour: Int,
    ): NowBriefSummary {
        val vibeFallback = when {
            weather.condition.contains("Cloud", ignoreCase = true) || weather.condition.contains("Overcast", ignoreCase = true) ->
                "Clouds bring a tranquil vibe."
            weather.condition.contains("Rain", ignoreCase = true) || weather.condition.contains("Drizzle", ignoreCase = true) ->
                "A cozy rhythm for a rainy day."
            weather.condition.contains("Clear", ignoreCase = true) && hour < 12 ->
                "Bright skies to start your morning."
            hour >= 18 ->
                "Unwind and reflect on your day."
            else ->
                "A calm start to what's ahead."
        }
        val weatherLine = "${weather.condition}. Highs ${weather.highTemp.toInt()}°C and lows ${weather.lowTemp.toInt()}°C."
        val adviceLine = when {
            weather.rainChance > 50  -> "Carry an umbrella — rain is likely today."
            weather.uvIndex >= 7     -> "Apply sunscreen before heading out."
            weather.temperature > 35 -> "Stay hydrated and avoid peak afternoon heat."
            weather.temperature < 12 -> "Layer up — it's crisp outside."
            else                     -> "Comfortable conditions today — enjoy!"
        }
        val personalLine = buildString {
            val calCount = siSnap.calendarEvents.size
            val notifCount = siSnap.recentNotifications.size
            if (calCount > 0) {
                val first = siSnap.calendarEvents.first()
                val time = formatShortTimestamp(first.timestampMs)
                append("Up next: ${first.title}")
                if (time.isNotBlank()) append(" ($time)")
                if (calCount > 1) append(" and ${calCount - 1} more upcoming.")
                else append(".")
            }
            if (notifCount > 0) {
                if (isNotEmpty()) append(" ")
                append("$notifCount recent notification${if (notifCount > 1) "s" else ""} from the last 24 hours.")
            }
        }
        val newsSummaryFallback = if (news.isNotEmpty() && news.first().category != "System") {
            "Top story: ${news[0].title}." +
                if (news.size > 1) " Also: ${news[1].title.take(80)}." else ""
        } else {
            "Open Headlines for today's top stories."
        }

        return NowBriefSummary(
            greeting = vibeFallback,
            weatherSummary = weatherLine,
            weatherAdvice = adviceLine,
            daySummary = if (personalLine.isNotBlank()) "$weatherLine $personalLine" else "$weatherLine $adviceLine",
            newsSummary = newsSummaryFallback,
            personalSummary = personalLine,
            quote = getNextQuote(),
            tips = listOf(adviceLine, "Drink a glass of water and stretch."),
            tip = adviceLine,
            musicMood = "calm",
            music = defaultMusicForHour(hour),
        )
    }

    private fun defaultMusicForHour(hour: Int): MusicRecommendation = when {
        hour < 6  -> MusicRecommendation(
            title = "Clair de Lune",
            artist = "Claude Debussy",
            mood = "Peaceful · Calm",
            reason = "Perfect for late nights",
            spotifyUri = "spotify:track:17y7m21x98n1P8dI9J2q5p",
            spotifyWebUrl = "https://open.spotify.com/track/17y7m21x98n1P8dI9J2q5p",
        )
        hour < 12 -> MusicRecommendation(
            title = "Here Comes the Sun",
            artist = "The Beatles",
            mood = "Uplifting · Morning",
            reason = "A sunny start to the day",
            spotifyUri = "spotify:track:6dGnYIeXmHdcikdzNNDMm2",
            spotifyWebUrl = "https://open.spotify.com/track/6dGnYIeXmHdcikdzNNDMm2",
        )
        hour < 17 -> MusicRecommendation(
            title = "Lovely Day",
            artist = "Bill Withers",
            mood = "Happy · Bright",
            reason = "Keep your afternoon bright",
            spotifyUri = "spotify:track:0bRXwKfigvpKZUurwqAlEh",
            spotifyWebUrl = "https://open.spotify.com/track/0bRXwKfigvpKZUurwqAlEh",
        )
        hour < 21 -> MusicRecommendation(
            title = "Golden Hour",
            artist = "JVKE",
            mood = "Warm · Evening",
            reason = "Wind down with warm vibes",
            spotifyUri = "spotify:track:5odlY52u43F5BjByhxg7wg",
            spotifyWebUrl = "https://open.spotify.com/track/5odlY52u43F5BjByhxg7wg",
        )
        else      -> MusicRecommendation(
            title = "Night Owl",
            artist = "Galimatias",
            mood = "Mellow · Night",
            reason = "Ease into a restful night",
            spotifyUri = "spotify:search:Night%20Owl%20Galimatias",
            spotifyWebUrl = "https://open.spotify.com/search/Night%20Owl%20Galimatias",
        )
    }

    /**
     * Enriches any MusicRecommendation (curated or Gemini Nano-generated) with:
     * 1. Real album artwork via keyless Spotify oEmbed (if direct Spotify URL) or keyless iTunes Search API.
     * 2. Direct Spotify URI & open.spotify.com link so tapping opens straight in Spotify.
     */
    private fun enrichMusicForSpotify(rec: MusicRecommendation): MusicRecommendation {
        val encQuery = runCatching { java.net.URLEncoder.encode("${rec.title} ${rec.artist}", "UTF-8") }.getOrDefault(rec.title)
        val uri = rec.spotifyUri.ifBlank { "spotify:search:$encQuery" }
        val webUrl = rec.spotifyWebUrl.ifBlank { "https://open.spotify.com/search/$encQuery" }

        var artwork = rec.thumbnailUrl
        if (artwork.isNullOrBlank() && webUrl.contains("/track/")) {
            artwork = runCatching {
                val enc = java.net.URLEncoder.encode(webUrl, "UTF-8")
                val json = JSONObject(httpGetSafe("https://open.spotify.com/oembed?url=$enc"))
                json.optString("thumbnail_url", "").takeIf { it.startsWith("http") }
            }.getOrNull()
        }
        if (artwork.isNullOrBlank()) {
            artwork = runCatching {
                val json = JSONObject(httpGetSafe("https://itunes.apple.com/search?term=$encQuery&entity=song&limit=1"))
                val results = json.optJSONArray("results")
                if (results != null && results.length() > 0) {
                    results.getJSONObject(0).optString("artworkUrl100", "")
                        .replace("100x100bb", "300x300bb")
                        .takeIf { it.startsWith("http") }
                } else null
            }.getOrNull()
        }
        return rec.copy(
            thumbnailUrl = artwork,
            spotifyUri = uri,
            spotifyWebUrl = webUrl,
        )
    }

    // ── HTTP & FORMAT HELPERS ────────────────────────────────────────

    private fun httpGet(urlStr: String, headers: Map<String, String> = emptyMap()): String {
        val conn = URL(urlStr).openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        conn.connectTimeout = 10000
        conn.readTimeout = 10000
        headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
        return conn.inputStream.bufferedReader().use { it.readText() }
    }

    private fun httpGetSafe(urlStr: String, headers: Map<String, String> = emptyMap()): String {
        val conn = URL(urlStr).openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        conn.connectTimeout = 12000
        conn.readTimeout = 12000
        headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
        val code = conn.responseCode
        return if (code in 200..299) {
            conn.inputStream.bufferedReader().use { it.readText() }
        } else {
            val err = conn.errorStream?.bufferedReader()?.use { it.readText() } ?: "{}"
            throw Exception("HTTP $code: $err")
        }
    }

    private fun wmoToCondition(code: Int): Pair<String, String> = when (code) {
        0        -> "Clear Sky"     to "☀️"
        1, 2     -> "Partly Cloudy" to "⛅"
        3        -> "Overcast"      to "☁️"
        45, 48   -> "Foggy"         to "🌫️"
        51,53,55 -> "Drizzle"       to "🌦️"
        61,63,65 -> "Rainy"         to "🌧️"
        71,73,75 -> "Snowy"         to "❄️"
        80,81,82 -> "Rain Showers"  to "🌦️"
        95       -> "Thunderstorm"  to "⛈️"
        96,99    -> "Heavy Storm"   to "🌩️"
        else     -> "Clear"         to "🌤️"
    }

    private fun formatTime(isoTime: String): String {
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.getDefault())
            val date = sdf.parse(isoTime) ?: return isoTime
            SimpleDateFormat("h:mm a", Locale.getDefault()).format(date)
        } catch (_: Exception) { isoTime }
    }

    private fun formatShortTimestamp(epochMs: Long): String {
        if (epochMs <= 0L) return ""
        return runCatching {
            SimpleDateFormat("EEE h:mm a", Locale.getDefault()).format(Date(epochMs))
        }.getOrDefault("")
    }

    private fun formatNewsDate(raw: String): String {
        if (raw.isBlank()) return ""
        return try {
            val utc = TimeZone.getTimeZone("UTC")
            val date: Date = listOf(
                "yyyy-MM-dd HH:mm:ss",
                "yyyy-MM-dd HH:mm",
                "yyyy-MM-dd'T'HH:mm:ss'Z'",
                "yyyy-MM-dd'T'HH:mm:ssZ",
                "yyyy-MM-dd'T'HH:mm:ss",
                "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
                "EEE, dd MMM yyyy HH:mm:ss Z"
            ).firstNotNullOfOrNull { fmt ->
                try { SimpleDateFormat(fmt, Locale.US).also { it.timeZone = utc }.parse(raw) }
                catch (_: Exception) { null }
            } ?: return raw.take(16)

            val diffMin = (System.currentTimeMillis() - date.time) / 60_000L
            when {
                diffMin < 1    -> "Just now"
                diffMin < 60   -> "${diffMin}m ago"
                diffMin < 1440 -> "${diffMin / 60}h ago"
                diffMin < 2880 -> "Yesterday"
                else           -> SimpleDateFormat("MMM d", Locale.getDefault()).format(date)
            }
        } catch (_: Exception) { raw.take(16) }
    }
}
