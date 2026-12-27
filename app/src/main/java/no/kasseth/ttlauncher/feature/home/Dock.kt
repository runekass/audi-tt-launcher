package no.kasseth.ttlauncher.feature.home

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import no.kasseth.ttlauncher.ui.theme.IceBlue
import no.kasseth.ttlauncher.ui.theme.blurAlpha
import android.graphics.Bitmap
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.core.content.ContextCompat
import no.kasseth.ttlauncher.ui.theme.tintOf
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.ui.theme.Bar
import no.kasseth.ttlauncher.ui.theme.BarDivider
import no.kasseth.ttlauncher.ui.theme.BarLabelButton
import no.kasseth.ttlauncher.ui.theme.LocalSkin
import no.kasseth.ttlauncher.ui.theme.chosenBackground
import no.kasseth.ttlauncher.ui.theme.labelsFitBeside

/** The dock's buttons, in order. */
enum class DockItem { APPS, NAVIGATION, MEDIA, PHONE, SETTINGS }

/**
 * What the dock's buttons do. [onPhone] is null until calls are implemented, and its button is then dimmed.
 * While [routeActive], Navigation reads End route.
 */
class DockActions(
    val onApps: () -> Unit,
    val onNavigation: () -> Unit,
    val onMedia: () -> Unit,
    val onPhone: (() -> Unit)?,
    val onSettings: () -> Unit,
    val routeActive: Boolean = false,
)

/** At most this wide per button in a flat dock, so the buttons stay together in the middle of a wide screen. */
private val FlatButtonWidth = 120.dp

/** The framed dock has this margin on each side, like the pages above it. */
private val DockMargin = 16.dp

/**
 * The dock along the bottom. [shown] is the button for the screen shown, lit; Navigation is also lit while a
 * route runs. A skin with a flat [DockLook][no.kasseth.ttlauncher.ui.theme.DockLook] has a band across the
 * bottom with the names under their icons; the others have a framed bar, with the names beside their icons
 * where they all fit.
 */
@Composable
fun Dock(actions: DockActions, shown: DockItem? = null) {
    val labels = listOf(
        stringResource(R.string.dock_apps),
        stringResource(if (actions.routeActive) R.string.navigation_end else R.string.dock_navigation),
        stringResource(R.string.dock_media),
        stringResource(R.string.dock_phone),
        stringResource(R.string.dock_settings),
    )
    val lit = { item: DockItem -> item == shown || (item == DockItem.NAVIGATION && actions.routeActive) }
    val look = LocalSkin.current.dock
    val flat = look.color
    if (flat != null) {
        LitDock(actions, labels, lit, shown, look.height)
    } else {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = DockMargin)) {
            // Each part gets an equal share, less the dividers.
            val stacked = !labelsFitBeside(labels, (maxWidth - (labels.size - 1).dp) / labels.size)
            Bar(Modifier.fillMaxWidth(), height = look.height) {
                DockButtons(actions, labels, lit, stacked = stacked, width = null, divider = false)
            }
        }
    }
}

/** [width] null shares the bar equally. With [divider], each button is closed off by a divider after it. */
@Composable
private fun RowScope.DockButtons(
    actions: DockActions,
    labels: List<String>,
    lit: (DockItem) -> Boolean,
    stacked: Boolean,
    width: Dp?,
    divider: Boolean,
) {
    val items = listOf(
        DockButton(DockItem.APPS, R.drawable.ic_apps, actions.onApps),
        DockButton(
            DockItem.NAVIGATION,
            if (actions.routeActive) R.drawable.ic_close else R.drawable.ic_navigation,
            actions.onNavigation,
        ),
        DockButton(DockItem.MEDIA, R.drawable.ic_media, actions.onMedia),
        DockButton(DockItem.PHONE, R.drawable.ic_phone, actions.onPhone),
        DockButton(DockItem.SETTINGS, R.drawable.ic_settings, actions.onSettings),
    )
    val skin = LocalSkin.current
    items.forEachIndexed { i, button ->
        if (i > 0 && !divider) BarDivider()
        val on = lit(button.item)
        val size = if (width != null) Modifier.width(width) else Modifier.weight(1f)
        // Lit in the skin's look for what is chosen, or else in the accent.
        val look = if (on && skin.chosen != null) Modifier.chosenBackground() else Modifier
        val color = when {
            on && skin.chosen == null -> MaterialTheme.colorScheme.primary
            on || skin.dock.color == null -> MaterialTheme.colorScheme.onSurface
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }
        Box(size.then(look).semantics { selected = on }) {
            CompositionLocalProvider(LocalContentColor provides color) {
                BarLabelButton(
                    button.icon,
                    labels[i],
                    onClick = { button.onClick?.invoke() },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = button.onClick != null,
                    stacked = stacked,
                    large = skin.dock.color != null,
                )
            }
        }
        if (divider) BarDivider()
    }
}

