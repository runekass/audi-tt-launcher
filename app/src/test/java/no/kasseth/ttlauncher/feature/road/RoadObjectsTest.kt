package no.kasseth.ttlauncher.feature.road

import no.kasseth.ttlauncher.feature.speed.Tile
import no.kasseth.ttlauncher.feature.speed.Travel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Parsing NVDB's road objects, from answers cut down from real ones (Oslo and Mastemyr, 2026-12-25). */
class RoadObjectsTest {
    private fun page(objects: String, returned: Int = 1, pageSize: Int = 800) =
        """{"objekter":[$objects],"metadata":{"returnert":$returned,"sidestørrelse":$pageSize,"neste":{"start":"abc"}}}"""

    private fun obj(id: Long, properties: String, placement: String, strekningRetning: String? = "MED") = """
        {"id":$id,"egenskaper":[$properties],"lokasjon":{
          "vegsystemreferanser":[{"vegsystem":{"vegkategori":"E","nummer":18},
            "strekning":{${strekningRetning?.let { "\"retning\":\"$it\"" } ?: ""}}}],
          "stedfestinger":[$placement]}}
    """.trimIndent()

    private fun prop(id: Int, value: String) = """{"id":$id,"verdi":"$value"}"""

    private fun point(sequence: Long, position: Double) =
        """{"type":"Punkt","veglenkesekvensid":$sequence,"relativPosisjon":$position,"retning":"MOT"}"""

    @Test
    fun cameraDirectionIsTurnedIntoTheSequencesWay() {
        // Mosseveien: the sequence runs north towards Oslo against the metering (MOT).
        val towardsOslo = obj(86573551, prop(9527, "Mot metreringsretning"), point(625292, 0.2384598), "MOT")
        val towardsMoss = obj(86573552, prop(9527, "Med metreringsretning"), point(625292, 0.42223343), "MOT")
        val unknown = obj(3, "", point(625292, 0.5), "MOT")
        val parsed = parseRoadObjectPage(RoadObjectKind.SPEED_CAMERA, page("$towardsOslo,$towardsMoss,$unknown", 3))!!
        assertEquals(listOf(Travel.WITH, Travel.AGAINST, Travel.BOTH), parsed.objects.map { it.travel })
        assertEquals(0.2384598, parsed.objects[0].from, 0.0)
        assertEquals(parsed.objects[0].from, parsed.objects[0].to, 0.0)
        assertNull(parsed.next)
    }

    @Test
    fun cameraOnASequenceThatRunsTheMeteringWay() {
        val camera = obj(1016583871, prop(9527, "Med metreringsretning"), point(3159932, 0.62391324), "MED")
        val parsed = parseRoadObjectPage(RoadObjectKind.SPEED_CAMERA, page(camera))!!
        assertEquals(Travel.WITH, parsed.objects.single().travel)
    }

    @Test
    fun cameraWithoutARoadReferenceHoldsBothWays() {
        val camera = obj(1, prop(9527, "Med metreringsretning"), point(1, 0.5), strekningRetning = null)
        assertEquals(Travel.BOTH, parseRoadObjectPage(RoadObjectKind.SPEED_CAMERA, page(camera))!!.objects.single().travel)
    }

    @Test
    fun onlyLevelCrossingsAtRoadLevel() {
        val objects = listOf("Veg over", "Veg under", "I plan", "I plan, lysregulert og bommer")
            .mapIndexed { i, type -> obj(i.toLong(), prop(1153, type), point(10, 0.1 * i)) }
        val none = obj(9, "", point(10, 0.9))
        val parsed = parseRoadObjectPage(RoadObjectKind.LEVEL_CROSSING, page((objects + none).joinToString(","), 5))!!
        assertEquals(listOf(2L, 3L), parsed.objects.map { it.id })
    }

    @Test
    fun bumpsButNotRumbleStripsOrNarrowings() {
        val objects = listOf("Fartshump", "Fartsputer", "Rumlefelt", "Innsnevring", "Opphøyd kryssområde")
            .mapIndexed { i, type -> obj(i.toLong(), prop(1156, type), point(10, 0.1 * i)) }
        val untyped = obj(9, "", point(10, 0.9))
        val parsed = parseRoadObjectPage(RoadObjectKind.SPEED_BUMP, page((objects + untyped).joinToString(","), 6))!!
        assertEquals(listOf(0L, 1L, 4L, 9L), parsed.objects.map { it.id })
    }

    @Test
    fun tollStationsThatChargeAndTheirDirection() {
        val withMetering = obj(929790701, "${prop(9390, "AutoPASS bomstasjon")},${prop(9414, "Med metrering")}", point(404759, 0.99696583))
        val both = obj(2, prop(9414, "Begge retninger"), point(1, 0.5))
        val ferry = obj(3, prop(9390, "Ferjeinnkrevingspunkt"), point(1, 0.5))
        val ended = obj(4, prop(13465, "Innkreving avsluttet"), point(1, 0.5))
        val parsed = parseRoadObjectPage(RoadObjectKind.TOLL, page("$withMetering,$both,$ferry,$ended", 4))!!
        assertEquals(listOf(929790701L to Travel.WITH, 2L to Travel.BOTH), parsed.objects.map { it.id to it.travel })
    }

