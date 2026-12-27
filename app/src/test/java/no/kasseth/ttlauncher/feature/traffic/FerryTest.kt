package no.kasseth.ttlauncher.feature.traffic

import java.io.File
import java.time.Instant
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.feature.alerts.Alert
import no.kasseth.ttlauncher.feature.alerts.AlertType
import no.kasseth.ttlauncher.feature.alerts.SpeechLanguage
import no.kasseth.ttlauncher.feature.alerts.spokenText
import no.kasseth.ttlauncher.feature.speed.Travel
import no.kasseth.ttlauncher.feature.traffic.RouteTestGeometry.line
import no.kasseth.ttlauncher.feature.traffic.RouteTestGeometry.p
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Ferries on made-up water: quay A at (0, 0), quay B 4 km north at (0, 4000), NVDB's ferry line bending 300 m
 * east on the way. Google's line goes straight across.
 */
class FerryTest {
    private val ferryLine = line(0.0 to 0.0, 300.0 to 2_000.0, 0.0 to 4_000.0)
    private val crossing = Crossing(0.0, 1.0, p(0.0, 0.0), p(0.0, 4_000.0))

    @Test
    fun everyDatexValueHasItsMeaning() {
        // All the values of DATEX 3.1's TransitServiceInformationEnum.
        val stopped = listOf("serviceSuspended", "serviceWithdrawn", "serviceNotOperating", "serviceNotOperatingSubstituteServiceAvailable")
        val delayed = listOf(
            "serviceDelays", "serviceDelaysOfUncertainDuration", "irregularServiceDelays", "delayedUntilFurtherNotice",
            "delayDueToBadWeather", "delayDueToRepairs", "delaysDueToFlotsam",
        )
        val own = mapOf(
            "cancellations" to MessageKind.FERRY_SOME_CANCELLED,
            "serviceFullyBooked" to MessageKind.FERRY_FULLY_BOOKED,
            "temporaryChangesToTimetables" to MessageKind.FERRY_TIMETABLE,
            "loadCapacityChanged" to MessageKind.FERRY_CAPACITY,
            "restrictionsForLongerVehicles" to MessageKind.FERRY_LONG_VEHICLES,
        )
        val nothing = listOf(
            "other", "departureOnSchedule", "ferryReplacedByIceRoad", "freeShuttleServiceOperating",
            "shuttleServiceOperating", "informationServiceNotAvailable", "_extended", null,
        )
        stopped.forEach { assertEquals(it, MessageKind.FERRY_STOPPED, ferryKind(it)) }
        delayed.forEach { assertEquals(it, MessageKind.FERRY_DELAYED, ferryKind(it)) }
        own.forEach { (value, kind) -> assertEquals(value, kind, ferryKind(value)) }
        nothing.forEach { assertEquals(it, MessageKind.FERRY, ferryKind(it)) }
        assertTrue("\"other\" is never alerted: it can be a lift out of order", !isAlerted(MessageKind.FERRY))
        assertEquals("the enum's 22 values, each once", 22, (stopped + delayed + own.keys + nothing).filterNotNull().filter { !it.startsWith("_") }.toSet().size)
        assertTrue("every alerted kind is a ferry kind", (own.values + MessageKind.FERRY_STOPPED + MessageKind.FERRY_DELAYED).all { it.isFerry })
    }

    @Test
    fun crossingOfFlakkRorvikFromNvdb() {
        val text = javaClass.getResource("/nvdb/sequence-72360-segmented.json")!!.readText()
        val parts = parseShape(text, 72360L)!!
        assertTrue(parts.all { it.ferry })
        // The message's point is in the middle; the crossing is both segments, quay to quay.
        val found = crossingAt(parts, 0.49)!!
        assertEquals(0.0, found.from, 1e-9)
        assertEquals(0.98619348, found.to, 1e-9)
        assertEquals(63.45109211, found.start.lat, 1e-8)
        assertEquals(10.20144974, found.start.lon, 1e-8)
        assertEquals(63.50920764, found.end.lat, 1e-8)
        assertEquals(10.13952016, found.end.lon, 1e-8)
    }

