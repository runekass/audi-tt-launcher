package no.kasseth.ttlauncher.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The glass, painted and blurred, at the sizes of the map page's cards, the alert banner and the turn window,
 * with a streak at its brightest everywhere: the worst case. The blurred glass is tried over the dark map of
 * Rune's picture and over the lightest areas a map or a satellite picture has, where the blur leaves the
 * colour as it is.
 */
class GlassTest {
    private fun contrast(a: Color, b: Color): Float {
        val (dark, light) = listOf(a.luminance(), b.luminance()).sorted()
        return (light + 0.05f) / (dark + 0.05f)
    }

    private val map = Color(0xFF1B2633)

    /** The land of Google's dark map on the emulator, measured. */
    private val GoogleDarkMap = Color(0xFF133949)

    /** Behind the dark map: Rune's picture's map, and the lightest the blurred dark map gets, in a city centre. */
    private val darkMaps = listOf(map, Color(0xFF121E28), Color(0xFF455D89), BlurredGlass.LightestDarkMap)

    /** Behind satellite: snow or cloud, light roofs and squares, sand, fields, forest, sea. */
    private val satellite = listOf(
        Color.White,
        Color(0xFFCDCED9),
        Color(0xFFF2EFE9),
        Color(0xFFD8C9A0),
        Color(0xFFC8D8A0),
        Color(0xFF8DB060),
        Color(0xFF2E4A2A),
        Color(0xFF1C3B5A),
    )

    /** The speed and radio cards, the arrival card, the alert banner and the turn window, in dp. */
    private val sizes = listOf(260f to 140f, 258f to 138f, 262f to 82f, 450f to 88f, 258f to 408f)

    private val steps = (0..40).map { it / 40f }

    /** The cards keep text this far from their sides, and half as far from their top and bottom, in dp. */
    private val Padding = 16f

    private fun inside(x: Float, y: Float, w: Float, h: Float) =
        x * w >= Padding && (1 - x) * w >= Padding && y * h >= Padding / 2 && (1 - y) * h >= Padding / 2

    /**
     * Main text 7:1 and secondary text 4.5:1 (Rune, 2026-12-29). The accent is only for icons, bars and edges on
     * the map cards, not for text, so 3:1, as for anything that is not text.
     */
    private fun assertReadable(glass: Color, skin: Skin, where: String) {
        assertTrue("text: $where", contrast(skin.colors.onSurface, glass) >= 7f)
        assertTrue("secondary text: $where", contrast(skin.colors.onSurfaceVariant, glass) >= 4.5f)
        assertTrue("accent: $where", contrast(skin.colors.primary, glass) >= 3f)
    }

    @Test
    fun `text is readable everywhere on the painted glass in every colour`() = EleganceLook.accents.forEach { accent ->
        val skin = EleganceLook.skin(accent.key)
        val light = GlassLight(accent.color)
        for ((w, h) in sizes) for (x in steps) for (y in steps) {
            if (!inside(x, y, w, h)) continue
            assertReadable(light.paintedAt(x, y, w, h, map), skin, "${accent.key} on $w x $h at $x, $y")
        }
    }

    @Test
    fun `text is readable everywhere on the blurred glass in every colour, over any map and satellite`() =
        EleganceLook.accents.forEach { accent ->
            val skin = EleganceLook.skin(accent.key)
            val light = GlassLight(accent.color)
            val behinds = darkMaps.map { it to false } + satellite.map { it to true }
            for ((behind, isSatellite) in behinds) for ((w, h) in sizes) for (x in steps) for (y in steps) {
                if (!inside(x, y, w, h)) continue
                val glass = light.blurredAt(x, y, w, h, behind, satellite = isSatellite)
                assertReadable(glass, skin, "${accent.key} over $behind on $w x $h at $x, $y")
            }
        }

