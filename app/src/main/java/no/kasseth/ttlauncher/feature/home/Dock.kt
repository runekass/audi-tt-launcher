package no.kasseth.ttlauncher.feature.home

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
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
        val accent = MaterialTheme.colorScheme.primary
        BoxWithConstraints(
            Modifier.fillMaxWidth().height(look.height).background(flat).drawBehind {
                // The line in the accent along the top.
                drawRect(accent.copy(alpha = 0.8f), size = Size(size.width, 1.dp.toPx()))
            },
            contentAlignment = Alignment.Center,
        ) {
            val width = min(FlatButtonWidth, (maxWidth - 6.dp) / labels.size)
            Row(Modifier.height(look.height), verticalAlignment = Alignment.CenterVertically) {
                BarDivider()
                DockButtons(actions, labels, lit, stacked = true, width = width, divider = true)
            }
        }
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
