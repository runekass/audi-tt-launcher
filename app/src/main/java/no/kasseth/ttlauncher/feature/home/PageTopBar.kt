package no.kasseth.ttlauncher.feature.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.app.LauncherApplication
import no.kasseth.ttlauncher.feature.maps.MapPageLayout
import no.kasseth.ttlauncher.feature.maps.NextTurn
import no.kasseth.ttlauncher.feature.maps.TurnArrow
import no.kasseth.ttlauncher.feature.maps.formatDistance
import no.kasseth.ttlauncher.feature.maps.topBarTurn
import no.kasseth.ttlauncher.feature.maps.topBarTurnPlaces
import no.kasseth.ttlauncher.ui.status.StatusSigns
import no.kasseth.ttlauncher.ui.status.statusSignsEnd
import no.kasseth.ttlauncher.ui.theme.HomeCorner
import no.kasseth.ttlauncher.ui.theme.LocalSkin
import no.kasseth.ttlauncher.ui.theme.MessagesCorner
import no.kasseth.ttlauncher.ui.theme.NameTab
import no.kasseth.ttlauncher.ui.theme.topBarGlass

/**
 * The top bar of the map page and of the widget pages, so it stays the same while swiping between them: Home,
 * the name tab, then the next turn while guiding (on the map page) or [middle] (the widget pages' page
 * count and notice), the muted sign, the internet and the clock, and the Messages corner at the right. The
 * turn stands as in the picture ([topBarTurnPlaces]): the road name centred and cut with dots short of the
 * name tab and the distance. What Messages opens is not decided yet, so it is dimmed and cannot be tapped.
 */
@Composable
internal fun PageTopBar(
    profileName: String,
    onHome: () -> Unit,
    onProfile: (() -> Unit)?,
    guiding: Boolean = false,
    turn: NextTurn? = null,
    middle: (@Composable () -> Unit)? = null,
) {
    val context = LocalContext.current
    val app = if (LocalInspectionMode.current) null else remember { context.applicationContext as? LauncherApplication }
    val muted = app?.alerts?.muted?.collectAsStateWithLifecycle()?.value == true
    val bar = LocalSkin.current.topBar
    val look = if (bar != null) Modifier.topBarGlass(bar) else Modifier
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
            } else if (middle != null) {
                androidx.compose.foundation.layout.Box(Modifier.layoutId(MiddleId)) { middle() }
            }
            StatusSigns(Modifier.layoutId(SignsId), muted = muted)
            HomeCorner(onHome, Modifier.layoutId(CornerId))
            MessagesCorner(onClick = null, modifier = Modifier.layoutId(MessagesId))
        },
        modifier = Modifier.fillMaxWidth().height(MapPageLayout.MapTop.dp).then(look),
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        fun find(id: String) = measurables.firstOrNull { it.layoutId == id }
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        // The tab and the corners reach below the bar with their 64 dp touch height.
        val tall = Constraints(maxWidth = constraints.maxWidth)
        val tab = find(TabId)!!.measure(tall)
        val signs = find(SignsId)!!.measure(loose)
        val corner = find(CornerId)!!.measure(tall)
        val messages = find(MessagesId)!!.measure(tall)
        val distancePlaceable = find(DistanceId)?.measure(loose)
        val arrow = find(ArrowId)?.measure(loose)
        val signsRight = width - statusSignsEnd(width.toDp().value).dp.roundToPx()
        val signsLeft = signsRight - signs.width
        // The tab's slant at the height of the text.
        val tabRight = tab.width.toDp().value - TabSlantAtText
        val places = distancePlaceable?.let {
            topBarTurnPlaces(
                width = width.toDp().value,
                tabRight = tabRight,
                signsLeft = signsLeft.toDp().value,
                distanceWidth = it.width.toDp().value,
            )
        }
        val road = places?.takeIf { it.hasName }?.let { p ->
            find(RoadId)?.measure(Constraints.fixedWidth((p.nameRight - p.nameLeft).dp.roundToPx()))
        }
        val middleLeft = (tabRight + MiddleGap).dp.roundToPx()
        val middlePlaceable = find(MiddleId)?.measure(
            Constraints(maxWidth = (signsLeft - MiddleGap.dp.roundToPx() - middleLeft).coerceAtLeast(0), maxHeight = height),
        )
        layout(width, height) {
            fun middle(p: Placeable) = (height - p.height) / 2
            tab.place(0, 0)
            if (places != null) {
                road?.place(places.nameLeft.dp.roundToPx(), middle(road))
                distancePlaceable.place(places.distanceRight.dp.roundToPx() - distancePlaceable.width, middle(distancePlaceable))
                arrow?.place(places.arrowLeft.dp.roundToPx(), middle(arrow))
            }
            middlePlaceable?.place(middleLeft, middle(middlePlaceable))
            signs.place(signsLeft, middle(signs))
            corner.place(0, 0)
            messages.place(width - messages.width, 0)
        }
    }
}

private const val TabId = "tab"
private const val RoadId = "road"
private const val DistanceId = "distance"
private const val ArrowId = "arrow"
private const val MiddleId = "middle"
private const val SignsId = "signs"
private const val CornerId = "corner"
private const val MessagesId = "messages"

/** How far left of the name tab's top corner its slant is at the height of the text. */
private const val TabSlantAtText = 18.5f

/** Between the middle part and the name tab and the signs. */
private const val MiddleGap = 16f
