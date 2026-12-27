package no.kasseth.ttlauncher.ui.theme

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import no.kasseth.ttlauncher.R

/**
 * One colour a theme can be shown in. It changes only the accent and the tints made from it; shapes,
 * lettering and background belong to the theme. [key] is saved, so it must never change.
 */
class Accent(val key: String, @StringRes val name: Int, val color: Color)

val IceBlue = Accent("ice_blue", R.string.accent_ice_blue, Color(0xFF62DBF8))
val Violet = Accent("violet", R.string.accent_violet, Color(0xFFC39BFF))
val Coral = Accent("coral", R.string.accent_coral, Color(0xFFFFA18C))
val Amber = Accent("amber", R.string.accent_amber, Color(0xFFFFB547))
val Green = Accent("green", R.string.accent_green, Color(0xFF62E6A0))
val Silver = Accent("silver", R.string.accent_silver, Color(0xFFE6ECF5))
val Red = Accent("red", R.string.accent_red, Color(0xFFFF5447))
val White = Accent("white", R.string.accent_white, Color(0xFFF2F4F7))
val Peach = Accent("peach", R.string.accent_peach, Color(0xFFFFB4A2))

/**
 * A theme: its colours, the first being the default, and how it looks in each. Adding a theme takes one of
 * these: a list of colours and a skin made from the chosen one.
 */
class ThemeLook(val accents: List<Accent>, private val build: (Color) -> Skin) {
    init {
        require(accents.isNotEmpty() && accents.distinctBy { it.key }.size == accents.size)
    }

    /** A key this theme does not have, as from an older version, gives the default. */
    fun accent(key: String?): Accent = accents.find { it.key == key } ?: accents.first()

    fun skin(key: String? = null): Skin = build(accent(key).color)
}

/** Hue in degrees, saturation and lightness from 0 to 1. */
internal data class Hsl(val hue: Float, val saturation: Float, val lightness: Float)

internal fun Color.toHsl(): Hsl {
    val high = max(red, max(green, blue))
    val low = min(red, min(green, blue))
    val lightness = (high + low) / 2f
    val range = high - low
    if (range == 0f) return Hsl(0f, 0f, lightness)
    val saturation = range / (1f - abs(2f * lightness - 1f))
    val hue = when (high) {
        red -> 60f * (((green - blue) / range).mod(6f))
        green -> 60f * ((blue - red) / range + 2f)
        else -> 60f * ((red - green) / range + 4f)
    }
    return Hsl(hue, saturation.coerceIn(0f, 1f), lightness)
}

internal fun Hsl.toColor(alpha: Float = 1f): Color {
    val chroma = (1f - abs(2f * lightness - 1f)) * saturation
    val section = hue.mod(360f) / 60f
    val x = chroma * (1f - abs(section.mod(2f) - 1f))
    val (r, g, b) = when (section.toInt()) {
        0 -> Triple(chroma, x, 0f)
        1 -> Triple(x, chroma, 0f)
        2 -> Triple(0f, chroma, x)
        3 -> Triple(0f, x, chroma)
        4 -> Triple(x, 0f, chroma)
        else -> Triple(chroma, 0f, x)
    }
    val m = lightness - chroma / 2f
    return Color((r + m).coerceIn(0f, 1f), (g + m).coerceIn(0f, 1f), (b + m).coerceIn(0f, 1f), alpha)
}

/**
 * A tint made from [accent]: [reference] is what it is with the theme's first colour, [base]. Another accent
 * turns it by the same hue and lowers its saturation as much as the accent's is lower, so silver and white give
 * grey tints. It is never brighter than [reference], since yellow and green look brighter than blue at the same
 * lightness: text stays as readable on it with every colour. With [base] it gives [reference].
 */
internal fun tintOf(reference: Color, accent: Color, base: Color): Color {
    val r = reference.toHsl()
    val b = base.toHsl()
    val a = accent.toHsl()
    val saturation = if (b.saturation == 0f) r.saturation else r.saturation * (a.saturation / b.saturation).coerceAtMost(1f)
    val hue = a.hue + (r.hue - b.hue)
    val brightness = reference.luminance()
    var lightness = r.lightness
    var tint = Hsl(hue, saturation, lightness).toColor(reference.alpha)
    while (tint.luminance() > brightness + BrightnessSlack && lightness > 0f) {
        lightness -= 0.005f
        tint = Hsl(hue, saturation, lightness).toColor(reference.alpha)
    }
    return tint
}

/** Rounding, so the first colour gives back its own reference unchanged. */
private const val BrightnessSlack = 0.002f
