package no.kasseth.ttlauncher.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StationListTest {
    private val p1 = RadioStation("nrk-p1", "NRK P1", "https://lyd.nrk.no/nrk_radio_p1")
    private val p3 = RadioStation("nrk-p3", "NRK P3", "https://lyd.nrk.no/nrk_radio_p3/")
    private val p4 = RadioStation("p4", "P4", "https://p4.example/live")
    private val added = RadioStation("rb-1", "Added", "https://radio.example/stream", added = true)
    private val builtIn = listOf(p1, p3, p4)

    @Test
    fun `built-in stations come first, then the added ones, and hidden ones are only in all`() {
        val lists = stationLists(builtIn, listOf(added), hiddenIds = setOf("nrk-p3"))
        assertEquals(listOf(p1, p4, added), lists.visible)
        assertEquals(listOf(p1, p3, p4, added), lists.all)
        assertEquals(listOf(p3), lists.hidden)
    }

    @Test
    fun `an added station cannot be hidden and is not listed as hidden`() {
        val lists = stationLists(builtIn, listOf(added), hiddenIds = setOf("rb-1"))
        assertTrue(added in lists.visible)
        assertTrue(lists.hidden.isEmpty())
    }

    @Test
    fun `an added station with a built-in id is not listed twice`() {
        val lists = stationLists(builtIn, listOf(p1.copy(added = true)), emptySet())
        assertEquals(builtIn, lists.all)
    }

    @Test
    fun `the wall keeps a hidden station that plays, in its own place`() {
        val lists = stationLists(builtIn, listOf(added), setOf("nrk-p3"))
        assertEquals(listOf(p1, p4, added), wallStations(lists, null))
        assertEquals(listOf(p1, p4, added), wallStations(lists, p4))
        assertEquals(listOf(p1, p3, p4, added), wallStations(lists, p3))
    }

    @Test
    fun `the wall keeps a deleted station that plays, last`() {
        val lists = stationLists(builtIn, emptyList(), emptySet())
        assertEquals(builtIn + added, wallStations(lists, added))
    }

    @Test
    fun `the last visible station cannot be removed`() {
        val one = stationLists(builtIn, emptyList(), setOf("nrk-p1", "nrk-p3"))
        assertEquals(listOf(p4), one.visible)
        assertFalse(canRemove(one, "p4"))
        assertTrue(canRemove(one, "nrk-p1"))
        assertTrue(canRemove(stationLists(builtIn, emptyList(), emptySet()), "p4"))
    }

    @Test
    fun `the same stream is found whatever the scheme, case, slash or query`() {
        assertEquals("lyd.nrk.no/nrk_radio_p3", streamKey("https://Lyd.NRK.no/nrk_radio_p3/"))
        assertEquals(streamKey("https://www.p4.example/live"), streamKey("http://p4.example:8000/live?x=1"))
        assertEquals(p3, stationWithStream(builtIn, "http://lyd.nrk.no/nrk_radio_p3?cb=123"))
        assertEquals(p1, stationWithStream(builtIn, "https://other.example/a", "https://lyd.nrk.no/nrk_radio_p1"))
        assertNull(stationWithStream(builtIn, "https://lyd.nrk.no/nrk_radio_p13"))
        assertNull(stationWithStream(builtIn, null, "not an address"))
    }

    @Test
    fun `only https is https`() {
        assertTrue(isHttps("https://a.example/s"))
        assertTrue(isHttps("HTTPS://a.example/s"))
        assertFalse(isHttps("http://a.example/s"))
        assertFalse(isHttps(null))
        assertFalse(isHttps("a.example/s"))
    }

    @Test
    fun `the resolved address is saved when it is https and lasts`() {
        assertEquals(
            SavedAddress("https://cdn.example/live.mp3?___cb=1234", resolveOnPlay = false),
            addressToSave("https://radio.example/listen", "https://cdn.example/live.mp3?___cb=1234"),
        )
        assertEquals(SavedAddress("https://radio.example/s", false), addressToSave("https://radio.example/s", null))
        assertEquals(SavedAddress("https://radio.example/s", false), addressToSave("https://radio.example/s", ""))
    }

    @Test
    fun `an address with a token or session is not saved, the station's own is, resolved when played`() {
        for (resolved in listOf(
            "https://cdn.example/live.mp3?token=abc",
            "https://cdn.example/live.mp3?listenerid=42",
            "https://cdn.example/live.mp3?session_id=x",
            "https://cdn.example/live.mp3?hdnts=exp=1~hmac=2",
            "https://cdn.example/live.mp3?Expires=1&Signature=x&Key-Pair-Id=y",
            "https://cdn.example/live.mp3;session=abc",
        )) {
            assertEquals(resolved, SavedAddress("https://radio.example/listen", resolveOnPlay = true), addressToSave("https://radio.example/listen", resolved))
        }
    }

    @Test
    fun `http is refused, also behind an https address`() {
        assertNull(addressToSave("http://radio.example/s", null))
        assertNull(addressToSave("https://radio.example/s", "http://cdn.example/s"))
        assertNull(addressToSave("http://radio.example/s", "https://cdn.example/s?token=1"))
    }

    @Test
    fun `a playlist is read each time it is played`() {
        assertEquals(SavedAddress("https://radio.example/listen.pls", true), addressToSave("https://radio.example/listen.pls", null))
        assertTrue(isPlaylistPath("https://a.example/x.M3U"))
        assertFalse(isPlaylistPath("https://a.example/x.m3u8"))
        assertFalse(isPlaylistPath("https://a.example/x.mp3"))
    }

    @Test
    fun `cache busters and ordinary names do not expire`() {
        assertFalse(expires("https://cdn.example/live.mp3?___cb=1234"))
        assertFalse(expires("https://cdn.example/live.mp3?1712345678"))
        assertFalse(expires("https://cdn.example/live.mp3?rp_source=1"))
        assertFalse(expires("https://cdn.example/expressen/live.mp3"))
        assertTrue(expires("https://cdn.example/live.mp3?_token=1"))
        assertTrue(expires("https://cdn.example/live.mp3?session_id=1"))
    }
}
