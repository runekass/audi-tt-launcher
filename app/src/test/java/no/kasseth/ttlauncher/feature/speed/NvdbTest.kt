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

    private fun placed(vararg placements: String) = """
        {"id": 5, "egenskaper": [{"id": 2021, "verdi": 90}],
         "geometri": {"wkt": "LINESTRING (59.9 10.7, 59.91 10.7)"},
         "lokasjon": {"stedfestinger": [${placements.joinToString(",")}]}}
    """

    private fun placement(link: Long, way: String, vararg lanes: String) =
        """{"veglenkesekvensid": $link, "retning": "$way", "kjørefelt": [${lanes.joinToString(",") { "\"$it\"" }}]}"""

    private fun travelOf(vararg placements: String) =
        parseLimitsPage(page(1, 800, placed(*placements)))!!.stretches.single().travel

    @Test
    fun oddLanesRunWithTheLinkAndEvenLanesAgainst() {
        assertEquals(Travel.WITH, travelOf(placement(1, "MED", "1", "3")))
        assertEquals(Travel.AGAINST, travelOf(placement(1, "MED", "2", "4")))
        assertEquals(Travel.WITH, travelOf(placement(1, "MED", "1H1")))
        // Placed MOT, the line runs against the link, so its lanes swap.
        assertEquals(Travel.AGAINST, travelOf(placement(1, "MOT", "1")))
        assertEquals(Travel.WITH, travelOf(placement(1, "MOT", "2")))
    }

    @Test
    fun eachPlacementKnowsItsPlaceAndWayAlongItsOwnSequence() {
        fun at(link: Long, from: Double, to: Double, way: String, vararg lanes: String) =
            """{"veglenkesekvensid": $link, "startposisjon": $from, "sluttposisjon": $to, "retning": "$way",
                "kjørefelt": [${lanes.joinToString(",") { "\"$it\"" }}]}"""
        val stretch = parseLimitsPage(
            page(1, 800, placed(at(1, 0.2, 0.6, "MED", "1"), at(2, 0.9, 0.3, "MOT", "2"), at(3, 0.0, 1.0, "MED"), placement(4, "MED", "1"))),
        )!!.stretches.single()
        // Lanes count along the sequence, whichever way the placement runs; the one without positions is left out.
        assertEquals(
            listOf(
                LimitPlacement(1, 0.2, 0.6, Travel.WITH),
                LimitPlacement(2, 0.3, 0.9, Travel.AGAINST),
                LimitPlacement(3, 0.0, 1.0, Travel.BOTH),
            ),
            stretch.placements,
        )
    }

    @Test
    fun anythingLessCertainHoldsBothWays() {
        assertEquals(Travel.BOTH, travelOf(placement(1, "MED")))
        assertEquals(Travel.BOTH, travelOf(placement(1, "MED", "1", "2")))
        assertEquals(Travel.BOTH, travelOf(placement(1, "MED", "1"), placement(1, "MOT", "1")))
        assertEquals(Travel.BOTH, travelOf(placement(1, "MED", "1"), placement(2, "MED", "1")))
        assertEquals(Travel.BOTH, travelOf(placement(1, "MED", "1"), placement(1, "MED")))
        assertEquals(Travel.BOTH, travelOf(placement(1, "MED", "K")))
        assertEquals(Travel.BOTH, parseLimitsPage(page(1, 800, seventy))!!.stretches.single().travel)
    }

    @Test
    fun readsAVariableLimit() {
        val school = """
            {"id": 1017399578, "egenskaper": [
                {"id": 7023, "navn": "Fartsgrense", "verdi": 30},
                {"id": 7016, "navn": "Type", "verdi": "Skole"},
                {"id": 9401, "navn": "Ukedag", "verdi": "Hverdager u/ lørdag"},
                {"id": 7017, "navn": "Klokkeslett, fra", "verdi": "07:00"},
                {"id": 7018, "navn": "Klokkeslett, til", "verdi": "17:00"}],
             "geometri": {"wkt": "LINESTRING (59.9 10.7, 59.91 10.7)"}}
        """
        val stretch = parseVariableLimitsPage(page(1, 800, school))!!.stretches.single()
        assertEquals(30, stretch.kmh)
        val rule = stretch.rule!!
        assertEquals(VariableKind.SCHOOL, rule.kind)
        assertEquals(5, rule.days!!.size)
        assertEquals(java.time.LocalTime.of(17, 0), rule.timeTo)
        assertNull("an ordinary page has no rules", parseLimitsPage(page(1, 800, seventy))!!.stretches.single().rule)
    }

    @Test
    fun variableUrlAsksForType721() {
        assertTrue(variableLimitsUrl(Tile(2997, 268)).contains("/vegobjekter/721?"))
        assertTrue(limitsUrl(Tile(2997, 268)).contains("inkluder=egenskaper,geometri,lokasjon"))
    }

    @Test
    fun urlAsksForMotorTrafficAndEncodesTheStartToken() {
        val url = limitsUrl(Tile(2997, 268), start = "false:301:665:1")
        assertTrue(url, url.startsWith("https://nvdbapiles.atlas.vegvesen.no/vegobjekter/api/v4/vegobjekter/105?"))
        assertTrue(url, url.contains("trafikantgruppe=K"))
        assertTrue(url, url.contains("start=false%3A301%3A665%3A1"))
    }
}
