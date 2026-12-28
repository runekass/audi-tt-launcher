package no.kasseth.ttlauncher.feature.road

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import no.kasseth.ttlauncher.feature.speed.Travel

/*
 * Priority road and the duty to give way, from NVDB (Rune's plan, approved 2026-12-27). Checked first on
 * Indre Fosen's plates: sideposisjon is against the link sequence's own direction; of the 165 give-way
 * plates facing out from the priority road, 137 have exactly one car road on their side within 20 m.
 * "Exactly one" is a single candidate, not a proof: Rune checks places in the car (HARDWARE_TESTS).
 */

/** A plate facing along its road counts only with a junction this close past it. */
const val JunctionWithinMeters = 60.0

/** An advance give-way sign is for its road's end at most this far ahead. */
const val AdvanceWithinMeters = 300.0

/** A plate facing out is for the one car road this close to it on its side. */
const val SideRoadMeters = 20.0

/** A point this far from the plate's road counts as beside it, not on it. */
private const val BesideMeters = 2.0

/** The side road must meet the plate's road this close to the plate. */
private const val JunctionNearPlateMeters = 30.0

/** Points along a candidate road are looked at this far apart. */
private const val StepMeters = 1.0

/** A position at a node may be this far off in the relative positions of a sequence. */
private const val PositionSlack = 1e-6

private val PlateKinds = setOf(RoadObjectKind.GIVE_WAY, RoadObjectKind.STOP, RoadObjectKind.PRIORITY_END)

/** The signs that tell the car to give way, which hide the diamond. */
val GiveWayKinds = setOf(RoadObjectKind.GIVE_WAY, RoadObjectKind.STOP)

/**
 * The road objects as the alerts use them, with every sign plate made to hold only where it is meant:
 * - A plate facing along its road holds for that way, and only with a junction of at least three car-road
 *   arms within [JunctionWithinMeters] past it; an end-of-priority plate needs no junction.
 * - A give-way or stop plate facing out from the road (rule 3) is for a side road: it is moved there, at
 *   the junction, holding only for a car driving towards it, when exactly one car road comes within
 *   [SideRoadMeters] of it on its side. If that road is itself a priority road there, the data disagree,
 *   and the plate is left out. An end-of-priority plate facing out is left out.
 * - An advance give-way plate facing along its road (Rune, 2026-12-28) is never shown where it stands: it
 *   is for its road's end ahead ([advanceEnd]). When that end already has a give-way or stop plate for the
 *   same road and way, the advance one is left out; when it has none, the advance plate is moved to that
 *   junction; otherwise it is left out.
 * Every other object is kept as it is. A plate that cannot be placed on [graph] is left out: nothing rather
 * than a sign in the wrong place.
 */
fun resolvePriorityObjects(objects: List<RoadObject>, graph: RoadGraph): List<RoadObject> {
    val priority = objects.filter { it.kind == RoadObjectKind.PRIORITY_ROAD }.groupBy { it.sequence }
    val links = graph.links.groupBy { it.sequence }
    fun isAdvance(obj: RoadObject) = obj.kind == RoadObjectKind.GIVE_WAY && obj.advance && obj.side == null
    val resolved = objects.mapNotNull { obj ->
        when {
            obj.kind !in PlateKinds -> obj
            obj.side != null -> if (obj.kind in GiveWayKinds) sideRoadPlate(obj, graph, links, priority) else null
            obj.travel == Travel.BOTH -> null
            obj.kind == RoadObjectKind.PRIORITY_END -> obj
            isAdvance(obj) -> null
            junctionPast(obj, graph, links) -> obj
            else -> null
        }
    }
    val placed = resolved.filter { it.kind in GiveWayKinds }.toMutableList()
    val moved = objects.filter { isAdvance(it) && it.travel != Travel.BOTH }.distinctBy { it.id }.mapNotNull { plate ->
        val end = advanceEnd(plate, graph, links) ?: return@mapNotNull null
        if (end.path.any { step -> placed.any { step.holds(it) } }) return@mapNotNull null
        plate.copy(sequence = end.sequence, from = end.position, to = end.position, travel = end.travel)
            .also { placed += it }
    }
    return resolved + moved
}

/** A piece of road walked one way: [sequence] from relative position [low] to [high], driven [travel]. */
private class Step(val sequence: Long, val low: Double, val high: Double, val travel: Travel) {
    /** Whether [plate] stands on this piece holding the way it is driven. */
    fun holds(plate: RoadObject) = plate.sequence == sequence && plate.travel == travel &&
        plate.from >= low - PositionSlack && plate.from <= high + PositionSlack
}

/** Where an advance plate's road ends: the junction at [position] on [sequence], reached driving [travel]. */
private class RoadEnd(val sequence: Long, val position: Double, val travel: Travel, val path: List<Step>)

/**
 * The end of an advance plate's road: following it the way the plate holds, up to [AdvanceWithinMeters], the
 * first junction of at least three arms where the road does not go on. The road is followed by its number,
 * so it must be a public road with one; an arm is the same road when it has that number or a sequence
 * already walked. Null when the end is not clear: the road splits, stops, goes on past the distance, or
 * meets only private roads or roads without a number there.
 */
