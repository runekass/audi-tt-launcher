package no.kasseth.ttlauncher.feature.maps

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import no.kasseth.ttlauncher.core.net.HttpAnswer
import no.kasseth.ttlauncher.core.net.HttpRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PlaceSearchTest {
    private val suggestions = """
        {"suggestions":[{"placePrediction":{"placeId":"ChIJmoa","structuredFormat":
          {"mainText":{"text":"Moa"},"secondaryText":{"text":"Ålesund, Norge"}}}}]}
    """.trimIndent()
    private val details = """{"id":"ChIJmoa","location":{"latitude":62.4637,"longitude":6.3409}}"""

    /** Google's answers: [suggest] for Autocomplete, [details] for Place Details; null for no network. */
    private class FakeGoogle(var suggest: HttpAnswer?, var details: HttpAnswer?) {
        val requests = mutableListOf<HttpRequest>()
        suspend fun call(request: HttpRequest): HttpAnswer? {
            requests += request
            return if (request.url.endsWith(":autocomplete")) suggest else details
        }
    }

    private val lookedUp = mutableListOf<String>()
    private val addressPlaces = listOf(Place("Moa", "Moa, 6018 Ålesund", 62.46, 6.34))
    private var calls = mutableListOf<PlaceCall>()
    private var callsAllowed = true
    private var tokens = 0

    private fun search(google: FakeGoogle?, recent: List<Place> = emptyList()) = PlaceSearch(
        places = google?.let { GooglePlaces("key", "pkg", "CERT", it::call) },
        lookup = { lookedUp += it; addressPlaces },
        takeCall = { calls += it; callsAllowed },
        position = { null },
        recent = { recent },
        now = { 1_000L },
        newToken = { "token-${++tokens}" },
    )

    private fun tokenOf(request: HttpRequest) =
        request.body?.let { Regex("\"sessionToken\":\"([^\"]+)\"").find(it)?.groupValues?.get(1) }
            ?: request.url.substringAfter("sessionToken=", "")

    @Test
    fun `one token covers a search and the details end it`() = runBlocking {
        val google = FakeGoogle(HttpAnswer(200, suggestions), HttpAnswer(200, details))
        val search = search(google)
        assertTrue(search.usesGoogle)
        search.find("mo")
        search.find("moa")
        val found = search.find("moa ")
        val choice = search.choose((found as PlaceResults.Google).suggestions.single(), "moa ", "Place")
        assertEquals(PlaceChoice.Found(Place("Moa", "", 62.4637, 6.3409, "ChIJmoa", 1_000L)), choice)
        assertEquals(listOf("token-1", "token-1", "token-1", "token-1"), google.requests.map(::tokenOf))
        // The next search is a new session.
        search.find("work")
        assertEquals("token-2", tokenOf(google.requests.last()))
        assertEquals(listOf(PlaceCall.SUGGEST, PlaceCall.SUGGEST, PlaceCall.SUGGEST, PlaceCall.DETAILS, PlaceCall.SUGGEST), calls)
        assertTrue(lookedUp.isEmpty())
    }

    @Test
    fun `the label is the typed words, never Google's name`() = runBlocking {
        val google = FakeGoogle(HttpAnswer(200, suggestions), HttpAnswer(200, details))
        val search = search(google, recent = listOf(Place("Moa", "", placeId = "ChIJother")))
        val suggestion = (search.find("moa") as PlaceResults.Google).suggestions.single()
        val place = (search.choose(suggestion, "moa", "Place") as PlaceChoice.Found).place
        assertEquals("Moa 2", place.name)
        assertEquals("", place.address)
        assertFalse(encodePlaces(listOf(place)).contains("Ålesund"))
    }

    @Test
    fun `a refusal goes to the address lookup at once and stays there, without trying Google again`() = runBlocking {
        for (code in listOf(403, 429)) {
            lookedUp.clear()
            val google = FakeGoogle(HttpAnswer(code, "{}"), null)
            val search = search(google)
            assertEquals(PlaceResults.Lookup(addressPlaces), search.find("moa"))
            assertEquals(PlaceFallback.REFUSED, search.fallback.value)
            assertFalse(search.usesGoogle)
            assertEquals(PlaceResults.Lookup(addressPlaces), search.find("moa s"))
            assertEquals(1, google.requests.size)
            assertEquals(listOf("moa", "moa s"), lookedUp)
        }
    }

    @Test
    fun `without a network only that search uses the address lookup`() = runBlocking {
        val google = FakeGoogle(null, null)
        val search = search(google)
        assertEquals(PlaceResults.Lookup(addressPlaces), search.find("moa"))
        assertNull(search.fallback.value)
        google.suggest = HttpAnswer(200, suggestions)
        assertTrue(search.find("moa") is PlaceResults.Google)
    }

    @Test
    fun `the logo shows only with Google's answers or before the first search`() = runBlocking {
        val google = FakeGoogle(null, null)
        val search = search(google)
        assertTrue("before the first search", showsGoogleLogo(search.usesGoogle, null))
        // Google could not be reached: that search's answers are the address lookup's, without the logo.
        val offline = search.find("moa")
        assertTrue(search.usesGoogle)
        assertFalse(showsGoogleLogo(search.usesGoogle, offline))
        google.suggest = HttpAnswer(200, suggestions)
        assertTrue(showsGoogleLogo(search.usesGoogle, search.find("moa")))
        // Refused: the lookup for the rest of the screen, and no logo even before a new search.
        google.suggest = HttpAnswer(403, "{}")
        val refused = search.find("moa s")
        assertFalse(showsGoogleLogo(search.usesGoogle, refused))
        assertFalse(showsGoogleLogo(search.usesGoogle, null))
    }

    @Test
    fun `the strip shows the logo only while Google's suggestions are listed`() = runBlocking {
        val google = FakeGoogle(null, null)
        val search = search(google)
        // Before the first search the field's logo is enough.
        assertFalse("before the first search", showsGoogleLogoInStrip(search.usesGoogle, null, unreachable = false))
        // Google could not be reached: the address lookup's answers, without the logo.
        assertFalse(showsGoogleLogoInStrip(search.usesGoogle, search.find("moa"), unreachable = false))
        google.suggest = HttpAnswer(200, suggestions)
        val found = search.find("moa")
        assertTrue(showsGoogleLogoInStrip(search.usesGoogle, found, unreachable = false))
        // The chosen place could not be reached: its note takes the list's place.
        assertFalse(showsGoogleLogoInStrip(search.usesGoogle, found, unreachable = true))
        // Google found nothing: nothing is listed.
        assertFalse(showsGoogleLogoInStrip(true, PlaceResults.Google(emptyList()), unreachable = false))
        // Refused: no logo.
        google.suggest = HttpAnswer(403, "{}")
        assertFalse(showsGoogleLogoInStrip(search.usesGoogle, search.find("moa s"), unreachable = false))
    }

    @Test
    fun `the field shows the logo with Google's answers and before the first search, the magnifier otherwise`() {
        val listed = PlaceResults.Google(listOf(Suggestion("id", "Moa", null)))
        assertTrue(showsGoogleLogo(usesGoogle = true, results = null))
        assertTrue(showsGoogleLogo(usesGoogle = true, results = listed))
        assertFalse(showsGoogleLogo(usesGoogle = true, results = PlaceResults.Lookup(emptyList())))
        assertFalse(showsGoogleLogo(usesGoogle = true, results = PlaceResults.Lookup(null)))
        // Refused or the month's calls used up: Google is no longer used.
        assertFalse(showsGoogleLogo(usesGoogle = false, results = null))
        assertFalse(showsGoogleLogo(usesGoogle = false, results = listed))
    }

    @Test
    fun `when this month's calls are used up, the address lookup is used and nothing is sent`() = runBlocking {
        callsAllowed = false
        val google = FakeGoogle(HttpAnswer(200, suggestions), null)
        val search = search(google)
        assertEquals(PlaceResults.Lookup(addressPlaces), search.find("moa"))
        assertEquals(PlaceFallback.BUDGET, search.fallback.value)
        assertTrue(google.requests.isEmpty())
    }

    @Test
    fun `details without a network cannot find the place right now`() = runBlocking {
        val google = FakeGoogle(HttpAnswer(200, suggestions), null)
        val search = search(google)
        val suggestion = (search.find("moa") as PlaceResults.Google).suggestions.single()
        assertEquals(PlaceChoice.Unreachable, search.choose(suggestion, "moa", "Place"))
        assertNull(search.fallback.value)
    }

    @Test
    fun `refused details switch the search to the address lookup`() = runBlocking {
        val google = FakeGoogle(HttpAnswer(200, suggestions), HttpAnswer(403, "{}"))
        val search = search(google)
        val suggestion = (search.find("moa") as PlaceResults.Google).suggestions.single()
        assertEquals(PlaceChoice.Fallback, search.choose(suggestion, "moa", "Place"))
        assertEquals(PlaceFallback.REFUSED, search.fallback.value)
    }

    @Test
    fun `without a key only the address lookup is used`() = runBlocking {
        val search = search(null)
        assertFalse(search.usesGoogle)
        assertEquals(PlaceResults.Lookup(addressPlaces), search.find("moa"))
    }
}

