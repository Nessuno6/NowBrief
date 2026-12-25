package com.kakao.taxi.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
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

enum class WidgetColorMode(val key: String, val label: String) {
    MATCH_PHONE("match_phone", "Match phone setting"),
    LIGHT("light", "Light"),
    DARK("dark", "Dark"),
    ;

    fun next(): WidgetColorMode = when (this) {
        MATCH_PHONE -> LIGHT
        LIGHT -> DARK
        DARK -> MATCH_PHONE
    }

    companion object {
        fun fromKey(key: String?): WidgetColorMode =
            entries.firstOrNull { it.key == key } ?: MATCH_PHONE
    }
}

data class WidgetStyleConfig(
    val backgroundEnabled: Boolean = true,
    val dynamicColor: Boolean = true,
    val opacity: Float = 1.0f,
    val colorMode: WidgetColorMode = WidgetColorMode.MATCH_PHONE,
)

data class NowBriefWidgetSnapshot(
    val vibe: String = "Get today's highlights",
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
    val highlightTitle: String = "Get today's highlights",
    val highlightSub: String = "Tap to open NowBrief",
    val updatedAtMs: Long = 0L,
)

object NowBriefWidgetCache {
    private const val PREFS = "nowbrief_widget_cache"

    fun saveStyleConfig(context: Context, appWidgetId: Int, cfg: WidgetStyleConfig) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("cfg_${appWidgetId}_bg", cfg.backgroundEnabled)
            .putBoolean("cfg_${appWidgetId}_dyn", cfg.dynamicColor)
            .putFloat("cfg_${appWidgetId}_op", cfg.opacity.coerceIn(0f, 1f))
            .putString("cfg_${appWidgetId}_col", cfg.colorMode.key)
            .apply()
    }

    fun loadStyleConfig(context: Context, appWidgetId: Int): WidgetStyleConfig {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return WidgetStyleConfig(
            backgroundEnabled = sp.getBoolean("cfg_${appWidgetId}_bg", true),
            dynamicColor = sp.getBoolean("cfg_${appWidgetId}_dyn", true),
            opacity = sp.getFloat("cfg_${appWidgetId}_op", 1.0f).coerceIn(0f, 1f),
            colorMode = WidgetColorMode.fromKey(sp.getString("cfg_${appWidgetId}_col", null)),
        )
    }

    fun deleteStyleConfig(context: Context, appWidgetId: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove("cfg_${appWidgetId}_bg")
            .remove("cfg_${appWidgetId}_dyn")
            .remove("cfg_${appWidgetId}_op")
            .remove("cfg_${appWidgetId}_col")
            .apply()
    }

    fun saveFromBriefState(
        context: Context,
        state: BriefState,
        enabledCategories: Set<String> = BriefCategory.defaultEnabledKeys,
        health: com.kakao.taxi.data.repository.HealthConnectRepository.HealthSnapshot? = null,
    ) {
        val relevant = BriefRelevanceEngine.selectRelevantCards(
            state = state,
            health = health,
            enabledCategories = enabledCategories,
            customCards = emptyList(),
        )
        val topInsight = relevant.firstOrNull {
            it !is RelevantBriefCard.Weather &&
                it !is RelevantBriefCard.SystemIntelligenceConnect &&
                it !is RelevantBriefCard.HealthSetup &&
                it !is RelevantBriefCard.WellbeingSetup
        }

        val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        val dayFmt = SimpleDateFormat("EEE HH:mm", Locale.getDefault())
        val dayOnlyFmt = SimpleDateFormat("EEE", Locale.getDefault())

        val (badge, title, sub) = when (topInsight) {
            is RelevantBriefCard.Events -> {
                val ev = topInsight.events.first()
                val isAllDay = BriefRelevanceEngine.isAllDayTimestamp(ev)
                val whenStr = when {
                    ev.timestampMs <= 0L -> ""
                    isAllDay && topInsight.isTomorrowPreview -> "${dayOnlyFmt.format(Date(ev.timestampMs))} · All day"
                    isAllDay -> "All day"
                    topInsight.isTomorrowPreview -> dayFmt.format(Date(ev.timestampMs))
                    else -> timeFmt.format(Date(ev.timestampMs))
                }
                val badgeText = when {
                    topInsight.imminentMinutes != null -> "IN ${topInsight.imminentMinutes}M"
                    topInsight.isTomorrowPreview -> "TOMORROW"
                    else -> "UP NEXT"
                }
                Triple(badgeText, ev.title, whenStr.ifBlank { topInsight.leadSentence })
            }
            is RelevantBriefCard.NextAlarm -> {
                if (topInsight.isSet && topInsight.triggerTimeMs > 0L) {
                    Triple("ALARM", "Next alarm · ${timeFmt.format(Date(topInsight.triggerTimeMs))}", topInsight.leadSentence)
                } else {
                    Triple("ALARM", "No alarm set", "Tap to open Clock")
                }
            }
            is RelevantBriefCard.Sleep -> {
                val h = topInsight.breakdown.actualMinutes / 60
                val m = topInsight.breakdown.actualMinutes % 60
                val score = topInsight.breakdown.officialSleepScore
                val titleStr = if (score != null) "Sleep score · $score" else "${h}h ${m}m sleep"
                val subStr = if (score != null) "${h}h ${m}m · ${topInsight.breakdown.efficiency}% efficiency" else "${topInsight.breakdown.efficiency}% efficiency"
                Triple("SLEEP", titleStr, subStr)
            }
            is RelevantBriefCard.Energy -> {
                val eScore = topInsight.health.energyScore
                val steps = topInsight.health.steps.takeIf { it > 0L }
                val hr = topInsight.health.heartRate?.latestBpm
                val t = when {
                    eScore != null -> "Energy score · $eScore"
                    steps != null -> "%,d steps".format(steps)
                    else -> "Health & energy"
                }
                val s = buildList {
                    if (eScore != null && steps != null) add("%,d steps".format(steps))
                    hr?.let { add("$it bpm") }
                }.joinToString(" · ").ifBlank { "Samsung Health" }
                Triple("HEALTH", t, s)
            }
            is RelevantBriefCard.FocusAndTasks -> {
                val goal = topInsight.focus?.goal?.ifBlank { null }
                    ?: topInsight.tasks.firstOrNull { !it.done }?.title
                    ?: "Daily focus"
                Triple("FOCUS", goal, topInsight.leadSentence)
            }
            is RelevantBriefCard.DeviceBatteries -> {
                val lowBes = topInsight.besDevices.minByOrNull { it.percent }
                val lowBt = topInsight.btWearables.minByOrNull { it.batteryPercent }
                when {
                    lowBes != null -> Triple("BATTERY", "${lowBes.deviceName} · ${lowBes.percent}%", if (lowBes.charging) "Charging" else "Charge soon")
                    lowBt != null -> Triple("WEARABLE", "${lowBt.deviceName} · ${lowBt.batteryPercent}%", "Battery low")
                    else -> Triple("DEVICES", "Connected batteries", "Grant BES access")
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
                Triple("WELLBEING", dur, wb.topApps.firstOrNull()?.appName ?: "Screen time")
            }
            is RelevantBriefCard.News -> {
                val first = state.news.firstOrNull { it.category != "System" }
                if (first != null) Triple(first.source.uppercase().take(12), first.title, first.source)
                else Triple("NEWS", "Top headlines", "Tap to read")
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
                    "↑${w.highTemp.roundToInt()}° / ↓${w.lowTemp.roundToInt()}°",
                )
            }
        }

        val w = state.weather
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("vibe", state.summary.greeting.ifBlank { "Get today's highlights" })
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
            vibe = sp.getString("vibe", null).orEmpty().ifBlank { "Get today's highlights" },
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
            highlightTitle = sp.getString("title", null).orEmpty().ifBlank { "Get today's highlights" },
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

        updateProvider(context, mgr, NowBriefBannerWidgetProvider::class.java) { id ->
            buildBannerViews(context, snap, NowBriefWidgetCache.loadStyleConfig(context, id))
        }
        updateProvider(context, mgr, NowBriefCompactWidgetProvider::class.java) { id ->
            buildCompactViews(context, snap, NowBriefWidgetCache.loadStyleConfig(context, id))
        }
        updateProvider(context, mgr, NowBriefExpandedWidgetProvider::class.java) { id ->
            buildExpandedViews(context, snap, NowBriefWidgetCache.loadStyleConfig(context, id))
        }
    }

    fun updateSingleWidget(context: Context, appWidgetId: Int) {
        val mgr = AppWidgetManager.getInstance(context)
        val info = mgr.getAppWidgetInfo(appWidgetId) ?: return
        val snap = NowBriefWidgetCache.load(context)
        val cfg = NowBriefWidgetCache.loadStyleConfig(context, appWidgetId)
        val clsName = info.provider.className
        val views = when {
            clsName.endsWith("NowBriefBannerWidgetProvider") -> buildBannerViews(context, snap, cfg)
            clsName.endsWith("NowBriefExpandedWidgetProvider") -> buildExpandedViews(context, snap, cfg)
            else -> buildCompactViews(context, snap, cfg)
        }
        mgr.updateAppWidget(appWidgetId, views)
    }

    private fun updateProvider(
        context: Context,
        mgr: AppWidgetManager,
        cls: Class<out AppWidgetProvider>,
        builder: (Int) -> RemoteViews,
    ) {
        val ids = mgr.getAppWidgetIds(ComponentName(context, cls))
        ids.forEach { id -> mgr.updateAppWidget(id, builder(id)) }
    }

    fun isDarkForConfig(context: Context, cfg: WidgetStyleConfig, moment: BriefMoment): Boolean {
        val sysNight = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        return when (cfg.colorMode) {
            WidgetColorMode.LIGHT -> false
            WidgetColorMode.DARK -> true
            WidgetColorMode.MATCH_PHONE -> sysNight || (cfg.dynamicColor && moment == BriefMoment.NIGHT)
        }
    }

    fun gradientColorsFor(cfg: WidgetStyleConfig, moment: BriefMoment, isDark: Boolean): IntArray {
        if (!cfg.dynamicColor) {
            return if (isDark) intArrayOf(0xFF1F222C.toInt(), 0xFF1A1D26.toInt())
            else intArrayOf(0xFFFCFCFF.toInt(), 0xFFF5F6FA.toInt())
        }
        return if (isDark) {
            when (moment) {
                BriefMoment.MORNING -> intArrayOf(0xFF163336.toInt(), 0xFF182A3E.toInt(), 0xFF123034.toInt())
                BriefMoment.AFTERNOON -> intArrayOf(0xFF163038.toInt(), 0xFF1A2942.toInt(), 0xFF132D36.toInt())
                BriefMoment.EVENING -> intArrayOf(0xFF2E1E32.toInt(), 0xFF211E3D.toInt(), 0xFF142138.toInt())
                BriefMoment.NIGHT -> intArrayOf(0xFF141B30.toInt(), 0xFF1C203D.toInt(), 0xFF101728.toInt())
            }
        } else {
            // Exact One UI 9 Now Brief soft sage-mint -> aqua-teal pastel gradients!
            when (moment) {
                BriefMoment.MORNING -> intArrayOf(0xFFE5EDD3.toInt(), 0xFFD2EBD9.toInt(), 0xFFB0E8DC.toInt())
                BriefMoment.AFTERNOON -> intArrayOf(0xFFDCEBD7.toInt(), 0xFFCCEADC.toInt(), 0xFFADE5DF.toInt())
                BriefMoment.EVENING -> intArrayOf(0xFFF3E2DA.toInt(), 0xFFE3DAF2.toInt(), 0xFFC8E0F4.toInt())
                BriefMoment.NIGHT -> intArrayOf(0xFF182038.toInt(), 0xFF222546.toInt(), 0xFF151C30.toInt())
            }
        }
    }

    private fun renderBackgroundBitmap(
        context: Context,
        widthDp: Int,
        heightDp: Int,
        cfg: WidgetStyleConfig,
        moment: BriefMoment,
        isDark: Boolean,
    ): Bitmap {
        // Keep bitmap compact (< 300 KB) so Binder RemoteViews IPC never hits TransactionTooLargeException
        val scale = 1.25f
        val w = (widthDp * scale).roundToInt().coerceIn(80, 420)
        val h = (heightDp * scale).roundToInt().coerceIn(56, 260)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        if (!cfg.backgroundEnabled || cfg.opacity <= 0.01f) return bmp

        val canvas = Canvas(bmp)
        val radius = 26f * scale
        val rect = RectF(0f, 0f, w.toFloat(), h.toFloat())
        val colors = gradientColorsFor(cfg, moment, isDark)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), colors, null, Shader.TileMode.CLAMP)
            alpha = (cfg.opacity.coerceIn(0f, 1f) * 255f).roundToInt()
        }
        canvas.drawRoundRect(rect, radius, radius, paint)
        return bmp
    }

    private fun inkColors(cfg: WidgetStyleConfig, isDark: Boolean): Pair<Int, Int> {
        val useLightText = isDark || !cfg.backgroundEnabled || cfg.opacity < 0.35f
        return if (useLightText) {
            0xFFFAFAFC.toInt() to 0xCCFAFAFC.toInt()
        } else {
            0xFF141820.toInt() to 0xBD141820.toInt()
        }
    }

    private fun momentTitle(moment: BriefMoment): String = when (moment) {
        BriefMoment.MORNING -> "Now brief"
        BriefMoment.AFTERNOON -> "Now brief"
        BriefMoment.EVENING -> "Evening brief"
        BriefMoment.NIGHT -> "Night brief"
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

    fun buildCompactViews(context: Context, snap: NowBriefWidgetSnapshot, cfg: WidgetStyleConfig): RemoteViews {
        val moment = BriefMoment.fromHour(Calendar.getInstance().get(Calendar.HOUR_OF_DAY))
        val isDark = isDarkForConfig(context, cfg, moment)
        val (primaryInk, secondaryInk) = inkColors(cfg, isDark)

        val views = RemoteViews(context.packageName, R.layout.widget_now_brief_2x2)
        views.setImageViewBitmap(
            R.id.widget_bg_image,
            renderBackgroundBitmap(context, 180, 180, cfg, moment, isDark),
        )
        views.setTextViewText(R.id.widget_title, momentTitle(moment))
        views.setTextColor(R.id.widget_title, primaryInk)

        val sub = if (snap.vibe.isNotBlank()) snap.vibe else "Get today's highlights"
        views.setTextViewText(R.id.widget_subtitle, sub)
        views.setTextColor(R.id.widget_subtitle, secondaryInk)

        views.setOnClickPendingIntent(R.id.widget_root, openAppPendingIntent(context, 202))
        return views
    }

    fun buildBannerViews(context: Context, snap: NowBriefWidgetSnapshot, cfg: WidgetStyleConfig): RemoteViews {
        val moment = BriefMoment.fromHour(Calendar.getInstance().get(Calendar.HOUR_OF_DAY))
        val isDark = isDarkForConfig(context, cfg, moment)
        val (primaryInk, secondaryInk) = inkColors(cfg, isDark)

        val views = RemoteViews(context.packageName, R.layout.widget_now_brief_4x1)
        views.setImageViewBitmap(
            R.id.widget_bg_image,
            renderBackgroundBitmap(context, 320, 74, cfg, moment, isDark),
        )
        views.setTextViewText(R.id.widget_title, momentTitle(moment))
        views.setTextColor(R.id.widget_title, primaryInk)

        val sub = if (snap.highlightBadge != "WEATHER" && snap.highlightBadge != "NOW BRIEF") {
            snap.highlightTitle
        } else {
            snap.vibe.ifBlank { "Get today's highlights" }
        }
        views.setTextViewText(R.id.widget_subtitle, sub)
        views.setTextColor(R.id.widget_subtitle, secondaryInk)

        views.setTextViewText(R.id.widget_temp, if (snap.hasWeather) "${snap.tempC}°" else "")
        views.setTextColor(R.id.widget_temp, primaryInk)

        views.setOnClickPendingIntent(R.id.widget_root, openAppPendingIntent(context, 401))
        return views
    }

    fun buildExpandedViews(context: Context, snap: NowBriefWidgetSnapshot, cfg: WidgetStyleConfig): RemoteViews {
        val moment = BriefMoment.fromHour(Calendar.getInstance().get(Calendar.HOUR_OF_DAY))
        val isDark = isDarkForConfig(context, cfg, moment)
        val (primaryInk, secondaryInk) = inkColors(cfg, isDark)
        val useLightText = isDark || !cfg.backgroundEnabled || cfg.opacity < 0.35f

        val views = RemoteViews(context.packageName, R.layout.widget_now_brief_4x2)
        views.setImageViewBitmap(
            R.id.widget_bg_image,
            renderBackgroundBitmap(context, 320, 170, cfg, moment, isDark),
        )
        views.setInt(
            R.id.widget_highlight_pill,
            "setBackgroundResource",
            if (useLightText) R.drawable.nb_widget_tile_dark else R.drawable.nb_widget_tile_light,
        )

        val tempHeader = if (snap.hasWeather) {
            listOf("${snap.tempC}°", snap.city).filter { it.isNotBlank() }.joinToString(" · ")
        } else ""
        views.setTextViewText(R.id.widget_temp, tempHeader)
        views.setTextColor(R.id.widget_temp, secondaryInk)

        views.setTextViewText(R.id.widget_title, momentTitle(moment))
        views.setTextColor(R.id.widget_title, primaryInk)
        views.setTextViewText(R.id.widget_subtitle, snap.vibe.ifBlank { "Get today's highlights" })
        views.setTextColor(R.id.widget_subtitle, secondaryInk)

        views.setTextViewText(R.id.widget_card_title, snap.highlightTitle)
        views.setTextColor(R.id.widget_card_title, primaryInk)
        views.setTextViewText(R.id.widget_card_sub, snap.highlightSub)
        views.setTextColor(R.id.widget_card_sub, secondaryInk)

        views.setOnClickPendingIntent(R.id.widget_root, openAppPendingIntent(context, 402))
        return views
    }
}

abstract class BaseNowBriefWidgetProvider : AppWidgetProvider(), KoinComponent {
    private val briefRepository: NowBriefRepository by inject()

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { id -> NowBriefWidgetUpdater.updateSingleWidget(context, id) }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        appWidgetIds.forEach { id -> NowBriefWidgetCache.deleteStyleConfig(context, id) }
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
