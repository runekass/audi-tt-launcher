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

/** A give-way or stop sign is shown with its distance from about this far before. */
const val PlateLeadMeters = 150.0

/** An alert that is no longer ahead within this distance (or 2 s) was passed; further away it only lapses. */
private const val PassedMeters = 30.0

/** Posted again every second while ahead, so an alert left behind goes by itself. */
private const val AlertLifeMillis = 3_000L

/** Two objects of a kind this close, such as two cameras at one spot, are alerted as one. */
private const val TwinMeters = 30.0

/**
 * An alerted object whose distance grows by more than this, right after being near, was passed: the next
 * nearest of its placements, on another sequence, has taken its place.
 */
private const val JumpMeters = 25.0

/** A passed object is not alerted again for this long, as the alert centre does with its keys. */
private const val ForgetPassedMillis = 5 * 60_000L

/** From this limit up a pedestrian crossing chimes; below it, only when driving over the limit. */
private const val CrossingChimeFromKmh = 60

/** What to tell the alert centre after one position. */
data class RoadAlertPlan(val posts: List<Alert>, val passed: List<String>)

/** The alert centre's key for an object. */
fun roadObjectKey(id: Long) = "nvdb-$id"

/**
 * Turns the objects ahead into alerts, once a second. An object is alerted [leadMeters] before it, and
 * goes as soon as it is passed; an object with several placements, as a stretch over two sequences, is
 * alerted once, at the first. While the road is not sure no new alert starts, since the objects ahead could
 * be another road's; those given go on while the car stays on the same link. In a tunnel, where the
 * position is estimated, alerts go on. A speed camera shows the limit and the car's speed, and sounds once
 * more when the car is over the limit.
 */
class RoadAlertPlanner {
    /** The objects alerted, with how far ahead they were last. */
    private val active = HashMap<Long, Double>()
    private val overSounded = HashSet<Long>()

    /** Objects left out as twins of an alerted one, by that one: they are passed with it. */
    private val twins = HashMap<Long, MutableSet<Long>>()

    /** Objects passed, and when. */
    private val passedAt = HashMap<Long, Long>()

    /** The link of the last sure or estimated position, on which alerts may go on while unsure. */
    private var sureLink: String? = null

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
        passedAt.entries.removeAll { now - it.value >= ForgetPassedMillis }
        val unsure = position?.certainty == Certainty.UNSURE
        if (position == null || (unsure && position.link.id != sureLink)) {
            // Not passed, only unknown: the alerts lapse and may go on, without a sound, once sure again.
            dropActive()
            sureLink = null
            return RoadAlertPlan(emptyList(), emptyList())
        }
        if (!unsure) sureLink = position.link.id
        val speed = position.speedMps?.toDouble()
        val behind = maxOf(PassedMeters, (speed ?: 0.0) * 2)
        val posts = mutableListOf<Alert>()
        val passed = mutableListOf<String>()
        val taken = mutableListOf<ObjectAhead>()
        // Those already alerted first, so a twin never takes the place of the one alerted.
        for (next in ahead.sortedBy { it.obj.id !in active }) {
            val id = next.obj.id
            // An average speed check is followed from start to end by AverageSpeedTracker; a priority road is
            // the diamond on the speed sign; a plate facing out is only for its side road, once resolved.
            if (next.obj.kind == RoadObjectKind.AVERAGE_SPEED || next.obj.kind == RoadObjectKind.PRIORITY_ROAD) continue
            if (next.obj.side != null || id in passedAt) continue
            val last = active[id]
            if (last != null) {
                if (last <= behind && next.meters > last + JumpMeters) {
                    markPassed(id, now, passed)
                    continue
                }
            } else {
                if (unsure || next.meters > leadMeters(next.obj.kind, speed)) continue
                // A twin goes with the one alerted, also once that one is behind the car.
                if (twins.values.any { id in it }) continue
                val twin = taken.firstOrNull { it.obj.kind == next.obj.kind && abs(it.meters - next.meters) < TwinMeters }
                if (twin != null) {
                    twins.getOrPut(twin.obj.id) { HashSet() }.add(id)
                    continue
                }
            }
            taken += next
            active[id] = next.meters
            posts += alertFor(next, speed, limitKmh, speedKmh, over, now)
            if (next.obj.kind == RoadObjectKind.SPEED_CAMERA && over && overSounded.add(id)) {
                posts += Alert(
                    key = "${roadObjectKey(id)}-over",
                    type = AlertType.OVER_LIMIT,
                    expiresAt = now + AlertLifeMillis,
                    alsoFollows = AlertType.SPEED_CAMERA,
                )
            }
        }
        val still = taken.mapTo(HashSet()) { it.obj.id }
        for ((id, last) in active.entries.toList()) {
            if (id in still) continue
            if (last <= behind) {
                markPassed(id, now, passed)
            } else {
                active.remove(id)
                overSounded.remove(id)
                twins.remove(id)
            }
        }
        return RoadAlertPlan(posts, passed)
    }

    fun reset() {
        dropActive()
        passedAt.clear()
        sureLink = null
    }

    private fun dropActive() {
        active.clear()
        overSounded.clear()
        twins.clear()
    }

    /** [id] is passed, and so are its twins. */
    private fun markPassed(id: Long, now: Long, passed: MutableList<String>) {
        val all = listOf(id) + twins.remove(id).orEmpty()
        all.forEach {
            active.remove(it)
            overSounded.remove(it)
            passedAt[it] = now
            passed += roadObjectKey(it)
        }
    }

    private fun alertFor(next: ObjectAhead, speed: Double?, limitKmh: Int?, speedKmh: Int?, over: Boolean, now: Long): Alert {
        val kind = next.obj.kind
        val camera = kind == RoadObjectKind.SPEED_CAMERA
        val wants = when (kind) {
            RoadObjectKind.PEDESTRIAN_CROSSING -> {
                // Over the limit as the speed sign judges it, with the margin and delay set for the warning.
                val fast = (limitKmh != null && limitKmh >= CrossingChimeFromKmh) || over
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
    if (kind == RoadObjectKind.GIVE_WAY || kind == RoadObjectKind.STOP) return maxOf(PlateLeadMeters, (speedMps ?: 0.0) * LeadSeconds)
    // Shown as it is passed, for the few seconds until it is behind.
    if (kind == RoadObjectKind.PRIORITY_END) return MinLeadMeters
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
        RoadObjectKind.AVERAGE_SPEED -> AlertType.AVERAGE_SPEED
        RoadObjectKind.PRIORITY_ROAD -> AlertType.PRIORITY_ROAD
        RoadObjectKind.GIVE_WAY -> AlertType.GIVE_WAY
        RoadObjectKind.STOP -> AlertType.STOP
        RoadObjectKind.PRIORITY_END -> AlertType.PRIORITY_END
    }
