package com.kakao.taxi.data

import com.kakao.taxi.data.model.BesConnectionStatus
import com.kakao.taxi.data.model.BesDeviceBattery
import com.kakao.taxi.data.model.BriefCategory
import com.kakao.taxi.data.model.BriefState
import com.kakao.taxi.data.model.CustomBriefCard
import com.kakao.taxi.data.model.SiConnectionStatus
import com.kakao.taxi.data.model.SiContextItem
import com.kakao.taxi.data.model.WearableBatteryItem
import com.kakao.taxi.data.repository.HealthConnectRepository
import java.util.Calendar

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

sealed interface RelevantBriefCard {
    val stableKey: String
    val priority: Int
    val leadSentence: String

    data class Custom(val card: CustomBriefCard) : RelevantBriefCard {
        override val stableKey = "custom-${card.id}"
        override val priority = 5
        override val leadSentence = card.leadText
    }

    data class Sleep(
        val breakdown: HealthConnectRepository.SleepStageBreakdown,
        override val leadSentence: String = "Here's a summary of how you slept.",
    ) : RelevantBriefCard {
        override val stableKey = "sleep"
        override val priority = 10
    }

    data class Weather(
        val focusTomorrow: Boolean,
        override val leadSentence: String,
    ) : RelevantBriefCard {
        override val stableKey = "weather"
        override val priority = 15
    }

    data class Events(
        val events: List<SiContextItem>,
        val isTomorrowPreview: Boolean,
        override val leadSentence: String,
    ) : RelevantBriefCard {
        override val stableKey = if (isTomorrowPreview) "events-tomorrow" else "events-today"
        override val priority = if (isTomorrowPreview) 18 else 12
    }

    data class Travel(
        val items: List<SiContextItem>,
        override val leadSentence: String = "Here are your upcoming travel details.",
    ) : RelevantBriefCard {
        override val stableKey = "travel"
        override val priority = 14
    }

    data class Traffic(
        val note: String,
        val destination: String,
        override val leadSentence: String = "Check road conditions before heading out.",
    ) : RelevantBriefCard {
        override val stableKey = "traffic"
        override val priority = 20
    }

    data class DeviceBatteries(
        val besDevices: List<BesDeviceBattery>,
        val btWearables: List<WearableBatteryItem>,
        val needsBesPermission: Boolean,
        val needsBesSetup: Boolean,
        override val leadSentence: String,
    ) : RelevantBriefCard {
        override val stableKey = "device-batteries"
        override val priority = 16
    }

    data class Energy(
        val health: HealthConnectRepository.HealthSnapshot,
        override val leadSentence: String,
    ) : RelevantBriefCard {
        override val stableKey = "energy"
        override val priority = 25
    }

    data class DigitalWellbeing(
        override val leadSentence: String = "Check your screen time today.",
    ) : RelevantBriefCard {
        override val stableKey = "wellbeing"
        override val priority = 28
    }

    data class Messages(
        val items: List<SiContextItem>,
        override val leadSentence: String = "Recent messages you might want to check.",
    ) : RelevantBriefCard {
        override val stableKey = "messages"
        override val priority = 22
    }

    data class Communication(
        val items: List<SiContextItem>,
        override val leadSentence: String = "Here's what you might have missed.",
    ) : RelevantBriefCard {
        override val stableKey = "communication"
        override val priority = 30
    }

    data class SmartHome(
        val items: List<SiContextItem>,
        override val leadSentence: String = "Updates from your smart home.",
    ) : RelevantBriefCard {
        override val stableKey = "smarthome"
        override val priority = 32
    }

    data class DeviceHealth(
        override val leadSentence: String = "Here's how your Galaxy is running.",
    ) : RelevantBriefCard {
        override val stableKey = "device-mgmt"
        override val priority = 38
    }

    data class CarInfo(
        override val leadSentence: String = "Your paired vehicle is ready.",
    ) : RelevantBriefCard {
        override val stableKey = "car-info"
        override val priority = 34
    }

