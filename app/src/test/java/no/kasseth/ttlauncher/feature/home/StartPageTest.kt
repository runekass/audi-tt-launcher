package no.kasseth.ttlauncher.feature.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StartPageTest {
    @Test
    fun `the map page comes first and the saved pages follow`() {
        assertEquals(1, pagerPageCount(0))
        assertEquals(4, pagerPageCount(3))
        assertNull(savedPageAt(MapPageIndex))
        assertEquals(0, savedPageAt(1))
        assertEquals(2, savedPageAt(3))
    }

    @Test
    fun `only the page shown may have a map`() {
        assertTrue(mayShowMap(pagerPage = 0, currentPage = 0))
        assertFalse(mayShowMap(pagerPage = 1, currentPage = 0))
        assertTrue(mayShowMap(pagerPage = 2, currentPage = 2))
        assertFalse(mayShowMap(pagerPage = 0, currentPage = 2))
    }

    @Test
    fun `Map opens the Navigation screen on the map page and leads to the map page from elsewhere`() {
        assertEquals(MapButtonAction.OPEN_NAVIGATION, mapButtonAction(onHomeScreen = true, currentPage = 0, mapFullscreen = false))
        assertEquals(MapButtonAction.SHOW_MAP_PAGE, mapButtonAction(onHomeScreen = true, currentPage = 1, mapFullscreen = false))
        assertEquals(MapButtonAction.SHOW_MAP_PAGE, mapButtonAction(onHomeScreen = false, currentPage = 0, mapFullscreen = false))
        assertEquals(MapButtonAction.SHOW_MAP_PAGE, mapButtonAction(onHomeScreen = true, currentPage = 0, mapFullscreen = true))
    }
}
