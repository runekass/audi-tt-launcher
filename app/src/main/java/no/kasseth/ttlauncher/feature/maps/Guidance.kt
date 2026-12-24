package no.kasseth.ttlauncher.feature.maps

import android.app.Activity
import android.app.Application
import android.location.Address
import android.location.Geocoder
import android.os.Build
import com.google.android.gms.maps.model.LatLng
import com.google.android.libraries.navigation.NavigationApi
import com.google.android.libraries.navigation.NavigationUpdatesOptions
import com.google.android.libraries.navigation.Navigator
import com.google.android.libraries.navigation.Waypoint
import java.io.IOException
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import no.kasseth.ttlauncher.core.model.DestinationConfig

sealed interface GuidanceState {
    data object Idle : GuidanceState

    /** Waiting for Google's route to [name]. */
    data class Routing(val name: String) : GuidanceState

    data class Guiding(val name: String) : GuidanceState
}

/** Why a route was not started in the launcher; directions then go to the Google Maps app. */
enum class GuidanceProblem {
    /** Google's terms for navigation have not been accepted, in Settings > Navigation. */
    TERMS,

    /** The month's free routes are used up. */
    BUDGET,

    /** The address could not be turned into a place on the map. */
    NOT_FOUND,

    /** Google found no route, or could not be reached. */
    NO_ROUTE,

    /** The Navigation SDK could not start, such as when the key is not allowed. */
    UNAVAILABLE,
}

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
    private val positions = mutableMapOf<String, LatLng>()
    private val arrival = Navigator.ArrivalListener { stop() }

    fun termsAccepted(): Boolean = NavigationApi.areTermsAccepted(app)

    /** Shows Google's terms; [onResult] is true when they were accepted. Only while parked. */
    fun showTerms(activity: Activity, title: String, onResult: (Boolean) -> Unit) {
        NavigationApi.showTermsAndConditionsDialog(activity, CompanyName, title) { accepted -> onResult(accepted) }
    }

    /**
     * Starts guidance to [destination]. Returns null once it runs, or why it did not, in which case
     * nothing is left running. Call on the main thread.
     */
    suspend fun start(activity: Activity, destination: DestinationConfig): GuidanceProblem? {
        if (!termsAccepted()) return GuidanceProblem.TERMS
        stop()
        val position = positionOf(destination.address) ?: return GuidanceProblem.NOT_FOUND
        settings.takeRoute() ?: return GuidanceProblem.BUDGET
        current.value = GuidanceState.Routing(destination.name)
        val nav = navigator ?: navigatorFor(activity)?.also {
            navigator = it
            it.addArrivalListener(arrival)
        }
        if (nav == null) {
            current.value = GuidanceState.Idle
            return GuidanceProblem.UNAVAILABLE
        }
        val waypoint = Waypoint.builder()
            .setLatLng(position.latitude, position.longitude)
            .setTitle(destination.name)
            .build()
        val status = suspendCancellableCoroutine { done ->
            nav.setDestination(waypoint) { description -> done.resume(description.routeStatus) }
        }
        if (status != Navigator.RouteStatus.OK) {
            nav.clearDestinations()
            current.value = GuidanceState.Idle
            return if (status == Navigator.RouteStatus.QUOTA_CHECK_FAILED) GuidanceProblem.BUDGET else GuidanceProblem.NO_ROUTE
        }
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
        current.value = GuidanceState.Guiding(destination.name)
        return null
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
        val found = withContext(Dispatchers.IO) { lookUp(Geocoder(app), address) } ?: return null
        return LatLng(found.latitude, found.longitude).also { positions[address] = it }
    }

    private suspend fun lookUp(geocoder: Geocoder, address: String): Address? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            suspendCancellableCoroutine { done ->
                geocoder.getFromLocationName(
                    address,
                    1,
                    object : Geocoder.GeocodeListener {
                        override fun onGeocode(addresses: MutableList<Address>) = done.resume(addresses.firstOrNull())

                        override fun onError(errorMessage: String?) = done.resume(null)
                    },
                )
            }
        } else {
            try {
                @Suppress("DEPRECATION")
                geocoder.getFromLocationName(address, 1)?.firstOrNull()
            } catch (_: IOException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }
        }

    private companion object {
        /** Shown in Google's terms dialog. */
        const val CompanyName = "TT Launcher"
    }
}
