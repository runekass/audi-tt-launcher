package no.kasseth.ttlauncher.ui.theme

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/*
 * Elegance's glass, after Rune's glass pictures (2026-12-28 and 2026-12-29). Over the map page's map the cards,
 * the alerts and the turn window are real frosted glass: the map behind, blurred and dimmed, under a dark blue
 * tint ([BlurredGlass], drawn by [GlassBackdrop]). Where there is no map behind, below Android 12, when the map
 * cannot be recorded and with Settings' Painted glass, the glass is painted: an opaque dark blue fill. Both have
 * the soft light in the top left corner, the faint streaks and the edge. Each part makes its brushes once for
 * its size (drawWithCache) and only draws them after that, so nothing is made again while the map moves under it.
 */

/**
 * The glass's colours, measured in Rune's pictures in ice blue and turned to [accent]: the fill stays dark
 * blue in every colour, the lights and the edge follow the accent, as in the coral picture.
 */
class GlassLight(private val accent: Color) {
    private fun tint(color: Long) = tintOf(Color(color), accent, IceBlue.color)

    /**
     * The fill from the top to the bottom, before its lights and streaks: a little darker than today's cards,
     * so with a streak over it the middle is as Rune measured (#1B2D3C) and text there reads as well as today.
     */
    val fillTop = Color(0xFF192C3C)
    val fillMiddle = Color(0xFF152533)
    val fillBottom = Color(0xFF131F2E)

    /** The soft light in the top left corner, and the weaker one in the bottom right. */
    val light = tint(0xFF2F6584)

    /** The top left light on the blurred glass: bluer and darker, as text there must also read at 7:1 over the lightest map. */
    val blurredLight = tint(0xFF2C5372)

    /** The edge: brightest at the top left, dimmer along the sides, dimmest at the bottom right. */
    val edgeBright = tint(0xFF6BA3C2)
    val edgeMiddle = tint(0xFF3B5D72)
    val edgeDim = tint(0xFF26394A)

    /**
     * About the colour painted at [x], [y] (0 to 1 across and down) of a card [width] x [height] dp, over a dark
     * [map], with a streak there at its brightest: for the tests of how readable text on it is.
     */
    fun paintedAt(x: Float, y: Float, width: Float, height: Float, map: Color = Color.Black, lit: Boolean = true): Color {
        var c = paintedFill(y).copy(alpha = GlassAlpha).compositeOver(map)
        if (lit) c = withLights(c, light, TopLightAlpha, x, y, width, height)
        return Color.White.copy(alpha = StreakAlpha + FaintStreakAlpha).compositeOver(c)
    }

    /**
     * About the colour of the blurred glass at [x], [y] of a card [width] x [height] dp, where the blurred map
     * behind is [map], dark or [satellite], with a streak at its brightest.
     */
    fun blurredAt(x: Float, y: Float, width: Float, height: Float, map: Color, lit: Boolean = true, satellite: Boolean = false): Color {
        // Unlit, as for an urgent alert: the painted fill, nearly opaque, so its red and amber stand out as before.
        val tint = if (lit) {
            lerp(BlurredGlass.tintTop(satellite), BlurredGlass.tintBottom(satellite), y).copy(alpha = BlurredGlass.TintAlpha)
        } else {
            paintedFill(y).copy(alpha = BlurredGlass.UrgentTintAlpha)
        }
        var c = tint.compositeOver(BlurredGlass.dimmed(map, satellite))
        if (lit) c = withLights(c, blurredLight, BlurredTopLightAlpha, x, y, width, height)
        return Color.White.copy(alpha = StreakAlpha + FaintStreakAlpha).compositeOver(c)
    }

    private fun paintedFill(y: Float) = if (y < 0.5f) lerp(fillTop, fillMiddle, y * 2) else lerp(fillMiddle, fillBottom, y * 2 - 1)

    private fun withLights(base: Color, light: Color, topAlpha: Float, x: Float, y: Float, width: Float, height: Float): Color {
        val fromTopLeft = hypot(x * width, y * height) / topLightReach(width)
        val fromBottomRight = hypot((1 - x) * width, (1 - y) * height) / BottomLightReach.value
        var c = light.copy(alpha = topAlpha * (1 - fromTopLeft).coerceIn(0f, 1f)).compositeOver(base)
        c = light.copy(alpha = BottomLightAlpha * (1 - fromBottomRight).coerceIn(0f, 1f)).compositeOver(c)
        return c
    }
}

/**
 * The frosted glass over the map: the map blurred by [Blur], its colour kept to [MapColour] and its light to
 * [DarkMapLight] or [SatelliteLight], under a blue tint [TintAlpha] opaque, lighter over the dark map than over satellite. So the map shows as soft shapes
 * and light, never as text, and text on the glass reads at 7:1 over the lightest the blurred map gets
 * (GlassTest). A tint alone could not do that between 65 and 75 %: over the light parts of a satellite picture it
 * would leave the glass too light. The blurred dark map is never light, as its white text and icons are small:
 * its lightest in the middle of Trondheim was #455D89 (emulator, 2026-12-29), so it keeps more of its light and
 * shows more; the blurred satellite picture there reached #CDCED9.
 */