    @Test
    fun wildlifeIsAStretch() {
        val stretch = obj(
            84074528,
            prop(2221, "Elg"),
            """{"type":"Linje","veglenkesekvensid":443558,"startposisjon":0.08546947,"sluttposisjon":0.73863337,"retning":"MED"}""",
        )
        val parsed = parseRoadObjectPage(RoadObjectKind.WILDLIFE, page(stretch))!!.objects.single()
        assertEquals(443558L, parsed.sequence)
        assertEquals(0.08546947, parsed.from, 0.0)
        assertEquals(0.73863337, parsed.to, 0.0)
        assertEquals(Travel.BOTH, parsed.travel)
    }

    @Test
    fun averageSpeedCheckHasItsLengthFromTheRoadReferencesAndNeedsItsNumber() {
        // Norvikmyra-Mølnåsen on Rv 83, cut down: two parts of the road, two placements.
        val check = """
            {"id":457930138,"egenskaper":[${prop(12510, "1945003")},${prop(9519, "Med metreringsretning")}],"lokasjon":{
              "vegsystemreferanser":[
                {"strekning":{"retning":"MED","fra_meter":10777.96,"til_meter":11050.866}},
                {"strekning":{"retning":"MED","fra_meter":0.0,"til_meter":3236.094}}],
              "stedfestinger":[
                {"type":"Linje","veglenkesekvensid":1126308,"startposisjon":0.0814,"sluttposisjon":0.4328,"retning":"MED"},
                {"type":"Linje","veglenkesekvensid":1126309,"startposisjon":0.0,"sluttposisjon":0.2,"retning":"MED"}]}}
        """.trimIndent()
        // An Eiksund piece: no number, 36 m.
        val piece = """
            {"id":373983116,"egenskaper":[${prop(9519, "Med metreringsretning")}],"lokasjon":{
              "vegsystemreferanser":[{"strekning":{"retning":"MED","fra_meter":4402.07,"til_meter":4438.092}}],
              "stedfestinger":[{"type":"Linje","veglenkesekvensid":1678245,"startposisjon":0.98,"sluttposisjon":1.0,"retning":"MED"}]}}
        """.trimIndent()
        val parsed = parseRoadObjectPage(RoadObjectKind.AVERAGE_SPEED, page("$check,$piece", 2))!!.objects
        assertEquals(listOf(1126308L, 1126309L), parsed.map { it.sequence })
        assertTrue(parsed.all { it.id == 457930138L && it.travel == Travel.WITH })
        assertEquals(3508.999, parsed.first().lengthMeters!!, 0.01)
    }

    @Test
    fun anObjectPlacedOnTwoSequencesGivesOneEach() {
        val crossing = obj(5, "", "${point(1, 0.2)},${point(2, 0.7)}")
        val parsed = parseRoadObjectPage(RoadObjectKind.PEDESTRIAN_CROSSING, page(crossing))!!
        assertEquals(listOf(1L, 2L), parsed.objects.map { it.sequence })
        assertTrue(parsed.objects.all { it.id == 5L })
    }

    @Test
    fun aFullPageHasANextPageAndBrokenAnswersAreNull() {
        val crossing = obj(5, "", point(1, 0.2))
        assertEquals("abc", parseRoadObjectPage(RoadObjectKind.PEDESTRIAN_CROSSING, page(crossing, returned = 1, pageSize = 1))!!.next)
        assertNull(parseRoadObjectPage(RoadObjectKind.PEDESTRIAN_CROSSING, "<html>"))
    }

    @Test
    fun urlAsksForOneTypeInTheTileForMotorTraffic() {
        val url = roadObjectsUrl(RoadObjectKind.SPEED_CAMERA, Tile(2991, 271))
        assertTrue(url, url.startsWith("https://nvdbapiles.atlas.vegvesen.no/vegobjekter/api/v4/vegobjekter/162?kartutsnitt="))
        assertTrue(url, url.contains("inkluder=egenskaper,lokasjon") && url.contains("trafikantgruppe=K"))
    }

    @Test
    fun tileFileRoundTripsAndRejectsDamage() {
        val objects = listOf(
            RoadObject(1, RoadObjectKind.SPEED_CAMERA, 625292, 0.24, 0.24, Travel.WITH),
            RoadObject(2, RoadObjectKind.WILDLIFE, 443558, 0.08, 0.73),
            RoadObject(3, RoadObjectKind.AVERAGE_SPEED, 1126308, 0.08, 0.43, Travel.AGAINST, lengthMeters = 3509.0),
        )
        val text = encodeObjectTile(123L, objects)
        assertEquals(123L to objects, decodeObjectTile(text.lines()))
        assertNull(decodeObjectTile(text.replace("SPEED_CAMERA", "ROCKET").lines()))
        assertNull(decodeObjectTile(listOf("R1;123")))
    }
}
