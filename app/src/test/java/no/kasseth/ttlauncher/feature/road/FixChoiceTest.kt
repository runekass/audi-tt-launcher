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
}
