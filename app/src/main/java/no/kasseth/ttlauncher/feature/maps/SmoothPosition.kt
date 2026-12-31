package no.kasseth.ttlauncher.feature.maps

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/*
 * The car's position for drawing the map only: the GPS gives one fix a second, and the map that jumped to each
 * one, or eased to a stop before the next, did not glide. Between fixes this goes on with the fix's speed,
 * heading and the bend it is in, for at most CarryMillis, then slows to a stop; a new fix is blended in over
 * BlendMillis, so it never jumps. The speed sign, alerts and trips keep the real fixes.
 * Times are elapsed-realtime milliseconds; headings degrees clockwise from north.
 */

/** A fix from the road tracker, as much of it as drawing needs. */
data class DrawFix(
    val timeMillis: Long,
    val lat: Double,
    val lon: Double,
    val accuracyMeters: Float?,
    val speedMps: Float?,
    val speedAccuracyMps: Float?,
    val bearing: Float?,
    val bearingAccuracy: Float?,
)

/** Where to draw the car and which way it points; the heading is null until one is known. */
data class DrawnPosition(val lat: Double, val lon: Double, val heading: Float?)

/** A new fix is blended in over this long. */
const val BlendMillis = 1_000L
/** The longest the car is carried on past its last fix... */
const val CarryMillis = 2_000L
/** ...after which it slows to a stop over this long. */
const val StopMillis = 1_000L
/** A fix further than this from where the car is drawn is moved to straight away. */
const val SnapMeters = 100.0
/** A fix after this long without one is moved to straight away. */
const val GapMillis = 5_000L
/** Below this the car stands still. */
const val StillMps = 1f
/** A still car stays where it is drawn while the fixes wander this little. */
const val StillHoldMeters = 10.0
/** Speeds less sure than this are not carried on; the head unit gives up to 3.9 m/s at 60 km/h. */
const val SpeedAccuracyMps = 5f
/** The sharpest bend carried on, as one over its radius in metres. */
private const val MaxCurvature = 1.0 / 20.0
/** The strongest braking and acceleration carried on, m/s². */
private const val MaxBraking = 8.0
private const val MaxAcceleration = 4.0

private const val MetersPerDegree = 111_320.0

/** How the car moves from its anchor: speed, change of speed, heading and bend; zero speed is still. */
private data class Motion(val speed: Double, val acceleration: Double, val heading: Double, val curvature: Double)

class SmoothPosition {
    // The point the car is carried on from, the time of its fix, and how it moves from there.
    private var anchorLat = 0.0
    private var anchorLon = 0.0
    private var anchorTime = 0L
    private var motion: Motion? = null
    private var last: DrawFix? = null
    // The heading kept while the car is slow, so the map does not spin.
    private var heldHeading: Double? = null
    // What is left of the jump from the drawn place to the new fix, in metres east and north, and degrees.
    private var offsetEast = 0.0
    private var offsetNorth = 0.0
    private var offsetHeading = 0.0
    private var blendStart = 0L
    private var started = false

