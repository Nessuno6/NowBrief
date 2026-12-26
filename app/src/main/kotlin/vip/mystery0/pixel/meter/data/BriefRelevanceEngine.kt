package com.kakao.taxi.data

import com.kakao.taxi.data.model.BesConnectionStatus
import com.kakao.taxi.data.model.BesDeviceBattery
import com.kakao.taxi.data.model.BriefCategory
import com.kakao.taxi.data.model.BriefState
import com.kakao.taxi.data.model.BriefTaskItem
import com.kakao.taxi.data.model.CustomBriefCard
import com.kakao.taxi.data.model.CustomCardSchedule
import com.kakao.taxi.data.model.DailyFocus
import com.kakao.taxi.data.model.SiConnectionStatus
import com.kakao.taxi.data.model.SiContextItem
import com.kakao.taxi.data.model.WearableBatteryItem
import com.kakao.taxi.data.repository.HealthConnectRepository
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToInt

enum class BriefMoment {
    MORNING,    // 05:00 – 11:59
    AFTERNOON,  // 12:00 – 17:59
    EVENING,    // 18:00 – 21:59
    NIGHT,      // 22:00 – 04:59
    ;

    companion object {
        fun fromHour(hourOfDay: Int): BriefMoment = when (hourOfDay) {
            in 5..11 -> MORNING
            in 12..17 -> AFTERNOON
            in 18..21 -> EVENING
            else -> NIGHT
        }
    }
}

/**
 * Every card carries a dynamic [relevanceScore] (0..100):
 * - 85..100 Urgent (imminent event, severe weather, critical battery <= 20%, active travel < 24h)
 * - 60..84  Timely (sleep, remaining/tomorrow events, weather shift, overnight messages, BES charge check)
 * - 40..59  Routine (energy, wellbeing recap, news, music, today's gallery highlights)
 * - 10..39  Ambient (YouTube unwind, Nano Banana spark, on-this-day memory)
 *
 * Cards marked [dismissibleForToday] can be quietly hidden for the rest of the day.
 */
sealed interface RelevantBriefCard {
    val stableKey: String
    val relevanceScore: Int
    val leadSentence: String
    val dismissibleForToday: Boolean get() = false

    data class Custom(
        val card: CustomBriefCard,
        override val relevanceScore: Int = 92,
    ) : RelevantBriefCard {
        override val stableKey = "custom-${card.id}"
        override val leadSentence = card.leadText
    }

    data class Sleep(
        val breakdown: HealthConnectRepository.SleepStageBreakdown,
        override val leadSentence: String,
        override val relevanceScore: Int = 82,
    ) : RelevantBriefCard {
        override val stableKey = "sleep"
    }

    data class Weather(
        val focusTomorrow: Boolean,
        val isSevereAlert: Boolean = false,
        override val leadSentence: String,
        override val relevanceScore: Int = 78,
    ) : RelevantBriefCard {
        override val stableKey = "weather"
    }

    data class Events(
        val events: List<SiContextItem>,
        val isTomorrowPreview: Boolean,
        val imminentMinutes: Int? = null,
        override val leadSentence: String,
        override val relevanceScore: Int = 80,
    ) : RelevantBriefCard {
        override val stableKey = if (isTomorrowPreview) "events-tomorrow" else "events-today"
    }

    data class Travel(
        val items: List<SiContextItem>,
        override val leadSentence: String = "Here are your upcoming travel details.",
        override val relevanceScore: Int = 86,
    ) : RelevantBriefCard {
        override val stableKey = "travel"
    }

    data class Traffic(
        val note: String,
        val destination: String,
        override val leadSentence: String,
        override val relevanceScore: Int = 74,
    ) : RelevantBriefCard {
        override val stableKey = "traffic"
    }

    data class DeviceBatteries(
        val besDevices: List<BesDeviceBattery>,
        val btWearables: List<WearableBatteryItem>,
        val needsBesPermission: Boolean,
        val needsBesSetup: Boolean,
        override val leadSentence: String,
        override val relevanceScore: Int = 76,
        override val dismissibleForToday: Boolean = needsBesPermission,
    ) : RelevantBriefCard {
        override val stableKey = if (needsBesPermission) "bes-permission" else "device-batteries"
    }

    data class Energy(
        val health: HealthConnectRepository.HealthSnapshot,
        override val leadSentence: String,
        override val relevanceScore: Int = 52,
    ) : RelevantBriefCard {
        override val stableKey = "energy"
    }

    data class DigitalWellbeing(
        val isWeeklyReport: Boolean = false,
        override val leadSentence: String,
        override val relevanceScore: Int = 54,
        override val dismissibleForToday: Boolean = true,
    ) : RelevantBriefCard {
        override val stableKey = if (isWeeklyReport) "wellbeing-weekly" else "wellbeing-daily"
    }

    data class Messages(
        val items: List<SiContextItem>,
        override val leadSentence: String = "Recent messages you might want to check.",
        override val relevanceScore: Int = 70,
    ) : RelevantBriefCard {
        override val stableKey = "messages"
    }

    data class Communication(
        val items: List<SiContextItem>,
        override val leadSentence: String = "Here's what you might have missed.",
        override val relevanceScore: Int = 66,
    ) : RelevantBriefCard {
        override val stableKey = "communication"
    }

    data class SmartHome(
        val items: List<SiContextItem>,
        override val leadSentence: String = "Updates from your smart home.",
        override val relevanceScore: Int = 72,
    ) : RelevantBriefCard {
        override val stableKey = "smarthome"
    }

    data class DeviceHealth(
        val updateAvailable: Boolean = false,
        override val leadSentence: String = "Your device could use quick attention.",
        override val relevanceScore: Int = 68,
    ) : RelevantBriefCard {
        override val stableKey = "device-mgmt"
    }

    data class CarInfo(
        val activeConnection: Boolean = false,
        val advisoryNote: String = "",
        val notifications: List<SiContextItem> = emptyList(),
        override val leadSentence: String = "Your vehicle is ready.",
        override val relevanceScore: Int = 70,
    ) : RelevantBriefCard {
        override val stableKey = "car-info"
    }

    data class Gallery(
        val photos: List<SiContextItem>,
        val isOnThisDay: Boolean = false,
        override val leadSentence: String,
        override val relevanceScore: Int = 44,
        override val dismissibleForToday: Boolean = true,
    ) : RelevantBriefCard {
        override val stableKey = if (isOnThisDay) "gallery-memory" else "gallery-today"
    }

    data class News(
        override val leadSentence: String,
        override val relevanceScore: Int = 48,
        override val dismissibleForToday: Boolean = true,
    ) : RelevantBriefCard {
        override val stableKey = "news"
    }

