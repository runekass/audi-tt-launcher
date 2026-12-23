package no.kasseth.ttlauncher.feature.speed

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

    @Test
    fun roadAngleIgnoresWhichWayTheRoadIsDriven() {
        assertEquals(0.0, roadAngle(10.0, 190.0), 1e-9)
        assertEquals(20.0, roadAngle(350.0, 10.0), 1e-9)
        assertEquals(90.0, roadAngle(0.0, 90.0), 1e-9)
    }
}
