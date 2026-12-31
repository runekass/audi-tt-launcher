package no.kasseth.ttlauncher.feature.maps

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.net.Network
import android.net.NetworkCapabilities
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import no.kasseth.ttlauncher.ui.theme.glass
import no.kasseth.ttlauncher.ui.theme.LocalSkin
import no.kasseth.ttlauncher.ui.theme.GlassRadius
import no.kasseth.ttlauncher.ui.theme.GlassLight
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.annotation.DrawableRes
import kotlinx.coroutines.launch
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.Stable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.lifecycle.repeatOnLifecycle
import com.google.maps.android.compose.CameraPositionState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import java.time.ZonedDateTime
import no.kasseth.ttlauncher.feature.widgets.formatTime
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.gms.common.ConnectionResult
import com.google.android.libraries.navigation.ForceNightMode
import com.google.android.libraries.navigation.NavigationView
import com.google.android.gms.maps.GoogleMap
import androidx.compose.foundation.layout.PaddingValues
import no.kasseth.ttlauncher.app.LauncherApplication
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.MapsInitializer
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.ComposeMapColorScheme
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.rememberCameraPositionState
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import no.kasseth.ttlauncher.R

/** Above this, or when older than [STALE_AFTER_MILLIS], the position is shown as uncertain. */
const val UNCERTAIN_METERS = 50f
const val STALE_AFTER_MILLIS = 10_000L
private const val FollowZoom = 15f

/**
 * The map's own buttons on the home screen: [fullscreen] is whether it fills the screen above the dock;
 * [onContinueInMaps] hands the running route to the Google Maps app; [buttons] says whether they show.
 * Null in the editor, where the map has no buttons.
 */
class MapControls(
    val fullscreen: Boolean,
    val onToggleFullscreen: () -> Unit,
    val onContinueInMaps: () -> Unit,
    val buttons: MapButtonsState,
)

/**
 * Whether the map's round buttons show. They are hidden, so the map is clear; a tap on the map shows
 * them, and they hide again [MapButtonsMillis] after the last tap on the map or a button.
 */
@Stable
class MapButtonsState {
    var shown by mutableStateOf(false)
        private set

    /** Counts the taps, so each one starts the time again. */
    var taps by mutableIntStateOf(0)
        private set

    fun show() {
        shown = true
        taps++
    }

    fun hide() {
        shown = false
    }
}

private const val MapButtonsMillis = 8_000L

val LocalMapControls = compositionLocalOf<MapControls?> { null }

/**
 * Whether this place may have a Google map: only one is alive at a time, so a page that is not the one shown
 * has only the map's name, even while a swipe shows it.
 */
val LocalMapAllowed = compositionLocalOf { true }

/** The start page's map follows the car this close, tilted. */
private const val StartZoom = 17f
private const val StartTilt = 45f


/** The kinds of map close by themselves after this, so the choice never stays over the map. */
private const val LayerChoiceMillis = 8_000L

/** Norway, until a position is known. */
private val Overview = CameraPosition.fromLatLngZoom(LatLng(64.5, 12.0), 4f)

enum class MapAvailability { READY, NO_PLAY_SERVICES, NO_KEY }

fun mapAvailability(context: Context): MapAvailability {
    val services = GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context)
    if (services != ConnectionResult.SUCCESS) return MapAvailability.NO_PLAY_SERVICES
    val key = context.packageManager
        .getApplicationInfo(context.packageName, PackageManager.GET_META_DATA)
        .metaData?.getString("com.google.android.geo.API_KEY")
    return if (key.isNullOrBlank()) MapAvailability.NO_KEY else MapAvailability.READY
}

enum class PositionStatus { OFF, SEARCHING, UNCERTAIN, GOOD }

/** Google requires an uncertain position to be shown as such, never as precise. */
fun positionStatus(permitted: Boolean, accuracyMeters: Float?, ageMillis: Long?): PositionStatus = when {
    !permitted -> PositionStatus.OFF
    accuracyMeters == null || ageMillis == null -> PositionStatus.SEARCHING
    accuracyMeters > UNCERTAIN_METERS || ageMillis > STALE_AFTER_MILLIS -> PositionStatus.UNCERTAIN
    else -> PositionStatus.GOOD
}

/** Asks for the position if it has not been allowed. Call only while parked, since Android shows a dialog. */
@Composable
fun rememberLocationRequest(): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        // The road position starts at once, rather than the next time the launcher is shown.
        if (granted.values.any { it }) (context as? no.kasseth.ttlauncher.app.MainActivity)?.startRoad()
    }
    return {
        if (!hasLocationPermission(context)) {
            launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }
}

