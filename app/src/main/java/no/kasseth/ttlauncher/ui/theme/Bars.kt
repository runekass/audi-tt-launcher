package no.kasseth.ttlauncher.ui.theme

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Bars are at least this tall, so each part is easy to hit while driving. */
val BarHeight = 56.dp

/** The home screen's dock is this tall; the skin's corners are made for it. */
private val DockReference = 72.dp

/**
 * The skin's corners, made smaller in proportion on bars lower than the dock, so every bar has the dock's
 * look instead of turning into a pill.
 */
private class BarShape(private val skin: RoundedCornerShape) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val corner = skin.topStart.toPx(size, density)
        val scale = (size.height / with(density) { DockReference.toPx() }).coerceAtMost(1f)
        return Outline.Rounded(RoundRect(size.toRect(), CornerRadius(corner * scale)))
    }

    override fun equals(other: Any?) = other is BarShape && other.skin == skin

    override fun hashCode() = skin.hashCode()
}

/** Disabled parts of a bar are this faint. */
private const val DisabledAlpha = 0.38f

/**
 * A row of buttons in one frame, divided by [BarDivider], like the bars in MBUX. The frame is the skin's
 * [Skin.barBorder], so each skin can style it while the layout stays the same.
 */
@Composable
fun Bar(modifier: Modifier = Modifier, height: Dp = BarHeight, content: @Composable RowScope.() -> Unit) {
    val skin = LocalSkin.current
    val shape = remember(skin.shape) { BarShape(skin.shape) }
    Row(
        modifier.height(height)
            .clip(shape)
            .background(skin.tile, shape)
            .border(skin.barBorder, shape),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
fun BarDivider() {
    Box(Modifier.width(1.dp).fillMaxHeight(0.6f).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)))
}

/** One button in a [Bar]. */
@Composable
fun BarSegment(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier.fillMaxHeight()
            .alpha(if (enabled) 1f else DisabledAlpha)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/** An icon button in a [Bar]; [description] is what TalkBack reads. */
@Composable
fun BarIconButton(
    @DrawableRes icon: Int,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    width: Dp = 120.dp,
) {
    BarSegment(onClick, modifier.width(width), enabled) {
        Icon(painterResource(icon), contentDescription = description, modifier = Modifier.size(32.dp))
    }
}

/** An icon with its name beside it, for bars where an icon alone would not be clear enough. */
@Composable
fun BarLabelButton(
    @DrawableRes icon: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    BarSegment(onClick, modifier, enabled) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(28.dp))
            Text(label, style = MaterialTheme.typography.titleLarge, maxLines = 1)
        }
    }
}

/**
 * A title in the accent colour with a short line under it, like the chosen source in MBUX. With [onClick],
 * it is a tab: when not [selected], it is dimmed without the line, and a press chooses it.
 */
@Composable
fun TabTitle(title: String, modifier: Modifier = Modifier, selected: Boolean = true, onClick: (() -> Unit)? = null) {
    val tab = if (onClick != null) {
        Modifier.clip(LocalSkin.current.shape)
            .clickable(role = Role.Tab, onClick = onClick)
            .height(BarHeight)
            .padding(horizontal = 16.dp)
    } else {
        Modifier
    }
    Column(
        modifier.then(tab).semantics { this.selected = selected },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            fontFamily = LocalSkin.current.font,
            maxLines = 1,
        )
        Box(
            Modifier.width(48.dp).height(3.dp)
                .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent),
        )
    }
}
