package com.kakao.taxi.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.kakao.taxi.data.model.BriefCategory
import com.kakao.taxi.data.model.CustomBriefCard
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

const val DATA_STORE_NAME = "pixel_pulse_preferences"
val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = DATA_STORE_NAME)

class DataStoreRepository(private val dataStore: DataStore<Preferences>) {

    /** 暴露原始 Preferences Flow，供批量读取初始值 */
    val allPreferences: Flow<Preferences> = dataStore.data

    // Keys mapped from legacy SharedPreferences in NetworkRepository.kt
    companion object {
        val KEY_LIVE_UPDATE = booleanPreferencesKey("key_live_update")
        val KEY_NOTIFICATION_ENABLED = booleanPreferencesKey("key_notification_enabled")
        val KEY_SHOW_ON_LOCKSCREEN = booleanPreferencesKey("key_show_on_lockscreen")
        val KEY_OVERLAY_ENABLED = booleanPreferencesKey("key_overlay_enabled")
        val KEY_OVERLAY_LOCKED = booleanPreferencesKey("key_overlay_locked")
        val KEY_OVERLAY_X = intPreferencesKey("key_overlay_x")
        val KEY_OVERLAY_Y = intPreferencesKey("key_overlay_y")

        val KEY_SAMPLING_INTERVAL = longPreferencesKey("key_sampling_interval")
        val KEY_OVERLAY_BG_COLOR = intPreferencesKey("key_overlay_bg_color")
        val KEY_OVERLAY_TEXT_COLOR = intPreferencesKey("key_overlay_text_color")
        val KEY_OVERLAY_CORNER_RADIUS = intPreferencesKey("key_overlay_corner_radius")
        val KEY_OVERLAY_TEXT_SIZE = floatPreferencesKey("key_overlay_text_size")
        val KEY_OVERLAY_TEXT_UP = stringPreferencesKey("key_overlay_text_up")
        val KEY_OVERLAY_TEXT_DOWN = stringPreferencesKey("key_overlay_text_down")
        val KEY_OVERLAY_ORDER_UP_FIRST = booleanPreferencesKey("key_overlay_order_up_first")
        val KEY_NOTIFICATION_TEXT_UP = stringPreferencesKey("key_notification_text_up")
        val KEY_NOTIFICATION_TEXT_DOWN = stringPreferencesKey("key_notification_text_down")
        val KEY_NOTIFICATION_ORDER_UP_FIRST =
            booleanPreferencesKey("key_notification_order_up_first")
        val KEY_NOTIFICATION_DISPLAY_MODE = intPreferencesKey("key_notification_display_mode")
        val KEY_NOTIFICATION_TEXT_SIZE = floatPreferencesKey("key_notification_text_size")
        val KEY_NOTIFICATION_UNIT_SIZE = floatPreferencesKey("key_notification_unit_size")

        val KEY_HIDE_FROM_RECENTS = booleanPreferencesKey("key_hide_from_recents")
        val KEY_OVERLAY_USE_DEFAULT_COLORS = booleanPreferencesKey("key_overlay_use_default_colors")
        val KEY_AUTO_START_SERVICE = booleanPreferencesKey("key_auto_start_service")
        val KEY_NOTIFICATION_THRESHOLD = longPreferencesKey("key_notification_threshold")
        val KEY_NOTIFICATION_LOW_TRAFFIC_MODE =
            intPreferencesKey("key_notification_low_traffic_mode")
        val KEY_NOTIFICATION_USE_CUSTOM_COLOR =
            booleanPreferencesKey("key_notification_use_custom_color")
        val KEY_NOTIFICATION_COLOR = intPreferencesKey("key_notification_color")
        val KEY_SPEED_UNIT = stringPreferencesKey("key_speed_unit")
        val KEY_OLED_THEME = booleanPreferencesKey("key_oled_theme")
        val KEY_DARK_THEME = booleanPreferencesKey("key_dark_theme")
        val KEY_NEO_THEME  = booleanPreferencesKey("key_neo_theme")
        val KEY_COMPACT_SPEED_TEXT = booleanPreferencesKey("key_compact_speed_text")
        val KEY_BLANK_NOTIFICATION = booleanPreferencesKey("key_blank_notification")
        val KEY_NOTIFICATION_TRANSPARENT_ICON = booleanPreferencesKey("key_notification_transparent_icon")
        val KEY_SKIPPED_UPDATE_VERSION = stringPreferencesKey("key_skipped_update_version")

        // Persisted location so app remembers last known position across restarts
        val KEY_LAST_LAT    = stringPreferencesKey("key_last_lat")
        val KEY_LAST_LON    = stringPreferencesKey("key_last_lon")
        val KEY_LAST_CITY   = stringPreferencesKey("key_last_city")

        // Hydration — resets at midnight via date check
        val KEY_WATER_CUPS  = intPreferencesKey("key_water_cups")
        val KEY_WATER_DATE  = stringPreferencesKey("key_water_date") // "yyyy-MM-dd"

        // Sleep onboarding & history
        val KEY_SLEEP_ONBOARD_DONE   = booleanPreferencesKey("key_sleep_onboard_done")
        val KEY_SLEEP_AVG_TARGET     = floatPreferencesKey("key_sleep_avg_target")    // NIGHT sleep goal hours
        val KEY_SLEEP_NAP_TARGET     = floatPreferencesKey("key_sleep_nap_target")    // NAP goal hours (default 1.5h)
        val KEY_SLEEP_BEHAVIORS      = stringPreferencesKey("key_sleep_behaviors")    // comma-separated list
        val KEY_SLEEP_HISTORY        = stringPreferencesKey("key_sleep_history")      // JSON array of {date,hours}
        val KEY_SLEEP_SESSION_START  = longPreferencesKey("key_sleep_session_start")  // epoch ms when sleep started
        val KEY_SLEEP_SESSION_ACTIVE = booleanPreferencesKey("key_sleep_session_active")

        // Beta channel — user opts in to receive pre-release builds in addition to stable
        val KEY_BETA_MODE = booleanPreferencesKey("key_beta_mode")

        // Health Connect — persist grant state so UI doesn't reset on refresh
        val KEY_HC_GRANTED = booleanPreferencesKey("key_hc_granted")

        // Step counter — daily baseline (sensor TYPE_STEP_COUNTER is cumulative since boot)
        // Store the cumulative value at midnight so daily steps = current − baseline
        val KEY_STEP_BASELINE       = longPreferencesKey("key_step_baseline")    // cumulative value at midnight
        val KEY_STEP_BASELINE_DATE  = stringPreferencesKey("key_step_baseline_date") // "yyyy-MM-dd" of baseline
        // Last HC snapshot date — used by service to detect day change and force re-fetch
        val KEY_LAST_SNAPSHOT_DATE  = stringPreferencesKey("key_last_snapshot_date") // "yyyy-MM-dd"

        // ── Health aggregator (multi-source fallback) ──────────────────────
        // User-selected source mode: "auto" | "health_connect" | "device_sensors"
        val KEY_HEALTH_SOURCE_MODE  = stringPreferencesKey("key_health_source_mode")
        // Last good snapshot, cached so cards never show blank after reboot — simple "k=v|k=v" string
        val KEY_HEALTH_CACHE        = stringPreferencesKey("key_health_cache")
        val KEY_HEALTH_CACHE_DATE   = stringPreferencesKey("key_health_cache_date")
        // TYPE_STEP_DETECTOR fallback accumulator (event-based, reset daily)
        val KEY_STEP_DETECTOR_COUNT = intPreferencesKey("key_step_detector_count")
        val KEY_STEP_DETECTOR_DATE  = stringPreferencesKey("key_step_detector_date")

        // Stealth mode — app icon hidden from launcher, accessed via QS tile
        val KEY_STEALTH_MODE = booleanPreferencesKey("key_stealth_mode")

        // Samsung Now Brief "Content to include" categories + Custom cards + BES consent + daily dismissals
        val KEY_DISABLED_BRIEF_CATEGORIES = stringSetPreferencesKey("key_disabled_brief_categories")
        val KEY_ENABLED_OPTIN_BRIEF_CATEGORIES = stringSetPreferencesKey("key_enabled_optin_brief_categories")
        val KEY_CUSTOM_BRIEF_CARDS = stringPreferencesKey("key_custom_brief_cards")
        val KEY_BES_BATTERY_CONSENT = booleanPreferencesKey("key_bes_battery_consent")
        val KEY_DISMISSED_CARDS_DATE = stringPreferencesKey("key_dismissed_cards_date")
        val KEY_DISMISSED_CARDS_KEYS = stringSetPreferencesKey("key_dismissed_cards_keys")

        // Separate boot-restore state for NowBrief Now Bar vs Network Speed Meter
        val KEY_NOW_BRIEF_NOWBAR_ENABLED = booleanPreferencesKey("key_now_brief_nowbar_enabled")
        val KEY_SPEED_METER_ENABLED = booleanPreferencesKey("key_speed_meter_enabled")

        // Personal quick tasks/reminders, focus check-off, and daily step goal
        val KEY_BRIEF_TASKS = stringPreferencesKey("key_brief_tasks")
        val KEY_DAILY_STEP_GOAL = intPreferencesKey("key_daily_step_goal")
        val KEY_FOCUS_COMPLETED_DATE = stringPreferencesKey("key_focus_completed_date")

        // News interests (built-in topic keys + user custom topic keywords)
        val KEY_NEWS_INTEREST_TOPICS = stringSetPreferencesKey("key_news_interest_topics")
        val KEY_NEWS_INTEREST_CUSTOMIZED = booleanPreferencesKey("key_news_interest_customized")
        val KEY_NEWS_CUSTOM_TOPICS = stringPreferencesKey("key_news_custom_topics")

        // Spotify & YouTube OAuth PKCE tokens + manual taste/channel personalization
        val KEY_SPOTIFY_CLIENT_ID = stringPreferencesKey("key_spotify_client_id")
        val KEY_SPOTIFY_ACCESS_TOKEN = stringPreferencesKey("key_spotify_access_token")
        val KEY_SPOTIFY_REFRESH_TOKEN = stringPreferencesKey("key_spotify_refresh_token")
        val KEY_SPOTIFY_EXPIRES_AT = longPreferencesKey("key_spotify_expires_at")
        val KEY_SPOTIFY_DISPLAY_NAME = stringPreferencesKey("key_spotify_display_name")
        val KEY_SPOTIFY_FAV_ARTISTS = stringPreferencesKey("key_spotify_fav_artists")
        val KEY_SPOTIFY_FAV_PLAYLISTS = stringPreferencesKey("key_spotify_fav_playlists")

        val KEY_YOUTUBE_CLIENT_ID = stringPreferencesKey("key_youtube_client_id")
        val KEY_YOUTUBE_ACCESS_TOKEN = stringPreferencesKey("key_youtube_access_token")
        val KEY_YOUTUBE_REFRESH_TOKEN = stringPreferencesKey("key_youtube_refresh_token")
        val KEY_YOUTUBE_EXPIRES_AT = longPreferencesKey("key_youtube_expires_at")
        val KEY_YOUTUBE_CHANNEL_TITLE = stringPreferencesKey("key_youtube_channel_title")
        val KEY_YOUTUBE_CHANNELS = stringPreferencesKey("key_youtube_channels")
    }

