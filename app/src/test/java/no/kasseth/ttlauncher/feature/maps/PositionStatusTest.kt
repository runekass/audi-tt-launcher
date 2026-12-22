package no.kasseth.ttlauncher.feature.maps

import org.junit.Assert.assertEquals
import org.junit.Test

class PositionStatusTest {
    @Test
    fun `only a fresh, accurate position counts as good`() {
        assertEquals(PositionStatus.OFF, positionStatus(permitted = false, accuracyMeters = 5f, ageMillis = 0))
        assertEquals(PositionStatus.SEARCHING, positionStatus(permitted = true, accuracyMeters = null, ageMillis = null))
        assertEquals(PositionStatus.GOOD, positionStatus(true, UNCERTAIN_METERS, STALE_AFTER_MILLIS))
        assertEquals(PositionStatus.UNCERTAIN, positionStatus(true, UNCERTAIN_METERS + 1, 0))
        assertEquals(PositionStatus.UNCERTAIN, positionStatus(true, 5f, STALE_AFTER_MILLIS + 1))
    }
}