    data class Music(
        override val leadSentence: String,
        override val relevanceScore: Int = 40,
        override val dismissibleForToday: Boolean = true,
    ) : RelevantBriefCard {
        override val stableKey = "music"
    }

    data class YouTube(
        override val leadSentence: String = "Videos picked for unwinding.",
        override val relevanceScore: Int = 34,
        override val dismissibleForToday: Boolean = true,
    ) : RelevantBriefCard {
        override val stableKey = "youtube"
    }

    data class NanoBanana(
        override val leadSentence: String = "Try creating something new with Nano Banana.",
        override val relevanceScore: Int = 26,
        override val dismissibleForToday: Boolean = true,
    ) : RelevantBriefCard {
        override val stableKey = "nanobanana"
    }

    data class SystemIntelligenceConnect(
        val status: SiConnectionStatus,
        override val leadSentence: String = "Connect System Intelligence for personal reminders.",
        override val relevanceScore: Int = 58,
        override val dismissibleForToday: Boolean = true,
    ) : RelevantBriefCard {
        override val stableKey = "si-connect"
    }

    data class HealthSetup(
        val hcAvailable: Boolean,
        val samsungHealthInstalled: Boolean = false,
        val samsungHealthSdkBundled: Boolean = false,
        val samsungHealthNeedsDevMode: Boolean = false,
        override val leadSentence: String = "Connect Samsung Health or Health Connect to see your Energy Score, sleep, and steps.",
        override val relevanceScore: Int = 62,
        override val dismissibleForToday: Boolean = true,
    ) : RelevantBriefCard {
        override val stableKey = "health-setup"
    }

    data class WellbeingSetup(
        override val leadSentence: String = "Enable Usage Access to track your daily screen time.",
        override val relevanceScore: Int = 46,
        override val dismissibleForToday: Boolean = true,
    ) : RelevantBriefCard {
        override val stableKey = "wellbeing-setup"
    }

    data class NextAlarm(
        val triggerTimeMs: Long,
        val isSet: Boolean,
        val isDndActive: Boolean = false,
        val isBedtimeCheck: Boolean = false,
        override val leadSentence: String,
        override val relevanceScore: Int = 78,
        override val dismissibleForToday: Boolean = false,
    ) : RelevantBriefCard {
        override val stableKey = "next-alarm"
    }

    data class FocusAndTasks(
        val focus: DailyFocus?,
        val tasks: List<BriefTaskItem>,
        val focusCompleted: Boolean = false,
        override val leadSentence: String,
        override val relevanceScore: Int = 64,
        override val dismissibleForToday: Boolean = true,
    ) : RelevantBriefCard {
        override val stableKey = "focus-tasks"
    }

    data class DailyRecap(
        val daySummary: String,
        val personalSummary: String,
        val tips: List<String>,
        val quote: String,
        val isEveningWrapUp: Boolean,
        override val leadSentence: String,
        override val relevanceScore: Int = 56,
        override val dismissibleForToday: Boolean = true,
    ) : RelevantBriefCard {
        override val stableKey = if (isEveningWrapUp) "daily-recap-evening" else "daily-recap"
    }
}

/**
 * Full scored, context-, time-, and device-aware relevance engine for Samsung Now Brief.
 *
 * Evaluates all 18 content categories against:
 * - Current time-of-day moment (Morning / Afternoon / Evening / Night) & day-of-week
 * - Live urgency signals (imminent events, severe weather, critical BES/BT batteries, active car/audio)
 * - Smart horizon windows (expired events dropped; overnight messages/emails surfaced in Morning;
 *   tomorrow's events & weather previewed in Evening/Night; Weekly Wellbeing report on Monday morning / Sunday evening)
 * - Device context (Phone on-the-go vs Tablet lean-back density & boosts)
 * - Calm density budget (all Urgent >= 85 always shown; total capped at 6 on phone / 8 on tablet)
 */
object BriefRelevanceEngine {

