package no.kasseth.ttlauncher.feature.radio

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LogoTrimTest {
    private fun picture(width: Int, height: Int, drawn: (Int, Int) -> Int): IntArray =
        IntArray(width * height) { i -> drawn(i % width, i / width) }

    @Test
    fun cropsTheEmptySpaceRoundADrawnLogo() {
        // A 10 x 8 picture with the logo from (2, 1) to (6, 5).
        val pixels = picture(10, 8) { x, y -> if (x in 2..6 && y in 1..5) 0xFFFFFFFF.toInt() else 0 }
        assertArrayEquals(intArrayOf(2, 1, 7, 6), drawnBounds(pixels, 10, 8))
    }

    @Test
    fun faintEdgesDoNotCountAsDrawn() {
        val pixels = picture(6, 6) { x, y ->
            when {
                x == 3 && y == 3 -> 0xFF000000.toInt()
                else -> 0x08FFFFFF
            }
        }
        assertArrayEquals(intArrayOf(3, 3, 4, 4), drawnBounds(pixels, 6, 6))
    }

    @Test
    fun anEmptyPictureHasNoBounds() {
        assertNull(drawnBounds(IntArray(16), 4, 4))
    }

    @Test
    fun aLargeLogoIsHalvedUntilLessThanTwiceAsLarge() {
        // NRJ's 256 px logo on a 164 px plate was shrunk in one go and its fine letters broke up.
        org.junit.Assert.assertEquals(emptyList<Int>(), halvingSteps(256, 164))
        org.junit.Assert.assertEquals(listOf(240, 120), halvingSteps(480, 100))
        org.junit.Assert.assertEquals(listOf(328, 164), halvingSteps(656, 164))
    }

    @Test
    fun aSmallLogoIsNotHalved() {
        org.junit.Assert.assertEquals(emptyList<Int>(), halvingSteps(100, 164))
        org.junit.Assert.assertEquals(emptyList<Int>(), halvingSteps(100, 0))
    }

    @Test
    fun `a tile takes the bundled logo before the network`() {
        val station = no.kasseth.ttlauncher.core.model.RadioStation(
            "nrj", "NRJ", "https://example.com/stream", logoUrl = "https://example.com/logo.png", logoAsset = "nrj.png",
        )
        assertEquals(listOf("file:///android_asset/logos/nrj.png", "https://example.com/logo.png"), tileLogoSources(station))
        assertEquals(listOf("https://example.com/logo.png"), tileLogoSources(station.copy(logoAsset = null)))
    }
}
