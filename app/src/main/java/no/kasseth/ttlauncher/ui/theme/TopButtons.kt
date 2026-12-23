package no.kasseth.ttlauncher.ui.theme

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.layout.layout
import androidx.compose.ui.zIndex
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import no.kasseth.ttlauncher.R

/** How far a slanted edge leans over the button's height, like the buttons in the picture from Rune. */
private const val Lean = 0.4f

/** The rounded ends are this round, at most; the slanted ends are sharp. */
private val EndCorner = 12.dp

/**
 * A button outline whose [slantStart] and [slantEnd] edges lean like `/`, so buttons side by side fit
 * into each other with an even gap. Ends that do not slant are rounded.
 */
private class SlantShape(private val slantStart: Boolean, private val slantEnd: Boolean) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val lean = size.height * Lean
        val r = with(density) { EndCorner.toPx() }.coerceAtMost(size.height / 2)
        val w = size.width
        val h = size.height
        val path = Path().apply {
            if (slantStart) {
                moveTo(lean, 0f)
            } else {
                moveTo(r, 0f)
            }
            if (slantEnd) {
                lineTo(w, 0f)
                lineTo(w - lean, h)
            } else {
                lineTo(w - r, 0f)
                quadraticTo(w, 0f, w, r)
                lineTo(w, h - r)
                quadraticTo(w, h, w - r, h)
            }
            if (slantStart) {
                lineTo(0f, h)
            } else {
                lineTo(r, h)
                quadraticTo(0f, h, 0f, h - r)
                lineTo(0f, r)
                quadraticTo(0f, 0f, r, 0f)
            }
            close()
        }
        return Outline.Generic(path)
    }

    override fun equals(other: Any?) = other is SlantShape && other.slantStart == slantStart && other.slantEnd == slantEnd

    override fun hashCode() = 31 * slantStart.hashCode() + slantEnd.hashCode()
}

/**
 * The skin's tile in [shape] with a line in the accent colour along the bottom that fades out up the
 * sides, and a faint glow above it, like the buttons in the picture from Rune. Used by these buttons and
 * by every [Bar], so they all look alike.
 */
@Composable
internal fun Modifier.accentGlow(shape: Shape): Modifier {
    val tile = LocalSkin.current.tile
    val accent = MaterialTheme.colorScheme.primary
    return this
        .clip(shape)
        .drawWithCache {
            val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
            val line = Brush.verticalGradient(0f to Color.Transparent, 0.45f to Color.Transparent, 1f to accent)
            val glow = Brush.verticalGradient(0.55f to Color.Transparent, 1f to accent.copy(alpha = 0.28f))
            // Twice as wide as it shows, since the clip keeps only the inner half.
            val stroke = Stroke(width = 2.dp.toPx() * 2)
            onDrawBehind {
                drawPath(path, tile)
                drawPath(path, glow)
                drawPath(path, line, style = stroke)
            }
        }
}

@Composable
private fun Modifier.slanted(slantStart: Boolean, slantEnd: Boolean, onClick: () -> Unit, enabled: Boolean): Modifier {
    val shape = remember(slantStart, slantEnd) { SlantShape(slantStart, slantEnd) }
    return accentGlow(shape).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
}

/** The buttons after [HomeButton] are this much lower, so they look as if they go on behind it. */
private val TopButtonHeight = 46.dp

/** How far the buttons after [HomeButton] reach in under it: past its slanted edge, so there is no gap. */
private val BehindHome = BarHeight * Lean + 4.dp

/**
 * The row of buttons at the top left of a screen, starting with [HomeButton]. The others start behind
 * it, like the buttons in the picture from Rune.
 */
@Composable
fun TopButtons(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(modifier.height(BarHeight), verticalAlignment = Alignment.CenterVertically, content = content)
}

/** Goes to the home screen; on the home screen, to its first page. Slanted at its end when [more] follows. */
@Composable
fun HomeButton(onClick: () -> Unit, modifier: Modifier = Modifier, more: Boolean = false) {
    Box(
        // In front of the buttons that start behind it.
        modifier.zIndex(1f).width(if (more) 84.dp else 72.dp).height(BarHeight)
            .slanted(false, more, onClick, enabled = true),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(R.drawable.ic_home),
            contentDescription = stringResource(R.string.radio_home),
            // Centred on the part left of the slant.
            modifier = Modifier.padding(end = if (more) (BarHeight * Lean) / 2 else 0.dp).size(32.dp),
        )
    }
}

/**
 * A button after [HomeButton], with an [icon] and a [label]. It is a little lower than Home and starts
 * behind it; the last one in the row has a rounded end. [selected] shows the label in the accent colour,
 * for the screen it opens.
 */
@Composable
fun TopButton(
    @DrawableRes icon: Int,
    label: String,
    onClick: () -> Unit,
    last: Boolean = true,
    selected: Boolean = false,
    maxWidth: Dp = 320.dp,
) {
    Row(
        Modifier
            // Placed under the button before it, taking no room of its own there.
            .layout { measurable, constraints ->
                val behind = BehindHome.roundToPx()
                val placeable = measurable.measure(constraints)
                layout((placeable.width - behind).coerceAtLeast(0), placeable.height) { placeable.place(-behind, 0) }
            }
            .widthIn(max = maxWidth + BehindHome).height(TopButtonHeight)
            .slanted(slantStart = false, slantEnd = !last, onClick = onClick, enabled = true)
            .padding(start = BehindHome + 14.dp, end = if (last) 20.dp else BarHeight * Lean + 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(24.dp))
        Text(
            label,
            modifier = Modifier.weight(1f, fill = false),
            style = MaterialTheme.typography.titleLarge,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
