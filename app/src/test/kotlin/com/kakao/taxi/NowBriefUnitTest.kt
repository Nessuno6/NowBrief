package com.kakao.taxi

import com.kakao.taxi.data.model.SiConnectionStatus
import com.kakao.taxi.data.model.SiContextItem
import com.kakao.taxi.data.model.SystemIntelligenceSnapshot
import com.kakao.taxi.data.repository.NowBriefRepository
import com.kakao.taxi.updater.GitHubUpdater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NowBriefUnitTest {

    @Test
    fun `isNewerVersion compares semantic versions accurately`() {
        assertTrue(GitHubUpdater.isNewerVersion("3.2.1", "3.2.0"))
        assertTrue(GitHubUpdater.isNewerVersion("v4.0.0", "3.2.0"))
        assertTrue(GitHubUpdater.isNewerVersion("3.2.0", "3.2.0-beta.1"))
        assertFalse(GitHubUpdater.isNewerVersion("3.2.0", "3.2.0"))
        assertFalse(GitHubUpdater.isNewerVersion("3.1.9", "3.2.0"))
        assertFalse(GitHubUpdater.isNewerVersion("3.2.0-beta.1", "3.2.0"))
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
    fun `system intelligence snapshot tracks personal context presence`() {
        val empty = SystemIntelligenceSnapshot(status = SiConnectionStatus.CONNECTED)
        assertFalse(empty.hasPersonalContext)

        val withEvent = empty.copy(
            calendarEvents = listOf(
                SiContextItem(id = "cal-1", type = "CALENDAR", title = "Design Review")
            )
        )
        assertTrue(withEvent.hasPersonalContext)
    }
}
