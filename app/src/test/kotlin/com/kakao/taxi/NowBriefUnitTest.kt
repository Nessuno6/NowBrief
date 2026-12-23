package com.kakao.taxi

import com.kakao.taxi.data.BriefRelevanceEngine
import com.kakao.taxi.data.RelevantBriefCard
import com.kakao.taxi.data.model.BesConnectionStatus
import com.kakao.taxi.data.model.BesDeviceBattery
import com.kakao.taxi.data.model.BesDevicesSnapshot
import com.kakao.taxi.data.model.BriefCategory
import com.kakao.taxi.data.model.BriefExtendedTelemetry
import com.kakao.taxi.data.model.BriefState
import com.kakao.taxi.data.model.SiConnectionStatus
import com.kakao.taxi.data.model.SiContextItem
import com.kakao.taxi.data.model.SystemIntelligenceSnapshot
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
        assertTrue(GitHubUpdater.isNewerVersion("3.4.0", "3.3.0"))
        assertTrue(GitHubUpdater.isNewerVersion("v4.0.0", "3.3.0"))
        assertTrue(GitHubUpdater.isNewerVersion("3.4.0", "3.4.0-beta.1"))
        assertFalse(GitHubUpdater.isNewerVersion("3.4.0", "3.4.0"))
        assertFalse(GitHubUpdater.isNewerVersion("3.2.9", "3.3.0"))
        assertFalse(GitHubUpdater.isNewerVersion("3.4.0-beta.1", "3.4.0"))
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
        )

        assertFalse(cards.any { it is RelevantBriefCard.Sleep })
        val eventsCard = cards.filterIsInstance<RelevantBriefCard.Events>().firstOrNull()
        assertNotNull(eventsCard)
        assertTrue(eventsCard!!.isTomorrowPreview)
        assertEquals(listOf("Dentist Appointment"), eventsCard.events.map { it.title })
    }

    @Test
    fun `low BES paired device battery triggers DeviceBatteries card`() {
        val state = BriefState(
            telemetry = BriefExtendedTelemetry(
                besSnapshot = BesDevicesSnapshot(
                    status = BesConnectionStatus.CONNECTED,
                    devices = listOf(
                        BesDeviceBattery("p1", "Galaxy Tab", "Galaxy Tab", "tablet", percent = 18, charging = false)
                    ),
                )
            )
        )
        val cards = BriefRelevanceEngine.selectRelevantCards(
            state = state,
            health = null,
            enabledCategories = BriefCategory.defaultEnabledKeys,
            customCards = emptyList(),
            hourOfDay = 15,
        )
        val batCard = cards.filterIsInstance<RelevantBriefCard.DeviceBatteries>().firstOrNull()
        assertNotNull(batCard)
        assertEquals(18, batCard!!.besDevices.first().percent)
    }
}
