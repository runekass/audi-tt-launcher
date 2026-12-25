package no.kasseth.ttlauncher.feature.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import java.time.ZonedDateTime
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.core.model.AppShortcutConfig
import no.kasseth.ttlauncher.core.model.DefaultHomeLayout
import no.kasseth.ttlauncher.core.model.DestinationConfig
import no.kasseth.ttlauncher.core.model.Page
import no.kasseth.ttlauncher.core.model.WidgetType
import no.kasseth.ttlauncher.feature.alerts.AlertBanner
import no.kasseth.ttlauncher.feature.alerts.AlertMutedIndicator
import no.kasseth.ttlauncher.feature.apps.InstalledApp
import no.kasseth.ttlauncher.feature.maps.LocalMapControls
import no.kasseth.ttlauncher.feature.maps.MapWidget
import no.kasseth.ttlauncher.feature.radio.LocalRadio
import no.kasseth.ttlauncher.ui.theme.Tile
import no.kasseth.ttlauncher.feature.widgets.LauncherWidget
import no.kasseth.ttlauncher.feature.widgets.formatTime
import no.kasseth.ttlauncher.ui.theme.Bar
import no.kasseth.ttlauncher.ui.theme.BarDivider
import no.kasseth.ttlauncher.ui.theme.BarLabelButton
import no.kasseth.ttlauncher.ui.theme.HomeButton
import no.kasseth.ttlauncher.ui.theme.TopButton
import no.kasseth.ttlauncher.ui.theme.TopButtons
import no.kasseth.ttlauncher.ui.theme.LauncherTheme
import no.kasseth.ttlauncher.ui.theme.labelsFitBeside
import no.kasseth.ttlauncher.ui.theme.LocalSkin

private val ScreenMargin = 16.dp
private val DockHeight = 72.dp

/**
 * [onEdit] (a long press on the page) and [onProfile] are null when saved data cannot be used. [onPhone] is
 * null until calls are implemented, and its button is then dimmed.
 * [banner] is shown over the top of the page, so the page does not move under the user's finger.
 * While [routeActive], the dock's Navigation button reads End route. With [mapFullscreen] the map fills
 * the screen above the dock instead of the pages; Back puts it back with [onExitMapFullscreen].
 */
@Composable
fun HomeScreen(
    profileName: String,
    pages: List<Page>,
    pagerState: PagerState,
    apps: List<InstalledApp>?,
    now: ZonedDateTime,
    onOpenApp: (AppShortcutConfig) -> Unit,
    onNavigate: (DestinationConfig) -> Unit,
    onHome: () -> Unit,
    onProfile: (() -> Unit)?,
    onApps: () -> Unit,
    onNavigation: () -> Unit,
    onMedia: () -> Unit,
    onPhone: (() -> Unit)?,
    onSettings: () -> Unit,
    onEdit: (() -> Unit)?,
    notice: String? = null,
    banner: (@Composable () -> Unit)? = null,
    routeActive: Boolean = false,
    mapFullscreen: Boolean = false,
    onExitMapFullscreen: () -> Unit = {},
) {
    Column(
        modifier = Modifier.safeDrawingPadding().padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (mapFullscreen) {
            BackHandler(onBack = onExitMapFullscreen)
            // The dock stays, so End route is still one tap away.
            Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = ScreenMargin)) {
                val buttons = LocalMapControls.current?.buttons
                Tile(Modifier.fillMaxSize().clip(LocalSkin.current.shape).clickable { buttons?.show() }) { MapWidget() }
                AlertBanner(Modifier.padding(8.dp))
            }
            Dock(onApps, onNavigation, onMedia, onPhone, onSettings, routeActive)
            return@Column
        }
        StatusBar(profileName, pages, pagerState.currentPage, notice, now, onHome, onProfile)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                // Padding inside the pager, so swipes that start at the screen edge also count.
                contentPadding = PaddingValues(horizontal = ScreenMargin),
                pageSpacing = ScreenMargin,
                key = { index -> pages.getOrNull(index)?.id ?: index },
            ) { index ->
                pages.getOrNull(index)?.let { page ->
                    val currentOnEdit by rememberUpdatedState(onEdit)
                    Box(Modifier.pointerInput(Unit) { detectTapGestures(onLongPress = { currentOnEdit?.invoke() }) }) {
                        PageContent(page, apps, now, onOpenApp, onNavigate, onEdit)
                    }
                }
            }
            // Over the top of the page, so nothing moves under the driver's finger.
            Column(Modifier.padding(horizontal = ScreenMargin), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AlertBanner()
                if (banner != null) banner()
            }
        }
        Dock(onApps, onNavigation, onMedia, onPhone, onSettings, routeActive)
    }
}

/**
 * One framed bar of icons with their names, like the bars on the radio screen. On a screen too narrow for
 * every name beside its icon, all the names go under their icons.
 */
