package no.kasseth.ttlauncher.feature.podcast

import no.kasseth.ttlauncher.core.model.EpisodeProgress
import no.kasseth.ttlauncher.core.model.PodcastShow
import no.kasseth.ttlauncher.core.model.episodeMediaId
import no.kasseth.ttlauncher.core.model.formatDuration
import no.kasseth.ttlauncher.core.model.parseEpisodeMediaId
import no.kasseth.ttlauncher.core.model.resumePosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The JSON is trimmed from NRK's real answers on 2026-12-22. */
class PodcastTest {
    private val episodes = """
        {"_links":{"next":{"href":"/radio/catalog/podcast/drivkraft/episodes?page=2"}},"seriesType":"standard",
         "_embedded":{"episodes":[
          {"_links":{"series":{"name":"drivkraft","href":"/radio/catalog/podcast/drivkraft","title":"Drivkraft"}},
           "id":"7074b8b23937f8cb04524b4ea795e110","episodeId":"l_a718e3a5",
           "titles":{"title":"Ingar Helge Gimle","subtitle":"Skuespilleren elsker å shoppe. \n"},
           "originalTitle":"Drivkraft","squareImage":[{"url":"https://gfx.nrk.no/ep300","width":300}],
           "duration":"PT57M13S","date":"2026-12-17T13:23:00+01:00","durationInSeconds":3433},
          {"episodeId":"l_no_title","titles":{"title":"  "}},
          {"titles":{"title":"No id"}}]}}
    """.trimIndent()

    private val manifest = """
        {"playability":"playable","streamingMode":"onDemand",
         "playable":{"duration":"PT57M13S","assets":[{"url":"https://podkast.nrk.no/fil/drivkraft/a718.mp3",
          "format":"MP3","mimeType":"audio/mp3","encrypted":false}]}}
    """.trimIndent()

    @Test
    fun episodesWithoutIdOrTitleAreLeftOut() {
        val parsed = parseNrkEpisodes(episodes, "drivkraft")!!
        assertEquals(1, parsed.size)
        val episode = parsed.single()
        assertEquals("l_a718e3a5", episode.id)
        assertEquals("Drivkraft", episode.showTitle)
        assertEquals("Ingar Helge Gimle", episode.title)
        assertEquals("Skuespilleren elsker å shoppe.", episode.subtitle)
        assertEquals(3_433_000L, episode.durationMs)
        assertEquals("2026-12-17T13:23:00+01:00", episode.date)
        // Only a smaller picture: the largest there is.
        assertEquals("https://gfx.nrk.no/ep300", episode.imageUrl)
    }

    @Test
    fun brokenAnswersGiveNothing() {
        assertNull(parseNrkEpisodes("Could not find episodes for podcast abels-taarn", "abels-taarn"))
        assertNull(parseNrkEpisodes("<html>", "x"))
        assertNull(parseNrkManifest("{"))
        assertEquals(emptyList<Any>(), parseNrkEpisodes("{}", "x"))
    }

    @Test
    fun theManifestGivesTheMp3OnlyWhenPlayableAndOnNrksServer() {
        assertEquals("https://podkast.nrk.no/fil/drivkraft/a718.mp3", parseNrkManifest(manifest))
        assertNull(parseNrkManifest(manifest.replace("\"playable\",", "\"nonPlayable\",")))
        assertNull(parseNrkManifest(manifest.replace("https://podkast.nrk.no", "https://example.com")))
        assertNull(parseNrkManifest(manifest.replace("https://podkast", "http://podkast")))
    }

    @Test
    fun onlyNrksPodcastServerOverHttpsCountsAsEpisodeAudio() {
        assertTrue(isNrkAudio("https://podkast.nrk.no/fil/x.mp3"))
        assertFalse(isNrkAudio("https://podkast.nrk.no.example.com/x.mp3"))
        assertFalse(isNrkAudio("http://podkast.nrk.no/x.mp3"))
        assertFalse(isNrkAudio("file:///sdcard/x.mp3"))
        assertFalse(isNrkAudio("not a url"))
    }

    @Test
    fun anEpisodeResumesAFewSecondsBeforeWhereItStoppedOrFromTheStartWhenFinished() {
        assertEquals(0L, resumePosition(null))
        assertEquals(55_000L, resumePosition(EpisodeProgress("e", "s", positionMs = 60_000, durationMs = 600_000)))
        assertEquals(0L, resumePosition(EpisodeProgress("e", "s", positionMs = 2_000, durationMs = 600_000)))
        assertEquals(0L, resumePosition(EpisodeProgress("e", "s", positionMs = 590_000, durationMs = 600_000)))
        // Unknown length: never counted as finished.
        assertEquals(995_000L, resumePosition(EpisodeProgress("e", "s", positionMs = 1_000_000, durationMs = 0)))
    }

    @Test
    fun durationsReadLikeAClock() {
        assertEquals("0:00", formatDuration(0))
        assertEquals("57:13", formatDuration(3_433_000))
        assertEquals("1:02:05", formatDuration(3_725_000))
    }

    @Test
    fun episodeMediaIdsRoundTripAndNeverMatchAStation() {
        val id = episodeMediaId("drivkraft", "l_a718e3a5")
        assertEquals("drivkraft" to "l_a718e3a5", parseEpisodeMediaId(id))
        assertNull(parseEpisodeMediaId("nrk_p3"))
        assertNull(parseEpisodeMediaId(null))
        assertNull(parseEpisodeMediaId("nrkpodcast/only"))
    }

    @Test
    fun searchKeepsPodcastsOnlyAndEachOnce() {
        val search = """
            {"count":5,"results":{"channels":{"results":[]},
             "categories":{"results":[{"id":"dokumentar","type":"category","title":"Dokumentar"}]},
             "series":{"links":{"next":"/radio/search/search?q=historie&skip=10"},"results":[
              {"seriesId":"verdiboersen","type":"customSeason","title":"Norges historie"},
              {"seriesId":"hele_historien","type":"podcast","title":"Hele historien","description":"x"},
              {"seriesId":"afrikas-historie","type":"series","title":"Afrikas historie"},
              {"seriesId":"hele_historien","type":"podcast","title":"Hele historien"},
              {"seriesId":"verdiboersen","type":"podcast","title":" Verdibørsen "},
              {"type":"podcast","title":"No id"}]}}}
        """.trimIndent()
        assertEquals(
            listOf(PodcastShow("hele_historien", "Hele historien"), PodcastShow("verdiboersen", "Verdibørsen")),
            parseNrkSearch(search),
        )
        assertEquals(emptyList<PodcastShow>(), parseNrkSearch("{}"))
        assertNull(parseNrkSearch("not json"))
    }

    @Test
    fun everyCatalogShowIdIsUniqueAndSafe() {
        val ids = PodcastCatalog.shows.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(ids.all { id -> id.all { it.isLetterOrDigit() || it == '_' } })
    }
}