class PlaceBudgetTest {
    private val folder = TemporaryFolder()
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    @Before
    fun setUp() = folder.create()

    @After
    fun tearDown() {
        scope.cancel()
        folder.delete()
    }

    @Test
    fun `each kind stops at 9000 a month`() {
        val full = PlaceBudget("2026-12", suggest = PlaceCallsPerMonth, details = 10)
        assertNull(full.take(PlaceCall.SUGGEST))
        assertEquals(11, full.take(PlaceCall.DETAILS)?.details)
        assertEquals(PlaceBudget("2027-01"), full.on("2027-01"))
    }

    @Test
    fun `calls are counted in the settings file and start again next month`() = runBlocking {
        var now = Instant.parse("2026-12-15T12:00:00Z")
        val store = PreferenceDataStoreFactory.create(scope = scope) { File(folder.root, "settings.preferences_pb") }
        val settings = NavigationSettings(store) { now }
        repeat(3) { assertTrue(settings.takePlaceCall(PlaceCall.SUGGEST)) }
        assertTrue(settings.takePlaceCall(PlaceCall.DETAILS))
        now = Instant.parse("2027-01-15T12:00:00Z")
        assertTrue(settings.takePlaceCall(PlaceCall.SUGGEST))
    }

    @Test
    fun `old positions are dropped from the settings file`() = runBlocking {
        val now = Instant.parse("2026-12-28T12:00:00Z")
        val store = PreferenceDataStoreFactory.create(scope = scope) { File(folder.root, "settings.preferences_pb") }
        val settings = NavigationSettings(store) { now }
        val old = now.toEpochMilli() - java.util.concurrent.TimeUnit.DAYS.toMillis(31)
        settings.addRecent(Place("Moa", "", 62.46, 6.34, "ChIJmoa", old))
        settings.dropOldPositions()
        assertEquals(listOf(Place("Moa", "", placeId = "ChIJmoa")), settings.recentNow())
    }
}