fun hasLocationPermission(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

/**
 * A map that follows the car, following Google's safety requirements for use while driving: it cannot be
 * touched, shows traffic only while online (never stale traffic as if live), and says when the position
 * may be wrong. Taps go to the widget around it, which shows the map's buttons ([MapButtonsState]).
 *
 * On the start page ([page] is its geometry) it fills the screen between the top bar and the dock under the
 * cards: tilted, heading up, dark, with its padding keeping the car between the cards and Google's logo clear
 * of them. The next turn and the arrival are then in the top bar and the arrival card, not on the map.
 */
@Composable
fun MapWidget(page: MapPageGeometry? = null) {
    val context = LocalContext.current
    val preview = LocalInspectionMode.current
    if (!LocalMapAllowed.current) {
        MapMessage(stringResource(R.string.widget_map))
        return
    }
    val availability = remember { if (preview) null else mapAvailability(context) }
    when (availability) {
        MapAvailability.READY -> {
            // The newer renderer where Play services has it; the older one needs the library in the manifest.
            remember { MapsInitializer.initialize(context.applicationContext, MapsInitializer.Renderer.LATEST, null) }
            val guidance = remember { (context.applicationContext as? LauncherApplication)?.guidance }
            val state = guidance?.state?.collectAsStateWithLifecycle()?.value ?: GuidanceState.Idle
            val settings = remember { (context.applicationContext as? LauncherApplication)?.navigationSettings }
            val layer = settings?.layer?.collectAsStateWithLifecycle(null)?.value
            val scope = rememberCoroutineScope()
            val look = MapLook(layer ?: MapLayer.DEFAULT) { chosen ->
                scope.launch {
                    try {
                        settings?.setLayer(chosen)
                    } catch (_: java.io.IOException) {
                        // The map stays as it was; the button can be tried again.
                    }
                }
            }
            if (guidance != null && state != GuidanceState.Idle) {
                GuidanceMap(guidance, state, look, page)
            } else {
                LiveMap(look, page)
            }
        }
        MapAvailability.NO_PLAY_SERVICES -> MapMessage(stringResource(R.string.map_no_play_services))
        MapAvailability.NO_KEY -> MapMessage(stringResource(R.string.map_no_key))
        null -> MapMessage(stringResource(R.string.widget_map))
    }
}

/** The map is moved this often at most: every frame at 60 a second. */
private const val MapFramesPerSecond = 60
private const val MapFrameNanos = 1_000_000_000L / MapFramesPerSecond * 8 / 10

private fun Location.toDrawFix() = DrawFix(
    timeMillis = elapsedRealtimeNanos / 1_000_000,
    lat = latitude,
    lon = longitude,
    accuracyMeters = accuracy.takeIf { hasAccuracy() },
    speedMps = speed.takeIf { hasSpeed() },
    speedAccuracyMps = speedAccuracyMetersPerSecond.takeIf { hasSpeedAccuracy() },
    bearing = bearing.takeIf { hasBearing() },
    bearingAccuracy = bearingAccuracyDegrees.takeIf { hasBearingAccuracy() },
)

/** The camera on [p]: heading up and tilted on the start page, north up in the widget. */
private fun CameraPositionState.follow(p: DrawnPosition, startPage: Boolean) {
    val zoomFollow = if (startPage) StartZoom else FollowZoom
    // The first fix: straight to the car, not a long flight from the overview. A move asked for before the map
    // is ready is kept and made once it is, even offline.
    val zoom = if (position.zoom < zoomFollow - 1) zoomFollow else position.zoom
    val target = LatLng(p.lat, p.lon)
    move(
        CameraUpdateFactory.newCameraPosition(
            if (startPage) {
                CameraPosition.Builder().target(target).zoom(zoom).tilt(StartTilt).bearing(p.heading ?: 0f).build()
            } else {
                CameraPosition.fromLatLngZoom(target, zoom)
            },
        ),
    )
}

/**
 * The car: an arrow in the theme's accent where the heading is known, a dot where it is not, grey when the
 * position is old or uncertain. [heading] is on the screen, degrees clockwise from up; [tilt] the map's.
 */
@Composable
private fun CarArrow(heading: Float?, tilt: Float, fresh: Boolean, modifier: Modifier) {
    val fill = if (fresh) MaterialTheme.colorScheme.primary else CarStale
    Canvas(
        modifier.size(40.dp).graphicsLayer {
            // Lying on the road, as the map is tilted.
            rotationX = tilt
            cameraDistance = 12 * density
        },
    ) {
        val r = size.minDimension / 2
        val c = center
        drawCircle(fill.copy(alpha = 0.18f), radius = r, center = c)
        val edge = Stroke(width = 2.dp.toPx(), join = StrokeJoin.Round)
        if (heading == null) {
            drawCircle(fill, radius = r * 0.42f, center = c)
            drawCircle(Color.White, radius = r * 0.42f, center = c, style = edge)
            return@Canvas
        }
        val arrow = Path().apply {
            moveTo(c.x, c.y - r * 0.78f)
            lineTo(c.x + r * 0.58f, c.y + r * 0.62f)
            lineTo(c.x, c.y + r * 0.32f)
            lineTo(c.x - r * 0.58f, c.y + r * 0.62f)
            close()
        }
        rotate(heading, c) {
            drawPath(arrow, fill)
            drawPath(arrow, Color.White, style = edge)
        }
    }
}

private val CarStale = Color(0xFF8E9DAF)

/** The kind of map shown, and how to change it. */
private class MapLook(val layer: MapLayer, val onLayer: (MapLayer) -> Unit)

@Composable
private fun LiveMap(look: MapLook, page: MapPageGeometry?) {
    val startPage = page != null
    val context = LocalContext.current
    val permitted = remember { hasLocationPermission(context) }
    // The road tracker's position, which keeps the best of the providers: listening to each provider here
    // let a rough network position pull the map off the car every 10 to 15 seconds (XTRONS, 2026-12-25).
    val road = remember { (context.applicationContext as? LauncherApplication)?.road }
    val tracked = road?.location?.collectAsStateWithLifecycle()?.value
    val location = if (permitted) tracked else null
    val online = rememberOnline()
    val now by produceState(SystemClock.elapsedRealtime()) {
        while (true) {
            delay(1_000)
            value = SystemClock.elapsedRealtime()
        }
    }
    val camera = rememberCameraPositionState { position = Overview }
    // The car glides between the GPS's fixes, a second apart; the camera follows it frame by frame and the car's
    // arrow stands at the camera's target, so the two never part. For drawing only: the speed sign, alerts and
    // trips keep the real fixes.
    val smooth = remember { SmoothPosition() }
    var drawn by remember { mutableStateOf<DrawnPosition?>(null) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // One frame loop for all fixes: started over for each, it lost a frame a second.
    val wake = remember { Channel<Unit>(Channel.CONFLATED) }
    LaunchedEffect(location) {
        if (location == null) return@LaunchedEffect
        smooth.update(location.toDrawFix(), SystemClock.elapsedRealtime())
        wake.trySend(Unit)
    }
    LaunchedEffect(Unit) {
        // Only while the map is shown, and only while the car moves on it.
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                wake.receive()
                var last = 0L
                while (true) {
                    val frame = withFrameNanos { it }
                    if (frame - last < MapFrameNanos) continue
                    last = frame
                    val now = SystemClock.elapsedRealtime()
                    val p = smooth.at(now) ?: break
                    // A fix that changes nothing, as when standing still, moves nothing and draws no frame.
                    if (p != drawn) {
                        drawn = p
                        camera.follow(p, startPage)
                    }
                    if (!smooth.moving(now)) break
                }
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        GoogleMap(
            modifier = Modifier.matchParentSize(),
            cameraPositionState = camera,
            contentPadding = page?.padding?.toPaddingValues() ?: PaddingValues(),
            properties = MapProperties(
                // The car's own arrow below, at the camera's target: Google's dot had a position of its own.
                isMyLocationEnabled = false,
                isTrafficEnabled = online,
                mapType = look.layer.composeType,
            ),
            uiSettings = MapUiSettings(
                compassEnabled = false,
                indoorLevelPickerEnabled = false,
                mapToolbarEnabled = false,
                myLocationButtonEnabled = false,
                rotationGesturesEnabled = false,
                scrollGesturesEnabled = false,
                tiltGesturesEnabled = false,
                zoomControlsEnabled = false,
                zoomGesturesEnabled = false,
            ),
            mapColorScheme = ComposeMapColorScheme.DARK,
        )
        drawn?.let { p ->
            val fresh = markerFresh(smooth.ageMillis(now), smooth.accuracyMeters)
            // The camera's target is the middle of the map inside its padding, with or without tilt.
            Box(Modifier.matchParentSize().padding(page?.padding?.toPaddingValues() ?: PaddingValues())) {
                CarArrow(
                    // Heading up on the start page, so the arrow points up; north up in the widget.
                    heading = p.heading?.let { if (startPage) 0f else it },
                    tilt = if (startPage) StartTilt else 0f,
                    fresh = fresh,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        }
        // Keeps every touch from the map, so taps, long presses and page swipes reach the launcher.
        Box(Modifier.matchParentSize().pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } })
        val status = when (positionStatus(permitted, location?.accuracy, location?.let { now - it.elapsedRealtimeMillis() })) {
            PositionStatus.OFF -> stringResource(R.string.map_position_off)
            PositionStatus.SEARCHING -> stringResource(R.string.map_position_searching)
            PositionStatus.UNCERTAIN -> stringResource(R.string.map_position_uncertain)
            PositionStatus.GOOD -> null
        }
        val notes = listOfNotNull(status, if (online) null else stringResource(R.string.map_traffic_offline))
        MapNotes(notes, page)
        MapButtons(guidance = null, look, page = page)
    }
}

/**
 * What the map is missing, such as the position or the traffic. On the start page at the bottom between the
 * cards, above Google's logo, so no card hides them.
 */
@Composable
private fun BoxScope.MapNotes(notes: List<String>, page: MapPageGeometry?) {
    if (notes.isEmpty()) return
    val startPage = page != null
    val place = if (page != null) {
        Modifier.align(Alignment.BottomCenter)
            .padding(start = page.padding.start.dp, end = page.padding.end.dp, bottom = page.notesAboveBottom.dp)
    } else {
        Modifier.align(Alignment.BottomStart).padding(12.dp)
    }
    Column(
        place,
        horizontalAlignment = if (startPage) Alignment.CenterHorizontally else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        notes.forEach { MapNote(it) }
    }
}

private fun MapPadding.toPaddingValues() = PaddingValues(start = start.dp, top = top.dp, end = end.dp, bottom = bottom.dp)

/**
 * Round buttons at the bottom right, shown after a tap on the map ([MapButtonsState]), clear of Google's logo, its copyright line and its compass: the kind
 * of map, full screen and back, and while guiding, the voice on and off and the route on in Google Maps.
 * Big enough to hit while driving. The kinds of map open beside the layers button, one tap each.
 */
@Composable
private fun BoxScope.MapButtons(guidance: Guidance?, look: MapLook, guiding: Boolean = false, page: MapPageGeometry? = null) {
    val startPage = page != null
    val controls = LocalMapControls.current
    val scope = rememberCoroutineScope()
    var choosing by remember { mutableStateOf(false) }
    LaunchedEffect(choosing) {
        if (choosing) {
            delay(LayerChoiceMillis)
            choosing = false
        }
    }
    val buttons = controls?.buttons
    val shown = buttons?.shown == true
    LaunchedEffect(shown) { if (!shown) choosing = false }
    // Not while the kinds of map are open: they close by themselves, and the time starts again then.
    LaunchedEffect(buttons?.taps, shown, choosing) {
        if (shown && !choosing) {
            delay(MapButtonsMillis)
            buttons.hide()
        }
    }
    if (controls == null || !shown) return
    // A tap on a button keeps them shown for the full time again.
    val touched = { controls.buttons.show() }
    // On the start page they stand above the radio card, at its right edge: one above the other where they
    // fit, else in a row, never smaller than 48 dp.
    val count = listOf(guiding, guidance != null, !startPage, true).count { it }
    val placement = page?.let { mapButtonsPlacement(it.buttons, count) } ?: MapButtonsPlacement(Touch, 12f, inRow = false)
    val size = placement.size.dp
    val gap = placement.gap.dp
    val end = page?.let { (it.width - it.buttons.right).dp } ?: 12.dp
    val bottom = page?.let { (it.height - it.buttons.bottom).dp } ?: 40.dp
    val across = if (placement.inRow) size * count + gap * (count - 1) else size
    if (choosing) {
        Row(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(end = end + across + 12.dp, bottom = bottom)
                .then(mapControlLook(radius = GlassRadius))
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MapLayer.entries.forEach { option ->
                LayerChoice(option, chosen = option == look.layer, height = size) {
                    look.onLayer(option)
                    choosing = false
                    touched()
                }
            }
        }
    }
    val content: @Composable () -> Unit = {
        if (guiding) {
            MapButton(
                R.drawable.ic_open_in_new,
                stringResource(R.string.navigation_continue_in_maps),
                size = size,
                onClick = controls.onContinueInMaps,
            )
        }
        if (guidance != null) {
            val voice by guidance.voice.collectAsStateWithLifecycle(true)
            MapButton(
                if (voice) R.drawable.ic_volume_on else R.drawable.ic_volume_off,
                stringResource(if (voice) R.string.navigation_mute else R.string.navigation_unmute),
                highlighted = !voice,
                size = size,
            ) {
                touched()
                scope.launch { guidance.setVoice(!voice) }
            }
        }
        // The start page's map fills the screen already.
        if (!startPage) {
            MapButton(
                if (controls.fullscreen) R.drawable.ic_fullscreen_exit else R.drawable.ic_fullscreen,
                stringResource(if (controls.fullscreen) R.string.map_fullscreen_exit else R.string.map_fullscreen),
                size = size,
            ) {
                touched()
                controls.onToggleFullscreen()
            }
        }
        MapButton(R.drawable.ic_layers, stringResource(R.string.map_layers), highlighted = choosing, size = size) {
            touched()
            choosing = !choosing
        }
    }
    val place = Modifier.align(Alignment.BottomEnd).padding(end = end, bottom = bottom)
    if (placement.inRow) {
        Row(place, horizontalArrangement = Arrangement.spacedBy(gap)) { content() }
    } else {
        Column(place, verticalArrangement = Arrangement.spacedBy(gap)) { content() }
    }
}

/** One kind of map, 64 dp high like the round buttons; the one shown is in the accent colour. */
@Composable
private fun LayerChoice(layer: MapLayer, chosen: Boolean, height: Dp, onClick: () -> Unit) {
    Box(
        Modifier
            .size(width = 132.dp, height = height)
            .clip(MaterialTheme.shapes.small)
            .background(if (chosen) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.12f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            stringResource(layer.label),
            style = MaterialTheme.typography.titleMedium,
            color = if (chosen) MaterialTheme.colorScheme.onPrimary else Color.White,
            maxLines = 1,
        )
    }
}

/**
 * Round, on the cards' glass with its thin edge in Elegance, dark in the other themes, so it reads on both the
 * light and the dark map; [highlighted] is for a muted voice. The glass is painted: the buttons stand inside the
 * map the frosted glass is made from, so they cannot show it blurred.
 */
@Composable
private fun MapButton(
    @DrawableRes icon: Int,
    description: String,
    highlighted: Boolean = false,
    size: Dp = Touch.dp,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(size)
            .then(mapControlLook(radius = size / 2))
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(icon),
            contentDescription = description,
            modifier = Modifier.size(size * 0.53f),
            tint = if (highlighted) MaterialTheme.colorScheme.primary else Color.White,
        )
    }
}

