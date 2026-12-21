package no.kasseth.ttlauncher.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.math.abs
import no.kasseth.ttlauncher.core.model.ThemeId
import org.junit.Assert.assertTrue
import org.junit.Test

/** A car screen is read in daylight, so these limits are stricter than the usual 4.5 for text and 3 for shapes. */
class SkinTest {
    private fun contrast(a: Color, b: Color): Float {
        val (dark, light) = listOf(a.luminance(), b.luminance()).sorted()
        return (light + 0.05f) / (dark + 0.05f)
    }

    private fun assertContrast(theme: ThemeId, name: String, color: Color, backgrounds: List<Color>, atLeast: Float) =
        backgrounds.forEach {
            val actual = contrast(color, it)
            assertTrue("$theme: $name has contrast $actual, needs $atLeast", actual >= atLeast)
        }

    @Test
    fun `text and accents are readable on every background`() = ThemeId.entries.forEach { theme ->
        val skin = theme.skin
        val everywhere = skin.screenColors + skin.tileColors + skin.colors.surface + skin.colors.background
        assertContrast(theme, "text", skin.colors.onSurface, everywhere, 10f)
        assertContrast(theme, "screen text", skin.colors.onBackground, everywhere, 10f)
        assertContrast(theme, "secondary text", skin.colors.onSurfaceVariant, everywhere, 7f)
        assertContrast(theme, "accent", skin.colors.primary, everywhere, 4.5f)
        assertContrast(theme, "resize arrow", skin.colors.onTertiary, listOf(skin.colors.tertiary), 7f)
    }

    @Test
    fun `fits and does not fit look different while editing`() = ThemeId.entries.forEach { theme ->
        val fits = theme.skin.colors.tertiary
        val error = theme.skin.colors.error
        val distance = abs(fits.red - error.red) + abs(fits.green - error.green) + abs(fits.blue - error.blue)
        assertTrue("$theme: $distance", distance > 0.8f)
    }
}
