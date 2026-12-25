package no.kasseth.ttlauncher.feature.road

import kotlin.math.abs
import kotlin.math.roundToInt
import no.kasseth.ttlauncher.feature.alerts.Alert
import no.kasseth.ttlauncher.feature.alerts.AlertLevel
import no.kasseth.ttlauncher.feature.alerts.AlertType

/** A speed camera is alerted this long before, for time to slow down calmly. */
const val CameraLeadSeconds = 15.0

/** Every other object this long before: 80 m at 50 km/h, 130 m at 80 km/h. */
const val LeadSeconds = 6.0

/** Never later than this far before, as when crawling or the speed is not known. */
const val MinLeadMeters = 50.0

/** An alert that is no longer ahead within this distance (or 2 s) was passed; further away it only lapses. */
private const val PassedMeters = 30.0

/** Posted again every second while ahead, so an alert left behind goes by itself. */
private const val AlertLifeMillis = 3_000L

/** Two objects of a kind this close, such as two cameras at one spot, are alerted as one. */
private const val TwinMeters = 30.0

/** From this limit up a pedestrian crossing chimes; below it, only when driving over the limit. */
private const val CrossingChimeFromKmh = 60

/** What to tell the alert centre after one position. */
data class RoadAlertPlan(val posts: List<Alert>, val passed: List<String>)

/** The alert centre's key for an object. */
fun roadObjectKey(id: Long) = "nvdb-$id"

/**
 * Turns the objects ahead into alerts, once a second. An object is alerted [leadMeters] before it, and
 * goes as soon as it is passed. Nothing is alerted while the road is not sure, since the
 * objects ahead could be another road's; in a tunnel, where the position is estimated, it goes on.
 * A speed camera shows the limit and the car's speed, and sounds once more when the car is over the limit.
 */
class RoadAlertPlanner {
    /** The objects alerted, with how far ahead they were last. */
    private val active = HashMap<Long, Double>()
    private val overSounded = HashSet<Long>()

    /** How far ahead the road must be followed at [speedMps]. */
    fun lookaheadMeters(speedMps: Double?): Double = leadMeters(RoadObjectKind.SPEED_CAMERA, speedMps) + 100

    /**
     * [limitKmh] is the limit on the speed sign, only when it is live; [speedKmh] the car's speed, and [over]
     * whether the speed sign shows the car over the limit. [now] is the alert centre's clock.
     */
    fun update(
        position: RoadPosition?,
        ahead: List<ObjectAhead>,
        limitKmh: Int?,
        speedKmh: Int?,
        over: Boolean,
        now: Long,
    ): RoadAlertPlan {
        if (position == null || position.certainty == Certainty.UNSURE) {
            // Not passed, only unknown: the alerts lapse and may go on, without a sound, once sure again.
            active.clear()
            overSounded.clear()
            return RoadAlertPlan(emptyList(), emptyList())
        }
        val speed = position.speedMps?.toDouble()
        val posts = mutableListOf<Alert>()
        val taken = mutableListOf<ObjectAhead>()
        for (next in ahead) {
            val id = next.obj.id
            val known = id in active
            if (!known && next.meters > leadMeters(next.obj.kind, speed)) continue
            if (!known && taken.any { it.obj.kind == next.obj.kind && abs(it.meters - next.meters) < TwinMeters }) continue
            taken += next
            active[id] = next.meters
            posts += alertFor(next, speed, limitKmh, speedKmh, now)
            if (next.obj.kind == RoadObjectKind.SPEED_CAMERA && over && overSounded.add(id)) {
                posts += Alert("${roadObjectKey(id)}-over", AlertType.OVER_LIMIT, expiresAt = now + AlertLifeMillis)
            }
        }
        val still = taken.mapTo(HashSet()) { it.obj.id }
        val passed = mutableListOf<String>()
        val behind = maxOf(PassedMeters, (speed ?: 0.0) * 2)
        active.entries.removeAll { (id, last) ->
            val gone = id !in still
            if (gone) {
                overSounded.remove(id)
                if (last <= behind) passed += roadObjectKey(id)
            }
            gone
        }
        return RoadAlertPlan(posts, passed)
    }

    fun reset() {
        active.clear()
        overSounded.clear()
    }

    private fun alertFor(next: ObjectAhead, speed: Double?, limitKmh: Int?, speedKmh: Int?, now: Long): Alert {
        val kind = next.obj.kind
        val camera = kind == RoadObjectKind.SPEED_CAMERA
        val wants = when (kind) {
            RoadObjectKind.PEDESTRIAN_CROSSING -> {
                val fast = limitKmh != null && (limitKmh >= CrossingChimeFromKmh || (speedKmh != null && speedKmh > limitKmh))
                if (fast) AlertLevel.CHIME else AlertLevel.ICON
            }
            else -> kind.alertType.defaultLevel
        }
        return Alert(
            key = roadObjectKey(next.obj.id),
            type = kind.alertType,
            expiresAt = now + AlertLifeMillis,
            wants = wants,
            metersAway = next.meters.roundToInt(),
            secondsAway = speed?.takeIf { it >= 1.0 }?.let { (next.meters / it).roundToInt() },
            limitKmh = limitKmh.takeIf { camera },
            speedKmh = speedKmh.takeIf { camera },
        )
    }
}

/** How far before the object of [kind] the alert comes, at [speedMps]. */
fun leadMeters(kind: RoadObjectKind, speedMps: Double?): Double {
    val seconds = if (kind == RoadObjectKind.SPEED_CAMERA) CameraLeadSeconds else LeadSeconds
    return maxOf(MinLeadMeters, (speedMps ?: 0.0) * seconds)
}

val RoadObjectKind.alertType: AlertType
    get() = when (this) {
        RoadObjectKind.SPEED_CAMERA -> AlertType.SPEED_CAMERA
        RoadObjectKind.SPEED_BUMP -> AlertType.SPEED_BUMP
        RoadObjectKind.LEVEL_CROSSING -> AlertType.LEVEL_CROSSING
        RoadObjectKind.PEDESTRIAN_CROSSING -> AlertType.PEDESTRIAN_CROSSING
        RoadObjectKind.TOLL -> AlertType.TOLL
        RoadObjectKind.WILDLIFE -> AlertType.WILDLIFE
    }
