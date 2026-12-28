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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import no.kasseth.ttlauncher.ui.theme.DockLight
import no.kasseth.ttlauncher.ui.theme.chosenGlass
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.lerp
import no.kasseth.ttlauncher.ui.theme.rememberIconGlow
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

/**
 * One button in the dock or in a screen's own menu in the dock's style: [flatIcon] is the thin outline for a
 * flat dock, [framedIcon] the one for a framed bar. [on] lights it; without [onClick] it is dimmed.
 */
class MenuButton(
    @DrawableRes val flatIcon: Int,
    @DrawableRes val framedIcon: Int,
    val label: String,
    val on: Boolean,
    val onClick: (() -> Unit)?,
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
    val items = listOf(DockItem.APPS, DockItem.NAVIGATION, DockItem.MEDIA, DockItem.PHONE, DockItem.SETTINGS)
    val buttons = listOf(
        MenuButton(R.drawable.ic_dock_apps, R.drawable.ic_apps, stringResource(R.string.dock_apps), false, actions.onApps),
        MenuButton(
            if (actions.routeActive) R.drawable.ic_dock_close else R.drawable.ic_dock_navigation,
            if (actions.routeActive) R.drawable.ic_close else R.drawable.ic_navigation,
            stringResource(if (actions.routeActive) R.string.navigation_end else R.string.dock_navigation),
            false,
            actions.onNavigation,
        ),
        MenuButton(R.drawable.ic_dock_media, R.drawable.ic_media, stringResource(R.string.dock_media), false, actions.onMedia),
        MenuButton(R.drawable.ic_dock_phone, R.drawable.ic_phone, stringResource(R.string.dock_phone), false, actions.onPhone),
        MenuButton(R.drawable.ic_dock_settings, R.drawable.ic_settings, stringResource(R.string.dock_settings), false, actions.onSettings),
    ).mapIndexed { i, button ->
        val on = items[i] == shown || (items[i] == DockItem.NAVIGATION && actions.routeActive)
        MenuButton(button.flatIcon, button.framedIcon, button.label, on, button.onClick)
    }
    // The light follows the screen shown, or Navigation while a route runs.
    val chosen = items.indexOf(shown).takeIf { it >= 0 } ?: buttons.indexOfFirst { it.on }.takeIf { it >= 0 }
    MenuDock(buttons, chosen)
}

/**
 * [buttons] in the dock's style, [chosen] lit with the chosen glass and the light of the top line centred on
 * it. [buttonWidth] fixes each button's width, as for a screen's own menu of a few buttons in the middle;
 * null shares the width as the dock does.
 */
@Composable
fun MenuDock(buttons: List<MenuButton>, chosen: Int?, buttonWidth: Dp? = null) {
    val look = LocalSkin.current.dock
    if (look.color != null) {
        LitDock(buttons, chosen, look.height, buttonWidth)
    } else {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = DockMargin), contentAlignment = Alignment.Center) {
            // Each part gets an equal share, less the dividers.
            val share = buttonWidth ?: ((maxWidth - (buttons.size - 1).dp) / buttons.size)
            val stacked = !labelsFitBeside(buttons.map { it.label }, share)
            val size = if (buttonWidth != null) Modifier else Modifier.fillMaxWidth()
            Bar(size, height = look.height) {
                DockButtons(buttons, stacked = stacked, width = buttonWidth)
            }
        }
    }
}

/** [width] null shares the bar equally. */
@Composable
private fun RowScope.DockButtons(buttons: List<MenuButton>, stacked: Boolean, width: Dp?) {
    val skin = LocalSkin.current
    buttons.forEachIndexed { i, button ->
        if (i > 0) BarDivider()
        val on = button.on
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
                    button.framedIcon,
                    button.label,
                    onClick = { button.onClick?.invoke() },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = button.onClick != null,
                    stacked = stacked,
                    large = skin.dock.color != null,
                )
            }
        }
    }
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
private fun LitDock(buttons: List<MenuButton>, chosen: Int?, height: Dp, buttonWidth: Dp?) {
    val accent = MaterialTheme.colorScheme.primary
    val light = remember(accent) { DockLight(accent) }
    BoxWithConstraints(Modifier.fillMaxWidth().height(height), contentAlignment = Alignment.Center) {
        val width = buttonWidth ?: min(FlatButtonWidth, (maxWidth - 6.dp) / buttons.size)
        val rowWidth = width * buttons.size + 1.dp * (buttons.size + 1)
        val centre = if (chosen != null) {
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
                buttons.forEachIndexed { i, button ->
                    LitDivider(if (i == chosen || i == (chosen ?: -2) + 1) light.dividerLit else light.divider)
                    LitDockButton(button, chosen = i == chosen, light = light, width = width)
                }
                LitDivider(if (chosen == buttons.lastIndex) light.dividerLit else light.divider)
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
private fun LitDockButton(button: MenuButton, chosen: Boolean, light: DockLight, width: Dp) {
    val enabled = button.onClick != null
    val on = button.on
    Box(
        Modifier.width(width).fillMaxHeight()
            .then(if (chosen) Modifier.drawBehind { chosenGlass(light, TopLine.toPx()) } else Modifier)
            .semantics(mergeDescendants = true) { selected = on }
            .clickable(enabled = enabled, role = Role.Button) { button.onClick?.invoke() }
            .alpha(if (enabled) 1f else DimmedAlpha),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val iconColor = if (on) light.on else light.off
            val glow = if (on) rememberIconGlow(button.flatIcon, DockIcon, DockIcon, IconGlow) else null
            Icon(
                painterResource(button.flatIcon),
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
                button.label,
                color = if (on) Color.White else light.off,
                fontSize = DockNameSize,
                fontWeight = FontWeight.Normal,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/** The flat dock's icons, and how far the lit one's glow reaches. */
private val DockIcon = 32.dp
private val IconGlow = 4.dp

/** Phone is this faint while it cannot be used. */
private const val DimmedAlpha = 0.38f