private class DockButton(val item: DockItem, @DrawableRes val icon: Int, val onClick: (() -> Unit)?)

/**
 * The flat dock's light, after Rune's target picture in ice blue, turned to the chosen colour: the band,
 * its top line from [lineMiddle] at the light's centre to [lineSide] at the screen's sides, the chosen
 * button's glass and line, the dividers, and the icons and names.
 */
private class DockLight(private val accent: Color) {
    private fun tint(color: Long) = tintOf(Color(color), accent, IceBlue.color)
    val bandTop = tint(0xFF121C26)
    val bandBottom = tint(0xFF141824)
    val lineMiddle = tint(0xFF54CDEE)
    val lineSide = tint(0xFF2B4052)
    val chosenTop = tint(0xFF142C3F)
    val chosenBottom = tint(0xFF2C607C)
    val chosenLine = tint(0xFF2DCDF5)
    val divider = tint(0xFF4E8CAC)
    val dividerLit = tint(0xFF5ACDF0)
    val off = tint(0xFF86B3CA)
    val on = tint(0xFF7FE6FB)
}

/** The light round the dock's top line, at its brightest. */
private const val GlowStrength = 0.3f

/** The names in the flat dock. */
private val DockNameSize = 15.5.sp

/** A divider, and the line along the top, are this thick. */
private val TopLine = 2.dp

/**
 * The flat dock: thin outline icons over their names, the chosen one lit, and a line along the top that is
 * brightest over the chosen button (or the middle, when none is) and lights the band just above and below
 * it. It runs unbroken over the chosen button.
 */
@Composable
private fun LitDock(actions: DockActions, labels: List<String>, lit: (DockItem) -> Boolean, shown: DockItem?, height: Dp) {
    val accent = MaterialTheme.colorScheme.primary
    val light = remember(accent) { DockLight(accent) }
    val items = listOf(
        DockButton(DockItem.APPS, R.drawable.ic_dock_apps, actions.onApps),
        DockButton(
            DockItem.NAVIGATION,
            if (actions.routeActive) R.drawable.ic_dock_close else R.drawable.ic_dock_navigation,
            actions.onNavigation,
        ),
        DockButton(DockItem.MEDIA, R.drawable.ic_dock_media, actions.onMedia),
        DockButton(DockItem.PHONE, R.drawable.ic_dock_phone, actions.onPhone),
        DockButton(DockItem.SETTINGS, R.drawable.ic_dock_settings, actions.onSettings),
    )
    // The light follows the screen shown, or Navigation while a route runs.
    val chosen = items.indexOfFirst { it.item == shown }.takeIf { it >= 0 } ?: items.indexOfFirst { lit(it.item) }
    BoxWithConstraints(Modifier.fillMaxWidth().height(height), contentAlignment = Alignment.Center) {
        val width = min(FlatButtonWidth, (maxWidth - 6.dp) / labels.size)
        val rowWidth = width * items.size + 1.dp * (items.size + 1)
        val centre = if (chosen >= 0) {
            (maxWidth - rowWidth) / 2 + 1.dp * (chosen + 1) + width * chosen + width / 2
        } else {
            maxWidth / 2
        }
        Box(
            Modifier.fillMaxWidth().height(height).drawWithCache {
                val band = Brush.verticalGradient(listOf(light.bandTop, light.bandBottom))
                // The line and the light round it fall off along the same curve from the centre.
                val stops = dockLightStops(centre.value, size.width / density)
                val line = Brush.horizontalGradient(
                    *stops.map { (at, f) -> at to lerp(light.lineSide, light.lineMiddle, f) }.toTypedArray(),
                )
                val glow = Brush.horizontalGradient(
                    *stops.map { (at, f) -> at to light.lineMiddle.copy(alpha = GlowStrength * f) }.toTypedArray(),
                )
                // The light reaches about 16 dp above and below the line, fading out.
                val reach = 16.dp.toPx()
                val lineY = TopLine.toPx() / 2
                val glowArea = Rect(0f, lineY - reach, size.width, lineY + reach)
                val fade = Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.5f to Color.White,
                    1f to Color.Transparent,
                    startY = glowArea.top,
                    endY = glowArea.bottom,
                )
                onDrawWithContent {
                    drawRect(band)
                    drawContent()
                    // Over the buttons, so the line runs unbroken over the chosen one.
                    drawContext.canvas.saveLayer(glowArea, Paint())
                    drawRect(glow, glowArea.topLeft, glowArea.size)
                    drawRect(fade, glowArea.topLeft, glowArea.size, blendMode = BlendMode.DstIn)
                    drawContext.canvas.restore()
                    drawRect(line, size = Size(size.width, TopLine.toPx()))
                }
            },
            contentAlignment = Alignment.Center,
        ) {
            Row(Modifier.height(height), verticalAlignment = Alignment.CenterVertically) {
                items.forEachIndexed { i, button ->
                    LitDivider(if (i == chosen || i == chosen + 1) light.dividerLit else light.divider)
                    LitDockButton(button, labels[i], on = lit(button.item), chosen = i == chosen, light = light, width = width)
                }
                LitDivider(if (chosen == items.lastIndex) light.dividerLit else light.divider)
            }
        }
    }
}

