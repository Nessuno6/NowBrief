package com.kakao.taxi.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.widget.RemoteViews
import com.kakao.taxi.MainActivity
import com.kakao.taxi.R
import com.kakao.taxi.data.BriefMoment
import com.kakao.taxi.data.BriefRelevanceEngine
import com.kakao.taxi.data.RelevantBriefCard
import com.kakao.taxi.data.model.BriefCategory
import com.kakao.taxi.data.model.BriefState
import com.kakao.taxi.data.repository.NowBriefRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Persists a lightweight snapshot of the latest Now Brief state so all three
 * One UI home-screen widgets (4x1 Banner, 2x2 Compact, 4x2 Expanded) render
 * instantaneously even when the app process is cold.
 */
data class NowBriefWidgetSnapshot(
    val vibe: String = "A calm look at what's ahead.",
    val tempC: Int = 0,
    val highC: Int = 0,
    val lowC: Int = 0,
    val hasWeather: Boolean = false,
    val condition: String = "Clear",
    val city: String = "",
    val tomorrowCondition: String = "",
    val tomorrowHighC: Int? = null,
    val tomorrowLowC: Int? = null,
    val highlightBadge: String = "NOW BRIEF",
    val highlightTitle: String = "Your day at a glance",
    val highlightSub: String = "Tap to open NowBrief",
    val updatedAtMs: Long = 0L,
)

object NowBriefWidgetCache {
    private const val PREFS = "nowbrief_widget_cache"

    fun saveFromBriefState(
        context: Context,
        state: BriefState,
        enabledCategories: Set<String> = BriefCategory.defaultEnabledKeys,
    ) {
        val relevant = BriefRelevanceEngine.selectRelevantCards(
            state = state,
            health = null,
            enabledCategories = enabledCategories,
            customCards = emptyList(),
        )
        val topInsight = relevant.firstOrNull {
            it !is RelevantBriefCard.Weather && it !is RelevantBriefCard.SystemIntelligenceConnect
        }

        val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        val dayFmt = SimpleDateFormat("EEE HH:mm", Locale.getDefault())

        val (badge, title, sub) = when (topInsight) {
            is RelevantBriefCard.Events -> {
                val ev = topInsight.events.first()
                val whenStr = if (ev.timestampMs > 0L) {
                    (if (topInsight.isTomorrowPreview) dayFmt else timeFmt).format(Date(ev.timestampMs))
                } else ""
                val badgeText = when {
                    topInsight.imminentMinutes != null -> "IN ${topInsight.imminentMinutes}M"
                    topInsight.isTomorrowPreview -> "TOMORROW"
                    else -> "UP NEXT"
                }
                val subText = if (topInsight.events.size > 1) {
                    "$whenStr · +${topInsight.events.size - 1} more"
                } else {
                    whenStr.ifBlank { topInsight.leadSentence }
                }
                Triple(badgeText, ev.title, subText)
            }
            is RelevantBriefCard.DeviceBatteries -> {
                val lowBes = topInsight.besDevices.minByOrNull { it.percent }
                val lowBt = topInsight.btWearables.minByOrNull { it.batteryPercent }
                when {
                    lowBes != null -> Triple(
                        "BATTERY",
                        "${lowBes.deviceName} · ${lowBes.percent}%",
                        if (lowBes.charging) "Charging via BES" else "Charge soon",
                    )
                    lowBt != null -> Triple("WEARABLE", "${lowBt.deviceName} · ${lowBt.batteryPercent}%", "Battery low")
                    else -> Triple("DEVICES", "Connected batteries", "Tap to grant BES access")
                }
            }
            is RelevantBriefCard.Travel -> {
                val item = topInsight.items.first()
                Triple("TRAVEL", item.title, item.shortDescription.ifBlank { item.subtitle }.ifBlank { "Upcoming trip" })
            }
            is RelevantBriefCard.DigitalWellbeing -> {
                val wb = state.telemetry.wellbeing
                val mins = if (topInsight.isWeeklyReport) wb.weeklyDailyAverageMinutes else wb.totalMinutesToday
                val dur = if (mins >= 60) "${mins / 60} h ${mins % 60} m" else "$mins m"
                val topApp = wb.topApps.firstOrNull()?.let { "${it.appName} (${it.minutes}m)" } ?: "Screen time"
                Triple(if (topInsight.isWeeklyReport) "WEEKLY" else "WELLBEING", dur, topApp)
            }
            is RelevantBriefCard.News -> {
                val first = state.news.firstOrNull { it.category != "System" }
                if (first != null) {
                    Triple(first.source.uppercase().take(12), first.title, first.sourceDomain.ifBlank { first.publishedAt })
                } else {
                    Triple("NEWS", "Top headlines", "Tap to read")
                }
            }
            is RelevantBriefCard.Music -> {
                val m = state.summary.music
                if (m != null) Triple("SPOTIFY", m.title, m.artist)
                else Triple("SPOTIFY", "Music pick", "Tap to listen")
            }
            else -> {
                val w = state.weather
                Triple(
                    "WEATHER",
                    "${w.condition} · ${w.temperature.roundToInt()}°",
                    w.cityName.ifBlank { "Tap to open brief" },
                )
            }
        }

        val w = state.weather
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("vibe", state.summary.greeting.ifBlank { "A calm look at what's ahead." })
            .putInt("temp_c", w.temperature.roundToInt())
            .putInt("high_c", w.highTemp.roundToInt())
            .putInt("low_c", w.lowTemp.roundToInt())
            .putBoolean("has_weather", w.cityName.isNotBlank() && w.cityName != "Unknown")
            .putString("condition", w.condition)
            .putString("city", w.cityName)
            .putString("tomorrow_cond", w.tomorrowCondition)
            .putInt("tomorrow_high", w.tomorrowHighTemp?.roundToInt() ?: Int.MIN_VALUE)
            .putInt("tomorrow_low", w.tomorrowLowTemp?.roundToInt() ?: Int.MIN_VALUE)
            .putString("badge", badge)
            .putString("title", title)
            .putString("sub", sub)
            .putLong("updated_ms", System.currentTimeMillis())
            .apply()
    }

