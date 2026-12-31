package no.kasseth.ttlauncher.feature.maps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

class SmoothPositionTest {
    private val lat0 = 60.0
    private val lon0 = 10.0
    private val frame = 1000.0 / 60

    /** A point [east] and [north] metres from the start. */
    private fun at(east: Double, north: Double) =
        lat0 + north / 111_320.0 to lon0 + east / (111_320.0 * cos(Math.toRadians(lat0)))

    private fun fix(
        t: Long, east: Double, north: Double, speed: Float?, bearing: Float?, accuracy: Float = 5f,
        bearingAccuracy: Float? = 5f, speedAccuracy: Float = 0.5f,
    ): DrawFix {
        val (lat, lon) = at(east, north)
        return DrawFix(t, lat, lon, accuracy, speed, speedAccuracy, bearing, bearingAccuracy)
    }

    /**
     * 16 m/s north with a fix every second arriving 100 ms late, the fix at 5 s made by [odd]; the drawn
     * northward positions of every frame from 1 s to 9 s.
     */
    private fun steadyWithOddFix(odd: (Long, Double) -> DrawFix): List<Double> {
        val s = SmoothPosition()
        val norths = mutableListOf<Double>()
        var next = 0L
        var i = 0
        while (i * frame <= 9_000) {
            val now = (i * frame).toLong()
            while (next * 1000 + 100 <= now) {
                val t = next * 1000
                s.update(if (next == 5L) odd(t, 16.0 * next) else fix(t, 0.0, 16.0 * next, 16f, 0f), now)
                next++
            }
            if (now >= 1_000) norths += meters(s.at(now)!!).second
            i++
        }
        return norths
    }

    private fun meters(p: DrawnPosition): Pair<Double, Double> = metersBetween(lat0, lon0, p.lat, p.lon)

    /** The car's way: where it truly is at a time, its speed and heading. */
    private class Way(val place: (Double) -> Pair<Double, Double>, val speed: (Double) -> Double, val heading: (Double) -> Double)

    private class Frame(val t: Long, val drawn: DrawnPosition, val east: Double, val north: Double, val trueEast: Double, val trueNorth: Double)

    /**
     * Plays [way] for [seconds]: a fix every second (except those [skip] leaves out), each arriving [lateMillis]
     * after it was taken, and the drawing asked for every frame.
     */
    private fun play(way: Way, seconds: Double, skip: (Int) -> Boolean = { false }, lateMillis: Long = 0): List<Frame> {
        val s = SmoothPosition()
        val frames = mutableListOf<Frame>()
        val pending = ArrayDeque<DrawFix>()
        var nextFix = 0
        var i = 0
        while (i * frame <= seconds * 1000) {
            val now = (i * frame).toLong()
            while (nextFix * 1000L <= now) {
                if (!skip(nextFix)) {
                    val t = nextFix.toDouble()
                    val (e, n) = way.place(t)
                    pending += fix(nextFix * 1000L, e, n, way.speed(t).toFloat(), way.heading(t).toFloat())
                }
                nextFix++
            }
            while (pending.isNotEmpty() && pending.first().timeMillis + lateMillis <= now) s.update(pending.removeFirst(), now)
            s.at(now)?.let { p ->
                val (e, n) = meters(p)
                val (te, tn) = way.place(now / 1000.0)
                frames += Frame(now, p, e, n, te, tn)
            }
            i++
        }
        return frames
    }

    private fun steps(frames: List<Frame>) = frames.zipWithNext { a, b -> hypot(b.east - a.east, b.north - a.north) }

    private fun straightNorth(mps: Double) = Way({ t -> 0.0 to mps * t }, { mps }, { 0.0 })

    @Test
    fun `at a steady speed the car glides, every frame a step close to the real one, never standing still`() {
        for (kmh in listOf(50.0, 80.0)) {
            val mps = kmh / 3.6
            val frames = play(straightNorth(mps), 20.0).filter { it.t > 2_000 }
            val real = mps * frame / 1000
            steps(frames).forEach { step ->
                assertTrue("$kmh km/h: step $step, real $real", step > real * 0.9 && step < real * 1.1)
            }
            frames.forEach { assertTrue("$kmh km/h behind or ahead", abs(it.north - it.trueNorth) < 1.0) }
        }
    }