    @Test
    fun `the red bar of an error notice stands out where it is drawn, on both glasses`() =
        EleganceLook.accents.forEach { accent ->
            val red = redOnGlass(EleganceLook.skin(accent.key).colors.error)
            val light = GlassLight(accent.color)
            // The bar runs down the left of the notice (450 x 88), 10 dp in, from 10 dp to 78 dp.
            val x = 12f / 450f
            for (y in listOf(0.2f, 0.5f, 0.8f)) {
                assertTrue("painted ${accent.key} at $y", contrast(red, light.paintedAt(x, y, 450f, 88f, map)) >= 3f)
                for ((behind, isSatellite) in darkMaps.map { it to false } + satellite.map { it to true }) {
                    val glass = light.blurredAt(x, y, 450f, 88f, behind, satellite = isSatellite)
                    assertTrue("${accent.key} over $behind at $y", contrast(red, glass) >= 3f)
                }
            }
        }

    @Test
    fun `the map still shows through the blurred glass, as soft light`() {
        val light = GlassLight(IceBlue.color)
        // The lightest part of the dark map, such as a street full of names, is clearly lighter than the dark
        // map round it; and so is a light roof on the satellite picture beside a dark park.
        val overMap = light.blurredAt(0.5f, 0.5f, 260f, 140f, map)
        val overStreets = light.blurredAt(0.5f, 0.5f, 260f, 140f, Color(0xFF455D89))
        val streets = (overStreets.blue - overMap.blue) * 255
        assertTrue("$streets steps on the dark map", streets >= 8f)
        val overPark = light.blurredAt(0.5f, 0.5f, 260f, 140f, Color(0xFF2E4A2A), satellite = true)
        val overRoof = light.blurredAt(0.5f, 0.5f, 260f, 140f, Color(0xFFCDCED9), satellite = true)
        val roofs = (overRoof.green - overPark.green) * 255
        assertTrue("$roofs steps on satellite", roofs >= 10f)
    }

    @Test
    fun `the top left is lit as in Rune's picture to a third of the width, the middle stays dark`() {
        val light = GlassLight(IceBlue.color)
        // The painted glass as measured in Rune's glass picture.
        assertClose(Color(0xFF234256), light.paintedAt(0.05f, 0.08f, 260f, 140f, map, true), steps = 8)
        assertClose(Color(0xFF1B2D3C), light.paintedAt(0.5f, 0.5f, 260f, 140f, map, true), steps = 6)
        // The blurred glass: in Rune's picture the cards are lighter than the map, so they are here too, over
        // Google's dark map as the emulator draws it (#133949) and over a darker one; the corner lit more.
        for (under in listOf(GoogleDarkMap, map)) {
            val middle = light.blurredAt(0.5f, 0.5f, 260f, 140f, under, true)
            val corner = light.blurredAt(0.05f, 0.08f, 260f, 140f, under, true)
            assertTrue("middle over $under", contrast(middle, under) >= 1.15f && middle.luminance() > under.luminance())
            assertTrue("corner over $under", corner.luminance() > middle.luminance() * 1.2f)
        }
        for (glass in listOf(light::paintedAt, { x: Float, y: Float, w: Float, h: Float, m: Color, lit: Boolean -> light.blurredAt(x, y, w, h, m, lit) })) {
            // A third of the way across along the top it is only a little lighter than the glass past the light.
            val third = glass(0.34f, 0.0f, 260f, 140f, map, true)
            val past = glass(0.5f, 0.0f, 260f, 140f, map, true)
            assertClose(past, third, steps = 2)
        }
        assertEquals(150f, topLightReach(450f), 0.01f)
    }

    @Test
    fun `the dimmed map keeps a little of its colour and some of its light, satellite less`() {
        val white = BlurredGlass.dimmed(Color.White, satellite = true)
        assertEquals(BlurredGlass.SatelliteLight, white.red, 0.01f)
        assertEquals(BlurredGlass.SatelliteLight, white.blue, 0.01f)
        assertEquals(BlurredGlass.DarkMapLight, BlurredGlass.dimmed(Color.White, satellite = false).green, 0.01f)
        val green = BlurredGlass.dimmed(Color(0xFF00FF00), satellite = true)
        assertTrue(green.green > green.red)
        assertTrue(green.green < BlurredGlass.SatelliteLight)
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