    fun selectRelevantCards(
        state: BriefState,
        health: HealthConnectRepository.HealthSnapshot?,
        enabledCategories: Set<String>,
        customCards: List<CustomBriefCard>,
        nowMs: Long = System.currentTimeMillis(),
        hourOfDay: Int = Calendar.getInstance().apply { timeInMillis = nowMs }.get(Calendar.HOUR_OF_DAY),
        dayOfWeek: Int = Calendar.getInstance().apply { timeInMillis = nowMs }.get(Calendar.DAY_OF_WEEK),
        isTablet: Boolean = false,
        dismissedKeysToday: Set<String> = emptySet(),
        hasAppUpdate: Boolean = false,
        tasks: List<BriefTaskItem> = emptyList(),
        focusCompletedToday: Boolean = false,
        dailyStepGoal: Int = 8000,
        hcAvailable: Boolean = false,
        hcPermissionsGranted: Boolean = true,
        samsungHealthInstalled: Boolean = false,
        samsungHealthSdkBundled: Boolean = false,
        samsungHealthConnected: Boolean = false,
        samsungHealthNeedsDevMode: Boolean = false,
    ): List<RelevantBriefCard> {
        val moment = BriefMoment.fromHour(hourOfDay)
        val isWeekend = dayOfWeek == Calendar.SATURDAY || dayOfWeek == Calendar.SUNDAY
        val isMonday = dayOfWeek == Calendar.MONDAY
        val isSunday = dayOfWeek == Calendar.SUNDAY
        val dayBounds = computeDayBounds(nowMs)

        fun isOn(cat: BriefCategory) = cat.key in enabledCategories
        val candidates = mutableListOf<RelevantBriefCard>()

        // ── 1. Custom Cards (scheduled to their active window) ────────────
        customCards
            .filter { matchesCustomSchedule(it.schedule, moment, isWeekend) }
            .forEach { candidates.add(RelevantBriefCard.Custom(it)) }

        // ── 2. Health & Wellness: Sleep Score (Morning ONLY, last night's sleep only) ──
        if (isOn(BriefCategory.HEALTH_WELLNESS) && moment == BriefMoment.MORNING) {
            health?.sleep?.primary
                ?.takeIf { sleep ->
                    sleep.actualMinutes >= 30L && isRecentLastNightSleep(sleep, nowMs)
                }
                ?.let { sleep ->
                    val score = sleep.officialSleepScore ?: health.sleepScore ?: estimateSleepScore(sleep)
                    val lead = when {
                        score >= 85 -> "You slept great — here's your summary."
                        score < 60 -> "Light night of sleep — take it easy today."
                        else -> "Here's a summary of how you slept."
                    }
                    candidates.add(RelevantBriefCard.Sleep(sleep, leadSentence = lead, relevanceScore = 82))
                }
        }

        // ── 3. Events & Tasks (imminent boost, all-day awareness, expired drop, tomorrow preview) ──
        if (isOn(BriefCategory.EVENTS_TASKS)) {
            if (state.siSnapshot.status == SiConnectionStatus.CONNECTED) {
                val allEvents = state.siSnapshot.calendarEvents
                when (moment) {
                    BriefMoment.MORNING, BriefMoment.AFTERNOON -> {
                        val remainingToday = allEvents.filter { ev ->
                            if (isAllDayEvent(ev, dayBounds)) {
                                ev.timestampMs in dayBounds.startOfTodayMs..dayBounds.endOfTodayMs
                            } else {
                                // Drop events that started > 45 minutes ago
                                ev.timestampMs in (nowMs - 45L * 60_000L)..dayBounds.endOfTodayMs
                            }
                        }.sortedBy { it.timestampMs }

                        if (remainingToday.isNotEmpty()) {
                            val nextTimed = remainingToday.firstOrNull { !isAllDayEvent(it, dayBounds) && it.timestampMs >= nowMs }
                            val minsUntil = nextTimed?.let { ((it.timestampMs - nowMs) / 60_000L).toInt() }
                            val isImminent = minsUntil != null && minsUntil in 0..120
                            val n = remainingToday.size
                            val lead = when {
                                isImminent && minsUntil <= 5 -> "Starting now: ${nextTimed.title}."
                                isImminent -> "Coming up in $minsUntil min: ${nextTimed.title}."
                                moment == BriefMoment.MORNING && n == 1 -> "You have 1 event today."
                                moment == BriefMoment.MORNING -> "You have $n events on your schedule today."
                                n == 1 -> "1 event left for today."
                                else -> "$n events left for today."
                            }
                            val score = if (isImminent) 95 else if (moment == BriefMoment.MORNING) 82 else 76
                            candidates.add(
                                RelevantBriefCard.Events(
                                    events = remainingToday,
                                    isTomorrowPreview = false,
                                    imminentMinutes = if (isImminent) minsUntil else null,
                                    leadSentence = lead,
                                    relevanceScore = score,
                                )
                            )
                        }
                    }
                    BriefMoment.EVENING, BriefMoment.NIGHT -> {
                        val remainingTonight = allEvents.filter { ev ->
                            !isAllDayEvent(ev, dayBounds) && ev.timestampMs in (nowMs - 30L * 60_000L)..dayBounds.endOfTodayMs
                        }
                        val tomorrowEvents = allEvents.filter {
                            it.timestampMs in dayBounds.startOfTomorrowMs..dayBounds.endOfTomorrowMs
                        }.sortedBy { it.timestampMs }

                        val combined = (remainingTonight + tomorrowEvents).sortedBy { it.timestampMs }
                        if (combined.isNotEmpty()) {
                            val firstTomorrowTimed = tomorrowEvents.firstOrNull { !isAllDayEvent(it, dayBounds) }
                            val earlyMorningStart = firstTomorrowTimed?.let {
                                val h = Calendar.getInstance().apply { timeInMillis = it.timestampMs }.get(Calendar.HOUR_OF_DAY)
                                val m = Calendar.getInstance().apply { timeInMillis = it.timestampMs }.get(Calendar.MINUTE)
                                if (h in 5..8 || (h == 9 && m <= 30)) {
                                    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(it.timestampMs))
                                } else null
                            }
                            val lead = when {
                                remainingTonight.isNotEmpty() && tomorrowEvents.isEmpty() ->
                                    if (remainingTonight.size == 1) "1 event left tonight." else "${remainingTonight.size} events left tonight."
                                earlyMorningStart != null ->
                                    "Early start tomorrow at $earlyMorningStart — ${firstTomorrowTimed.title}."
                                tomorrowEvents.size == 1 ->
                                    "Don't forget your event tomorrow."
                                else ->
                                    "You have ${tomorrowEvents.size} events coming up tomorrow."
                            }
                            val score = if (earlyMorningStart != null) 84 else 76
                            candidates.add(
                                RelevantBriefCard.Events(
                                    events = combined,
                                    isTomorrowPreview = tomorrowEvents.isNotEmpty(),
                                    leadSentence = lead,
                                    relevanceScore = score,
                                )
                            )
                        }
                    }
                }
            } else if (state.siSnapshot.status == SiConnectionStatus.PERMISSION_REQUIRED ||
                state.siSnapshot.status == SiConnectionStatus.LOCKED_IN_SI
            ) {
                candidates.add(RelevantBriefCard.SystemIntelligenceConnect(state.siSnapshot.status))
            }
        }

        // ── 4. Weather (severe alert boost, afternoon shift check, tomorrow pivot in Evening/Night) ──
        if (isOn(BriefCategory.WEATHER)) {
            val w = state.weather
            val isSevere = w.condition.contains("Storm", true) ||
                w.condition.contains("Thunder", true) ||
                w.condition.contains("Snow", true) ||
                w.rainChance >= 80 ||
                w.highTemp >= 35.0 ||
                w.lowTemp <= 0.0
            val hourlySwing = if (w.hourlyForecast.size >= 2) {
                w.hourlyForecast.maxOf { it.tempC } - w.hourlyForecast.minOf { it.tempC }
            } else 0
            val afternoonShift = w.rainChance >= 40 ||
                w.condition.contains("Rain", true) ||
                w.condition.contains("Fog", true) ||
                hourlySwing >= 5

            val focusTomorrow = moment == BriefMoment.EVENING || moment == BriefMoment.NIGHT
            val lead = when {
                isSevere -> "Check this important weather update."
                focusTomorrow && w.tomorrowCondition.isNotBlank() && w.tomorrowHighTemp != null && w.tomorrowLowTemp != null ->
                    "Tomorrow: ${w.tomorrowCondition.lowercase()}. Highs ${w.tomorrowHighTemp.toInt()}°C and lows ${w.tomorrowLowTemp.toInt()}°C."
                else ->
                    "${w.condition}. Highs up to ${w.highTemp.toInt()}°C and lows around ${w.lowTemp.toInt()}°C."
            }
            val score = when {
                isSevere -> 96
                moment == BriefMoment.MORNING -> 80
                focusTomorrow -> 74
                afternoonShift -> 64
                else -> 46
            }
            candidates.add(
                RelevantBriefCard.Weather(
                    focusTomorrow = focusTomorrow,
                    isSevereAlert = isSevere,
                    leadSentence = lead,
                    relevanceScore = score,
                )
            )
        }

