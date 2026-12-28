package no.kasseth.ttlauncher.ui.fit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenFitTest {
    @Test
    fun `nothing changes on the 1024 x 600 screen at 160 dpi`() {
        val fit = screenFit(1024, 600, 1f)
        assertEquals(1f, fit.factor)
        assertEquals(1f, fit.density)
    }

    @Test
    fun `a denser screen draws at the density that gives 1024 x 600 dp`() {
        for (dpi in listOf(200, 213, 240, 320)) {
            val fit = screenFit(1024, 600, dpi / 160f)
            assertEquals("$dpi dpi", 1f, fit.density, 0.0001f)
            assertEquals("$dpi dpi", 1024f, fit.widthDp, 0.01f)
            assertEquals("$dpi dpi", 600f, fit.heightDp, 0.01f)
        }
    }

    @Test
    fun `the tighter side decides, and the other has more room`() {
        // 1280 x 720 at 240 dpi is 853 x 480 dp: the height decides.
        val fit = screenFit(1280, 720, 1.5f)
        assertEquals(0.8f, fit.factor, 0.0001f)
        assertEquals(600f, fit.heightDp, 0.01f)
        assertEquals(1066.67f, fit.widthDp, 0.01f)
        // A narrow screen: the width decides.
        val narrow = screenFit(1024, 768, 1.5f)
        assertEquals(1024f, narrow.widthDp, 0.01f)
        assertTrue(narrow.heightDp > 600f)
    }

    @Test
    fun `never larger than the system's density`() {
        assertEquals(1f, screenFit(1280, 720, 1f).factor)
        assertEquals(1f, screenFit(1920, 1080, 1.5f).factor)
        assertEquals(1.5f, screenFit(1920, 1080, 1.5f).density)
    }

    @Test
    fun `a screen with no size yet is left as it is`() {
        assertEquals(1f, screenFit(0, 0, 1.5f).factor)
        assertEquals(1f, screenFit(1024, 600, 0f).factor)
    }
}