    /** Takes a [fix] arriving at [nowMillis]; an older fix than the last is ignored. */
    fun update(fix: DrawFix, nowMillis: Long) {
        val previous = last
        if (previous != null && fix.timeMillis <= previous.timeMillis) return
        val drawn = if (started) at(nowMillis) else null
        val wasCarried = motion != null
        val moves = carries(fix)
        // Kept while the car is slow or the bearing poor, so the map does not spin.
        val heading = cameraHeading(heldHeading?.toFloat(), fix.bearing, fix.speedMps, fix.bearingAccuracy)?.toDouble()
        val newMotion = if (moves) {
            Motion(fix.speedMps!!.toDouble(), accelerationOf(previous, fix), heading!!, curvatureOf(previous, fix))
        } else {
            null
        }
        last = fix
        heldHeading = heading
        val still = (fix.speedMps ?: 0f) < StillMps
        val gap = previous == null || fix.timeMillis - previous.timeMillis > GapMillis
        if (drawn == null || gap) {
            anchorAt(fix.lat, fix.lon, fix.timeMillis, newMotion)
            clearOffset(nowMillis)
            return
        }
        // Where the new fix says the car is now, and how far that is from where it is drawn.
        anchorAt(fix.lat, fix.lon, fix.timeMillis, newMotion)
        val predicted = carried(nowMillis)
        val (east, north) = metersBetween(predicted.lat, predicted.lon, drawn.lat, drawn.lon)
        val error = hypot(east, north)
        when {
            error > SnapMeters -> clearOffset(nowMillis)
            // Standing still with the fix wandering a little: the car stays where it is drawn.
            still && newMotion == null && error <= StillHoldMeters -> {
                anchorAt(drawn.lat, drawn.lon, nowMillis, null)
                clearOffset(nowMillis)
            }
            else -> {
                var e = east
                var n = north
                // Carried on until now, but not from this fix: the car waits where it is drawn along its way
                // for the next fix rather than sliding back to this one, which is already behind it.
                val h = drawn.heading
                if (wasCarried && newMotion == null && h != null) {
                    val ue = sin(Math.toRadians(h.toDouble()))
                    val un = cos(Math.toRadians(h.toDouble()))
                    val ahead = e * ue + n * un
                    if (ahead > 0) {
                        anchorLat += ahead * un / MetersPerDegree
                        anchorLon += ahead * ue / (MetersPerDegree * cos(Math.toRadians(anchorLat)))
                        e -= ahead * ue
                        n -= ahead * un
                    }
                }
                offsetEast = e
                offsetNorth = n
                offsetHeading = if (drawn.heading != null && predicted.heading != null) {
                    shortestTurn(predicted.heading.toDouble(), drawn.heading.toDouble())
                } else {
                    0.0
                }
                blendStart = nowMillis
            }
        }
    }

    /** Where to draw the car at [nowMillis], or null before the first fix. */
    fun at(nowMillis: Long): DrawnPosition? {
        if (!started) return null
        val p = carried(nowMillis)
        val k = 1.0 - smoothStep((nowMillis - blendStart) / BlendMillis.toDouble())
        if (k <= 0.0) return p
        val lat = p.lat + offsetNorth * k / MetersPerDegree
        val lon = p.lon + offsetEast * k / (MetersPerDegree * cos(Math.toRadians(p.lat)))
        val heading = p.heading?.let { (it + offsetHeading * k).mod(360.0).toFloat() }
        return DrawnPosition(lat, lon, heading)
    }

    /** Whether the drawn position still changes after [nowMillis]; when not, the map need not be redrawn. */
    fun moving(nowMillis: Long): Boolean {
        if (!started) return false
        if (nowMillis - blendStart < BlendMillis) return true
        val m = motion ?: return false
        val e = nowMillis - anchorTime
        return e < CarryMillis + StopMillis && speedAfter(m, e / 1000.0) > 0.0
    }

    /** The age of the last fix at [nowMillis], or null before the first. */
    fun ageMillis(nowMillis: Long): Long? = last?.let { nowMillis - it.timeMillis }

    /** The last fix's accuracy, or null. */
    val accuracyMeters: Float? get() = last?.accuracyMeters

    private fun anchorAt(lat: Double, lon: Double, time: Long, m: Motion?) {
        anchorLat = lat
        anchorLon = lon
        anchorTime = time
        motion = m
        started = true
    }

    private fun clearOffset(now: Long) {
        offsetEast = 0.0
        offsetNorth = 0.0
        offsetHeading = 0.0
        blendStart = now - BlendMillis
    }

    /** The anchor carried on to [now] along its motion, without the blend. */
    private fun carried(now: Long): DrawnPosition {
        val m = motion ?: return DrawnPosition(anchorLat, anchorLon, heldHeading?.toFloat())
        val d = travelled(m, max(0L, now - anchorTime) / 1000.0)
        val h0 = Math.toRadians(m.heading)
        val turn = m.curvature * d
        val (east, north) = if (abs(turn) < 1e-6) {
            d * sin(h0) to d * cos(h0)
        } else {
            (cos(h0) - cos(h0 + turn)) / m.curvature to (sin(h0 + turn) - sin(h0)) / m.curvature
        }
        val lat = anchorLat + north / MetersPerDegree
        val lon = anchorLon + east / (MetersPerDegree * cos(Math.toRadians(anchorLat)))
        return DrawnPosition(lat, lon, (m.heading + Math.toDegrees(turn)).mod(360.0).toFloat())
    }
}

/**
 * Whether the car is drawn in the theme's colour: the last fix [ageMillis] old is at most a second past the
 * carry and its slowing down, so one missing fix does not grey it, and no rougher than [UNCERTAIN_METERS].
 */
