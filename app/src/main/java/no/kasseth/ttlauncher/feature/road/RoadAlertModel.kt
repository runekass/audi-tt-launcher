package no.kasseth.ttlauncher.feature.road

import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import no.kasseth.ttlauncher.feature.alerts.AlertCentre
import no.kasseth.ttlauncher.feature.alerts.AlertType
import no.kasseth.ttlauncher.feature.speed.SpeedSignModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The road alerts from NVDB for as long as the app runs, so they also come while Google Maps is in front:
 * once a second the objects on the road ahead go to the alert centre (see [RoadAlertPlanner]). The speed
 * camera's extra sound when over the limit follows Settings > Speed warning, like the over-limit chime.
 * Average speed checks are followed by [AverageSpeedTracker], and the next speed limit by [NextLimitPlanner].
 */
class RoadAlertModel(
    private val road: RoadTracker,
    private val speedSign: SpeedSignModel,
    private val alerts: AlertCentre,
    private val clock: () -> Long = SystemClock::elapsedRealtime,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val planner = RoadAlertPlanner()
    private val diamond = PriorityDiamond()
    private val average = AverageSpeedTracker()
    private val nextLimit = NextLimitPlanner()
    private var started = false

    private val _priorityRoad = MutableStateFlow(false)

    /** Whether the diamond shows beside the speed sign (see [priorityDiamond]). */
    val priorityRoad: StateFlow<Boolean> = _priorityRoad.asStateFlow()

    /** Safe to call again. */
    fun start() {
        if (started) return
        started = true
        scope.launch {
            while (isActive) {
                delay(1_000)
                tick()
            }
        }
    }

    private fun tick() {
        val position = (road.state.value as? RoadState.OnRoad)?.position
        val sign = speedSign.state.value
        // While unsure, the road ahead is only the car's own link; the planner starts nothing new on it.
        val pieces = position?.let { roadAhead(it, road.graph, planner.lookaheadMeters(it.speedMps?.toDouble())) }.orEmpty()
        val ahead = objectsAhead(pieces, road.objects)
        _priorityRoad.value = diamond.update(position, ahead, road.objects, clock()) && alerts.isOn(AlertType.PRIORITY_ROAD)
        val live = sign.sign?.takeIf { it.live }?.kmh
        // Where the sign cannot know the limit, as in a tunnel, NVDB's for the road position; never the kept one,
        // and none where a road message gives a temporary limit.
        val checkLimit = if (sign.temporary) null else live ?: position?.let(speedSign::limitOnRoad)
        val checks = average.update(position, ahead, road.objects, checkLimit, clock())
        checks.posts.forEach(alerts::post)
        checks.passed.forEach(alerts::passed)
        // A check's own cameras are in its banner, unless the check is turned off and they must alert alone.
        val folded = if (alerts.isOn(AlertType.AVERAGE_SPEED)) checks.folded else emptySet()
        val plan = planner.update(
            position = position,
            ahead = ahead.filterNot { it.obj.kind == RoadObjectKind.SPEED_CAMERA && it.obj.id in folded },
            limitKmh = live,
            speedKmh = sign.speed,
            over = sign.over,
            now = clock(),
        )
        plan.posts.forEach { alert ->
            if (alert.type != AlertType.OVER_LIMIT || sign.soundOn) alerts.post(alert)
        }
        plan.passed.forEach(alerts::passed)
        // No next limit inside a temporary one: NVDB's limits do not hold there.
        if (sign.temporary) {
            nextLimit.update(null, emptyList(), LimitIndex(emptyList()), null, sign.speed, speedSign::warningSpeedFor, clock(), keptKmh = null)
                .passed.forEach(alerts::passed)
            return
        }
        speedSign.roadLimits()?.let { limits ->
            val kept = sign.sign?.takeIf { !it.live }?.kmh
            val next = nextLimit.update(position, pieces, limits, live, sign.speed, speedSign::warningSpeedFor, clock(), keptKmh = kept)
            next.posts.forEach(alerts::post)
            next.passed.forEach(alerts::passed)
        }
    }
}
