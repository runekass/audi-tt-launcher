package no.kasseth.ttlauncher.feature.maps

import android.app.Activity
import android.app.Application
import android.location.Address
import android.location.Geocoder
import android.os.Build
import android.os.SystemClock
import android.util.Log
import com.google.android.gms.maps.model.LatLng
import com.google.android.libraries.navigation.AudioGuidanceSettings
import com.google.android.libraries.navigation.NavigationApi
import com.google.android.libraries.navigation.NavigationUpdatesOptions
import com.google.android.libraries.navigation.Navigator
import com.google.android.libraries.navigation.Waypoint
import java.io.IOException
import no.kasseth.ttlauncher.feature.speed.GeoPoint
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** Search results asked of Android's address lookup at a time. */
private const val MaxResults = 6

sealed interface GuidanceState {
    data object Idle : GuidanceState

    /** Waiting for Google's route to [name]. */
    data class Routing(val name: String) : GuidanceState

    data class Guiding(val name: String) : GuidanceState
}

/**
 * Google's route while guidance runs: [points] from the car's road-snapped position to the destination,
 * new each time Google changes it ([version] grows). [session] grows with each route started, so the first
 * route of a session can be told apart. [secondsLeft] and [metersLeft] are Google's when the route came.
 * Kept in memory only, never saved or logged.
 */
data class GuidanceRoute(
    val session: Int,
    val version: Int,
    val points: List<GeoPoint>,
    val secondsLeft: Int?,
    val metersLeft: Int?,
)

/** Why a route was not started in the launcher. */
enum class GuidanceProblem {
    /** Google's terms for navigation have not been accepted, on the Navigation screen. */
    TERMS,

    /** The month's free routes are used up. */
    BUDGET,

    /** The address could not be turned into a place on the map. */
    NOT_FOUND,

    /** Google found no route, or could not be reached. */
    NO_ROUTE,

    /** The Navigation SDK could not start, such as when the key is not allowed. */
    UNAVAILABLE,

    /** The route was ended while Google was still finding it. */
    CANCELLED,

    /** A place found through Google cannot be found right now: no network, and no position it may still use. */
    UNREACHABLE,
}

/** Where a route is asked to go: a Google place by its ID, or a position. */
sealed interface RouteTarget {
    data class ById(val placeId: String) : RouteTarget

    data class At(val lat: Double, val lon: Double) : RouteTarget
}

private const val Tag = "Guidance"

/**
 * Turn-by-turn guidance in the launcher's map widget, with Google's Navigation SDK. One route at a time;
 * every route asked for is counted against the month's free ones first. Addresses and positions are
 * never logged.
 *
 * [simulate] drives the car along the route by itself, for debug builds on the emulator only.
 */
