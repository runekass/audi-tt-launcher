package no.kasseth.ttlauncher.feature.radio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The carousel on the head unit's 1024 dp wide screen, less the screen's margins. */
class CarouselCurveTest {
    private val width = 992f

    @Test
    fun currentTileStandsLeftOfTheMiddle() {
        val current = carouselPose(0f, width)!!
        assertEquals(CurrentTile, current.size)
        assertEquals(width * 0.23f, current.x, 0.01f)
        assertEquals(1f, current.alpha)
        assertEquals(0f, current.turn)
        assertTrue("in front of every other tile", (-TilesLeft..tilesRight(width)).filter { it != 0 }.all { carouselPose(it.toFloat(), width)!!.z < current.z })
    }

    @Test
    fun tilesBehindTheCardAreDimAndPastItBrightAndGrowing() {
        val (cardStart, cardEnd) = cardSpan(width)
        val right = (1..tilesRight(width)).map { carouselPose(it.toFloat(), width)!! }
        val behind = right.filter { it.behindCard }
        val past = right.filter { !it.behindCard }
        assertTrue("some under the card", behind.isNotEmpty())
        assertTrue("some past it", past.size >= 3)
        behind.forEach {
            assertTrue(it.alpha < 0.5f)
            assertTrue("under the card", it.x - it.size / 2 >= cardStart && it.x + it.size / 2 <= cardEnd + 10f)
        }
        past.forEach {
            assertEquals(1f, it.alpha)
            assertTrue("past the card", it.x - it.size / 2 > cardEnd)
        }
        past.zipWithNext().forEach { (a, b) ->
            assertTrue("larger towards the edge", b.size > a.size)
            assertTrue("further turned", b.turn <= a.turn)
            assertTrue("over the one before", b.z > a.z)
        }
        assertTrue("the last reaches the right edge", past.last().x + past.last().size / 2 >= width)
    }

    @Test
    fun tilesOnTheLeftAreTurnedSmallerAndDimmer() {
        val left = (1..TilesLeft).map { carouselPose(-it.toFloat(), width)!! }
        left.forEach { assertTrue("turned", it.turn > 0f) }
        left.zipWithNext().forEach { (near, far) ->
            assertTrue(far.x < near.x)
            assertTrue(far.size < near.size)
            assertTrue(far.alpha < near.alpha)
            assertTrue(far.z < near.z)
        }
        assertNull("none further left", carouselPose(-TilesLeft - 0.5f, width))
        assertNull("none past the right edge", carouselPose(tilesRight(width) + 0.5f, width))
    }

    @Test
    fun slidingIsBetweenTheSteps() {
        val a = carouselPose(0f, width)!!
        val b = carouselPose(1f, width)!!
        val half = carouselPose(0.5f, width)!!
        assertEquals((a.x + b.x) / 2, half.x, 0.01f)
        assertEquals((a.size + b.size) / 2, half.size, 0.01f)
        assertNotNull(carouselPose(-2.25f, width))
    }

    @Test
    fun moreStationsShowOnTheRight() {
        // Twelve stations: steps -3 to 8, the short way round never on the far side.
        assertEquals(8f, wrapSteps(8f, 12))
        assertEquals(-3f, wrapSteps(9f, 12))
        assertEquals(-1f, wrapSteps(11f, 12))
        assertEquals(2f, wrapSteps(-10f, 12))
        assertEquals(0.5f, wrapSteps(12.5f, 12), 1e-4f)
    }
}
