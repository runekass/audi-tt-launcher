package no.kasseth.ttlauncher.feature.traffic

import java.time.Instant
import kotlin.math.PI
import kotlin.math.cos
import no.kasseth.ttlauncher.feature.alerts.AlertLevel
import no.kasseth.ttlauncher.feature.alerts.AlertType
import no.kasseth.ttlauncher.feature.road.Certainty
import no.kasseth.ttlauncher.feature.road.LinkKind
import no.kasseth.ttlauncher.feature.road.ParentPlacement
import no.kasseth.ttlauncher.feature.road.RoadCategory
import no.kasseth.ttlauncher.feature.road.RoadGraph
import no.kasseth.ttlauncher.feature.road.RoadLink
import no.kasseth.ttlauncher.feature.road.RoadPosition
import no.kasseth.ttlauncher.feature.road.RoadSection
import no.kasseth.ttlauncher.feature.road.roadAhead
import no.kasseth.ttlauncher.feature.speed.GeoPoint
import no.kasseth.ttlauncher.feature.speed.Travel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Road messages on made-up roads near Vanvikan, in metres east (x) and north (y). Fv 715 runs north as
 * sequence 100, 1,000 m, metres 0 to 1,000 of S3D1. A parallel road 30 m east is sequence 200.
 */
class TrafficAlertPlannerTest {
    private val lat0 = 63.55
    private val lon0 = 10.23
    private val metersPerLat = 6_371_000.0 * PI / 180
    private val metersPerLon = metersPerLat * cos(lat0 * PI / 180)
    private fun p(x: Double, y: Double) = GeoPoint(lat0 + y / metersPerLat, lon0 + x / metersPerLon)

    private val fv715 = RoadLink(
        id = "A", sequence = 100, from = 0.0, to = 1.0, startNode = "n0", endNode = "n1",
        kind = LinkKind.ROAD, category = RoadCategory.F, road = "Fv 715", street = null,
        points = listOf(p(0.0, 0.0), p(0.0, 1_000.0)),
        section = RoadSection("FV715", 50, 3, 1, 0.0, 1_000.0, metering = true),
    )
    private val graph = RoadGraph(listOf(fv715))
    private val now = Instant.parse("2026-12-26T12:00:00Z")

    private val labels = object : TrafficLabels {
        override fun kind(kind: MessageKind) = kind.name
        override fun unplacedAccident(road: String) = "Accident on $road, exact place unknown"
        override fun from(clock: String) = "from $clock"
        override fun age(minutes: Int) = "$minutes min old"
        override fun here() = "here"
    }

    private fun at(offset: Double, speed: Float = 25f, forward: Boolean = true) =
        RoadPosition(fv715, offset, forward, speed, Certainty.SURE, 5.0, 0L)

    private fun message(
        kind: MessageKind,
        place: NvdbPlace,
        id: String = "S1",
        validity: Validity = Validity(Instant.parse("2026-12-26T10:00:00Z"), null),
        roads: Set<String> = setOf("FV715"),
        kmh: Int? = null,
    ) = RoadMessage(id, "$id-r", 1, kind, listOf(place), roads, "Fv. 715 Vanvikan", null, validity, speedLimitKmh = kmh)

    private fun input(
        position: RoadPosition?,
        messages: List<RoadMessage>,
        elapsed: Long = 0L,
        ageMinutes: Long? = 1,
        unplaced: List<RoadMessage> = emptyList(),
        roadRef: (Long, Double) -> RoadRef? = { _, _ -> null },
        lengths: (String, Int, Int) -> SubsectionLengths? = { _, _, _ -> null },
        at: Instant = now,
    ) = TrafficInput(
        now = at,
        elapsed = elapsed,
        position = position,
        pieces = position?.let { roadAhead(it, graph, EarlyNoticeMeters) }.orEmpty(),
        messages = messages,
        unplaced = unplaced,
        ageMillis = ageMinutes?.times(60_000),
        roadRef = roadRef,
        lengths = lengths,
    )

