package no.kasseth.ttlauncher.feature.traffic

/** After Google asks for a new route because the car left the old one, a route change this soon is not told. */
const val OffRouteQuietMillis = 30_000L

/** A new route is told at most this often. */
const val RouteToldEveryMillis = 60_000L

/** "New route, arrival 17:12" is shown this long, with a chime. */
const val RouteChangeShowMillis = 8_000L

/** A new route that stays this near the old one all the way is the same road, with new traffic only. */
private const val SameRouteMeters = 30.0

/** The new route is compared with the old one this often. */
private const val SameRouteStepMeters = 100.0

/**
 * Decides when a change of Google's route is told: never the first route of a guidance session, nor one
 * that came because the car left the route (Google asks for it first), nor one within a minute of the last
 * told, nor a route that follows the old one all the way, nor a route cleared. Google gives no reason, so
 * the rule only says whether; a reason is shown only when a road message on the old route explains it.
 */
class RouteChangeRule {
    private var session: Int? = null
    private var offRouteAt: Long? = null
    private var toldAt: Long? = null

    /** Google asked for a new route because the car left the route. */
    fun offRoute(elapsed: Long) {
        offRouteAt = elapsed
    }

    /**
     * Whether to tell the change to [route] in guidance session [guidanceSession], at [elapsed]. [old] is the
     * route before, with the car [oldAlong] metres along it; null when there was none.
     */
    fun tell(elapsed: Long, guidanceSession: Int, route: RouteLine?, old: RouteLine?, oldAlong: Double): Boolean {
        if (route == null || route.points.size < 2) return false
        if (guidanceSession != session) {
            // The first route of this session.
            session = guidanceSession
            return false
        }
        val off = offRouteAt
        if (off != null && elapsed - off in 0..OffRouteQuietMillis) return false
        if (old != null && follows(route, old, oldAlong)) return false
        val told = toldAt
        if (told != null && elapsed - told in 0 until RouteToldEveryMillis) return false
        toldAt = elapsed
        return true
    }
}

/** Whether [route] stays within [SameRouteMeters] of [old] ahead of [oldAlong] all the way. */
internal fun follows(route: RouteLine, old: RouteLine, oldAlong: Double): Boolean {
    var along = 0.0
    var last = oldAlong - SameRouteMeters * 4
    while (along <= route.length) {
        val hit = old.locate(route.pointAt(along), SameRouteMeters, after = last) ?: return false
        if (hit.along < last) return false
        last = hit.along - SameRouteMeters
        along += SameRouteStepMeters
    }
    return old.locate(route.pointAt(route.length), SameRouteMeters, after = last) != null
}
