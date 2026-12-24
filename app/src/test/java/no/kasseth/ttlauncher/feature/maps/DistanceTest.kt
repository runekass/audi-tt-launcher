package no.kasseth.ttlauncher.feature.maps

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class DistanceTest {
    @Test
    fun metresNearTheTurn() {
        assertEquals("80 m", formatDistance(83, Locale.ROOT))
        assertEquals("300 m", formatDistance(310, Locale.ROOT))
        assertEquals("900 m", formatDistance(915, Locale.ROOT))
    }

    @Test
    fun kilometresFurtherAway() {
        assertEquals("1.0 km", formatDistance(960, Locale.ROOT))
        assertEquals("7.0 km", formatDistance(7_040, Locale.ROOT))
        assertEquals("13 km", formatDistance(12_800, Locale.ROOT))
    }

    @Test
    fun theDecimalFollowsTheLanguage() {
        assertEquals("2,5 km", formatDistance(2_500, Locale.forLanguageTag("nb-NO")))
    }
}
