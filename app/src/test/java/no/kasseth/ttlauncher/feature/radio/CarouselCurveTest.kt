package no.kasseth.ttlauncher.feature.radio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The curved wall of the media screen, in dp on the head unit's 1024 x 600 screen. */
class CarouselCurveTest {
    /** Every slot, and every quarter step between them, as while the row slides. */
    private val positions = (FirstSlot * 20..LastSlot * 20).map { it / 20f }

    @Test
    fun cardIsJoinedToTheLargeTileOnEveryWidth() {
        // 1024 x 600, and 1280 x 720 drawn at 1067 x 600 dp, where the card stood 9 dp away.
        for (sx in listOf(1f, 1066.67f / FrameWidth, 1.3f)) {
            val (left, width) = mediaCardSpan(sx)
            val tileRight = LargeLeft * sx + (LargeRight - LargeLeft)
            assertEquals("at $sx", tileRight, left, 0.01f)
            assertEquals("at $sx", CardRight * sx, left + width, 0.01f)
        }
        assertEquals(332f to 272f, mediaCardSpan(1f))
    }

    @Test
    fun wallHeightFollowsRunesPoints() {
        assertEquals(186f, wallHeight(0f), 0.01f)
        assertEquals(92f, wallHeight(230f), 0.01f)
        assertEquals(77f, wallHeight(336f), 0.01f)
        assertEquals(204f, wallHeight(1024f), 0.01f)
        assertEquals((77f + 80f) / 2, wallHeight(478f), 0.01f)
        assertTrue("goes on rising past the right edge", wallHeight(1068f) > 204f)
        assertTrue("and past the left", wallHeight(-13f) > 186f)
        assertEquals(WallMiddle, (wallTop(500f) + wallBottom(500f)) / 2, 0.01f)
    }

    @Test
    fun tileEdgesMeetTheWall() {
        for (s in positions) {
            val tile = wallTile(s)!!
            assertEquals(wallTop(tile.left), tile.topLeft, 0.001f)
            assertEquals(wallTop(tile.right), tile.topRight, 0.001f)
            assertEquals(wallBottom(tile.left), tile.bottomLeft, 0.001f)
            assertEquals(wallBottom(tile.right), tile.bottomRight, 0.001f)
            assertTrue(tile.right > tile.left)
        }
    }

    @Test
    fun gapsStayTheSameAndTilesNeverOverlapWhileSliding() {
        for (s in positions) {
            val next = wallTile(s + 1) ?: continue
            val gap = next.left - wallTile(s)!!.right
            assertTrue("gap $gap at $s", gap in 4.999f..6.001f)
        }
    }

    @Test
    fun restingEdgesAreRunesAndSlidingMovesAlongThem() {
        assertEquals(336f, wallTile(1f)!!.left, 0.001f)
        assertEquals(402f, wallTile(1f)!!.right, 0.001f)
        assertEquals(-13f, wallTile(-2f)!!.left, 0.001f)
        assertEquals(1068f, wallTile(10f)!!.right, 0.001f)
        val half = wallTile(4.5f)!!
        assertEquals((549f + 620f) / 2, half.left, 0.001f)
        assertNull(wallTile(FirstSlot - 0.1f))
        assertNull(wallTile(LastSlot + 0.1f))
        assertTrue("the end slots lie off the screen", wallTile(FirstSlot.toFloat())!!.right < 0f)
        assertTrue(wallTile(LastSlot.toFloat())!!.left > 1024f)
    }

    @Test
    fun theLargeTileCoversSlotZero() {
        val zero = wallTile(0f)!!
        assertTrue(zero.left >= LargeLeft && zero.right <= LargeRight)
        assertTrue(zero.topLeft >= LargeTop && zero.bottomLeft <= LargeBottom)
    }

    @Test
    fun theReflectionHangsUnderTheLowerEdge() {
        val tile = wallTile(2f)!!
        val m = tile.mirrored()
        // Bottom left and right of the mirror are just under the wall's lower edge.
        assertEquals(tile.bottomLeft + ReflectionGap, m[7], 0.001f)
        assertEquals(tile.bottomRight + ReflectionGap, m[5], 0.001f)
        assertEquals(tile.bottomLeft - tile.topLeft, m[1] - m[7], 0.001f)
    }

    @Test
    fun tapsFindTheirSlotAndStationsRepeatRoundTheRing() {
        assertEquals(1, slotAt(340f))
        assertNull("in a gap", slotAt(404f))
        assertEquals(-1, slotAt(100f))
        // Twelve stations fill fourteen slots, so the ring repeats.
        assertEquals(11, stationInSlot(0, -1, 12))
        assertEquals(1, stationInSlot(3, 10, 12))
        assertEquals(0, stationInSlot(0, 0, 2))
        assertEquals(1, stationInSlot(0, 3, 2))
    }

    @Test
    fun seeThroughLogosHaveRunesPlates() {
        assertEquals(0x12306BL, logoPlate("nrk-p1-trondelag"))
        assertEquals(0xFFFFFFL, logoPlate("p4"))
        assertNull(logoPlate("nrj"))
    }

    @Test
    fun theMirrorIsAThirdUnderTheLargeTileOnly() {
        assertEquals(1f / 3f, mirrorShare(0f), 0.001f)
        assertEquals(1f, mirrorShare(1f), 0f)
        assertEquals(1f, mirrorShare(-3f), 0f)
        // Half way along a slide, half way between.
        assertEquals(2f / 3f, mirrorShare(0.5f), 0.001f)
    }
}