    @Test
    fun accidentIsSpokenEarlyAndChimesClose() {
        val planner = TrafficAlertPlanner(labels)
        val accident = message(MessageKind.ACCIDENT, NvdbPlace(100, 0.4, 0.4, Travel.BOTH))
        val plan = planner.update(input(at(0.0, speed = 5f), listOf(accident)))
        val early = plan.posts.single { it.key.endsWith(":early") }
        assertEquals(AlertType.ACCIDENT, early.type)
        assertEquals(AlertLevel.SPEECH, early.wants)
        assertEquals(400, early.metersAway)
        assertNull("the type's own name is spoken, in the chosen language", early.title)
        val near = plan.posts.single { it.key.endsWith(":near") }
        assertEquals(AlertLevel.CHIME, near.wants)
    }

    @Test
    fun earlyNoticeOnlyOnceAndThenGone() {
        val planner = TrafficAlertPlanner(labels)
        val closed = message(MessageKind.CLOSED, NvdbPlace(100, 0.9, 0.9, Travel.BOTH))
        val first = planner.update(input(at(0.0, speed = 5f), listOf(closed)))
        assertEquals(1, first.posts.size)
        val again = planner.update(input(at(10.0, speed = 5f), listOf(closed), elapsed = 5_000))
        assertEquals("the same key while it is shown", first.posts[0].key, again.posts.single().key)
        assertEquals(first.posts[0].expiresAt, again.posts.single().expiresAt)
        val later = planner.update(input(at(20.0, speed = 5f), listOf(closed), elapsed = EarlyShowMillis + 1))
        assertTrue(later.posts.isEmpty())
        // A new version that says the same is not given again.
        val newer = closed.copy(version = 2, text = "Oppdatert")
        assertTrue(planner.update(input(at(30.0, speed = 5f), listOf(newer), elapsed = EarlyShowMillis + 2_000)).posts.isEmpty())
    }

    @Test
    fun closeAlertGoesWhenPassed() {
        val planner = TrafficAlertPlanner(labels)
        val closed = message(MessageKind.CLOSED, NvdbPlace(100, 0.3, 0.3, Travel.BOTH))
        val near = planner.update(input(at(0.0), listOf(closed))).posts.single { it.key.endsWith(":near") }
        val passed = planner.update(input(at(400.0), listOf(closed), elapsed = 16_000))
        assertTrue(passed.posts.none { it.key.endsWith(":near") })
        assertEquals(listOf(near.key), passed.passed)
    }

    @Test
    fun oldMessagesOnlyChimeAndShowTheirAge() {
        val accident = message(MessageKind.ACCIDENT, NvdbPlace(100, 0.5, 0.5, Travel.BOTH))
        val old = TrafficAlertPlanner(labels).update(input(at(0.0, speed = 5f), listOf(accident), ageMinutes = 20))
        val early = old.posts.single { it.key.endsWith(":early") }
        assertEquals(AlertLevel.CHIME, early.wants)
        assertEquals("20 min old", early.detail)
        assertTrue("not checked: nothing", TrafficAlertPlanner(labels).update(input(at(0.0), listOf(accident), ageMinutes = 31)).posts.isEmpty())
        assertTrue("never fetched: nothing", TrafficAlertPlanner(labels).update(input(at(0.0), listOf(accident), ageMinutes = null)).posts.isEmpty())
    }

    @Test
    fun roadWorksAreAnIconWithTheirName() {
        val works = message(MessageKind.ROAD_WORKS, NvdbPlace(100, 0.6, 0.8, Travel.BOTH))
        val early = TrafficAlertPlanner(labels).update(input(at(0.0, speed = 5f), listOf(works))).posts.single()
        assertEquals(AlertType.ROAD_WORKS, early.type)
        assertEquals(AlertLevel.ICON, early.wants)
        assertEquals("ROAD_WORKS", early.title)
        assertEquals(600, early.metersAway)
    }