    val isLiveUpdateEnabled: Flow<Boolean> = dataStore.data
        .map { preferences ->
            preferences[KEY_LIVE_UPDATE] ?: true
        }

    val isNotificationEnabled: Flow<Boolean> = dataStore.data
        .map { preferences ->
            preferences[KEY_NOTIFICATION_ENABLED]
                ?: true // Default TRUE as seen in NetworkRepository
        }

    val isShowOnLockscreenEnabled: Flow<Boolean> = dataStore.data
        .map { preferences ->
            preferences[KEY_SHOW_ON_LOCKSCREEN] ?: false
        }

    val isOverlayEnabled: Flow<Boolean> = dataStore.data
        .map { preferences ->
            preferences[KEY_OVERLAY_ENABLED] ?: false
        }

    val isOverlayLocked: Flow<Boolean> = dataStore.data
        .map { preferences ->
            preferences[KEY_OVERLAY_LOCKED] ?: false
        }

    val overlayX: Flow<Int> = dataStore.data
        .map { preferences ->
            preferences[KEY_OVERLAY_X] ?: 100
        }

    val overlayY: Flow<Int> = dataStore.data
        .map { preferences ->
            preferences[KEY_OVERLAY_Y] ?: 200
        }

    val samplingInterval: Flow<Long> = dataStore.data
        .map { preferences ->
            preferences[KEY_SAMPLING_INTERVAL] ?: 1500L
        }

    val overlayBgColor: Flow<Int> = dataStore.data
        .map { preferences ->
            preferences[KEY_OVERLAY_BG_COLOR]
                ?: 0xCC000000.toInt() // Default semi-transparent black
        }

    val overlayTextColor: Flow<Int> = dataStore.data
        .map { preferences ->
            preferences[KEY_OVERLAY_TEXT_COLOR]
                ?: 0xFFFFFFFF.toInt() // Default white
        }

    val overlayCornerRadius: Flow<Int> = dataStore.data
        .map { preferences ->
            preferences[KEY_OVERLAY_CORNER_RADIUS] ?: 8
        }

    val overlayTextSize: Flow<Float> = dataStore.data
        .map { preferences ->
            preferences[KEY_OVERLAY_TEXT_SIZE] ?: 10f
        }

    val overlayTextUp: Flow<String> = dataStore.data
        .map { preferences ->
            preferences[KEY_OVERLAY_TEXT_UP] ?: "▲ "
        }

    val overlayTextDown: Flow<String> = dataStore.data
        .map { preferences ->
            preferences[KEY_OVERLAY_TEXT_DOWN] ?: "▼ "
        }

    val overlayOrderUpFirst: Flow<Boolean> = dataStore.data
        .map { preferences ->
            preferences[KEY_OVERLAY_ORDER_UP_FIRST] ?: false // Default FALSE (Download first)
        }

    val notificationTextUp: Flow<String> = dataStore.data
        .map { preferences ->
            preferences[KEY_NOTIFICATION_TEXT_UP] ?: "▲ "
        }

    val notificationTextDown: Flow<String> = dataStore.data
        .map { preferences ->
            preferences[KEY_NOTIFICATION_TEXT_DOWN] ?: "▼ "
        }

