package no.kasseth.ttlauncher.feature.traffic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SourceAgeTest {
    private val fetchedAt = 1_800_000_000_000L

    @Test
    fun ageOfACopy() {
        assertEquals(120_000L, copyAgeMillis(fetchedAt, fetchedAt + 120_000))
        assertEquals(0L, copyAgeMillis(fetchedAt, fetchedAt))
        assertFalse(fetchDue(copyAgeMillis(fetchedAt, fetchedAt + 60_000), RoadMessagesAge.intervalMillis, needsNewBox = false))
    }

    @Test
    fun clockBehindTheFetchIsNotChecked() {
        // The clock was set back after the fetch (a wrong time from the head unit, or GPS time arriving).
        val age = copyAgeMillis(fetchedAt, fetchedAt - 2 * 60 * 60_000L)
        assertNull("not a fresh age of 0", age)
        assertEquals(Freshness.NOT_CHECKED, RoadMessagesAge.freshness(age))
        assertTrue("fetched again", fetchDue(age, RoadMessagesAge.intervalMillis, needsNewBox = false))
    }
}
