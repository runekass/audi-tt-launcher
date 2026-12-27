package no.kasseth.ttlauncher.ui.theme

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
 * A row of buttons in one frame, divided by [BarDivider], like the bars in MBUX. Framed like the buttons
 * at the top of the screen: a line in the theme's accent colour along the bottom, fading up the sides.
 */
@Composable
fun Bar(
    modifier: Modifier = Modifier,
    height: Dp = BarHeight,
    /** Only the tile, without the glow: for grids of choices, where many glows side by side are too busy. */
    plain: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    val skin = LocalSkin.current
    val shape = remember(skin.shape) { BarShape(skin.shape) }
    Row(
        // The same glow along the bottom as the buttons at the top of the screen.
        modifier.height(height).then(if (plain) Modifier.clip(shape).background(skin.tile, shape) else Modifier.accentGlow(shape)),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/**
 * One row of a long list, such as episodes or stations: no frame, only a thin line under it, so a screen
 * full of rows stays calm. Holds the same parts as a [Bar].
 */
@Composable
fun ListRow(modifier: Modifier = Modifier, height: Dp = BarHeight, content: @Composable RowScope.() -> Unit) {
    Column(modifier) {
        Row(Modifier.fillMaxWidth().height(height), verticalAlignment = Alignment.CenterVertically, content = content)
        Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)))
    }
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
    padding: Dp = SegmentPadding,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier.fillMaxHeight()
            .alpha(if (enabled) 1f else DisabledAlpha)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = padding),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/**
 * An icon button in a [Bar] or a [ListRow]; [description] is what TalkBack reads. [chosen] is only for
 * on/off choices: when true the icon is in the accent colour, and TalkBack says whether it is selected.
 */
@Composable
fun BarIconButton(
    @DrawableRes icon: Int,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    width: Dp = 120.dp,
    chosen: Boolean? = null,
) {
    BarSegment(onClick, modifier.width(width).choice(chosen), enabled) {
        Icon(
            painterResource(icon),
            contentDescription = description,
            modifier = Modifier.size(32.dp),
            tint = if (chosen == true) MaterialTheme.colorScheme.primary else LocalContentColor.current,
        )
    }
}

/** Only on/off buttons say whether they are selected; plain buttons say nothing about it. */
private fun Modifier.choice(chosen: Boolean?): Modifier =
    if (chosen == null) this else semantics { selected = chosen }

/** Buttons at the end of a [ListRow] are at least this wide, so they line up from row to row. */
val ListButtonWidth = 120.dp

/**
 * A word as a button in a [Bar] or at the end of a [ListRow]. [chosen] is only for on/off choices: when
 * true the word is in the accent colour, and TalkBack says whether it is selected.
 */
@Composable
fun BarTextButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    chosen: Boolean? = null,
    minWidth: Dp = ListButtonWidth,
) {
    BarSegment(onClick, modifier.widthIn(min = minWidth).choice(chosen), enabled) {
        Text(
            label,
            style = MaterialTheme.typography.titleLarge,
            color = if (chosen == true) MaterialTheme.colorScheme.primary else LocalContentColor.current,
            maxLines = 1,
        )
    }
}

private val SegmentPadding = 16.dp
private val LabelIcon = 28.dp
private val LabelGap = 10.dp
private val StackedPadding = 4.dp

/** A label that still does not fit shrinks down to this size instead of being cut off. */
private val LabelMinSize = 11.sp

/**
 * Whether every one of [labels] fits beside its icon in a [BarLabelButton] [segmentWidth] wide. A bar asks
 * this once for all its labels, so they all have the same layout and size.
 */
@Composable
fun labelsFitBeside(labels: List<String>, segmentWidth: Dp): Boolean {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.titleLarge
    val density = LocalDensity.current
    val widest = remember(labels, style, density) {
        labels.maxOfOrNull { measurer.measure(it, style, maxLines = 1, softWrap = false).size.width } ?: 0
    }
    return with(density) { widest.toDp() } + LabelIcon + LabelGap + SegmentPadding * 2 <= segmentWidth
}

/**
 * An icon with its name beside it, for bars where an icon alone would not be clear enough. When [stacked],
 * the name is under the icon in a smaller size, for screens too narrow to have them side by side; with
 * [large] as well, both are larger, for a bar tall enough, such as a flat dock.
 */
@Composable
fun BarLabelButton(
    @DrawableRes icon: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    stacked: Boolean = false,
    large: Boolean = false,
) {
    if (stacked) {
        BarSegment(onClick, modifier, enabled, padding = StackedPadding) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (large) 4.dp else 0.dp)) {
                Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(if (large) 32.dp else 26.dp))
                BarLabel(label, if (large) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall, Modifier)
            }
        }
    } else {
        BarSegment(onClick, modifier, enabled) {
            Row(horizontalArrangement = Arrangement.spacedBy(LabelGap), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(LabelIcon))
                // The label gets what the icon leaves.
                BarLabel(label, MaterialTheme.typography.titleLarge, Modifier.weight(1f, fill = false))
            }
        }
    }
}

@Composable
private fun BarLabel(label: String, style: TextStyle, modifier: Modifier) {
    BasicText(
        label,
        modifier = modifier,
        style = style.copy(color = LocalContentColor.current),
        maxLines = 1,
        softWrap = false,
        autoSize = TextAutoSize.StepBased(minFontSize = LabelMinSize, maxFontSize = style.fontSize),
    )
}

/**
 * A title in the accent colour with a short line under it, like the chosen source in MBUX. With [onClick],
 * it is a tab: when not [selected], it is dimmed without the line, and a press chooses it.
 */
@Composable
fun TabTitle(
    title: String,
    modifier: Modifier = Modifier,
    selected: Boolean = true,
    onClick: (() -> Unit)? = null,
    lineWidth: Dp = 48.dp,
) {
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
            Modifier.width(lineWidth).height(3.dp)
                .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent),
        )
    }
}
