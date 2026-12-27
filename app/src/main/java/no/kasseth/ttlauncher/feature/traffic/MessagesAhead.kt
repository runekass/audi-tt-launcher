package no.kasseth.ttlauncher.feature.traffic

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import no.kasseth.ttlauncher.feature.road.AheadPiece
import no.kasseth.ttlauncher.feature.speed.Travel

/** Rounding at a piece's ends must not lose a place right on a node. */
private const val Slack = 1e-9

/** How far along the road a place is, and whether the car is already inside it. */
data class PlaceAhead(val meters: Double, val inside: Boolean)

/** Whether a place that holds [this] way along its sequence holds for a car driving it [along]. */
internal fun Travel.holdsAlong(along: Boolean) = this == Travel.BOTH || (this == Travel.WITH) == along

/**
 * Where [place] is on [pieces] of the road ahead, the first piece starting at the car: on a piece's own
 * sequence or, on a divided road, on its centre line, and only if it holds the way the car drives. A stretch
 * counts from where the car enters it, and as inside when the car is already on it. Null when the place is
 * not on these pieces: never matched by distance, so a road beside the car cannot match.
 */
fun placeAhead(pieces: List<AheadPiece>, place: NvdbPlace): PlaceAhead? {
    for ((index, piece) in pieces.withIndex()) {
        val link = piece.link
        val first = index == 0
        if (place.sequence == link.sequence && place.travel.holdsAlong(piece.forward)) {
            val span = piece.sequenceSpan
            if (place.to >= span.start - Slack && place.from <= span.endInclusive + Slack) {
                val entry = if (piece.forward) place.from else place.to
                val meters = if (entry in (span.start - Slack)..(span.endInclusive + Slack)) piece.metersTo(entry.coerceIn(span.start, span.endInclusive)) else null
                return when {
                    meters != null -> PlaceAhead(meters, inside = first && meters <= piece.startMeters + Slack && place.from < place.to)
                    else -> PlaceAhead(piece.startMeters, inside = first)
                }
            }
        }
        val parent = link.parent ?: continue
        if (place.sequence != parent.sequence) continue
        val along = piece.forward == parent.with
        if (!place.travel.holdsAlong(along)) continue
        val low = min(parent.from, parent.to)
        val high = max(parent.from, parent.to)
        if (high <= low || link.length <= 0.0) continue
        fun parentAt(offset: Double): Double {
            val share = (offset / link.length).coerceIn(0.0, 1.0)
            return if (parent.with) low + share * (high - low) else high - share * (high - low)
        }
        fun offsetAt(position: Double): Double {
            val share = ((position - low) / (high - low)).coerceIn(0.0, 1.0)
            return (if (parent.with) share else 1 - share) * link.length
        }
        val a = parentAt(piece.fromOffset)
        val b = parentAt(piece.toOffset)
        val spanLow = min(a, b)
        val spanHigh = max(a, b)
        if (place.to < spanLow - Slack || place.from > spanHigh + Slack) continue
        val entry = if (along) place.from else place.to
        return if (entry in (spanLow - Slack)..(spanHigh + Slack)) {
            val meters = piece.startMeters + abs(offsetAt(entry) - piece.fromOffset)
            PlaceAhead(meters, inside = first && meters <= Slack && place.from < place.to)
        } else {
            PlaceAhead(piece.startMeters, inside = first)
        }
    }
    return null
}
