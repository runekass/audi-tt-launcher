package no.kasseth.ttlauncher.feature.maps

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.ConnectivityManager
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.location.LocationListenerCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.location.LocationRequestCompat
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
import com.google.android.libraries.navigation.NavigationView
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import no.kasseth.ttlauncher.R

/** Above this, or when older than [STALE_AFTER_MILLIS], the position is shown as uncertain. */
const val UNCERTAIN_METERS = 50f
const val STALE_AFTER_MILLIS = 10_000L
private const val FollowZoom = 15f

/**
 * The map's own buttons on the home screen: [fullscreen] is whether it fills the screen above the dock;
 * [onContinueInMaps] hands the running route to the Google Maps app. Null in the editor, where the map
 * has no buttons.
 */
class MapControls(
    val fullscreen: Boolean,
    val onToggleFullscreen: () -> Unit,
    val onContinueInMaps: () -> Unit,
)

val LocalMapControls = compositionLocalOf<MapControls?> { null }

private val MapButtonSize = 64.dp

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
 * may be wrong. Taps go to the widget around it, which opens Google Maps.
 */
@Composable
fun MapWidget() {
    val context = LocalContext.current
    val preview = LocalInspectionMode.current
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
            if (guidance != null && state != GuidanceState.Idle) GuidanceMap(guidance, state, look) else LiveMap(look)
        }
        MapAvailability.NO_PLAY_SERVICES -> MapMessage(stringResource(R.string.map_no_play_services))
        MapAvailability.NO_KEY -> MapMessage(stringResource(R.string.map_no_key))
        null -> MapMessage(stringResource(R.string.widget_map))
    }
}

/** The kind of map shown, and how to change it. */
private class MapLook(val layer: MapLayer, val onLayer: (MapLayer) -> Unit)

@Composable
private fun LiveMap(look: MapLook) {
    val context = LocalContext.current
    val permitted = remember { hasLocationPermission(context) }
    val location = if (permitted) rememberLocation() else null
    val online = rememberOnline()
    val now by produceState(SystemClock.elapsedRealtime()) {
        while (true) {
            delay(1_000)
            value = SystemClock.elapsedRealtime()
        }
    }
    val camera = rememberCameraPositionState { position = Overview }
    LaunchedEffect(location?.latitude, location?.longitude) {
        if (location == null) return@LaunchedEffect
        val here = LatLng(location.latitude, location.longitude)
        if (camera.position.zoom < FollowZoom - 1) {
            // The first fix: straight to the car, not a long flight from the overview. A move asked for
            // before the map is ready is kept and made once it is, even offline.
            camera.move(CameraUpdateFactory.newLatLngZoom(here, FollowZoom))
            return@LaunchedEffect
        }
        val update = CameraUpdateFactory.newLatLngZoom(here, camera.position.zoom)
        try {
            camera.animate(update, 800)
        } catch (e: CancellationException) {
            // The map stops an animation of its own accord too, such as while it is still starting; that
            // used to leave it on all of Norway until the car moved. A new position cancels this effect
            // itself, and then the next one takes over.
            if (!isActive) throw e
            camera.move(update)
        }
    }

    Box(Modifier.fillMaxSize()) {
        GoogleMap(
            modifier = Modifier.matchParentSize(),
            cameraPositionState = camera,
            properties = MapProperties(
                isMyLocationEnabled = permitted,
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
        // Keeps every touch from the map, so taps, long presses and page swipes reach the launcher.
        Box(Modifier.matchParentSize().pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } })
        val status = when (positionStatus(permitted, location?.accuracy, location?.let { now - it.elapsedRealtimeMillis() })) {
            PositionStatus.OFF -> stringResource(R.string.map_position_off)
            PositionStatus.SEARCHING -> stringResource(R.string.map_position_searching)
            PositionStatus.UNCERTAIN -> stringResource(R.string.map_position_uncertain)
            PositionStatus.GOOD -> null
        }
        val notes = listOfNotNull(status, if (online) null else stringResource(R.string.map_traffic_offline))
        if (notes.isNotEmpty()) {
            Column(
                Modifier.align(Alignment.BottomStart).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                notes.forEach { MapNote(it) }
            }
        }
        MapButtons(guidance = null, look)
    }
}

/**
 * Round buttons at the bottom right, clear of Google's logo, its copyright line and its compass: the kind
 * of map, full screen and back, and while guiding, the voice on and off and the route on in Google Maps.
 * Big enough to hit while driving. The kinds of map open beside the layers button, one tap each.
 */
