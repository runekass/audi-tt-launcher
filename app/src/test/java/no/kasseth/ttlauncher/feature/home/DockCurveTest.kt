package no.kasseth.ttlauncher.feature.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DockCurveTest {
    @Test
    fun matchesRunesOriginalWithTheLightOverMedia() {
        // Over Media at x 512: #345C74 at x 300 and #2A455C at x 800 lie about 0.21 and 0.05 of the way
        // from the side's #2B4052 to the middle's #54CDEE.
        assertEquals(0.21f, dockLight(512f - 300f), 0.03f)
        assertEquals(0.05f, dockLight(800f - 512f), 0.02f)
    }

    @Test
    fun keepsTheChosenButtonLitAndIsGoneAtTheSides() {
        assertEquals(1f, dockLight(0f), 0f)
        assertTrue(dockLight(60f) > 0.85f)
        assertTrue(dockLight(512f) < 0.001f)
    }

    @Test
    fun fallsFasterThanAStraightFade() {
        // A straight fade over the 512 dp to the side would still be at 0.59 at x 300.
        assertTrue(dockLight(212f) < 1f - 212f / 512f - 0.3f)
    }

    @Test
    fun stopsSpanTheLineAndPeakAtTheCentre() {
        val stops = dockLightStops(centre = 512f, width = 1024f)
        assertEquals(0f, stops.first().first, 0f)
        assertEquals(1f, stops.last().first, 0f)
        assertEquals(1f, stops.maxOf { it.second }, 0f)
        assertEquals(0.5f, stops.maxBy { it.second }.first, 0f)
    }
}
