package no.kasseth.ttlauncher.feature.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.background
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
import no.kasseth.ttlauncher.ui.theme.HomeButton
import no.kasseth.ttlauncher.ui.theme.TopButton
import no.kasseth.ttlauncher.ui.theme.TopButtons
import no.kasseth.ttlauncher.ui.theme.LauncherTheme
import no.kasseth.ttlauncher.ui.theme.LocalSkin

private val ScreenMargin = 16.dp

/**
 * [onEdit] (a long press on the page) and [onProfile] are null when saved data cannot be used.
 * [banner] is shown over the top of the page, so the page does not move under the user's finger.
 * With [mapFullscreen] the map fills the screen above the dock instead of the pages; Back puts it back with
 * [onExitMapFullscreen].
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
    dock: DockActions,
    onEdit: (() -> Unit)?,
    notice: String? = null,
    /** The [notice] is an error, so it is in the error colour rather than the accent. */
    noticeIsError: Boolean = false,
    banner: (@Composable () -> Unit)? = null,
    mapFullscreen: Boolean = false,
    onExitMapFullscreen: () -> Unit = {},
) {
    val skin = LocalSkin.current
    Column(
        // A top bar or a flat dock reaches the edge of the screen.
        modifier = Modifier.safeDrawingPadding().padding(
            top = if (skin.topBar != null) 0.dp else 8.dp,
            bottom = if (skin.dock.color != null) 0.dp else 8.dp,
        ),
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
            Dock(dock)
            return@Column
        }
        StatusBar(profileName, pages, pagerState.currentPage, notice, noticeIsError, now, onHome, onProfile)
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
        Dock(dock)
    }
}

/** Home and the driver's name at the top left, then which page this is, any notice and the time. */
@Composable
private fun StatusBar(
    profileName: String,
    pages: List<Page>,
    current: Int,
    notice: String?,
    noticeIsError: Boolean,
    now: ZonedDateTime,
    onHome: () -> Unit,
    onProfile: (() -> Unit)?,
) {
    val bar = LocalSkin.current.topBar
    val look = if (bar != null) {
        Modifier.background(bar.color).drawBehind {
            // The thin line along the bottom of the bar.
            val line = 1.dp.toPx()
            drawRect(bar.line, topLeft = Offset(0f, size.height - line), size = Size(size.width, line))
        }
    } else {
        Modifier
    }
    Row(
        modifier = Modifier.fillMaxWidth().then(look).padding(horizontal = ScreenMargin),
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
            color = if (noticeIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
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
                onOpenApp = {}, onNavigate = {}, onHome = {}, onProfile = {},
                dock = DockActions(onApps = {}, onNavigation = {}, onMedia = {}, onPhone = null, onSettings = {}), onEdit = {},
            )
        }
    }
}