@Composable
private fun BoxScope.MapButtons(guidance: Guidance?, look: MapLook, guiding: Boolean = false) {
    val controls = LocalMapControls.current
    val scope = rememberCoroutineScope()
    var choosing by remember { mutableStateOf(false) }
    LaunchedEffect(choosing) {
        if (choosing) {
            delay(LayerChoiceMillis)
            choosing = false
        }
    }
    if (choosing && controls != null) {
        Row(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp + MapButtonSize + 12.dp, bottom = 40.dp)
                .background(Color.Black.copy(alpha = 0.85f), MaterialTheme.shapes.medium)
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MapLayer.entries.forEach { option ->
                LayerChoice(option, chosen = option == look.layer) {
                    look.onLayer(option)
                    choosing = false
                }
            }
        }
    }
    Column(
        Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (guiding && controls != null) {
            MapButton(
                R.drawable.ic_open_in_new,
                stringResource(R.string.navigation_continue_in_maps),
                onClick = controls.onContinueInMaps,
            )
        }
        if (guidance != null) {
            val voice by guidance.voice.collectAsStateWithLifecycle(true)
            MapButton(
                if (voice) R.drawable.ic_volume_on else R.drawable.ic_volume_off,
                stringResource(if (voice) R.string.navigation_mute else R.string.navigation_unmute),
                highlighted = !voice,
            ) { scope.launch { guidance.setVoice(!voice) } }
        }
        if (controls != null) {
            MapButton(
                if (controls.fullscreen) R.drawable.ic_fullscreen_exit else R.drawable.ic_fullscreen,
                stringResource(if (controls.fullscreen) R.string.map_fullscreen_exit else R.string.map_fullscreen),
                onClick = controls.onToggleFullscreen,
            )
            MapButton(R.drawable.ic_layers, stringResource(R.string.map_layers), highlighted = choosing) {
                choosing = !choosing
            }
        }
    }
}

/** One kind of map, 64 dp high like the round buttons; the one shown is in the accent colour. */
@Composable
private fun LayerChoice(layer: MapLayer, chosen: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(width = 132.dp, height = MapButtonSize)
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

/** Dark and round, so it reads on both the light and the dark map; [highlighted] is for a muted voice. */
@Composable
private fun MapButton(@DrawableRes icon: Int, description: String, highlighted: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier
            .size(MapButtonSize)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.75f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(icon),
            contentDescription = description,
            modifier = Modifier.size(34.dp),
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
private fun GuidanceMap(guidance: Guidance, state: GuidanceState, look: MapLook) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val view = remember {
        NavigationView(context).apply {
            onCreate(null)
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
        // Takes every touch, so a tap does not also open Google Maps while the launcher is guiding.
        Box(
            Modifier.matchParentSize().pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent().changes.forEach { it.consume() }
                }
            },
        )
        if (state is GuidanceState.Routing) {
            MapNote(stringResource(R.string.navigation_routing, state.name), Modifier.align(Alignment.Center))
        }
        next?.let { turn ->
            TurnBanner(turn, Modifier.align(Alignment.TopStart).padding(12.dp).fillMaxWidth(0.62f))
            // Above Google's logo and copyright line, which must stay visible.
            Arrival(turn, Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 40.dp))
        }
        // The route is ended from the dock's Navigation button, which reads End route meanwhile.
        MapButtons(guidance, look, guiding = state is GuidanceState.Guiding)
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
    val seconds = turn.secondsLeft ?: return
    val at = formatTime(ZonedDateTime.now().plusSeconds(seconds.toLong()))
    val text = turn.metersLeft?.let { stringResource(R.string.navigation_arrival_distance, at, formatDistance(it)) }
        ?: stringResource(R.string.navigation_arrival, at)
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
    val manager = remember { context.getSystemService(ConnectivityManager::class.java) }
    var online by remember { mutableStateOf(isOnline(manager)) }
    DisposableEffect(manager) {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                online = capabilities.reachesInternet()
            }

            override fun onLost(network: Network) {
                online = false
            }
        }
        manager.registerDefaultNetworkCallback(callback)
        onDispose { manager.unregisterNetworkCallback(callback) }
    }
    return online
}

private fun isOnline(manager: ConnectivityManager) =
    manager.getNetworkCapabilities(manager.activeNetwork)?.reachesInternet() == true

private fun NetworkCapabilities.reachesInternet() =
    hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)

internal fun Location.elapsedRealtimeMillis() = elapsedRealtimeNanos / 1_000_000

/** The newest position while shown. Needs the location permission. */
@SuppressLint("MissingPermission") // Lint cannot see the check through hasLocationPermission.
@Composable
internal fun rememberLocation(): Location? {
    val context = LocalContext.current
    var location by remember { mutableStateOf<Location?>(null) }
    DisposableEffect(context) {
        val manager = context.getSystemService(LocationManager::class.java)
        val listener = LocationListenerCompat { location = it }
        val providers = listOf(LocationManager.FUSED_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .filter { LocationManagerCompat.hasProvider(manager, it) }
        // Checked again here, because the permission can be taken back at any time.
        if (!hasLocationPermission(context)) return@DisposableEffect onDispose {}
        try {
            location = providers.mapNotNull { manager.getLastKnownLocation(it) }.maxByOrNull { it.elapsedRealtimeNanos }
            // Every second even when standing still, so a car waiting at a light is not shown as uncertain.
            val request = LocationRequestCompat.Builder(1_000).setMinUpdateDistanceMeters(0f).build()
            providers.forEach {
                LocationManagerCompat.requestLocationUpdates(manager, it, request, ContextCompat.getMainExecutor(context), listener)
            }
        } catch (_: SecurityException) {
            // Permission taken back in the meantime: the map stays, without a position.
        }
        onDispose { LocationManagerCompat.removeUpdates(manager, listener) }
    }
    return location
}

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