object BlurredGlass {
    val Blur = 24.dp
    const val TintAlpha = 0.70f

    /** Under an urgent alert, the painted fill this opaque: only a trace of the map, so red and amber stand out. */
    const val UrgentTintAlpha = 0.92f

    /**
     * The tint over the dark map, lighter than the map round the card, as in Rune's picture, where the cards are
     * about twice as light as the map; Google's dark map is lighter than the one in the picture.
     */
    val DarkTintTop = Color(0xFF3A5C76)
    val DarkTintBottom = Color(0xFF304F66)

    /** Over satellite, darker: there the blurred map can be nearly white. */
    val SatelliteTintTop = Color(0xFF1F3750)
    val SatelliteTintBottom = Color(0xFF1A2E3F)

    fun tintTop(satellite: Boolean) = if (satellite) SatelliteTintTop else DarkTintTop

    fun tintBottom(satellite: Boolean) = if (satellite) SatelliteTintBottom else DarkTintBottom
    const val DarkMapLight = 0.45f
    const val SatelliteLight = 0.25f
    const val MapColour = 0.35f

    /** The lightest the blurred dark map gets, with a margin over what was measured (#455D89). */
    val LightestDarkMap = Color(0xFF6A84B0)

    private const val R = 0.2126f
    private const val G = 0.7152f
    private const val B = 0.0722f

    /** [MapColour] of the colour kept, the rest grey of the same light, then [light] of that light. */
    private fun matrixFor(light: Float) = ColorMatrix(
        floatArrayOf(
            light * (R + MapColour * (1 - R)), light * G * (1 - MapColour), light * B * (1 - MapColour), 0f, 0f,
            light * R * (1 - MapColour), light * (G + MapColour * (1 - G)), light * B * (1 - MapColour), 0f, 0f,
            light * R * (1 - MapColour), light * G * (1 - MapColour), light * (B + MapColour * (1 - B)), 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        ),
    )

    private val darkMatrix = matrixFor(DarkMapLight)
    private val satelliteMatrix = matrixFor(SatelliteLight)

    fun matrix(satellite: Boolean): ColorMatrix = if (satellite) satelliteMatrix else darkMatrix

    /** [map] through [matrix], as the GPU does it. */
    fun dimmed(map: Color, satellite: Boolean): Color {
        val m = matrix(satellite).values
        fun row(i: Int) = (m[i * 5] * map.red + m[i * 5 + 1] * map.green + m[i * 5 + 2] * map.blue).coerceIn(0f, 1f)
        return Color(row(0), row(1), row(2), map.alpha)
    }
}

/**
 * The alert red as a mark on the glass, such as the bar of an error notice: lighter, so it stands out 3:1 also
 * on the lighter blurred glass, where the plain red is too dark (GlassTest).
 */
fun redOnGlass(error: Color): Color = lerp(error, Color.White, 0.35f)

/** Opaque: at 97 % the map's white labels still showed through sharply. */
const val GlassAlpha = 1f

/**
 * The lights at their brightest, in their corners, and how far they reach. The top left one reaches a third
 * of the part's width, as in Rune's picture; the bottom right one is the same on every card.
 */
const val TopLightAlpha = 0.35f
const val BlurredTopLightAlpha = 0.70f
const val BottomLightAlpha = 0.12f
val BottomLightReach = 52.dp

/** In dp, for a part [width] dp wide. */
fun topLightReach(width: Float): Float = width / 3

/**
 * The streaks: faint, wide and very soft bands of light across the glass, leaning like light on a window.
 * Two sets with different spacing, so they do not look ruled. Too faint to change how text reads.
 */
const val StreakAlpha = 0.015f
const val FaintStreakAlpha = 0.01f
private val StreakSpacing = 300.dp
private val FaintStreakSpacing = 470.dp

/** The streaks run at this angle below the horizontal, from the top left to the bottom right. */
private const val StreakAngle = 0.62f

val GlassRadius = 12.dp
val GlassEdge = 1.5.dp

/** The dark ring round a card, which sets it off from the map. */
private val GlassShadow = 3.dp

/** One set of streaks: [alpha] at the brightest, every [spacing], from the part's own top left. */
private fun CacheDrawScope.streakBrush(spacing: Dp, alpha: Float, phase: Float): Brush {
    val length = spacing.toPx()
    val start = Offset(-phase * length * cos(StreakAngle), -phase * length * sin(StreakAngle))
    val end = start + Offset(length * cos(StreakAngle), length * sin(StreakAngle))
    val band = Color.White.copy(alpha = alpha)
    return Brush.linearGradient(
        0f to Color.Transparent,
        0.28f to Color.Transparent,
        0.45f to band,
        0.64f to Color.Transparent,
        1f to Color.Transparent,
        start = start,
        end = end,
        tileMode = TileMode.Repeated,
    )
}

/**
 * The two sets of streaks, made once for a part, [strength] times as bright as on the cards: the dock and the
 * top bar, which have no map behind them, have them a little clearer.
 */
