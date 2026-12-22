package no.kasseth.ttlauncher.feature.home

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
import androidx.compose.foundation.layout.widthIn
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
import no.kasseth.ttlauncher.core.model.GOOGLE_MAPS
import no.kasseth.ttlauncher.core.model.Page
import no.kasseth.ttlauncher.core.model.WidgetType
import no.kasseth.ttlauncher.feature.apps.InstalledApp
import no.kasseth.ttlauncher.feature.radio.LocalRadio
import no.kasseth.ttlauncher.feature.widgets.LauncherWidget
import no.kasseth.ttlauncher.feature.widgets.formatTime
import no.kasseth.ttlauncher.ui.theme.Bar
import no.kasseth.ttlauncher.ui.theme.BarDivider
import no.kasseth.ttlauncher.ui.theme.BarLabelButton
import no.kasseth.ttlauncher.ui.theme.LauncherTheme
import no.kasseth.ttlauncher.ui.theme.labelsFitBeside
import no.kasseth.ttlauncher.ui.theme.TabTitle
import no.kasseth.ttlauncher.ui.theme.LocalSkin

private val ScreenMargin = 16.dp
private val DockHeight = 72.dp

/** Opened by the map widget. Another start screen of the same app is used if this one has been renamed. */
private val GoogleMapsApp = AppShortcutConfig(GOOGLE_MAPS, "com.google.android.maps.MapsActivity", "Google Maps")

/**
 * [onEdit], [onManagePages] and [onProfiles] are null when saved data cannot be used.
 * [banner] is shown over the top of the page, so the page does not move under the user's finger.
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
    onApps: () -> Unit,
    onEdit: (() -> Unit)?,
    onManagePages: (() -> Unit)?,
    onProfiles: (() -> Unit)?,
    onSettings: () -> Unit,
    notice: String? = null,
    banner: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = Modifier.safeDrawingPadding().padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StatusBar(profileName, pages, pagerState.currentPage, notice, now)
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
            if (banner != null) Box(Modifier.padding(horizontal = ScreenMargin)) { banner() }
        }
        Dock(onHome, onApps, onEdit, onManagePages, onProfiles, onSettings)
    }
}

/**
 * One framed bar of icons with their names, like the bars on the radio screen. On a screen too narrow for
 * every name beside its icon, all the names go under their icons.
 */
@Composable
private fun Dock(
    onHome: () -> Unit,
    onApps: () -> Unit,
    onEdit: (() -> Unit)?,
    onManagePages: (() -> Unit)?,
    onProfiles: (() -> Unit)?,
    onSettings: () -> Unit,
) {
    val labels = listOf(
        stringResource(R.string.dock_home),
        stringResource(R.string.dock_apps),
        stringResource(R.string.dock_edit),
        stringResource(R.string.dock_pages),
        stringResource(R.string.dock_profiles),
        stringResource(R.string.dock_settings),
    )
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = ScreenMargin)) {
        // Each of the six parts gets an equal share, less the five dividers.
        val stacked = !labelsFitBeside(labels, (maxWidth - (labels.size - 1).dp) / labels.size)
        Bar(Modifier.fillMaxWidth(), height = DockHeight) {
            BarLabelButton(R.drawable.ic_home, labels[0], onHome, Modifier.weight(1f), stacked = stacked)
            BarDivider()
            BarLabelButton(R.drawable.ic_apps, labels[1], onApps, Modifier.weight(1f), stacked = stacked)
            BarDivider()
            BarLabelButton(
                R.drawable.ic_edit,
                labels[2],
                onClick = { onEdit?.invoke() },
                modifier = Modifier.weight(1f),
                enabled = onEdit != null,
                stacked = stacked,
            )
            BarDivider()
            BarLabelButton(
                R.drawable.ic_pages,
                labels[3],
                onClick = { onManagePages?.invoke() },
                modifier = Modifier.weight(1f),
                enabled = onManagePages != null,
                stacked = stacked,
            )
            BarDivider()
            BarLabelButton(
                R.drawable.ic_person,
                labels[4],
                onClick = { onProfiles?.invoke() },
                modifier = Modifier.weight(1f),
                enabled = onProfiles != null,
                stacked = stacked,
            )
            BarDivider()
            BarLabelButton(R.drawable.ic_settings, labels[5], onSettings, Modifier.weight(1f), stacked = stacked)
        }
    }
}

@Composable
private fun StatusBar(profileName: String, pages: List<Page>, current: Int, notice: String?, now: ZonedDateTime) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = ScreenMargin),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            profileName,
            modifier = Modifier.widthIn(max = 280.dp),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        // The page is shown like the chosen source on the radio screen.
        TabTitle(pages.getOrNull(current)?.name.orEmpty(), Modifier.widthIn(max = 320.dp))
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
        WidgetGridView(page.layout, Modifier.fillMaxSize()) { instance, modifier ->
            val open: (() -> Unit)? = when (instance.type) {
                WidgetType.RADIO -> radio?.onOpen
                WidgetType.MAP -> { { onOpenApp(GoogleMapsApp) } }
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
            HomeScreen("Driver", pages, rememberPagerState { pages.size }, null, ZonedDateTime.now(), {}, {}, {}, {}, {}, {}, {}, {})
        }
    }
}