private fun advanceEnd(plate: RoadObject, graph: RoadGraph, links: Map<Long, List<RoadLink>>): RoadEnd? {
    val (start, offset) = linkAt(links, plate.sequence, plate.from) ?: return null
    val road = start.road?.takeIf { start.public } ?: return null
    val walked = mutableSetOf(start.sequence)
    fun own(link: RoadLink) = link.sequence in walked || (link.public && link.road == road)
    var link = start
    var forward = plate.travel == Travel.WITH
    var covered = if (forward) link.length - offset else offset
    val path = mutableListOf(
        if (forward) Step(link.sequence, plate.from, link.to, Travel.WITH) else Step(link.sequence, link.from, plate.from, Travel.AGAINST),
    )
    val seen = mutableSetOf(link.id)
    while (covered <= AdvanceWithinMeters) {
        val node = link.exitNode(forward)
        val next = graph.at(node, except = link).filter { it.kind != LinkKind.OTHER }
        val ownNext = next.filter(::own)
        val chosen = if (armsAt(graph, node) >= 3) {
            when (ownNext.size) {
                0 -> {
                    if (next.none { it.public && it.road != null && it.road != road }) return null
                    val travel = if (forward) Travel.WITH else Travel.AGAINST
                    return RoadEnd(link.sequence, if (forward) link.to else link.from, travel, path)
                }
                1 -> ownNext.single()
                else -> return null
            }
        } else {
            next.singleOrNull() ?: return null
        }
        if (!seen.add(chosen.id)) return null
        forward = chosen.startNode == node
        link = chosen
        walked += link.sequence
        covered += link.length
        path += Step(link.sequence, link.from, link.to, if (forward) Travel.WITH else Travel.AGAINST)
    }
    return null
}

/** The link of [sequence] at relative position [position], with the offset along it. */
private fun linkAt(links: Map<Long, List<RoadLink>>, sequence: Long, position: Double): Pair<RoadLink, Double>? {
    val link = links[sequence].orEmpty().firstOrNull { position >= it.from - PositionSlack && position <= it.to + PositionSlack }
        ?: return null
    val span = link.to - link.from
    val offset = if (span <= 0.0) 0.0 else ((position - link.from) / span).coerceIn(0.0, 1.0) * link.length
    return link to offset
}

/**
 * Car-road arms at [node]: each link that leaves it is one, as a road going on through the node is two arms;
 * the two carriageways of a divided road leaving it the same way along their centre line are one.
 */
internal fun armsAt(graph: RoadGraph, node: String): Int =
    graph.at(node).filter { it.kind != LinkKind.OTHER }.map { link ->
        val parent = link.parent ?: return@map link.id
        // Whether the arm goes towards higher positions on the centre line.
        "${parent.sequence}:${(link.startNode == node) == parent.with}"
    }.distinct().size

/**
 * Whether a junction of at least three arms lies within [JunctionWithinMeters] past [plate], the way it
 * holds, going on over nodes where the road only goes on.
 */
private fun junctionPast(plate: RoadObject, graph: RoadGraph, links: Map<Long, List<RoadLink>>): Boolean {
    val (start, offset) = linkAt(links, plate.sequence, plate.from) ?: return false
    var link = start
    var forward = plate.travel == Travel.WITH
    var covered = if (forward) link.length - offset else offset
    val seen = mutableSetOf(link.id)
    while (covered <= JunctionWithinMeters) {
        val node = link.exitNode(forward)
        if (armsAt(graph, node) >= 3) return true
        val next = graph.at(node, except = link).singleOrNull { it.kind != LinkKind.OTHER } ?: return false
        if (!seen.add(next.id)) return false
        forward = next.startNode == node
        link = next
        covered += link.length
    }
    return false
}

/**
 * Rule 3: the plate moved onto the one car road on its side within [SideRoadMeters], at the node where it
 * meets the plate's road, holding for a car driving towards that node. Null when there is not exactly one,
 * when it does not meet the plate's road near the plate, or when it is a priority road there itself.
 */
private fun sideRoadPlate(
    plate: RoadObject,
    graph: RoadGraph,
    links: Map<Long, List<RoadLink>>,
    priority: Map<Long, List<RoadObject>>,
): RoadObject? {
    val (main, offset) = linkAt(links, plate.sequence, plate.from) ?: return null
    val at = main.pointAt(offset)
    val candidates = sideRoadsNear(main, offset, plate.side ?: return null, graph)
    val sequence = candidates.singleOrNull() ?: return null
    // Where that road meets the plate's own road, nearest the plate.
    fun onMainRoad(link: RoadLink) = link.sequence == main.sequence || (main.public && link.road != null && link.road == main.road)
    val meeting = links[sequence].orEmpty().flatMap { side ->
        listOf(side.startNode, side.endNode).filter { node -> graph.at(node).any(::onMainRoad) }.map { node -> side to node }
    }.minByOrNull { (side, node) -> meters(at, if (node == side.startNode) side.points.first() else side.points.last()) }
        ?: return null
    val (side, node) = meeting
    val towardsEnd = node == side.endNode
    val nodePoint = if (towardsEnd) side.points.last() else side.points.first()
    if (meters(at, nodePoint) > JunctionNearPlateMeters) return null
    val position = if (towardsEnd) side.to else side.from
    // The side road a priority road there too: the data disagree.
    if (priority[sequence].orEmpty().any { position >= it.from - PositionSlack && position <= it.to + PositionSlack }) return null
    return plate.copy(
        sequence = sequence,
        from = position,
        to = position,
        travel = if (towardsEnd) Travel.WITH else Travel.AGAINST,
        side = null,
    )
}

