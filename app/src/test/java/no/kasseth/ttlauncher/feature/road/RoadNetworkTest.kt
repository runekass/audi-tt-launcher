package no.kasseth.ttlauncher.feature.road

import no.kasseth.ttlauncher.feature.speed.Tile
import no.kasseth.ttlauncher.feature.speed.Travel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The fields as in NVDB's real answer for a tile at Mastemyr (2026-12-25), cut down. */
class RoadNetworkTest {
    private val page = """
        {"objekter": [
          {"veglenkesekvensid": 626881, "startposisjon": 0.05701149, "sluttposisjon": 0.15722446,
           "startnode": "644085", "sluttnode": "3065378", "referanse": "626881-5-9", "type": "DETALJERT",
           "detaljnivå": "Kjørebane", "typeVeg": "Kanalisert veg", "typeVeg_sosi": "kanalisertVeg",
           "superstedfesting": {"veglenkesekvensid": 625212, "startposisjon": 0.07411729, "sluttposisjon": 0.20490025,
             "retning": "MED", "kjørefelt": ["2", "4"], "kjørefeltMetrering": ["2", "4"]},
           "feltoversikt": [], "feltoversiktMetreringsretning": [],
           "geometri": {"wkt": "LINESTRING Z (59.82287502 10.84544159 137.958,59.82328103 10.84523025 137.058,59.83383194 10.8400485 119.358)", "srid": 4326},
           "lengde": 1259.939,
           "vegsystemreferanse": {"vegsystem": {"vegkategori": "E", "fase": "V", "nummer": 6}, "kortform": "EV6 S15D1 m714-1975"}},
          {"veglenkesekvensid": 625212, "startposisjon": 0.0, "sluttposisjon": 0.2, "startnode": "1", "sluttnode": "2",
           "referanse": "625212-1-1", "detaljnivå": "Vegtrase", "typeVeg_sosi": "kanalisertVeg",
           "geometri": {"wkt": "LINESTRING Z (59.82 10.84 1,59.83 10.84 1)"}},
          {"veglenkesekvensid": 9, "startposisjon": 0.0, "sluttposisjon": 1.0, "startnode": "3", "sluttnode": "4",
           "referanse": "9-1-1", "detaljnivå": "Vegtrase og kjørebane", "typeVeg_sosi": "enkelBilveg",
           "feltoversikt": ["1", "3"], "adresse": {"id": 1, "navn": "Ljabruveien", "adressekode": 2},
           "geometri": {"wkt": "LINESTRING Z (59.84 10.83 1,59.841 10.831 1)"},
           "vegsystemreferanse": {"vegsystem": {"vegkategori": "K", "nummer": 1234}}},
          {"veglenkesekvensid": 10, "startposisjon": 0.0, "sluttposisjon": 1.0, "startnode": "5", "sluttnode": "6",
           "referanse": "10-1-1", "detaljnivå": "Vegtrase og kjørebane", "typeVeg_sosi": "rundkjøring",
           "feltoversikt": ["1", "2"],
           "geometri": {"wkt": "LINESTRING Z (59.85 10.83 1,59.851 10.831 1)"},
           "vegsystemreferanse": {"vegsystem": {"vegkategori": "P"}}}
        ],
        "metadata": {"returnert": 4, "sidestørrelse": 1000,
          "neste": {"start": "301:null:6640661.18:611312:3:4", "href": "x"}}}
    """.trimIndent()

    @Test
    fun parsesCarriagewaysAndDropsTheCentreLine() {
        val parsed = parseRoadPage(page)!!
        assertEquals(listOf("626881-5-9", "9-1-1", "10-1-1"), parsed.links.map { it.id })
        assertNull("a short page is the last", parsed.next)
        val e6 = parsed.links[0]
        assertEquals(626881L, e6.sequence)
        assertEquals("644085", e6.startNode)
        assertEquals("E6", e6.road)
        assertEquals(RoadCategory.E, e6.category)
        assertEquals(LinkKind.ROAD, e6.kind)
        assertEquals(3, e6.points.size)
        assertEquals(59.82287502, e6.points[0].lat, 1e-9)
        assertEquals(ParentPlacement(625212, 0.07411729, 0.20490025, with = true), e6.parent)
        // Lanes 2 and 4 on the centre line run against it: this carriageway is driven against its points (south).
        assertEquals(Travel.AGAINST, e6.travel)
        assertTrue(e6.length > 1_000)
    }

    @Test
    fun oneWayStreetAndRoundabout() {
        val links = parseRoadPage(page)!!.links
        val street = links[1]
        assertEquals(Travel.WITH, street.travel)
        assertEquals("Ljabruveien", street.street)
        assertNull("municipal roads have no short name", street.road)
        assertTrue(street.public)
        val roundabout = links[2]
        assertEquals(LinkKind.ROUNDABOUT, roundabout.kind)
        assertEquals(Travel.BOTH, roundabout.travel)
        assertEquals(RoadCategory.OTHER, roundabout.category)
    }

