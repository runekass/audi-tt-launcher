package no.kasseth.ttlauncher.feature.traffic

import kotlin.math.PI
import kotlin.math.cos
import no.kasseth.ttlauncher.feature.speed.GeoPoint

/** Made-up places in metres east (x) and north (y) of a point near Vanvikan, for the route tests. */
internal object RouteTestGeometry {
    private const val Lat0 = 63.55
    private const val Lon0 = 10.23
    private val metersPerLat = 6_371_000.0 * PI / 180
    private val metersPerLon = metersPerLat * cos(Lat0 * PI / 180)

    fun p(x: Double, y: Double) = GeoPoint(Lat0 + y / metersPerLat, Lon0 + x / metersPerLon)

    /** A line through [corners], with a point every [step] metres, as Google's and NVDB's lines have. */
    fun line(vararg corners: Pair<Double, Double>, step: Double = 50.0): List<GeoPoint> {
        val out = mutableListOf<GeoPoint>()
        for (i in 0 until corners.size - 1) {
            val (x0, y0) = corners[i]
            val (x1, y1) = corners[i + 1]
            val length = kotlin.math.hypot(x1 - x0, y1 - y0)
            val n = maxOf(1, (length / step).toInt())
            for (k in 0 until n) out += p(x0 + (x1 - x0) * k / n, y0 + (y1 - y0) * k / n)
        }
        val (xe, ye) = corners.last()
        out += p(xe, ye)
        return out
    }

    /** One sequence from position 0 to 1 along [points]. */
    fun sequence(points: List<GeoPoint>) = listOf(ShapePart(0.0, 1.0, points))
}