        // ── 5. Travel (48h urgent; 2–7d gentle Evening prep reminder only) ──
        if (isOn(BriefCategory.TRAVEL)) {
            val h24 = 24L * 3_600_000L
            val h48 = 48L * 3_600_000L
            val d7 = 7L * 24L * 3_600_000L
            val imminentTravel = state.telemetry.travelItems.filter {
                it.timestampMs == 0L || it.timestampMs in (nowMs - 2L * 3_600_000L)..(nowMs + h48)
            }
            val weekPrepTravel = if (imminentTravel.isEmpty() && moment == BriefMoment.EVENING) {
                state.telemetry.travelItems.filter { it.timestampMs in (nowMs + h48)..(nowMs + d7) }
            } else emptyList()

            when {
                imminentTravel.isNotEmpty() -> {
                    val within24h = imminentTravel.any { it.timestampMs in nowMs..(nowMs + h24) }
                    val lead = if (within24h) "Your trip is coming up soon — check boarding & check-in."
                    else "Here are your upcoming travel details."
                    candidates.add(RelevantBriefCard.Travel(imminentTravel, lead, relevanceScore = if (within24h) 90 else 82))
                }
                weekPrepTravel.isNotEmpty() -> {
                    candidates.add(
                        RelevantBriefCard.Travel(
                            items = weekPrepTravel,
                            leadSentence = "Trip coming up later this week — good time to prepare.",
                            relevanceScore = 62,
                        )
                    )
                }
            }
        }

        // ── 6. BES Paired Devices & Bluetooth Wearable Battery Alerts ─────
        if (isOn(BriefCategory.WEARABLE_BATTERY)) {
            val bes = state.telemetry.besSnapshot
            val bt = state.telemetry.wearables
            val tabletBoost = if (isTablet) 4 else 0

            val criticalBes = bes.devices.filter {
                (!it.charging && it.percent in 1..20) || (it.casePercent in 1..20)
            }
            val criticalBt = bt.filter { it.batteryPercent in 1..20 }

            val morningNeedChargeBes = bes.devices.filter {
                !it.charging && (it.percent in 1..55 || it.casePercent in 1..40)
            }
            val morningNeedChargeBt = bt.filter { it.batteryPercent in 1..55 }

            val eveningNeedChargeBes = bes.devices.filter {
                !it.charging && (it.percent in 1..40 || it.casePercent in 1..30)
            }
            val eveningNeedChargeBt = bt.filter { it.batteryPercent in 1..40 }

            when {
                bes.status == BesConnectionStatus.PERMISSION_REQUIRED -> {
                    candidates.add(
                        RelevantBriefCard.DeviceBatteries(
                            besDevices = emptyList(),
                            btWearables = criticalBt,
                            needsBesPermission = true,
                            needsBesSetup = false,
                            leadSentence = "Allow Better Ecosystem Services to monitor your other devices' batteries.",
                            relevanceScore = 72 + tabletBoost,
                        )
                    )
                }
                criticalBes.isNotEmpty() || criticalBt.isNotEmpty() -> {
                    candidates.add(
                        RelevantBriefCard.DeviceBatteries(
                            besDevices = bes.devices,
                            btWearables = bt,
                            needsBesPermission = false,
                            needsBesSetup = false,
                            leadSentence = "One of your connected devices is critically low.",
                            relevanceScore = 93 + tabletBoost,
                        )
                    )
                }
                moment == BriefMoment.MORNING && (morningNeedChargeBes.isNotEmpty() || morningNeedChargeBt.isNotEmpty()) -> {
                    candidates.add(
                        RelevantBriefCard.DeviceBatteries(
                            besDevices = bes.devices,
                            btWearables = bt,
                            needsBesPermission = false,
                            needsBesSetup = false,
                            leadSentence = "Top up before heading out — a device may not last the day.",
                            relevanceScore = 74 + tabletBoost,
                        )
                    )
                }
                (moment == BriefMoment.EVENING || moment == BriefMoment.NIGHT) &&
                    (eveningNeedChargeBes.isNotEmpty() || eveningNeedChargeBt.isNotEmpty()) -> {
                    candidates.add(
                        RelevantBriefCard.DeviceBatteries(
                            besDevices = bes.devices,
                            btWearables = bt,
                            needsBesPermission = false,
                            needsBesSetup = false,
                            leadSentence = "Charge your devices before turning in.",
                            relevanceScore = 76 + tabletBoost,
                        )
                    )
                }
            }
        }

        // ── 7. Traffic Updates (real physical destination within 3h OR weekday commute + hazard) ──
        if (isOn(BriefCategory.TRAFFIC_UPDATES) && moment != BriefMoment.NIGHT) {
            val w = state.weather
            val hasRoadHazard = w.rainChance >= 55 || w.condition.contains("Storm", true) ||
                w.condition.contains("Fog", true) || w.condition.contains("Snow", true)
            val dest = state.telemetry.trafficDestination
            val destTs = state.telemetry.trafficEventTimestampMs
            val hasSoonDestination = dest.isNotBlank() &&
                (destTs == 0L || destTs in (nowMs - 30L * 60_000L)..(nowMs + 3L * 3_600_000L))
            val isCommuteWindow = !isWeekend && (hourOfDay in 7..9 || hourOfDay in 17..19)

            if (hasSoonDestination || (isCommuteWindow && hasRoadHazard)) {
                val lead = if (hasSoonDestination) "Check traffic on your way to $dest."
                else "Wet or low-visibility roads on your commute."
                val deviceDelta = if (isTablet) -10 else 6
                candidates.add(
                    RelevantBriefCard.Traffic(
                        note = state.telemetry.trafficNote,
                        destination = dest,
                        leadSentence = lead,
                        relevanceScore = (if (hasSoonDestination) 78 else 68) + deviceDelta,
                    )
                )
            }
        }

