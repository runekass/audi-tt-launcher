package no.kasseth.ttlauncher.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The painted glass, at the sizes of the map page's cards and the alert banner, over the dark map of Rune's
 * picture, with a streak at its brightest everywhere: the worst case.
 */
class GlassTest {
    private fun contrast(a: Color, b: Color): Float {
        val (dark, light) = listOf(a.luminance(), b.luminance()).sorted()
        return (light + 0.05f) / (dark + 0.05f)
    }

    private val map = Color(0xFF1B2633)

    /** The cards as they were before the glass: a dark blue fill from top to bottom, 95 % opaque. */
    private fun before(y: Float) = lerp(Color(0xFF1E3142), Color(0xFF182633), y).copy(alpha = 0.95f).compositeOver(map)

    /** The speed and radio cards, the arrival card and the alert banner, in dp. */
    private val sizes = listOf(260f to 140f, 258f to 138f, 262f to 82f, 450f to 88f)

    private val steps = (0..40).map { it / 40f }

    /** The cards keep text this far from their sides, and half as far from their top and bottom, in dp. */
    private val Padding = 16f

    @Test
    fun `text is readable everywhere on the glass in every colour`() = EleganceLook.accents.forEach { accent ->
        val skin = EleganceLook.skin(accent.key)
        val light = GlassLight(accent.color)
        for ((w, h) in sizes) for (x in steps) for (y in steps) {
            // Inside the cards' padding, where text can be.
            if (x * w < Padding || (1 - x) * w < Padding || y * h < Padding / 2 || (1 - y) * h < Padding / 2) continue
            val glass = light.paintedAt(x, y, w, h, map)
            val where = "${accent.key} on $w x $h at $x, $y"
            assertTrue("text: $where", contrast(skin.colors.onSurface, glass) >= 10f)
            assertTrue("secondary text: $where", contrast(skin.colors.onSurfaceVariant, glass) >= 7f)
            assertTrue("accent: $where", contrast(skin.colors.primary, glass) >= 4.5f)
        }
    }

    @Test
    fun `where the text is, it reads at least as well as on the cards before`() = EleganceLook.accents.forEach { accent ->
        val skin = EleganceLook.skin(accent.key)
        val light = GlassLight(accent.color)
        // The middle of each card, where the speed, the station and the alert's title are. Only the lights in
        // the corners and the streaks make the glass lighter than before, never under this.
        val middle = steps.filter { it in 0.25f..0.75f }
        for ((w, h) in sizes) for (x in middle) for (y in middle) {
            val glass = light.paintedAt(x, y, w, h, map)
            for (text in listOf(skin.colors.onSurface, skin.colors.onSurfaceVariant)) {
                val now = contrast(text, glass)
                val was = contrast(text, before(y))
                assertTrue("${accent.key} on $w x $h at $x, $y: $now, was $was", now >= was)
            }
        }
    }

    @Test
    fun `the top left is lit as in Rune's picture, the middle stays dark`() {
        val light = GlassLight(IceBlue.color)
        val corner = light.paintedAt(0.05f, 0.08f, 260f, 140f, map)
        val middle = light.paintedAt(0.5f, 0.5f, 260f, 140f, map)
        // About #234256 near the corner and #1B2D3C in the middle, within a few steps.
        assertClose(Color(0xFF234256), corner, steps = 6)
        assertClose(Color(0xFF1B2D3C), middle, steps = 6)
    }

    @Test
    fun `in other colours the light and the edge follow the accent, the fill does not`() {
        val ice = GlassLight(IceBlue.color)
        val coral = GlassLight(Coral.color)
        assertTrue(ice.fillMiddle == coral.fillMiddle)
        val hue = coral.edgeBright.toHsl().hue
        assertTrue("edge hue $hue", hue < 40f || hue > 340f)
        val lightHue = coral.light.toHsl().hue
        assertTrue("light hue $lightHue", lightHue < 40f || lightHue > 340f)
        // Never brighter than in ice blue, so text stays as readable.
        assertTrue(coral.light.luminance() <= ice.light.luminance() + 0.003f)
    }

    private fun assertClose(expected: Color, actual: Color, steps: Int) {
        val most = listOf(expected.red - actual.red, expected.green - actual.green, expected.blue - actual.blue)
            .maxOf { kotlin.math.abs(it) } * 255
        assertTrue("$actual is not about $expected ($most steps)", most <= steps)
    }
}
