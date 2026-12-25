package no.kasseth.ttlauncher.feature.road

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FixChoiceTest {
    private fun ms(millis: Long) = millis * 1_000_000

    @Test
    fun aRoughNetworkPositionJustAfterAGpsOneIsIgnored() {
        assertFalse(replacesFix(ms(10_400), newAccuracy = 600f, oldNanos = ms(10_000), oldAccuracy = 5f))
    }

    @Test
    fun anOlderPositionNeverReplacesANewerOne() {
        assertFalse(replacesFix(ms(9_000), newAccuracy = 3f, oldNanos = ms(10_000), oldAccuracy = 20f))
        assertFalse(replacesFix(ms(10_000), newAccuracy = 3f, oldNanos = ms(10_000), oldAccuracy = 20f))
    }

    @Test
    fun theNextGpsPositionReplacesTheLastOne() {
        assertTrue(replacesFix(ms(11_000), newAccuracy = 8f, oldNanos = ms(10_000), oldAccuracy = 4f))
    }

    @Test
    fun aRoughPositionIsTakenOnceTheGpsHasBeenQuietForAWhile() {
        assertTrue(replacesFix(ms(12_100), newAccuracy = 600f, oldNanos = ms(10_000), oldAccuracy = 5f))
    }

    private fun gps(millis: Long, accuracy: Float = 5f) = FixReport(ms(millis), accuracy, satellite = true)
    private fun network(millis: Long, accuracy: Float) = FixReport(ms(millis), accuracy, satellite = false)
    private fun FixFilter.takes(report: FixReport, estimating: Boolean = false) = takes(report, estimating, 50f)

    @Test
    fun aNetworkPositionThatClaimsToBeAccurateNeverReplacesAFreshGpsOne() {
        val filter = FixFilter()
        assertTrue(filter.takes(gps(10_000, accuracy = 10f)))
        // Within 10 m of the GPS's own accuracy, and after a pause of over 2 s: both were taken before.
        assertFalse(filter.takes(network(10_400, accuracy = 18f)))
        assertFalse(filter.takes(network(13_000, accuracy = 18f)))
        assertTrue(filter.takes(gps(13_500, accuracy = 10f)))
    }

    @Test
    fun aNetworkPositionIsTakenOnceTheGpsHasBeenGoneTenSeconds() {
        val filter = FixFilter()
        assertTrue(filter.takes(gps(10_000)))
        assertFalse(filter.takes(network(19_900, accuracy = 20f)))
        assertTrue(filter.takes(network(20_000, accuracy = 20f)))
        // The GPS is back, less accurate than the network claims to be: it wins at once.
        assertTrue(filter.takes(gps(20_300, accuracy = 35f)))
    }

    @Test
    fun aNetworkPositionNeverEndsATunnelEstimate() {
        val filter = FixFilter()
        assertTrue(filter.takes(gps(10_000)))
        assertFalse(filter.takes(network(200_000, accuracy = 15f), estimating = true))
        assertTrue(filter.takes(gps(201_000, accuracy = 30f), estimating = true))
    }

    @Test
    fun withoutAnyGpsTheNetworkPositionIsUsed() {
        val filter = FixFilter()
        assertTrue(filter.takes(network(1_000, accuracy = 40f)))
        assertTrue(filter.takes(network(2_000, accuracy = 40f)))
        // A GPS position too rough to use does not count as having GPS.
        assertFalse(filter.takes(gps(2_500, accuracy = 400f)))
        assertTrue(filter.takes(network(3_000, accuracy = 40f)))
    }
}
