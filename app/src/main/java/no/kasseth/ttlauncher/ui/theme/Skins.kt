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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import no.kasseth.ttlauncher.core.model.ThemeId

/**
 * How the launcher looks. Skins know nothing about widgets or layouts, so changing one never moves anything.
 *
 * In [colors], primary is the chosen accent and marks what is chosen. Tertiary marks the widget being edited,
 * never follows the accent, and must differ clearly from error, which shows that it does not fit.
 *
 * [screenColors] and [tileColors] run from top to bottom. Text must be readable on each of them.
 * [barBorder] frames the bars of buttons, such as the dock and the radio's favourites, like the bars in MBUX.
 * When [tileAcross], tiles run from the top left to the bottom right, like glass catching light.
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
    val tileAcross: Boolean = false,
    /** A bar along the whole top of the screen, behind Home and the clock; null for none. */
    val topBar: TopBarLook? = null,
    val dock: DockLook = DockLook(),
    /** How what is chosen looks, such as the dock's button for the screen shown; null for an accent frame. */
    val chosen: ChosenLook? = null,
) {
    val screen: Brush = Brush.verticalGradient(screenColors)
    val tile: Brush = if (tileAcross) Brush.linearGradient(tileColors) else Brush.verticalGradient(tileColors)
}

/** A bar across the top from [color] to [bottom], with a thin [line] under it. */
class TopBarLook(val color: Color, val line: Color, val height: Dp = BarHeight, val bottom: Color = color)

/**
 * The dock. With a [color], it is a flat band across the bottom with a line in the accent on top, the names
 * always under their icons; without, a framed bar like the others.
 */
class DockLook(val height: Dp = 72.dp, val color: Color? = null)

/** From [top] to [bottom], with a line in the accent along the bottom. */
class ChosenLook(val top: Color, val bottom: Color) {
    val brush: Brush = Brush.verticalGradient(listOf(top, bottom))
}

private val Alert = Color(0xFFFF3B30)

private val PeachColor = Peach.color
private val RedColor = Red.color
private val IceBlueColor = IceBlue.color

private fun neutralSkin(accent: Color) = Skin(
    colors = darkColorScheme(
        primary = accent,
        onPrimary = tintOf(Color(0xFF2B0A03), accent, base = PeachColor),
        // The editor's colour stays peach, whatever the accent.
        tertiary = PeachColor,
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
    barBorder = BorderStroke(2.dp, accent.copy(alpha = 0.7f)),
    shape = RoundedCornerShape(20.dp),
    font = FontFamily.Default,
    clockWeight = FontWeight.Light,
)

/** Black and graphite, tight corners, narrow lettering and instrument red. */
private fun sportSkin(accent: Color) = Skin(
    colors = darkColorScheme(
        primary = accent,
        onPrimary = tintOf(Color(0xFF240300), accent, base = RedColor),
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
    // A thin line in the accent, like the trim on the instruments.
    barBorder = BorderStroke(1.dp, accent),
    shape = RoundedCornerShape(4.dp),
    // Falls back to the default font on a device without it.
    font = FontFamily(
        Font(DeviceFontFamilyName("sans-serif-condensed"), FontWeight.Normal),
        Font(DeviceFontFamilyName("sans-serif-condensed"), FontWeight.Medium),
    ),
    clockWeight = FontWeight.Medium,
)

/**
 * Dark blue glass: half-transparent tiles lit from the top left, a thin edge, and light in the accent. The
 * numbers are Rune's picture in ice blue; the tints come from the accent, the dark blues stay.
 */
private fun eleganceSkin(accent: Color) = Skin(
    colors = darkColorScheme(
        primary = accent,
        onPrimary = tintOf(Color(0xFF00202E), accent, base = IceBlueColor),
        // The editor's colour stays ice blue, whatever the accent.
        tertiary = IceBlueColor,
        onTertiary = Color(0xFF00202E),
        error = Alert,
        background = Color(0xFF0F1923),
        onBackground = Color(0xFFF4F8FF),
        surface = Color(0xFF1B2C3C),
        onSurface = Color(0xFFF4F8FF),
        onSurfaceVariant = Color(0xFFBFCCE3),
        outline = Color(0xFF7C8CAB),
    ),
    screenColors = listOf(Color(0xFF0F1923), Color(0xFF0A121A)),
    // Half transparent, so the light in the screen shows through, as through glass. No blur: it is too heavy
    // for the head unit.
    tileColors = listOf(Color(0xFF1F3A4F).copy(alpha = 0.92f), Color(0xFF1B2C3C).copy(alpha = 0.92f)),
    tileAcross = true,
    tileBorder = BorderStroke(1.dp, tintOf(Color(0xFF5684A5), accent, base = IceBlueColor)),
    barBorder = BorderStroke(1.dp, tintOf(Color(0xFF5684A5), accent, base = IceBlueColor)),
    shape = RoundedCornerShape(14.dp),
    font = FontFamily.Default,
    // Thinner would suit the style, but is hard to read in sunlight.
    clockWeight = FontWeight.Light,
    // Slightly lighter towards the bottom, as in Rune's glass picture.
    topBar = TopBarLook(
        color = Color(0xFF0E1F2F),
        bottom = Color(0xFF13283C),
        line = tintOf(Color(0xFF6DB8E2), accent, base = IceBlueColor),
    ),
    dock = DockLook(height = 82.dp, color = Color(0xFF1C222E)),
    chosen = ChosenLook(
        top = tintOf(Color(0xFF17384B), accent, base = IceBlueColor),
        bottom = tintOf(Color(0xFF235973), accent, base = IceBlueColor),
    ),
)

val NeutralLook = ThemeLook(listOf(Peach, IceBlue, Green, White), ::neutralSkin)
val SportLook = ThemeLook(listOf(Red, White, Amber, IceBlue), ::sportSkin)
val EleganceLook = ThemeLook(listOf(IceBlue, Violet, Coral, Amber, Green, Silver), ::eleganceSkin)

val ThemeId.look: ThemeLook
    get() = when (this) {
        ThemeId.NEUTRAL -> NeutralLook
        ThemeId.SPORT -> SportLook
        ThemeId.ELEGANCE -> EleganceLook
    }

/** In the theme's first colour. */
val ThemeId.skin: Skin
    get() = look.skin()

/** For previews and the alert banner's own look, which use a theme without a saved colour. */
val NeutralSkin: Skin = NeutralLook.skin()
