package no.kasseth.ttlauncher.feature.home

import android.os.SystemClock
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.Density
import no.kasseth.ttlauncher.feature.maps.mapPageGeometry
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.ZonedDateTime
import kotlinx.coroutines.delay
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.app.LauncherApplication
import no.kasseth.ttlauncher.feature.alerts.AlertBanner
import no.kasseth.ttlauncher.feature.maps.DpRect
import no.kasseth.ttlauncher.feature.maps.GuidanceState
import no.kasseth.ttlauncher.feature.maps.LocalMapControls
import no.kasseth.ttlauncher.feature.maps.MapPageLayout
import no.kasseth.ttlauncher.feature.maps.MapWidget
import no.kasseth.ttlauncher.feature.maps.arrivalCard
import no.kasseth.ttlauncher.feature.maps.formatDistance
import no.kasseth.ttlauncher.feature.maps.rememberOnline
import no.kasseth.ttlauncher.feature.radio.LocalRadio
import no.kasseth.ttlauncher.feature.radio.RadioCardContent
import no.kasseth.ttlauncher.feature.speed.SpeedCardContent
import no.kasseth.ttlauncher.feature.widgets.formatTime
import androidx.compose.runtime.SideEffect
import no.kasseth.ttlauncher.feature.maps.MapLayer
import no.kasseth.ttlauncher.feature.maps.MapPageGeometry
import no.kasseth.ttlauncher.feature.maps.TurnWindowContent
import no.kasseth.ttlauncher.feature.maps.turnWindow
import no.kasseth.ttlauncher.feature.maps.withTurnWindow
import no.kasseth.ttlauncher.feature.maps.NextTurn
import no.kasseth.ttlauncher.ui.theme.LocalGlassBackdrop
import no.kasseth.ttlauncher.ui.theme.MapCard
import no.kasseth.ttlauncher.ui.theme.glassBackdropSource
import no.kasseth.ttlauncher.ui.theme.redOnGlass
import no.kasseth.ttlauncher.ui.theme.rememberGlassBackdrop

/**
 * The fixed first page, after Rune's map pictures: the map from the top bar to the dock, with the arrival
 * (while guiding) at the top left, the speed and limit at the bottom left, the radio at the bottom right and
 * alerts at the top between them, then the [notice] and the [banner]. The top bar ([PageTopBar]) has Home, the
 * driver's name, the next turn while guiding, the muted sign, the internet, the clock and the Messages corner. The places are scaled to the room
 * the page has ([mapPageGeometry]); the cards are drawn at that scale, their buttons never under 48 dp.
 */
@Composable
fun MapStartPage(
    profileName: String,
    onHome: () -> Unit,
    onProfile: (() -> Unit)?,
    notice: String?,
    noticeIsError: Boolean,
    banner: (@Composable () -> Unit)?,
) {
    val context = LocalContext.current
    val app = if (LocalInspectionMode.current) null else remember { context.applicationContext as? LauncherApplication }
    val guiding = app?.guidance?.state?.collectAsStateWithLifecycle()?.value is GuidanceState.Guiding
    val turn = app?.guidance?.nextTurn?.collectAsStateWithLifecycle()?.value
    val online = rememberOnline()
    val buttons = LocalMapControls.current?.buttons
    // The cards' frosted glass shows this map, blurred; null where the glass is painted.
    val backdrop = rememberGlassBackdrop()
    val layer = app?.navigationSettings?.layer?.collectAsStateWithLifecycle(null)?.value
    if (backdrop != null) SideEffect { backdrop.satellite = layer == MapLayer.SATELLITE }
    // The turn window closes when Google's last update grows old, so the time is looked at while guiding.
    val now by produceState(SystemClock.elapsedRealtime(), guiding) {
        while (guiding) {
            delay(1_000)
            value = SystemClock.elapsedRealtime()
        }
    }
    val window = turnWindow(guiding, turn, maxOf(now, turn?.at ?: 0L))
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val plain = remember(maxWidth, maxHeight) { mapPageGeometry(maxWidth.value, maxHeight.value) }
        // While the turn window is open the map's buttons, padding and alerts make room for it.
        val page = remember(plain, window != null) { if (window != null) plain.withTurnWindow() else plain }
        // A tap on the map shows its buttons; swipes still go to the pages.
        Box(
            Modifier.fillMaxSize().padding(top = page.mapTop.dp)
                .glassBackdropSource(backdrop)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { buttons?.show() },
        ) {
            MapWidget(page)
        }
        CompositionLocalProvider(LocalGlassBackdrop provides backdrop) { MapCards(page, profileName, onHome, onProfile, guiding, turn, window, online, notice, noticeIsError, banner) }
    }
}

