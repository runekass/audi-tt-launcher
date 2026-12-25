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
     * straightest when there are several. Links that are one-way against the car are no way on, such as the
     * other carriageway where a road becomes divided. Past a ramp that leaves a road, the road itself is
     * taken as the way on. Null at a dead end, and where two ways are about as likely, since without a route
     * the launcher cannot know which the driver takes. Returns the link and the way along it.
     */
    fun next(link: RoadLink, forward: Boolean): Pair<RoadLink, Boolean>? {
        val node = link.exitNode(forward)
        val heading = if (forward) link.bearingAt(link.length) else (link.bearingAt(0.0) + 180) % 360
        val options = at(node, except = link).map { other ->
            val otherForward = other.startNode == node
            val leaving = if (otherForward) other.bearingAt(0.0) else (other.bearingAt(other.length) + 180) % 360
            Triple(other, otherForward, headingAngle(heading, leaving))
        }.filter { it.first.allows(it.second) }.sortedBy { it.third }
        val best = options.firstOrNull() ?: return null
        val likely = options.filter { it.third - best.third < ClearBranchDegrees }
        val way = likely.singleOrNull()
            ?: likely.filter { it.first.kind != LinkKind.RAMP }.singleOrNull()
                ?.takeIf { link.kind == LinkKind.ROAD && it.first.kind == LinkKind.ROAD }
            ?: return null
        return way.first to way.second
    }

    /**
     * The nodes at most [meters] along the links from [starts], with the starts; only as a car may drive
     * them, or in [anyWay] to find what lies near.
     */
    fun nodesWithin(starts: Collection<String>, meters: Double, anyWay: Boolean = false): Set<String> {
        val left = HashMap<String, Double>()
        val queue = ArrayDeque<String>()
        starts.forEach { left[it] = meters; queue += it }
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            val room = left.getValue(node)
            byNode[node].orEmpty().forEach { link ->
                val other = if (link.startNode == node) link.endNode else link.startNode
                val after = room - link.length
                if (after >= 0 && (anyWay || link.allows(link.startNode == node)) && after > (left[other] ?: -1.0)) {
                    left[other] = after
                    queue += other
                }
            }
        }
        return left.keys
    }
}
