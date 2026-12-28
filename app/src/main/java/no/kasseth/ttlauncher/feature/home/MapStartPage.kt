package no.kasseth.ttlauncher.feature.home

import androidx.compose.foundation.Image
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.onSizeChanged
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
import no.kasseth.ttlauncher.ui.status.StatusRow
import no.kasseth.ttlauncher.ui.theme.HomeCorner
import no.kasseth.ttlauncher.ui.theme.LocalSkin
import no.kasseth.ttlauncher.ui.theme.MapCard
import no.kasseth.ttlauncher.ui.theme.NameTab

/**
 * The fixed first page, after Rune's map pictures: the map from the top bar to the dock, with the arrival
 * (while guiding) at the top left, the speed and limit at the bottom left, the radio at the bottom right and
 * alerts at the top between them. The top bar has Home, the driver's name, the next turn while guiding, the
 * internet and the clock. [banner] is shown under the alerts, as on the other pages.
 */
@Composable
fun MapStartPage(
    profileName: String,
    onHome: () -> Unit,
    onProfile: (() -> Unit)?,
    banner: (@Composable () -> Unit)?,
) {
    val context = LocalContext.current
    val app = if (LocalInspectionMode.current) null else remember { context.applicationContext as? LauncherApplication }
    val guiding = app?.guidance?.state?.collectAsStateWithLifecycle()?.value is GuidanceState.Guiding
    val turn = app?.guidance?.nextTurn?.collectAsStateWithLifecycle()?.value
    val online = rememberOnline()
    val buttons = LocalMapControls.current?.buttons
    Box(Modifier.fillMaxSize()) {
        // A tap on the map shows its buttons; swipes still go to the pages.
        Box(
            Modifier.fillMaxSize().padding(top = MapPageLayout.MapTop.dp)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { buttons?.show() },
        ) {
            MapWidget(startPage = true)
        }
        MapTopBar(profileName, onHome, onProfile, guiding, turn)
        // The start page's map always shows traffic while online, so live traffic is said then.
        arrivalCard(guiding, turn, online, trafficShown = true)?.let { arrival ->
            ArrivalCardView(arrival.secondsLeft, arrival.metersLeft, arrival.liveTraffic, MapPageLayout.Arrival)
        }
        MapCard(Modifier.place(MapPageLayout.Speed, fixedHeight = true)) { SpeedCardContent() }
        val radio = LocalRadio.current
        MapCard(
            Modifier.place(MapPageLayout.Radio, fixedHeight = true)
                .then(if (radio != null) Modifier.clickable(onClick = radio.onOpen) else Modifier),
        ) { RadioCardContent() }
        Column(
            Modifier
                .offset(x = MapPageLayout.AlertLeft.dp, y = MapPageLayout.AlertTop.dp)
                .width((MapPageLayout.AlertRight - MapPageLayout.AlertLeft).dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AlertBanner()
            if (banner != null) banner()
        }
    }
}

private fun Modifier.place(rect: DpRect, fixedHeight: Boolean): Modifier =
    offset(x = rect.left.dp, y = rect.top.dp).width(rect.width.dp).then(if (fixedHeight) Modifier.height(rect.height.dp) else Modifier)

/** The top bar: Home, the name tab, the next turn while guiding, then the internet and the clock. */
@Composable
private fun MapTopBar(profileName: String, onHome: () -> Unit, onProfile: (() -> Unit)?, guiding: Boolean, turn: NextTurn?) {
    val bar = LocalSkin.current.topBar
    val density = LocalDensity.current
    var tabWidth by remember { mutableStateOf(0.dp) }
    val look = if (bar != null) {
        Modifier.background(bar.color).drawBehind {
            val line = 1.dp.toPx()
            drawRect(bar.line, topLeft = Offset(0f, size.height - line), size = Size(size.width, line))
        }
    } else {
        Modifier
    }
    Box(Modifier.fillMaxWidth().height(MapPageLayout.MapTop.dp).then(look)) {
        val next = topBarTurn(guiding, turn)
        StatusRow(
            showArrival = false,
            leftReserve = tabWidth + 24.dp,
            middle = next?.let { shown ->
                {
                    val distance = formatDistance(shown.meters)
                    val description = shown.road?.let { stringResource(R.string.map_next_turn, distance, it) } ?: distance
                    Row(
                        Modifier.weight(1f, fill = false).clearAndSetSemantics { contentDescription = description },
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        shown.road?.let {
                            Text(
                                it,
                                modifier = Modifier.weight(1f, fill = false),
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 20.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(distance, color = MaterialTheme.colorScheme.onSurface, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        turn?.arrow?.let { Image(it.asImageBitmap(), contentDescription = null, modifier = Modifier.size(30.dp)) }
                    }
                }
            },
        )
        NameTab(
            R.drawable.ic_person,
            profileName,
            onProfile,
            Modifier.onSizeChanged { tabWidth = with(density) { it.width.toDp() } },
        )
        HomeCorner(onHome)
    }
}

/** The flag, the time of arrival and the distance left; LIVE TRAFFIC under them only while it is live. */
@Composable
private fun ArrivalCardView(secondsLeft: Int, metersLeft: Int?, liveTraffic: Boolean, rect: DpRect) {
    val time = formatTime(ZonedDateTime.now().plusSeconds(secondsLeft.toLong()))
    val distance = metersLeft?.let { formatDistance(it) }
    val description = distance?.let { stringResource(R.string.navigation_arrival_distance, time, it) }
        ?: stringResource(R.string.navigation_arrival, time)
    val divider = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    MapCard(Modifier.place(rect, fixedHeight = liveTraffic)) {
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