    @Test
    fun crossingIsOnlyTheFerryRun() {
        val parts = listOf(
            ShapePart(0.0, 0.3, line(0.0 to -500.0, 0.0 to 0.0)),
            ShapePart(0.3, 0.6, line(0.0 to 0.0, 0.0 to 2_000.0), ferry = true),
            ShapePart(0.6, 0.9, line(0.0 to 2_000.0, 0.0 to 4_000.0), ferry = true),
            ShapePart(0.9, 1.0, line(0.0 to 4_000.0, 0.0 to 4_500.0)),
        )
        val found = crossingAt(parts, 0.5)!!
        assertEquals(0.3, found.from, 1e-9)
        assertEquals(0.9, found.to, 1e-9)
        assertEquals(0.0, metersBetween(found.end, p(0.0, 4_000.0)), 0.5)
        assertNull("not on the water", crossingAt(parts, 0.1))
    }

    @Test
    fun ferryRecordsWaitForTheirShape() {
        val ferry = record(MessageKind.FERRY_STOPPED, NvdbPlace(7, 0.5, 0.5, Travel.BOTH))
        val works = record(MessageKind.ROAD_WORKS, NvdbPlace(8, 0.2, 0.3, Travel.BOTH), id = "S2")
        val wanted = mutableSetOf<Long>()
        val waiting = withCrossings(listOf(ferry, works), known = { false }, shape = { null }, wanted = wanted)
        assertEquals("held back, never given at its middle", listOf(works), waiting)
        assertEquals(setOf(7L), wanted)

        val parts = listOf(ShapePart(0.1, 0.9, ferryLine, ferry = true))
        val widened = withCrossings(listOf(ferry), known = { true }, shape = { parts }, wanted = mutableSetOf()).single()
        assertEquals(listOf(NvdbPlace(7, 0.1, 0.9, Travel.BOTH)), widened.places)

        assertTrue("NVDB had no ferry there", withCrossings(listOf(ferry), known = { true }, shape = { null }, wanted = mutableSetOf()).isEmpty())
    }

    @Test
    fun routeOverTheFerryIsSureFromQuayToQuay() {
        // 2 km of road to quay A, straight over the water, 2 km on from quay B.
        val route = RouteLine(line(-2_000.0 to 0.0, 0.0 to 0.0, 0.0 to 4_000.0, 2_000.0 to 4_000.0))
        val sure = matchFerry(route, crossing, Travel.BOTH) as RoutePlace.Sure
        assertEquals(2_000.0, sure.entry, 1.0)
        assertEquals(6_000.0, sure.exit, 1.0)
        // Google's quay 20 m from NVDB's still counts.
        val beside = RouteLine(line(-2_000.0 to 20.0, 0.0 to 20.0, 0.0 to 3_980.0, 2_000.0 to 3_980.0))
        assertTrue(matchFerry(beside, crossing, Travel.BOTH) is RoutePlace.Sure)
    }

    @Test
    fun ferryBesideTheRouteIsNotOnIt() {
        // A coast road 1 km west, past both quays' latitudes.
        val coast = RouteLine(line(-1_000.0 to -1_000.0, -1_000.0 to 5_000.0))
        assertEquals(RoutePlace.None, matchFerry(coast, crossing, Travel.BOTH))
    }

    @Test
    fun oneQuayOnlyOrTheLongWayRoundIsUnsure() {
        // The destination is the quay.
        val toQuay = RouteLine(line(-2_000.0 to 0.0, 0.0 to 0.0))
        assertEquals(RoutePlace.Unsure, matchFerry(toQuay, crossing, Travel.BOTH))
        // From quay A round the fjord by road to quay B: 10 km, not the crossing.
        val round = RouteLine(line(0.0 to 0.0, -3_000.0 to 0.0, -3_000.0 to 4_000.0, 0.0 to 4_000.0))
        assertEquals(RoutePlace.Unsure, matchFerry(round, crossing, Travel.BOTH))
    }

    @Test
    fun oneWayMessageOnlyThatWay() {
        val northbound = RouteLine(line(0.0 to -500.0, 0.0 to 0.0, 0.0 to 4_000.0))
        val southbound = RouteLine(line(0.0 to 4_500.0, 0.0 to 4_000.0, 0.0 to 0.0))
        assertTrue(matchFerry(northbound, crossing, Travel.WITH) is RoutePlace.Sure)
        assertEquals(RoutePlace.Unsure, matchFerry(southbound, crossing, Travel.WITH))
        val back = matchFerry(southbound, crossing, Travel.AGAINST) as RoutePlace.Sure
        assertEquals(500.0, back.entry, 1.0)
    }

