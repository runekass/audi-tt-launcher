package no.kasseth.ttlauncher.feature.road

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import no.kasseth.ttlauncher.feature.alerts.Alert
import no.kasseth.ttlauncher.feature.alerts.AlertType
import no.kasseth.ttlauncher.feature.alerts.AverageReading
import no.kasseth.ttlauncher.feature.speed.Travel

/**
 * The start counts only when it was seen ahead this recently, and the car is found no further in than it
 * could have driven since ([AverageSpeedTracker.startWithinMeters]): long enough for a gap at a tunnel mouth.
 */
private const val ApproachMemoryMillis = 30_000L

/** The end is reached when the car leaves the stretch this close to its length driven. */
private const val EndSlackMeters = 200.0

/** Driven this much further than the length, the check is over whatever the road says. */
private const val OvershootMeters = 500.0

/** Sure positions in a row outside the stretch, well before its end, that mean the car has left the road. */
private const val LeaveAfterPositions = 3

/** Without any road for this long, the check is given up. */
private const val NoRoadMillis = 60_000L

/** The average is shown once this much time has gone, before which it means little. */
private const val AverageAfterMillis = 5_000L

/** No target speed is suggested below this, nor below half the limit: "Slow down" instead. */
private const val MinTargetKmh = 30

/** A finished check is not started or alerted again for this long. */
private const val ForgetDoneMillis = 5 * 60_000L

/** A camera this close to a check's start or end, its way, is the check's own. */
private const val OwnCameraMeters = 30.0

/** A piece that starts this close to the check's start is its first. */
private const val FirstPieceMeters = 0.5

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
 * limit, however low the average. With no time left (time left <= 0) the car has already used more than the
 * time allowed, as after a queue, so no speed up to the limit can bring the average over it: the target is
 * the limit. "Slow down" only when the target is under 30 km/h or half the limit. Without a limit, only the
 * average.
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
    // Behind the time allowed: the average ends under the limit at any speed up to it.
    if (timeLeft <= 0.0) return AverageReading(average, limitKmh, slowDown = false, estimated)
    val target = left / timeLeft * 3.6
    if (target < max(MinTargetKmh, limitKmh / 2)) return AverageReading(average, null, slowDown = true, estimated)
    return AverageReading(average, min(floor(target).toInt(), limitKmh), slowDown = false, estimated)
}

/**
 * What to tell the alert centre about average speed checks after one position. [folded] are the speed
 * cameras of the check coming up or under way, whose alerts the check gives instead.
 */
data class AverageUpdate(val posts: List<Alert>, val passed: List<String>, val folded: Set<Long> = emptySet())

