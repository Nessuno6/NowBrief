package com.kakao.taxi.data.model

import com.kakao.taxi.ai.AiCoreStatus

data class WeatherData(
    val condition: String = "Clear",
    val weatherCode: Int = 0,
    val temperature: Double = 0.0,
    val feelsLike: Double = 0.0,
    val highTemp: Double = 0.0,
    val lowTemp: Double = 0.0,
    val yesterdayHighTemp: Double? = null,
    val tomorrowCondition: String = "",
    val tomorrowHighTemp: Double? = null,
    val tomorrowLowTemp: Double? = null,
    val humidity: Int = 0,
    val windSpeed: Double = 0.0,
    val cityName: String = "Unknown",
    val icon: String = "☀️",
    val uvIndex: Int = 0,
    val visibility: Double = 10.0,
    val rainChance: Int = 0,
    val sunrise: String = "6:00 AM",
    val sunset: String = "6:00 PM",
    val airQualityIndex: Int = 0,
    val airQualityLabel: String = "",
    val airQualityEmoji: String = "🟢",
    val hourlyForecast: List<HourlyWeatherSlot> = emptyList(),
)

data class NewsArticle(
    val title: String,
    val description: String,
    val source: String,
    val url: String,
    val publishedAt: String,
    val category: String = "General",
    val imageUrl: String? = null,
    val sourceDomain: String = "",
    val faviconUrl: String? = null,
)

data class MusicRecommendation(
    val title: String,
    val artist: String,
    val mood: String,
    val thumbnailUrl: String? = null,
    val reason: String,
    val spotifyUri: String = "",
    val spotifyWebUrl: String = "",
    val isPersonalized: Boolean = false,
    val sourceLabel: String = "",
)

data class DailyFocus(
    val goal: String = "",              // AI-generated single focus for the day
    val steps: String = "",             // Actionable micro-steps
    val completed: Boolean = false
)

enum class SiConnectionStatus {
    NOT_INSTALLED,
    PERMISSION_REQUIRED,
    LOCKED_IN_SI,
    CONNECTED,
}

data class SiStats(
    val totalItems: Int = 0,
    val embeddedItems: Int = 0,
    val lastRunMs: Long = 0L,
    val lastRunSummary: String = "",
    val modelSignature: String = "",
)

data class SiContextItem(
    val id: String,
    val type: String,
    val title: String,
    val subtitle: String = "",
    val shortDescription: String = "",
    val bodyText: String = "",
    val tags: String = "",
    val uri: String = "",
    val timestampMs: Long = 0L,
)

data class SystemIntelligenceSnapshot(
    val status: SiConnectionStatus = SiConnectionStatus.NOT_INSTALLED,
    val stats: SiStats? = null,
    val calendarEvents: List<SiContextItem> = emptyList(),
    val recentNotifications: List<SiContextItem> = emptyList(),
    val recentFiles: List<SiContextItem> = emptyList(),
    val recentPhotos: List<SiContextItem> = emptyList(),
    val localLlmReady: Boolean = false,
    val localLlmName: String = "",
    val fetchedAtMs: Long = 0L,
) {
    val hasPersonalContext: Boolean
        get() = calendarEvents.isNotEmpty() || recentNotifications.isNotEmpty() ||
            recentFiles.isNotEmpty() || recentPhotos.isNotEmpty()
}

data class NowBriefSummary(
    val greeting: String = "",
    val weatherSummary: String = "",
    val weatherAdvice: String = "",
    val daySummary: String = "",
    val newsSummary: String = "",
    val personalSummary: String = "",   // On-device AI digest of System Intelligence context
    val musicMood: String = "",
    val tip: String = "",
    val quote: String = "",
    val tips: List<String> = emptyList(),
    val music: MusicRecommendation? = null,
    val focus: DailyFocus? = null       // Daily focus goal
)

data class BriefState(
    val summary: NowBriefSummary = NowBriefSummary(),
    val weather: WeatherData = WeatherData(),
    val news: List<NewsArticle> = emptyList(),
    val siSnapshot: SystemIntelligenceSnapshot = SystemIntelligenceSnapshot(),
    val telemetry: BriefExtendedTelemetry = BriefExtendedTelemetry(),
    val aiCoreStatus: AiCoreStatus = AiCoreStatus(),
    val aiEngineLabel: String = "On-Device AICore",
    val isLoading: Boolean = false,
    val error: String? = null,
    val lastUpdated: Long = 0L
)