    val notificationOrderUpFirst: Flow<Boolean> = dataStore.data
        .map { preferences ->
            preferences[KEY_NOTIFICATION_ORDER_UP_FIRST] ?: false // Default FALSE (Download first)
        }

    val notificationDisplayMode: Flow<Int> = dataStore.data
        .map { preferences ->
            preferences[KEY_NOTIFICATION_DISPLAY_MODE] ?: 0 // 0: Total, 1: Up, 2: Down
        }

    val notificationTextSize: Flow<Float> = dataStore.data
        .map { preferences ->
            preferences[KEY_NOTIFICATION_TEXT_SIZE] ?: 0.60f
        }

    val notificationUnitSize: Flow<Float> = dataStore.data
        .map { preferences ->
            preferences[KEY_NOTIFICATION_UNIT_SIZE] ?: 0.45f
        }

    val notificationThreshold: Flow<Long> = dataStore.data
        .map { preferences ->
            preferences[KEY_NOTIFICATION_THRESHOLD] ?: 0L
        }

    val notificationLowTrafficMode: Flow<Int> = dataStore.data
        .map { preferences ->
            preferences[KEY_NOTIFICATION_LOW_TRAFFIC_MODE] ?: 0 // 0: Static, 1: Dynamic
        }

    val notificationUseCustomColor: Flow<Boolean> = dataStore.data
        .map { preferences ->
            preferences[KEY_NOTIFICATION_USE_CUSTOM_COLOR] ?: true
        }

    val notificationColor: Flow<Int> = dataStore.data
        .map { preferences ->
            preferences[KEY_NOTIFICATION_COLOR] ?: 0xFF888888.toInt() // Default Gray
        }