/**
 * Follows average speed checks: alerted 15 s before the start like a camera, started when the car enters
 * the check at its true start, the entry of its first piece in the order driven, and followed to the end,
 * through tunnels on the estimated position. NVDB's check is one object, so start and end are never paired
 * by being near.
 *
 * Where the car is in the check, from a sure position, is the distance driven; estimates only carry it
 * between sure positions and are corrected by the next one, up or down. Without a road the average is
 * hidden until the car is surely in the check again. The limit is the speed sign's when live, else NVDB's
 * for the road position; while neither is known only the average shows, and a part driven at a limit not
 * known counts only when the limits on its two sides are the same.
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

        /** Lost the road: the distance is not known until a sure position in the check. */
        var lost = false

        /** The limit now; null while it is not known. */
        var limit: Int? = null

        /** Once a part's allowed time cannot be known, the speed to keep cannot be either. */
        var allowedKnown = true

        /** Metres driven since the limit was last known, and the limit before them. */
        var unknownMeters: Double? = null
        var limitBefore: Int? = null
    }

    private var run: Run? = null
    private val seenAhead = HashMap<Long, Pair<Double, Long>>()
    private val done = HashMap<Long, Long>()

    /** The check under way, if any, for tests. */
    val runningId: Long? get() = run?.id

    /**
     * [limitKmh] is the limit where the car is: the speed sign's when live, else NVDB's for the road
     * position, else null.
     */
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
        // Only a check's true start counts: the entry of its first piece, never that of a later one.
        val starts = if (sure) {
            ahead.filter { it.obj.kind == RoadObjectKind.AVERAGE_SPEED && it.obj.id !in done && it.obj.isFirstPiece() }
        } else {
            emptyList()
        }
        starts.forEach { seenAhead[it.obj.id] = it.meters to now }
        val inside = if (position != null && position.certainty == Certainty.SURE) stretchesAt(position, index) else emptyList()
        // Surely somewhere else, with the start no longer ahead: whatever was seen is not this drive's start.
        if (position?.certainty == Certainty.SURE) {
            seenAhead.keys.removeAll { id -> starts.none { it.obj.id == id } && inside.none { it.obj.id == id } }
        }

        val posts = mutableListOf<Alert>()
        val passed = mutableListOf<String>()
        val folded = HashSet<Long>()
        run?.let { current ->
            if (advance(current, position, inside, limitKmh, now)) {
                posts += runningAlert(current, now)
                folded += ownCameras(current.id, index)
            } else {
                passed += averageKey(current.id)
                done[current.id] = now
                run = null
            }
        }
        if (run == null && position != null && sure) {
            val speed = position.speedMps?.toDouble()
            val entered = stretchesAt(position, index).firstOrNull { (obj, into) ->
                val seen = seenAhead[obj.id]
                obj.id !in done && seen != null && into <= startWithinMeters(seen, speed, now)
            }
            if (entered != null) {
                // Crossed as long ago as it takes to drive in as far as the car is, also after a gap at a tunnel mouth.
                val into = entered.intoMeters
                val crossedAt = if (speed != null && speed >= 1.0) now - (into / speed * 1000).toLong() else now
                val started = Run(entered.obj.id, entered.obj.lengthMeters ?: 0.0, crossedAt, position.link.id, position.offset, now)
                started.driven = into
                started.estimated = position.certainty == Certainty.ESTIMATED
                count(started, into, limitKmh)
                run = started
                seenAhead.remove(started.id)
                posts += runningAlert(started, now)
                folded += ownCameras(started.id, index)
            } else {
                // Coming up: alerted like a camera, with the distance to the start.
                starts.firstOrNull { it.meters <= leadMeters(RoadObjectKind.SPEED_CAMERA, speed) }?.let { next ->
                    posts += Alert(
                        key = averageKey(next.obj.id),
                        type = AlertType.AVERAGE_SPEED,
                        expiresAt = now + AlertLifeMillis,
                        metersAway = next.meters.roundToInt(),
                        secondsAway = speed?.takeIf { it >= 1.0 }?.let { (next.meters / it).roundToInt() },
                        limitKmh = limitKmh,
                    )
                    folded += ownCameras(next.obj.id, index)
                }
            }
        }
        return AverageUpdate(posts, passed, folded)
    }

    fun reset() {
        run = null
        seenAhead.clear()
        done.clear()
    }

    /** Moves [current] on to [position]; false when the check is over or given up. [inside] is from a sure position. */
    private fun advance(current: Run, position: RoadPosition?, inside: List<InStretch>, limitKmh: Int?, now: Long): Boolean {
        if (position == null) {
            val since = current.noRoadSince ?: now.also { current.noRoadSince = it }
            current.time = now
            current.lost = true
            count(current, 0.0, limitKmh = null)
            return now - since < NoRoadMillis
        }
        current.noRoadSince = null
        val place = inside.firstOrNull { it.obj.id == current.id }
        val step = when {
            // Where the car is in the check: also less than counted, as after a tunnel estimate that ran ahead.
            place != null -> place.intoMeters - current.driven
            // Without a sure place since the road was lost, the distance is not known.
            current.lost -> 0.0
            position.certainty == Certainty.ESTIMATED && position.link.id == current.link -> abs(position.offset - current.offset)
            else -> (position.speedMps ?: 0f) * (now - current.time).coerceAtLeast(0) / 1000.0
        }
        if (place != null) current.lost = false
        current.driven += step
        count(current, step, if (current.lost) null else limitKmh)
        current.link = position.link.id
        current.offset = position.offset
        current.time = now
        if (position.certainty == Certainty.ESTIMATED) current.estimated = true
        if (current.driven >= current.lengthMeters + OvershootMeters) return false
        // Only a sure position says the car is off the check, never an estimate or an unsure one.
        if (position.certainty != Certainty.SURE) return true
        current.outside = if (place != null) 0 else current.outside + 1
        if (current.outside >= 1 && current.driven >= current.lengthMeters - EndSlackMeters) return false
        return current.outside < LeaveAfterPositions
    }

    /** Adds [meters] driven at [limitKmh] to the time allowed; a part at a limit not known waits for the next one. */
    private fun count(current: Run, meters: Double, limitKmh: Int?) {
        if (limitKmh == null || limitKmh <= 0) {
            if (current.unknownMeters == null) {
                current.unknownMeters = 0.0
                current.limitBefore = current.limit
            }
            current.unknownMeters = current.unknownMeters!! + meters
            current.limit = null
            return
        }
        val unknown = current.unknownMeters
        if (unknown != null) {
            // The part between had the same limit only when both its sides have it.
            if (current.limitBefore == limitKmh) current.allowedSeconds += unknown / (limitKmh / 3.6) else current.allowedKnown = false
            current.unknownMeters = null
            current.limitBefore = null
        }
        current.allowedSeconds += meters / (limitKmh / 3.6)
        current.limit = limitKmh
    }

    private fun runningAlert(current: Run, now: Long): Alert {
        val reading = if (current.lost) {
            AverageReading(averageKmh = null, targetKmh = null, slowDown = false, estimated = current.estimated)
        } else {
            averageReading(
                current.lengthMeters, current.driven, now - current.startedAt, current.allowedSeconds,
                current.limit.takeIf { current.allowedKnown }, current.estimated,
            )
        }
        return Alert(
            key = averageKey(current.id),
            type = AlertType.AVERAGE_SPEED,
            expiresAt = now + AlertLifeMillis,
            metersAway = max(0.0, current.lengthMeters - current.driven).roundToInt(),
            limitKmh = current.limit,
            average = reading,
            leading = true,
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

/** A check the car is inside of, [intoMeters] past its true start. */
internal data class InStretch(val obj: RoadObject, val intoMeters: Double)

/**
 * The average speed checks the car is inside of, driving their way: where it is on its own sequence or,
 * on a divided road, on the centre line. How far in is the piece's start in the check and the share of the
 * piece behind the car.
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
            val share = if (span > 0) ((if (along) at - obj.from else obj.to - at) / span).coerceIn(0.0, 1.0) else 0.0
            found += InStretch(obj, (obj.startMeters ?: 0.0) + share * (obj.pieceMeters ?: obj.lengthMeters ?: 0.0))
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

/**
 * The speed cameras that belong to check [id]: those NVDB links to it, and those at its start or end, its
 * way, within 30 m, as in Ellingsøytunnelen where they are not linked.
 */
internal fun ownCameras(id: Long, index: RoadObjectIndex): Set<Long> {
    val pieces = index.withId(id).filter { it.isCheck() }
    if (pieces.isEmpty()) return emptySet()
    val first = pieces.minBy { it.startMeters ?: 0.0 }
    val last = pieces.maxBy { it.startMeters ?: 0.0 }
    val own = pieces.flatMapTo(HashSet()) { it.cameras }
    fun near(piece: RoadObject, at: Double) {
        val span = piece.to - piece.from
        val metersPerUnit = if (span > 0) (piece.pieceMeters ?: 0.0) / span else 0.0
        index.on(piece.sequence).filterTo(ArrayList()) { camera ->
            camera.kind == RoadObjectKind.SPEED_CAMERA && camera.travel == piece.travel &&
                abs(camera.from - at) * metersPerUnit <= OwnCameraMeters
        }.mapTo(own) { it.id }
    }
    near(first, if (first.travel == Travel.AGAINST) first.to else first.from)
    near(last, if (last.travel == Travel.AGAINST) last.from else last.to)
    return own
}

private const val Slack = 1e-6

private fun RoadObject.isCheck() = kind == RoadObjectKind.AVERAGE_SPEED

private fun RoadObject.isFirstPiece() = (startMeters ?: 0.0) < FirstPieceMeters
