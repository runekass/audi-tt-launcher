package no.kasseth.ttlauncher.feature.road

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationListenerCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.location.LocationRequestCompat
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import no.kasseth.ttlauncher.feature.maps.UNCERTAIN_METERS
import no.kasseth.ttlauncher.feature.maps.hasLocationPermission
import no.kasseth.ttlauncher.feature.radio.fetchText
import no.kasseth.ttlauncher.feature.speed.NvdbClient
import no.kasseth.ttlauncher.feature.speed.RetryAfterMillis
import no.kasseth.ttlauncher.feature.speed.Tile

/** Without a usable GPS position for this long, the position is estimated along the road. */
const val EstimateAfterMillis = 3_000L

/** Below this speed the GPS bearing is noise, so it is not used to pick the road. */
private const val BearingFromSpeed = 3f
private const val BearingAccuracyDegrees = 30f

/** While the car stays this close to where its heading was last trusted, as at a red light, that heading is kept. */
private const val KeepBearingMeters = 25f

sealed interface RoadState {
    /** Not started, or no permission to use the position. */
    data object Off : RoadState

    /** Started, waiting for a position. */
    data object Searching : RoadState

    /** The road network around the car cannot be had yet. */
    data object Loading : RoadState

    /** No road a car can drive near the position. */
    data object NoRoad : RoadState

    data class OnRoad(val position: RoadPosition) : RoadState
}

/**
 * The car's position and road, for the whole app, for as long as it runs: the speed sign and the road
 * alerts use it, also while another app is in front (kept alive by [RoadService]). It gets the position
 * once for everyone. Positions are never logged; they go to the trip recorder only when it is turned on.
 */
