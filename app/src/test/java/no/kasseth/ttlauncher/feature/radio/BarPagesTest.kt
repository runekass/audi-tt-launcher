package no.kasseth.ttlauncher.feature.radio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BarPagesTest {
    @Test
    fun fiveAPage() {
        assertEquals(1, pageCount(0))
        assertEquals(1, pageCount(5))
        assertEquals(2, pageCount(6))
        assertEquals(3, pageCount(11))
        assertEquals(0 until 5, pageItems(0, 12))
        assertEquals(10 until 12, pageItems(2, 12))
        assertEquals(IntRange.EMPTY, pageItems(0, 0))
    }

    @Test
    fun thePlayingStationsPage() {
        assertEquals(0, pageOf(4, 12))
        assertEquals(1, pageOf(5, 12))
        assertEquals(2, pageOf(11, 12))
        assertNull("not a favourite", pageOf(-1, 12))
        assertNull(pageOf(12, 12))
    }

    @Test
    fun pageKeptWithinThePages() {
        // A favourite removed while the third page shows: the second is the last there is.
        assertEquals(1, clampPage(2, 10))
        assertEquals(0, clampPage(-1, 10))
        assertEquals(0, clampPage(3, 0))
        assertEquals(5 until 10, pageItems(2, 10))
    }
}