/** Everything over the map, on its glass. */
@Composable
private fun MapCards(
    page: MapPageGeometry,
    profileName: String,
    onHome: () -> Unit,
    onProfile: (() -> Unit)?,
    guiding: Boolean,
    turn: NextTurn?,
    window: TurnWindowContent?,
    online: Boolean,
    notice: String?,
    noticeIsError: Boolean,
    banner: (@Composable () -> Unit)?,
) {
    Box(Modifier.fillMaxSize()) {
        // The turn is in the window while it is open, so the top bar leaves it out.
        PageTopBar(profileName, onHome, onProfile, guiding, turn.takeIf { window == null })
        // The start page's map always shows traffic while online, so live traffic is said then.
        arrivalCard(guiding, turn, online, trafficShown = true)?.let { arrival ->
            Scaled(page.arrival, page.scale, fixedHeight = false) {
                ArrivalCardView(arrival.secondsLeft, arrival.metersLeft, arrival.liveTraffic)
            }
        }
        Scaled(page.speed, page.scale) { MapCard(Modifier.fillMaxSize()) { SpeedCardContent() } }
        val place = page.turnWindow
        if (window != null && place != null) {
            Scaled(place, page.scale) { TurnWindowCard(window, turn?.arrow) }
        } else {
            val radio = LocalRadio.current
            Scaled(page.radio, page.scale, Modifier.then(if (radio != null) Modifier.clickable(onClick = radio.onOpen) else Modifier)) {
                MapCard(Modifier.fillMaxSize()) { RadioCardContent(touch = page.touch().dp) }
            }
        }
        Scaled(page.alerts, page.scale, fixedHeight = false) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AlertBanner(muteSize = page.touch().dp)
                if (notice != null) MapNotice(notice, noticeIsError)
                if (banner != null) banner()
            }
        }
    }
}

/**
 * [content] drawn [scale] times its size at [rect], so a card keeps the picture's proportions on a smaller
 * page: inside, the card is as many dp as in the picture.
 */
@Composable
private fun Scaled(
    rect: DpRect,
    scale: Float,
    modifier: Modifier = Modifier,
    fixedHeight: Boolean = true,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    Box(
        Modifier.offset(x = rect.left.dp, y = rect.top.dp).width(rect.width.dp)
            .then(if (fixedHeight) Modifier.height(rect.height.dp) else Modifier)
            .then(modifier),
    ) {
        CompositionLocalProvider(LocalDensity provides Density(density.density * scale, density.fontScale)) { content() }
    }
}

/**
 * "Waiting for the phone", or that the pages could not be loaded, under any alert. The text is always in the
 * text's colour: neither the accent nor the alert red reaches 4.5:1 on the glass over a light map, so an error
 * is marked by a red bar at the left, as an alert is.
 */
@Composable
private fun MapNotice(text: String, isError: Boolean) {
    MapCard(Modifier.fillMaxWidth()) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            if (isError) {
                Box(Modifier.padding(start = 10.dp, top = 10.dp, bottom = 10.dp).width(4.dp).fillMaxHeight().background(redOnGlass(MaterialTheme.colorScheme.error), RoundedCornerShape(2.dp)))
            }
            Text(
                text,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The flag, the time of arrival and the distance left; LIVE TRAFFIC under them only while it is live. */
@Composable
private fun ArrivalCardView(secondsLeft: Int, metersLeft: Int?, liveTraffic: Boolean) {
    val time = formatTime(ZonedDateTime.now().plusSeconds(secondsLeft.toLong()))
    val distance = metersLeft?.let { formatDistance(it) }
    val description = distance?.let { stringResource(R.string.navigation_arrival_distance, time, it) }
        ?: stringResource(R.string.navigation_arrival, time)
    val divider = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    MapCard(Modifier.fillMaxWidth().then(if (liveTraffic) Modifier.height(MapPageLayout.Arrival.height.dp) else Modifier)) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().height(if (liveTraffic) 36.dp else 46.dp).padding(horizontal = 16.dp)
                    .clearAndSetSemantics { contentDescription = description },
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(R.drawable.ic_status_arrival), contentDescription = null, modifier = Modifier.size(22.dp))
                Text(time, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                if (distance != null) Text(distance, fontSize = 22.sp, maxLines = 1)
            }
            if (liveTraffic) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(divider))
                val live = stringResource(R.string.map_live)
                val traffic = stringResource(R.string.map_traffic)
                val label = stringResource(R.string.map_live_traffic)
                Box(Modifier.fillMaxSize().clearAndSetSemantics { contentDescription = label }, contentAlignment = Alignment.Center) {
                    Text(
                        buildAnnotatedString {
                            withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)) { append(live) }
                            withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant)) { append(traffic) }
                        },
                        fontSize = 17.sp,
                        letterSpacing = 0.5.sp,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
