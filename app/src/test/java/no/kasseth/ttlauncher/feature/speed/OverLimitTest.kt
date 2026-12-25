package no.kasseth.ttlauncher.feature.speed

import kotlin.math.abs
import no.kasseth.ttlauncher.core.model.GlobalSettings
import no.kasseth.ttlauncher.core.model.SpeedMarginMode
import no.kasseth.ttlauncher.feature.alerts.chimeSamples
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OverLimitTest {
    /** A margin of 4 km/h and 2 s: over above 84 at 80 for 2 s, back under at 82. */
    private fun OverLimitTracker.at(time: Long, speed: Float?, limit: Int?) =
        update(time, speed, limit, marginKmh = 4, delayMillis = 2_000)

    @Test
    fun noDelayWarnsAtTheFirstReading() {
        assertTrue(OverLimitTracker().update(0, 85f, 80, marginKmh = 4, delayMillis = 0).over)
    }

    @Test
    fun longerDelayWaits() {
        val tracker = OverLimitTracker()
        (0..4).forEach { assertFalse(tracker.update(it * 1_000L, 90f, 80, 4, delayMillis = 5_000).over) }
        assertTrue(tracker.update(5_000, 90f, 80, 4, delayMillis = 5_000).over)
    }

    @Test
    fun sameKmhForAllIsTheDefault() {
        val settings = GlobalSettings(speedMarginKmh = 7, speedWarningMargins = mapOf(80 to 1))
        assertEquals(7, settings.speedMarginFor(30))
        assertEquals(7, settings.speedMarginFor(80))
    }

    @Test
    fun samePercentForAllIsRoundedToWholeKmh() {
        val settings = GlobalSettings(speedMarginMode = SpeedMarginMode.PERCENT, speedMarginPercent = 5)
        assertEquals(2, settings.speedMarginFor(30))
        assertEquals(3, settings.speedMarginFor(50))
        assertEquals(4, settings.speedMarginFor(80))
        assertEquals(6, settings.speedMarginFor(110))
        assertEquals(0, GlobalSettings.percentOf(80, 0))
    }

    @Test
    fun eachSignNotYetSetStartsAtTheKmhForAll() {
        val settings = GlobalSettings(speedMarginMode = SpeedMarginMode.EACH_SIGN, speedMarginKmh = 6, speedWarningMargins = mapOf(80 to 2))
        assertEquals(2, settings.speedMarginFor(80))
        assertEquals(6, settings.speedMarginFor(110))
    }

    @Test
    fun theDefaultIsTheNorwegianPoliceMargin() {
        val settings = GlobalSettings()
        assertEquals(SpeedMarginMode.KMH, settings.speedMarginMode)
        // 3 km/h up to 100; 3 % above, which at 110 is 3.3, so the warning is above 113.
        for (limit in listOf(5, 20, 30, 40, 50, 60, 70, 80, 90, 100)) assertEquals(limit + 3, warningSpeed(limit, settings.speedMarginFor(limit)))
        assertEquals(113, warningSpeed(110, settings.speedMarginFor(110)))
        assertEquals(3, GlobalSettings.percentOf(110, GlobalSettings.DefaultSpeedPercent))
    }

    @Test
    fun everyNorwegianLimitHasItsOwnSign() {
        assertEquals(listOf(5, 20, 30, 40, 50, 60, 70, 80, 90, 100, 110), GlobalSettings.SpeedLimitsWithMargin)
        val margins = GlobalSettings.SpeedLimitsWithMargin.withIndex().associate { (i, limit) -> limit to i }
        val settings = GlobalSettings(speedMarginMode = SpeedMarginMode.EACH_SIGN, speedWarningMargins = margins)
        for ((limit, margin) in margins) assertEquals(margin, settings.speedMarginFor(limit))
    }

    @Test
    fun otherLimitsUseTheSignBelow() {
        val settings = GlobalSettings(
            speedMarginMode = SpeedMarginMode.EACH_SIGN,
            speedWarningMargins = mapOf(5 to 1, 30 to 2, 110 to 8),
        )
        assertEquals(1, settings.speedMarginFor(3))
        assertEquals(2, settings.speedMarginFor(35))
        assertEquals(8, settings.speedMarginFor(120))
    }

    @Test
    fun warningSpeedIsTheLimitPlusTheMargin() {
        assertEquals(35, warningSpeed(30, 5))
        assertEquals(80, warningSpeed(80, 0))
        assertEquals("never below the limit", 80, warningSpeed(80, -3))
    }

    @Test
    fun aLargerMarginWhileOverIsJudgedAfresh() {
        val tracker = OverLimitTracker()
        tracker.update(0, 88f, 80, marginKmh = 4, delayMillis = 2_000)
        assertTrue(tracker.update(2_000, 88f, 80, marginKmh = 4, delayMillis = 2_000).over)
        assertFalse(tracker.update(3_000, 88f, 80, marginKmh = 10, delayMillis = 2_000).over)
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