    @Test
    fun matcherWaitsForTheShapeThenMatchesByTheQuays() {
        val route = RouteLine(line(-2_000.0 to 0.0, 0.0 to 0.0, 0.0 to 4_000.0, 2_000.0 to 4_000.0))
        val matcher = RouteMatcher()
        matcher.setRoute(1, route)
        // Its display point out on NVDB's line, 300 m from Google's.
        val mid = p(300.0, 2_000.0)
        val ferry = record(MessageKind.FERRY_STOPPED, NvdbPlace(7, 0.0, 1.0, Travel.BOTH)).copy(lat = mid.lat, lon = mid.lon)
        val first = matcher.update(0.0, listOf(ferry)) { _, _, _ -> null }
        assertEquals(listOf(7L), first.wanted)
        assertEquals(1, first.counts.waiting)
        matcher.putShape(7, listOf(ShapePart(0.0, 1.0, ferryLine, ferry = true)))
        val second = matcher.update(0.0, listOf(ferry)) { _, _, _ -> null }
        assertEquals(2_000.0, second.places.getValue(ferry.key).entry, 1.0)
        assertEquals(1, second.counts.sure)
    }

    @Test
    fun ferryNameFromThePlaceText() {
        assertEquals("Flakk-Rørvik", ferryName("Fv. 715 (ferge) Ferjestrekningen Flakk-Rørvik (ferje) i Trondheim, Trøndelag"))
        assertEquals("Bodø-Moskenes", ferryName("Rv. 80 (ferge) Ferjestrekningen Bodø-Moskenes (ferje) i Værøy, Nordland"))
        assertNull(ferryName("Fv. 715 Vanvikan"))
        assertNull(ferryName(null))
    }

    @Test
    fun everyFerryKindSaysWhatItIs() {
        val strings = File("src/main/res/values/strings.xml").readText()
        fun text(id: Int): String {
            val name = R.string::class.java.fields.single { it.getInt(null) == id }.name
            return Regex("""<string name="$name">([^<]*)</string>""").find(strings)!!.groupValues[1]
        }
        assertEquals("Ferry cancelled", text(kindLabel(MessageKind.FERRY_STOPPED)))
        assertEquals("Some departures cancelled", text(kindLabel(MessageKind.FERRY_SOME_CANCELLED)))
        assertEquals("Ferry delayed", text(kindLabel(MessageKind.FERRY_DELAYED)))
        assertEquals("Ferry fully booked", text(kindLabel(MessageKind.FERRY_FULLY_BOOKED)))
        assertEquals("Ferry timetable changed", text(kindLabel(MessageKind.FERRY_TIMETABLE)))
        assertEquals("Ferry capacity changed", text(kindLabel(MessageKind.FERRY_CAPACITY)))
        assertEquals("Ferry limits for long vehicles", text(kindLabel(MessageKind.FERRY_LONG_VEHICLES)))
    }

    @Test
    fun ferrySpeechSaysFerge() {
        fun said(type: AlertType, language: SpeechLanguage) = spokenText(Alert("f", type, expiresAt = 1), language)
        assertEquals("Ferge innstilt", said(AlertType.FERRY_CANCELLED, SpeechLanguage.NORWEGIAN))
        assertEquals("Fergemelding", said(AlertType.FERRY, SpeechLanguage.NORWEGIAN))
        assertEquals("Ferry cancelled", said(AlertType.FERRY_CANCELLED, SpeechLanguage.ENGLISH))
        assertEquals("Ferry message", said(AlertType.FERRY, SpeechLanguage.ENGLISH))
    }

    private fun record(kind: MessageKind, place: NvdbPlace, id: String = "S1") = RoadMessage(
        id, "$id-r", 1, kind, listOf(place), setOf("FV715"), "Fv. 715 (ferge) Ferjestrekningen Flakk-Rørvik (ferje) i Trondheim, Trøndelag", null,
        Validity(Instant.parse("2026-12-26T10:00:00Z"), null),
    )
}
