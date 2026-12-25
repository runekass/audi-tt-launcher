package no.kasseth.ttlauncher.feature.road

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import no.kasseth.ttlauncher.feature.alerts.Alert
import no.kasseth.ttlauncher.feature.alerts.AlertType
import no.kasseth.ttlauncher.feature.alerts.AverageReading

/**
 * The start counts only when it was seen ahead this recently, and the car is found no further in than it
 * could have driven since ([AverageSpeedTracker.startWithinMeters]): long enough for a gap at a tunnel mouth.
 */
private const val ApproachMemoryMillis = 30_000L

/** The end is reached when the car leaves the stretch this close to its length driven. */
private const val EndSlackMeters = 200.0

/** Driven this much further than the length, the check is over whatever the road says. */
private const val OvershootMeters = 500.0

/** Positions in a row outside the stretch, well before its end, that mean the car has left the road. */
private const val LeaveAfterPositions = 3

/** Without any road for this long, the check is given up. */
private const val NoRoadMillis = 60_000L

/** The average is shown once this much time has gone, before which it means little. */
private const val AverageAfterMillis = 5_000L

/** No target speed is suggested below this, nor below half the limit: "Slow down" instead. */
private const val MinTargetKmh = 30

/** A finished check is not started or alerted again for this long. */
private const val ForgetDoneMillis = 5 * 60_000L

private const val AlertLifeMillis = 3_000L

/** The alert centre's key for an average speed check. */
fun averageKey(id: Long) = "avg-$id"

/**
 * What an average speed check shows after [drivenMeters] of [lengthMeters] in [elapsedMillis]. The time
 * allowed is the length driven at each part's limit ([allowedSoFarSeconds]) and the rest at [limitKmh]:
 *
 * `allowed = so far + (L - d) / G; time left = allowed - t; target = (L - d) / time left; shown = min(target, G)`
 *
 * The target is rounded down, so it never says more than the average allows, and never more than the
 * limit, however low the average. Without a limit, only the average.
 */
fun averageReading(
    lengthMeters: Double,
    drivenMeters: Double,
    elapsedMillis: Long,
    allowedSoFarSeconds: Double,
    limitKmh: Int?,
    estimated: Boolean,
): AverageReading {
    val seconds = elapsedMillis / 1000.0
    val average = if (elapsedMillis >= AverageAfterMillis && drivenMeters > 0) (drivenMeters / seconds * 3.6).roundToInt() else null
    val left = max(0.0, lengthMeters - drivenMeters)
    if (limitKmh == null || limitKmh <= 0 || left <= 0.0) return AverageReading(average, null, slowDown = false, estimated)
    val allowed = allowedSoFarSeconds + left / (limitKmh / 3.6)
    val timeLeft = allowed - seconds
    if (timeLeft <= 0.0) return AverageReading(average, null, slowDown = true, estimated)
    val target = left / timeLeft * 3.6
    if (target < max(MinTargetKmh, limitKmh / 2)) return AverageReading(average, null, slowDown = true, estimated)
    return AverageReading(average, min(floor(target).toInt(), limitKmh), slowDown = false, estimated)
}

/** What to tell the alert centre about average speed checks after one position. */
data class AverageUpdate(val posts: List<Alert>, val passed: List<String>)

/**
 * Follows average speed checks: alerted 15 s before the start like a camera, started when the car enters
 * the stretch at its start in the direction of control, and followed to the end, through tunnels on the
 * estimated position. NVDB's stretch is the check itself, so start and end are never paired by being near.
 * The distance is what the car drives along its road; a check is given up when the car leaves the road
 * well before the end.
 */
class AverageSpeedTracker {
    private class Run(
        val id: Long,
        val lengthMeters: Double,
        val startedAt: Long,
        var link: String,
        var offset: Double,
        var time: Long,
    ) {
        var driven = 0.0
        var allowedSeconds = 0.0
        var outside = 0
        var estimated = false
        var noRoadSince: Long? = null
        var limit: Int? = null
    }

    private var run: Run? = null
    private val seenAhead = HashMap<Long, Pair<Double, Long>>()
    private val done = HashMap<Long, Long>()

    /** The check under way, if any, for tests. */
    val runningId: Long? get() = run?.id