    fun load(context: Context): NowBriefWidgetSnapshot {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val tHi = sp.getInt("tomorrow_high", Int.MIN_VALUE)
        val tLo = sp.getInt("tomorrow_low", Int.MIN_VALUE)
        return NowBriefWidgetSnapshot(
            vibe = sp.getString("vibe", null).orEmpty().ifBlank { "A calm look at what's ahead." },
            tempC = sp.getInt("temp_c", 0),
            highC = sp.getInt("high_c", 0),
            lowC = sp.getInt("low_c", 0),
            hasWeather = sp.getBoolean("has_weather", false),
            condition = sp.getString("condition", null).orEmpty().ifBlank { "Clear" },
            city = sp.getString("city", null).orEmpty(),
            tomorrowCondition = sp.getString("tomorrow_cond", null).orEmpty(),
            tomorrowHighC = tHi.takeIf { it != Int.MIN_VALUE },
            tomorrowLowC = tLo.takeIf { it != Int.MIN_VALUE },
            highlightBadge = sp.getString("badge", null).orEmpty().ifBlank { "NOW BRIEF" },
            highlightTitle = sp.getString("title", null).orEmpty().ifBlank { "Your day at a glance" },
            highlightSub = sp.getString("sub", null).orEmpty().ifBlank { "Tap to open NowBrief" },
            updatedAtMs = sp.getLong("updated_ms", 0L),
        )
    }
}

object NowBriefWidgetUpdater {
    const val ACTION_REFRESH_WIDGET = "com.kakao.taxi.widget.ACTION_REFRESH_WIDGET"

    fun updateAll(context: Context) {
        val mgr = AppWidgetManager.getInstance(context)
        val snap = NowBriefWidgetCache.load(context)

        updateProvider(context, mgr, NowBriefBannerWidgetProvider::class.java) { buildBannerViews(context, snap) }
        updateProvider(context, mgr, NowBriefCompactWidgetProvider::class.java) { buildCompactViews(context, snap) }
        updateProvider(context, mgr, NowBriefExpandedWidgetProvider::class.java) { buildExpandedViews(context, snap) }
    }

    private fun updateProvider(
        context: Context,
        mgr: AppWidgetManager,
        cls: Class<out AppWidgetProvider>,
        builder: () -> RemoteViews,
    ) {
        val ids = mgr.getAppWidgetIds(ComponentName(context, cls))
        if (ids.isEmpty()) return
        val views = builder()
        ids.forEach { id -> mgr.updateAppWidget(id, views) }
    }

