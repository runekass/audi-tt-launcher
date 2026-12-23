package no.kasseth.ttlauncher.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import no.kasseth.ttlauncher.core.model.ThemeId

/**
 * How the launcher looks. Skins know nothing about widgets or layouts, so changing one never moves anything.
 *
 * In [colors], primary marks what is chosen. Tertiary marks the widget being edited and must differ clearly
 * from error, which shows that it does not fit.
 *
 * [screenColors] and [tileColors] run from top to bottom. Text must be readable on each of them.
 * [barBorder] frames the bars of buttons, such as the dock and the radio's favourites, like the bars in MBUX.
 */
class Skin(
    val colors: ColorScheme,
    val screenColors: List<Color>,
    val tileColors: List<Color>,
    val tileBorder: BorderStroke?,
    val barBorder: BorderStroke,
    val shape: RoundedCornerShape,
    val font: FontFamily,
    val clockWeight: FontWeight,
) {
    val screen: Brush = Brush.verticalGradient(screenColors)
    val tile: Brush = Brush.verticalGradient(tileColors)
}

private val Alert = Color(0xFFFF3B30)

val NeutralSkin = Skin(
    colors = darkColorScheme(
        primary = Color(0xFFFFB4A2),
        onPrimary = Color(0xFF2B0A03),
        tertiary = Color(0xFFFFB4A2),
        onTertiary = Color(0xFF2B0A03),
        error = Alert,
        background = Color.Black,
        onBackground = Color.White,
        surface = Color(0xFF17191C),
        onSurface = Color.White,
        onSurfaceVariant = Color(0xFFC9CDD2),
        outline = Color(0xFF8A9097),
    ),
    screenColors = listOf(Color(0xFF101114), Color.Black),
    tileColors = listOf(Color(0xFF17191C), Color(0xFF17191C)),
    tileBorder = null,
    barBorder = BorderStroke(2.dp, Color(0xFFFFB4A2).copy(alpha = 0.7f)),
    shape = RoundedCornerShape(20.dp),
    font = FontFamily.Default,
    clockWeight = FontWeight.Light,
)

/** Audi-inspired: black and graphite, tight corners, narrow lettering and instrument red. */
val SportSkin = Skin(
    colors = darkColorScheme(
        primary = Color(0xFFFF5447),
        onPrimary = Color(0xFF240300),
        // White, because the red accent is too close to the error colour.
        tertiary = Color.White,
        onTertiary = Color.Black,
        error = Alert,
        background = Color.Black,
        onBackground = Color.White,
        surface = Color(0xFF1B1C1E),
        onSurface = Color.White,
        onSurfaceVariant = Color(0xFFC4C6C9),
        outline = Color(0xFF85888C),
    ),
    // Graphite at the top, like the instrument panel, to black at the bottom.
    screenColors = listOf(Color(0xFF16171A), Color(0xFF050506)),
    tileColors = listOf(Color(0xFF242628), Color(0xFF121314)),
    tileBorder = BorderStroke(1.dp, Color(0xFF3F4245)),
    // A thin red line, like the trim on Audi's instruments.
    barBorder = BorderStroke(1.dp, Color(0xFFFF5447)),
    shape = RoundedCornerShape(4.dp),
    // Falls back to the default font on a device without it.
    font = FontFamily(
        Font(DeviceFontFamilyName("sans-serif-condensed"), FontWeight.Normal),
        Font(DeviceFontFamilyName("sans-serif-condensed"), FontWeight.Medium),
    ),
    clockWeight = FontWeight.Medium,
)

/** Mercedes-inspired: midnight blue, soft corners, light lettering and ice-blue light. */
val EleganceSkin = Skin(
    colors = darkColorScheme(
        primary = Color(0xFF7FD6FF),
        onPrimary = Color(0xFF00202E),
        tertiary = Color(0xFF7FD6FF),
        onTertiary = Color(0xFF00202E),
        error = Alert,
        background = Color(0xFF050B1A),
        onBackground = Color(0xFFF4F8FF),
        surface = Color(0xFF16233F),
        onSurface = Color(0xFFF4F8FF),
        onSurfaceVariant = Color(0xFFBFCCE3),
        outline = Color(0xFF7C8CAB),
    ),
    screenColors = listOf(Color(0xFF0F2145), Color(0xFF03060F)),
    tileColors = listOf(Color(0xFF223763), Color(0xFF101C36)),
    tileBorder = BorderStroke(1.dp, Color(0xFF35507F)),
    barBorder = BorderStroke(1.5.dp, Color(0xFF7FD6FF).copy(alpha = 0.6f)),
    shape = RoundedCornerShape(28.dp),
    font = FontFamily.Default,
    // Thinner would suit the style, but is hard to read in sunlight.
    clockWeight = FontWeight.Light,
)

val ThemeId.skin: Skin
    get() = when (this) {
        ThemeId.NEUTRAL -> NeutralSkin
        ThemeId.SPORT -> SportSkin
        ThemeId.ELEGANCE -> EleganceSkin
    }
