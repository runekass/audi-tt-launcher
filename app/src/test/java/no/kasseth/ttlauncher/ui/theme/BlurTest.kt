package no.kasseth.ttlauncher.ui.theme

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BlurTest {
    private fun line(width: Int, height: Int, x: Int): IntArray =
        IntArray(width * height) { if (it % width == x) 255 else 0 }

    @Test
    fun aThinLineSpreadsSoftlyToBothSides() {
        val blurred = blurAlpha(line(21, 21, 10), 21, 21, radius = 4)
        val row = (0 until 21).map { blurred[10 * 21 + it] }
        // Brightest on the line, falling off evenly to both sides and gone far away.
        assertEquals(row.max(), row[10])
        for (d in 1..9) assertEquals(row[10 - d], row[10 + d])
        for (d in 1..9) assertTrue(row[10 + d] <= row[10 + d - 1])
        assertTrue(row[13] > 0)
        assertEquals(0, row[20])
    }

    @Test
    fun keepsTheGlowsFollowingTheLinesNotARoundDisc() {
        // A vertical line stays a soft vertical band: no light far above or below its ends' columns.
        val blurred = blurAlpha(line(21, 21, 10), 21, 21, radius = 4)
        assertTrue(blurred[10 * 21 + 10] > 0)
        assertEquals(0, blurred[10 * 21 + 1])
    }

    @Test
    fun noRadiusLeavesItAsItIs() {
        val picture = line(5, 5, 2)
        assertArrayEquals(picture, blurAlpha(picture, 5, 5, radius = 0))
    }
}
