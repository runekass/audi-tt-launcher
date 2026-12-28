package no.kasseth.ttlauncher.feature.maps

import android.app.Service
import android.content.Intent
import android.graphics.Bitmap
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import com.google.android.libraries.mapsplatform.turnbyturn.TurnByTurnManager
import com.google.android.libraries.mapsplatform.turnbyturn.model.NavInfo
import com.google.android.libraries.mapsplatform.turnbyturn.model.NavState
import no.kasseth.ttlauncher.app.LauncherApplication

/**
 * The next turn and what is left of the route, as the Navigation SDK last reported them. [road] is the road
 * turned onto, when Google names it; [enRoute] is false while Google finds a new route or has stopped.
 */
data class NextTurn(
    val instruction: String?,
    val metersToTurn: Int?,
    val arrow: Bitmap?,
    val secondsLeft: Int?,
    val metersLeft: Int?,
    val road: String? = null,
    val enRoute: Boolean = true,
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
                (application as? LauncherApplication)?.guidance?.onNavInfo(info.toNextTurn())
            }
        },
    )

    override fun onBind(intent: Intent?): IBinder = messenger.binder
}

private fun NavInfo.toNextTurn(): NextTurn {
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
    )
}