        // ── 8. Car Information (active connection, companion alert, or pre-drive frost/rain) ──
        if (isOn(BriefCategory.CAR_INFORMATION) && moment != BriefMoment.NIGHT) {
            val fourHoursAgo = nowMs - 4L * 3_600_000L
            val freshCarNotifs = state.telemetry.carNotifications.filter { it.timestampMs == 0L || it.timestampMs >= fourHoursAgo }
            val destTs = state.telemetry.trafficEventTimestampMs
            val drivingSoon = state.telemetry.trafficDestination.isNotBlank() &&
                destTs in (nowMs + 15L * 60_000L)..(nowMs + 90L * 60_000L)
            val isFrost = state.weather.temperature <= 3.0

            val activeCar = state.telemetry.isCarActivelyConnected
            if (activeCar || freshCarNotifs.isNotEmpty() || (drivingSoon && state.telemetry.carDevices.isNotEmpty())) {
                val advisory = when {
                    isFrost && drivingSoon -> "Cold outside (${state.weather.temperature.toInt()}°C) — allow a few minutes to defrost."
                    activeCar -> "Connected to your vehicle's Bluetooth."
                    freshCarNotifs.isNotEmpty() -> freshCarNotifs.first().shortDescription.ifBlank { freshCarNotifs.first().title }
                    else -> "Heading out soon — vehicle paired and ready."
                }
                val lead = when {
                    activeCar -> "You're connected to your car."
                    isFrost && drivingSoon -> "Frosty start before your drive."
                    else -> "Vehicle update before you head out."
                }
                val deviceDelta = if (isTablet) -12 else 4
                candidates.add(
                    RelevantBriefCard.CarInfo(
                        activeConnection = activeCar,
                        advisoryNote = advisory,
                        notifications = freshCarNotifs,
                        leadSentence = lead,
                        relevanceScore = (if (activeCar) 80 else 68) + deviceDelta,
                    )
                )
            }
        }

        // ── 9. Health & Wellness: Energy Score / Activity & Health Setup ──
        if (isOn(BriefCategory.HEALTH_WELLNESS)) {
            val hasSleep = health?.sleep?.primary != null
            val steps = health?.steps?.takeIf { it > 0L }
            val hasHr = health?.heartRate?.latestBpm != null
            val hasCals = (health?.calories ?: -1.0) > 0.0
            val hasDist = (health?.distanceKm ?: -1.0) > 0.0
            val hasSpo2 = health?.spO2 != null
            val hasOfficialScores = health?.energyScore != null || health?.sleepScore != null
            val hasAnyHealthData = hasSleep || steps != null || hasHr || hasCals || hasDist || hasSpo2 || hasOfficialScores

            if (hasAnyHealthData && health != null) {
                val goal = dailyStepGoal.coerceAtLeast(1000)
                val lead = when (moment) {
                    BriefMoment.MORNING -> if (health.energyScore != null) {
                        "Your Samsung Health Energy Score is ${health.energyScore} today."
                    } else "Have you checked your energy score yet?"
                    BriefMoment.AFTERNOON -> when {
                        steps != null && steps >= goal -> "You've reached your daily step goal — nice work!"
                        steps != null && steps >= (goal * 0.7f).toLong() -> "Strong pace today — you're close to your step goal."
                        steps != null && steps < 2500L -> "A short walk could boost your afternoon energy."
                        else -> "Here's your health and activity check-in."
                    }
                    BriefMoment.EVENING -> if (steps != null) {
                        "Today's activity wrap-up — ${"%,d".format(steps)} steps so far."
                    } else {
                        "Here's your health wrap-up for today."
                    }
                    BriefMoment.NIGHT -> if (steps != null) {
                        "Today's health summary — ${"%,d".format(steps)} steps logged."
                    } else {
                        "Here's your health summary for today."
                    }
                }
                val energyScore = when (moment) {
                    BriefMoment.MORNING -> 72
                    BriefMoment.AFTERNOON -> 68
                    BriefMoment.EVENING -> 70
                    BriefMoment.NIGHT -> 62
                }
                candidates.add(RelevantBriefCard.Energy(health, leadSentence = lead, relevanceScore = energyScore))
            } else if ((hcAvailable && !hcPermissionsGranted) || (samsungHealthSdkBundled && samsungHealthInstalled && !samsungHealthConnected)) {
                candidates.add(
                    RelevantBriefCard.HealthSetup(
                        hcAvailable = hcAvailable,
                        samsungHealthInstalled = samsungHealthInstalled,
                        samsungHealthSdkBundled = samsungHealthSdkBundled,
                        samsungHealthNeedsDevMode = samsungHealthNeedsDevMode,
                        relevanceScore = 64,
                    )
                )
            }
        }

        // ── 9b. Routines & Next Alarm (Evening/Night bedtime check + Morning upcoming alarm) ──
        if (isOn(BriefCategory.ROUTINES_ALARMS)) {
            val alarm = state.telemetry.nextAlarm
            val hoursUntilAlarm = if (alarm.isSet && alarm.triggerTimeMs > nowMs) {
                (alarm.triggerTimeMs - nowMs) / 3_600_000.0
            } else -1.0
            val isWeeknight = dayOfWeek in Calendar.SUNDAY..Calendar.THURSDAY

            when (moment) {
                BriefMoment.EVENING, BriefMoment.NIGHT -> {
                    if (alarm.isSet && hoursUntilAlarm in 0.1..16.0) {
                        val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
                        val timeStr = fmt.format(Date(alarm.triggerTimeMs))
                        val h = hoursUntilAlarm.toInt()
                        val m = (((alarm.triggerTimeMs - nowMs) % 3_600_000L) / 60_000L).toInt()
                        val eta = if (h > 0) "in ${h}h ${m}m" else "in ${m}m"
                        candidates.add(
                            RelevantBriefCard.NextAlarm(
                                triggerTimeMs = alarm.triggerTimeMs,
                                isSet = true,
                                isDndActive = state.telemetry.isDoNotDisturbActive,
                                isBedtimeCheck = true,
                                leadSentence = "Your next alarm is set for $timeStr ($eta).",
                                relevanceScore = if (moment == BriefMoment.NIGHT) 82 else 74,
                            )
                        )
                    } else if (isWeeknight && moment == BriefMoment.NIGHT) {
                        candidates.add(
                            RelevantBriefCard.NextAlarm(
                                triggerTimeMs = 0L,
                                isSet = false,
                                isDndActive = state.telemetry.isDoNotDisturbActive,
                                isBedtimeCheck = true,
                                leadSentence = "No alarm is set for tomorrow morning.",
                                relevanceScore = 76,
                                dismissibleForToday = true,
                            )
                        )
                    }
                }
                BriefMoment.MORNING -> {
                    if (alarm.isSet && hoursUntilAlarm in 0.05..3.0) {
                        val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
                        candidates.add(
                            RelevantBriefCard.NextAlarm(
                                triggerTimeMs = alarm.triggerTimeMs,
                                isSet = true,
                                isDndActive = state.telemetry.isDoNotDisturbActive,
                                isBedtimeCheck = false,
                                leadSentence = "Upcoming alarm at ${fmt.format(Date(alarm.triggerTimeMs))}.",
                                relevanceScore = 72,
                            )
                        )
                    }
                }
                BriefMoment.AFTERNOON -> Unit
            }
        }

