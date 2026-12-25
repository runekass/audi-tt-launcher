package no.kasseth.ttlauncher.feature.road

import kotlin.math.abs
import no.kasseth.ttlauncher.feature.speed.AmbiguousMeters
import no.kasseth.ttlauncher.feature.speed.BearingToleranceDegrees
import no.kasseth.ttlauncher.feature.speed.GeoPoint
import no.kasseth.ttlauncher.feature.speed.MaxReachMeters
import no.kasseth.ttlauncher.feature.speed.MinReachMeters
import no.kasseth.ttlauncher.feature.speed.Travel
import no.kasseth.ttlauncher.feature.speed.headingAngle
import no.kasseth.ttlauncher.feature.speed.roadAngle

/** GPS positions differ this much from the distance driven, when judging whether a road could be reached. */
private const val ReachSlackMeters = 15.0

/** A speed this old may still be used when the last position before a tunnel came without one. */
const val KeepSpeedMillis = 10_000L

/** A road not joined to the car's must win this many positions in a row before the car is taken to be on it. */
const val SwitchAfterFixes = 3

/** Private and forest roads, like driveways beside the road, count as this much further away. */
const val PrivateRoadPenaltyMeters = 5.0

/** A road not joined to the car's counts as this much further away, so the match does not jump between parallel roads. */
const val JumpPenaltyMeters = 5.0

/** Estimating goes on through the longest tunnels (Lærdal is 24.5 km), but not forever. */
const val MaxEstimateMillis = 30L * 60 * 1000

/** The estimate's uncertainty grows by this share of the distance driven since the last real position. */
const val EstimateDrift = 0.15

/** After a tunnel the position moves this share of the way to the GPS position each time, so it does not jump. */
const val CatchUpShare = 0.5

/** Closer than this, the GPS position is taken as it is. */
const val CatchUpMeters = 10.0

/** How sure the launcher is of the car's road. */
enum class Certainty {
    /** No other road is about as likely. */
    SURE,

    /** Another road is about as likely, as where a ramp leaves the motorway, or the GPS is poor. */
    UNSURE,

    /** No GPS, as in a tunnel: moved along the road from the last speed. */
    ESTIMATED,
}

/** A position from the GPS. [bearing] only when moving fast enough for it to mean something; [timeMillis] is elapsed realtime. */
data class RoadFix(
    val lat: Double,
    val lon: Double,
    val accuracyMeters: Float,
    val bearing: Float?,
    val speedMps: Float?,
    val timeMillis: Long,
)

/**
 * Where the car is on the road network: [offset] metres along [link], driving the way of its points when
 * [forward] is true, against them when false, and null when the way is not known yet (standing still since
 * the start). [uncertaintyMeters] is how far off the position may be.
 */
data class RoadPosition(
    val link: RoadLink,
    val offset: Double,
    val forward: Boolean?,
    val speedMps: Float?,
    val certainty: Certainty,
    val uncertaintyMeters: Double,
    val timeMillis: Long,
) {
    val point: GeoPoint get() = link.pointAt(offset)

    /** The relative position on the link's sequence, where NVDB places objects. */
    val sequencePosition: Double get() = link.positionAt(offset)

    /** The car's heading along the road, in degrees from north. */
    val heading: Double? get() = forward?.let { if (it) link.bearingAt(offset) else (link.bearingAt(offset) + 180) % 360 }
}

/**
 * Follows the car along the road network, one GPS position at a time. Not thread-safe: call from one thread.
 *
 * It prefers the road the car was on: a road joined to it (the next link, or a branch at a junction) is
 * taken at once, but a road not joined to it, as a parallel road, must win [SwitchAfterFixes] positions in a
 * row. That also holds when the car's own road is out of reach of a position, or no road is near it: a stray
 * position or two moves the car on along its road, unsure, instead of losing it. When the GPS is gone it moves the car along the road at the last speed ([estimate]), and when the
 * GPS comes back it catches up smoothly.
 */
class RoadMatcher {
    var position: RoadPosition? = null
        private set

    private var challenger: RoadLink? = null
    private var challengerFixes = 0

    /** Positions in a row that the car's road could not explain. */
    private var strayFixes = 0

    /** The last speed the GPS gave, and when. */
    private var lastSpeed: Float? = null
    private var lastSpeedAt = 0L

    /** The last position from the GPS, before estimating began. */
    private var lastReal: RoadPosition? = null
    private var catchingUp = false

    fun reset() {
        position = null
        lastReal = null
        challenger = null
        challengerFixes = 0
        strayFixes = 0
        lastSpeed = null
        catchingUp = false
    }

