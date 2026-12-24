package no.kasseth.ttlauncher.feature.maps

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaceTest {
    private fun place(i: Int) = Place("Place $i", "Street $i, Oslo")

    @Test
    fun `the newest place comes first`() {
        val recent = listOf(place(1), place(2)).withRecent(place(3))
        assertEquals(listOf(place(3), place(1), place(2)), recent)
    }

    @Test
    fun `a place driven to again moves to the top without a second entry`() {
        val again = Place("Home", "STREET 2, OSLO", 59.9, 10.7)
        val recent = listOf(place(1), place(2), place(3)).withRecent(again)
        assertEquals(listOf(again, place(1), place(3)), recent)
    }

    @Test
    fun `only the newest places are kept`() {
        val recent = (1..MaxRecentPlaces).map(::place).withRecent(place(99))
        assertEquals(MaxRecentPlaces, recent.size)
        assertEquals(place(99), recent.first())
        assertEquals(place(MaxRecentPlaces - 1), recent.last())
    }

    @Test
    fun `places survive saving`() {
        val places = listOf(Place("Jernbanetorget", "Jernbanetorget, Oslo", 59.911, 10.750), place(2))
        assertEquals(places, decodePlaces(encodePlaces(places)))
    }

    @Test
    fun `damaged or missing text gives no places`() {
        assertEquals(emptyList<Place>(), decodePlaces(null))
        assertEquals(emptyList<Place>(), decodePlaces("not json"))
    }
}