        // ── 9c. Daily Focus & Personal Tasks (Morning/Afternoon focus + active tasks anytime) ──
        if (isOn(BriefCategory.EVENTS_TASKS)) {
            val focus = state.summary.focus?.takeIf { it.goal.isNotBlank() }
            val openTasks = tasks.filter { !it.done }
            val showFocusCard = openTasks.isNotEmpty() || (focus != null && moment != BriefMoment.NIGHT)
            if (showFocusCard) {
                val lead = when {
                    openTasks.size == 1 -> "You have 1 personal reminder to check off."
                    openTasks.size > 1 -> "You have ${openTasks.size} reminders on your list."
                    moment == BriefMoment.MORNING -> "A clear focus to anchor your morning."
                    moment == BriefMoment.AFTERNOON -> "Keep momentum on today's focus."
                    else -> "Wrap up your focus for today."
                }
                candidates.add(
                    RelevantBriefCard.FocusAndTasks(
                        focus = focus,
                        tasks = tasks,
                        focusCompleted = focusCompletedToday,
                        leadSentence = lead,
                        relevanceScore = if (openTasks.isNotEmpty()) 73 else 55,
                    )
                )
            }
        }

        // ── 9d. AI Daily Digest / Evening Wrap-Up (Gemini Nano on-device synthesis) ──
        val summaryText = state.summary.daySummary.trim()
        val personalText = state.summary.personalSummary.trim()
        val tips = state.summary.tips.filter { it.isNotBlank() }.take(2)
        val quote = state.summary.quote.trim()
        if (summaryText.isNotBlank() || personalText.isNotBlank() || tips.isNotEmpty()) {
            val isEveningWrap = moment == BriefMoment.EVENING || moment == BriefMoment.NIGHT
            val lead = when (moment) {
                BriefMoment.MORNING -> "Your morning AI overview."
                BriefMoment.AFTERNOON -> "Midday snapshot."
                BriefMoment.EVENING -> "Today's wrap-up."
                BriefMoment.NIGHT -> "A quick recap before turning in."
            }
            candidates.add(
                RelevantBriefCard.DailyRecap(
                    daySummary = summaryText,
                    personalSummary = personalText,
                    tips = tips,
                    quote = quote,
                    isEveningWrapUp = isEveningWrap,
                    leadSentence = lead,
                    relevanceScore = if (isEveningWrap) 60 else 50,
                )
            )
        }

        // ── 10. Digital Wellbeing (Monday Morning / Sunday Evening Weekly Report; Afternoon spike; Evening/Night daily recap) ──
        if (isOn(BriefCategory.DIGITAL_WELLBEING)) {
            val wb = state.telemetry.wellbeing
            val showWeekly = wb.hasUsagePermission &&
                wb.weeklyDailyAverageMinutes >= 30L &&
                wb.weeklyBars.any { it.minutes > 0L } &&
                ((isMonday && moment == BriefMoment.MORNING) || (isSunday && moment == BriefMoment.EVENING))

            val afternoonSpike = moment == BriefMoment.AFTERNOON &&
                (wb.totalMinutesToday >= 180L ||
                    (wb.weeklyDailyAverageMinutes >= 60L && wb.totalMinutesToday > wb.weeklyDailyAverageMinutes))

            val eveningRecap = (moment == BriefMoment.EVENING || moment == BriefMoment.NIGHT) &&
                wb.totalMinutesToday >= 20L

            when {
                showWeekly -> {
                    candidates.add(
                        RelevantBriefCard.DigitalWellbeing(
                            isWeeklyReport = true,
                            leadSentence = "Check your weekly screen time report.",
                            relevanceScore = if (isTablet) 74 else 68,
                        )
                    )
                }
                wb.hasUsagePermission && (afternoonSpike || eveningRecap) -> {
                    val lead = if (afternoonSpike) "Your screen time is running high today."
                    else "Here's your screen time wrap-up for today."
                    candidates.add(
                        RelevantBriefCard.DigitalWellbeing(
                            isWeeklyReport = false,
                            leadSentence = lead,
                            relevanceScore = if (afternoonSpike) 60 else 52,
                        )
                    )
                }
            }
        }

        // ── 11. Text Messages (overnight window in Morning; 3h daytime; 1h night; OTP already stripped) ──
        if (isOn(BriefCategory.TEXT_MESSAGES)) {
            val windowMs = when (moment) {
                BriefMoment.MORNING -> 10L * 3_600_000L
                BriefMoment.AFTERNOON, BriefMoment.EVENING -> 3L * 3_600_000L
                BriefMoment.NIGHT -> 1L * 3_600_000L
            }
            val freshMsgs = state.telemetry.textMessageItems.filter { it.timestampMs == 0L || it.timestampMs >= nowMs - windowMs }
            if (freshMsgs.isNotEmpty()) {
                val hasQuestion = freshMsgs.any { "${it.title} ${it.shortDescription} ${it.bodyText}".contains("?") }
                val lead = when {
                    moment == BriefMoment.MORNING -> "Messages that came in while you were away."
                    hasQuestion -> "Someone asked you something — quick reply?"
                    else -> "Recent messages you might want to check."
                }
                candidates.add(
                    RelevantBriefCard.Messages(
                        items = freshMsgs,
                        leadSentence = lead,
                        relevanceScore = if (hasQuestion) 76 else 68,
                    )
                )
            }
        }

        // ── 12. Communication (overnight emails in Morning; calls 6h / emails 4h daytime; missed calls only at Night) ──
        if (isOn(BriefCategory.COMMUNICATION)) {
            val freshComm = state.telemetry.communicationItems.filter { item ->
                val isCall = "${item.title} ${item.subtitle} ${item.shortDescription}".lowercase()
                    .let { it.contains("missed call") || it.contains("voicemail") || it.contains("phone") }
                when (moment) {
                    BriefMoment.MORNING -> item.timestampMs == 0L || item.timestampMs >= nowMs - 12L * 3_600_000L
                    BriefMoment.AFTERNOON, BriefMoment.EVENING -> {
                        val cutoff = if (isCall) 6L * 3_600_000L else 4L * 3_600_000L
                        item.timestampMs == 0L || item.timestampMs >= nowMs - cutoff
                    }
                    BriefMoment.NIGHT -> isCall && (item.timestampMs == 0L || item.timestampMs >= nowMs - 3L * 3_600_000L)
                }
            }
            if (freshComm.isNotEmpty()) {
                val lead = if (moment == BriefMoment.MORNING) "Overnight calls and emails to catch up on."
                else "Here's what you might have missed."
                candidates.add(RelevantBriefCard.Communication(freshComm, leadSentence = lead, relevanceScore = 66))
            }
        }

