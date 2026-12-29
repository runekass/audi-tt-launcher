package no.kasseth.ttlauncher.ui.theme

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/*
 * Elegance's painted glass, after Rune's glass pictures (2026-12-28): one look for the map cards, the
 * alerts, the dock, the top bar and the media screen's menu. Nothing behind it is blurred: the fill is
 * nearly opaque, so the map's text does not show sharply through it, and the glass is in the light painted
 * on it. Each part makes its brushes once for its size (drawWithCache) and only draws them after that, so
 * nothing is made again while the map moves under it.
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

    /** The edge: brightest at the top left, dimmer along the sides, dimmest at the bottom right. */
    val edgeBright = tint(0xFF6BA3C2)
    val edgeMiddle = tint(0xFF3B5D72)
    val edgeDim = tint(0xFF26394A)

    /**
     * About the colour painted at [x], [y] (0 to 1 across and down) of a card [width] x [height] dp, over a dark
     * [map], with a streak there at its brightest: for the tests of how readable text on it is.
     */
    fun paintedAt(x: Float, y: Float, width: Float, height: Float, map: Color = Color.Black, lit: Boolean = true): Color {
        var c = if (y < 0.5f) lerp(fillTop, fillMiddle, y * 2) else lerp(fillMiddle, fillBottom, y * 2 - 1)
        c = c.copy(alpha = GlassAlpha).compositeOver(map)
        val fromTopLeft = hypot(x * width, y * height) / TopLightReach.value
        val fromBottomRight = hypot((1 - x) * width, (1 - y) * height) / BottomLightReach.value
        if (lit) {
            c = light.copy(alpha = TopLightAlpha * (1 - fromTopLeft).coerceIn(0f, 1f)).compositeOver(c)
            c = light.copy(alpha = BottomLightAlpha * (1 - fromBottomRight).coerceIn(0f, 1f)).compositeOver(c)
        }
        return Color.White.copy(alpha = StreakAlpha + FaintStreakAlpha).compositeOver(c)
    }
}

/** Opaque: at 97 % the map's white labels still showed through sharply. */
const val GlassAlpha = 1f

/**
 * The lights at their brightest, in their corners, and how far they reach: the same on every card, so a wide
 * alert is lit as the speed card is.
 */
const val TopLightAlpha = 0.35f
const val BottomLightAlpha = 0.12f
val TopLightReach = 60.dp
val BottomLightReach = 52.dp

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

/** The two sets of streaks, made once for a part. */
fun CacheDrawScope.glassStreaks(): List<Brush> = listOf(
    streakBrush(StreakSpacing, StreakAlpha, phase = 0f),
    streakBrush(FaintStreakSpacing, FaintStreakAlpha, phase = 0.35f),
)

/** [streaks] over the whole part. */
fun DrawScope.drawStreaks(streaks: List<Brush>) {
    for (brush in streaks) drawRect(brush)
}

/**
 * The glass behind a card or an alert, with corners of [radius]. [edge] is the edge from the top left to the
 * bottom right; null for the accent's. Without [lit], it has no lights in its corners, as for an urgent alert,
 * whose icon there must stand out. [ring] draws the dark ring that sets it off from the map.
 */
fun Modifier.glass(
    light: GlassLight,
    radius: Dp = GlassRadius,
    edge: List<Color>? = null,
    lit: Boolean = true,
    ring: Boolean = true,
): Modifier =
    drawWithCache {
        val w = size.width
        val h = size.height
        val r = radius.toPx()
        val corner = CornerRadius(r)
        val corners = Offset(w, h)
        val fill = Brush.verticalGradient(
            0f to light.fillTop.copy(alpha = GlassAlpha),
            0.5f to light.fillMiddle.copy(alpha = GlassAlpha),
            1f to light.fillBottom.copy(alpha = GlassAlpha),
        )
        val topLight = Brush.radialGradient(
            listOf(light.light.copy(alpha = TopLightAlpha), light.light.copy(alpha = 0f)),
            center = Offset.Zero,
            radius = TopLightReach.toPx(),
        )
        val bottomLight = Brush.radialGradient(
            listOf(light.light.copy(alpha = BottomLightAlpha), light.light.copy(alpha = 0f)),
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
    val streaks = glassStreaks()
    val line = 1.dp.toPx()
    onDrawBehind {
        drawRect(fill)
        drawStreaks(streaks)
        drawRect(bar.line, topLeft = Offset(0f, size.height - line), size = Size(size.width, line))
    }
}