    /** The position for a new GPS [fix]; null when no road a car can drive has been near enough for a while. */
    fun update(fix: RoadFix, graph: RoadGraph): RoadPosition? {
        val current = position
        if (fix.speedMps != null) {
            lastSpeed = fix.speedMps
            lastSpeedAt = fix.timeMillis
        }
        val reach = fix.accuracyMeters.toDouble().coerceIn(MinReachMeters, MaxReachMeters)
        val heading = fix.bearing?.toDouble()
        val candidates = graph.links.mapNotNull { link -> candidate(link, fix, heading, reach, current?.link) }
        val best = candidates.minByOrNull { it.score }
        val held = current?.let { now -> candidates.firstOrNull { it.link.id == now.link.id } }
        // An estimate may have left the car on the wrong road, so the first real position after one is taken.
        val stray = current != null && held == null &&
            (best == null || (current.certainty != Certainty.ESTIMATED && !reachable(current, best.link, fix, graph)))
        if (stray) {
            if (++strayFixes < SwitchAfterFixes) return coast(current, fix, graph)
        }
        strayFixes = 0
        if (best == null) {
            reset()
            return null
        }
        val chosen = when {
            held == null || best.link.id == held.link.id || best.link.touches(held.link) -> {
                challenger = null
                best
            }
            else -> {
                // The next link of the same road goes on winning: links can be shorter than the drive between positions.
                val same = challenger?.let { it.id == best.link.id || it.touches(best.link) } == true
                challengerFixes = if (same) challengerFixes + 1 else 1
                challenger = best.link
                if (challengerFixes >= SwitchAfterFixes) {
                    challenger = null
                    best
                } else {
                    held
                }
            }
        }

        val forward = when {
            heading != null -> headingAngle(heading, chosen.projection.bearing) < 90
            current == null -> null
            current.link.id == chosen.link.id -> current.forward
            else -> current.forward?.let { continuing(current.link, it, chosen.link) }
        }

        // The poorer the GPS, the further apart two roads must be to be told apart.
        val margin = maxOf(AmbiguousMeters, fix.accuracyMeters.toDouble())
        val close = candidates.filter { other ->
            other.link.id != chosen.link.id && other.projection.distance - chosen.projection.distance < margin
        }
        val joined = if (close.isEmpty()) emptySet() else {
            graph.nodesWithin(listOf(chosen.link.startNode, chosen.link.endNode), margin, anyWay = true)
        }
        val rivals = close.filter { !isNeighbourEnd(it, joined) }
        val certainty = if (rivals.isEmpty() && fix.accuracyMeters <= MaxReachMeters) Certainty.SURE else Certainty.UNSURE

        var offset = chosen.projection.offset
        // Back from an estimate on the same road: the estimate is driven on, then closes a share of the gap
        // to the GPS each time, so the car does not jump.
        if (catchingUp && current != null && current.link.id == chosen.link.id && current.forward != null) {
            val speed = (fix.speedMps ?: current.speedMps ?: 0f).toDouble()
            val step = speed * (fix.timeMillis - current.timeMillis).coerceAtLeast(0) / 1000.0
            val predicted = (current.offset + if (current.forward) step else -step).coerceIn(0.0, chosen.link.length)
            val gap = offset - predicted
            if (abs(gap) > CatchUpMeters) offset = predicted + gap * CatchUpShare else catchingUp = false
        } else {
            catchingUp = false
        }
        val matched = RoadPosition(
            link = chosen.link,
            offset = offset,
            forward = forward,
            speedMps = fix.speedMps,
            certainty = certainty,
            uncertaintyMeters = fix.accuracyMeters.toDouble(),
            timeMillis = fix.timeMillis,
        )
        position = matched
        lastReal = matched
        return matched
    }

    /**
     * The position at [timeMillis] without a GPS position: moved along the road at the last speed, through
     * junctions only where the way on is clear. Null when there is nothing to go on, or after
     * [MaxEstimateMillis].
     */
    fun estimate(timeMillis: Long, graph: RoadGraph): RoadPosition? {
        val real = lastReal ?: return null
        val current = position ?: return null
        val elapsed = timeMillis - real.timeMillis
        if (elapsed !in 0..MaxEstimateMillis) {
            reset()
            return null
        }
        val speed = real.speedMps ?: lastSpeed?.takeIf { real.timeMillis - lastSpeedAt <= KeepSpeedMillis }
        val driven = (speed ?: 0f) * elapsed / 1000.0
        val estimated = moveOn(current, speed, timeMillis, graph).copy(
            speedMps = speed,
            certainty = Certainty.ESTIMATED,
            uncertaintyMeters = real.uncertaintyMeters + driven * EstimateDrift,
        )
        position = estimated
        catchingUp = true
        return estimated
    }

