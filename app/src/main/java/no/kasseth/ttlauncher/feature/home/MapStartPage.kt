package no.kasseth.ttlauncher.feature.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import no.kasseth.ttlauncher.feature.maps.TurnArrow
import no.kasseth.ttlauncher.feature.maps.mapPageGeometry
import no.kasseth.ttlauncher.feature.maps.topBarTurnPlaces
import no.kasseth.ttlauncher.ui.status.StatusSigns
import no.kasseth.ttlauncher.ui.status.statusSignsEnd
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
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
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.app.LauncherApplication
import no.kasseth.ttlauncher.feature.alerts.AlertBanner
import no.kasseth.ttlauncher.feature.maps.DpRect
import no.kasseth.ttlauncher.feature.maps.GuidanceState
import no.kasseth.ttlauncher.feature.maps.LocalMapControls
import no.kasseth.ttlauncher.feature.maps.MapPageLayout
import no.kasseth.ttlauncher.feature.maps.MapWidget
import no.kasseth.ttlauncher.feature.maps.NextTurn
import no.kasseth.ttlauncher.feature.maps.arrivalCard
import no.kasseth.ttlauncher.feature.maps.formatDistance
import no.kasseth.ttlauncher.feature.maps.rememberOnline
import no.kasseth.ttlauncher.feature.maps.topBarTurn
import no.kasseth.ttlauncher.feature.radio.LocalRadio
import no.kasseth.ttlauncher.feature.radio.RadioCardContent
import no.kasseth.ttlauncher.feature.speed.SpeedCardContent
import no.kasseth.ttlauncher.feature.widgets.formatTime
import no.kasseth.ttlauncher.ui.theme.HomeCorner
import no.kasseth.ttlauncher.ui.theme.LocalSkin
import no.kasseth.ttlauncher.ui.theme.MapCard
import no.kasseth.ttlauncher.ui.theme.NameTab