/** 1 dp, fading out at both ends. */
@Composable
private fun LitDivider(color: Color) {
    Box(
        Modifier.width(1.dp).fillMaxHeight(0.7f)
            .background(Brush.verticalGradient(0f to Color.Transparent, 0.5f to color, 1f to Color.Transparent)),
    )
}

@Composable
private fun LitDockButton(button: DockButton, label: String, on: Boolean, chosen: Boolean, light: DockLight, width: Dp) {
    val enabled = button.onClick != null
    Box(
        Modifier.width(width).fillMaxHeight()
            .then(if (chosen) Modifier.drawBehind { chosenGlass(light) } else Modifier)
            .semantics(mergeDescendants = true) { selected = on }
            .clickable(enabled = enabled, role = Role.Button) { button.onClick?.invoke() }
            .alpha(if (enabled) 1f else DimmedAlpha),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val iconColor = if (on) light.on else light.off
            val glow = if (on) rememberIconGlow(button.icon) else null
            Icon(
                painterResource(button.icon),
                contentDescription = null,
                modifier = Modifier.size(DockIcon).then(
                    if (glow != null) {
                        // A soft glow of about 4 dp that follows the lit icon's lines.
                        Modifier.drawBehind {
                            val spread = (glow.width - size.width) / 2
                            drawImage(glow, topLeft = Offset(-spread, -spread), colorFilter = ColorFilter.tint(light.on))
                        }
                    } else {
                        Modifier
                    },
                ),
                tint = iconColor,
            )
            Text(
                label,
                color = if (on) Color.White else light.off,
                fontSize = DockNameSize,
                fontWeight = FontWeight.Normal,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/** The chosen button's glass: darker at the top, a little light just under the top line, and a line along the bottom. */
private fun DrawScope.chosenGlass(light: DockLight) {
    drawRect(Brush.verticalGradient(listOf(light.chosenTop, light.chosenBottom)))
    val under = TopLine.toPx()
    drawRect(
        Brush.verticalGradient(0f to light.lineMiddle.copy(alpha = 0.22f), 1f to Color.Transparent, startY = under, endY = under + 12.dp.toPx()),
        topLeft = Offset(0f, under),
        size = Size(size.width, 12.dp.toPx()),
    )
    val line = 2.dp.toPx()
    drawRect(light.chosenLine, topLeft = Offset(0f, size.height - line), size = Size(size.width, line))
}

/** The flat dock's icons, and how far the lit one's glow reaches. */
private val DockIcon = 32.dp
private val IconGlow = 4.dp

/** The glow is this much stronger than the blurred lines, which are thin and spread thin. */
private const val IconGlowGain = 1.8f

/**
 * A glow for [icon], made once: the icon drawn in white with room round it, blurred by [IconGlow] (see
 * [blurAlpha]), and drawn tinted behind it. Null if the icon cannot be drawn.
 */
@Composable
private fun rememberIconGlow(@DrawableRes icon: Int): ImageBitmap? {
    val context = LocalContext.current
    val density = LocalDensity.current
    return remember(icon, density) {
        val side = with(density) { DockIcon.roundToPx() }
        val radius = with(density) { IconGlow.roundToPx() }
        val drawable = ContextCompat.getDrawable(context, icon)?.mutate() ?: return@remember null
        val room = 2 * radius
        val full = side + 2 * room
        val bitmap = Bitmap.createBitmap(full, full, Bitmap.Config.ARGB_8888)
        drawable.setBounds(room, room, room + side, room + side)
        drawable.setTint(android.graphics.Color.WHITE)
        drawable.draw(android.graphics.Canvas(bitmap))
        val pixels = IntArray(full * full)
        bitmap.getPixels(pixels, 0, full, 0, 0, full, full)
        val blurred = blurAlpha(IntArray(pixels.size) { pixels[it] ushr 24 }, full, full, radius)
        for (i in pixels.indices) {
            val alpha = (blurred[i] * IconGlowGain).toInt().coerceAtMost(255)
            pixels[i] = (alpha shl 24) or 0xFFFFFF
        }
        bitmap.setPixels(pixels, 0, full, 0, 0, full, full)
        bitmap.asImageBitmap()
    }
}

/** Phone is this faint while it cannot be used. */
private const val DimmedAlpha = 0.38f