    @Test
    fun warningsChime() {
        for (kind in listOf(MessageKind.LANDSLIDE, MessageKind.FLOOD, MessageKind.CONVOY, MessageKind.WIND, MessageKind.ANIMALS)) {
            val early = TrafficAlertPlanner(labels).update(input(at(0.0, speed = 5f), listOf(message(kind, NvdbPlace(100, 0.6, 0.6, Travel.BOTH))))).posts.single()
            assertEquals(kind.name, AlertLevel.CHIME, early.wants)
        }
    }

    @Test
    fun speedLimitsDiversionsAndFerriesAreNotAlerted() {
        val quiet = listOf(MessageKind.SPEED_LIMIT, MessageKind.DIVERSION, MessageKind.FERRY, MessageKind.OTHER)
            .mapIndexed { i, kind -> message(kind, NvdbPlace(100, 0.5, 0.5, Travel.BOTH), id = "S$i") }
        assertTrue(TrafficAlertPlanner(labels).update(input(at(0.0), quiet)).posts.isEmpty())
    }

    @Test
    fun parallelRoadAndOtherWayNeverMatch() {
        val beside = message(MessageKind.ACCIDENT, NvdbPlace(200, 0.5, 0.5, Travel.BOTH))
        val otherWay = message(MessageKind.CLOSED, NvdbPlace(100, 0.5, 0.6, Travel.AGAINST), id = "S2")
        val behind = message(MessageKind.CLOSED, NvdbPlace(100, 0.1, 0.1, Travel.BOTH), id = "S3")
        assertTrue(TrafficAlertPlanner(labels).update(input(at(300.0), listOf(beside, otherWay, behind))).posts.isEmpty())
    }

    @Test
    fun insideAStretchIsHere() {
        val works = message(MessageKind.ROAD_WORKS, NvdbPlace(100, 0.2, 0.8, Travel.BOTH))
        val plan = TrafficAlertPlanner(labels).update(input(at(500.0), listOf(works)))
        val near = plan.posts.single()
        assertTrue(near.key.endsWith(":near"))
        assertNull(near.metersAway)
        assertEquals("here", near.detail)
    }

    @Test
    fun nightClosureNotYetHoldingIsNotGiven() {
        val night = messagesOf("night_closure").messages.single { it.kind == MessageKind.CLOSED }
        val here = night.copy(places = listOf(NvdbPlace(100, 0.5, 0.5, Travel.BOTH)))
        val evening = Instant.parse("2027-01-04T19:00:00Z") // 20:00 in Oslo, two hours before
        assertTrue(TrafficAlertPlanner(labels).update(input(at(0.0, speed = 5f), listOf(here), at = evening)).posts.isEmpty())
        // At 21:59 it begins before the car gets there: an early notice saying from when, and no close alert.
        val justBefore = Instant.parse("2027-01-04T20:59:30Z")
        val far = here.copy(places = listOf(NvdbPlace(100, 1.0, 1.0, Travel.BOTH)))
        val plan = TrafficAlertPlanner(labels).update(input(at(0.0, speed = 5f), listOf(far), at = justBefore))
        val early = plan.posts.single()
        assertTrue(early.key.endsWith(":early"))
        assertEquals("from 22:00", early.detail)
    }