    /** [limitKmh] is the speed sign's limit, also the last one kept when it cannot be known for the moment. */
    fun update(
        position: RoadPosition?,
        ahead: List<ObjectAhead>,
        index: RoadObjectIndex,
        limitKmh: Int?,
        now: Long,
    ): AverageUpdate {
        done.entries.removeAll { now - it.value >= ForgetDoneMillis }
        seenAhead.entries.removeAll { now - it.value.second > ApproachMemoryMillis }
        val sure = position != null && position.certainty != Certainty.UNSURE
        val checks = if (sure) ahead.filter { it.obj.kind == RoadObjectKind.AVERAGE_SPEED && it.obj.id !in done } else emptyList()
        checks.forEach { seenAhead[it.obj.id] = it.meters to now }

        val posts = mutableListOf<Alert>()
        val passed = mutableListOf<String>()
        run?.let { current ->
            if (advance(current, position, index, limitKmh, now)) {
                posts += runningAlert(current, now)
            } else {
                passed += averageKey(current.id)
                done[current.id] = now
                run = null
            }
        }
        if (run == null && position != null && sure) {
            val speed = position.speedMps?.toDouble()
            val inside = stretchesAt(position, index).firstOrNull { (obj, into) ->
                val seen = seenAhead[obj.id]
                obj.id !in done && seen != null && into <= startWithinMeters(seen, speed, now)
            }
            if (inside != null) {
                val entered = inside.obj
                // Crossed as long ago as it takes to drive in as far as the car is, also after a gap at a tunnel mouth.
                val into = inside.intoMeters
                val crossedAt = if (speed != null && speed >= 1.0) now - (into / speed * 1000).toLong() else now
                val started = Run(entered.id, entered.lengthMeters ?: 0.0, crossedAt, position.link.id, position.offset, now)
                started.driven = into
                started.limit = limitKmh
                limitKmh?.let { started.allowedSeconds = started.driven / (it / 3.6) }
                started.estimated = position.certainty == Certainty.ESTIMATED
                run = started
                seenAhead.remove(entered.id)
                posts += runningAlert(started, now)
            } else {
                // Coming up: alerted like a camera, with the distance to the start.
                checks.firstOrNull { it.meters <= leadMeters(RoadObjectKind.SPEED_CAMERA, speed) }?.let { next ->
                    posts += Alert(
                        key = averageKey(next.obj.id),
                        type = AlertType.AVERAGE_SPEED,
                        expiresAt = now + AlertLifeMillis,
                        metersAway = next.meters.roundToInt(),
                        secondsAway = speed?.takeIf { it >= 1.0 }?.let { (next.meters / it).roundToInt() },
                        limitKmh = limitKmh,
                    )
                }
            }
        }
        return AverageUpdate(posts, passed)
    }

    fun reset() {
        run = null
        seenAhead.clear()
        done.clear()
    }

    /** Moves [current] on to [position]; false when the check is over or given up. */
    private fun advance(current: Run, position: RoadPosition?, index: RoadObjectIndex, limitKmh: Int?, now: Long): Boolean {
        if (limitKmh != null) current.limit = limitKmh
        if (position == null) {
            val since = current.noRoadSince ?: now.also { current.noRoadSince = it }
            current.time = now
            return now - since < NoRoadMillis
        }
        current.noRoadSince = null
        val step = if (position.link.id == current.link) {
            abs(position.offset - current.offset)
        } else {
            (position.speedMps ?: 0f) * (now - current.time).coerceAtLeast(0) / 1000.0
        }
        current.driven += step
        current.limit?.let { current.allowedSeconds += step / (it / 3.6) }
        current.link = position.link.id
        current.offset = position.offset
        current.time = now
        if (position.certainty == Certainty.ESTIMATED) current.estimated = true
        if (current.driven >= current.lengthMeters + OvershootMeters) return false
        if (position.certainty == Certainty.UNSURE) return true
        val inside = stretchesAt(position, index).any { it.obj.id == current.id }
        current.outside = if (inside) 0 else current.outside + 1
        if (current.outside >= 1 && current.driven >= current.lengthMeters - EndSlackMeters) return false
        return current.outside < LeaveAfterPositions
    }

    private fun runningAlert(current: Run, now: Long): Alert {
        val reading = averageReading(
            current.lengthMeters, current.driven, now - current.startedAt, current.allowedSeconds, current.limit, current.estimated,
        )
        return Alert(
            key = averageKey(current.id),
            type = AlertType.AVERAGE_SPEED,
            expiresAt = now + AlertLifeMillis,
            metersAway = max(0.0, current.lengthMeters - current.driven).roundToInt(),
            limitKmh = current.limit,
            average = reading,
        )
    }

    /**
     * How far into a stretch the car may be found when it was [seen] ahead (meters, time): what it could have
     * driven since, less the way to the start, and a margin. Without a speed, only the margin.
     */
    private fun startWithinMeters(seen: Pair<Double, Long>, speed: Double?, now: Long): Double {
        val margin = max(60.0, (speed ?: 0.0) * 3)
        val since = (speed ?: 0.0) * (now - seen.second).coerceAtLeast(0) / 1000.0 - seen.first
        return max(0.0, since) + margin
    }
}

/** A check the car is inside of, [intoMeters] past its start. */
internal data class InStretch(val obj: RoadObject, val intoMeters: Double)

/**
 * The average speed checks the car is inside of, driving their way: where it is on its own sequence or,
 * on a divided road, on the centre line.
 */
internal fun stretchesAt(position: RoadPosition, index: RoadObjectIndex): List<InStretch> {
    val forward = position.forward ?: return emptyList()
    val link = position.link
    val found = mutableListOf<InStretch>()
    fun look(sequence: Long, at: Double, along: Boolean) {
        for (obj in index.on(sequence)) {
            if (!obj.isCheck() || !obj.travel.holdsFor(along) || at !in obj.from - Slack..obj.to + Slack) continue
            if (found.any { it.obj.id == obj.id }) continue
            val span = obj.to - obj.from
            val share = if (span > 0) (if (along) at - obj.from else obj.to - at).coerceIn(0.0, span) / span else 0.0
            found += InStretch(obj, share * (obj.lengthMeters ?: 0.0))
        }
    }
    look(link.sequence, link.positionAt(position.offset), forward)
    val parent = link.parent ?: return found
    val low = min(parent.from, parent.to)
    val high = max(parent.from, parent.to)
    if (link.length <= 0.0 || high <= low) return found
    val share = (position.offset / link.length).coerceIn(0.0, 1.0)
    val onParent = if (parent.with) low + share * (high - low) else high - share * (high - low)
    look(parent.sequence, onParent, forward == parent.with)
    return found
}

private const val Slack = 1e-6

private fun RoadObject.isCheck() = kind == RoadObjectKind.AVERAGE_SPEED
