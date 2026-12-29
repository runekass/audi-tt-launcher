package no.kasseth.ttlauncher.ui.theme

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Density
import kotlin.math.abs
import kotlin.math.roundToInt
import no.kasseth.ttlauncher.core.model.ThemeId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** A car screen is read in daylight, so these limits are stricter than the usual 4.5 for text and 3 for shapes. */
class SkinTest {
    private fun contrast(a: Color, b: Color): Float {
        val (dark, light) = listOf(a.luminance(), b.luminance()).sorted()
        return (light + 0.05f) / (dark + 0.05f)
    }

    private fun assertContrast(what: String, name: String, color: Color, backgrounds: List<Color>, atLeast: Float) =
        backgrounds.forEach {
            val actual = contrast(color, it)
            assertTrue("$what: $name has contrast $actual on $it, needs $atLeast", actual >= atLeast)
        }

    /** Every theme in every one of its colours. */
    private val everySkin = ThemeId.entries.flatMap { theme ->
        theme.look.accents.map { accent -> "$theme in ${accent.key}" to theme.look.skin(accent.key) }
    }

    /** Half-transparent tiles as they show on the screen's own colours. */
    private fun Skin.backgrounds(): List<Color> {
        val screen = screenColors + colors.background
        val tiles = tileColors.flatMap { tile -> screen.map { tile.compositeOver(it) } }
        return screen + tiles + colors.surface + listOfNotNull(topBar?.color, topBar?.bottom, dock.color)
    }

    @Test
    fun `text and accents are readable on every background in every colour`() = everySkin.forEach { (what, skin) ->
        val everywhere = skin.backgrounds()
        assertContrast(what, "text", skin.colors.onSurface, everywhere, 10f)
        assertContrast(what, "screen text", skin.colors.onBackground, everywhere, 10f)
        assertContrast(what, "secondary text", skin.colors.onSurfaceVariant, everywhere, 7f)
        assertContrast(what, "accent", skin.colors.primary, everywhere, 4.5f)
        assertContrast(what, "text on the accent", skin.colors.onPrimary, listOf(skin.colors.primary), 4.5f)
        assertContrast(what, "resize arrow", skin.colors.onTertiary, listOf(skin.colors.tertiary), 7f)
    }

    @Test
    fun `text is readable on what is chosen in every colour`() = everySkin.forEach { (what, skin) ->
        val chosen = skin.chosen ?: return@forEach
        assertContrast(what, "text on the chosen", skin.colors.onSurface, listOf(chosen.top, chosen.bottom), 7f)
        assertContrast(what, "accent on the chosen", skin.colors.primary, listOf(chosen.top), 4.5f)
    }

    @Test
    fun `fits and does not fit look different while editing`() = everySkin.forEach { (what, skin) ->
        val fits = skin.colors.tertiary
        val error = skin.colors.error
        val distance = abs(fits.red - error.red) + abs(fits.green - error.green) + abs(fits.blue - error.blue)
        assertTrue("$what: $distance", distance > 0.8f)
    }

    @Test
    fun `the editor and errors never follow the chosen colour`() = ThemeId.entries.forEach { theme ->
        val first = theme.skin
        theme.look.accents.forEach { accent ->
            val skin = theme.look.skin(accent.key)
            assertEquals("$theme ${accent.key}", first.colors.tertiary, skin.colors.tertiary)
            assertEquals("$theme ${accent.key}", first.colors.error, skin.colors.error)
            assertEquals("$theme ${accent.key}", first.colors.background, skin.colors.background)
            assertEquals("$theme ${accent.key}", accent.color, skin.colors.primary)
        }
    }

    @Test
    fun `the first colour is the default and an unknown one falls back to it`() = ThemeId.entries.forEach { theme ->
        assertSame(theme.look.accents.first(), theme.look.accent(null))
        assertSame(theme.look.accents.first(), theme.look.accent("from an older version"))
    }