    /** A stray position is not believed: the car goes on along its road, unsure, until the GPS makes sense again. */
    private fun coast(current: RoadPosition, fix: RoadFix, graph: RoadGraph): RoadPosition {
        val speed = fix.speedMps ?: current.speedMps
        val coasted = moveOn(current, speed, fix.timeMillis, graph).copy(
            speedMps = fix.speedMps,
            certainty = Certainty.UNSURE,
            uncertaintyMeters = maxOf(current.uncertaintyMeters, fix.accuracyMeters.toDouble()),
        )
        position = coasted
        return coasted
    }

    /** [current] moved along the road at [speed] until [timeMillis], through junctions only where the way on is clear. */
    private fun moveOn(current: RoadPosition, speed: Float?, timeMillis: Long, graph: RoadGraph): RoadPosition {
        val forward = current.forward
        val step = if (speed == null || forward == null) 0.0 else speed * (timeMillis - current.timeMillis) / 1000.0
        var link = current.link
        var way = forward ?: true
        var offset = current.offset
        var left = step.coerceAtLeast(0.0)
        while (left > 0) {
            val room = if (way) link.length - offset else offset
            if (left <= room) {
                offset += if (way) left else -left
                left = 0.0
            } else {
                left -= room
                val next = graph.next(link, way)
                if (next == null) {
                    // A junction with no clear way on: the car stays at it until the GPS is back.
                    offset = if (way) link.length else 0.0
                    break
                }
                link = next.first
                way = next.second
                offset = if (way) 0.0 else link.length
            }
        }
        return current.copy(link = link, offset = offset, forward = forward?.let { way }, timeMillis = timeMillis)
    }

    /**
     * Whether the car can have driven from [current] to [link] by the time of [fix]: they are joined, or only
     * links short enough to have been driven since then lie between them.
     */
    private fun reachable(current: RoadPosition, link: RoadLink, fix: RoadFix, graph: RoadGraph): Boolean {
        if (link.touches(current.link)) return true
        val speed = (fix.speedMps ?: current.speedMps ?: 0f).toDouble()
        val budget = speed * (fix.timeMillis - current.timeMillis).coerceAtLeast(0) / 1000.0 + ReachSlackMeters
        val toEnd = budget - (current.link.length - current.offset)
        val toStart = budget - current.offset
        val nodes = buildSet {
            if (current.forward != false && toEnd >= 0) addAll(graph.nodesWithin(listOf(current.link.endNode), toEnd))
            if (current.forward != true && toStart >= 0) addAll(graph.nodesWithin(listOf(current.link.startNode), toStart))
        }
        return link.startNode in nodes || link.endNode in nodes
    }

    private class Candidate(val link: RoadLink, val projection: Projection, val score: Double)

    private fun candidate(link: RoadLink, fix: RoadFix, heading: Double?, reach: Double, current: RoadLink?): Candidate? {
        if (!link.near(fix.lat, fix.lon, reach)) return null
        val projection = link.project(fix.lat, fix.lon)
        if (projection.distance > reach) return null
        if (heading != null) {
            if (roadAngle(heading, projection.bearing) > BearingToleranceDegrees) return null
            if (link.travel != Travel.BOTH) {
                val way = if (link.travel == Travel.WITH) projection.bearing else (projection.bearing + 180) % 360
                if (headingAngle(heading, way) > BearingToleranceDegrees) return null
            }
        }
        var score = projection.distance
        if (!link.public) score += PrivateRoadPenaltyMeters
        if (current != null && link.id != current.id && !link.touches(current)) score += JumpPenaltyMeters
        return Candidate(link, projection, score)
    }

    /**
     * Whether [other] is only a link further along or off the car's road: its nearest point is one of its
     * ends, and that end is among the nodes [joined] to the car's link. Such a link is no rival, or every
     * junction would be unsure.
     */
    private fun isNeighbourEnd(other: Candidate, joined: Set<String>): Boolean {
        val atStart = other.projection.offset < 1.0
        val atEnd = other.projection.offset > other.link.length - 1.0
        val node = when {
            atStart -> other.link.startNode
            atEnd -> other.link.endNode
            else -> return false
        }
        return node in joined
    }
}

/** The way along [next] for a car leaving [from] driving [forward], or null if they do not meet where it leaves. */
fun continuing(from: RoadLink, forward: Boolean, next: RoadLink): Boolean? {
    val node = from.exitNode(forward)
    return when (node) {
        next.startNode -> true
        next.endNode -> false
        else -> null
    }
}
