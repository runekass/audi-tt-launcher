package no.kasseth.ttlauncher.feature.speed

import android.content.Context
import android.location.Location
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.SystemClock
import androidx.annotation.StringRes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.core.data.SettingsRepository
import no.kasseth.ttlauncher.core.model.GlobalSettings
import no.kasseth.ttlauncher.feature.alerts.Alert
import no.kasseth.ttlauncher.feature.alerts.AlertCentre
import no.kasseth.ttlauncher.feature.alerts.AlertType
import no.kasseth.ttlauncher.feature.maps.PositionStatus
import no.kasseth.ttlauncher.feature.maps.elapsedRealtimeMillis
import no.kasseth.ttlauncher.feature.maps.hasLocationPermission
import no.kasseth.ttlauncher.feature.maps.positionStatus
import no.kasseth.ttlauncher.feature.road.Certainty
import no.kasseth.ttlauncher.feature.road.LimitIndex
import no.kasseth.ttlauncher.feature.road.LimitTiles
import no.kasseth.ttlauncher.feature.road.RoadPosition
import no.kasseth.ttlauncher.feature.road.limitOnRoad
import no.kasseth.ttlauncher.feature.road.limitTiles
import no.kasseth.ttlauncher.feature.road.RoadState
import no.kasseth.ttlauncher.feature.road.RoadTracker
import no.kasseth.ttlauncher.feature.road.speedMps
import no.kasseth.ttlauncher.feature.traffic.TemporaryLimit

/** Below this speed the GPS bearing is noise, so it is not used to pick the road. */
private const val BearingFromSpeed = 3f
private const val BearingAccuracyDegrees = 30f

/** While the car stays this close to where its heading was last trusted, as at a red light, that heading is kept. */
private const val KeepBearingMeters = 25f

/** A chime that cannot start within this long, as behind a long spoken alert, is dropped: it would come too late. */
private const val OverLimitChimeMillis = 3_000L

/**
 * The limit on the sign. [live] is false for the last known limit, kept while the current one cannot be
 * known; [reason] says why.
 */
data class SignState(val kmh: Int, val live: Boolean, @StringRes val reason: Int? = null)

/**
 * What the speed sign shows. [note] is shown under the sign when there is no limit; [variable] beside a live
 * one. [temporary] is true where a road message gives a temporary limit: then NVDB's limit is not used.
 */
data class SpeedSignState(
    val sign: SignState? = null,
    val sync: SyncStatus = SyncStatus.NO_SIGNAL,
    @StringRes val note: Int? = null,
    val variable: VariableNote? = null,
    val speed: Int? = null,
    val over: Boolean = false,
    val soundOn: Boolean = true,
    val temporary: Boolean = false,
)

/**
 * The speed limit of the car's road and the over-limit warning, for as long as the app runs, so the chime
 * also comes while Google Maps is in front. Guidance only: the signs by the road always win. When the limit
 * cannot be known for the moment, the last known one stays with a note saying why; only a confirmed limit
 * turns the sign red and chimes. In a tunnel, where the position is only estimated, there is no warning.
 */
