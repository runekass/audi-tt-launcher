package no.kasseth.ttlauncher.feature.road

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import no.kasseth.ttlauncher.feature.speed.Travel

/** The road objects around the car, by the sequence they lie on. */
class RoadObjectIndex(objects: Collection<RoadObject>) {
    private val bySequence: Map<Long, List<RoadObject>> = objects.groupBy { it.sequence }
    private val byId: Map<Long, List<RoadObject>> = objects.groupBy { it.id }

    val isEmpty: Boolean get() = bySequence.isEmpty()

    fun on(sequence: Long): List<RoadObject> = bySequence[sequence].orEmpty()

    /** Every placement of the object [id], such as the pieces of an average speed check. */
    fun withId(id: Long): List<RoadObject> = byId[id].orEmpty()
}

/** An object on the road ahead, [meters] ahead of the car along the road. */
data class ObjectAhead(val obj: RoadObject, val meters: Double)

/**
 * The objects on [pieces] of the road ahead that hold for the way the car drives, nearest first, each once.
 * An object is found on the piece's own sequence or, on a divided road, on its centre line. A stretch, such
 * as wildlife danger, counts where the car enters it.
 */
fun objectsAhead(pieces: List<AheadPiece>, index: RoadObjectIndex): List<ObjectAhead> {
    if (index.isEmpty) return emptyList()
    val found = HashMap<Long, ObjectAhead>()
    fun add(obj: RoadObject, meters: Double) {
        val known = found[obj.id]
        if (known == null || meters < known.meters) found[obj.id] = ObjectAhead(obj, meters)
    }
    for (piece in pieces) {
        val link = piece.link
        // The piece's own sequence: driven forward is the sequence's own way.
        for (obj in index.on(link.sequence)) {
            if (!obj.travel.holdsFor(piece.forward)) continue
            piece.metersTo(obj.entry(piece.forward))?.let { add(obj, it) }
        }
        val parent = link.parent ?: continue
        val alongParent = piece.forward == parent.with
        val low = min(parent.from, parent.to)
        val high = max(parent.from, parent.to)
        if (high <= low) continue
        val lowOffset = min(piece.fromOffset, piece.toOffset)
        val highOffset = max(piece.fromOffset, piece.toOffset)
        for (obj in index.on(parent.sequence)) {
            if (!obj.travel.holdsFor(alongParent)) continue
            val at = obj.entry(alongParent)
            if (at < low || at > high) continue
            val share = (at - low) / (high - low)
            val offset = (if (parent.with) share else 1 - share) * link.length
            if (offset < lowOffset - Slack || offset > highOffset + Slack) continue
            add(obj, piece.startMeters + abs(offset - piece.fromOffset))
        }
    }
    return found.values.sortedBy { it.meters }
}

/** Rounding at a piece's ends must not lose an object placed right on a node. */
private const val Slack = 0.01

/** Whether an object that holds [this] way along its sequence holds for a car driving it [along]. */
internal fun Travel.holdsFor(along: Boolean) = this == Travel.BOTH || (this == Travel.WITH) == along

/** Where a car driving [along] the sequence meets the object: a stretch's near end. */
private fun RoadObject.entry(along: Boolean) = if (along) from else to
