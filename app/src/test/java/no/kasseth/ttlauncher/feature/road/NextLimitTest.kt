package no.kasseth.ttlauncher.feature.road

import java.time.LocalDateTime
import kotlin.math.PI
import kotlin.math.cos
import no.kasseth.ttlauncher.feature.alerts.AlertLevel
import no.kasseth.ttlauncher.feature.alerts.AlertType
import no.kasseth.ttlauncher.feature.speed.GeoPoint
import no.kasseth.ttlauncher.feature.speed.LimitPlacement
import no.kasseth.ttlauncher.feature.speed.LimitStretch
import no.kasseth.ttlauncher.feature.speed.Travel
import no.kasseth.ttlauncher.feature.speed.VariableKind
import no.kasseth.ttlauncher.feature.speed.VariableRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NextLimitTest {
    // A road north in two links of 500 m on sequence 500, and a road 25 m east of it on sequence 600.

    private val lat0 = 59.83
    private val lon0 = 10.84
    private val metersPerLat = 6_371_000.0 * PI / 180
    private val metersPerLon = metersPerLat * cos(lat0 * PI / 180)
    private fun p(x: Double, y: Double) = GeoPoint(lat0 + y / metersPerLat, lon0 + x / metersPerLon)

    private fun link(id: String, sequence: Long, from: Double, to: Double, start: String, end: String, x: Double, y0: Double, y1: Double, parent: ParentPlacement? = null) =
        RoadLink(
            id = id, sequence = sequence, from = from, to = to, startNode = start, endNode = end,
            kind = LinkKind.ROAD, category = RoadCategory.R, road = "Rv 4", street = null,
            points = listOf(p(x, y0), p(x, y1)), parent = parent,
        )

    private val a = link("A", 500, 0.0, 0.5, "n0", "n1", 0.0, 0.0, 500.0)
    private val b = link("B", 500, 0.5, 1.0, "n1", "n2", 0.0, 500.0, 1000.0)
    private val q = link("Q", 600, 0.0, 1.0, "q0", "q1", 25.0, 0.0, 1000.0)
    private val graph = RoadGraph(listOf(a, b, q))

    private fun limit(id: Long, kmh: Int, sequence: Long, from: Double, to: Double, travel: Travel = Travel.BOTH, rule: VariableRule? = null) =
        LimitStretch(id, kmh, listOf(listOf(p(0.0, 0.0), p(0.0, 1.0))), rule = rule, placements = listOf(LimitPlacement(sequence, from, to, travel)))

    /** 80 to 600 m, then 60; the road beside it is 30 all the way. */
    private val eighty = limit(1, 80, 500, 0.0, 0.6)
    private val sixty = limit(2, 60, 500, 0.6, 1.0)
    private val beside = limit(3, 30, 600, 0.0, 1.0)
    private val limits = listOf(eighty, sixty, beside)

    private val monday = LocalDateTime.of(2026, 12, 21, 10, 0)

    private fun on(y: Double, north: Boolean = true, speed: Float = 25f, certainty: Certainty = Certainty.SURE, road: String = "main") = when {
        road == "beside" -> RoadPosition(q, y, north, speed, certainty, 5.0, 0L)
        y < 500 -> RoadPosition(a, y, north, speed, certainty, 5.0, 0L)
        else -> RoadPosition(b, y - 500, north, speed, certainty, 5.0, 0L)
    }

    /** Over the warning speed when 5 km/h over. */
    private val warning: (Int) -> Int = { it + 5 }

    private fun NextLimitPlanner.at(
        position: RoadPosition,
        live: Int?,
        speedKmh: Int? = 90,
        stretches: List<LimitStretch> = limits,
        second: Int = 0,
        kept: Int? = null,
    ): NextLimitPlan {
        val pieces = roadAhead(position, graph, 500.0)
        return update(position, pieces, LimitIndex(stretches), live, speedKmh, warning, second * 1_000L, monday, kept)
    }

    @Test
    fun aDropAheadIsShownWithItsDistanceAndChimesWhenOverTheNewLimit() {
        val alert = NextLimitPlanner().at(on(300.0), live = 80).posts.single()
        assertEquals(AlertType.NEW_LIMIT, alert.type)
        assertEquals(60, alert.limitKmh)
        assertEquals(300, alert.metersAway)
        assertEquals(12, alert.secondsAway)
        assertEquals(AlertLevel.CHIME, alert.wants)
        assertEquals("limit-2-60", alert.key)
    }

    @Test
    fun aDropTheCarIsNotOverOnlyShowsAndARiseNeverSounds() {
        // 54 km/h towards 60: an icon.
        assertEquals(AlertLevel.ICON, NextLimitPlanner().at(on(400.0, speed = 15f), live = 80, speedKmh = 54).posts.single().wants)
        // Southwards from 60 into 80, at 90 km/h: shown, no sound.
        val rise = NextLimitPlanner().at(on(800.0, north = false), live = 60).posts.single()
        assertEquals(80, rise.limitKmh)
        assertEquals(200, rise.metersAway)
        assertEquals(AlertLevel.ICON, rise.wants)
    }

    @Test
    fun onlyWhenItIsWithinFifteenSeconds() {
        // 500 m ahead at 25 m/s is 20 s.
        assertTrue(NextLimitPlanner().at(on(100.0), live = 80).posts.isEmpty())
    }

    @Test
    fun aLimitForTheOtherDirectionDoesNotCount() {
        // Past 600 m it is 60 northwards and 70 southwards.
        val north = limit(2, 60, 500, 0.6, 1.0, Travel.WITH)
        val south = limit(4, 70, 500, 0.6, 1.0, Travel.AGAINST)
        val alert = NextLimitPlanner().at(on(300.0), live = 80, stretches = listOf(eighty, north, south)).posts.single()
        assertEquals(60, alert.limitKmh)
        // Southwards it is 70 where the car is, never 60, and 80 next.
        val southwards = NextLimitPlanner().at(on(900.0, north = false), live = 70, stretches = listOf(eighty, north, south)).posts.single()
        assertEquals(80, southwards.limitKmh)
        assertTrue(NextLimitPlanner().at(on(900.0, north = false), live = 60, stretches = listOf(eighty, north, south)).posts.isEmpty())
    }

    @Test
    fun theRoadBesideNeverCountsEitherWay() {
        // On the main road the 30 beside it is never the next limit, and on the road beside nothing changes.
        assertEquals(60, NextLimitPlanner().at(on(300.0), live = 80).posts.single().limitKmh)
        assertTrue(NextLimitPlanner().at(on(300.0, road = "beside"), live = 30).posts.isEmpty())
    }

    @Test
    fun passingTheChangeEndsTheAlert() {
        val planner = NextLimitPlanner()
        var key: String? = null
        for (second in 0..11) {
            val plan = planner.at(on(300.0 + 25 * second), live = 80, second = second)
            plan.posts.singleOrNull()?.let { key = it.key }
        }
        assertEquals("limit-2-60", key)
        // At 575 m it was 25 m ahead; at 625 m the sign says 60 and the change is behind.
        val after = planner.at(on(625.0), live = 60, second = 13)
        assertEquals(listOf("limit-2-60"), after.passed)
        assertTrue(after.posts.isEmpty())
    }

    @Test
    fun nothingWhenTheSignDisagreesWithTheRoadOrTheRoadIsUnsure() {
        assertTrue(NextLimitPlanner().at(on(300.0), live = 50).posts.isEmpty())
        assertTrue(NextLimitPlanner().at(on(300.0), live = null).posts.isEmpty())
        assertTrue(NextLimitPlanner().at(on(300.0, certainty = Certainty.UNSURE), live = 80).posts.isEmpty())
    }

    @Test
    fun aSureRoadAgreeingWithTheKeptSignStillShowsTheChange() {
        // The sign cannot match the limit on a divided road and keeps 80, as on the way to Ellingsøytunnelen;
        // the road is sure and NVDB has 80 there too.
        assertEquals(60, NextLimitPlanner().at(on(300.0), live = null, kept = 80).posts.single().limitKmh)
        // A kept limit that differs from the road's, or a road that is not sure, shows nothing.
        assertTrue(NextLimitPlanner().at(on(300.0), live = null, kept = 70).posts.isEmpty())
        assertTrue(NextLimitPlanner().at(on(300.0, certainty = Certainty.UNSURE), live = null, kept = 80).posts.isEmpty())
    }

    @Test
    fun inATunnelTheRoadsOwnLimitStandsInForTheSign() {
        val alert = NextLimitPlanner().at(on(300.0, certainty = Certainty.ESTIMATED), live = null).posts.single()
        assertEquals(60, alert.limitKmh)
    }

    @Test
    fun aGapOrAVariableLimitNotKnownOnTheWayShowsNothing() {
        // No limit from 600 to 700 m.
        val gap = listOf(eighty, limit(2, 60, 500, 0.7, 1.0))
        assertTrue(NextLimitPlanner().at(on(300.0), live = 80, stretches = gap).posts.isEmpty())
        // A 50 that may hold from 500 m, on bad-air days: what comes first cannot be known.
        val bad = limit(5, 50, 500, 0.5, 0.6, rule = VariableRule.fromNvdb(VariableKind.ENVIRONMENT, null, null, null, null, null))
        assertTrue(NextLimitPlanner().at(on(300.0), live = 80, stretches = limits + bad).posts.isEmpty())
    }

    @Test
    fun aSchoolLimitInForceIsTheNextLimit() {
        // A 30 by a school from 450 m, weekdays 07-17; Monday at 10.
        val school = limit(6, 30, 500, 0.45, 0.55, rule = VariableRule.fromNvdb(VariableKind.SCHOOL, "Hverdager u/ lørdag", null, null, "07:00", "17:00"))
        val alert = NextLimitPlanner().at(on(300.0), live = 80, stretches = limits + school).posts.single()
        assertEquals(30, alert.limitKmh)
        assertEquals(150, alert.metersAway)
    }

    @Test
    fun aLimitOnTheCentreLineCountsForItsCarriageway() {
        // A carriageway northwards over the first half of centre line 700; the limit there holds northwards (odd lanes).
        val carriageway = link("C", 800, 0.0, 1.0, "c0", "c1", 50.0, 0.0, 1000.0, ParentPlacement(700, 0.0, 1.0, with = true))
        val roads = RoadGraph(listOf(carriageway))
        val stretches = listOf(limit(7, 90, 700, 0.0, 0.5, Travel.WITH), limit(8, 70, 700, 0.5, 1.0, Travel.WITH), limit(9, 110, 700, 0.5, 1.0, Travel.AGAINST))
        val position = RoadPosition(carriageway, 300.0, true, 25f, Certainty.SURE, 5.0, 0L)
        val plan = NextLimitPlanner().update(position, roadAhead(position, roads, 500.0), LimitIndex(stretches), 90, 90, warning, 0L, monday)
        assertEquals(70, plan.posts.single().limitKmh)
        assertEquals(200, plan.posts.single().metersAway)
    }
}