    data class Gallery(
        val photos: List<SiContextItem>,
        override val leadSentence: String = "Rediscover recent moments from your gallery.",
    ) : RelevantBriefCard {
        override val stableKey = "gallery"
        override val priority = 40
    }

    data class News(
        override val leadSentence: String,
    ) : RelevantBriefCard {
        override val stableKey = "news"
        override val priority = 42
    }

    data class Music(
        override val leadSentence: String,
    ) : RelevantBriefCard {
        override val stableKey = "music"
        override val priority = 48
    }

    data class YouTube(
        override val leadSentence: String = "Videos picked for this evening.",
    ) : RelevantBriefCard {
        override val stableKey = "youtube"
        override val priority = 52
    }

    data class NanoBanana(
        override val leadSentence: String = "Try creating something new with Nano Banana.",
    ) : RelevantBriefCard {
        override val stableKey = "nanobanana"
        override val priority = 55
    }

    data class SystemIntelligenceConnect(
        val status: SiConnectionStatus,
        override val leadSentence: String = "Connect System Intelligence for personal reminders.",
    ) : RelevantBriefCard {
        override val stableKey = "si-connect"
        override val priority = 60
    }
}

/**
 * Context & time-aware relevance engine for Samsung Now Brief.
 * Only surfaces cards that are genuinely relevant to the user right now:
 * - Events that already ended today are dropped automatically.
 * - In Morning/Afternoon: shows remaining events for TODAY ("1 event left for today.").
 * - In Evening/Night: looks ahead and reminds you of TOMORROW's events ("1 event tomorrow.").
 * - Sleep score appears ONLY in the Morning when real sleep data exists.
 * - BES & Bluetooth device batteries appear when another device is low, charging, or during evening charge check.
 * - Empty categories are NEVER shown as blank placeholder cards.
 */
object BriefRelevanceEngine {

