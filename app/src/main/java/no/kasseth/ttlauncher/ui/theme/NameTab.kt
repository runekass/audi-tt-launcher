package no.kasseth.ttlauncher.ui.theme

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The tab's colours in ice blue, measured in Rune's map picture, turned to the theme's accent. */
private class TabLight(private val accent: Color) {
    private fun tint(color: Long) = tintOf(Color(color), accent, IceBlue.color)
    val fillTop = tint(0xFF15283B)
    val fillBottom = tint(0xFF1C4D64)
    val edge = tint(0xFF355469)
    val lineMiddle = tint(0xFF41C7DD)
    val lineSide = tint(0xFF346D88)
    val text = tint(0xFFBEDDF0)
    val icon = tint(0xFFB8CEDC)
}

/** The content starts here, right of the Home corner's slant. */
private const val ContentStart = 113f

/** From the end of the content to the tab's right edge along its top. */
private const val ContentEndToTop = 48.5f

/** A tab at least this wide, so a short name still gets a tab like the picture's. */
private const val MinWidth = 225f

/** Where a tap on the tab starts: the Home corner's slant at the middle of its height. */
private const val TouchStart = 86f

/**
 * The driver's name in a slanted tab right of the [HomeCorner], after Rune's map picture: its left side is the
 * Home corner's slant, its right side the same slant moved along, with a line along the bottom lit in the
 * middle. Draw it before the Home corner, which covers its left end. The tab's own part is its touch area.
 */
@Composable
fun NameTab(@DrawableRes icon: Int, name: String, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    val accent = MaterialTheme.colorScheme.primary
    val light = remember(accent) { TabLight(accent) }
    val g = CornerGeometry
    Box(
        modifier
            .height(g.TouchHeight.dp)
            .widthIn(min = MinWidth.dp)
            .drawWithCache {
                val shift = size.width - g.Top.x.dp.toPx()
                fun Path.curve(dx: Float) = quadraticTo(
                    g.Control.x.dp.toPx() + dx, g.Control.y.dp.toPx(), g.CurveEnd.x.dp.toPx() + dx, g.CurveEnd.y.dp.toPx(),
                )
                // The right side: the Home corner's outline moved along by [shift].
                val edge = Path().apply {
                    moveTo(g.Top.x.dp.toPx() + shift, 0f)
                    lineTo(g.SlantEnd.x.dp.toPx() + shift, g.SlantEnd.y.dp.toPx())
                    curve(shift)
                }
                val fill = Path().apply {
                    moveTo(g.Top.x.dp.toPx(), 0f)
                    lineTo(g.SlantEnd.x.dp.toPx(), g.SlantEnd.y.dp.toPx())
                    curve(0f)
                    lineTo(g.CurveEnd.x.dp.toPx() + shift, g.CurveEnd.y.dp.toPx())
                    quadraticTo(
                        g.Control.x.dp.toPx() + shift, g.Control.y.dp.toPx(),
                        g.SlantEnd.x.dp.toPx() + shift, g.SlantEnd.y.dp.toPx(),
                    )
                    lineTo(g.Top.x.dp.toPx() + shift, 0f)
                    close()
                }
                val height = g.Height.dp.toPx()
                val fillBrush = Brush.verticalGradient(listOf(light.fillTop, light.fillBottom), 0f, height)
                val lineLeft = g.CurveEnd.x.dp.toPx()
                val lineRight = lineLeft + shift
                val line = Brush.horizontalGradient(
                    0f to light.lineSide, 0.5f to light.lineMiddle, 1f to light.lineSide,
                    startX = lineLeft, endX = lineRight,
                )
                // A soft light just above the lit line, strongest in the middle.
                val glow = Brush.radialGradient(
                    listOf(light.lineMiddle.copy(alpha = 0.22f), Color.Transparent),
                    center = Offset((lineLeft + lineRight) / 2, height),
                    radius = (lineRight - lineLeft) / 2,
                )
                val stroke = Stroke(width = g.Line.dp.toPx())
                val lineWidth = 1.5.dp.toPx()
                onDrawBehind {
                    drawPath(fill, fillBrush)
                    drawPath(fill, glow)
                    drawPath(edge, light.edge, style = stroke)
                    drawRect(line, Offset(lineLeft, height - lineWidth / 2), androidx.compose.ui.geometry.Size(lineRight - lineLeft, lineWidth))
                }
            },
    ) {
        Box(
            Modifier
                .padding(start = TouchStart.dp)
                .height(g.Height.dp)
                .clickable(enabled = onClick != null, role = Role.Button) { onClick?.invoke() },
            contentAlignment = Alignment.CenterStart,
        ) {
            Row(
                Modifier.padding(start = (ContentStart - TouchStart).dp, end = ContentEndToTop.dp).fillMaxHeight(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(30.dp), tint = light.icon)
                Text(
                    name,
                    modifier = Modifier.widthIn(max = 200.dp),
                    color = light.text,
                    fontSize = 22.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