    @Test
    fun `braking to a stop, never backwards, stops where the car stops, then still`() {
        // 80 km/h, braking at 3 m/s² from 2 s until it stands.
        val v0 = 80 / 3.6
        val brake = 3.0
        val stopsAt = 2 + v0 / brake
        val way = Way(
            { t ->
                val n = when {
                    t <= 2 -> v0 * t
                    t <= stopsAt -> v0 * 2 + v0 * (t - 2) - brake * (t - 2) * (t - 2) / 2
                    else -> v0 * 2 + v0 * v0 / (2 * brake)
                }
                0.0 to n
            },
            { t -> if (t <= 2) v0 else maxOf(0.0, v0 - brake * (t - 2)) },
            { 0.0 },
        )
        val frames = play(way, stopsAt + 6)
        frames.zipWithNext { a, b -> assertTrue("backwards at ${b.t}: ${b.north - a.north}", b.north >= a.north - 0.01) }
        val end = frames.last()
        assertEquals(end.trueNorth, end.north, 1.0)
        // The last two seconds without a single move.
        val still = frames.filter { it.t > (stopsAt + 4) * 1000 }
        assertTrue(still.all { it.north == still.first().north && it.east == still.first().east })
    }

    @Test
    fun `in a bend the car keeps to the road and turns smoothly`() {
        // 50 km/h round a bend of 60 m radius, to the right.
        val mps = 50 / 3.6
        val r = 60.0
        val way = Way(
            { t -> val a = mps * t / r; r * (1 - cos(a)) to r * sin(a) },
            { mps },
            { t -> Math.toDegrees(mps * t / r).mod(360.0) },
        )
        val frames = play(way, 12.0).filter { it.t > 2_000 }
        val real = mps * frame / 1000
        frames.forEach { assertTrue("off the road by ${hypot(it.east - it.trueEast, it.north - it.trueNorth)} at ${it.t}", hypot(it.east - it.trueEast, it.north - it.trueNorth) < 1.5) }
        steps(frames).forEach { assertTrue("step $it", it < real * 1.3 && it > real * 0.7) }
        // The heading turns a little every frame, never back.
        frames.zipWithNext { a, b -> assertTrue(shortestTurn(a.drawn.heading!!.toDouble(), b.drawn.heading!!.toDouble()) in 0.0..2.0) }
    }

    @Test
    fun `a missing fix, the car goes on without stopping or jumping`() {
        val mps = 80 / 3.6
        val frames = play(straightNorth(mps), 12.0, skip = { it == 6 }).filter { it.t > 2_000 }
        val real = mps * frame / 1000
        steps(frames).forEach { assertTrue("step $it", it > real * 0.9 && it < real * 1.1) }
    }

    @Test
    fun `a late fix is blended in, not jumped to`() {
        val mps = 80 / 3.6
        val frames = play(straightNorth(mps), 12.0, lateMillis = 400).filter { it.t > 2_000 }
        val real = mps * frame / 1000
        steps(frames).forEach { assertTrue("step $it", it > real * 0.9 && it < real * 1.1) }
        frames.forEach { assertTrue(abs(it.north - it.trueNorth) < 1.0) }
    }

    @Test
    fun `in a tunnel the car is carried on for 2 s, slows to a stop, and is moved straight out at the end`() {
        val mps = 80 / 3.6
        val s = SmoothPosition()
        for (t in 0..5) s.update(fix(t * 1000L, 0.0, mps * t, mps.toFloat(), 0f), t * 1000L)
        val (_, atLast) = meters(s.at(5_000)!!)
        val past = (5_000..12_000 step 16).map { s.at(it.toLong())!! }
        val norths = past.map { meters(it).second }
        // Carried on for 2 s at the speed, then slowing over 1 s: 2.5 seconds' way in all, and then still.
        assertEquals(atLast + mps * 2.5, norths.last(), 0.5)
        assertTrue(norths.zipWithNext().all { (a, b) -> b >= a })
        assertFalse(s.moving(8_100))
        assertTrue(s.moving(6_000))
        // Out of the tunnel 20 s later, 440 m on: straight there.
        val out = 25_000L
        s.update(fix(out, 0.0, mps * 25, mps.toFloat(), 0f), out)
        assertEquals(mps * 25, meters(s.at(out)!!).second, 0.01)
    }

    @Test
    fun `standing still, the car stays where it is while the fix wanders`() {
        val s = SmoothPosition()
        val wander = listOf(0.0 to 0.0, 2.0 to -1.5, -2.5 to 1.0, 1.0 to 3.0, -1.0 to -2.0)
        wander.forEachIndexed { i, (e, n) -> s.update(fix(i * 1000L, e, n, 0f, null, bearingAccuracy = null), i * 1000L) }
        val p = s.at(4_500)!!
        assertEquals(0.0, meters(p).first, 0.01)
        assertEquals(0.0, meters(p).second, 0.01)
        assertFalse(s.moving(4_500))
    }