    @Test
    fun `the colour lists are Rune's`() {
        assertEquals(listOf("ice_blue", "violet", "coral", "amber", "green", "silver"), EleganceLook.accents.map { it.key })
        assertEquals(listOf("red", "white", "amber", "ice_blue"), SportLook.accents.map { it.key })
        assertEquals(listOf("peach", "ice_blue", "green", "white"), NeutralLook.accents.map { it.key })
    }

    @Test
    fun `sport and neutral look as before in their first colour`() {
        val sport = SportLook.skin()
        assertEquals(Color(0xFFFF5447), sport.colors.primary)
        assertClose(Color(0xFF240300), sport.colors.onPrimary)
        assertEquals(Color(0xFFFF5447), sport.barBorder.brush.let { (it as SolidColor).value })
        assertEquals(Color.White, sport.colors.tertiary)
        val neutral = NeutralLook.skin()
        assertEquals(Color(0xFFFFB4A2), neutral.colors.primary)
        assertClose(Color(0xFF2B0A03), neutral.colors.onPrimary)
        assertEquals(
            Color(0xFFFFB4A2).copy(alpha = 0.7f),
            neutral.barBorder.brush.let { (it as SolidColor).value },
        )
        assertEquals(Color(0xFFFFB4A2), neutral.colors.tertiary)
    }

    @Test
    fun `elegance in ice blue has the colours of Rune's picture`() {
        val skin = EleganceLook.skin()
        assertEquals(Color(0xFF0F1923), skin.colors.background)
        val topBar = skin.topBar!!
        // Slightly lighter towards the bottom, as in Rune's glass picture.
        assertEquals(Color(0xFF0E1F2F), topBar.color)
        assertEquals(Color(0xFF13283C), topBar.bottom)
        assertClose(Color(0xFF6DB8E2), topBar.line)
        assertClose(Color(0xFF5684A5), (skin.tileBorder!!.brush as SolidColor).value)
        val chosen = skin.chosen!!
        assertClose(Color(0xFF17384B), chosen.top)
        assertClose(Color(0xFF235973), chosen.bottom)
        assertEquals(Color(0xFF1C222E), skin.dock.color!!)
        assertEquals(82, skin.dock.height.value.roundToInt())
        assertEquals(14f, skin.shape.topStart.toPx(Size(100f, 100f), Density(1f)))
    }

    @Test
    fun `other colours tint the chosen look in their own hue`() {
        val coral = EleganceLook.skin("coral").chosen!!.bottom.toHsl()
        val iceBlue = EleganceLook.skin().chosen!!.bottom.toHsl()
        // No brighter than with ice blue, but reddish.
        assertTrue(EleganceLook.skin("coral").chosen!!.bottom.luminance() <= EleganceLook.skin().chosen!!.bottom.luminance() + 0.003f)
        assertTrue("hue ${coral.hue}", coral.hue < 40f || coral.hue > 340f)
        // Silver has little colour of its own, so its tints are nearly grey.
        val silver = EleganceLook.skin("silver").chosen!!.bottom.toHsl()
        assertTrue("saturation ${silver.saturation}", silver.saturation < iceBlue.saturation / 2)
    }

    @Test
    fun `hsl goes both ways`() {
        (EleganceLook.accents + SportLook.accents + NeutralLook.accents).forEach { assertClose(it.color, it.color.toHsl().toColor()) }
        listOf(Color.Black, Color.White, Color(0xFF0F1923), Color(0xFF808080)).forEach { assertClose(it, it.toHsl().toColor()) }
    }

    /** Within one step of 255 in each channel. */
    private fun assertClose(expected: Color, actual: Color) {
        val steps = listOf(expected.red - actual.red, expected.green - actual.green, expected.blue - actual.blue).maxOf { abs(it) } * 255
        assertTrue("$actual is not $expected", steps <= 1.01f)
    }
}