        // ── 13. Smart Home (tight 3h daytime window; 6h security check at Night) ──
        if (isOn(BriefCategory.SMART_HOME)) {
            val windowMs = if (moment == BriefMoment.NIGHT) 6L * 3_600_000L else 3L * 3_600_000L
            val freshHome = state.telemetry.smartHomeItems.filter { it.timestampMs == 0L || it.timestampMs >= nowMs - windowMs }
            if (freshHome.isNotEmpty()) {
                val lead = if (moment == BriefMoment.NIGHT) "Smart home check before bed."
                else "Updates from your smart home."
                candidates.add(RelevantBriefCard.SmartHome(freshHome, leadSentence = lead, relevanceScore = 72))
            }
        }

        // ── 14. Device Management (purely exception-driven: low battery, tight storage, low RAM, or app update) ──
        if (isOn(BriefCategory.DEVICE_MANAGEMENT)) {
            val dm = state.telemetry.deviceManagement
            val batThreshold = if (moment == BriefMoment.EVENING || moment == BriefMoment.NIGHT) 30 else 20
            val lowBat = dm.batteryPercent in 1..batThreshold && !dm.isCharging
            val lowStorage = dm.totalStorageGb > 0.0 && (dm.freeStorageGb < 15.0 || (dm.freeStorageGb / dm.totalStorageGb) < 0.10)
            val lowRam = dm.totalRamGb > 0.0 && (dm.availableRamGb / dm.totalRamGb) < 0.15
            if (lowBat || lowStorage || lowRam || hasAppUpdate) {
                val lead = when {
                    lowBat -> "This device is down to ${dm.batteryPercent}% — plug in soon."
                    hasAppUpdate -> "A new NowBrief update is ready to install."
                    lowStorage -> "Storage is getting tight (${"%.0f".format(dm.freeStorageGb)} GB free)."
                    else -> "Your device could use a quick memory check."
                }
                candidates.add(
                    RelevantBriefCard.DeviceHealth(
                        updateAvailable = hasAppUpdate,
                        leadSentence = lead,
                        relevanceScore = if (lowBat) 86 else 66,
                    )
                )
            }
        }

        // ── 15. Gallery Stories (Evening: >= 2 real photos taken TODAY; Weekend/Calm Morning: On This Day memory) ──
        if (isOn(BriefCategory.GALLERY_STORIES) && state.telemetry.galleryStories.isNotEmpty()) {
            val todayPhotos = state.telemetry.galleryStories.filter {
                it.timestampMs in dayBounds.startOfTodayMs..dayBounds.endOfTodayMs
            }
            val onThisDayPhotos = state.telemetry.galleryStories.filter { isOnThisDayMemory(it.timestampMs, nowMs) }

            when {
                moment == BriefMoment.EVENING && todayPhotos.size >= 2 -> {
                    candidates.add(
                        RelevantBriefCard.Gallery(
                            photos = todayPhotos,
                            isOnThisDay = false,
                            leadSentence = "Highlights from the photos you took today.",
                            relevanceScore = if (isTablet) 52 else 46,
                        )
                    )
                }
                (isWeekend || moment == BriefMoment.MORNING) && onThisDayPhotos.isNotEmpty() -> {
                    candidates.add(
                        RelevantBriefCard.Gallery(
                            photos = onThisDayPhotos,
                            isOnThisDay = true,
                            leadSentence = "On this day in your gallery.",
                            relevanceScore = if (isTablet) 44 else 38,
                        )
                    )
                }
            }
        }

        // ── 16. News (Morning headlines & Evening wrap-up; hidden Afternoon unless quiet tablet; never Night) ──
        if (isOn(BriefCategory.NEWS) && moment != BriefMoment.NIGHT && state.news.any { it.category != "System" }) {
            val showNews = when (moment) {
                BriefMoment.MORNING, BriefMoment.EVENING -> true
                BriefMoment.AFTERNOON -> isTablet && candidates.size <= 2
                BriefMoment.NIGHT -> false
            }
            if (showNews) {
                val lead = when (moment) {
                    BriefMoment.MORNING -> "Catch up on this morning's headlines."
                    BriefMoment.AFTERNOON -> "Midday headlines while things are quiet."
                    else -> "Top stories from today."
                }
                candidates.add(RelevantBriefCard.News(leadSentence = lead, relevanceScore = if (isTablet) 52 else 48))
            }
        }

        // ── 17. Music & Podcasts (Personalized Spotify shows across daytime; generic shows Morning/Evening/Audio) ──
        if (isOn(BriefCategory.MUSIC_PODCASTS) && state.summary.music != null) {
            val music = state.summary.music
            val audioConnected = state.telemetry.hasActiveAudioAccessory
            val showMusic = when (moment) {
                BriefMoment.MORNING, BriefMoment.EVENING -> true
                BriefMoment.AFTERNOON -> audioConnected || music.isPersonalized
                BriefMoment.NIGHT -> audioConnected
            }
            if (showMusic) {
                val lead = when {
                    music.isPersonalized && moment == BriefMoment.MORNING -> "From your Spotify to start the day."
                    music.isPersonalized && moment == BriefMoment.AFTERNOON -> "A pick from your Spotify."
                    music.isPersonalized -> "From your Spotify for tonight."
                    isMonday && moment == BriefMoment.MORNING -> "Start your week with this playlist."
                    moment == BriefMoment.MORNING -> "Start your day with this track."
                    moment == BriefMoment.AFTERNOON -> "Focus audio while your headphones are connected."
                    moment == BriefMoment.NIGHT -> "Soft audio to wind down tonight."
                    else -> "Unwind with this evening pick."
                }
                val score = when {
                    music.isPersonalized -> 48
                    isMonday && moment == BriefMoment.MORNING -> 46
                    audioConnected -> 44
                    moment == BriefMoment.NIGHT -> 30
                    else -> 38
                }
                candidates.add(RelevantBriefCard.Music(leadSentence = lead, relevanceScore = score))
            }
        }

        // ── 18. YouTube (Personalized subscribed channels show daytime too; generic Evening/Weekend; capped at 90m) ──
        if (isOn(BriefCategory.YOUTUBE) && state.telemetry.youtubePicks.isNotEmpty()) {
            val overYouTubeLimit = state.telemetry.wellbeing.youtubeMinutesToday >= 90L
            val hasPersonalized = state.telemetry.youtubePicks.any { it.isPersonalized }
            val rightMoment = hasPersonalized ||
                moment == BriefMoment.EVENING ||
                (isWeekend && (moment == BriefMoment.MORNING || moment == BriefMoment.AFTERNOON))
            if (rightMoment && !overYouTubeLimit) {
                val lead = when {
                    hasPersonalized -> "New from your YouTube channels."
                    isWeekend && moment != BriefMoment.EVENING -> "Relaxed weekend picks from YouTube."
                    else -> "Videos picked for this evening."
                }
                candidates.add(
                    RelevantBriefCard.YouTube(
                        leadSentence = lead,
                        relevanceScore = if (hasPersonalized) (if (isTablet) 48 else 44) else (if (isTablet) 40 else 32),
                    )
                )
            }
        }