/**
 * Google's navigation map while a route runs, with the launcher's own banner for the next turn and the
 * time of arrival (Google's banner stayed blank inside the widget on the emulator). Like the live map it
 * cannot be touched, except for its own round buttons.
 */
@Composable
private fun GuidanceMap(guidance: Guidance, state: GuidanceState, look: MapLook, page: MapPageGeometry?) {
    val startPage = page != null
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    val online = rememberOnline()
    val view = remember {
        NavigationView(context).apply {
            onCreate(null)
            // Dark, as the rest of the start page, whatever the time of day.
            if (startPage) setForceNightMode(ForceNightMode.FORCE_NIGHT)
            // The launcher has its own speed sign and warning; the rest would ask for taps while driving.
            setSpeedometerEnabled(false)
            setSpeedLimitIconEnabled(false)
            setReportIncidentButtonEnabled(false)
            setTrafficPromptsEnabled(false)
            setTrafficIncidentCardsEnabled(false)
            setRecenterButtonEnabled(false)
            setHeaderEnabled(false)
            setEtaCardEnabled(false)
        }
    }
    val next by guidance.nextTurn.collectAsStateWithLifecycle()
    LaunchedEffect(view, look.layer) {
        view.getMapAsync { map -> map.mapType = look.layer.googleType }
    }
    if (page != null) {
        LaunchedEffect(view, page.padding) {
            view.getMapAsync { map ->
                val p = page.padding
                fun px(dp: Float) = (dp * density).toInt()
                map.setPadding(px(p.start), px(p.top), px(p.end), px(p.bottom))
                // Heading up, as the live map; the compass would stand between the cards.
                map.uiSettings.isCompassEnabled = false
                // Guidance needs the position, but it may have been taken back since: then the SDK's own camera.
                if (hasLocationPermission(context)) {
                    try {
                        map.followMyLocation(GoogleMap.CameraPerspective.TILTED)
                    } catch (_: SecurityException) {
                        // Taken back just now; the map stays as the SDK has it.
                    }
                }
            }
        }
        // Traffic only while it is live, which the arrival card's LIVE TRAFFIC then says.
        LaunchedEffect(view, online) {
            view.getMapAsync { map -> map.isTrafficEnabled = online }
        }
    }
    DisposableEffect(lifecycle, view) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> view.onStart()
                Lifecycle.Event.ON_RESUME -> view.onResume()
                Lifecycle.Event.ON_PAUSE -> view.onPause()
                Lifecycle.Event.ON_STOP -> view.onStop()
                else -> Unit
            }
        }
        // Adding the observer brings the view up to the screen's current state.
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            val now = lifecycle.currentState
            if (now.isAtLeast(Lifecycle.State.RESUMED)) view.onPause()
            if (now.isAtLeast(Lifecycle.State.STARTED)) view.onStop()
            view.onDestroy()
        }
    }
    Box(Modifier.fillMaxSize()) {
        AndroidView(factory = { view }, modifier = Modifier.matchParentSize())
        // Keeps every touch from Google's map, so a tap reaches the widget around it and shows the buttons.
        Box(Modifier.matchParentSize().pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } })
        if (state is GuidanceState.Routing) {
            // On the map buttons' glass, as it stands over the map like them.
            Text(
                stringResource(R.string.navigation_routing, state.name),
                modifier = Modifier.align(Alignment.Center)
                    .then(mapControlLook(radius = GlassRadius))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
            )
        }
        // On the start page the next turn is in the top bar and the arrival in its own card.
        if (!startPage) {
            next?.let { turn ->
                TurnBanner(turn, Modifier.align(Alignment.TopStart).padding(12.dp).fillMaxWidth(0.62f))
                // Above Google's logo and copyright line, which must stay visible.
                Arrival(turn, Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 40.dp))
            }
        }
        // The route is ended on the Navigation screen, which the dock's Map button opens from the start page.
        MapButtons(guidance, look, guiding = state is GuidanceState.Guiding, page = page)
    }
}