class SpeedSignModel(
    context: Context,
    private val road: RoadTracker,
    private val settingsRepository: SettingsRepository,
    private val alerts: AlertCentre,
    private val temporaryLimit: () -> TemporaryLimit? = { null },
) {
    private val app = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val repository = SpeedLimitRepository.get(app)

    private val _state = MutableStateFlow(SpeedSignState())
    val state: StateFlow<SpeedSignState> = _state.asStateFlow()

    private var settings = GlobalSettings()
    private var online = false
    private var limits: Limits = Limits.Loading
    private var tiles: LimitTiles? = null
    private var tileJob: Job? = null
    private var lastBearing: Location? = null
    private var held: Int? = null
    private var roadLimit: Int? = null
    private val overLimit = OverLimitTracker()
    private var judged: Triple<Location?, Int?, Int>? = null
    private var over = false
    private var started = false

    /** Safe to call again. */
    fun start() {
        if (started) return
        started = true
        watchNetwork()
        scope.launch { settingsRepository.settings.collect { settings = it; update(newLocation = false) } }
        scope.launch { road.location.collect { update(newLocation = true) } }
        scope.launch { road.state.collect { update(newLocation = false) } }
        scope.launch {
            while (isActive) {
                delay(1_000)
                update(newLocation = false)
            }
        }
    }

    suspend fun setSound(on: Boolean) = settingsRepository.setSpeedWarningSound(on)

    /**
     * NVDB's limit where [position] lies on the road, from the limits loaded for the sign, as for an estimated
     * position in a tunnel. Null when they are not loaded or say nothing sure there.
     */
    fun limitOnRoad(position: RoadPosition): Int? =
        (limits as? Limits.Ready)?.let { limitOnRoad(position, it.stretches, previous = roadLimit) }

    private var limitIndex: Pair<Limits.Ready, LimitIndex>? = null

    /** The loaded limits by where they lie on the road, for the limit ahead; null until loaded. */
    fun roadLimits(): LimitIndex? {
        val ready = limits as? Limits.Ready ?: return null
        limitIndex?.takeIf { it.first === ready }?.let { return it.second }
        return LimitIndex(ready.stretches).also { limitIndex = ready to it }
    }

    /** The speed over which the speed warning counts the car as over [limitKmh], with its margin. */
    fun warningSpeedFor(limitKmh: Int): Int = warningSpeed(limitKmh, settings.speedMarginFor(limitKmh))

    private fun update(newLocation: Boolean) {
        val permitted = hasLocationPermission(app)
        val location = road.location.value?.takeIf { permitted }
        val now = SystemClock.elapsedRealtime()
        val position = (road.state.value as? RoadState.OnRoad)?.position
        location?.let { loadTiles(limitTiles(position, it.latitude, it.longitude)) }
        val estimated = position?.certainty == Certainty.ESTIMATED
        val status = positionStatus(permitted, location?.accuracy, location?.let { now - it.elapsedRealtimeMillis() })
        val ready = limits as? Limits.Ready
        val match = if (location == null || ready == null || estimated) null
        else matchLimit(fixOf(location, newLocation), ready.stretches, previous = roadLimit)
        val temporary = temporaryLimit()
        val (nvdbKmh, nvdbNote) = when {
            estimated -> null to R.string.speed_tunnel
            status == PositionStatus.OFF -> null to R.string.map_position_off
            status == PositionStatus.SEARCHING -> null to R.string.map_position_searching
            status == PositionStatus.UNCERTAIN -> null to R.string.map_position_uncertain
            else -> when (limits) {
                Limits.Loading -> null to R.string.speed_loading
                Limits.Offline -> null to if (online) R.string.speed_unavailable else R.string.speed_offline
                is Limits.Ready -> when (match) {
                    is Match.Limit -> match.kmh to null
                    Match.Unsure -> null to R.string.speed_unsure
                    Match.NoRoad, null -> null to R.string.speed_no_road
                }
            }
        }
        // Where a road message gives a temporary limit, NVDB's is not live and nothing is kept from before it.
        val kmh = if (temporary != null) null else nvdbKmh
        val note = if (temporary != null) null else nvdbNote
        if (temporary != null) {
            held = null
        } else if (kmh != null) {
            held = kmh
            roadLimit = (match as? Match.Limit)?.roadKmh
        } else if (status == PositionStatus.OFF) {
            held = null
            roadLimit = null
        }
        val speed = location?.takeIf { status == PositionStatus.GOOD && !estimated }?.speedMps()?.times(3.6f)
        val margin = kmh?.let { settings.speedMarginFor(it) } ?: 0
        // Judged once a position, and again whenever the limit or the margin changes.
        val key = Triple(location, kmh, margin)
        if (key != judged) {
            judged = key
            val time = SystemClock.elapsedRealtime()
            val judgement = overLimit.update(time, speed, kmh, margin, settings.speedWarningDelaySeconds * 1_000L)
            over = judgement.over
            if (judgement.chime && settings.speedWarningSound) {
                alerts.post(Alert(key = "over-limit-$time", type = AlertType.OVER_LIMIT, expiresAt = time + OverLimitChimeMillis))
            }
        }
        val choice = chooseSign(kmh, held, note, temporary)
        val sign = choice.sign
        _state.value = SpeedSignState(
            sign = sign,
            temporary = temporary != null,
            sync = syncStatus(live = kmh != null, position = status, unreachable = limits is Limits.Offline),
            note = choice.note,
            variable = (match as? Match.Limit)?.variable?.takeIf { sign?.live == true },
            speed = speed?.let { kotlin.math.round(it).toInt() },
            over = over && kmh != null,
            soundOn = settings.speedWarningSound,
        )
    }

    private fun loadTiles(wanted: LimitTiles) {
        if (tiles?.covers(wanted) == true) return
        tiles = wanted
        tileJob?.cancel()
        tileJob = scope.launch {
            val (center, around) = wanted
            while (isActive) {
                // Parsing a tile is heavy, so it is kept off the main thread.
                val loaded = withContext(Dispatchers.Default) { repository.load(center, around) }
                // The previous tile's limits stay shown while the next one loads, as they cover the road near its edge.
                if (loaded is Limits.Ready || limits !is Limits.Ready) limits = loaded
                update(newLocation = false)
                if (loaded is Limits.Ready && around.all { repository.has(it) }) break
                delay(RetryAfterMillis)
            }
        }
    }

    /**
     * The car's heading, only when the GPS trusts it. A heading taken while moving is kept while the car
     * stands still near the same spot, so a road whose two directions differ stays known at a red light.
     */
    private fun fixOf(location: Location, remember: Boolean): Fix {
        val trusted = location.hasBearing() && location.hasSpeed() && location.speed >= BearingFromSpeed &&
            (!location.hasBearingAccuracy() || location.bearingAccuracyDegrees <= BearingAccuracyDegrees)
        if (trusted && remember) lastBearing = location
        val bearing = when {
            trusted -> location.bearing
            else -> lastBearing?.takeIf { it.distanceTo(location) <= KeepBearingMeters }?.bearing
        }
        if (bearing == null && remember) lastBearing = null
        return Fix(location.latitude, location.longitude, location.accuracy, bearing)
    }

    private fun watchNetwork() {
        val manager = app.getSystemService(ConnectivityManager::class.java) ?: return
        online = manager.getNetworkCapabilities(manager.activeNetwork)?.reachesInternet() == true
        try {
            manager.registerDefaultNetworkCallback(
                object : ConnectivityManager.NetworkCallback() {
                    override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                        scope.launch {
                            val was = online
                            online = capabilities.reachesInternet()
                            // Back online: the limits are tried again at once rather than after the retry wait.
                            if (online && !was) tiles = null
                            update(newLocation = false)
                        }
                    }

                    override fun onLost(network: Network) {
                        scope.launch {
                            online = false
                            update(newLocation = false)
                        }
                    }
                },
            )
        } catch (_: Exception) {
            // Without the callback the limits are still retried every 30 s.
        }
    }
}

private fun NetworkCapabilities.reachesInternet() =
    hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