    @Test
    fun beyondTheTilesByRoadReference() {
        // On a sequence beyond the tiles, metres 100 to 200 of S3D2: 1,000 m left of D1 and 100 m into D2.
        val ahead = message(MessageKind.CLOSED, NvdbPlace(999, 0.2, 0.3, Travel.BOTH))
        val refs = mapOf(0.2 to RoadRef("FV715", 50, 3, 2, 100.0), 0.3 to RoadRef("FV715", 50, 3, 2, 200.0))
        val plan = TrafficAlertPlanner(labels).update(
            input(
                at(0.0, speed = 5f), listOf(ahead),
                roadRef = { seq, pos -> if (seq == 999L) refs[pos] else null },
                lengths = { road, county, section -> if (road == "FV715" && county == 50 && section == 3) mapOf(1 to 1_000.0, 2 to 2_000.0) else null },
            ),
        )
        assertEquals(1_100, plan.posts.single().metersAway)
        // Without the lengths the distance is not known, and nothing is given.
        val unknown = TrafficAlertPlanner(labels).update(input(at(0.0, speed = 5f), listOf(ahead), roadRef = { seq, pos -> if (seq == 999L) refs[pos] else null }))
        assertTrue(unknown.posts.isEmpty())
        // The same road number in another county is another road.
        val otherCounty = mapOf(0.2 to RoadRef("FV715", 18, 3, 2, 100.0), 0.3 to RoadRef("FV715", 18, 3, 2, 200.0))
        val elsewhere = TrafficAlertPlanner(labels).update(
            input(at(0.0, speed = 5f), listOf(ahead), roadRef = { _, pos -> otherCounty[pos] }, lengths = { _, _, _ -> mapOf(1 to 1_000.0, 2 to 2_000.0) }),
        )
        assertTrue(elsewhere.posts.isEmpty())
    }

    @Test
    fun closureFoundPartByPartIsGivenOnce() {
        // Four records of one closure, each on its own sequence beyond the tiles, metres 100 to 400 of S3D2.
        // NVDB answers one lookup a tick, so they are found one by one.
        val records = (1..4).map { n ->
            message(MessageKind.CLOSED, NvdbPlace(900L + n, 0.5, 0.5, Travel.BOTH)).copy(recordId = "S1-r$n")
        }
        val all = (1..4).associate { n -> (900L + n) to RoadRef("FV715", 50, 3, 2, n * 100.0) }
        val lengths = { road: String, county: Int, section: Int ->
            if (road == "FV715" && county == 50 && section == 3) mapOf(1 to 1_000.0, 2 to 2_000.0) else null
        }
        val planner = TrafficAlertPlanner(labels)
        val earlyKeys = (1..4).flatMap { known ->
            val plan = planner.update(
                input(
                    at(0.0, speed = 5f), records, elapsed = known * 1_000L,
                    roadRef = { seq, _ -> if (seq - 900L in 1..known) all[seq] else null },
                    lengths = lengths,
                ),
            )
            plan.posts.filter { it.key.endsWith(":early") }.map { it.key }
        }
        assertEquals(4, earlyKeys.size)
        assertEquals("one notice, not one for each part found", 1, earlyKeys.toSet().size)
    }

    @Test
    fun passingOnePartDoesNotGiveItAgain() {
        val first = message(MessageKind.CLOSED, NvdbPlace(100, 0.3, 0.3, Travel.BOTH)).copy(recordId = "S1-a")
        val second = message(MessageKind.CLOSED, NvdbPlace(100, 0.8, 0.8, Travel.BOTH)).copy(recordId = "S1-b")
        val planner = TrafficAlertPlanner(labels)
        val before = planner.update(input(at(0.0, speed = 5f), listOf(first, second)))
        val after = planner.update(input(at(400.0, speed = 5f), listOf(first, second), elapsed = 5_000))
        assertEquals(
            "the same notice after the first part is passed",
            before.posts.single { it.key.endsWith(":early") }.key,
            after.posts.single { it.key.endsWith(":early") }.key,
        )
        assertEquals(before.posts.single { it.key.endsWith(":near") }.key, after.posts.single { it.key.endsWith(":near") }.key)
        assertTrue(after.passed.isEmpty())
        val later = planner.update(input(at(500.0, speed = 5f), listOf(first, second), elapsed = EarlyShowMillis + 1))
        assertTrue("no new notice", later.posts.none { it.key.endsWith(":early") })
    }

