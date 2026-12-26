package com.kakao.taxi

import com.kakao.taxi.data.BriefRelevanceEngine
import com.kakao.taxi.data.RelevantBriefCard
import com.kakao.taxi.data.model.BesConnectionStatus
import com.kakao.taxi.data.model.BesDeviceBattery
import com.kakao.taxi.data.model.BesDevicesSnapshot
import com.kakao.taxi.data.model.BriefCategory
import com.kakao.taxi.data.model.BriefExtendedTelemetry
import com.kakao.taxi.data.model.BriefState
import com.kakao.taxi.data.model.CustomBriefCard
import com.kakao.taxi.data.model.CustomCardSchedule
import com.kakao.taxi.data.model.DailyScreenMinutes
import com.kakao.taxi.data.model.DigitalWellbeingSnapshot
import com.kakao.taxi.data.model.SiConnectionStatus
import com.kakao.taxi.data.model.SiContextItem
import com.kakao.taxi.data.model.SystemIntelligenceSnapshot
import com.kakao.taxi.data.model.WearableBatteryItem
import com.kakao.taxi.data.model.YouTubePick
import com.kakao.taxi.data.repository.BriefTelemetryCollector
import com.kakao.taxi.data.repository.HealthConnectRepository
import com.kakao.taxi.data.repository.NowBriefRepository
import com.kakao.taxi.updater.GitHubUpdater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class NowBriefUnitTest {

    @Test
    fun `isNewerVersion compares semantic versions accurately`() {
        assertTrue(GitHubUpdater.isNewerVersion("3.5.0", "3.4.0"))
        assertTrue(GitHubUpdater.isNewerVersion("v4.0.0", "3.4.0"))
        assertTrue(GitHubUpdater.isNewerVersion("3.5.0", "3.5.0-beta.1"))
        assertFalse(GitHubUpdater.isNewerVersion("3.5.0", "3.5.0"))
        assertFalse(GitHubUpdater.isNewerVersion("3.4.9", "3.5.0"))
        assertFalse(GitHubUpdater.isNewerVersion("3.5.0-beta.1", "3.5.0"))
    }

    @Test
    fun `extractJsonSlice extracts clean json from wrapped model output`() {
        val raw = "Here is your brief:\n```json\n{\"greeting\":\"Good morning\",\"daySummary\":\"Sunny day ahead.\"}\n```"
        val slice = NowBriefRepository.extractJsonSlice(raw)
        assertNotNull(slice)
        assertEquals("{\"greeting\":\"Good morning\",\"daySummary\":\"Sunny day ahead.\"}", slice)
    }

    @Test
    fun `extractJsonSlice returns null when no object present`() {
        assertNull(NowBriefRepository.extractJsonSlice("No json here"))
    }

    @Test
    fun `country and language mapping handles common locales`() {
        assertEquals("it", NowBriefRepository.countryCodeForName("Italy"))
        assertEquals("it", NowBriefRepository.languageForCountry("it"))
        assertEquals("kr", NowBriefRepository.countryCodeForName("South Korea"))
        assertEquals("ko", NowBriefRepository.languageForCountry("kr"))
        assertEquals("en", NowBriefRepository.languageForCountry("us"))
    }

    @Test
    fun `morning shows today upcoming events and sleep while hiding finished events`() {
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 23, 9, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val nowMs = cal.timeInMillis
        val pastEvent = SiContextItem("e1", "CALENDAR", "Early Run", timestampMs = nowMs - 2 * 3_600_000L)
        val futureToday = SiContextItem("e2", "CALENDAR", "Design Sync", timestampMs = nowMs + 3 * 3_600_000L)
        val tomorrowEvent = SiContextItem("e3", "CALENDAR", "Flight to Milan", timestampMs = nowMs + 26 * 3_600_000L)

        val state = BriefState(
            siSnapshot = SystemIntelligenceSnapshot(
                status = SiConnectionStatus.CONNECTED,
                calendarEvents = listOf(pastEvent, futureToday, tomorrowEvent),
            )
        )
        val sleep = HealthConnectRepository.SleepStageBreakdown(460, 440, 90, 100, 250, 20, 95, null, null, true)
        val health = HealthConnectRepository.HealthSnapshot(sleep = HealthConnectRepository.SleepResult(sleep, HealthConnectRepository.SleepDisplayMode.YESTERDAY_NIGHT))

        val cards = BriefRelevanceEngine.selectRelevantCards(
            state = state,
            health = health,
            enabledCategories = BriefCategory.defaultEnabledKeys,
            customCards = emptyList(),
            nowMs = nowMs,
            hourOfDay = 9,
            dayOfWeek = Calendar.WEDNESDAY,
        )

        assertTrue(cards.any { it is RelevantBriefCard.Sleep })
        val eventsCard = cards.filterIsInstance<RelevantBriefCard.Events>().firstOrNull()
        assertNotNull(eventsCard)
        assertFalse(eventsCard!!.isTomorrowPreview)
        assertEquals(listOf("Design Sync"), eventsCard.events.map { it.title })
    }

    @Test
    fun `evening hides morning sleep and reminds about tomorrow events`() {
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 23, 20, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val nowMs = cal.timeInMillis
        val finishedToday = SiContextItem("e1", "CALENDAR", "Morning Standup", timestampMs = nowMs - 10 * 3_600_000L)
        val tomorrowEvent = SiContextItem("e2", "CALENDAR", "Dentist Appointment", timestampMs = nowMs + 14 * 3_600_000L)

        val state = BriefState(
            siSnapshot = SystemIntelligenceSnapshot(
                status = SiConnectionStatus.CONNECTED,
                calendarEvents = listOf(finishedToday, tomorrowEvent),
            )
        )
        val sleep = HealthConnectRepository.SleepStageBreakdown(460, 440, 90, 100, 250, 20, 95, null, null, true)
        val health = HealthConnectRepository.HealthSnapshot(sleep = HealthConnectRepository.SleepResult(sleep, HealthConnectRepository.SleepDisplayMode.YESTERDAY_NIGHT))

        val cards = BriefRelevanceEngine.selectRelevantCards(
            state = state,
            health = health,
            enabledCategories = BriefCategory.defaultEnabledKeys,
            customCards = emptyList(),
            nowMs = nowMs,
            hourOfDay = 20,
            dayOfWeek = Calendar.WEDNESDAY,
        )

        assertFalse(cards.any { it is RelevantBriefCard.Sleep })
        val eventsCard = cards.filterIsInstance<RelevantBriefCard.Events>().firstOrNull()
        assertNotNull(eventsCard)
        assertTrue(eventsCard!!.isTomorrowPreview)
        assertEquals(listOf("Dentist Appointment"), eventsCard.events.map { it.title })
    }

    @Test
    fun `BES batteries show when critically low and stay hidden when fully charged`() {
        val lowState = BriefState(
            telemetry = BriefExtendedTelemetry(
                besSnapshot = BesDevicesSnapshot(
                    status = BesConnectionStatus.CONNECTED,
                    devices = listOf(
                        BesDeviceBattery("p1", "Galaxy Tab", "Galaxy Tab", "tablet", percent = 18, charging = false)
                    ),
                )
            )
        )
        val lowCards = BriefRelevanceEngine.selectRelevantCards(
            state = lowState,
            health = null,
            enabledCategories = BriefCategory.defaultEnabledKeys,
            customCards = emptyList(),
            hourOfDay = 15,
            dayOfWeek = Calendar.WEDNESDAY,
        )
        val batCard = lowCards.filterIsInstance<RelevantBriefCard.DeviceBatteries>().firstOrNull()
        assertNotNull(batCard)
        assertTrue(batCard!!.relevanceScore >= 90)

        val fullState = BriefState(
            telemetry = BriefExtendedTelemetry(
                besSnapshot = BesDevicesSnapshot(
                    status = BesConnectionStatus.CONNECTED,
                    devices = listOf(
                        BesDeviceBattery("p1", "Galaxy Tab", "Galaxy Tab", "tablet", percent = 96, charging = false)
                    ),
                )
            )
        )
        val fullCards = BriefRelevanceEngine.selectRelevantCards(
            state = fullState,
            health = null,
            enabledCategories = BriefCategory.defaultEnabledKeys,
            customCards = emptyList(),
            hourOfDay = 9,
            dayOfWeek = Calendar.WEDNESDAY,
        )
        assertFalse(fullCards.any { it is RelevantBriefCard.DeviceBatteries })
    }

    @Test
    fun `monday morning shows weekly wellbeing report while tuesday morning stays quiet`() {
        val wb = DigitalWellbeingSnapshot(
            hasUsagePermission = true,
            totalMinutesToday = 10L,
            weeklyDailyAverageMinutes = 330L,
            weeklyBars = listOf(
                DailyScreenMinutes("M", 360),
                DailyScreenMinutes("T", 300),
                DailyScreenMinutes("W", 240),
                DailyScreenMinutes("T", 280),
                DailyScreenMinutes("F", 260),
                DailyScreenMinutes("S", 120),
                DailyScreenMinutes("S", 150),
            ),
        )
        val state = BriefState(telemetry = BriefExtendedTelemetry(wellbeing = wb))

        val mondayCards = BriefRelevanceEngine.selectRelevantCards(
            state = state,
            health = null,
            enabledCategories = BriefCategory.defaultEnabledKeys,
            customCards = emptyList(),
            hourOfDay = 9,
            dayOfWeek = Calendar.MONDAY,
            isTablet = true,
        )
        val mondayWb = mondayCards.filterIsInstance<RelevantBriefCard.DigitalWellbeing>().firstOrNull()
        assertNotNull(mondayWb)
        assertTrue(mondayWb!!.isWeeklyReport)

        val tuesdayCards = BriefRelevanceEngine.selectRelevantCards(
            state = state,
            health = null,
            enabledCategories = BriefCategory.defaultEnabledKeys,
            customCards = emptyList(),
            hourOfDay = 9,
            dayOfWeek = Calendar.TUESDAY,
            isTablet = true,
        )
        assertFalse(tuesdayCards.any { it is RelevantBriefCard.DigitalWellbeing })
    }

    @Test
    fun `custom card schedule and youtube wellbeing guardrail work accurately`() {
        val morningOnly = CustomBriefCard("c1", "Take vitamins", "Morning habit", "Vitamin D", CustomCardSchedule.MORNING)
        val eveningOnly = CustomBriefCard("c2", "Lock terrace", "Evening habit", "Check doors", CustomCardSchedule.EVENING)
        val state = BriefState(
            telemetry = BriefExtendedTelemetry(
                wellbeing = DigitalWellbeingSnapshot(hasUsagePermission = true, youtubeMinutesToday = 110L),
                youtubePicks = listOf(YouTubePick("Calm visuals", "Relax", "relaxing ambience")),
            )
        )

        val eveningCards = BriefRelevanceEngine.selectRelevantCards(
            state = state,
            health = null,
            enabledCategories = BriefCategory.defaultEnabledKeys,
            customCards = listOf(morningOnly, eveningOnly),
            hourOfDay = 20,
            dayOfWeek = Calendar.WEDNESDAY,
        )
        val customTitles = eveningCards.filterIsInstance<RelevantBriefCard.Custom>().map { it.card.title }
        assertEquals(listOf("Lock terrace"), customTitles)
        // YouTube suppressed because user already spent 110m on YouTube today!
        assertFalse(eveningCards.any { it is RelevantBriefCard.YouTube })
    }

    @Test
    fun `otp filter and real destination extractor reject noise`() {
        val otp = SiContextItem("m1", "NOTIFICATION", "Google", shortDescription = "Your verification code is 482910")
        val chat = SiContextItem("m2", "NOTIFICATION", "Marco · WhatsApp", shortDescription = "Are we still on for dinner at 8?")
        assertTrue(BriefTelemetryCollector.isOtpOrSpamMessage(otp))
        assertFalse(BriefTelemetryCollector.isOtpOrSpamMessage(chat))

        val nowMs = System.currentTimeMillis()
        val holiday = SiContextItem("c1", "CALENDAR", "Immacolata", subtitle = "Holidays in Italy", timestampMs = nowMs + 3_600_000L)
        val online = SiContextItem("c2", "CALENDAR", "Standup", subtitle = "https://meet.google.com/abc-defg", timestampMs = nowMs + 3_600_000L)
        val realVenue = SiContextItem("c3", "CALENDAR", "Dentist", subtitle = "Via Roma 42, Rimini", timestampMs = nowMs + 2 * 3_600_000L)

        assertEquals("" to 0L, BriefTelemetryCollector.extractRealPhysicalDestination(listOf(holiday, online), nowMs))
        val (dest, ts) = BriefTelemetryCollector.extractRealPhysicalDestination(listOf(holiday, online, realVenue), nowMs)
        assertEquals("Via Roma 42, Rimini", dest)
        assertEquals(realVenue.timestampMs, ts)
    }

    @Test
    fun `car card stays hidden when merely bonded and shows when actively connected`() {
        val bondedOnly = BriefState(
            telemetry = BriefExtendedTelemetry(
                carDevices = listOf(WearableBatteryItem("My Car", -1, isCar = true, isConnected = false)),
                isCarActivelyConnected = false,
            )
        )
        val hiddenCards = BriefRelevanceEngine.selectRelevantCards(
            state = bondedOnly,
            health = null,
            enabledCategories = BriefCategory.defaultEnabledKeys,
            customCards = emptyList(),
            hourOfDay = 10,
            dayOfWeek = Calendar.WEDNESDAY,
        )
        assertFalse(hiddenCards.any { it is RelevantBriefCard.CarInfo })

        val activeCar = BriefState(
            telemetry = BriefExtendedTelemetry(
                carDevices = listOf(WearableBatteryItem("My Car", -1, isCar = true, isConnected = true)),
                isCarActivelyConnected = true,
            )
        )
        val shownCards = BriefRelevanceEngine.selectRelevantCards(
            state = activeCar,
            health = null,
            enabledCategories = BriefCategory.defaultEnabledKeys,
            customCards = emptyList(),
            hourOfDay = 10,
            dayOfWeek = Calendar.WEDNESDAY,
        )
        assertTrue(shownCards.any { it is RelevantBriefCard.CarInfo })
    }

    @Test
    fun `noisy conversation and smart home categories are opt-in by default`() {
        assertFalse(BriefCategory.TEXT_MESSAGES.key in BriefCategory.defaultEnabledKeys)
        assertFalse(BriefCategory.COMMUNICATION.key in BriefCategory.defaultEnabledKeys)
        assertFalse(BriefCategory.SMART_HOME.key in BriefCategory.defaultEnabledKeys)
        assertTrue(BriefCategory.WEATHER.key in BriefCategory.defaultEnabledKeys)
        assertTrue(BriefCategory.EVENTS_TASKS.key in BriefCategory.defaultEnabledKeys)
        assertTrue(BriefCategory.NEWS.key in BriefCategory.defaultEnabledKeys)
        assertTrue(BriefCategory.MUSIC_PODCASTS.key in BriefCategory.defaultEnabledKeys)
    }

    @Test
    fun `spotify url and native uri conversion works cleanly`() {
        assertTrue(com.kakao.taxi.ui.RemoteImageCache.isSpotifyLink("https://open.spotify.com/track/6dGnYIeXmHdcikdzNNDMm2?si=abc"))
        assertTrue(com.kakao.taxi.ui.RemoteImageCache.isSpotifyLink("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M"))
        assertEquals(
            "spotify:track:6dGnYIeXmHdcikdzNNDMm2",
            com.kakao.taxi.ui.RemoteImageCache.toSpotifyNativeUri("https://open.spotify.com/intl-it/track/6dGnYIeXmHdcikdzNNDMm2?si=xyz"),
        )
        assertEquals(
            "https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M",
            com.kakao.taxi.ui.RemoteImageCache.toSpotifyWebUrl("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M"),
        )
    }

    @Test
    fun `aicore engine starts unloaded and stays unloaded after close`() {
        val engine = com.kakao.taxi.ai.AiCoreBriefEngine()
        assertFalse(engine.isModelLoaded)
        engine.close()
        assertFalse(engine.isModelLoaded)
    }

    @Test
    fun `all-day events stored at UTC midnight are recognized as all-day`() {
        val utcMidnight = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            set(2026, Calendar.DECEMBER, 26, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val holiday = SiContextItem(
            id = "h1",
            type = "CALENDAR",
            title = "St. Stephen's Day",
            subtitle = "2026-12-26 01:00 • Holidays in Italy",
            timestampMs = utcMidnight,
        )
        assertTrue(BriefRelevanceEngine.isAllDayTimestamp(holiday))

        val timedMeeting = SiContextItem(
            id = "m1",
            type = "CALENDAR",
            title = "Team Sync",
            subtitle = "Room 3",
            timestampMs = utcMidnight + 10 * 3_600_000L + 30 * 60_000L,
        )
        assertFalse(BriefRelevanceEngine.isAllDayTimestamp(timedMeeting))
    }

    @Test
    fun `health stats show across afternoon and night and setup card appears when missing permission`() {
        val midAfternoonHealth = HealthConnectRepository.HealthSnapshot(steps = 5_200L)
        val afternoonCards = BriefRelevanceEngine.selectRelevantCards(
            state = BriefState(),
            health = midAfternoonHealth,
            enabledCategories = BriefCategory.defaultEnabledKeys,
            customCards = emptyList(),
            hourOfDay = 15,
            dayOfWeek = Calendar.WEDNESDAY,
        )
        assertTrue(afternoonCards.any { it is RelevantBriefCard.Energy })

        val nightCards = BriefRelevanceEngine.selectRelevantCards(
            state = BriefState(),
            health = midAfternoonHealth,
            enabledCategories = BriefCategory.defaultEnabledKeys,
            customCards = emptyList(),
            hourOfDay = 23,
            dayOfWeek = Calendar.WEDNESDAY,
        )
        assertTrue(nightCards.any { it is RelevantBriefCard.Energy })

        val setupCards = BriefRelevanceEngine.selectRelevantCards(
            state = BriefState(),
            health = HealthConnectRepository.HealthSnapshot(),
            enabledCategories = BriefCategory.defaultEnabledKeys,
            customCards = emptyList(),
            hourOfDay = 14,
            dayOfWeek = Calendar.WEDNESDAY,
            hcAvailable = true,
            hcPermissionsGranted = false,
            samsungHealthInstalled = true,
        )
        assertTrue(setupCards.any { it is RelevantBriefCard.HealthSetup })
    }

    @Test
    fun `night shows next alarm card or weeknight missing-alarm reminder`() {
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 23, 23, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val nowMs = cal.timeInMillis
        val alarmMs = nowMs + 8L * 3_600_000L

        val withAlarmState = BriefState(
            telemetry = BriefExtendedTelemetry(
                nextAlarm = com.kakao.taxi.data.model.NextAlarmSnapshot(triggerTimeMs = alarmMs, isSet = true),
            )
        )
        val withAlarmCards = BriefRelevanceEngine.selectRelevantCards(
            state = withAlarmState,
            health = null,
            enabledCategories = BriefCategory.defaultEnabledKeys,
            customCards = emptyList(),
            nowMs = nowMs,
            hourOfDay = 23,
            dayOfWeek = Calendar.WEDNESDAY,
        )
        val alarmCard = withAlarmCards.filterIsInstance<RelevantBriefCard.NextAlarm>().firstOrNull()
        assertNotNull(alarmCard)
        assertTrue(alarmCard!!.isSet)

        val noAlarmCards = BriefRelevanceEngine.selectRelevantCards(
            state = BriefState(),
            health = null,
            enabledCategories = BriefCategory.defaultEnabledKeys,
            customCards = emptyList(),
            nowMs = nowMs,
            hourOfDay = 23,
            dayOfWeek = Calendar.WEDNESDAY,
        )
        val missingCard = noAlarmCards.filterIsInstance<RelevantBriefCard.NextAlarm>().firstOrNull()
        assertNotNull(missingCard)
        assertFalse(missingCard!!.isSet)
    }

    @Test
    fun `focus tasks and audio brief script include active user content`() {
        val task = com.kakao.taxi.data.model.BriefTaskItem("t1", "Call dentist", done = false)
        val state = BriefState(
            summary = com.kakao.taxi.data.model.NowBriefSummary(
                daySummary = "Calm sunny afternoon ahead.",
                focus = com.kakao.taxi.data.model.DailyFocus(goal = "Ship NowBrief update", steps = "Run tests. Tag release."),
            ),
            weather = com.kakao.taxi.data.model.WeatherData(cityName = "Turin", condition = "Clear", temperature = 12.0, highTemp = 15.0, lowTemp = 4.0),
        )
        val cards = BriefRelevanceEngine.selectRelevantCards(
            state = state,
            health = HealthConnectRepository.HealthSnapshot(steps = 4500L),
            enabledCategories = BriefCategory.defaultEnabledKeys,
            customCards = emptyList(),
            hourOfDay = 14,
            dayOfWeek = Calendar.WEDNESDAY,
            tasks = listOf(task),
        )
        assertTrue(cards.any { it is RelevantBriefCard.FocusAndTasks })

        // Verify reminders card stays hidden when the user has no personal reminders
        val emptyTaskCards = BriefRelevanceEngine.selectRelevantCards(
            state = state,
            health = HealthConnectRepository.HealthSnapshot(steps = 4500L),
            enabledCategories = BriefCategory.defaultEnabledKeys,
            customCards = emptyList(),
            hourOfDay = 14,
            dayOfWeek = Calendar.WEDNESDAY,
            tasks = emptyList(),
        )
        assertFalse(emptyTaskCards.any { it is RelevantBriefCard.FocusAndTasks })

        val script = com.kakao.taxi.ai.BriefAudioPlayer.buildSpokenScript(
            heroTitle = "Good afternoon",
            heroSubtitle = "Bright skies today.",
            cards = cards,
            state = state,
            health = HealthConnectRepository.HealthSnapshot(steps = 4500L),
        )
        assertTrue(script.contains("Good afternoon"))
        assertTrue(script.contains("Turin"))
        assertTrue(script.contains("4500 steps"))
    }

    @Test
    fun `official Samsung Health energyScore and sleepScore surface even with zero steps`() {
        val shOnlyHealth = HealthConnectRepository.HealthSnapshot(
            energyScore = 88,
            sleepScore = 91,
            sleep = HealthConnectRepository.SleepResult(
                primary = HealthConnectRepository.SleepStageBreakdown(
                    totalMinutes = 470,
                    actualMinutes = 450,
                    deepMinutes = 95,
                    remMinutes = 105,
                    lightMinutes = 250,
                    awakMinutes = 20,
                    efficiency = 96,
                    sessionStart = null,
                    sessionEnd = null,
                    hasStageData = true,
                    officialSleepScore = 91,
                ),
                mode = HealthConnectRepository.SleepDisplayMode.YESTERDAY_NIGHT,
            ),
            source = "samsung_health",
        )
        val cards = BriefRelevanceEngine.selectRelevantCards(
            state = BriefState(),
            health = shOnlyHealth,
            enabledCategories = BriefCategory.defaultEnabledKeys,
            customCards = emptyList(),
            hourOfDay = 8,
            dayOfWeek = Calendar.THURSDAY,
        )
        val sleepCard = cards.filterIsInstance<RelevantBriefCard.Sleep>().firstOrNull()
        val energyCard = cards.filterIsInstance<RelevantBriefCard.Energy>().firstOrNull()
        assertNotNull(sleepCard)
        assertNotNull(energyCard)
        assertEquals(91, sleepCard!!.breakdown.officialSleepScore)
        assertTrue(energyCard!!.leadSentence.contains("88"))
    }
}
