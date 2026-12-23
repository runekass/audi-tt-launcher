package no.kasseth.ttlauncher.feature.speed

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OverLimitTest {
    /** A margin of 4 km/h: over above 84 at 80, back under at 82. */
    private fun OverLimitTracker.at(time: Long, speed: Float?, limit: Int?) = update(time, speed, limit, marginKmh = 4)

    @Test
    fun warningSpeedIsTheLimitPlusTheMargin() {
        assertEquals(35, warningSpeed(30, 5))
        assertEquals(80, warningSpeed(80, 0))
        assertEquals("never below the limit", 80, warningSpeed(80, -3))
    }

    @Test
    fun aLargerMarginWhileOverIsJudgedAfresh() {
        val tracker = OverLimitTracker()
        tracker.update(0, 88f, 80, marginKmh = 4)
        assertTrue(tracker.update(2_000, 88f, 80, marginKmh = 4).over)
        assertFalse(tracker.update(3_000, 88f, 80, marginKmh = 10).over)
    }

    @Test
    fun overOnlyAfterTwoSecondsAboveTheMargin() {
        val tracker = OverLimitTracker()
        assertFalse(tracker.at(0, 85f, 80).over)
        assertFalse(tracker.at(1_000, 85f, 80).over)
        val state = tracker.at(2_000, 85f, 80)
        assertTrue(state.over)
        assertTrue(state.chime)
        assertFalse("one chime, not one a second", tracker.at(3_000, 86f, 80).chime)
    }

    @Test
    fun withinTheMarginIsNotOver() {
        val tracker = OverLimitTracker()
        repeat(10) { assertFalse(tracker.at(it * 1_000L, 84f, 80).over) }
    }

    @Test
    fun aDipStartsTheTwoSecondsAgain() {
        val tracker = OverLimitTracker()
        tracker.at(0, 85f, 80)
        tracker.at(1_000, 80f, 80)
        assertFalse(tracker.at(2_000, 85f, 80).over)
        assertTrue(tracker.at(4_000, 85f, 80).over)
    }

    @Test
    fun staysOverUntilClearlyUnder() {
        val tracker = OverLimitTracker()
        tracker.at(0, 90f, 80)
        tracker.at(2_000, 90f, 80)
        assertTrue("83 is within 2 of 84", tracker.at(3_000, 83f, 80).over)
        assertFalse(tracker.at(4_000, 82f, 80).over)
    }

    @Test
    fun noSecondChimeForTheSameLimitWithinThirtySeconds() {
        val tracker = OverLimitTracker()
        tracker.at(0, 90f, 80)
        assertTrue(tracker.at(2_000, 90f, 80).chime)
        tracker.at(3_000, 70f, 80)
        tracker.at(10_000, 90f, 80)
        val again = tracker.at(12_000, 90f, 80)
        assertTrue(again.over)
        assertFalse(again.chime)
        tracker.at(13_000, 70f, 80)
        tracker.at(40_000, 90f, 80)
        assertTrue(tracker.at(42_000, 90f, 80).chime)
    }

    @Test
    fun aLowerLimitWhileOverChimesAgain() {
        val tracker = OverLimitTracker()
        tracker.at(0, 90f, 80)
        assertTrue(tracker.at(2_000, 90f, 80).chime)
        assertFalse(tracker.at(3_000, 75f, 60).over)
        assertFalse(tracker.at(4_000, 75f, 60).over)
        assertTrue(tracker.at(5_000, 75f, 60).chime)
    }

    @Test
    fun unknownSpeedOrLimitEndsTheWarning() {
        val tracker = OverLimitTracker()
        tracker.at(0, 90f, 80)
        assertTrue(tracker.at(2_000, 90f, 80).over)
        assertFalse(tracker.at(3_000, 90f, null).over)
        assertFalse(tracker.at(4_000, null, 80).over)
    }

    @Test
    fun chimeIsShortSoftAndStartsAndEndsQuietly() {
        val samples = chimeSamples()
        assertEquals(22_050 * 400 / 1000, samples.size)
        val peak = samples.maxOf { abs(it.toInt()) }
        assertTrue("well below full scale: $peak", peak < Short.MAX_VALUE * 0.35)
        assertTrue(abs(samples.first().toInt()) < 100)
        assertTrue(abs(samples.last().toInt()) < Short.MAX_VALUE * 0.1)
    }
}
