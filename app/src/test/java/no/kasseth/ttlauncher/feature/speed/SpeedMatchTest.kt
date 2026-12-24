package no.kasseth.ttlauncher.feature.speed

import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class SpeedMatchTest {
    /** About 111 m per 0.001° of latitude, and 55.6 m per 0.001° of longitude at 60°N. */
    private val lat = 60.0
    private val lon = 10.0

    /** A road running north-south, [eastMeters] east of the car. */
    private fun northSouth(id: Long, kmh: Int, eastMeters: Double): LimitStretch {
        val dLon = eastMeters / 55_600.0
        return LimitStretch(id, kmh, listOf(listOf(GeoPoint(lat - 0.005, lon + dLon), GeoPoint(lat + 0.005, lon + dLon))))
    }

    /** A road running east-west, [northMeters] north of the car. */
    private fun eastWest(id: Long, kmh: Int, northMeters: Double): LimitStretch {
        val dLat = northMeters / 111_200.0
        return LimitStretch(id, kmh, listOf(listOf(GeoPoint(lat + dLat, lon - 0.01), GeoPoint(lat + dLat, lon + 0.01))))
    }

    @Test
    fun nearestRoad() {
        val match = matchLimit(Fix(lat, lon, 5f), listOf(northSouth(1, 80, 3.0), northSouth(2, 60, 30.0)))
        assertEquals(80, (match as Match.Limit).kmh)
        assertEquals(3.0, match.distanceMeters, 0.5)
    }

    @Test
    fun nothingNear() {
        assertEquals(Match.NoRoad, matchLimit(Fix(lat, lon, 5f), listOf(northSouth(1, 80, 60.0))))
    }

    @Test
    fun poorAccuracyReachesFurtherButNotPastFiftyMeters() {
        val road = listOf(northSouth(1, 80, 35.0))
        assertEquals(Match.NoRoad, matchLimit(Fix(lat, lon, 10f), road))
        assertEquals(80, (matchLimit(Fix(lat, lon, 40f), road) as Match.Limit).kmh)
        assertEquals(Match.NoRoad, matchLimit(Fix(lat, lon, 500f), listOf(northSouth(1, 80, 55.0))))
    }

    @Test
    fun rampBesideTheMotorwayIsUnsure() {
        val roads = listOf(northSouth(1, 110, 2.0), northSouth(2, 60, 7.0))
        assertEquals(Match.Unsure, matchLimit(Fix(lat, lon, 5f), roads))
    }

    @Test
    fun passingTheRampKeepsTheLimitOfTheRoadTheCarWasOn() {
        val roads = listOf(northSouth(1, 110, 2.0), northSouth(2, 60, 7.0))
        val onMotorway = matchLimit(Fix(lat, lon, 5f), roads, previous = 110) as Match.Limit
        assertEquals(110, onMotorway.kmh)
        assertEquals(2.0, onMotorway.distanceMeters, 0.5)
        // Coming off the ramp, the ramp's limit is kept even though the motorway is nearer.
        assertEquals(60, (matchLimit(Fix(lat, lon, 5f), roads, previous = 60) as Match.Limit).kmh)
    }

    @Test
    fun aPreviousLimitNoRoadNearHasIsStillUnsure() {
        val roads = listOf(northSouth(1, 110, 2.0), northSouth(2, 60, 7.0))
        assertEquals(Match.Unsure, matchLimit(Fix(lat, lon, 5f), roads, previous = 80))
    }

    @Test
    fun aRampAloneWinsOverThePreviousLimit() {
        val roads = listOf(northSouth(1, 110, 30.0), northSouth(2, 60, 2.0))
        assertEquals(60, (matchLimit(Fix(lat, lon, 5f), roads, previous = 110) as Match.Limit).kmh)
    }

    @Test
    fun parallelRoadWithTheSameLimitIsNotUnsure() {
        val roads = listOf(northSouth(1, 80, 2.0), northSouth(2, 80, 7.0))
        assertEquals(80, (matchLimit(Fix(lat, lon, 5f), roads) as Match.Limit).kmh)
    }

    @Test
    fun headingRulesOutACrossingRoad() {
        // At a crossing: driving north on the 80 road, a 30 road crosses just ahead.
        val roads = listOf(northSouth(1, 80, 4.0), eastWest(2, 30, 2.0))
        assertEquals(Match.Unsure, matchLimit(Fix(lat, lon, 5f), roads))
        assertEquals(80, (matchLimit(Fix(lat, lon, 5f, bearing = 2f), roads) as Match.Limit).kmh)
        assertEquals(80, (matchLimit(Fix(lat, lon, 5f, bearing = 178f), roads) as Match.Limit).kmh)
        assertEquals(30, (matchLimit(Fix(lat, lon, 5f, bearing = 92f), roads) as Match.Limit).kmh)
    }

    /** Like E6 near Oslo: 110 northbound (the line's own direction) and 90 southbound, on one road. */
    private val byDirection = listOf(
        northSouth(1, 110, 3.0).copy(travel = Travel.WITH),
        northSouth(2, 90, 3.0).copy(travel = Travel.AGAINST),
    )

    @Test
    fun headingPicksTheLimitOfItsDirection() {
        assertEquals(110, (matchLimit(Fix(lat, lon, 5f, bearing = 5f), byDirection) as Match.Limit).kmh)
        assertEquals(90, (matchLimit(Fix(lat, lon, 5f, bearing = 185f), byDirection) as Match.Limit).kmh)
    }

    @Test
    fun withoutHeadingTheTwoDirectionsAreUnsure() {
        assertEquals(Match.Unsure, matchLimit(Fix(lat, lon, 5f), byDirection))
    }

    @Test
    fun aOneWayLimitAgainstTheHeadingIsNotOurs() {
        val road = listOf(northSouth(1, 60, 3.0).copy(travel = Travel.WITH))
        assertEquals(Match.NoRoad, matchLimit(Fix(lat, lon, 5f, bearing = 180f), road))
    }

    private val monday8 = LocalDateTime.of(2026, 12, 21, 8, 30)
    private val sunday8 = LocalDateTime.of(2026, 12, 20, 8, 30)

    private fun school() = northSouth(9, 30, 3.0).copy(
        rule = VariableRule.fromNvdb(VariableKind.SCHOOL, "Hverdager u/ lørdag", null, null, "07:00", "17:00"),
    )

    @Test
    fun aSchoolZoneHoldsAtSchoolTimes() {
        val roads = listOf(northSouth(1, 50, 3.0), school())
        val match = matchLimit(Fix(lat, lon, 5f), roads, monday8) as Match.Limit
        assertEquals(30, match.kmh)
        assertEquals(VariableNote(VariableKind.SCHOOL, true), match.variable)
        val sunday = matchLimit(Fix(lat, lon, 5f), roads, sunday8) as Match.Limit
        assertEquals(50, sunday.kmh)
        assertEquals(null, sunday.variable)
    }

    @Test
    fun anEnvironmentalLimitWithoutScheduleOnlyAddsANote() {
        val environment = northSouth(9, 60, 3.0).copy(rule = VariableRule(VariableKind.ENVIRONMENT))
        val match = matchLimit(Fix(lat, lon, 5f), listOf(northSouth(1, 80, 3.0), environment), monday8) as Match.Limit
        assertEquals(80, match.kmh)
        assertEquals(VariableNote(VariableKind.ENVIRONMENT, null), match.variable)
    }

    @Test
    fun aVariableLimitOnAnotherRoadDoesNotCount() {
        val roads = listOf(northSouth(1, 50, 3.0), school().copy(lines = eastWest(9, 30, 15.0).lines))
        val match = matchLimit(Fix(lat, lon, 5f, bearing = 0f), roads, monday8) as Match.Limit
        assertEquals(50, match.kmh)
        assertEquals(null, match.variable)
    }

    @Test
    fun aVariableLimitAloneIsNoRoad() {
        assertEquals(Match.NoRoad, matchLimit(Fix(lat, lon, 5f), listOf(school()), monday8))
    }

    @Test
    fun headingAngleKnowsWhichWay() {
        assertEquals(180.0, headingAngle(10.0, 190.0), 1e-9)
        assertEquals(20.0, headingAngle(350.0, 10.0), 1e-9)
    }

    @Test
    fun roadAngleIgnoresWhichWayTheRoadIsDriven() {
        assertEquals(0.0, roadAngle(10.0, 190.0), 1e-9)
        assertEquals(20.0, roadAngle(350.0, 10.0), 1e-9)
        assertEquals(90.0, roadAngle(0.0, 90.0), 1e-9)
    }
}
