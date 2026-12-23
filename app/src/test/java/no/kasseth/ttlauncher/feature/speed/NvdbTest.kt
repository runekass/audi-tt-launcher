package no.kasseth.ttlauncher.feature.speed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NvdbTest {
    /** Shaped like NVDB's answer to `inkluder=egenskaper,geometri`, with latitude first. */
    private fun page(returned: Int, pageSize: Int, objects: String) = """
        {"objekter": [$objects],
         "metadata": {"returnert": $returned, "sidestørrelse": $pageSize,
                      "neste": {"start": "false:301:665:86504082:3", "href": "https://example.invalid"}}}
    """.trimIndent()

    private val seventy = """
        {"id": 1028526755, "egenskaper": [
            {"id": 5127, "navn": "Gyldig fra dato", "verdi": "2013-10-14"},
            {"id": 2021, "navn": "Fartsgrense", "verdi": 70, "enhet": {"kortnavn": "km/h"}}],
         "geometri": {"wkt": "LINESTRING Z (59.95104069 10.73751682 98.28, 59.9510052 10.737141 98.361)", "srid": 4326}}
    """

    @Test
    fun readsLimitAndLineWithLatitudeFirst() {
        val parsed = parseLimitsPage(page(1, 800, seventy))!!
        val stretch = parsed.stretches.single()
        assertEquals(1028526755L, stretch.id)
        assertEquals(70, stretch.kmh)
        assertEquals(GeoPoint(59.95104069, 10.73751682), stretch.lines.single().first())
        assertNull("a short page is the last", parsed.next)
    }

    @Test
    fun fullPageHasNext() {
        assertEquals("false:301:665:86504082:3", parseLimitsPage(page(800, 800, seventy))!!.next)
    }

    @Test
    fun skipsObjectsWithoutLimitOrGeometry() {
        val noLimit = """{"id": 1, "egenskaper": [], "geometri": {"wkt": "LINESTRING (59 10, 59.1 10.1)"}}"""
        val noLine = """{"id": 2, "egenskaper": [{"id": 2021, "verdi": 50}], "geometri": {"wkt": "POINT (59 10)"}}"""
        assertTrue(parseLimitsPage(page(2, 800, "$noLimit,$noLine"))!!.stretches.isEmpty())
    }

    @Test
    fun brokenAnswerIsNull() {
        assertNull(parseLimitsPage("<html>Upstream error</html>"))
    }

    @Test
    fun multiLineString() {
        val lines = parseWkt("MULTILINESTRING Z ((59.0 10.0 1, 59.1 10.1 2), (60.0 11.0 3, 60.1 11.1 4))")
        assertEquals(2, lines.size)
        assertEquals(GeoPoint(60.1, 11.1), lines[1][1])
    }

    @Test
    fun tileBboxIsWestSouthEastNorth() {
        val tile = Tile.of(59.9480, 10.7330)
        assertEquals("10.7200,59.9400,10.7600,59.9600", tile.bbox())
    }

    @Test
    fun nearAddsTheNeighbourOnlyCloseToTheEdge() {
        // 59.9480 is 880 m from the tile's south edge and 1340 m from its north edge.
        assertEquals(setOf(Tile.of(59.9480, 10.7500)), Tile.near(59.9480, 10.7500, 400.0))
        // 59.9405 is 55 m from the south edge.
        assertEquals(2, Tile.near(59.9405, 10.7500, 400.0).size)
    }

    @Test
    fun urlAsksForMotorTrafficAndEncodesTheStartToken() {
        val url = limitsUrl(Tile(2997, 268), start = "false:301:665:1")
        assertTrue(url, url.startsWith("https://nvdbapiles.atlas.vegvesen.no/vegobjekter/api/v4/vegobjekter/105?"))
        assertTrue(url, url.contains("trafikantgruppe=K"))
        assertTrue(url, url.contains("start=false%3A301%3A665%3A1"))
    }
}