    @Test
    fun fullPageHasANextPage() {
        val full = page.replace("\"returnert\": 4, \"sidestørrelse\": 1000", "\"returnert\": 1000, \"sidestørrelse\": 1000")
        assertEquals("301:null:6640661.18:611312:3:4", parseRoadPage(full)!!.next)
    }

    @Test
    fun brokenAnswerGivesNull() {
        assertNull(parseRoadPage("<html>"))
    }

    @Test
    fun tileFileRoundTrip() {
        val links = parseRoadPage(page)!!.links
        val text = encodeRoadTile(1234L, links)
        val (time, decoded) = decodeRoadTile(text.lines())!!
        assertEquals(1234L, time)
        assertEquals(links, decoded)
    }

    /** A segment of Fv 715 as in NVDB's real answer (2026-12-26), with its road reference. */
    private val fv715 = """
        {"objekter": [
          {"veglenkesekvensid": 72360, "startposisjon": 0.4, "sluttposisjon": 0.6, "startnode": "a", "sluttnode": "b",
           "referanse": "72360-1-1", "detaljnivå": "Vegtrase og kjørebane", "typeVeg_sosi": "enkelBilveg",
           "fylke": 50, "kommune": 5054, "feltoversikt": ["1", "2"],
           "geometri": {"wkt": "LINESTRING Z (63.55 10.23 1,63.56 10.23 1)"},
           "vegsystemreferanse": {"vegsystem": {"vegkategori": "F", "fase": "V", "nummer": 715},
             "strekning": {"strekning": 3, "delstrekning": 1, "arm": false, "adskilte_løp": "Nei",
               "trafikantgruppe": "K", "retning": "MOT", "fra_meter": 2000, "til_meter": 3391},
             "kortform": "FV715 S3D1 m2000-3391"}}
        ], "metadata": {"returnert": 1, "sidestørrelse": 1000}}
    """.trimIndent()

    @Test
    fun keepsTheRoadReference() {
        val link = parseRoadPage(fv715)!!.links.single()
        assertEquals(RoadSection("FV715", 50, 3, 1, 2000.0, 3391.0, metering = false), link.section)
        assertEquals("Fv 715", link.road)
        // Metered against the points: the first point is metre 3391, the last 2000.
        assertEquals(3391.0, link.meterAt(0.0)!!, 1e-6)
        assertEquals(2000.0, link.meterAt(link.length)!!, 1e-6)
        assertEquals(false, link.metresGrow(forward = true))
        val arm = fv715.replace("\"arm\": false", "\"arm\": true")
        assertNull("a ramp has no place in the road's metres", parseRoadPage(arm)!!.links.single().section)
    }

    @Test
    fun roadReferenceSurvivesTheTileFile() {
        val links = parseRoadPage(fv715)!!.links + parseRoadPage(page)!!.links
        val decoded = decodeRoadTile(encodeRoadTile(5L, links).lines())!!
        assertEquals(links, decoded.links)
        assertTrue(decoded.current)
    }

    @Test
    fun oldTileFileIsReadButNotCurrent() {
        val text = encodeRoadTile(7L, parseRoadPage(page)!!.links)
        val old = text.lines().mapIndexed { i, line -> if (i == 0) line.replace("R2;", "R1;") else line.substringBeforeLast('\t') }
        val decoded = decodeRoadTile(old)!!
        assertEquals(7L, decoded.fetchedAt)
        assertEquals(3, decoded.links.size)
        assertEquals(false, decoded.current)
    }

    @Test
    fun damagedTileFileIsNotTrusted() {
        val text = encodeRoadTile(1L, parseRoadPage(page)!!.links)
        assertNull(decodeRoadTile(text.lines().map { it.substringBeforeLast('\t') }))
        assertNull(decodeRoadTile(listOf("2;1")))
    }

    @Test
    fun urlAsksForCarsInTheTile() {
        val url = roadNetworkUrl(Tile(2991, 271), start = "a:b")
        assertEquals(
            "https://nvdbapiles.atlas.vegvesen.no/vegnett/api/v4/veglenkesekvenser/segmentert" +
                "?kartutsnitt=10.8400,59.8200,10.8800,59.8400&srid=4326&trafikantgruppe=K&antall=1000&start=a%3Ab",
            url,
        )
    }

    @Test
    fun lanesOfMixedWaysHoldBothWays() {
        assertEquals(Travel.BOTH, travelOfLanes(listOf("1", "2"), with = true))
        assertEquals(Travel.WITH, travelOfLanes(listOf("1", "3", "5K"), with = true))
        assertEquals(Travel.AGAINST, travelOfLanes(listOf("1"), with = false))
        assertEquals(Travel.BOTH, travelOfLanes(emptyList(), with = true))
    }
}
