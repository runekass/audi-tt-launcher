package no.kasseth.ttlauncher.feature.road

import no.kasseth.ttlauncher.feature.speed.OverLimitTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeedReadingsTest {
    private val readings = SpeedReadings()

    private fun at(second: Int, speed: Float?, accuracy: Float?) = readings.update(second * 1_000L, speed, accuracy)

    @Test
    fun aSureSpeedIsUsedAsItIs() {
        assertEquals(20f, at(0, 20f, 0.5f))
        assertEquals(12f, at(1, 12f, 2f))
    }

    @Test
    fun aSpeedWithoutAnAccuracyIsUsedAsItIs() {
        assertEquals(20f, at(0, 20f, null))
    }

    @Test
    fun aLessSureSpeedIsTheMiddleOfTheLastThree() {
        at(0, 20f, 1f)
        at(1, 21f, 1f)
        assertEquals(21f, at(2, 22f, 3f))
    }

    @Test
    fun oneWrongReadingDoesNotCount() {
        at(0, 20f, 1f)
        at(1, 20f, 3f)
        assertEquals(20f, at(2, 35f, 3.5f))
        assertEquals(20f, at(3, 20f, 3f))
    }

    @Test
    fun aLessSureSpeedAloneIsNotUsed() {
        assertNull(at(0, 20f, 3f))
        assertNull(at(1, 20f, 3f))
        assertEquals(20f, at(2, 20f, 3f))
    }

    @Test
    fun oldReadingsAreNotUsedAfterAGap() {
        at(0, 20f, 1f)
        at(1, 20f, 1f)
        assertNull(at(20, 12f, 3f))
    }

    @Test
    fun aSpeedTheGpsHardlyTrustsIsNeverUsed() {
        at(0, 20f, 1f)
        at(1, 20f, 1f)
        assertNull(at(2, 20f, 4.5f))
        assertNull(at(3, null, null))
    }

    @Test
    fun resetForgetsTheReadings() {
        at(0, 20f, 1f)
        at(1, 20f, 1f)
        readings.reset()
        assertNull(at(2, 20f, 3f))
    }

    /** From a recorded drive (2026-12-26): the GPS was less sure of the speed for up to 39 s, and the warning kept ending. */
    @Test
    fun theSpeedWarningStaysOnWhileTheGpsIsLessSure() {
        val tracker = OverLimitTracker()
        var over = false
        for (second in 0..40) {
            val accuracy = if (second in 6..35) 2.6f else 1.2f
            val speed = at(second, 25f, accuracy)?.times(3.6f)
            over = tracker.update(second * 1_000L, speed, limit = 80, marginKmh = 3, delayMillis = 2_000).over
            if (second >= 2) assertTrue("ended after $second s", over)
        }
        assertTrue(over)
    }
}