    private data class WidgetPalette(
        val bgRes: Int,
        val tileRes: Int,
        val primaryText: Int,
        val secondaryText: Int,
        val accentText: Int,
        val momentHeadline: String,
    )

    private fun currentPalette(context: Context): WidgetPalette {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val moment = BriefMoment.fromHour(hour)
        val nightModeFlags = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        val isDarkTheme = nightModeFlags == Configuration.UI_MODE_NIGHT_YES
        val useDarkInkSurface = isDarkTheme || moment == BriefMoment.NIGHT

        val bgRes = when (moment) {
            BriefMoment.MORNING -> R.drawable.nb_widget_bg_morning
            BriefMoment.AFTERNOON -> R.drawable.nb_widget_bg_afternoon
            BriefMoment.EVENING -> R.drawable.nb_widget_bg_evening
            BriefMoment.NIGHT -> R.drawable.nb_widget_bg_night
        }
        val headline = when (moment) {
            BriefMoment.MORNING -> "Morning brief"
            BriefMoment.AFTERNOON -> "Afternoon brief"
            BriefMoment.EVENING -> "Evening brief"
            BriefMoment.NIGHT -> "Night brief"
        }
        return WidgetPalette(
            bgRes = bgRes,
            tileRes = if (useDarkInkSurface) R.drawable.nb_widget_tile_dark else R.drawable.nb_widget_tile_light,
            primaryText = if (useDarkInkSurface) 0xFFFAFAFC.toInt() else 0xFF141820.toInt(),
            secondaryText = if (useDarkInkSurface) 0xB8FAFAFC.toInt() else 0xAD141820.toInt(),
            accentText = if (useDarkInkSurface) 0xFF7CB2FF.toInt() else 0xFF387AFF.toInt(),
            momentHeadline = headline,
        )
    }