fun markerFresh(ageMillis: Long?, accuracyMeters: Float?): Boolean =
    ageMillis != null && ageMillis <= CarryMillis + StopMillis + 1_000 &&
        accuracyMeters != null && accuracyMeters <= UNCERTAIN_METERS

/** Whether [fix] has a speed and heading good enough to carry the car on with. */
private fun carries(fix: DrawFix): Boolean {
    val speed = fix.speedMps ?: return false
    if (speed < HeadingFromSpeedMps) return false
    if (fix.speedAccuracyMps != null && fix.speedAccuracyMps > SpeedAccuracyMps) return false
    if (fix.accuracyMeters == null || fix.accuracyMeters > UNCERTAIN_METERS) return false
    return headingTrusted(fix)
}

private fun headingTrusted(fix: DrawFix): Boolean =
    fix.bearing != null && fix.speedMps != null && fix.speedMps >= HeadingFromSpeedMps &&
        (fix.bearingAccuracy == null || fix.bearingAccuracy <= HeadingAccuracyDegrees)

/** The change of speed from the fix before, when both are close and moving. */
private fun accelerationOf(previous: DrawFix?, fix: DrawFix): Double {
    val v0 = previous?.speedMps ?: return 0.0
    val v1 = fix.speedMps ?: return 0.0
    val dt = (fix.timeMillis - previous.timeMillis) / 1000.0
    if (dt <= 0.0 || dt > 3.0) return 0.0
    return ((v1 - v0) / dt).coerceIn(-MaxBraking, MaxAcceleration)
}

/** The bend: the turn of the heading over the way driven since the fix before, when both are trusted. */
private fun curvatureOf(previous: DrawFix?, fix: DrawFix): Double {
    if (previous == null || !headingTrusted(previous) || !headingTrusted(fix)) return 0.0
    val dt = (fix.timeMillis - previous.timeMillis) / 1000.0
    if (dt <= 0.0 || dt > 3.0) return 0.0
    val way = (previous.speedMps!! + fix.speedMps!!) / 2.0 * dt
    if (way < 1.0) return 0.0
    val turn = Math.toRadians(shortestTurn(previous.bearing!!.toDouble(), fix.bearing!!.toDouble()))
    return (turn / way).coerceIn(-MaxCurvature, MaxCurvature)
}

/** The speed [t] seconds after the anchor: changing as it did, then, after the carry, slowing to a stop. */
private fun speedAfter(m: Motion, t: Double): Double {
    val carry = CarryMillis / 1000.0
    val stop = StopMillis / 1000.0
    val atCarry = max(0.0, m.speed + m.acceleration * carry)
    return if (t <= carry) max(0.0, m.speed + m.acceleration * t) else max(0.0, atCarry * (1 - (t - carry) / stop))
}

/** How far the car has gone [t] seconds after the anchor, by [speedAfter]. */
private fun travelled(m: Motion, t: Double): Double {
    val carry = CarryMillis / 1000.0
    val stop = StopMillis / 1000.0
    // Up to the carry's end, or until braking has stopped the car.
    val stopsAt = if (m.acceleration < 0) m.speed / -m.acceleration else Double.MAX_VALUE
    val first = min(t, min(carry, stopsAt))
    var d = m.speed * first + m.acceleration * first * first / 2
    if (t > carry && stopsAt > carry) {
        val vc = m.speed + m.acceleration * carry
        val s = min(t - carry, stop)
        d += vc * s - vc * s * s / (2 * stop)
    }
    return d
}

/** 0 at 0, 1 at 1 and beyond, starting and ending gently. */
private fun smoothStep(x: Double): Double {
    val t = x.coerceIn(0.0, 1.0)
    return t * t * (3 - 2 * t)
}

/** The turn from [from] to [to] the short way round, in degrees from -180 to 180. */
fun shortestTurn(from: Double, to: Double): Double = ((to - from).mod(360.0) + 540.0).mod(360.0) - 180.0

/** Metres east and north from the first point to the second. */
fun metersBetween(lat0: Double, lon0: Double, lat1: Double, lon1: Double): Pair<Double, Double> =
    (lon1 - lon0) * MetersPerDegree * cos(Math.toRadians((lat0 + lat1) / 2)) to (lat1 - lat0) * MetersPerDegree
