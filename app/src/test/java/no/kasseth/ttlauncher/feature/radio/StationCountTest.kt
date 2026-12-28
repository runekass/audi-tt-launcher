package no.kasseth.ttlauncher.feature.radio

import no.kasseth.ttlauncher.core.model.RadioStation
import org.junit.Assert.assertEquals
import org.junit.Test

/** The wall and the search with as few and as many stations as Rune may keep. */
class StationCountTest {
    private fun stations(count: Int) = (1..count).map { RadioStation("s$it", "Station $it", "https://s$it.example/live") }

    @Test
    fun `every slot on the wall shows a station, round the ring, with 1, 2, 5 and 40`() {
        for (count in listOf(1, 2, 5, 40)) {
            for (base in listOf(-41, -1, 0, 1, count - 1, count, 3 * count + 2)) {
                for (slot in (FirstSlot - 1)..(LastSlot + 1)) {
                    val index = stationInSlot(base, slot, count)
                    assertEquals("count $count, base $base, slot $slot", Math.floorMod(base + slot, count), index)
                    check(index in 0 until count)
                }
            }
            // Next from the last goes to the first.
            assertEquals(0, stationInSlot(count - 1, 1, count))
            assertEquals(count - 1, stationInSlot(0, -1, count))
        }
    }

    @Test
    fun `the search finds stations with 1, 2, 5 and 40`() {
        for (count in listOf(1, 2, 5, 40)) {
            val all = stations(count)
            assertEquals(all, stationsMatching(all, ""))
            assertEquals(listOf(all.last()), stationsMatching(all, "station $count").filter { it.name == "Station $count" })
            assertEquals(emptyList<RadioStation>(), stationsMatching(all, "nothing"))
        }
        assertEquals(listOf("s4", "s40"), stationsMatching(stations(40), "station 4").map { it.id }.filter { it == "s4" || it == "s40" })
    }
}
