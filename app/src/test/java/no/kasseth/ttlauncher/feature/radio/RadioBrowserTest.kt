package no.kasseth.ttlauncher.feature.radio

import java.io.IOException
import kotlinx.coroutines.test.runTest
import no.kasseth.ttlauncher.core.model.RadioStation
import no.kasseth.ttlauncher.core.model.stationLists
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RadioBrowserTest {
    /** Two stations as the directory's search answers, with fields the app does not use. */
    private val answer = """
        [
          {"changeuuid":"c1","stationuuid":"uuid-1","serveruuid":null,"name":"Radio One ","url":"https://radio.example/listen.pls",
           "url_resolved":"https://cdn.example/one.mp3","homepage":"https://radio.example","favicon":"https://radio.example/logo.png",
           "tags":"pop","country":"Norway","countrycode":"NO","state":"","language":"norwegian","votes":3,"codec":"MP3",
           "bitrate":128,"hls":0,"lastcheckok":1,"clickcount":40,"has_extended_info":false},
          {"stationuuid":"uuid-2","name":"Radio Two","url":"https://two.example/hls","url_resolved":"https://two.example/hls/index.m3u8",
           "favicon":"","countrycode":"NO","codec":"AAC","bitrate":64,"hls":1,"lastcheckok":1}
        ]
    """.trimIndent()

    private val one = DirectoryStation(
        uuid = "uuid-1", name = "Radio One ", url = "https://radio.example/listen.pls", urlResolved = "https://cdn.example/one.mp3",
        favicon = "https://radio.example/logo.png", countrycode = "NO", codec = "MP3", bitrate = 128, hls = 0, lastcheckok = 1,
    )

    @Test
    fun `an answer is read, unknown fields ignored`() {
        val stations = parseDirectoryStations(answer)!!
        assertEquals(listOf("uuid-1", "uuid-2"), stations.map { it.uuid })
        assertEquals(one, stations[0])
    }

    @Test
    fun `something that is not a station list is no answer`() {
        assertNull(parseDirectoryStations("<html>502 Bad Gateway</html>"))
        assertNull(parseDirectoryStations("{\"error\":1}"))
        assertEquals(emptyList<DirectoryStation>(), parseDirectoryStations("[]"))
    }

    @Test
    fun `only working, plain, https streams in a known codec can be added`() {
        assertTrue(playable(one))
        assertFalse(playable(one.copy(hls = 1)))
        assertFalse(playable(one.copy(lastcheckok = 0)))
        assertFalse(playable(one.copy(codec = "WMA")))
        assertFalse(playable(one.copy(codec = null)))
        assertFalse(playable(one.copy(url = "http://radio.example/listen")))
        assertFalse(playable(one.copy(urlResolved = "http://cdn.example/one.mp3")))
        assertTrue(playable(one.copy(codec = "aac+", urlResolved = null)))
    }

    @Test
    fun `the server list keeps the directory's servers once each`() {
        val text = """[{"name":"de1.api.radio-browser.info","ip":"1"},{"name":"de1.api.radio-browser.info","ip":"2"},
            {"name":"evil.example"},{"name":"fi1.api.radio-browser.info"}]"""
        assertEquals(listOf("de1.api.radio-browser.info", "fi1.api.radio-browser.info"), parseDirectoryServers(text))
        assertNull(parseDirectoryServers("nope"))
    }

    private val servers = """[{"name":"a.api.radio-browser.info"},{"name":"b.api.radio-browser.info"}]"""

    @Test
    fun `a search asks for https stations in Norway and keeps the playable ones`() = runTest {
        val asked = mutableListOf<Pair<String, Map<String, String>>>()
        val browser = RadioBrowser("TTLauncher/1.0") { url, headers ->
            asked += url to headers
            if (url.endsWith("/json/servers")) servers else answer
        }
        val found = browser.search("radio one", norwayOnly = true)
        assertEquals(DirectoryAnswer.Found(listOf(one)), found)
        val search = asked.last().first
        assertTrue(search, search.contains("/json/stations/search?name=radio+one&countrycode=NO&hidebroken=true&is_https=true"))
        assertTrue(asked.all { it.second == mapOf("User-Agent" to "TTLauncher/1.0") })
        asked.clear()
        browser.search("x", norwayOnly = false)
        assertFalse(asked.any { it.first.contains("countrycode") })
    }

    @Test
    fun `no internet is unreachable`() = runTest {
        assertEquals(DirectoryAnswer.Unreachable, RadioBrowser("t") { _, _ -> null }.search("x", true))
        assertEquals(DirectoryAnswer.Unreachable, RadioBrowser("t") { _, _ -> throw IOException("offline") }.search("x", true))
    }

    @Test
    fun `a server that fails is passed over for the next`() = runTest {
        var searches = 0
        val browser = RadioBrowser("t") { url, _ ->
            when {
                url.endsWith("/json/servers") -> servers
                searches++ == 0 -> throw IOException("down")
                else -> answer
            }
        }
        assertEquals(DirectoryAnswer.Found(listOf(one)), browser.search("x", true))
        assertEquals(2, searches)
    }

    @Test
    fun `answers that are not station lists are broken`() = runTest {
        val browser = RadioBrowser("t") { url, _ -> if (url.endsWith("/json/servers")) servers else "<html>" }
        assertEquals(DirectoryAnswer.Broken, browser.search("x", true))
        assertEquals(DirectoryAnswer.Unreachable, RadioBrowser("t") { _, _ -> "<html>" }.search("x", true))
    }

    @Test
    fun `a click is counted once, and a failure is ignored`() = runTest {
        val asked = mutableListOf<String>()
        RadioBrowser("t") { url, _ -> asked += url; if (url.endsWith("/json/servers")) servers else throw IOException() }.countClick("uuid-1")
        assertEquals(1, asked.count { it.endsWith("/json/url/uuid-1") })
    }

    @Test
    fun `a found station is saved with the directory's id, a trimmed name and an https logo`() {
        val saved = stationToSave(one, "  My radio ")!!
        assertEquals(RadioStation("rb-uuid-1", "My radio", "https://cdn.example/one.mp3", logoUrl = "https://radio.example/logo.png", added = true), saved)
        assertEquals("Radio One", stationToSave(one, "  ")!!.name)
        assertNull(stationToSave(one.copy(favicon = "http://radio.example/logo.png"), "x")!!.logoUrl)
        assertNull(stationToSave(one.copy(urlResolved = "http://cdn.example/one.mp3"), "x"))
        assertTrue(stationToSave(one.copy(urlResolved = "https://cdn.example/one.mp3?token=1"), "x")!!.resolveOnPlay)
    }

    @Test
    fun `a station the app has, by id or by stream, is marked`() {
        val nrk = RadioStation("nrk-p3", "NRK P3", "https://cdn.example/ONE.mp3/")
        val lists = stationLists(listOf(nrk), emptyList(), setOf("nrk-p3"))
        assertEquals(nrk, alreadyInApp(one, lists))
        val saved = stationToSave(one.copy(urlResolved = "https://moved.example/one.mp3"), "x")!!
        assertEquals(saved, alreadyInApp(one.copy(urlResolved = "https://new.example/one.mp3"), stationLists(emptyList(), listOf(saved), emptySet())))
        assertNull(alreadyInApp(one.copy(uuid = "other", url = "https://x.example/a", urlResolved = null), lists))
    }
}
