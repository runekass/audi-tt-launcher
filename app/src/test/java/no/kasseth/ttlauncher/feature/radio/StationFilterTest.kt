package no.kasseth.ttlauncher.feature.radio

import no.kasseth.ttlauncher.core.model.RadioStation
import no.kasseth.ttlauncher.core.model.stepIn
import org.junit.Assert.assertEquals
import org.junit.Test

class StationFilterTest {
    private val p1 = RadioStation("nrk-p1", "NRK P1 Trøndelag", "https://a")
    private val p3 = RadioStation("nrk-p3", "NRK P3", "https://b")
    private val p4 = RadioStation("p4", "P4 Lyden av Norge", "https://c")
    private val jazz = RadioStation("nrk-jazz", "NRK Jazz", "https://d")
    private val all = listOf(p1, p3, p4, jazz)

    @Test
    fun `without typing every station is listed, in the wall's order`() {
        assertEquals(all, stationsMatching(all, ""))
        assertEquals(all, stationsMatching(all, "   "))
    }

    @Test
    fun `every word must be in the name, in any order and case`() {
        assertEquals(listOf(p1), stationsMatching(all, "trøndelag nrk"))
        assertEquals(listOf(p1, p3, jazz), stationsMatching(all, "NRK"))
        assertEquals(listOf(jazz), stationsMatching(all, "jaz"))
        assertEquals(emptyList<RadioStation>(), stationsMatching(all, "nrk rock"))
    }

    @Test
    fun `spaces and dashes do not count`() {
        assertEquals(listOf(p4), stationsMatching(all, "p 4"))
        assertEquals(listOf(p3), stationsMatching(all, "nrkp3"))
    }

    @Test
    fun `the round buttons step through every station on the wall, wrapping, and start at an end with none playing`() {
        assertEquals(p3, stepIn(all, p1.id, 1))
        assertEquals(jazz, stepIn(all, p1.id, -1))
        assertEquals(p1, stepIn(all, jazz.id, 1))
        assertEquals(p1, stepIn(all, "", 1))
        assertEquals(jazz, stepIn(all, "", -1))
    }
}