    @Test
    fun accidentWithoutPlaceOnlyOnTheCarsRoadAndNear() {
        val unplaced = RoadMessage(
            "S9", "S9-r", 1, MessageKind.ACCIDENT, emptyList(), setOf("FV715"), "Fv. 715 ved Vanvikan", null,
            Validity(Instant.parse("2026-12-26T11:00:00Z"), null), lat = p(0.0, 5_000.0).lat, lon = p(0.0, 5_000.0).lon,
        )
        val plan = TrafficAlertPlanner(labels).update(input(at(0.0), emptyList(), unplaced = listOf(unplaced)))
        val alert = plan.posts.single()
        assertEquals(AlertType.ACCIDENT, alert.type)
        assertEquals(AlertLevel.CHIME, alert.wants)
        assertEquals("Accident on Fv 715, exact place unknown", alert.title)
        assertEquals("Fv. 715 ved Vanvikan", alert.detail)
        assertNull(alert.metersAway)

        val otherRoad = unplaced.copy(roads = setOf("EV6"))
        assertTrue(TrafficAlertPlanner(labels).update(input(at(0.0), emptyList(), unplaced = listOf(otherRoad))).posts.isEmpty())
        val far = unplaced.copy(lat = p(0.0, 25_000.0).lat)
        assertTrue(TrafficAlertPlanner(labels).update(input(at(0.0), emptyList(), unplaced = listOf(far))).posts.isEmpty())
    }

    @Test
    fun temporaryLimitWhereTheCarIs() {
        val limit = message(MessageKind.SPEED_LIMIT, NvdbPlace(100, 0.0, 0.8, Travel.BOTH), kmh = 50)
        val pieces = { offset: Double -> roadAhead(at(offset), graph, 1_000.0) }
        assertEquals(TemporaryLimit(50), temporaryLimitAt(pieces(100.0), listOf(limit), now, Freshness.FRESH))
        assertEquals(TemporaryLimit(50), temporaryLimitAt(pieces(100.0), listOf(limit), now, Freshness.OLD))
        assertEquals(TemporaryLimit(null), temporaryLimitAt(pieces(100.0), listOf(limit.copy(speedLimitKmh = null)), now, Freshness.FRESH))
        assertNull("too old to use", temporaryLimitAt(pieces(100.0), listOf(limit), now, Freshness.NOT_CHECKED))
        assertNull("past its end", temporaryLimitAt(pieces(900.0), listOf(limit), now, Freshness.FRESH))
        assertNull("ahead is not yet", temporaryLimitAt(pieces(100.0), listOf(limit.copy(places = listOf(NvdbPlace(100, 0.5, 0.8, Travel.BOTH)))), now, Freshness.FRESH))
        val lower = message(MessageKind.SPEED_LIMIT, NvdbPlace(100, 0.0, 0.5, Travel.BOTH), id = "S2", kmh = 30)
        assertEquals(TemporaryLimit(30), temporaryLimitAt(pieces(100.0), listOf(limit, lower), now, Freshness.FRESH))
        val works = message(MessageKind.ROAD_WORKS, NvdbPlace(100, 0.0, 0.8, Travel.BOTH), id = "S3", kmh = 40)
        assertNull("only speed restrictions", temporaryLimitAt(pieces(100.0), listOf(works), now, Freshness.FRESH))
    }

    @Test
    fun centreLineMessageOnADividedRoad() {
        // The east carriageway north along centre line 300; a message placed on the centre line.
        val east = fv715.copy(id = "E", sequence = 301, parent = ParentPlacement(300, 0.0, 1.0, with = true), travel = Travel.WITH)
        val pieces = roadAhead(RoadPosition(east, 0.0, true, 5f, Certainty.SURE, 5.0, 0L), RoadGraph(listOf(east)), 2_000.0)
        assertEquals(PlaceAhead(400.0, inside = false), placeAhead(pieces, NvdbPlace(300, 0.4, 0.4, Travel.BOTH)).let { it?.copy(meters = Math.round(it.meters).toDouble()) })
        assertNull("the other carriageway's way", placeAhead(pieces, NvdbPlace(300, 0.4, 0.4, Travel.AGAINST)))
    }

    @Test
    fun roadNamesAsOnTheSigns() {
        assertEquals("Fv 715", displayRoad("FV715"))
        assertEquals("E6", displayRoad("EV6"))
        assertEquals("Rv 13", displayRoad("RV13"))
        assertEquals("Kv 8270", displayRoad("KV8270"))
    }
}
