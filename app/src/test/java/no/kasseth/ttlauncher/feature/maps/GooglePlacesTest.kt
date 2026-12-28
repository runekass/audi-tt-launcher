package no.kasseth.ttlauncher.feature.maps

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import no.kasseth.ttlauncher.core.net.HttpAnswer
import no.kasseth.ttlauncher.core.net.HttpRequest
import no.kasseth.ttlauncher.feature.speed.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GooglePlacesTest {
    private val vanvikan = GeoPoint(63.5529, 10.2357)

    // The shape of Google's real answer to "Oslo" (2026-12-28), with made-up IDs.
    private val autocomplete = """
        {"suggestions":[
          {"placePrediction":{"placeId":"ChIJexampleOslo_1","text":{"text":"Oslo, Norge"},
            "structuredFormat":{"mainText":{"text":"Oslo"},"secondaryText":{"text":"Norge"}}}},
          {"placePrediction":{"placeId":"ChIJexampleGardermoen-2",
            "structuredFormat":{"mainText":{"text":"Oslo lufthavn"}}}},
          {"queryPrediction":{"text":{"text":"oslo pizza"}}},
          {"placePrediction":{"placeId":"bad id/../x","structuredFormat":{"mainText":{"text":"Broken"}}}}
        ]}
    """.trimIndent()

    @Test
    fun `the car's position is only a bias, rounded to about a kilometre`() {
        val body = Json.parseToJsonElement(autocompleteBody("Oslo", vanvikan, "token-1")).jsonObject
        assertEquals("Oslo", body["input"]!!.jsonPrimitive.content)
        assertEquals(listOf("no", "se", "dk"), body["includedRegionCodes"]!!.jsonArray.map { it.jsonPrimitive.content })
        assertEquals("token-1", body["sessionToken"]!!.jsonPrimitive.content)
        assertFalse("never a restriction", "locationRestriction" in body)
        val circle = body["locationBias"]!!.jsonObject["circle"]!!.jsonObject
        val center = circle["center"]!!.jsonObject
        assertEquals(63.55, center["latitude"]!!.jsonPrimitive.double, 0.0)
        assertEquals(10.24, center["longitude"]!!.jsonPrimitive.double, 0.0)
        assertEquals(50_000.0, circle["radius"]!!.jsonPrimitive.double, 0.0)
    }

    @Test
    fun `without a position the search has no bias`() {
        val body = Json.parseToJsonElement(autocompleteBody("Oslo", null, "t")).jsonObject
        assertFalse("locationBias" in body)
    }

    @Test
    fun `place suggestions are read and query suggestions and bad IDs are left out`() {
        assertEquals(
            listOf(
                Suggestion("ChIJexampleOslo_1", "Oslo", "Norge"),
                Suggestion("ChIJexampleGardermoen-2", "Oslo lufthavn", null),
            ),
            parseSuggestions(autocomplete),
        )
        assertEquals(emptyList<Suggestion>(), parseSuggestions("{}"))
        assertNull(parseSuggestions("<html>"))
    }

    @Test
    fun `details give the ID and position`() {
        assertEquals(
            PlaceFix("ChIJx", 59.9138688, 10.7522454),
            parseDetails("""{"id":"ChIJx","location":{"latitude":59.9138688,"longitude":10.7522454}}"""),
        )
        assertNull(parseDetails("""{"id":"ChIJx"}"""))
        assertNull(parseDetails("""{"id":"ChIJx","location":{"latitude":99.0,"longitude":10.0}}"""))
        assertNull(parseDetails("nope"))
    }

    @Test
    fun `the certificate is upper-case hex without colons`() {
        assertEquals("00AB10FF", certificateHeader(byteArrayOf(0, 0xAB.toByte(), 0x10, 0xFF.toByte())))
    }

    private class Recorder(var answer: HttpAnswer?) {
        val requests = mutableListOf<HttpRequest>()
        suspend fun call(request: HttpRequest): HttpAnswer? {
            requests += request
            return answer
        }
    }

    private fun places(recorder: Recorder) = GooglePlaces("secret-key", "no.kasseth.ttlauncher", "ABCDEF", recorder::call)

    @Test
    fun `the key goes in a header, never in the address`() = runBlocking {
        val recorder = Recorder(HttpAnswer(200, autocomplete))
        val google = places(recorder)
        google.suggest("Oslo", vanvikan, "token-1")
        google.details("ChIJexampleOslo_1", "token-1")
        for (request in recorder.requests) {
            assertFalse(request.url.contains("secret-key"))
            assertEquals("secret-key", request.headers["X-Goog-Api-Key"])
            assertEquals("no.kasseth.ttlauncher", request.headers["X-Android-Package"])
            assertEquals("ABCDEF", request.headers["X-Android-Cert"])
        }
        assertEquals("https://places.googleapis.com/v1/places:autocomplete", recorder.requests[0].url)
        assertEquals("https://places.googleapis.com/v1/places/ChIJexampleOslo_1?sessionToken=token-1", recorder.requests[1].url)
        assertEquals("id,location", recorder.requests[1].headers["X-Goog-FieldMask"])
        assertNull("details are fetched, not posted", recorder.requests[1].body)
    }

    @Test
    fun `an error is returned once, without trying again`() = runBlocking {
        for (code in listOf(403, 429, 500)) {
            val recorder = Recorder(HttpAnswer(code, """{"error":{"code":$code}}"""))
            assertEquals(PlacesAnswer.Refused(code), places(recorder).suggest("Oslo", null, "t"))
            assertEquals(1, recorder.requests.size)
        }
        assertEquals(PlacesAnswer.Unreachable, places(Recorder(null)).suggest("Oslo", null, "t"))
        assertEquals(PlacesAnswer.Broken, places(Recorder(HttpAnswer(200, "<html>"))).suggest("Oslo", null, "t"))
    }

    @Test
    fun `details for another place than asked are not used`() = runBlocking {
        val recorder = Recorder(HttpAnswer(200, """{"id":"Other","location":{"latitude":1.0,"longitude":2.0}}"""))
        assertEquals(PlacesAnswer.Broken, places(recorder).details("ChIJx", null))
        assertTrue(recorder.requests.single().url.endsWith("/ChIJx"))
    }

    @Test
    fun `an ID that could change the address is never sent`() = runBlocking {
        val recorder = Recorder(HttpAnswer(200, "{}"))
        assertEquals(PlacesAnswer.Broken, places(recorder).details("../x?key=1", "t"))
        assertTrue(recorder.requests.isEmpty())
    }
}
