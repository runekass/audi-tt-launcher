package no.kasseth.ttlauncher.feature.maps

import android.app.Service
import android.content.Intent
import android.graphics.Bitmap
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.SystemClock
import com.google.android.libraries.mapsplatform.turnbyturn.TurnByTurnManager
import com.google.android.libraries.mapsplatform.turnbyturn.model.NavInfo
import com.google.android.libraries.mapsplatform.turnbyturn.model.NavState
import no.kasseth.ttlauncher.app.LauncherApplication

/**
 * The next turn and what is left of the route, as the Navigation SDK last reported them. [road] is the road
 * turned onto, when Google names it; [enRoute] is false while Google finds a new route or has stopped.
 * [maneuver] is Google's `Maneuver` value, [roundaboutExit] its count of the exit to take in a roundabout and
 * [lanes] the lanes at the turn, each when Google gives them. [at] is when the update came, in
 * elapsed-realtime milliseconds.
 */
data class NextTurn(
    val instruction: String?,
    val metersToTurn: Int?,
    val arrow: Bitmap?,
    val secondsLeft: Int?,
    val metersLeft: Int?,
    val road: String? = null,
    val enRoute: Boolean = true,
    val maneuver: Int? = null,
    val roundaboutExit: Int? = null,
    val lanes: List<TurnLane> = emptyList(),
    val at: Long? = null,
)

/**
 * Receives turn-by-turn updates from the Navigation SDK, which binds to it while guidance runs. Only the
 * launcher itself can bind, as the service is not exported. Nothing is logged.
 */
class NavUpdatesService : Service() {
    private val turnByTurn = TurnByTurnManager.createInstance()

    private val messenger = Messenger(
        object : Handler(Looper.getMainLooper()) {
            override fun handleMessage(msg: Message) {
                if (msg.what != TurnByTurnManager.MSG_NAV_INFO) return
                val info = turnByTurn.readNavInfoFromBundle(msg.data)
                (application as? LauncherApplication)?.guidance?.onNavInfo(info.toNextTurn(SystemClock.elapsedRealtime()))
            }
        },
    )

    override fun onBind(intent: Intent?): IBinder = messenger.binder
}

private fun NavInfo.toNextTurn(at: Long): NextTurn {
    val step = currentStep
    return NextTurn(
        instruction = step?.fullInstructionText?.takeIf { it.isNotBlank() },
        metersToTurn = distanceToCurrentStepMeters,
        arrow = step?.maneuverBitmap,
        secondsLeft = timeToFinalDestinationSeconds,
        metersLeft = distanceToFinalDestinationMeters,
        // The short name ("E6") fits the top bar better than the full one.
        road = (step?.simpleRoadName ?: step?.fullRoadName)?.takeIf { it.isNotBlank() },
        enRoute = navState == NavState.ENROUTE,
        maneuver = step?.maneuver,
        roundaboutExit = step?.roundaboutTurnNumber,
        lanes = step?.lanes.orEmpty().map { lane ->
            val directions = lane.laneDirections().orEmpty()
            TurnLane(directions.mapNotNull { laneAngle(it.laneShape()) }.takeIf { it.size == directions.size }.orEmpty(), directions.any { it.isRecommended == true })
        },
        at = at,
    )
}
