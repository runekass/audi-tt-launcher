package no.kasseth.ttlauncher.feature.maps

import androidx.compose.runtime.Composable
import java.time.ZonedDateTime
import no.kasseth.ttlauncher.feature.widgets.formatTime

/** When the car will arrive, in the 12/24 hour setting, and how far it is, when Google has said. */
data class ArrivalText(val time: String, val distance: String?)

/**
 * The arrival for [turn], as the map's Arrival and the status row show it: null without a turn or without
 * the time left, and the distance only when it is known.
 */
@Composable
fun arrivalText(turn: NextTurn?): ArrivalText? {
    val seconds = turn?.secondsLeft ?: return null
    return ArrivalText(formatTime(ZonedDateTime.now().plusSeconds(seconds.toLong())), turn.metersLeft?.let { formatDistance(it) })
}