class RoadTracker(
    private val context: Context,
    private val trips: TripRecorder,
    private val tripSettings: TripSettings,
    private val clock: () -> Long = SystemClock::elapsedRealtime,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val repository = RoadNetworkRepository(
        dir = File(context.applicationContext.cacheDir, "nvdb-roads"),
        fetch = { url -> fetchText(url, timeoutMs = 15_000, headers = mapOf("X-Client" to NvdbClient)) },
    )
    private val objectRepository = RoadObjectRepository(
        dir = File(context.applicationContext.cacheDir, "nvdb-objects"),
        fetch = { url -> fetchText(url, timeoutMs = 15_000, headers = mapOf("X-Client" to NvdbClient)) },
    )
    private val manager = context.getSystemService(LocationManager::class.java)
    private val listener = LocationListenerCompat(::onLocation)

    private val _location = MutableStateFlow<Location?>(null)

    /** The newest position, from whichever provider has the best. */
    val location: StateFlow<Location?> = _location.asStateFlow()

    /** The car's speed at [location], in m/s; null when the GPS does not know it well enough ([SpeedReadings]). */
    var speedMps: Float? = null
        private set

    private val _state = MutableStateFlow<RoadState>(RoadState.Off)
    val state: StateFlow<RoadState> = _state.asStateFlow()

    /** The road network around the car, for the road ahead. */
    var graph: RoadGraph = RoadGraph(emptyList())
        private set

    /** The road objects in the same tiles, for the road alerts. */
    var objects: RoadObjectIndex = RoadObjectIndex(emptyList())
        private set

    private val matcher = RoadMatcher()
    private val filter = FixFilter()
    private val speeds = SpeedReadings()
    private var tiles: Set<Tile> = emptySet()
    private var tileJob: Job? = null
    private var lastBearing: Location? = null
    private var lastGoodFix = 0L
    private var recording = false
    private var running: Job? = null

    /** Starts getting the position, if allowed. Safe to call again. */
    @SuppressLint("MissingPermission") // Checked through hasLocationPermission.
    fun start() {
        if (running != null) return
        if (!hasLocationPermission(context)) {
            _state.value = RoadState.Off
            return
        }
        val providers = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
        }.filter { LocationManagerCompat.hasProvider(manager, it) }
        try {
            providers.mapNotNull { manager.getLastKnownLocation(it) }.maxByOrNull { it.elapsedRealtimeNanos }?.let(::onLocation)
            // Every second even when standing still, so a car waiting at a light is not taken as lost, and
            // from the GPS: the default, balanced quality may give positions too coarse to tell roads apart.
            val request = LocationRequestCompat.Builder(1_000)
                .setMinUpdateDistanceMeters(0f)
                .setQuality(LocationRequestCompat.QUALITY_HIGH_ACCURACY)
                .build()
            providers.forEach {
                LocationManagerCompat.requestLocationUpdates(manager, it, request, ContextCompat.getMainExecutor(context), listener)
            }
        } catch (_: SecurityException) {
            _state.value = RoadState.Off
            return
        }
        if (_state.value == RoadState.Off) _state.value = RoadState.Searching
        running = scope.launch {
            launch { tripSettings.record.collectLatest { on -> setRecording(on) } }
            while (isActive) {
                delay(1_000)
                tick()
            }
        }
    }

    fun stop() {
        running?.cancel()
        running = null
        tileJob?.cancel()
        tileJob = null
        tiles = emptySet()
        try {
            LocationManagerCompat.removeUpdates(manager, listener)
        } catch (_: SecurityException) {
            // Permission taken back: there are no updates left to remove.
        }
        matcher.reset()
        filter.reset()
        speeds.reset()
        speedMps = null
        setRecording(false)
        _state.value = RoadState.Off
    }

    private fun setRecording(on: Boolean) {
        if (recording && !on) trips.finish()
        recording = on
    }

    private fun onLocation(location: Location) {
        val report = FixReport(location.elapsedRealtimeNanos, location.accuracy, location.fromSatellites())
        val estimating = matcher.position?.certainty == Certainty.ESTIMATED
        if (!filter.takes(report, estimating, UNCERTAIN_METERS)) return
        // Before the position is given out, so whoever reads both gets the two that belong together.
        speedMps = speeds.update(
            timeMillis = location.elapsedRealtimeNanos / 1_000_000,
            speedMps = location.speed.takeIf { location.hasSpeed() },
            accuracyMps = location.speedAccuracyMetersPerSecond.takeIf { location.hasSpeedAccuracy() },
        )
        _location.value = location
        if (recording) trips.record(location)
        val good = location.accuracy <= UNCERTAIN_METERS
        // In a tunnel the estimate asks for the tiles; a poor position must not pull them back to where it is.
        if (!good && matcher.position != null) return
        val fix = fixOf(location)
        needTiles(roadTiles(fix.lat, fix.lon, fix.bearing?.toDouble()))
        if (!good) return
        lastGoodFix = fix.timeMillis
        match(fix)
    }

    /** Tiles already asked for are kept while they cover what is needed, so a load is not started over at a tile's edge. */
    private fun needTiles(wanted: Set<Tile>) {
        if (!tiles.containsAll(wanted)) loadTiles(wanted)
    }

    private fun match(fix: RoadFix) {
        if (graph.links.isEmpty()) {
            _state.value = RoadState.Loading
            return
        }
        _state.value = matcher.update(fix, graph)?.let(RoadState::OnRoad) ?: RoadState.NoRoad
    }

    /** Without a usable position for a while, as in a tunnel, the car is moved along its road. */
    private fun tick() {
        val now = clock()
        if (matcher.position == null || now - lastGoodFix < EstimateAfterMillis) return
        val estimated = matcher.estimate(now, graph)
        // A long tunnel leaves the tiles loaded at its mouth, so the next ones are fetched along the way.
        estimated?.let { needTiles(roadTiles(it.point.lat, it.point.lon, it.heading)) }
        _state.value = estimated?.let(RoadState::OnRoad)
            ?: if (_location.value == null) RoadState.Searching else RoadState.NoRoad
    }

    private fun loadTiles(wanted: Set<Tile>) {
        tiles = wanted
        tileJob?.cancel()
        tileJob = scope.launch {
            while (isActive) {
                // Reading and parsing a tile is heavy, so it is kept off the main thread.
                val loaded = withContext(Dispatchers.Default) {
                    val found = repository.load(wanted)
                    found to RoadGraph(found.values.filterNotNull().flatten())
                }
                // The previous tiles stay while the next ones load, as they cover the road near the edge.
                if (loaded.second.links.isNotEmpty() || graph.links.isEmpty()) graph = loaded.second
                // The objects come after the roads, so the speed sign does not wait for them. The sign plates are
                // placed on the road network here: those for a side road are moved to it.
                val roads = graph
                val found = withContext(Dispatchers.Default) {
                    val all = objectRepository.load(wanted)
                    all to RoadObjectIndex(resolvePriorityObjects(all.values.filterNotNull().flatten(), roads))
                }
                val allObjects = found.first.values.all { it != null }
                if (allObjects || !found.second.isEmpty || objects.isEmpty) objects = found.second
                if (loaded.first.values.all { it != null } && allObjects) break
                delay(RetryAfterMillis)
            }
        }
    }

    /** The heading only when the GPS trusts it, kept while the car stands near where it was last trusted. */
    private fun fixOf(location: Location): RoadFix {
        val trusted = location.hasBearing() && location.hasSpeed() && location.speed >= BearingFromSpeed &&
            (!location.hasBearingAccuracy() || location.bearingAccuracyDegrees <= BearingAccuracyDegrees)
        if (trusted) lastBearing = location
        val bearing = when {
            trusted -> location.bearing
            else -> lastBearing?.takeIf { it.distanceTo(location) <= KeepBearingMeters }?.bearing
        }
        if (bearing == null) lastBearing = null
        return RoadFix(
            lat = location.latitude,
            lon = location.longitude,
            accuracyMeters = location.accuracy,
            bearing = bearing,
            speedMps = speedMps,
            timeMillis = location.elapsedRealtimeNanos / 1_000_000,
        )
    }
}

/**
 * Whether the position comes from the satellites. The fused provider does not say which it used; one
 * without a speed is taken as a network position, as those have none.
 */
private fun Location.fromSatellites() = when (provider) {
    LocationManager.GPS_PROVIDER -> true
    LocationManager.FUSED_PROVIDER -> hasSpeed()
    else -> false
}
