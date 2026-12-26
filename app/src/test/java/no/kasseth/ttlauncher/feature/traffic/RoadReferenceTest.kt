package no.kasseth.ttlauncher.feature.traffic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoadReferenceTest {
    /** The fields of NVDB's real answer for `/veg?veglenkesekvens=0.5@72360` (2026-12-26), cut down. */
    private val answer = """
        {"veglenkesekvens": {"veglenkesekvensid": 72360, "relativPosisjon": 0.5},
         "vegsystemreferanse": {
           "vegsystem": {"id": 1, "versjon": 1, "vegkategori": "F", "fase": "V", "nummer": 715},
           "strekning": {"id": 2, "versjon": 1, "strekning": 3, "delstrekning": 1, "arm": false,
             "adskilte_løp": "Nei", "trafikantgruppe": "K", "retning": "MED", "meter": 3712.0},
           "kortform": "FV715 S3D1 m3712"},
         "kommune": 5054}
    """.trimIndent()

    private fun ref(section: Int, subsection: Int, meter: Double, county: Int? = 50, road: String = "FV715") =
        RoadRef(road, county, section, subsection, meter)

    private val lengths = mapOf(
        3 to mapOf(1 to 1_000.0, 2 to 2_000.0, 3 to 1_500.0),
        4 to mapOf(1 to 4_000.0),
    )

    @Test
    fun readsTheRoadReference() {
        assertEquals(RoadRef("FV715", 50, 3, 1, 3712.0, metering = true), parseRoadRef(answer))
        assertEquals(false, parseRoadRef(answer.replace("\"MED\"", "\"MOT\""))?.metering)
    }

    @Test
    fun armsAndUnbuiltRoadsAreNoPlace() {
        assertNull(parseRoadRef(answer.replace("\"arm\": false", "\"arm\": true")))
        assertNull(parseRoadRef(answer.replace("\"fase\": \"V\"", "\"fase\": \"P\"")))
        assertNull(parseRoadRef("<html>"))
    }

    @Test
    fun subsectionLengthsFromTheSegments() {
        val segments = """
            {"objekter": [
              {"vegsystemreferanse": {"vegsystem": {"vegkategori": "F", "fase": "V", "nummer": 715},
                "strekning": {"strekning": 3, "delstrekning": 1, "arm": false, "retning": "MED", "fra_meter": 0, "til_meter": 3391}}},
              {"vegsystemreferanse": {"vegsystem": {"vegkategori": "F", "fase": "V", "nummer": 715},
                "strekning": {"strekning": 3, "delstrekning": 1, "arm": false, "retning": "MED", "fra_meter": 3391, "til_meter": 7186}}},
              {"vegsystemreferanse": {"vegsystem": {"vegkategori": "F", "fase": "V", "nummer": 715},
                "strekning": {"strekning": 3, "delstrekning": 1, "arm": true, "retning": "MED", "fra_meter": 0, "til_meter": 90000}}},
              {"vegsystemreferanse": {"vegsystem": {"vegkategori": "F", "fase": "V", "nummer": 715},
                "strekning": {"strekning": 3, "delstrekning": 2, "arm": false, "retning": "MED", "fra_meter": 0, "til_meter": 512.5}}}
            ], "metadata": {"returnert": 4, "sidestørrelse": 1000}}
        """.trimIndent()
        assertEquals(mapOf(1 to 7186.0, 2 to 512.5), parseSubsectionLengths(segments, "FV715"))
        assertNull("a full page may be cut", parseSubsectionLengths(segments.replace("\"returnert\": 4", "\"returnert\": 1000"), "FV715"))
    }

    @Test
    fun metersAlongTheRoadAcrossSubsectionsAndSections() {
        assertEquals(100.0, metersBetween(ref(3, 1, 200.0), ref(3, 1, 300.0)) { lengths[it] }!!, 1e-9)
        assertEquals(1_100.0, metersBetween(ref(3, 1, 0.0), ref(3, 2, 100.0)) { lengths[it] }!!, 1e-9)
        assertEquals(3_300.0, metersBetween(ref(3, 2, 500.0), ref(4, 1, 300.0)) { lengths[it] }!!, 1e-9)
        assertNull("unknown lengths give no distance", metersBetween(ref(3, 2, 500.0), ref(5, 1, 300.0)) { lengths[it] })
    }

    @Test
    fun aheadOnlyOnTheSameRoadAndTheWayItHolds() {
        val growing = CarRef(ref(3, 1, 200.0), metresGrow = true)
        val falling = CarRef(ref(3, 1, 800.0), metresGrow = false)
        val ahead = { car: CarRef, a: RoadRef, b: RoadRef, g: Boolean, f: Boolean -> metersAheadOnRoad(car, a, b, g, f) { lengths[it] } }
        assertEquals(300.0, ahead(growing, ref(3, 1, 500.0), ref(3, 1, 600.0), true, true)!!, 1e-9)
        assertEquals(0.0, ahead(growing, ref(3, 1, 100.0), ref(3, 1, 600.0), true, true)!!, 1e-9)
        assertNull("behind", ahead(growing, ref(3, 1, 100.0), ref(3, 1, 150.0), true, true))
        assertNull("only for the other way", ahead(growing, ref(3, 1, 500.0), ref(3, 1, 600.0), false, true))
        assertEquals(500.0, ahead(falling, ref(3, 1, 200.0), ref(3, 1, 300.0), false, true)!!, 1e-9)
        assertNull("county roads share numbers", ahead(growing, ref(3, 1, 500.0, county = 18), ref(3, 1, 600.0, county = 18), true, true))
        assertNull("another road", ahead(growing, ref(3, 1, 500.0, road = "FV710"), ref(3, 1, 600.0, road = "FV710"), true, true))
    }

    @Test
    fun urlsSendOnlyMessagePositionsAndSections() {
        assertEquals("https://nvdbapiles.atlas.vegvesen.no/vegnett/api/v4/veg?veglenkesekvens=0.50000000@72360", roadRefUrl(72360, 0.5))
        val section = sectionUrl("FV715", 50, 3)
        assertTrue(section.contains("vegsystemreferanse=FV715S3&fylke=50"))
    }
}
