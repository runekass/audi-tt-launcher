package no.kasseth.ttlauncher.feature.maps

import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Places found through Google: labels, numbering, renaming and the 30-day position limit. */
class GooglePlaceTest {
    private val day = TimeUnit.DAYS.toMillis(1)
    private val now = 100 * day

    private fun google(label: String, id: String, fetchedAt: Long? = now) =
        Place(label, "", lat = 63.0, lon = 10.0, placeId = id, fetchedAt = fetchedAt)

    @Test
    fun `the label is the typed words, trimmed, with a capital first letter`() {
        assertEquals("Moa", cleanLabel("  moa "))
        assertEquals("Oslo s", cleanLabel("oslo   s"))
        assertEquals("", cleanLabel("   "))
        assertEquals(MaxPlaceLabelLength, cleanLabel("x".repeat(100)).length)
    }

    @Test
    fun `another place with the same label gets a number`() {
        val recent = listOf(google("Moa", "id-1"), google("Moa 2", "id-2"))
        assertEquals("Moa 3", labelFor("moa", "id-3", recent))
        assertEquals("Moa", labelFor("moa", "id-3", emptyList()))
    }

    @Test
    fun `the same place keeps the label it has`() {
        val recent = listOf(google("Mum's", "id-1"))
        assertEquals("Mum's", labelFor("moa", "id-1", recent))
    }

    @Test
    fun `two places with the same label are never replaced by each other`() {
        val first = google("Moa", "id-1")
        val second = google("Moa 2", "id-2")
        val recent = listOf(first).withRecent(second)
        assertEquals(listOf(second, first), recent)
        // An address place of the same name stays too.
        val address = Place("Moa", "Moa, Ålesund")
        assertEquals(3, recent.withRecent(address).size)
    }

    @Test
    fun `renaming numbers a name another place has, and leaves the others`() {
        val recent = listOf(google("Moa", "id-1"), google("Work", "id-2"), Place("Home", "Storgata 1"))
        val renamed = recent.renamed(recent[1], " moa ")
        assertEquals(listOf("Moa", "Moa 2", "Home"), renamed.map { it.name })
        assertEquals(recent, recent.renamed(recent[1], "   "))
        assertEquals(listOf("Moa", "Work", "Hjemme"), recent.renamed(recent[2], "hjemme").map { it.name })
    }

    @Test
    fun `a position older than 30 days is dropped, the place ID is kept`() {
        val old = google("Moa", "id-1", fetchedAt = now - 31 * day)
        val fresh = google("Work", "id-2", fetchedAt = now - 29 * day)
        val address = Place("Home", "Storgata 1", 59.0, 10.0)
        val kept = listOf(old, fresh, address).withoutOldPositions(now)
        assertEquals(Place("Moa", "", placeId = "id-1"), kept[0])
        assertEquals(fresh, kept[1])
        assertEquals("address places are not Google's", address, kept[2])
    }

    @Test
    fun `an old position is never used, even before it is dropped`() {
        assertNull(google("Moa", "id-1", fetchedAt = now - 30 * day).positionAt(now))
        assertNull(google("Moa", "id-1", fetchedAt = null).positionAt(now))
        assertNull("a clock set back does not make it new", google("Moa", "id-1", fetchedAt = now + day).positionAt(now))
        assertEquals(63.0 to 10.0, google("Moa", "id-1", fetchedAt = now - day).positionAt(now))
    }

    @Test
    fun `Google's name and address are never saved`() {
        val place = Place.google("Moa", PlaceFix("ChIJexample", 62.47, 6.33), now)
        val saved = encodePlaces(listOf(place))
        assertFalse(saved.contains("Moa, Ålesund"))
        assertFalse(saved.contains("Norge"))
        assertEquals(listOf(place), decodePlaces(saved))
        assertTrue(place.address.isEmpty())
    }

    @Test
    fun `places saved before Google search still load`() {
        val old = """[{"name":"Home","address":"Storgata 1","lat":59.0,"lon":10.0}]"""
        assertEquals(listOf(Place("Home", "Storgata 1", 59.0, 10.0)), decodePlaces(old))
    }

    @Test
    fun `Google Maps gets the place ID with its position, or its label when the position is too old`() {
        assertEquals(
            "https://www.google.com/maps/dir/?api=1&destination=63.0,10.0&destination_place_id=id-1" +
                "&travelmode=driving&dir_action=navigate",
            navigationUri(google("Moa", "id-1", fetchedAt = now - day), now),
        )
        assertEquals(
            "https://www.google.com/maps/dir/?api=1&destination=Moa%202&destination_place_id=id-1" +
                "&travelmode=driving&dir_action=navigate",
            navigationUri(google("Moa 2", "id-1", fetchedAt = now - 40 * day), now),
        )
        assertEquals("geo:0,0?q=Moa", searchUri(google("Moa", "id-1", fetchedAt = null), now))
        assertEquals("geo:63.0,10.0", searchUri(google("Moa", "id-1"), now))
    }
}
