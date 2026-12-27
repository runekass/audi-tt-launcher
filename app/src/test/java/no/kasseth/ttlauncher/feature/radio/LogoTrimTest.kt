package no.kasseth.ttlauncher.feature.radio

import org.junit.Assert.assertArrayEquals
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
}