/** The next turn: its arrow, how far, and Google's instruction, big enough to take in at a glance. */
@Composable
private fun TurnBanner(turn: NextTurn, modifier: Modifier) {
    Row(
        modifier
            .background(Color.Black.copy(alpha = 0.85f), MaterialTheme.shapes.medium)
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        turn.arrow?.let {
            Image(it.asImageBitmap(), contentDescription = null, modifier = Modifier.size(64.dp))
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            turn.metersToTurn?.let {
                Text(
                    formatDistance(it),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                )
            }
            turn.instruction?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** When the car will arrive, and how far it is. */
@Composable
private fun Arrival(turn: NextTurn, modifier: Modifier) {
    val arrival = arrivalText(turn) ?: return
    val text = arrival.distance?.let { stringResource(R.string.navigation_arrival_distance, arrival.time, it) }
        ?: stringResource(R.string.navigation_arrival, arrival.time)
    MapNote(text, modifier)
}

@Composable
private fun MapNote(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.75f), MaterialTheme.shapes.small)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        style = MaterialTheme.typography.titleMedium,
        color = Color.White,
    )
}

/**
 * Whether a network that reaches the internet is available. Traffic is shown only then, since Google's
 * safety requirements forbid showing stale traffic as if it were live.
 */
@Composable
internal fun rememberOnline(): Boolean {
    val context = LocalContext.current
    // The app's one watch on the network, listened to only while something shows it.
    val network = remember { (context.applicationContext as? LauncherApplication)?.network } ?: return false
    return network.state.collectAsStateWithLifecycle().value.online
}

internal fun Location.elapsedRealtimeMillis() = elapsedRealtimeNanos / 1_000_000

@Composable
private fun MapMessage(text: String) {
    Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
        Text(
            text,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** The map's own controls: the cards' painted glass, its dark ring and thin edge in Elegance; dark in the other themes. */
@Composable
private fun mapControlLook(radius: Dp): Modifier {
    val accent = MaterialTheme.colorScheme.primary
    return if (LocalSkin.current.topBar != null) {
        val light = remember(accent) { GlassLight(accent) }
        Modifier.glass(light, radius = radius)
    } else {
        Modifier.background(Color.Black.copy(alpha = 0.8f), RoundedCornerShape(radius))
    }
}