    fun selectRelevantCards(
        state: BriefState,
        health: HealthConnectRepository.HealthSnapshot?,
        enabledCategories: Set<String>,
        customCards: List<CustomBriefCard>,
        nowMs: Long = System.currentTimeMillis(),
        hourOfDay: Int = Calendar.getInstance().apply { timeInMillis = nowMs }.get(Calendar.HOUR_OF_DAY),
    ): List<RelevantBriefCard> {
        val moment = BriefMoment.fromHour(hourOfDay)
        val cards = mutableListOf<RelevantBriefCard>()
        fun isOn(cat: BriefCategory) = cat.key in enabledCategories

        val dayBounds = computeDayBounds(nowMs)

        // 0. User-pinned Custom cards (always relevant)
        customCards.forEach { cards.add(RelevantBriefCard.Custom(it)) }

        // 1. Sleep score — ONLY in Morning AND only when real sleep data exists
        if (isOn(BriefCategory.HEALTH_WELLNESS) && moment == BriefMoment.MORNING) {
            health?.sleep?.primary?.takeIf { it.actualMinutes >= 30L }?.let { sleep ->
                cards.add(RelevantBriefCard.Sleep(sleep))
            }
        }

        // 2. Events & tasks — Smart horizon: remaining TODAY in Morning/Afternoon; TOMORROW in Evening/Night!
        if (isOn(BriefCategory.EVENTS_TASKS)) {
            if (state.siSnapshot.status == SiConnectionStatus.CONNECTED) {
                val allEvents = state.siSnapshot.calendarEvents
                when (moment) {
                    BriefMoment.MORNING, BriefMoment.AFTERNOON -> {
                        // Only events that haven't finished yet today (allow 30m grace for ongoing start)
                        val remainingToday = allEvents.filter {
                            it.timestampMs in (nowMs - 30L * 60_000L)..dayBounds.endOfTodayMs
                        }.sortedBy { it.timestampMs }

                        if (remainingToday.isNotEmpty()) {
                            val n = remainingToday.size
                            val lead = when {
                                moment == BriefMoment.MORNING && n == 1 -> "You have 1 event today."
                                moment == BriefMoment.MORNING -> "You have $n events on your schedule today."
                                n == 1 -> "1 event left for today."
                                else -> "$n events left for today."
                            }
                            cards.add(RelevantBriefCard.Events(remainingToday, isTomorrowPreview = false, leadSentence = lead))
                        }
                    }
                    BriefMoment.EVENING, BriefMoment.NIGHT -> {
                        val remainingTonight = allEvents.filter {
                            it.timestampMs in (nowMs - 30L * 60_000L)..dayBounds.endOfTodayMs
                        }
                        val tomorrowEvents = allEvents.filter {
                            it.timestampMs in dayBounds.startOfTomorrowMs..dayBounds.endOfTomorrowMs
                        }.sortedBy { it.timestampMs }

                        val combined = (remainingTonight + tomorrowEvents).sortedBy { it.timestampMs }
                        if (combined.isNotEmpty()) {
                            val lead = when {
                                remainingTonight.isNotEmpty() && tomorrowEvents.isEmpty() ->
                                    if (remainingTonight.size == 1) "1 event left tonight." else "${remainingTonight.size} events left tonight."
                                tomorrowEvents.size == 1 ->
                                    "Don't forget your event tomorrow."
                                else ->
                                    "You have ${tomorrowEvents.size} events coming up tomorrow."
                            }
                            cards.add(RelevantBriefCard.Events(combined, isTomorrowPreview = tomorrowEvents.isNotEmpty(), leadSentence = lead))
                        }
                    }
                }
            } else if (state.siSnapshot.status == SiConnectionStatus.PERMISSION_REQUIRED ||
                state.siSnapshot.status == SiConnectionStatus.LOCKED_IN_SI
            ) {
                cards.add(RelevantBriefCard.SystemIntelligenceConnect(state.siSnapshot.status))
            }
        }

        // 3. Weather — Always relevant in Morning/Afternoon/Evening; focused on Tomorrow in Evening/Night
        if (isOn(BriefCategory.WEATHER)) {
            val w = state.weather
            val focusTomorrow = moment == BriefMoment.EVENING || moment == BriefMoment.NIGHT
            val lead = if (focusTomorrow && w.tomorrowCondition.isNotBlank() && w.tomorrowHighTemp != null && w.tomorrowLowTemp != null) {
                "Tomorrow: ${w.tomorrowCondition.lowercase()}. Highs ${w.tomorrowHighTemp.toInt()}°C and lows ${w.tomorrowLowTemp.toInt()}°C."
            } else {
                "${w.condition}. Highs up to ${w.highTemp.toInt()}°C and lows around ${w.lowTemp.toInt()}°C."
            }
            cards.add(RelevantBriefCard.Weather(focusTomorrow = focusTomorrow, leadSentence = lead))
        }

        // 4. Travel — ONLY if an actual travel item exists within next 48 hours
        if (isOn(BriefCategory.TRAVEL)) {
            val soonTravel = state.telemetry.travelItems.filter {
                it.timestampMs == 0L || it.timestampMs in (nowMs - 2L * 3_600_000L)..(nowMs + 48L * 3_600_000L)
            }
            if (soonTravel.isNotEmpty()) {
                cards.add(RelevantBriefCard.Travel(soonTravel))
            }
        }

        // 5. Traffic — ONLY in Morning/Afternoon when an upcoming event today has a destination OR weather hazard
        if (isOn(BriefCategory.TRAFFIC_UPDATES) && (moment == BriefMoment.MORNING || moment == BriefMoment.AFTERNOON)) {
            val w = state.weather
            val hasRoadHazard = w.rainChance >= 55 || w.condition.contains("Storm", true) ||
                w.condition.contains("Fog", true) || w.condition.contains("Snow", true)
            val dest = state.telemetry.trafficDestination
            if (dest.isNotBlank() || hasRoadHazard) {
                val lead = if (dest.isNotBlank()) "Check traffic on your way to $dest." else "Wet or low-visibility roads ahead."
                cards.add(RelevantBriefCard.Traffic(state.telemetry.trafficNote, dest, lead))
            }
        }

        // 6. BES Paired Devices & Bluetooth Wearable Battery Alerts
        if (isOn(BriefCategory.WEARABLE_BATTERY)) {
            val bes = state.telemetry.besSnapshot
            val bt = state.telemetry.wearables
            val lowThreshold = if (moment == BriefMoment.EVENING || moment == BriefMoment.NIGHT) 35 else 25

            val lowBes = bes.devices.filter { it.percent <= lowThreshold || it.charging }
            val lowBt = bt.filter { it.batteryPercent <= lowThreshold }

            when {
                bes.status == BesConnectionStatus.PERMISSION_REQUIRED -> {
                    cards.add(
                        RelevantBriefCard.DeviceBatteries(
                            besDevices = emptyList(),
                            btWearables = lowBt,
                            needsBesPermission = true,
                            needsBesSetup = false,
                            leadSentence = "Allow Better Ecosystem Services to monitor your other devices' batteries.",
                        )
                    )
                }
                lowBes.isNotEmpty() || lowBt.isNotEmpty() -> {
                    val anyLow = bes.devices.any { it.percent <= lowThreshold && !it.charging } || lowBt.isNotEmpty()
                    val lead = when {
                        anyLow && (moment == BriefMoment.EVENING || moment == BriefMoment.NIGHT) ->
                            "Charge your devices before turning in."
                        anyLow ->
                            "Some of your connected devices are running low."
                        else ->
                            "Here's the charging status of your paired devices."
                    }
                    cards.add(
                        RelevantBriefCard.DeviceBatteries(
                            besDevices = bes.devices,
                            btWearables = bt,
                            needsBesPermission = false,
                            needsBesSetup = false,
                            leadSentence = lead,
                        )
                    )
                }
                bes.status == BesConnectionStatus.CONNECTED && bes.devices.isNotEmpty() && moment == BriefMoment.MORNING -> {
                    // Calm morning glance at your paired ecosystem devices (tablet/phone/buds)
                    cards.add(
                        RelevantBriefCard.DeviceBatteries(
                            besDevices = bes.devices,
                            btWearables = bt,
                            needsBesPermission = false,
                            needsBesSetup = false,
                            leadSentence = "Battery levels across your paired devices.",
                        )
                    )
                }
            }
        }

        // 7. Energy Score — Morning/Afternoon/Evening ONLY when real Health Connect data exists
        if (isOn(BriefCategory.HEALTH_WELLNESS) && moment != BriefMoment.NIGHT) {
            val hasHealth = health != null && (health.sleep?.primary != null || health.steps > 0L)
            if (hasHealth) {
                val lead = if (moment == BriefMoment.EVENING) "Here's your activity wrap-up for today."
                else "Have you checked your energy score yet?"
                cards.add(RelevantBriefCard.Energy(health!!, lead))
            }
        }

        // 8. Digital Wellbeing — Afternoon (if >= 60m), Evening, or Night (when usage access granted & > 15m)
        if (isOn(BriefCategory.DIGITAL_WELLBEING)) {
            val wb = state.telemetry.wellbeing
            val minThreshold = if (moment == BriefMoment.AFTERNOON) 60L else 15L
            if (wb.hasUsagePermission && moment != BriefMoment.MORNING && wb.totalMinutesToday >= minThreshold) {
                cards.add(RelevantBriefCard.DigitalWellbeing("Check your daily screen time report."))
            }
        }

        // 9. Text messages — ONLY recent ones from the last 4 hours
        val fourHoursAgo = nowMs - 4L * 3_600_000L
        if (isOn(BriefCategory.TEXT_MESSAGES)) {
            val freshMsgs = state.telemetry.textMessageItems.filter { it.timestampMs == 0L || it.timestampMs >= fourHoursAgo }
            if (freshMsgs.isNotEmpty()) {
                cards.add(RelevantBriefCard.Messages(freshMsgs))
            }
        }

        // 10. Communication — ONLY recent ones from the last 4 hours (not at night)
        if (isOn(BriefCategory.COMMUNICATION) && moment != BriefMoment.NIGHT) {
            val freshComm = state.telemetry.communicationItems.filter { it.timestampMs == 0L || it.timestampMs >= fourHoursAgo }
            if (freshComm.isNotEmpty()) {
                cards.add(RelevantBriefCard.Communication(freshComm))
            }
        }

        // 11. Smart home — ONLY if recent alerts in the last 6 hours
        if (isOn(BriefCategory.SMART_HOME)) {
            val sixHoursAgo = nowMs - 6L * 3_600_000L
            val freshHome = state.telemetry.smartHomeItems.filter { it.timestampMs == 0L || it.timestampMs >= sixHoursAgo }
            if (freshHome.isNotEmpty()) {
                cards.add(RelevantBriefCard.SmartHome(freshHome))
            }
        }

        // 12. Car information — ONLY Morning/Afternoon if a car Bluetooth device is paired
        if (isOn(BriefCategory.CAR_INFORMATION) && (moment == BriefMoment.MORNING || moment == BriefMoment.AFTERNOON)) {
            if (state.telemetry.carDevices.isNotEmpty()) {
                cards.add(RelevantBriefCard.CarInfo())
            }
        }

        // 13. Device management — ONLY when device needs attention (battery <= 25% or free storage < 15GB)
        if (isOn(BriefCategory.DEVICE_MANAGEMENT)) {
            val dm = state.telemetry.deviceManagement
            val needsAttention = (dm.batteryPercent in 1..25 && !dm.isCharging) ||
                (dm.totalStorageGb > 0.0 && dm.freeStorageGb < 15.0)
            if (needsAttention) {
                cards.add(RelevantBriefCard.DeviceHealth())
            }
        }

        // 14. Gallery stories — ONLY in Evening when real System Intelligence photos exist
        if (isOn(BriefCategory.GALLERY_STORIES) && moment == BriefMoment.EVENING && state.telemetry.galleryStories.isNotEmpty()) {
            cards.add(RelevantBriefCard.Gallery(state.telemetry.galleryStories))
        }

        // 15. News — Morning, Afternoon, Evening (not Night) when real articles exist
        if (isOn(BriefCategory.NEWS) && moment != BriefMoment.NIGHT && state.news.any { it.category != "System" }) {
            val lead = when (moment) {
                BriefMoment.MORNING -> "Catch up on this morning's headlines."
                BriefMoment.AFTERNOON -> "Here's what's making news right now."
                else -> "Top stories from today."
            }
            cards.add(RelevantBriefCard.News(lead))
        }

        // 16. Music & podcasts — Morning & Evening
        if (isOn(BriefCategory.MUSIC_PODCASTS) && (moment == BriefMoment.MORNING || moment == BriefMoment.EVENING)) {
            if (state.summary.music != null) {
                val lead = if (moment == BriefMoment.MORNING) "Start your day with this track." else "Unwind with this evening pick."
                cards.add(RelevantBriefCard.Music(lead))
            }
        }

        // 17. YouTube — ONLY Evening unwind
        if (isOn(BriefCategory.YOUTUBE) && moment == BriefMoment.EVENING && state.telemetry.youtubePicks.isNotEmpty()) {
            cards.add(RelevantBriefCard.YouTube())
        }

        // 18. Nano Banana — ONLY Afternoon creative break
        if (isOn(BriefCategory.NANO_BANANA) && moment == BriefMoment.AFTERNOON && state.telemetry.nanoBananaPrompt.isNotBlank()) {
            cards.add(RelevantBriefCard.NanoBanana())
        }

        return cards.sortedBy { it.priority }
    }

    private data class DayBounds(val endOfTodayMs: Long, val startOfTomorrowMs: Long, val endOfTomorrowMs: Long)

    private fun computeDayBounds(nowMs: Long): DayBounds {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
        val endToday = cal.timeInMillis
        val startTomorrow = endToday + 1L
        cal.add(Calendar.DAY_OF_YEAR, 1)
        val endTomorrow = cal.timeInMillis
        return DayBounds(endToday, startTomorrow, endTomorrow)
    }
}