/**
 * The sequences of the car roads that come within [SideRoadMeters] of the point [offset] metres along
 * [main], on its [side], more than a little beside it. The plate's own road is not one, nor is the same
 * public road going on past a node; private roads are, as a driveway may be the road a plate is for.
 */
internal fun sideRoadsNear(main: RoadLink, offset: Double, side: PlateSide, graph: RoadGraph): Set<Long> {
    val at = main.pointAt(offset)
    val heading = main.bearingAt(offset) * PI / 180
    // East and north of the link's direction there.
    val dx = sin(heading)
    val dy = cos(heading)
    val metersPerLat = 6_371_000.0 * PI / 180
    val metersPerLon = metersPerLat * cos(at.lat * PI / 180)
    val found = mutableSetOf<Long>()
    for (link in graph.links) {
        if (link.kind == LinkKind.OTHER || link.sequence == main.sequence || link.sequence in found) continue
        if (main.public && link.road != null && link.road == main.road) continue
        if (!link.near(at.lat, at.lon, SideRoadMeters)) continue
        var along = 0.0
        while (along <= link.length) {
            val p = link.pointAt(along)
            val x = (p.lon - at.lon) * metersPerLon
            val y = (p.lat - at.lat) * metersPerLat
            if (x * x + y * y <= SideRoadMeters * SideRoadMeters) {
                // Positive to the left of the link's direction.
                val cross = dx * y - dy * x
                if (abs(cross) >= BesideMeters && (cross < 0) == (side == PlateSide.RIGHT)) {
                    found += link.sequence
                    break
                }
            }
            along += StepMeters
        }
    }
    return found
}

/** A diamond shown stays this long through an unsure position still on its priority road, as at a junction. */
const val DiamondHoldMillis = 5_000L

/**
 * Whether the diamond shows: the car surely on a priority road ([onPriorityRoad]), and no give-way or stop
 * sign shown on its road ahead, since the two never show together.
 */
fun priorityDiamond(position: RoadPosition?, ahead: List<ObjectAhead>, index: RoadObjectIndex): Boolean =
    onPriorityRoad(position, index) && !giveWayShown(position, ahead)

private fun giveWayShown(position: RoadPosition?, ahead: List<ObjectAhead>) =
    ahead.any { it.obj.kind in GiveWayKinds && it.obj.side == null && it.meters <= leadMeters(it.obj.kind, position?.speedMps?.toDouble()) }

/**
 * The diamond over time. The matcher is unsure for a second or two at many junctions on a priority road
 * (both of Rune's trips, 2026-12-27); a diamond already shown stays through that for up to
 * [DiamondHoldMillis], but only while the unsure position is on a priority road too. It never comes on
 * while unsure.
 */
class PriorityDiamond {
    private var sureAt: Long? = null

    fun update(position: RoadPosition?, ahead: List<ObjectAhead>, index: RoadObjectIndex, now: Long): Boolean {
        if (priorityDiamond(position, ahead, index)) {
            sureAt = now
            return true
        }
        val since = sureAt
        val held = since != null && now - since <= DiamondHoldMillis && position?.certainty == Certainty.UNSURE &&
            onPriorityRoad(position, index, sureOnly = false) && !giveWayShown(position, ahead)
        if (!held) sureAt = null
        return held
    }
}

/**
 * Whether the car is surely on a priority road: a sure position (or any, when not [sureOnly]), not in a
 * roundabout, on a stretch of type 596 on its own sequence or, on a divided road, on its centre line.
 */
fun onPriorityRoad(position: RoadPosition?, index: RoadObjectIndex, sureOnly: Boolean = true): Boolean {
    if (position == null || (sureOnly && position.certainty != Certainty.SURE)) return false
    val link = position.link
    if (link.kind == LinkKind.ROUNDABOUT) return false
    val here = position.sequencePosition
    if (index.on(link.sequence).any { it.kind == RoadObjectKind.PRIORITY_ROAD && here in it.from..it.to }) return true
    val parent = link.parent ?: return false
    val share = if (link.length <= 0.0) 0.0 else (position.offset / link.length).coerceIn(0.0, 1.0)
    val low = min(parent.from, parent.to)
    val high = max(parent.from, parent.to)
    val onParent = if (parent.with) low + (high - low) * share else high - (high - low) * share
    return index.on(parent.sequence).any { it.kind == RoadObjectKind.PRIORITY_ROAD && onParent in it.from..it.to }
}

