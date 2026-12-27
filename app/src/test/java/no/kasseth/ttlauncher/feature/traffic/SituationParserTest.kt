package no.kasseth.ttlauncher.feature.traffic

import java.time.Instant
import no.kasseth.ttlauncher.feature.speed.Travel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Sample answer text from the map service, saved from the real Situation layer on 2026-12-26. */
internal fun sample(name: String): String =
    requireNotNull(SituationParserTest::class.java.getResource("/datex/wfs/$name.geojson")) { name }.readText()

internal fun messagesOf(name: String): SituationAnswer.Messages = parseSituations(sample(name)) as SituationAnswer.Messages

class SituationParserTest {
    @Test
    fun accidentWithItsLaneClosure() {
        val answer = messagesOf("accident")
        assertEquals(listOf(MessageKind.ACCIDENT, MessageKind.LANES), answer.messages.map { it.kind })
        val accident = answer.messages[0]
        assertEquals("NPRA_HBT_25-12-2026.198300", accident.situationId)
        assertEquals(listOf(NvdbPlace(444255, 0.8396277753408102, 0.8396277753408102, Travel.BOTH)), accident.places)
        assertEquals(setOf("FV120"), accident.roads)
        assertEquals("Fv. 120 i Nannestad, Akershus", accident.placeText)
        assertFalse(accident.risk)
        assertEquals(Instant.parse("2026-12-25T21:57:40Z"), accident.validity.start)
        assertEquals(Instant.parse("2026-12-25T23:57:40Z"), accident.validity.end)
        assertEquals(2, answer.messages[1].version)
        assertTrue(answer.unplaced.isEmpty())
        assertTrue(answer.dropped.isEmpty())
    }

    @Test
    fun kindsOfTheOtherSamples() {
        assertEquals(listOf(MessageKind.ANIMALS), messagesOf("animal").messages.map { it.kind })
        // The sample says temporaryChangesToTimetables.
        assertEquals(listOf(MessageKind.FERRY_TIMETABLE), messagesOf("ferry").messages.map { it.kind })
        assertEquals(listOf(MessageKind.CLOSED), messagesOf("winter_closed").messages.map { it.kind })
        assertEquals(listOf(MessageKind.ROAD_WORKS, MessageKind.CLOSED), messagesOf("night_closure").messages.map { it.kind })
        assertEquals(listOf(MessageKind.ROAD_WORKS), messagesOf("daytime_roadworks_one_way").messages.map { it.kind })
        assertEquals(listOf(MessageKind.ROAD_WORKS, MessageKind.SPEED_LIMIT), messagesOf("updated").messages.map { it.kind })
    }

    @Test
    fun animalsAreARiskOnE6() {
        val animals = messagesOf("animal").messages.single()
        assertTrue(animals.risk)
        assertEquals(setOf("EV6"), animals.roads)
        assertEquals(42, animals.places.size)
        assertEquals(NvdbPlace(930602, 0.0, 0.05632876977324486, Travel.BOTH), animals.places.first())
    }

    @Test
    fun temporaryLimitIsANumber() {
        val limit = messagesOf("updated").messages.single { it.kind == MessageKind.SPEED_LIMIT }
        assertEquals(50, limit.speedLimitKmh)
        assertEquals(3, limit.version)
        assertNull(messagesOf("updated").messages.single { it.kind == MessageKind.ROAD_WORKS }.speedLimitKmh)
    }

    @Test
    fun oneWayPlacesKeepTheirWay() {
        val works = messagesOf("daytime_roadworks_one_way").messages.single()
        assertEquals(Travel.AGAINST, works.places.single { it.sequence == 4040657L && it.from == 0.0 }.travel)
        assertEquals(Travel.WITH, works.places.first { it.sequence == 4040662L }.travel)
        assertEquals(Travel.WITH, messagesOf("night_closure").messages[1].places.single().travel)
    }

    @Test
    fun accidentWithoutNvdbPlaceIsKeptApartAndOthersAreCounted() {
        val text = sample("accident").replace("\"externalReferencing\"", "\"notReferenced\"")
        val answer = parseSituations(text) as SituationAnswer.Messages
        assertTrue(answer.messages.isEmpty())
        val accident = answer.unplaced.single()
        assertEquals(MessageKind.ACCIDENT, accident.kind)
        assertEquals(setOf("FV120"), accident.roads)
        assertEquals(60.128, accident.lat!!, 1e-9)
        assertEquals(11.029, accident.lon!!, 1e-9)
        assertEquals(mapOf("LANES" to 1), answer.dropped)
    }

    @Test
    fun suspendedRecordIsLeftOut() {
        val text = sample("ferry").replace("definedByValidityTimeSpec", "suspended")
        val answer = parseSituations(text) as SituationAnswer.Messages
        assertTrue(answer.messages.isEmpty())
        assertEquals(mapOf("UNREADABLE" to 1), answer.dropped)
    }

    @Test
    fun streamGivesTheSameAsText() {
        val text = sample("night_closure")
        assertEquals(parseSituations(text), parseSituations(text.byteInputStream()))
    }

    @Test
    fun emptyValidAnswerMeansNoMessages() {
        val answer = parseSituations("""{"type":"FeatureCollection","features":[],"numberMatched":0,"numberReturned":0,"timeStamp":"2026-12-26T10:00:00Z"}""")
        assertEquals(SituationAnswer.Messages(emptyList()), answer)
    }

    @Test
    fun failedAnswersAreNeverEmpty() {
        val text = sample("accident")
        val exception = """<?xml version="1.0" encoding="UTF-8"?><ows:ExceptionReport version="2.0.0"><ows:Exception exceptionCode="NoApplicableCode"/></ows:ExceptionReport>"""
        assertSame(SituationAnswer.Broken, parseSituations(exception))
        assertSame(SituationAnswer.Broken, parseSituations("<html><body>502 Bad Gateway</body></html>"))
        assertSame(SituationAnswer.Broken, parseSituations(""))
        assertSame(SituationAnswer.Broken, parseSituations(text.substring(0, text.length / 2)))
        assertSame(SituationAnswer.Broken, parseSituations(text.substring(0, text.length / 2).byteInputStream()))
        assertSame(SituationAnswer.Broken, parseSituations("""{"error":"timeout"}"""))
        assertSame(SituationAnswer.Broken, parseSituations("""{"type":"Feature","features":[]}"""))
    }

    @Test
    fun answerCutShortByTheServiceIsBroken() {
        val text = sample("accident")
        assertTrue("numberReturned" in text)
        assertSame(SituationAnswer.Broken, parseSituations(text.replace("\"numberReturned\": 1", "\"numberReturned\": 2")))
        assertSame(SituationAnswer.Broken, parseSituations(text.replace("\"numberMatched\": 1", "\"numberMatched\": 5")))
    }

    @Test
    fun roadNamesInNvdbForm() {
        assertEquals("FV715", nvdbRoadName("F715"))
        assertEquals("EV6", nvdbRoadName("E6"))
        assertEquals("RV13", nvdbRoadName("R13"))
        assertEquals("KV8270", nvdbRoadName("k8270"))
        assertNull(nvdbRoadName("P1"))
        assertNull(nvdbRoadName("E"))
    }
}
