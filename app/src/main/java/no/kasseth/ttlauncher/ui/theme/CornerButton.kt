package no.kasseth.ttlauncher.ui.theme

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import no.kasseth.ttlauncher.R

/**
 * The corner buttons' colours, after Rune's target in ice blue, turned to the theme's [accent] as the dock's
 * are: the outline's line from top to bottom, the fill, and the icon with its glow.
 */
private class CornerLight(private val accent: Color) {
    private fun tint(color: Long) = tintOf(Color(color), accent, IceBlue.color)
    val lineTop = tint(0xFF48708A)
    val lineMiddle = tint(0xFF74A9C4)
    val lineBottom = tint(0xFF5F90AB)
    val fillTop = tint(0xFF142535)
    val fillBottom = tint(0xFF1A384E)
    val icon = tint(0xFFB9E9FC)
    val glow = tint(0xFF46C8F0)
}

/** The icon is this faint while its button cannot be used. */
private const val DimmedAlpha = 0.38f

/**
 * A button flush with the screen's top corner at [side], shaped after Rune's target: no line along the top
 * or the screen's side, the outline running down from the top edge, round a corner and along to the side.
 * The whole shape is its touch area, at least 64 dp high. Without [onClick] it cannot be used: its icon is
 * dimmed and has no glow. Shared, so every screen can have the same corners.
 */
@Composable
fun CornerButton(
    side: CornerSide,
    @DrawableRes icon: Int,
    iconWidth: Dp,
    iconHeight: Dp,
    contentDescription: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    val light = remember(accent) { CornerLight(accent) }
    val enabled = onClick != null
    Box(
        modifier.size(CornerGeometry.Width.dp, CornerGeometry.TouchHeight.dp)
            .drawWithCache {
                val g = CornerGeometry
                fun Path.to(p: CornerPoint) = lineTo(p.x.dp.toPx(), p.y.dp.toPx())
                val outline = Path().apply {
                    moveTo(g.Top.x.dp.toPx(), g.Top.y.dp.toPx())
                    to(g.SlantEnd)
                    quadraticTo(g.Control.x.dp.toPx(), g.Control.y.dp.toPx(), g.CurveEnd.x.dp.toPx(), g.CurveEnd.y.dp.toPx())
                    to(g.Side)
                }
                val fill = Path().apply {
                    addPath(outline)
                    lineTo(0f, 0f)
                    close()
                }
                val height = g.Height.dp.toPx()
                val fillBrush = Brush.verticalGradient(listOf(light.fillTop, light.fillBottom), 0f, height)
                val lineBrush = Brush.verticalGradient(
                    0f to light.lineTop,
                    0.6f to light.lineMiddle,
                    1f to light.lineBottom,
                    startY = 0f,
                    endY = height,
                )
                val stroke = Stroke(width = g.Line.dp.toPx())
                onDrawBehind {
                    // The end corner is the start one mirrored.
                    scale(if (side == CornerSide.START) 1f else -1f, 1f) {
                        drawPath(fill, fillBrush)
                        drawPath(outline, lineBrush, style = stroke)
                    }
                }
            }
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = null) { onClick?.invoke() },
    ) {
        val centre = CornerGeometry.place(CornerGeometry.IconCentre, side)
        val glow = if (enabled) rememberIconGlow(icon, iconWidth, iconHeight, CornerGeometry.Glow.dp) else null
        Icon(
            painterResource(icon),
            contentDescription = contentDescription,
            tint = light.icon,
            modifier = Modifier
                .offset(centre.x.dp - iconWidth / 2, centre.y.dp - iconHeight / 2)
                .size(iconWidth, iconHeight)
                .alpha(if (enabled) 1f else DimmedAlpha)
                .then(
                    if (glow != null) {
                        // A soft glow that follows the icon's shape, made once.
                        Modifier.drawBehind {
                            val spreadX = (glow.width - size.width) / 2
                            val spreadY = (glow.height - size.height) / 2
                            drawImage(glow, topLeft = Offset(-spreadX, -spreadY), colorFilter = ColorFilter.tint(light.glow))
                        }
                    } else {
                        Modifier
                    },
                ),
        )
    }
}

/** Home, in the top left corner. */
@Composable
fun HomeCorner(onClick: () -> Unit, modifier: Modifier = Modifier) = CornerButton(
    CornerSide.START, R.drawable.ic_corner_home, 28.dp, 31.dp,
    androidx.compose.ui.res.stringResource(R.string.radio_home), onClick, modifier,
)

/** Messages, in the top right corner. Until what it opens is decided, [onClick] is null and it is dimmed. */
@Composable
fun MessagesCorner(onClick: (() -> Unit)?, modifier: Modifier = Modifier) = CornerButton(
    CornerSide.END, R.drawable.ic_corner_messages, 28.dp, 28.dp,
    androidx.compose.ui.res.stringResource(R.string.corner_messages), onClick, modifier,
)