fun CacheDrawScope.glassStreaks(strength: Float = 1f): List<Brush> = listOf(
    streakBrush(StreakSpacing, StreakAlpha * strength, phase = 0f),
    streakBrush(FaintStreakSpacing, FaintStreakAlpha * strength, phase = 0.35f),
)

/** How much clearer the streaks are on the dock and the top bar than on the cards. */
const val BarStreaks = 2f

/** [streaks] over the whole part. */
fun DrawScope.drawStreaks(streaks: List<Brush>) {
    for (brush in streaks) drawRect(brush)
}

/**
 * The glass behind a card or an alert, with corners of [radius]. [edge] is the edge from the top left to the
 * bottom right; null for the accent's. Without [lit], it has no lights in its corners, as for an urgent alert,
 * whose icon there must stand out. [ring] draws the dark ring that sets it off from the map. With [behind] it
 * is frosted glass over the map ([BlurredGlass]); without, painted.
 */
fun Modifier.glass(
    light: GlassLight,
    radius: Dp = GlassRadius,
    edge: List<Color>? = null,
    lit: Boolean = true,
    ring: Boolean = true,
    behind: BlurBehind? = null,
): Modifier =
    drawWithCache {
        val w = size.width
        val h = size.height
        val r = radius.toPx()
        val corner = CornerRadius(r)
        val corners = Offset(w, h)
        // Reading it here makes the cache again when the kind of map changes.
        val satellite = behind?.backdrop?.satellite == true
        val fill = if (behind != null && lit) {
            Brush.verticalGradient(
                0f to BlurredGlass.tintTop(satellite).copy(alpha = BlurredGlass.TintAlpha),
                1f to BlurredGlass.tintBottom(satellite).copy(alpha = BlurredGlass.TintAlpha),
            )
        } else {
            val alpha = if (behind != null) BlurredGlass.UrgentTintAlpha else GlassAlpha
            Brush.verticalGradient(
                0f to light.fillTop.copy(alpha = alpha),
                0.5f to light.fillMiddle.copy(alpha = alpha),
                1f to light.fillBottom.copy(alpha = alpha),
            )
        }
        val lightColor = if (behind != null) light.blurredLight else light.light
        val topAlpha = if (behind != null) BlurredTopLightAlpha else TopLightAlpha
        val topLight = Brush.radialGradient(
            listOf(lightColor.copy(alpha = topAlpha), lightColor.copy(alpha = 0f)),
            center = Offset.Zero,
            radius = topLightReach(w),
        )
        val bottomLight = Brush.radialGradient(
            listOf(lightColor.copy(alpha = BottomLightAlpha), lightColor.copy(alpha = 0f)),
            center = corners,
            radius = BottomLightReach.toPx(),
        )
        val streaks = glassStreaks()
        val edges = edge ?: listOf(light.edgeBright, light.edgeMiddle, light.edgeDim)
        val edgeBrush = Brush.linearGradient(
            0f to edges[0],
            0.4f to edges[1],
            1f to edges[2],
            start = Offset.Zero,
            end = corners,
        )
        val stroke = GlassEdge.toPx()
        val ringWidth = GlassShadow.toPx()
        val shape = Path().apply { addRoundRect(RoundRect(0f, 0f, w, h, corner)) }
        // Reading where the card and the map are here makes the cache again when either moves.
        val blurred = behind?.let { prepareBlur(it, it.backdrop.origin, it.at(), satellite) }
        onDrawBehind {
            if (ring) {
                drawRoundRect(
                    Color.Black.copy(alpha = 0.35f),
                    topLeft = Offset(-ringWidth / 2, -ringWidth / 2),
                    size = Size(w + ringWidth, h + ringWidth),
                    cornerRadius = CornerRadius(r + ringWidth / 2),
                    style = Stroke(ringWidth),
                )
            }
            if (blurred != null) clipPath(shape) { drawBlur(blurred) }
            drawRoundRect(fill, cornerRadius = corner)
            if (lit) {
                drawRoundRect(topLight, cornerRadius = corner)
                drawRoundRect(bottomLight, cornerRadius = corner)
            }
            for (brush in streaks) drawRoundRect(brush, cornerRadius = corner)
            drawRoundRect(
                edgeBrush,
                topLeft = Offset(stroke / 2, stroke / 2),
                size = Size(w - stroke, h - stroke),
                cornerRadius = CornerRadius((r - stroke / 2).coerceAtLeast(0f)),
                style = Stroke(stroke),
            )
        }
    }

/**
 * The top bar's glass in a skin with a [TopBarLook]: lighter towards the bottom, the streaks, and the thin
 * line along the bottom.
 */
fun Modifier.topBarGlass(bar: TopBarLook): Modifier = drawWithCache {
    val fill = Brush.verticalGradient(listOf(bar.color, bar.bottom))
    val streaks = glassStreaks(BarStreaks)
    val line = 1.dp.toPx()
    onDrawBehind {
        drawRect(fill)
        drawStreaks(streaks)
        drawRect(bar.line, topLeft = Offset(0f, size.height - line), size = Size(size.width, line))
    }
}