    suspend fun setLiveUpdateEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[KEY_LIVE_UPDATE] = enabled
            if (enabled) {
                preferences[KEY_BLANK_NOTIFICATION] = false
            }
        }
    }

    suspend fun setNotificationEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[KEY_NOTIFICATION_ENABLED] = enabled
        }
    }

    suspend fun setShowOnLockscreenEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[KEY_SHOW_ON_LOCKSCREEN] = enabled
        }
    }

    suspend fun setOverlayEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[KEY_OVERLAY_ENABLED] = enabled
        }
    }

    suspend fun setOverlayLocked(locked: Boolean) {
        dataStore.edit { preferences ->
            preferences[KEY_OVERLAY_LOCKED] = locked
        }
    }

    suspend fun saveOverlayPosition(x: Int, y: Int) {
        dataStore.edit { preferences ->
            preferences[KEY_OVERLAY_X] = x
            preferences[KEY_OVERLAY_Y] = y
        }
    }

    suspend fun setSamplingInterval(interval: Long) {
        dataStore.edit { preferences ->
            preferences[KEY_SAMPLING_INTERVAL] = interval
        }
    }

    suspend fun setOverlayBgColor(color: Int) {
        dataStore.edit { preferences ->
            preferences[KEY_OVERLAY_BG_COLOR] = color
        }
    }

    suspend fun setOverlayTextColor(color: Int) {
        dataStore.edit { preferences ->
            preferences[KEY_OVERLAY_TEXT_COLOR] = color
        }
    }

    suspend fun setOverlayCornerRadius(radius: Int) {
        dataStore.edit { preferences ->
            preferences[KEY_OVERLAY_CORNER_RADIUS] = radius
        }
    }

    suspend fun setOverlayTextSize(size: Float) {
        dataStore.edit { preferences ->
            preferences[KEY_OVERLAY_TEXT_SIZE] = size
        }
    }

    suspend fun setOverlayTextUp(text: String) {
        dataStore.edit { preferences ->
            preferences[KEY_OVERLAY_TEXT_UP] = text
        }
    }

    suspend fun setOverlayTextDown(text: String) {
        dataStore.edit { preferences ->
            preferences[KEY_OVERLAY_TEXT_DOWN] = text
        }
    }

    suspend fun setOverlayOrderUpFirst(upFirst: Boolean) {
        dataStore.edit { preferences ->
            preferences[KEY_OVERLAY_ORDER_UP_FIRST] = upFirst
        }
    }

    suspend fun setNotificationTextUp(text: String) {
        dataStore.edit { preferences ->
            preferences[KEY_NOTIFICATION_TEXT_UP] = text
        }
    }

    suspend fun setNotificationTextDown(text: String) {
        dataStore.edit { preferences ->
            preferences[KEY_NOTIFICATION_TEXT_DOWN] = text
        }
    }

    suspend fun setNotificationOrderUpFirst(upFirst: Boolean) {
        dataStore.edit { preferences ->
            preferences[KEY_NOTIFICATION_ORDER_UP_FIRST] = upFirst
        }
    }

    suspend fun setNotificationDisplayMode(mode: Int) {
        dataStore.edit { preferences ->
            preferences[KEY_NOTIFICATION_DISPLAY_MODE] = mode
        }
    }

    suspend fun setNotificationTextSize(size: Float) {
        dataStore.edit { preferences ->
            preferences[KEY_NOTIFICATION_TEXT_SIZE] = size
        }
    }

    suspend fun setNotificationUnitSize(size: Float) {
        dataStore.edit { preferences ->
            preferences[KEY_NOTIFICATION_UNIT_SIZE] = size
        }
    }

    suspend fun setNotificationThreshold(threshold: Long) {
        dataStore.edit { preferences ->
            preferences[KEY_NOTIFICATION_THRESHOLD] = threshold
        }
    }

    suspend fun setNotificationLowTrafficMode(mode: Int) {
        dataStore.edit { preferences ->
            preferences[KEY_NOTIFICATION_LOW_TRAFFIC_MODE] = mode
        }
    }

    suspend fun setNotificationUseCustomColor(useCustom: Boolean) {
        dataStore.edit { preferences ->
            preferences[KEY_NOTIFICATION_USE_CUSTOM_COLOR] = useCustom
        }
    }

    suspend fun setNotificationColor(color: Int) {
        dataStore.edit { preferences ->
            preferences[KEY_NOTIFICATION_COLOR] = color
        }
    }

    val isHideFromRecents: Flow<Boolean> = dataStore.data
        .map { preferences ->
            preferences[KEY_HIDE_FROM_RECENTS] ?: false
        }

    suspend fun setHideFromRecents(hide: Boolean) {
        dataStore.edit { preferences ->
            preferences[KEY_HIDE_FROM_RECENTS] = hide
        }
    }

    val isOverlayUseDefaultColors: Flow<Boolean> = dataStore.data
        .map { preferences ->
            preferences[KEY_OVERLAY_USE_DEFAULT_COLORS] ?: false
        }

    suspend fun setOverlayUseDefaultColors(useDefault: Boolean) {
        dataStore.edit { preferences ->
            preferences[KEY_OVERLAY_USE_DEFAULT_COLORS] = useDefault
        }
    }

    val isAutoStartServiceEnabled: Flow<Boolean> = dataStore.data
        .map { preferences ->
            preferences[KEY_AUTO_START_SERVICE] ?: false
        }

    suspend fun setAutoStartServiceEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[KEY_AUTO_START_SERVICE] = enabled
        }
    }

    val speedUnit: Flow<String> = dataStore.data
        .map { preferences ->
            preferences[KEY_SPEED_UNIT] ?: "0"
        }

    suspend fun setSpeedUnit(unit: String) {
        dataStore.edit { preferences ->
            preferences[KEY_SPEED_UNIT] = unit
        }
    }

    val isOledThemeEnabled: Flow<Boolean> = dataStore.data
        .map { preferences ->
            preferences[KEY_OLED_THEME] ?: false
        }

    suspend fun setOledThemeEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[KEY_OLED_THEME] = enabled
        }
    }

    val isDarkThemeEnabled: Flow<Boolean> = dataStore.data
        .map { preferences ->
            preferences[KEY_DARK_THEME] ?: false
        }

    suspend fun setDarkThemeEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[KEY_DARK_THEME] = enabled
        }
    }

    val isNeoThemeEnabled: kotlinx.coroutines.flow.Flow<Boolean> = dataStore.data
        .map { preferences -> preferences[KEY_NEO_THEME] ?: false }

    suspend fun setNeoThemeEnabled(enabled: Boolean) {
        dataStore.edit { preferences -> preferences[KEY_NEO_THEME] = enabled }
    }

    val isCompactSpeedTextEnabled: Flow<Boolean> = dataStore.data
        .map { preferences ->
            preferences[KEY_COMPACT_SPEED_TEXT] ?: true
        }

    suspend fun setCompactSpeedTextEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[KEY_COMPACT_SPEED_TEXT] = enabled
        }
    }

    val isBlankNotificationEnabled: Flow<Boolean> = dataStore.data
        .map { preferences ->
            preferences[KEY_BLANK_NOTIFICATION] ?: false
        }

    suspend fun setBlankNotificationEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[KEY_BLANK_NOTIFICATION] = enabled
            if (enabled) {
                preferences[KEY_LIVE_UPDATE] = false
            }
        }
    }

    val isNotificationTransparentIconEnabled: Flow<Boolean> = dataStore.data
        .map { preferences ->
            preferences[KEY_NOTIFICATION_TRANSPARENT_ICON] ?: false
        }

    suspend fun setNotificationTransparentIconEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[KEY_NOTIFICATION_TRANSPARENT_ICON] = enabled
        }
    }

    val skippedUpdateVersion: Flow<String> = dataStore.data
        .map { preferences ->
            preferences[KEY_SKIPPED_UPDATE_VERSION] ?: ""
        }

    suspend fun setSkippedUpdateVersion(version: String) {
        dataStore.edit { preferences ->
            preferences[KEY_SKIPPED_UPDATE_VERSION] = version
        }
    }

    suspend fun saveLocation(lat: Double, lon: Double, city: String) {
        dataStore.edit { preferences ->
            preferences[KEY_LAST_LAT]  = lat.toString()
            preferences[KEY_LAST_LON]  = lon.toString()
            preferences[KEY_LAST_CITY] = city
        }
    }

    suspend fun loadLocation(): Triple<Double, Double, String>? {
        return try {
            val prefs = dataStore.data.first()
            val lat  = prefs[KEY_LAST_LAT]?.toDoubleOrNull()  ?: return null
            val lon  = prefs[KEY_LAST_LON]?.toDoubleOrNull()  ?: return null
            val city = prefs[KEY_LAST_CITY]                   ?: return null
            Triple(lat, lon, city)
        } catch (e: Exception) { null }
    }

    /** Water cups — auto-resets if saved date != today */
    suspend fun loadWaterCups(): Int {
        return try {
            val prefs   = dataStore.data.first()
            val today   = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date())
            val saved   = prefs[KEY_WATER_DATE] ?: ""
            if (saved == today) prefs[KEY_WATER_CUPS] ?: 0 else 0
        } catch (_: Exception) { 0 }
    }

    suspend fun saveWaterCups(cups: Int) {
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date())
        dataStore.edit { prefs ->
            prefs[KEY_WATER_CUPS] = cups
            prefs[KEY_WATER_DATE] = today
        }
    }

    // ── Sleep onboarding ──────────────────────────────────────────────
    suspend fun isSleepOnboardDone(): Boolean =
        dataStore.data.first()[KEY_SLEEP_ONBOARD_DONE] ?: false

    /**
     * Saves sleep onboarding.
     * @param napTargetHours goal hours for a daytime nap (default 1.5h); null = keep existing
     * @param behaviors list of sleep behaviors; pass listOf("none") to explicitly mean "none selected"
     */
    suspend fun saveSleepOnboarding(
        avgTargetHours: Float,
        behaviors: List<String>,
        napTargetHours: Float? = null
    ) {
        dataStore.edit { prefs ->
            prefs[KEY_SLEEP_ONBOARD_DONE]  = true
            prefs[KEY_SLEEP_AVG_TARGET]    = avgTargetHours
            if (napTargetHours != null) prefs[KEY_SLEEP_NAP_TARGET] = napTargetHours
            // Store "none" explicitly so we know the user chose it vs never onboarded
            prefs[KEY_SLEEP_BEHAVIORS] = if (behaviors.isEmpty()) "none"
                                         else behaviors.joinToString(",")
        }
    }

    /** Returns Triple(nightGoalHours, napGoalHours, behaviors).
     *  behaviors is empty list when user chose "none" or never onboarded. */
    suspend fun loadSleepOnboarding(): Triple<Float, Float, List<String>> {
        val prefs     = dataStore.data.first()
        val nightGoal = prefs[KEY_SLEEP_AVG_TARGET] ?: 7.5f
        val napGoal   = prefs[KEY_SLEEP_NAP_TARGET]  ?: 1.5f
        val raw       = prefs[KEY_SLEEP_BEHAVIORS]   ?: ""
        // "none" = user explicitly selected None; empty = never onboarded
        val behaviors = if (raw == "none" || raw.isBlank()) emptyList()
                        else raw.split(",").filter { it.isNotBlank() }
        return Triple(nightGoal, napGoal, behaviors)
    }

    // ── Sleep session tracking ────────────────────────────────────────
    suspend fun startSleepSession(startMs: Long) {
        dataStore.edit { prefs ->
            prefs[KEY_SLEEP_SESSION_START]  = startMs
            prefs[KEY_SLEEP_SESSION_ACTIVE] = true
        }
    }

    suspend fun endSleepSession(endMs: Long) {
        val prefs = dataStore.data.first()
        val startMs = prefs[KEY_SLEEP_SESSION_START] ?: return
        val active  = prefs[KEY_SLEEP_SESSION_ACTIVE] ?: false
        if (!active) return
        val hours = (endMs - startMs) / (1000f * 60 * 60)
        if (hours < 1f) { // ignore micro-sessions
            dataStore.edit { it[KEY_SLEEP_SESSION_ACTIVE] = false }
            return
        }
        val today  = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date(endMs))
        val entry  = """{"date":"$today","hours":${"%.2f".format(hours)},"start":$startMs,"end":$endMs}"""
        val existing = (prefs[KEY_SLEEP_HISTORY] ?: "[]").trimStart('[').trimEnd(']')
        val updated  = if (existing.isBlank()) "[$entry]" else "[$existing,$entry]"
        dataStore.edit { p ->
            p[KEY_SLEEP_HISTORY]       = updated
            p[KEY_SLEEP_SESSION_ACTIVE]= false
        }
    }

    suspend fun loadTodaySleepHours(): Float {
        return try {
            val prefs = dataStore.data.first()
            // If session active right now, return elapsed so far
            val active = prefs[KEY_SLEEP_SESSION_ACTIVE] ?: false
            if (active) {
                val start = prefs[KEY_SLEEP_SESSION_START] ?: return 0f
                return ((System.currentTimeMillis() - start) / (1000f * 60 * 60)).coerceAtMost(16f)
            }
            val history = prefs[KEY_SLEEP_HISTORY] ?: return 0f
            val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date())
            // Parse last entry that matches today
            val regex = Regex(""""date"\s*:\s*"($today)"\s*,\s*"hours"\s*:\s*([\d.]+)""")
            val matches = regex.findAll(history).toList()
            matches.lastOrNull()?.groupValues?.get(2)?.toFloatOrNull() ?: 0f
        } catch (_: Exception) { 0f }
    }

    suspend fun loadSleepHistory(days: Int = 7): List<Pair<String, Float>> {
        return try {
            val history = dataStore.data.first()[KEY_SLEEP_HISTORY] ?: return emptyList()
            val regex = Regex(""""date"\s*:\s*"([^"]+)"\s*,\s*"hours"\s*:\s*([\d.]+)""")
            regex.findAll(history).map {
                Pair(it.groupValues[1], it.groupValues[2].toFloat())
            }.toList().takeLast(days)
        } catch (_: Exception) { emptyList() }
    }

    suspend fun isSleepSessionActive(): Boolean =
        dataStore.data.first()[KEY_SLEEP_SESSION_ACTIVE] ?: false

    suspend fun getSleepSessionStart(): Long =
        dataStore.data.first()[KEY_SLEEP_SESSION_START] ?: 0L

    // ── Beta channel ──────────────────────────────────────────────────
    val isBetaModeEnabled: Flow<Boolean> = dataStore.data
        .map { prefs -> prefs[KEY_BETA_MODE] ?: false }

    suspend fun setBetaModeEnabled(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_BETA_MODE] = enabled }
    }

    // ── Health Connect grant persistence ──────────────────────────────
    val isHcGranted: Flow<Boolean> = dataStore.data
        .map { prefs -> prefs[KEY_HC_GRANTED] ?: false }

    suspend fun setHcGranted(granted: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_HC_GRANTED] = granted }
    }

    // ── Step counter daily baseline ───────────────────────────────────
    // TYPE_STEP_COUNTER is cumulative since last boot. We store the baseline
    // at midnight so: today_steps = current_cumulative − baseline.
    // If the device rebooted (cumulative < baseline), treat baseline = 0.

    private fun todayDateStr(): String =
        java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date())

    /**
     * Returns daily step count from sensor: current cumulative minus midnight baseline.
     * Call with the raw TYPE_STEP_COUNTER value.
     * Automatically saves a new baseline when the date changes.
     */
    suspend fun getDailySteps(currentCumulative: Long): Long {
        if (currentCumulative < 0L) return -1L
        val prefs    = dataStore.data.first()
        val today    = todayDateStr()
        val savedDate = prefs[KEY_STEP_BASELINE_DATE] ?: ""
        val baseline  = prefs[KEY_STEP_BASELINE] ?: 0L

        return when {
            savedDate != today -> {
                // New day — set baseline to current reading; steps today = 0 at this moment
                dataStore.edit { p ->
                    p[KEY_STEP_BASELINE]      = currentCumulative
                    p[KEY_STEP_BASELINE_DATE] = today
                }
                0L
            }
            currentCumulative < baseline -> {
                // Device rebooted — counter reset; treat baseline as 0 for this reading
                dataStore.edit { p ->
                    p[KEY_STEP_BASELINE]      = 0L
                    p[KEY_STEP_BASELINE_DATE] = today
                }
                currentCumulative
            }
            else -> currentCumulative - baseline
        }
    }

    /** Force-reset the step baseline to now (call at midnight or first launch of day). */
    suspend fun resetStepBaseline(currentCumulative: Long) {
        dataStore.edit { p ->
            p[KEY_STEP_BASELINE]      = currentCumulative.coerceAtLeast(0L)
            p[KEY_STEP_BASELINE_DATE] = todayDateStr()
        }
    }

    // ── Last HC snapshot date — day-change detection in service ───────

    suspend fun getLastSnapshotDate(): String =
        dataStore.data.first()[KEY_LAST_SNAPSHOT_DATE] ?: ""

    suspend fun setLastSnapshotDate(date: String) {
        dataStore.edit { p -> p[KEY_LAST_SNAPSHOT_DATE] = date }
    }

    /** Returns true if [getLastSnapshotDate] is not today — triggers a fresh HC fetch. */
    suspend fun isNewDay(): Boolean = getLastSnapshotDate() != todayDateStr()

    // ── Health aggregator: source mode, cache, sensor fallback ─────────────

    /** "auto" (default) | "health_connect" | "device_sensors" */
    val healthSourceMode: Flow<String> = dataStore.data.map { it[KEY_HEALTH_SOURCE_MODE] ?: "auto" }

    suspend fun setHealthSourceMode(mode: String) {
        dataStore.edit { p -> p[KEY_HEALTH_SOURCE_MODE] = mode }
    }

    suspend fun getHealthSourceMode(): String =
        dataStore.data.first()[KEY_HEALTH_SOURCE_MODE] ?: "auto"

    /** Cache last-good snapshot fields as a simple "k=v|k=v" string so cards aren't blank after reboot. */
    suspend fun cacheHealthSnapshot(fields: Map<String, String>) {
        dataStore.edit { p ->
            p[KEY_HEALTH_CACHE] = fields.entries.joinToString("|") { "${it.key}=${it.value}" }
            p[KEY_HEALTH_CACHE_DATE] = todayDateStr()
        }
    }

    /** Returns cached fields, or empty map if none / stale (older than today). */
    suspend fun getCachedHealthSnapshot(): Map<String, String> {
        val prefs = dataStore.data.first()
        val date = prefs[KEY_HEALTH_CACHE_DATE] ?: return emptyMap()
        val raw = prefs[KEY_HEALTH_CACHE] ?: return emptyMap()
        if (date != todayDateStr()) return emptyMap() // only trust same-day cache for "steps so far"
        return raw.split("|").mapNotNull {
            val idx = it.indexOf('=')
            if (idx <= 0) null else it.substring(0, idx) to it.substring(idx + 1)
        }.toMap()
    }

    /** Returns cached fields regardless of date — used when truly nothing else is available. */
    suspend fun getCachedHealthSnapshotAnyAge(): Map<String, String> {
        val raw = dataStore.data.first()[KEY_HEALTH_CACHE] ?: return emptyMap()
        return raw.split("|").mapNotNull {
            val idx = it.indexOf('=')
            if (idx <= 0) null else it.substring(0, idx) to it.substring(idx + 1)
        }.toMap()
    }

    // ── Step detector fallback (TYPE_STEP_DETECTOR, event-based +1 per step) ─

    suspend fun incrementStepDetector() {
        dataStore.edit { p ->
            val today = todayDateStr()
            if (p[KEY_STEP_DETECTOR_DATE] != today) {
                p[KEY_STEP_DETECTOR_COUNT] = 0
                p[KEY_STEP_DETECTOR_DATE] = today
            }
            p[KEY_STEP_DETECTOR_COUNT] = (p[KEY_STEP_DETECTOR_COUNT] ?: 0) + 1
        }
    }

    suspend fun getStepDetectorCountToday(): Int {
        val prefs = dataStore.data.first()
        return if (prefs[KEY_STEP_DETECTOR_DATE] == todayDateStr()) prefs[KEY_STEP_DETECTOR_COUNT] ?: 0 else 0
    }

    // ── Stealth mode ─────────────────────────────────────────────────────

    val isStealthModeEnabled: Flow<Boolean> = dataStore.data.map { it[KEY_STEALTH_MODE] ?: false }

    suspend fun setStealthModeEnabled(enabled: Boolean) {
        dataStore.edit { p -> p[KEY_STEALTH_MODE] = enabled }
    }

    // ── Content to include (all 17 categories enabled by default) ─────────

    val isBesBatteryConsentGranted: Flow<Boolean> = dataStore.data.map { it[KEY_BES_BATTERY_CONSENT] ?: false }

    suspend fun getBesBatteryConsentGranted(): Boolean =
        dataStore.data.first()[KEY_BES_BATTERY_CONSENT] ?: false

    suspend fun setBesBatteryConsentGranted(granted: Boolean) {
        dataStore.edit { p -> p[KEY_BES_BATTERY_CONSENT] = granted }
    }

    val enabledBriefCategories: Flow<Set<String>> = dataStore.data.map { prefs ->
        val disabled = prefs[KEY_DISABLED_BRIEF_CATEGORIES].orEmpty()
        val optedIn = prefs[KEY_ENABLED_OPTIN_BRIEF_CATEGORIES].orEmpty()
        (BriefCategory.defaultEnabledKeys - disabled) + optedIn
    }

    suspend fun setBriefCategoryEnabled(categoryKey: String, enabled: Boolean) {
        dataStore.edit { p ->
            if (categoryKey in BriefCategory.optInOnlyKeys) {
                val optedIn = p[KEY_ENABLED_OPTIN_BRIEF_CATEGORIES].orEmpty().toMutableSet()
                if (enabled) optedIn.add(categoryKey) else optedIn.remove(categoryKey)
                p[KEY_ENABLED_OPTIN_BRIEF_CATEGORIES] = optedIn
            } else {
                val currentDisabled = p[KEY_DISABLED_BRIEF_CATEGORIES].orEmpty().toMutableSet()
                if (enabled) currentDisabled.remove(categoryKey) else currentDisabled.add(categoryKey)
                p[KEY_DISABLED_BRIEF_CATEGORIES] = currentDisabled
            }
        }
    }

    val dismissedBriefCardsToday: Flow<Set<String>> = dataStore.data.map { prefs ->
        val savedDate = prefs[KEY_DISMISSED_CARDS_DATE].orEmpty()
        if (savedDate == todayDateStr()) prefs[KEY_DISMISSED_CARDS_KEYS].orEmpty() else emptySet()
    }

    suspend fun dismissBriefCardForToday(stableKey: String) {
        dataStore.edit { p ->
            val today = todayDateStr()
            val existing = if (p[KEY_DISMISSED_CARDS_DATE] == today) {
                p[KEY_DISMISSED_CARDS_KEYS].orEmpty().toMutableSet()
            } else {
                mutableSetOf()
            }
            existing.add(stableKey)
            p[KEY_DISMISSED_CARDS_DATE] = today
            p[KEY_DISMISSED_CARDS_KEYS] = existing
        }
    }

    suspend fun clearDismissedBriefCardsToday() {
        dataStore.edit { p ->
            p[KEY_DISMISSED_CARDS_DATE] = todayDateStr()
            p[KEY_DISMISSED_CARDS_KEYS] = emptySet()
        }
    }

    val customBriefCards: Flow<List<CustomBriefCard>> = dataStore.data.map { prefs ->
        parseCustomCards(prefs[KEY_CUSTOM_BRIEF_CARDS].orEmpty())
    }

    suspend fun addCustomBriefCard(
        title: String,
        leadText: String,
        body: String,
        schedule: com.kakao.taxi.data.model.CustomCardSchedule = com.kakao.taxi.data.model.CustomCardSchedule.ALWAYS,
        actionUrl: String = "",
    ) {
        dataStore.edit { p ->
            val existing = parseCustomCards(p[KEY_CUSTOM_BRIEF_CARDS].orEmpty()).toMutableList()
            existing.add(
                CustomBriefCard(
                    id = "custom-${System.currentTimeMillis()}",
                    title = title.trim(),
                    leadText = leadText.trim().ifBlank { "Your custom brief note." },
                    body = body.trim(),
                    schedule = schedule,
                    actionUrl = actionUrl.trim(),
                )
            )
            p[KEY_CUSTOM_BRIEF_CARDS] = serializeCustomCards(existing)
        }
    }

    suspend fun deleteCustomBriefCard(id: String) {
        dataStore.edit { p ->
            val updated = parseCustomCards(p[KEY_CUSTOM_BRIEF_CARDS].orEmpty()).filterNot { it.id == id }
            p[KEY_CUSTOM_BRIEF_CARDS] = serializeCustomCards(updated)
        }
    }

    private fun parseCustomCards(raw: String): List<CustomBriefCard> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val title = o.optString("title", "").trim()
                if (title.isBlank()) return@mapNotNull null
                CustomBriefCard(
                    id = o.optString("id", "c-$i"),
                    title = title,
                    leadText = o.optString("leadText", "Your custom brief note."),
                    body = o.optString("body", ""),
                    schedule = com.kakao.taxi.data.model.CustomCardSchedule.fromKey(o.optString("schedule", "always")),
                    actionUrl = o.optString("actionUrl", "").trim(),
                )
            }
        }.getOrDefault(emptyList())
    }

    // ── Service persistence (separate NowBrief pill vs Speed Meter) ─────

    val isNowBriefNowBarEnabled: Flow<Boolean> = dataStore.data.map { it[KEY_NOW_BRIEF_NOWBAR_ENABLED] ?: false }

    suspend fun setNowBriefNowBarEnabled(enabled: Boolean) {
        dataStore.edit { p -> p[KEY_NOW_BRIEF_NOWBAR_ENABLED] = enabled }
    }

    val isSpeedMeterEnabled: Flow<Boolean> = dataStore.data.map { it[KEY_SPEED_METER_ENABLED] ?: false }

    suspend fun setSpeedMeterEnabled(enabled: Boolean) {
        dataStore.edit { p -> p[KEY_SPEED_METER_ENABLED] = enabled }
    }

    // ── Daily step goal & focus completion ───────────────────────────────

    val dailyStepGoal: Flow<Int> = dataStore.data.map { (it[KEY_DAILY_STEP_GOAL] ?: 8000).coerceIn(2000, 30000) }

    suspend fun setDailyStepGoal(goal: Int) {
        dataStore.edit { p -> p[KEY_DAILY_STEP_GOAL] = goal.coerceIn(2000, 30000) }
    }

    val isFocusCompletedToday: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[KEY_FOCUS_COMPLETED_DATE] == todayDateStr()
    }

    suspend fun setFocusCompletedToday(completed: Boolean) {
        dataStore.edit { p ->
            p[KEY_FOCUS_COMPLETED_DATE] = if (completed) todayDateStr() else ""
        }
    }

    // ── Quick personal tasks / reminders ─────────────────────────────────

    val briefTasks: Flow<List<com.kakao.taxi.data.model.BriefTaskItem>> = dataStore.data.map { prefs ->
        val today = todayDateStr()
        parseBriefTasks(prefs[KEY_BRIEF_TASKS].orEmpty())
            // Keep all incomplete tasks + tasks completed today
            .filter { !it.done || it.createdDate == today || it.createdDate.isBlank() }
    }

    suspend fun addBriefTask(title: String) {
        val clean = title.trim()
        if (clean.isBlank()) return
        val today = todayDateStr()
        dataStore.edit { p ->
            val list = parseBriefTasks(p[KEY_BRIEF_TASKS].orEmpty()).toMutableList()
            list.add(
                0,
                com.kakao.taxi.data.model.BriefTaskItem(
                    id = "task-${System.currentTimeMillis()}",
                    title = clean,
                    done = false,
                    createdDate = today,
                )
            )
            p[KEY_BRIEF_TASKS] = serializeBriefTasks(list.take(20))
        }
    }

    suspend fun toggleBriefTask(id: String) {
        val today = todayDateStr()
        dataStore.edit { p ->
            val list = parseBriefTasks(p[KEY_BRIEF_TASKS].orEmpty()).map { item ->
                if (item.id == id) item.copy(done = !item.done, createdDate = today) else item
            }
            p[KEY_BRIEF_TASKS] = serializeBriefTasks(list)
        }
    }

    suspend fun deleteBriefTask(id: String) {
        dataStore.edit { p ->
            val list = parseBriefTasks(p[KEY_BRIEF_TASKS].orEmpty()).filterNot { it.id == id }
            p[KEY_BRIEF_TASKS] = serializeBriefTasks(list)
        }
    }

    private fun parseBriefTasks(raw: String): List<com.kakao.taxi.data.model.BriefTaskItem> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val title = o.optString("title", "").trim()
                if (title.isBlank()) return@mapNotNull null
                com.kakao.taxi.data.model.BriefTaskItem(
                    id = o.optString("id", "t-$i"),
                    title = title,
                    done = o.optBoolean("done", false),
                    createdDate = o.optString("date", ""),
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun serializeBriefTasks(tasks: List<com.kakao.taxi.data.model.BriefTaskItem>): String {
        val arr = JSONArray()
        tasks.forEach { t ->
            arr.put(
                JSONObject().apply {
                    put("id", t.id)
                    put("title", t.title)
                    put("done", t.done)
                    put("date", t.createdDate)
                }
            )
        }
        return arr.toString()
    }

    // ── News interests (topics + custom keywords) ────────────────────────

    val newsInterests: Flow<com.kakao.taxi.data.model.NewsInterestsConfig> = dataStore.data.map { prefs ->
        val customized = prefs[KEY_NEWS_INTEREST_CUSTOMIZED] ?: false
        val topics = if (customized) {
            prefs[KEY_NEWS_INTEREST_TOPICS] ?: emptySet()
        } else {
            com.kakao.taxi.data.model.NewsInterestTopic.defaultEnabledKeys
        }
        val custom = parseStringList(prefs[KEY_NEWS_CUSTOM_TOPICS].orEmpty())
        com.kakao.taxi.data.model.NewsInterestsConfig(
            selectedTopics = topics,
            customTopics = custom,
        )
    }

    suspend fun toggleNewsInterestTopic(topicKey: String) {
        dataStore.edit { p ->
            val current = if (p[KEY_NEWS_INTEREST_CUSTOMIZED] == true) {
                (p[KEY_NEWS_INTEREST_TOPICS] ?: emptySet()).toMutableSet()
            } else {
                com.kakao.taxi.data.model.NewsInterestTopic.defaultEnabledKeys.toMutableSet()
            }
            if (topicKey in current) current.remove(topicKey) else current.add(topicKey)
            p[KEY_NEWS_INTEREST_CUSTOMIZED] = true
            p[KEY_NEWS_INTEREST_TOPICS] = current
        }
    }

    suspend fun addCustomNewsTopic(rawTopic: String) {
        val clean = rawTopic.trim().replace(Regex("\\s+"), " ").take(40)
        if (clean.isBlank()) return
        dataStore.edit { p ->
            val list = parseStringList(p[KEY_NEWS_CUSTOM_TOPICS].orEmpty()).toMutableList()
            if (list.none { it.equals(clean, ignoreCase = true) }) {
                list.add(0, clean)
            }
            p[KEY_NEWS_CUSTOM_TOPICS] = serializeStringList(list.take(15))
        }
    }

    suspend fun removeCustomNewsTopic(topic: String) {
        dataStore.edit { p ->
            val list = parseStringList(p[KEY_NEWS_CUSTOM_TOPICS].orEmpty())
                .filterNot { it.equals(topic, ignoreCase = true) }
            p[KEY_NEWS_CUSTOM_TOPICS] = serializeStringList(list)
        }
    }

    suspend fun resetNewsInterestsToDefault() {
        dataStore.edit { p ->
            p[KEY_NEWS_INTEREST_CUSTOMIZED] = false
            p[KEY_NEWS_INTEREST_TOPICS] = com.kakao.taxi.data.model.NewsInterestTopic.defaultEnabledKeys
            p[KEY_NEWS_CUSTOM_TOPICS] = "[]"
        }
    }

    private fun parseStringList(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                arr.optString(i, "").trim().takeIf { it.isNotBlank() }
            }
        }.getOrDefault(emptyList())
    }

    private fun serializeStringList(items: List<String>): String {
        val arr = JSONArray()
        items.forEach { arr.put(it) }
        return arr.toString()
    }

    // ── Spotify & YouTube Accounts (OAuth PKCE + Taste/Channels) ─────────

    val mediaAccounts: Flow<com.kakao.taxi.data.model.MediaAccountsState> = dataStore.data.map { prefs ->
        val spotify = com.kakao.taxi.data.model.SpotifyAccountState(
            clientId = prefs[KEY_SPOTIFY_CLIENT_ID].orEmpty(),
            accessToken = prefs[KEY_SPOTIFY_ACCESS_TOKEN].orEmpty(),
            refreshToken = prefs[KEY_SPOTIFY_REFRESH_TOKEN].orEmpty(),
            expiresAtMs = prefs[KEY_SPOTIFY_EXPIRES_AT] ?: 0L,
            displayName = prefs[KEY_SPOTIFY_DISPLAY_NAME].orEmpty(),
            favoriteArtists = parseStringList(prefs[KEY_SPOTIFY_FAV_ARTISTS].orEmpty()),
            favoritePlaylists = parseStringList(prefs[KEY_SPOTIFY_FAV_PLAYLISTS].orEmpty()),
        )
        val youtube = com.kakao.taxi.data.model.YouTubeAccountState(
            clientId = prefs[KEY_YOUTUBE_CLIENT_ID].orEmpty(),
            accessToken = prefs[KEY_YOUTUBE_ACCESS_TOKEN].orEmpty(),
            refreshToken = prefs[KEY_YOUTUBE_REFRESH_TOKEN].orEmpty(),
            expiresAtMs = prefs[KEY_YOUTUBE_EXPIRES_AT] ?: 0L,
            channelTitle = prefs[KEY_YOUTUBE_CHANNEL_TITLE].orEmpty(),
            channels = parseYouTubeChannels(prefs[KEY_YOUTUBE_CHANNELS].orEmpty()),
        )
        com.kakao.taxi.data.model.MediaAccountsState(spotify = spotify, youtube = youtube)
    }

    suspend fun setSpotifyClientId(clientId: String) {
        dataStore.edit { p -> p[KEY_SPOTIFY_CLIENT_ID] = clientId.trim() }
    }

    suspend fun saveSpotifyTokens(
        accessToken: String,
        refreshToken: String?,
        expiresAtMs: Long,
        displayName: String? = null,
    ) {
        dataStore.edit { p ->
            p[KEY_SPOTIFY_ACCESS_TOKEN] = accessToken
            if (!refreshToken.isNullOrBlank()) p[KEY_SPOTIFY_REFRESH_TOKEN] = refreshToken
            p[KEY_SPOTIFY_EXPIRES_AT] = expiresAtMs
            if (!displayName.isNullOrBlank()) p[KEY_SPOTIFY_DISPLAY_NAME] = displayName
        }
    }

    suspend fun disconnectSpotify() {
        dataStore.edit { p ->
            p.remove(KEY_SPOTIFY_ACCESS_TOKEN)
            p.remove(KEY_SPOTIFY_REFRESH_TOKEN)
            p.remove(KEY_SPOTIFY_EXPIRES_AT)
            p.remove(KEY_SPOTIFY_DISPLAY_NAME)
        }
    }

    suspend fun addSpotifyFavoriteArtist(artist: String) {
        val clean = artist.trim().replace(Regex("\\s+"), " ").take(50)
        if (clean.isBlank()) return
        dataStore.edit { p ->
            val list = parseStringList(p[KEY_SPOTIFY_FAV_ARTISTS].orEmpty()).toMutableList()
            if (list.none { it.equals(clean, ignoreCase = true) }) list.add(0, clean)
            p[KEY_SPOTIFY_FAV_ARTISTS] = serializeStringList(list.take(20))
        }
    }

    suspend fun removeSpotifyFavoriteArtist(artist: String) {
        dataStore.edit { p ->
            val list = parseStringList(p[KEY_SPOTIFY_FAV_ARTISTS].orEmpty())
                .filterNot { it.equals(artist, ignoreCase = true) }
            p[KEY_SPOTIFY_FAV_ARTISTS] = serializeStringList(list)
        }
    }

    suspend fun addSpotifyFavoritePlaylist(url: String) {
        val clean = url.trim().take(200)
        if (clean.isBlank()) return
        dataStore.edit { p ->
            val list = parseStringList(p[KEY_SPOTIFY_FAV_PLAYLISTS].orEmpty()).toMutableList()
            if (list.none { it.equals(clean, ignoreCase = true) }) list.add(0, clean)
            p[KEY_SPOTIFY_FAV_PLAYLISTS] = serializeStringList(list.take(10))
        }
    }

    suspend fun removeSpotifyFavoritePlaylist(url: String) {
        dataStore.edit { p ->
            val list = parseStringList(p[KEY_SPOTIFY_FAV_PLAYLISTS].orEmpty())
                .filterNot { it.equals(url, ignoreCase = true) }
            p[KEY_SPOTIFY_FAV_PLAYLISTS] = serializeStringList(list)
        }
    }

    suspend fun setYouTubeClientId(clientId: String) {
        dataStore.edit { p -> p[KEY_YOUTUBE_CLIENT_ID] = clientId.trim() }
    }

    suspend fun saveYouTubeTokens(
        accessToken: String,
        refreshToken: String?,
        expiresAtMs: Long,
        channelTitle: String? = null,
    ) {
        dataStore.edit { p ->
            p[KEY_YOUTUBE_ACCESS_TOKEN] = accessToken
            if (!refreshToken.isNullOrBlank()) p[KEY_YOUTUBE_REFRESH_TOKEN] = refreshToken
            p[KEY_YOUTUBE_EXPIRES_AT] = expiresAtMs
            if (!channelTitle.isNullOrBlank()) p[KEY_YOUTUBE_CHANNEL_TITLE] = channelTitle
        }
    }

    suspend fun mergeYouTubeChannels(newChannels: List<com.kakao.taxi.data.model.YouTubeChannelRef>, replaceOAuth: Boolean = false) {
        dataStore.edit { p ->
            val existing = parseYouTubeChannels(p[KEY_YOUTUBE_CHANNELS].orEmpty())
            val kept = if (replaceOAuth) existing.filterNot { it.fromOAuth } else existing
            val merged = (newChannels + kept)
                .distinctBy { it.channelId }
                .take(30)
            p[KEY_YOUTUBE_CHANNELS] = serializeYouTubeChannels(merged)
        }
    }

    suspend fun removeYouTubeChannel(channelId: String) {
        dataStore.edit { p ->
            val kept = parseYouTubeChannels(p[KEY_YOUTUBE_CHANNELS].orEmpty())
                .filterNot { it.channelId == channelId }
            p[KEY_YOUTUBE_CHANNELS] = serializeYouTubeChannels(kept)
        }
    }

    suspend fun disconnectYouTube() {
        dataStore.edit { p ->
            p.remove(KEY_YOUTUBE_ACCESS_TOKEN)
            p.remove(KEY_YOUTUBE_REFRESH_TOKEN)
            p.remove(KEY_YOUTUBE_EXPIRES_AT)
            p.remove(KEY_YOUTUBE_CHANNEL_TITLE)
            val manualOnly = parseYouTubeChannels(p[KEY_YOUTUBE_CHANNELS].orEmpty()).filterNot { it.fromOAuth }
            p[KEY_YOUTUBE_CHANNELS] = serializeYouTubeChannels(manualOnly)
        }
    }

    private fun parseYouTubeChannels(raw: String): List<com.kakao.taxi.data.model.YouTubeChannelRef> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val id = o.optString("id", "").trim()
                val title = o.optString("title", "").trim()
                if (id.isBlank()) return@mapNotNull null
                com.kakao.taxi.data.model.YouTubeChannelRef(
                    channelId = id,
                    title = title.ifBlank { id },
                    handle = o.optString("handle", ""),
                    fromOAuth = o.optBoolean("oauth", false),
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun serializeYouTubeChannels(channels: List<com.kakao.taxi.data.model.YouTubeChannelRef>): String {
        val arr = JSONArray()
        channels.forEach { ch ->
            arr.put(
                JSONObject().apply {
                    put("id", ch.channelId)
                    put("title", ch.title)
                    if (ch.handle.isNotBlank()) put("handle", ch.handle)
                    if (ch.fromOAuth) put("oauth", true)
                }
            )
        }
        return arr.toString()
    }

    private fun serializeCustomCards(cards: List<CustomBriefCard>): String {
        val arr = JSONArray()
        cards.forEach { c ->
            arr.put(
                JSONObject().apply {
                    put("id", c.id)
                    put("title", c.title)
                    put("leadText", c.leadText)
                    put("body", c.body)
                    put("schedule", c.schedule.key)
                    if (c.actionUrl.isNotBlank()) put("actionUrl", c.actionUrl)
                }
            )
        }
        return arr.toString()
    }
}
