package no.kasseth.ttlauncher.feature.alerts

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import no.kasseth.ttlauncher.ui.theme.BlurredGlass
import no.kasseth.ttlauncher.ui.theme.EleganceLook
import no.kasseth.ttlauncher.ui.theme.GlassLight
import org.junit.Assert.assertTrue
import org.junit.Test

/** The alert banner on the glass instead of black. */
class AlertColoursTest {
    private fun contrast(a: Color, b: Color): Float {
        val (dark, light) = listOf(a.luminance(), b.luminance()).sorted()
        return (light + 0.05f) / (dark + 0.05f)
    }

    private val map = Color(0xFF1B2633)

    /** The banner before: 90 % black over the map, and the red it had. */
    private val blackBanner = Color.Black.copy(alpha = 0.9f).compositeOver(map)
    private val oldRed = Color(0xFFD0101E)

    private val banner = 450f to 88f

    /** Behind the blurred glass: the dark map and its lightest, and white on the satellite picture. */
    private val behind = listOf(map to false, BlurredGlass.LightestDarkMap to false, Color.White to true)

    /**
     * The glass under the icon, at the banner's left, unlit as for urgent alerts, with a streak at its brightest:
     * painted, and blurred over each of [behind].
     */
    private fun glassUnderIcon(accent: Color): List<Color> {
        val light = GlassLight(accent)
        return listOf(0.08f, 0.12f, 0.16f).flatMap { x ->
            listOf(0.2f, 0.5f, 0.8f).flatMap { y ->
                listOf(light.paintedAt(x, y, banner.first, banner.second, map, lit = false)) +
                    behind.map { (it, satellite) -> light.blurredAt(x, y, banner.first, banner.second, it, lit = false, satellite = satellite) }
            }
        }
    }

    @Test
    fun `a critical alert's red stands out on the glass at least as much as it did on black`() =
        EleganceLook.accents.forEach { accent ->
            val was = contrast(oldRed, blackBanner)
            glassUnderIcon(accent.color).forEach {
                val now = contrast(CriticalRed, it)
                assertTrue("${accent.key}: $now, was $was", now >= was)
            }
        }

    @Test
    fun `a high alert's amber stays clearly readable on the glass`() = EleganceLook.accents.forEach { accent ->
        // Amber on black was about 11; on the glass it is lower, but well over the 7 the theme asks of text.
        glassUnderIcon(accent.color).forEach { assertTrue(accent.key, contrast(HighAmber, it) >= 7f) }
    }
}