    private fun openAppPendingIntent(context: Context, reqCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun refreshPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, NowBriefExpandedWidgetProvider::class.java).apply {
            action = ACTION_REFRESH_WIDGET
        }
        return PendingIntent.getBroadcast(
            context,
            4029,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun buildBannerViews(context: Context, snap: NowBriefWidgetSnapshot): RemoteViews {
        val p = currentPalette(context)
        val views = RemoteViews(context.packageName, R.layout.widget_now_brief_4x1)
        views.setInt(R.id.widget_root, "setBackgroundResource", p.bgRes)
        views.setInt(R.id.widget_weather_pill, "setBackgroundResource", p.tileRes)

        views.setTextViewText(R.id.widget_title, p.momentHeadline)
        views.setTextColor(R.id.widget_title, p.primaryText)

        val bannerSub = if (snap.highlightBadge != "WEATHER" && snap.highlightBadge != "NOW BRIEF") {
            "${snap.highlightTitle} · ${snap.highlightSub}"
        } else {
            snap.vibe
        }
        views.setTextViewText(R.id.widget_subtitle, bannerSub)
        views.setTextColor(R.id.widget_subtitle, p.secondaryText)

        views.setTextViewText(R.id.widget_temp, if (snap.hasWeather) "${snap.tempC}°" else "—")
        views.setTextColor(R.id.widget_temp, p.primaryText)

        views.setOnClickPendingIntent(R.id.widget_root, openAppPendingIntent(context, 401))
        return views
    }

    fun buildCompactViews(context: Context, snap: NowBriefWidgetSnapshot): RemoteViews {
        val p = currentPalette(context)
        val views = RemoteViews(context.packageName, R.layout.widget_now_brief_2x2)
        views.setInt(R.id.widget_root, "setBackgroundResource", p.bgRes)
        views.setInt(R.id.widget_highlight_tile, "setBackgroundResource", p.tileRes)

        views.setTextColor(R.id.widget_moment_label, p.secondaryText)
        views.setTextViewText(R.id.widget_temp, if (snap.hasWeather) "${snap.tempC}°" else "—")
        views.setTextColor(R.id.widget_temp, p.primaryText)

        views.setTextViewText(R.id.widget_title, p.momentHeadline)
        views.setTextColor(R.id.widget_title, p.primaryText)

        views.setTextViewText(R.id.widget_subtitle, snap.vibe)
        views.setTextColor(R.id.widget_subtitle, p.secondaryText)

        views.setTextViewText(R.id.widget_card_title, snap.highlightTitle)
        views.setTextColor(R.id.widget_card_title, p.primaryText)
        views.setTextViewText(R.id.widget_card_sub, snap.highlightSub)
        views.setTextColor(R.id.widget_card_sub, p.secondaryText)

        views.setOnClickPendingIntent(R.id.widget_root, openAppPendingIntent(context, 202))
        return views
    }

    fun buildExpandedViews(context: Context, snap: NowBriefWidgetSnapshot): RemoteViews {
        val p = currentPalette(context)
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val isEveningOrNight = BriefMoment.fromHour(hour).let { it == BriefMoment.EVENING || it == BriefMoment.NIGHT }

        val views = RemoteViews(context.packageName, R.layout.widget_now_brief_4x2)
        views.setInt(R.id.widget_root, "setBackgroundResource", p.bgRes)
        views.setInt(R.id.widget_left_tile, "setBackgroundResource", p.tileRes)
        views.setInt(R.id.widget_right_tile, "setBackgroundResource", p.tileRes)
        views.setInt(R.id.widget_refresh_btn, "setBackgroundResource", p.tileRes)

        views.setTextViewText(R.id.widget_title, p.momentHeadline)
        views.setTextColor(R.id.widget_title, p.primaryText)
        views.setTextViewText(R.id.widget_subtitle, snap.vibe)
        views.setTextColor(R.id.widget_subtitle, p.secondaryText)

        // Left tile: Weather (shifts to tomorrow outlook in Evening/Night when available)
        views.setTextViewText(R.id.widget_temp, if (snap.hasWeather) "${snap.tempC}°" else "—")
        views.setTextColor(R.id.widget_temp, p.primaryText)
        val hiLo = if (isEveningOrNight && snap.tomorrowHighC != null && snap.tomorrowLowC != null) {
            "Tmr ↑${snap.tomorrowHighC}° / ↓${snap.tomorrowLowC}°"
        } else if (snap.hasWeather) {
            "↑${snap.highC}° / ↓${snap.lowC}°"
        } else ""
        views.setTextViewText(R.id.widget_weather_hi_lo, hiLo)
        views.setTextColor(R.id.widget_weather_hi_lo, p.secondaryText)

        val weatherDetail = if (isEveningOrNight && snap.tomorrowCondition.isNotBlank()) {
            "Tomorrow · ${snap.tomorrowCondition}"
        } else {
            listOf(snap.condition, snap.city).filter { it.isNotBlank() }.joinToString(" · ")
        }
        views.setTextViewText(R.id.widget_weather_detail, weatherDetail.ifBlank { "Tap to refresh weather" })
        views.setTextColor(R.id.widget_weather_detail, p.primaryText)

        // Right tile: Top moment-relevant card
        views.setTextViewText(R.id.widget_card_badge, snap.highlightBadge)
        views.setTextColor(R.id.widget_card_badge, p.accentText)
        views.setTextViewText(R.id.widget_card_title, snap.highlightTitle)
        views.setTextColor(R.id.widget_card_title, p.primaryText)
        views.setTextViewText(R.id.widget_card_sub, snap.highlightSub)
        views.setTextColor(R.id.widget_card_sub, p.secondaryText)

        views.setOnClickPendingIntent(R.id.widget_root, openAppPendingIntent(context, 402))
        views.setOnClickPendingIntent(R.id.widget_refresh_btn, refreshPendingIntent(context))
        return views
    }
}

abstract class BaseNowBriefWidgetProvider : AppWidgetProvider(), KoinComponent {
    private val briefRepository: NowBriefRepository by inject()

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        NowBriefWidgetUpdater.updateAll(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            NowBriefWidgetUpdater.ACTION_REFRESH_WIDGET -> {
                val pending = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        briefRepository.refreshAll()
                    } catch (_: Exception) {
                        NowBriefWidgetUpdater.updateAll(context)
                    } finally {
                        pending.finish()
                    }
                }
            }
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED -> NowBriefWidgetUpdater.updateAll(context)
        }
    }
}

class NowBriefBannerWidgetProvider : BaseNowBriefWidgetProvider()
class NowBriefCompactWidgetProvider : BaseNowBriefWidgetProvider()
class NowBriefExpandedWidgetProvider : BaseNowBriefWidgetProvider()
