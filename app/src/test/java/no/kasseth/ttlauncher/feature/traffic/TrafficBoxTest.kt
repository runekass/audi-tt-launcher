package no.kasseth.ttlauncher.feature.traffic

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrafficBoxTest {
    private val metersPerDegree = 6_371_000.0 * PI / 180

    /** The point [meters] from [lat], [lon] towards [bearing]; east–west measured at the new latitude, the stricter. */
    private fun away(lat: Double, lon: Double, meters: Double, bearing: Double): Pair<Double, Double> {
        val rad = bearing * PI / 180
        val newLat = lat + meters * cos(rad) / metersPerDegree
        val newLon = lon + meters * sin(rad) / (metersPerDegree * cos(newLat * PI / 180))
        return newLat to newLon
    }

    private fun assertReaches(lat: Double, lon: Double) {
        val box = trafficBox(lat, lon)
        assertTrue("reach ${box.reachMeters(lat, lon)}", box.reachMeters(lat, lon) >= BoxReachMeters)
        assertFalse(needsNewBox(box, lat, lon))
        for (bearing in 0 until 360 step 5) {
            val (a, b) = away(lat, lon, BoxReachMeters, bearing.toDouble())
            assertTrue("35 km towards $bearing° from $lat, $lon", box.contains(a, b))
        }
    }

    @Test
    fun vanvikanBoxReaches35KmEveryWay() {
        assertReaches(63.553, 10.237)
        // The old check's messages only reached 63.6°: that was the northernmost message, the box reaches past 63.9°.
        assertTrue(trafficBox(63.553, 10.237).north > 63.9)
    }

    @Test
    fun finnmarkBoxIsWidenedForTheLatitude() {
        assertReaches(69.818, 25.157) // E6 at Skoganvarre
        assertReaches(70.98, 25.97) // Nordkapp
        assertReaches(69.727, 30.045) // Kirkenes
        val north = trafficBox(70.98, 25.97)
        val south = trafficBox(58.0, 7.0)
        assertTrue("wider in degrees the further north", north.east - north.west > 1.5 * (south.east - south.west))
    }

    @Test
    fun southernNorwayToo() {
        assertReaches(58.0, 7.0)
        assertReaches(59.91, 10.75)
    }

    @Test
    fun theCarsOwnPositionIsNotSent() {
        // Two positions a few hundred metres apart ask for the same box.
        assertEquals(trafficBox(63.5531, 10.2372).url(), trafficBox(63.5549, 10.2398).url())
    }

    @Test
    fun urlAsksLatitudeFirst() {
        val url = TrafficBox(63.1, 9.2, 64.0, 11.2).url()
        assertTrue(url.startsWith("https://ogckart-sn1.atlas.vegvesen.no/wfs?service=wfs&version=2.0.0&request=GetFeature"))
        assertTrue(url.contains("typeNames=datex_3_1:Situation"))
        assertTrue(url.contains("outputFormat=application/json"))
        assertTrue(url.endsWith("bbox=63.1000,9.2000,64.0000,11.2000,urn:ogc:def:crs:EPSG::4326"))
    }

    @Test
    fun newBoxNearTheEdge() {
        val box = trafficBox(63.553, 10.237)
        assertTrue(needsNewBox(null, 63.553, 10.237))
        val (lat, lon) = away(63.553, 10.237, 20_000.0, 0.0)
        assertTrue("20 km on, the box reaches less than 35 km north", needsNewBox(box, lat, lon))
        assertFalse(needsNewBox(box, 63.56, 10.24))
    }

    @Test
    fun boxSavedAndReadBack() {
        val box = trafficBox(63.553, 10.237)
        val back = TrafficBox.decode(box.encode())!!
        assertEquals(box.south, back.south, 1e-4)
        assertEquals(box.east, back.east, 1e-4)
        assertNull(TrafficBox.decode("1 2 3"))
    }

    @Test
    fun ageLimitsFollowTheFetchInterval() {
        val age = RoadMessagesAge
        assertEquals(Freshness.NOT_CHECKED, age.freshness(null))
        assertEquals(Freshness.FRESH, age.freshness(0))
        assertEquals(Freshness.FRESH, age.freshness(12 * 60_000L))
        assertEquals(Freshness.OLD, age.freshness(13 * 60_000L))
        assertEquals(Freshness.OLD, age.freshness(29 * 60_000L))
        assertEquals(Freshness.NOT_CHECKED, age.freshness(30 * 60_000L))
        assertTrue(age.mayBeSpoken(15 * 60_000L))
        assertFalse(age.mayBeSpoken(15 * 60_000L + 1))
        // A source fetched every hour is old only after two and a half hours.
        assertEquals(Freshness.FRESH, SourceAge(60 * 60_000L, 0).freshness(2 * 60 * 60_000L))
        assertEquals(3, minutesOld(3 * 60_000L + 59_000L))
    }
}
