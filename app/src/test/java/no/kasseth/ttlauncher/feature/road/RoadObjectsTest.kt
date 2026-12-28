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

    /** A road segment of an average speed check as NVDB gives it with `inkluder=vegsegmenter`. */
    private fun segment(sequence: Long, from: Double, to: Double, meters: Double, part: Int, fromMeter: Double, toMeter: Double, way: String = "MED") = """
        {"veglenkesekvensid":$sequence,"startposisjon":$from,"sluttposisjon":$to,"lengde":$meters,
         "vegsystemreferanse":{"vegsystem":{"vegkategori":"R","fase":"V","nummer":4},
           "strekning":{"strekning":$part,"delstrekning":1,"fra_meter":$fromMeter,"til_meter":$toMeter,"retning":"$way"}}}
    """.trimIndent()

    private fun check(id: Long, direction: String, segments: List<String>, number: String? = "0545009", relations: String = "") = """
        {"id":$id,"egenskaper":[${listOfNotNull(number?.let { prop(12510, it) }, prop(9519, direction)).joinToString(",")}],
         "lokasjon":{"vegsystemreferanser":[],"stedfestinger":[]},
         "vegsegmenter":[${segments.joinToString(",")}]$relations}
    """.trimIndent()

    // Rv 4, check 0545009, cut down to four pieces in a row, in the order NVDB gives them: three on 1060048
    // with a short sequence, 2502148, between the first two (2026-12-25).
    private val rv4 = listOf(
        segment(1060048, 0.1994292, 0.2995388, 1048.999, 12, 7352.187, 8401.187),
        segment(1060048, 0.31185705, 0.35346157, 435.95, 12, 8530.187, 8966.138),
        segment(1060048, 0.35346157, 0.38047414, 283.05, 12, 8966.138, 9249.187),
        segment(2502148, 0.0, 1.0, 129.001, 12, 8401.187, 8530.187),
    )

    @Test
    fun anAverageSpeedCheckIsItsPiecesInTheOrderDrivenWithTheirOwnMetres() {
        val parsed = parseRoadObjectPage(RoadObjectKind.AVERAGE_SPEED, page(check(480864382, "Med metreringsretning", rv4)))!!.objects
        // With the metering: by the road's metres, the short sequence second.
        assertEquals(listOf(1060048L, 2502148L, 1060048L, 1060048L), parsed.map { it.sequence })
        assertEquals(listOf(0.1994292, 0.0, 0.31185705, 0.35346157), parsed.map { it.from })
        assertEquals(listOf(0.0, 1048.999, 1178.0, 1613.95), parsed.map { it.startMeters!! }.map { Math.round(it * 1000) / 1000.0 })
        assertEquals(listOf(1048.999, 129.001, 435.95, 283.05), parsed.map { it.pieceMeters })
        assertTrue(parsed.all { it.id == 480864382L && it.travel == Travel.WITH && it.kind == RoadObjectKind.AVERAGE_SPEED })
        assertEquals(1897.0, parsed.first().lengthMeters!!, 0.001)
    }

    @Test
    fun aCheckAgainstTheMeteringStartsAtTheHighestMetre() {
        val parsed = parseRoadObjectPage(RoadObjectKind.AVERAGE_SPEED, page(check(1, "Mot metreringsretning", rv4)))!!.objects
        assertEquals(listOf(0.35346157, 0.31185705, 0.0, 0.1994292), parsed.map { it.from })
        assertEquals(listOf(0.0, 283.05, 719.0, 848.001), parsed.map { it.startMeters!! }.map { Math.round(it * 1000) / 1000.0 })
        assertTrue(parsed.all { it.travel == Travel.AGAINST })
    }

    @Test
    fun aCheckWhosePiecesDoNotFollowOnIsLeftOut() {
        // Rv 80, 1022321512: the metres jump from 30 to 2,903 on a carriageway of its own; the order cannot be known.
        val broken = check(
            1022321512, "Med metreringsretning",
            listOf(segment(2676856, 0.9239892, 1.0, 29.8, 6, 0.0, 30.0), segment(2676853, 0.0, 1.0, 2849.0, 6, 2903.0, 5764.0)),
        )
        // An Eiksund piece: no number.
        val piece = check(373983116, "Med metreringsretning", listOf(segment(1678245, 0.98, 1.0, 36.0, 1, 4402.07, 4438.092)), number = null)
        // Under 500 m.
        val short = check(3, "Med metreringsretning", listOf(segment(5, 0.0, 1.0, 400.0, 1, 0.0, 400.0)))
        assertTrue(parseRoadObjectPage(RoadObjectKind.AVERAGE_SPEED, page("$broken,$piece,$short", 3))!!.objects.isEmpty())
    }

    @Test
    fun aCheckKnowsTheCamerasNvdbLinksToIt() {
        // Norvikmyra-Mølnåsen on Rv 83, 457930138.
        val relations = ""","relasjoner":{"barn":[{"listeid":221969,"id":201969,"type":{"id":162,"navn":"ATK-punkt"},"vegobjekter":[91577631,91577633]}]}"""
        val parsed = parseRoadObjectPage(RoadObjectKind.AVERAGE_SPEED, page(check(457930138, "Med metreringsretning", rv4, relations = relations)))!!.objects
        assertEquals(4, parsed.size)
        assertTrue(parsed.all { it.cameras == listOf(91577631L, 91577633L) })
    }

    @Test
    fun anAverageSpeedCheckIsAskedForWithItsSegmentsAndLinks() {
        val url = roadObjectsUrl(RoadObjectKind.AVERAGE_SPEED, Tile(2991, 271))
        assertTrue(url, url.contains("inkluder=egenskaper,lokasjon,vegsegmenter,relasjoner&"))
        assertTrue(url, roadObjectsUrl(RoadObjectKind.SPEED_CAMERA, Tile(2991, 271)).contains("inkluder=egenskaper,lokasjon&"))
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

    private fun plateAt(sequence: Long, position: Double, side: String?) =
        """{"type":"Punkt","veglenkesekvensid":$sequence,"relativPosisjon":$position,"retning":"MED"${side?.let { ",\"sideposisjon\":\"$it\"" } ?: ""}}"""

    @Test
    fun aPlateFacingAlongTheRoadHoldsForThatWayOfTheSequence() {
        val with = obj(1, prop(1894, "Trafikk i metreringsretning"), plateAt(10, 0.3, "H"), "MOT")
        val against = obj(2, prop(1894, "Trafikk mot metreringsretning"), plateAt(10, 0.4, "V"), "MOT")
        val parsed = parseRoadObjectPage(RoadObjectKind.GIVE_WAY, page("$with,$against", 2))!!.objects
        assertEquals(listOf(Travel.AGAINST, Travel.WITH), parsed.map { it.travel })
        assertTrue(parsed.all { it.side == null && it.kind == RoadObjectKind.GIVE_WAY })
    }

    @Test
    fun aPlateFacingOutHasItsSideByTheSequencesOwnWay() {
        // Against the metering (MOT) or not, H is right of the link sequence's own direction.
        val right = obj(1, prop(1894, "Parallelt fra veg"), plateAt(10, 0.3, "H"), "MOT")
        val left = obj(2, prop(1894, "Parallelt fra veg"), plateAt(10, 0.4, "V"), "MED")
        val middle = obj(3, prop(1894, "Parallelt fra veg"), plateAt(10, 0.5, "M"))
        val untold = obj(4, prop(1894, "Parallelt fra veg"), plateAt(10, 0.6, null))
        val parsed = parseRoadObjectPage(RoadObjectKind.STOP, page("$right,$left,$middle,$untold", 4))!!.objects
        assertEquals(listOf(1L to PlateSide.RIGHT, 2L to PlateSide.LEFT), parsed.map { it.id to it.side })
        assertTrue(parsed.all { it.travel == Travel.BOTH })
    }

    @Test
    fun aPlateWhoseFacingOrWayIsNotKnownIsLeftOut() {
        val noFacing = obj(1, "", plateAt(10, 0.3, "H"))
        val otherFacing = obj(2, prop(1894, "Trafikk i begge retninger"), plateAt(10, 0.3, "H"))
        val noWay = obj(3, prop(1894, "Trafikk i metreringsretning"), plateAt(10, 0.3, "H"), strekningRetning = null)
        assertTrue(parseRoadObjectPage(RoadObjectKind.PRIORITY_END, page("$noFacing,$otherFacing,$noWay", 3))!!.objects.isEmpty())
    }

    @Test
    fun platesAreAskedForByTheirSignNumberAndPriorityRoadsWithoutGeometry() {
        val giveWay = roadObjectsUrl(RoadObjectKind.GIVE_WAY, Tile(2991, 271))
        assertTrue(giveWay, giveWay.contains("/vegobjekter/96?") && giveWay.contains("&egenskap=5530%3D7642&"))
        assertTrue(giveWay, giveWay.contains("&inkludergeometri=ingen") && giveWay.contains("inkluder=egenskaper,lokasjon,relasjoner&"))
        assertTrue(!roadObjectsUrl(RoadObjectKind.STOP, Tile(2991, 271)).contains("relasjoner"))
        assertTrue(roadObjectsUrl(RoadObjectKind.STOP, Tile(2991, 271)).contains("egenskap=5530%3D7643"))
        assertTrue(roadObjectsUrl(RoadObjectKind.PRIORITY_END, Tile(2991, 271)).contains("egenskap=5530%3D7645"))
        val priority = roadObjectsUrl(RoadObjectKind.PRIORITY_ROAD, Tile(2991, 271))
        assertTrue(priority, priority.contains("/vegobjekter/596?") && priority.contains("&inkludergeometri=ingen") && !priority.contains("egenskap="))
        assertTrue(!roadObjectsUrl(RoadObjectKind.SPEED_CAMERA, Tile(2991, 271)).contains("inkludergeometri"))
    }

    @Test
    fun tileFileRoundTripsAndRejectsDamage() {
        val objects = listOf(
            RoadObject(5, RoadObjectKind.GIVE_WAY, 10, 0.3, 0.3, Travel.BOTH, side = PlateSide.RIGHT),
            RoadObject(6, RoadObjectKind.STOP, 10, 0.4, 0.4, Travel.AGAINST),
            RoadObject(8, RoadObjectKind.GIVE_WAY, 10, 0.6, 0.6, Travel.WITH, advance = true),
            RoadObject(7, RoadObjectKind.PRIORITY_ROAD, 10, 0.0, 1.0),
            RoadObject(1, RoadObjectKind.SPEED_CAMERA, 625292, 0.24, 0.24, Travel.WITH),
            RoadObject(2, RoadObjectKind.WILDLIFE, 443558, 0.08, 0.73),
            RoadObject(3, RoadObjectKind.AVERAGE_SPEED, 1126308, 0.08, 0.43, Travel.AGAINST, lengthMeters = 3509.0),
            RoadObject(
                4, RoadObjectKind.AVERAGE_SPEED, 2502148, 0.0, 1.0, Travel.WITH,
                lengthMeters = 1897.0, startMeters = 1048.999, pieceMeters = 129.001, cameras = listOf(91577631, 91577633),
            ),
        )
        val text = encodeObjectTile(123L, objects)
        assertEquals(123L to objects, decodeObjectTile(text.lines()))
        assertNull(decodeObjectTile(text.replace("SPEED_CAMERA", "ROCKET").lines()))
        assertNull(decodeObjectTile(listOf("R1;123")))
        // A tile in the format before the plates' side is fetched again.
        assertNull(decodeObjectTile(listOf("O3;123", "1\tSPEED_CAMERA\t625292\t0.24\t0.24\tW\t-\t-\t-\t-")))
        // And one from before the advance signs, so its give-way plates are fetched with their posts.
        assertNull(decodeObjectTile(listOf("O4;123", "1\tSPEED_CAMERA\t625292\t0.24\t0.24\tW\t-\t-\t-\t-\t-")))
    }

    private fun withPost(obj: String, vararg posts: Long) =
        obj.dropLast(1) + ""","relasjoner":{"foreldre":[{"listeid":220004,"id":200004,"type":{"id":95,"navn":"Skiltpunkt"},"vegobjekter":[${posts.joinToString(",")}]}]}}"""

    @Test
    fun aGiveWayPageTellsEachPlatesSignPost() {
        val one = withPost(obj(1, prop(1894, "Trafikk i metreringsretning"), plateAt(10, 0.3, "H"), "MOT"), 85699277)
        val none = obj(2, prop(1894, "Trafikk mot metreringsretning"), plateAt(10, 0.4, "V"), "MOT")
        val parsed = parseRoadObjectPage(RoadObjectKind.GIVE_WAY, page("$one,$none", 2))!!
        assertEquals(mapOf(1L to setOf(85699277L)), parsed.posts)
        assertTrue(parsed.objects.none { it.advance })
    }

    @Test
    fun distancePlatesGiveTheirSignPostsOnly() {
        // As NVDB sends an 802 asked for with inkluder=relasjoner only (Indre Fosen, 2026-12-28).
        val plate = """{"id":85699278,"relasjoner":{"foreldre":[{"listeid":220004,"id":200004,"type":{"id":95,"navn":"Skiltpunkt"},"vegobjekter":[85699277]}]}}"""
        val bare = """{"id":85699279}"""
        val parsed = parseDistancePlatePage(page("$plate,$bare", 2, pageSize = 2))!!
        assertEquals(setOf(85699277L), parsed.posts)
        assertEquals("abc", parsed.next)
        assertNull(parseDistancePlatePage("not json"))
        val url = distancePlatesUrl(Tile(2991, 271))
        assertTrue(url, url.contains("/vegobjekter/96?") && url.contains("inkluder=relasjoner&inkludergeometri=ingen"))
        assertTrue(url, url.contains("&egenskap=5530%3D7781&"))
    }
}