        // ── 19. Nano Banana Image Creation (calm Afternoon/Evening spark OR visual hook; yields when busy) ──
        if (isOn(BriefCategory.NANO_BANANA) && state.telemetry.nanoBananaPrompt.isNotBlank()) {
            val urgentCount = candidates.count { it.relevanceScore >= 85 }
            val hasTodayPhoto = state.telemetry.galleryStories.any { it.timestampMs in dayBounds.startOfTodayMs..dayBounds.endOfTodayMs }
            val notableWeather = state.weather.condition.contains("Snow", true) ||
                state.weather.condition.contains("Storm", true) ||
                state.weather.condition.contains("Clear", true)
            val calmBreak = (moment == BriefMoment.AFTERNOON || moment == BriefMoment.EVENING) && urgentCount < 2
            val visualHook = hasTodayPhoto || isWeekend || notableWeather

            if (calmBreak && visualHook) {
                val lead = if (hasTodayPhoto) "Turn today's photo into something new with Nano Banana."
                else "Try creating something new with Nano Banana."
                candidates.add(RelevantBriefCard.NanoBanana(leadSentence = lead, relevanceScore = 26))
            }
        }

        // ── Final Filtering (dismissals) + Scoring + Calm Density Budget ──
        val sorted = candidates
            .filterNot { it.stableKey in dismissedKeysToday }
            .sortedByDescending { it.relevanceScore }

        val maxCards = if (isTablet) 8 else 6
        val urgent = sorted.filter { it.relevanceScore >= 85 }
        val nonUrgent = sorted.filter { it.relevanceScore < 85 }
        val remainingSlots = (maxCards - urgent.size).coerceAtLeast(0)
        return urgent + nonUrgent.take(remainingSlots)
    }

    private fun matchesCustomSchedule(
        schedule: CustomCardSchedule,
        moment: BriefMoment,
        isWeekend: Boolean,
    ): Boolean = when (schedule) {
        CustomCardSchedule.ALWAYS -> true
        CustomCardSchedule.MORNING -> moment == BriefMoment.MORNING
        CustomCardSchedule.AFTERNOON -> moment == BriefMoment.AFTERNOON
        CustomCardSchedule.EVENING -> moment == BriefMoment.EVENING
        CustomCardSchedule.NIGHT -> moment == BriefMoment.NIGHT
        CustomCardSchedule.WEEKDAYS -> !isWeekend
        CustomCardSchedule.WEEKENDS -> isWeekend
    }

    private fun isRecentLastNightSleep(sleep: HealthConnectRepository.SleepStageBreakdown, nowMs: Long): Boolean {
        val endInstant = sleep.sessionEnd ?: return true // fallback if no timestamp provided
        val ageMs = abs(nowMs - endInstant.toEpochMilli())
        return ageMs <= 18L * 3_600_000L
    }

    private fun estimateSleepScore(sleep: HealthConnectRepository.SleepStageBreakdown): Int {
        val durationScore = ((sleep.actualMinutes.toFloat() / 460f).coerceIn(0f, 1f) * 55f)
        val effScore = ((sleep.efficiency / 100f).coerceIn(0f, 1f) * 25f)
        val stageScore = if (sleep.hasStageData && sleep.actualMinutes > 0) {
            (((sleep.deepMinutes + sleep.remMinutes).toFloat() / sleep.actualMinutes.toFloat()) / 0.42f).coerceIn(0f, 1f) * 20f
        } else 14f
        return (durationScore + effScore + stageScore).roundToInt().coerceIn(35, 99)
    }

    /**
     * Detects all-day events accurately across BOTH local midnight AND UTC midnight
     * (Android CalendarProvider stores all-day events at 00:00 UTC, which displays as
     * 01:00 in CET / 02:00 in CEST if treated as a timed local event!).
     */
    fun isAllDayTimestamp(ev: SiContextItem): Boolean {
        val sub = "${ev.subtitle} ${ev.shortDescription}".lowercase()
        if (sub.contains("all day") || sub.contains("all-day") || sub.contains("tutto il giorno")) return true
        if (sub.contains("holidays in ") || sub.contains("festività in ") || sub.contains("birthdays") || sub.contains("compleanni")) {
            return true
        }
        if (ev.timestampMs <= 0L) return false
        val localCal = Calendar.getInstance().apply { timeInMillis = ev.timestampMs }
        if (localCal.get(Calendar.HOUR_OF_DAY) == 0 && localCal.get(Calendar.MINUTE) == 0) return true
        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = ev.timestampMs }
        return utcCal.get(Calendar.HOUR_OF_DAY) == 0 && utcCal.get(Calendar.MINUTE) == 0
    }

    private fun isAllDayEvent(ev: SiContextItem, bounds: DayBounds): Boolean {
        if (isAllDayTimestamp(ev)) {
            return ev.timestampMs <= 0L || ev.timestampMs in (bounds.startOfTodayMs - 14L * 3_600_000L)..(bounds.endOfTomorrowMs + 14L * 3_600_000L)
        }
        return false
    }

    private fun isOnThisDayMemory(photoTsMs: Long, nowMs: Long): Boolean {
        if (photoTsMs <= 0L) return false
        val pCal = Calendar.getInstance().apply { timeInMillis = photoTsMs }
        val nCal = Calendar.getInstance().apply { timeInMillis = nowMs }
        return pCal.get(Calendar.YEAR) < nCal.get(Calendar.YEAR) &&
            pCal.get(Calendar.MONTH) == nCal.get(Calendar.MONTH) &&
            pCal.get(Calendar.DAY_OF_MONTH) == nCal.get(Calendar.DAY_OF_MONTH)
    }

    private data class DayBounds(
        val startOfTodayMs: Long,
        val endOfTodayMs: Long,
        val startOfTomorrowMs: Long,
        val endOfTomorrowMs: Long,
    )

    private fun computeDayBounds(nowMs: Long): DayBounds {
        val startCal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startToday = startCal.timeInMillis
        val endCal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
        val endToday = endCal.timeInMillis
        val startTomorrow = endToday + 1L
        endCal.add(Calendar.DAY_OF_YEAR, 1)
        val endTomorrow = endCal.timeInMillis
        return DayBounds(startToday, endToday, startTomorrow, endTomorrow)
    }
}
