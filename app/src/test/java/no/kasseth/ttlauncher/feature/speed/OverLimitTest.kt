package no.kasseth.ttlauncher.feature.speed

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OverLimitTest {
    @Test
    fun smallMarginGrowsOnFastRoads() {
        assertEquals(33, warningSpeed(30))
        assertEquals(53, warningSpeed(50))
        assertEquals(84, warningSpeed(80))
        assertEquals(116, warningSpeed(110))
    }

    @Test
    fun overOnlyAfterTwoSecondsAboveTheMargin() {
        val tracker = OverLimitTracker()
        assertFalse(tracker.update(0, 85f, 80).over)
        assertFalse(tracker.update(1_000, 85f, 80).over)
        val state = tracker.update(2_000, 85f, 80)
        assertTrue(state.over)
        assertTrue(state.chime)
        assertFalse("one chime, not one a second", tracker.update(3_000, 86f, 80).chime)
    }

    @Test
    fun withinTheMarginIsNotOver() {
        val tracker = OverLimitTracker()
        repeat(10) { assertFalse(tracker.update(it * 1_000L, 84f, 80).over) }
    }

    @Test
    fun aDipStartsTheTwoSecondsAgain() {
        val tracker = OverLimitTracker()
        tracker.update(0, 85f, 80)
        tracker.update(1_000, 80f, 80)
        assertFalse(tracker.update(2_000, 85f, 80).over)
        assertTrue(tracker.update(4_000, 85f, 80).over)
    }

    @Test
    fun staysOverUntilClearlyUnder() {
        val tracker = OverLimitTracker()
        tracker.update(0, 90f, 80)
        tracker.update(2_000, 90f, 80)
        assertTrue("83 is within 2 of 84", tracker.update(3_000, 83f, 80).over)
        assertFalse(tracker.update(4_000, 82f, 80).over)
    }

    @Test
    fun noSecondChimeForTheSameLimitWithinThirtySeconds() {
        val tracker = OverLimitTracker()
        tracker.update(0, 90f, 80)
        assertTrue(tracker.update(2_000, 90f, 80).chime)
        tracker.update(3_000, 70f, 80)
        tracker.update(10_000, 90f, 80)
        val again = tracker.update(12_000, 90f, 80)
        assertTrue(again.over)
        assertFalse(again.chime)
        tracker.update(13_000, 70f, 80)
        tracker.update(40_000, 90f, 80)
        assertTrue(tracker.update(42_000, 90f, 80).chime)
    }

    @Test
    fun aLowerLimitWhileOverChimesAgain() {
        val tracker = OverLimitTracker()
        tracker.update(0, 90f, 80)
        assertTrue(tracker.update(2_000, 90f, 80).chime)
        assertFalse(tracker.update(3_000, 75f, 60).over)
        assertFalse(tracker.update(4_000, 75f, 60).over)
        assertTrue(tracker.update(5_000, 75f, 60).chime)
    }

    @Test
    fun unknownSpeedOrLimitEndsTheWarning() {
        val tracker = OverLimitTracker()
        tracker.update(0, 90f, 80)
        assertTrue(tracker.update(2_000, 90f, 80).over)
        assertFalse(tracker.update(3_000, 90f, null).over)
        assertFalse(tracker.update(4_000, null, 80).over)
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