/**
 * The fixed first page, after Rune's map pictures: the map from the top bar to the dock, with the arrival
 * (while guiding) at the top left, the speed and limit at the bottom left, the radio at the bottom right and
 * alerts at the top between them, then the [notice] and the [banner]. The top bar has Home, the driver's name,
 * the next turn while guiding, the muted sign, the internet and the clock. The places are scaled to the room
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
    val muted = app?.alerts?.muted?.collectAsStateWithLifecycle()?.value == true
    val online = rememberOnline()
    val buttons = LocalMapControls.current?.buttons
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val page = remember(maxWidth, maxHeight) { mapPageGeometry(maxWidth.value, maxHeight.value) }
        // A tap on the map shows its buttons; swipes still go to the pages.
        Box(
            Modifier.fillMaxSize().padding(top = page.mapTop.dp)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { buttons?.show() },
        ) {
            MapWidget(page)
        }
        MapTopBar(profileName, onHome, onProfile, guiding, turn, muted)
        // The start page's map always shows traffic while online, so live traffic is said then.
        arrivalCard(guiding, turn, online, trafficShown = true)?.let { arrival ->
            Scaled(page.arrival, page.scale, fixedHeight = false) {
                ArrivalCardView(arrival.secondsLeft, arrival.metersLeft, arrival.liveTraffic)
            }
        }
        Scaled(page.speed, page.scale) { MapCard(Modifier.fillMaxSize()) { SpeedCardContent() } }
        val radio = LocalRadio.current
        Scaled(page.radio, page.scale, Modifier.then(if (radio != null) Modifier.clickable(onClick = radio.onOpen) else Modifier)) {
            MapCard(Modifier.fillMaxSize()) { RadioCardContent(touch = page.touch().dp) }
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

/** "Waiting for the phone", or that the pages could not be loaded, under any alert. */
@Composable
private fun MapNotice(text: String, isError: Boolean) {
    MapCard(Modifier.fillMaxWidth()) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            style = MaterialTheme.typography.titleMedium,
            color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * The top bar: Home, the name tab, the next turn while guiding, then the muted sign, the internet and the
 * clock. The turn stands as in the picture ([topBarTurnPlaces]): the road name centred and cut with dots short
 * of the name tab and the distance.
 */
@Composable
private fun MapTopBar(
    profileName: String,
    onHome: () -> Unit,
    onProfile: (() -> Unit)?,
    guiding: Boolean,
    turn: NextTurn?,
    muted: Boolean,
) {
    val bar = LocalSkin.current.topBar
    val look = if (bar != null) {
        Modifier.background(bar.color).drawBehind {
            val line = 1.dp.toPx()
            drawRect(bar.line, topLeft = Offset(0f, size.height - line), size = Size(size.width, line))
        }
    } else {
        Modifier
    }
    val next = topBarTurn(guiding, turn)
    val distance = next?.let { formatDistance(it.meters) }
    val description = next?.let { shown -> shown.road?.let { stringResource(R.string.map_next_turn, distance!!, it) } ?: distance }
    Layout(
        content = {
            NameTab(R.drawable.ic_person, profileName, onProfile, Modifier.layoutId(TabId))
            if (next != null && distance != null) {
                next.road?.let {
                    Text(
                        it,
                        modifier = Modifier.layoutId(RoadId).clearAndSetSemantics {},
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 20.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    distance,
                    modifier = Modifier.layoutId(DistanceId).clearAndSetSemantics { contentDescription = description.orEmpty() },
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                turn?.arrow?.let {
                    Image(it.asImageBitmap(), contentDescription = null, modifier = Modifier.layoutId(ArrowId).size(TurnArrow.dp))
                }
            }
            StatusSigns(Modifier.layoutId(SignsId), muted = muted)
            HomeCorner(onHome, Modifier.layoutId(CornerId))
        },
        modifier = Modifier.fillMaxWidth().height(MapPageLayout.MapTop.dp).then(look),
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        fun find(id: String) = measurables.firstOrNull { it.layoutId == id }
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        // The tab and the corner reach below the bar with their 64 dp touch height.
        val tall = Constraints(maxWidth = constraints.maxWidth)
        val tab = find(TabId)!!.measure(tall)
        val signs = find(SignsId)!!.measure(loose)
        val corner = find(CornerId)!!.measure(tall)
        val distancePlaceable = find(DistanceId)?.measure(loose)
        val arrow = find(ArrowId)?.measure(loose)
        val signsRight = width - statusSignsEnd(width.toDp().value).dp.roundToPx()
        val signsLeft = signsRight - signs.width
        val places = distancePlaceable?.let {
            topBarTurnPlaces(
                width = width.toDp().value,
                // The tab's slant at the height of the text.
                tabRight = tab.width.toDp().value - TabSlantAtText,
                signsLeft = signsLeft.toDp().value,
                distanceWidth = it.width.toDp().value,
            )
        }
        val road = places?.takeIf { it.hasName }?.let { p ->
            find(RoadId)?.measure(Constraints.fixedWidth((p.nameRight - p.nameLeft).dp.roundToPx()))
        }
        layout(width, height) {
            fun middle(p: androidx.compose.ui.layout.Placeable) = (height - p.height) / 2
            tab.place(0, 0)
            if (places != null) {
                road?.place(places.nameLeft.dp.roundToPx(), middle(road))
                distancePlaceable.place(places.distanceRight.dp.roundToPx() - distancePlaceable.width, middle(distancePlaceable))
                arrow?.place(places.arrowLeft.dp.roundToPx(), middle(arrow))
            }
            signs.place(signsLeft, middle(signs))
            corner.place(0, 0)
        }
    }
}

private const val TabId = "tab"
private const val RoadId = "road"
private const val DistanceId = "distance"
private const val ArrowId = "arrow"
private const val SignsId = "signs"
private const val CornerId = "corner"

/** How far left of the name tab's top corner its slant is at the height of the text. */
private const val TabSlantAtText = 18.5f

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
