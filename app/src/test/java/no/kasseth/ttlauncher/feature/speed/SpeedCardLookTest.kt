package no.kasseth.ttlauncher.feature.speed

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import no.kasseth.ttlauncher.ui.theme.BlurredGlass
import no.kasseth.ttlauncher.ui.theme.EleganceLook
import no.kasseth.ttlauncher.ui.theme.GlassLight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The car's speed over the limit on the speed card (258 x 138 dp), in every colour, on the painted glass and
 * on the blurred glass over the dark map and satellite, with a streak at its brightest: at least 4.5:1. On the
 * glass of 2026-12-29 the sign red reached about 1.85:1 blurred and 2.8:1 painted.
 */
class SpeedCardLookTest {
    private fun contrast(a: Color, b: Color): Float {
        val (dark, light) = listOf(a.luminance(), b.luminance()).sorted()
        return (light + 0.05f) / (dark + 0.05f)
    }

    private val darkMaps = listOf(Color(0xFF1B2633), Color(0xFF121E28), Color(0xFF133949), Color(0xFF455D89), BlurredGlass.LightestDarkMap)
    private val satellite = listOf(
        Color.White, Color(0xFFCDCED9), Color(0xFFF2EFE9), Color(0xFFD8C9A0),
        Color(0xFFC8D8A0), Color(0xFF8DB060), Color(0xFF2E4A2A), Color(0xFF1C3B5A),
    )
    private val steps = (0..40).map { it / 40f }
    private val w = 258f
    private val h = 138f

    /** The speed stands in the card's padding: 14 dp from the sides, 8 from the top and bottom. */
    private fun inside(x: Float, y: Float) = x * w >= 14f && (1 - x) * w >= 14f && y * h >= 8f && (1 - y) * h >= 8f

    @Test
    fun `the speed over the limit reads at 4_5 to 1 on every glass`() {
        val look = speedCardLook(over = true)
        EleganceLook.accents.forEach { accent ->
            val light = GlassLight(accent.color)
            val behinds = darkMaps.map { it to false } + satellite.map { it to true }
            for (x in steps) for (y in steps) {
                if (!inside(x, y)) continue
                val painted = light.paintedAt(x, y, w, h, lit = look.lit)
                assertTrue("painted ${accent.key} at $x, $y: ${contrast(look.number, painted)}", contrast(look.number, painted) >= 4.5f)
                for ((behind, isSatellite) in behinds) {
                    val glass = light.blurredAt(x, y, w, h, behind, lit = look.lit, satellite = isSatellite)
                    assertTrue("${accent.key} over $behind at $x, $y: ${contrast(look.number, glass)}", contrast(look.number, glass) >= 4.5f)
                }
            }
        }
    }

    @Test
    fun `over the limit the card is an urgent one, in red, and the sign keeps its red`() {
        val over = speedCardLook(over = true)
        assertTrue(!over.lit)
        assertEquals(OverRed, over.edge!!.first())
        assertEquals(Color(0xFFD0101E), SignRed)
        val within = speedCardLook(over = false)
        assertTrue(within.lit)
        assertEquals(null, within.edge)
    }
}
