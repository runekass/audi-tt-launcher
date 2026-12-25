package no.kasseth.ttlauncher.feature.road

import kotlin.math.max
import kotlin.math.min

/**
 * A piece of road ahead of the car: from [fromOffset] to [toOffset] metres along [link], driven [forward]
 * or against its points, starting [startMeters] ahead of the car.
 */
data class AheadPiece(
    val link: RoadLink,
    val fromOffset: Double,
    val toOffset: Double,
    val forward: Boolean,
    val startMeters: Double,
) {
    val lengthMeters: Double get() = kotlin.math.abs(toOffset - fromOffset)

    /** The piece's span of relative positions on the link's sequence, lowest first, where NVDB places objects. */
    val sequenceSpan: ClosedFloatingPointRange<Double>
        get() {
            val a = link.positionAt(fromOffset)
            val b = link.positionAt(toOffset)
            return min(a, b)..max(a, b)
        }

    /** Metres ahead of the car to the relative position [position] on the link's sequence, if it is on this piece. */
    fun metersTo(position: Double): Double? {
        if (position !in sequenceSpan) return null
        val span = link.to - link.from
        if (span == 0.0 || link.length <= 0.0) return startMeters
        val offset = (position - link.from) / span * link.length
        return startMeters + kotlin.math.abs(offset - fromOffset)
    }
}

/**
 * The road ahead of [position], up to [maxMeters], following the road through junctions only where the way
 * on is clear (see [RoadGraph.next]). Nothing when the car's way along the road is not known, and only the
 * car's own link when the position is not sure, since then the road ahead could be another.
 */
fun roadAhead(position: RoadPosition, graph: RoadGraph, maxMeters: Double): List<AheadPiece> {
    val forward = position.forward ?: return emptyList()
    val pieces = mutableListOf<AheadPiece>()
    var link = position.link
    var way = forward
    var from = position.offset
    var covered = 0.0
    val seen = mutableSetOf<String>()
    while (covered < maxMeters && seen.add(link.id)) {
        val end = if (way) link.length else 0.0
        val room = kotlin.math.abs(end - from)
        val take = min(room, maxMeters - covered)
        val to = if (way) from + take else from - take
        pieces += AheadPiece(link, from, to, way, covered)
        covered += take
        if (covered >= maxMeters || position.certainty == Certainty.UNSURE) break
        val next = graph.next(link, way) ?: break
        link = next.first
        way = next.second
        from = if (way) 0.0 else link.length
    }
    return pieces
}