@Composable
private fun Dock(
    onApps: () -> Unit,
    onNavigation: () -> Unit,
    onMedia: () -> Unit,
    onPhone: (() -> Unit)?,
    onSettings: () -> Unit,
    routeActive: Boolean,
) {
    val labels = listOf(
        stringResource(R.string.dock_apps),
        stringResource(if (routeActive) R.string.navigation_end else R.string.dock_navigation),
        stringResource(R.string.dock_media),
        stringResource(R.string.dock_phone),
        stringResource(R.string.dock_settings),
    )
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = ScreenMargin)) {
        // Each part gets an equal share, less the dividers.
        val stacked = !labelsFitBeside(labels, (maxWidth - (labels.size - 1).dp) / labels.size)
        Bar(Modifier.fillMaxWidth(), height = DockHeight) {
            BarLabelButton(R.drawable.ic_apps, labels[0], onApps, Modifier.weight(1f), stacked = stacked)
            BarDivider()
            BarLabelButton(
                if (routeActive) R.drawable.ic_close else R.drawable.ic_navigation,
                labels[1],
                onNavigation,
                Modifier.weight(1f),
                stacked = stacked,
            )
            BarDivider()
            BarLabelButton(R.drawable.ic_media, labels[2], onMedia, Modifier.weight(1f), stacked = stacked)
            BarDivider()
            BarLabelButton(
                R.drawable.ic_phone,
                labels[3],
                onClick = { onPhone?.invoke() },
                modifier = Modifier.weight(1f),
                enabled = onPhone != null,
                stacked = stacked,
            )
            BarDivider()
            BarLabelButton(R.drawable.ic_settings, labels[4], onSettings, Modifier.weight(1f), stacked = stacked)
        }
    }
}

/** Home and the driver's name at the top left, then which page this is, any notice and the time. */
@Composable
private fun StatusBar(
    profileName: String,
    pages: List<Page>,
    current: Int,
    notice: String?,
    now: ZonedDateTime,
    onHome: () -> Unit,
    onProfile: (() -> Unit)?,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = ScreenMargin),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TopButtons {
            HomeButton(onHome, more = true)
            TopButton(R.drawable.ic_person, profileName, onClick = { onProfile?.invoke() }, maxWidth = 260.dp)
        }
        if (pages.size > 1) {
            Text(
                stringResource(R.string.page_position, current + 1, pages.size),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        Text(
            notice.orEmpty(),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        AlertMutedIndicator()
        Text(formatTime(now), style = MaterialTheme.typography.titleLarge, maxLines = 1)
    }
}

@Composable
private fun PageContent(
    page: Page,
    apps: List<InstalledApp>?,
    now: ZonedDateTime,
    onOpenApp: (AppShortcutConfig) -> Unit,
    onNavigate: (DestinationConfig) -> Unit,
    onEdit: (() -> Unit)?,
) {
    if (page.layout.widgets.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                stringResource(R.string.page_empty),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    } else {
        val radio = LocalRadio.current
        val mapButtons = LocalMapControls.current?.buttons
        WidgetGridView(page.layout, Modifier.fillMaxSize()) { instance, modifier ->
            val open: (() -> Unit)? = when (instance.type) {
                WidgetType.RADIO -> radio?.onOpen
                // Shows the map's own buttons; Google Maps is one of them while a route runs, and in Navigation apps.
                WidgetType.MAP -> mapButtons?.let { { it.show() } }
                WidgetType.APP_SHORTCUT -> (instance.config as? AppShortcutConfig)?.let { { onOpenApp(it) } } ?: { onEdit?.invoke() }
                WidgetType.DESTINATION -> (instance.config as? DestinationConfig)?.let { { onNavigate(it) } } ?: { onEdit?.invoke() }
                else -> null
            }
            val click = if (open != null) {
                // Handles long press itself, because a clickable widget hides it from the page.
                Modifier.clip(LocalSkin.current.shape).combinedClickable(
                    onClick = open,
                    onLongClick = { onEdit?.invoke() },
                )
            } else {
                Modifier
            }
            LauncherWidget(instance, now, apps, modifier.then(click))
        }
    }
}

@Preview(widthDp = 1024, heightDp = 600)
@Composable
private fun HomeScreenPreview() {
    val pages = listOf(Page("1", "Home", DefaultHomeLayout), Page("2", "Music", DefaultHomeLayout))
    LauncherTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            HomeScreen(
                "Driver", pages, rememberPagerState { pages.size }, null, ZonedDateTime.now(),
                onOpenApp = {}, onNavigate = {}, onHome = {}, onProfile = {}, onApps = {}, onNavigation = {},
                onMedia = {}, onPhone = null, onSettings = {}, onEdit = {},
            )
        }
    }
}