class Guidance(
    private val app: Application,
    private val settings: NavigationSettings,
    private val simulate: Boolean = false,
    private val places: () -> GooglePlaces? = { null },
) {
    private val current = MutableStateFlow<GuidanceState>(GuidanceState.Idle)
    val state: StateFlow<GuidanceState> = current.asStateFlow()

    private val turn = MutableStateFlow<NextTurn?>(null)

    /** The next turn while guiding, from [NavUpdatesService]; null until the first update. */
    val nextTurn: StateFlow<NextTurn?> = turn.asStateFlow()

    fun onNavInfo(next: NextTurn) {
        if (current.value is GuidanceState.Guiding) turn.value = next
    }

    private var navigator: Navigator? = null

    private val currentRoute = MutableStateFlow<GuidanceRoute?>(null)

    /** The route while guiding; null when no route runs. */
    val route: StateFlow<GuidanceRoute?> = currentRoute.asStateFlow()

    private val offRoute = MutableStateFlow<Long?>(null)

    /** When Google last asked for a new route because the car left it, in elapsed-realtime time. */
    val offRouteAt: StateFlow<Long?> = offRoute.asStateFlow()

    private var session = 0
    private var version = 0

    private val routeChanged = Navigator.RouteChangedListener { readRoute() }
    private val rerouting = Navigator.ReroutingListener { offRoute.value = SystemClock.elapsedRealtime() }

    /** Reads Google's route as it is now: all legs, from the car on. Only while guiding. */
    private fun readRoute() {
        val nav = navigator
        if (nav == null || current.value !is GuidanceState.Guiding) return
        val points = try {
            nav.routeSegments.orEmpty().flatMap { segment -> segment.latLngs.orEmpty().map { GeoPoint(it.latitude, it.longitude) } }
        } catch (_: RuntimeException) {
            emptyList()
        }
        if (points.size < 2) {
            currentRoute.value = null
            return
        }
        val left = nav.currentTimeAndDistance
        currentRoute.value = GuidanceRoute(session, ++version, points, left?.seconds, left?.meters)
    }

    /** Where the running route goes, with its position; null when no route runs. */
    var destination: Place? = null
        private set
    private val positions = mutableMapOf<String, LatLng>()
    private val arrival = Navigator.ArrivalListener { stop() }

    fun termsAccepted(): Boolean = NavigationApi.areTermsAccepted(app)

    /** Shows Google's terms; [onResult] is true when they were accepted. Only while parked. */
    fun showTerms(activity: Activity, title: String, onResult: (Boolean) -> Unit) {
        NavigationApi.showTermsAndConditionsDialog(activity, CompanyName, title) { accepted -> onResult(accepted) }
    }

    /**
     * Starts guidance to [destination], and keeps it first among the recent places. Returns null once it
     * runs, or why it did not, in which case nothing is left running. Call on the main thread.
     */
    suspend fun start(activity: Activity, destination: Place): GuidanceProblem? {
        if (!termsAccepted()) return GuidanceProblem.TERMS
        stop()
        var place = destination
        val placeId = place.placeId
        val target = if (placeId != null) {
            RouteTarget.ById(placeId)
        } else {
            val position = place.position() ?: positionOf(place.address) ?: return GuidanceProblem.NOT_FOUND
            place = place.copy(lat = position.latitude, lon = position.longitude)
            RouteTarget.At(position.latitude, position.longitude)
        }
        settings.takeRoute() ?: return GuidanceProblem.BUDGET
        current.value = GuidanceState.Routing(destination.name)
        val nav = navigator ?: navigatorFor(activity)?.also {
            navigator = it
            it.addArrivalListener(arrival)
            it.addRouteChangedListener(routeChanged)
            it.addReroutingListener(rerouting)
        }
        if (nav == null) {
            current.value = GuidanceState.Idle
            return GuidanceProblem.UNAVAILABLE
        }
        var status = routeTo(nav, target, place.name)
        if (placeId != null && (status == null || status == Navigator.RouteStatus.WAYPOINT_ERROR)) {
            // The SDK did not take the place ID: the route goes to its position instead.
            Log.d(Tag, "Place ID not taken (${status ?: "unsupported"}); routing to the position")
            if (status != null) nav.clearDestinations()
            if (current.value !is GuidanceState.Routing) return GuidanceProblem.CANCELLED
            val fresh = positionNow(place)
            if (fresh == null) {
                current.value = GuidanceState.Idle
                return GuidanceProblem.UNREACHABLE
            }
            place = fresh
            // A route was asked for already, unless the ID was turned down before that.
            if (status != null && settings.takeRoute() == null) {
                current.value = GuidanceState.Idle
                return GuidanceProblem.BUDGET
            }
            status = routeTo(nav, RouteTarget.At(fresh.lat!!, fresh.lon!!), place.name)
        } else if (placeId != null) {
            Log.d(Tag, "Route by place ID: $status")
        }
        if (current.value !is GuidanceState.Routing) return GuidanceProblem.CANCELLED
        if (status != Navigator.RouteStatus.OK) {
            nav.clearDestinations()
            current.value = GuidanceState.Idle
            return when {
                status == Navigator.RouteStatus.QUOTA_CHECK_FAILED -> GuidanceProblem.BUDGET
                placeId != null && status == Navigator.RouteStatus.NETWORK_ERROR -> GuidanceProblem.UNREACHABLE
                else -> GuidanceProblem.NO_ROUTE
            }
        }
        applyVoice(nav, settings.voice.first())
        nav.startGuidance()
        // The launcher draws the next turn itself, from these updates, in its own style.
        nav.registerServiceForNavUpdates(
            app.packageName,
            NavUpdatesService::class.java.name,
            NavigationUpdatesOptions.builder()
                .setNumNextStepsToPreview(1)
                .setGeneratedStepImagesType(NavigationUpdatesOptions.GeneratedStepImagesType.BITMAP)
                .setDisplayMetrics(app.resources.displayMetrics)
                .build(),
        )
        if (simulate) nav.simulator.simulateLocationsAlongExistingRoute()
        this.destination = place
        session++
        current.value = GuidanceState.Guiding(place.name)
        readRoute()
        try {
            settings.addRecent(place)
        } catch (_: IOException) {
            // The route runs; it is only missing from the recent places.
        }
        return null
    }

    /**
     * Places matching [query], best first, from Android's address lookup; free, and needs no key. Null when
     * the lookup cannot be reached, such as without a network.
     */
    suspend fun search(query: String): List<Place>? {
        if (!Geocoder.isPresent()) return null
        val found = withContext(Dispatchers.IO) { lookUp(Geocoder(app), query, MaxResults) } ?: return null
        return found.map { it.toPlace(query) }.distinctBy { it.address }
    }

    /** Whether Google's voice reads the directions. */
    val voice: kotlinx.coroutines.flow.Flow<Boolean> get() = settings.voice

    /** Turns Google's spoken directions on or off, for this route and the next ones. Call on the main thread. */
    suspend fun setVoice(on: Boolean) {
        navigator?.let { applyVoice(it, on) }
        try {
            settings.setVoice(on)
        } catch (_: IOException) {
            // This route still follows the choice; the next one may not.
        }
    }

    /**
     * The older, deprecated call does the work: with only [Navigator.setAudioGuidanceSettings] set to
     * SILENT, SDK 8.2.0 still spoke the instructions, in the car and on the emulator (2026-12-25). The newer
     * call is kept too, in case a later SDK reads only that one.
     */
    @Suppress("DEPRECATION")
    private fun applyVoice(nav: Navigator, on: Boolean) {
        val mode = if (on) {
            AudioGuidanceSettings.GuidanceMode.VOICE_ALERTS_AND_GUIDANCE
        } else {
            AudioGuidanceSettings.GuidanceMode.SILENT
        }
        nav.setAudioGuidanceSettings(AudioGuidanceSettings.builder().setGuidanceMode(mode).build())
        nav.setAudioGuidance(if (on) Navigator.AudioGuidance.VOICE_ALERTS_AND_GUIDANCE else Navigator.AudioGuidance.SILENT)
    }

    fun stop() {
        navigator?.let {
            it.unregisterServiceForNavUpdates()
            it.stopGuidance()
            it.clearDestinations()
            if (simulate) it.simulator.unsetUserLocation()
        }
        current.value = GuidanceState.Idle
        turn.value = null
        destination = null
        currentRoute.value = null
    }

    private suspend fun navigatorFor(activity: Activity): Navigator? {
        // Placing the car by Bluetooth beacons needs a scanning permission the launcher does not ask for.
        NavigationApi.setBluetoothLocationSnappingEnabled(false)
        return suspendCancellableCoroutine { done ->
            NavigationApi.getNavigator(
                activity,
                object : NavigationApi.NavigatorListener {
                    override fun onNavigatorReady(navigator: Navigator) = done.resume(navigator)

                    override fun onError(@NavigationApi.ErrorCode errorCode: Int) = done.resume(null)
                },
            )
        }
    }

    /** Android's own address lookup: free, and needs no key. Kept for the app's lifetime. */
    private suspend fun positionOf(address: String): LatLng? {
        positions[address]?.let { return it }
        if (!Geocoder.isPresent()) return null
        val found = withContext(Dispatchers.IO) { lookUp(Geocoder(app), address, 1) }?.firstOrNull() ?: return null
        return LatLng(found.latitude, found.longitude).also { positions[address] = it }
    }

    private fun Place.position(): LatLng? = if (lat != null && lon != null) LatLng(lat, lon) else null

    /**
     * Asks Google for a route to [target], shown as [title]. Null when the SDK will not take the place ID,
     * in which case nothing was asked.
     */
    private suspend fun routeTo(nav: Navigator, target: RouteTarget, title: String): Navigator.RouteStatus? {
        val waypoint = try {
            when (target) {
                is RouteTarget.ById -> Waypoint.builder().setPlaceIdString(target.placeId)
                is RouteTarget.At -> Waypoint.builder().setLatLng(target.lat, target.lon)
            }.setTitle(title).build()
        } catch (_: Waypoint.UnsupportedPlaceIdException) {
            return null
        }
        return suspendCancellableCoroutine { done ->
            nav.setDestination(waypoint) { description -> done.resume(description.routeStatus) }
        }
    }

    /**
     * [place] with a position Google still allows to be used: the one kept if it is under 30 days old,
     * otherwise fetched again by its place ID. Null when neither can be had, such as without a network.
     */
    private suspend fun positionNow(place: Place): Place? {
        val now = System.currentTimeMillis()
        if (place.positionAt(now) != null) return place
        val id = place.placeId ?: return null
        val google = places() ?: return null
        if (!runCatching { settings.takePlaceCall(PlaceCall.DETAILS) }.getOrDefault(false)) return null
        val fix = (google.details(id, sessionToken = null) as? PlacesAnswer.Found)?.value ?: return null
        return Place.google(place.name, fix, now)
    }

    private suspend fun lookUp(geocoder: Geocoder, query: String, max: Int): List<Address>? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            suspendCancellableCoroutine { done ->
                geocoder.getFromLocationName(
                    query,
                    max,
                    object : Geocoder.GeocodeListener {
                        override fun onGeocode(addresses: MutableList<Address>) = done.resume(addresses.toList())

                        override fun onError(errorMessage: String?) = done.resume(null)
                    },
                )
            }
        } else {
            try {
                @Suppress("DEPRECATION")
                geocoder.getFromLocationName(query, max)
            } catch (_: IOException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }
        }

    /** The first line names the place; the rest of the address says where it is. */
    private fun Address.toPlace(query: String): Place {
        val lines = (0..maxAddressLineIndex).mapNotNull { getAddressLine(it) }.flatMap { it.split(", ") }
        val name = featureName?.takeIf { it.isNotBlank() && it.any(Char::isLetter) } ?: lines.firstOrNull() ?: query
        val address = lines.joinToString(", ").ifBlank { query }
        return Place(name, address, latitude, longitude)
    }

    private companion object {
        /** Shown in Google's terms dialog. */
        const val CompanyName = "TT Launcher"
    }
}