    @Test
    fun `without a speed, or with a poor heading, it does not carry on past the fix`() {
        for (f in listOf(
            fix(1_000, 0.0, 20.0, null, 0f),
            fix(1_000, 0.0, 20.0, 20f, null),
            fix(1_000, 0.0, 20.0, 20f, 0f, bearingAccuracy = 60f),
            fix(1_000, 0.0, 20.0, 20f, 0f, accuracy = 80f),
        )) {
            val s = SmoothPosition()
            s.update(fix(0, 0.0, 0.0, null, null), 0)
            s.update(f, 1_000)
            // Blended over a second to the fix, then no further.
            assertEquals("$f", 20.0, meters(s.at(2_000)!!).second, 0.01)
            assertEquals("$f", 20.0, meters(s.at(3_500)!!).second, 0.01)
        }
    }

    @Test
    fun `a speed 3 to 5 m per s unsure, as the head unit gives at 60 km per h, is still carried on`() {
        // Rune's drive on 2026-12-31: up to 3.9 m/s unsure while moving, so the car stuttered each time.
        val norths = steadyWithOddFix { t, n -> fix(t, 0.0, n, 16f, 0f, speedAccuracy = 3.9f) }
        val real = 16.0 * frame / 1000
        norths.zipWithNext { a, b -> assertTrue("step ${b - a}, real $real", b - a in real * 0.9..real * 1.1) }
    }

    @Test
    fun `a fix that is not carried on while driving does not pull the car back along its way`() {
        // A heading too unsure to carry on: the car waits for the next fix, it never slides backwards.
        val norths = steadyWithOddFix { t, n -> fix(t, 0.0, n, 16f, 0f, bearingAccuracy = 40f) }
        norths.zipWithNext { a, b -> assertTrue("went back ${a - b} m", b - a >= -0.001) }
        // And it is on the way again after the next fix.
        assertEquals(16.0 * 9, norths.last(), 1.5)
    }

    @Test
    fun `slowing below 3 m per s, the car is not pulled back to the fix either`() {
        val norths = steadyWithOddFix { t, n -> fix(t, 0.0, n, 2.5f, 0f) }
        norths.zipWithNext { a, b -> assertTrue("went back ${a - b} m", b - a >= -0.001) }
    }

    @Test
    fun `a fix over 100 m from where the car is drawn is moved to straight away`() {
        val s = SmoothPosition()
        s.update(fix(0, 0.0, 0.0, 20f, 0f), 0)
        s.update(fix(1_000, 150.0, 20.0, 20f, 0f), 1_000)
        assertEquals(150.0, meters(s.at(1_000)!!).first, 0.01)
    }

    @Test
    fun `a small error is blended in over about a second, not jumped`() {
        val s = SmoothPosition()
        s.update(fix(0, 0.0, 0.0, null, null), 0)
        s.update(fix(1_000, 10.0, 0.0, null, null), 1_000)
        assertEquals(0.0, meters(s.at(1_000)!!).first, 0.01)
        val half = meters(s.at(1_500)!!).first
        assertTrue(half in 3.0..7.0)
        assertEquals(10.0, meters(s.at(2_000)!!).first, 0.01)
    }

    @Test
    fun `the heading turns the short way round, through north`() {
        val s = SmoothPosition()
        s.update(fix(0, 0.0, 0.0, 20f, 350f), 0)
        s.update(fix(1_000, 0.0, 20.0, 20f, 10f), 1_000)
        val headings = (1_000..2_000 step 16).map { s.at(it.toLong())!!.heading!! }
        // From 350 through north; it goes on turning a little with the bend, never round by the south.
        assertTrue(headings.all { it >= 340f || it <= 40f })
        headings.zipWithNext { a, b -> assertTrue(shortestTurn(a.toDouble(), b.toDouble()) in 0.0..3.0) }
        assertNotNull(headings.firstOrNull { it in 0f..5f })
    }

    @Test
    fun `the car is grey when its fix is old or rough`() {
        assertTrue(markerFresh(900, 5f))
        // One fix missing is not enough.
        assertTrue(markerFresh(2_100, 5f))
        assertFalse(markerFresh(4_100, 5f))
        assertFalse(markerFresh(500, UNCERTAIN_METERS + 1))
        assertFalse(markerFresh(500, null))
        assertFalse(markerFresh(null, 5f))
    }

    @Test
    fun `an older fix than the last is ignored, and nothing is drawn before the first`() {
        val s = SmoothPosition()
        assertEquals(null, s.at(0))
        s.update(fix(2_000, 0.0, 0.0, null, null), 2_000)
        s.update(fix(1_000, 50.0, 0.0, null, null), 2_100)
        assertEquals(0.0, meters(s.at(3_000)!!).first, 0.01)
    }
}
