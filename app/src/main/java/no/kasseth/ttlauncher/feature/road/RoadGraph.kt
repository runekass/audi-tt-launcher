package no.kasseth.ttlauncher.feature.road

import no.kasseth.ttlauncher.feature.speed.headingAngle

/** Where roads meet and more than one goes on, a branch counts as straight on only when the others turn this much more. */
const val ClearBranchDegrees = 30.0

/** The links near the car, with the links meeting at each node. */
class RoadGraph(links: Collection<RoadLink>) {
    val links: List<RoadLink> = links.distinctBy { it.id }
    private val byNode: Map<String, List<RoadLink>> = buildMap<String, MutableList<RoadLink>> {
        this@RoadGraph.links.forEach { link ->
            getOrPut(link.startNode) { mutableListOf() } += link
            if (link.endNode != link.startNode) getOrPut(link.endNode) { mutableListOf() } += link
        }
    }

    /** The links at [node], other than [except]. */
    fun at(node: String, except: RoadLink? = null): List<RoadLink> = byNode[node].orEmpty().filter { it.id != except?.id }

    /**
     * Where a car leaving [link] driving [forward] goes on: the only link, or the one that is clearly
     * straightest when there are several. Null at a dead end, and where two ways are about as likely, since
     * without a route the launcher cannot know which the driver takes. Returns the link and the way along it.
     */
    fun next(link: RoadLink, forward: Boolean): Pair<RoadLink, Boolean>? {
        val node = link.exitNode(forward)
        val heading = if (forward) link.bearingAt(link.length) else (link.bearingAt(0.0) + 180) % 360
        val options = at(node, except = link).map { other ->
            val otherForward = other.startNode == node
            val leaving = if (otherForward) other.bearingAt(0.0) else (other.bearingAt(other.length) + 180) % 360
            Triple(other, otherForward, headingAngle(heading, leaving))
        }.sortedBy { it.third }
        val best = options.firstOrNull() ?: return null
        val second = options.getOrNull(1)
        if (second != null && second.third - best.third < ClearBranchDegrees) return null
        return best.first to best.second
    }
}
