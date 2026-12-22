package no.kasseth.ttlauncher.feature.podcast

import no.kasseth.ttlauncher.core.model.EpisodeProgress
import no.kasseth.ttlauncher.core.model.PodcastEpisode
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
        val page = parseNrkEpisodes(episodes, "drivkraft")!!
        assertTrue(page.hasOlder)
        val parsed = page.episodes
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
        assertEquals(EpisodePage(emptyList(), hasOlder = false), parseNrkEpisodes("{}", "x"))
    }

    @Test
    fun theLastPageHasNoOlderEpisodes() {
        val last = episodes.replace(""""next":{"href":"/radio/catalog/podcast/drivkraft/episodes?page=2"}""", """"self":{}""")
        assertFalse(parseNrkEpisodes(last, "drivkraft")!!.hasOlder)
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
    fun searchKeepsPodcastsAndTheirEpisodesOnlyAndEachOnce() {
        val search = """
            {"count":5,"results":{"channels":{"results":[]},
             "categories":{"results":[{"id":"dokumentar","type":"category","title":"Dokumentar"}]},
             "episodes":{"results":[
              {"episodeId":"l_051b","seriesId":"heia_fotball","type":"podcastEpisode","title":"Heia Fotballs julequiz 2015",
               "seriesTitle":"Heia Fotball","date":"2015-12-27T08:00:00+00:00",
               "images":[{"uri":"https://gfx.nrk.no/wide","width":600}],"images_1_1":[{"uri":"https://gfx.nrk.no/sq","width":600}]},
              {"episodeId":"l_051b","seriesId":"heia_fotball","type":"podcastEpisode","title":"Heia Fotballs julequiz 2015"},
              {"episodeId":"p_1","seriesId":"dagsnytt","type":"programEpisode","title":"Dagsnytt"},
              {"seriesId":"heia_fotball","type":"podcastEpisode","title":"No id"}]},
             "series":{"links":{"next":"/radio/search/search?q=historie&skip=10"},"results":[
              {"seriesId":"verdiboersen","type":"customSeason","title":"Norges historie"},
              {"seriesId":"hele_historien","type":"podcast","title":"Hele historien","description":"x"},
              {"seriesId":"afrikas-historie","type":"series","title":"Afrikas historie"},
              {"seriesId":"hele_historien","type":"podcast","title":"Hele historien"},
              {"seriesId":"verdiboersen","type":"podcast","title":" Verdibørsen "},
              {"type":"podcast","title":"No id"}]}}}
        """.trimIndent()
        val found = parseNrkSearch(search)!!
        assertEquals(
            listOf(PodcastShow("hele_historien", "Hele historien"), PodcastShow("verdiboersen", "Verdibørsen")),
            found.shows,
        )
        assertEquals(
            listOf(
                PodcastEpisode(
                    "l_051b",
                    "heia_fotball",
                    "Heia Fotball",
                    "Heia Fotballs julequiz 2015",
                    date = "2015-12-27T08:00:00+00:00",
                    imageUrl = "https://gfx.nrk.no/sq",
                ),
            ),
            found.episodes,
        )
        assertEquals(SearchFound(emptyList(), emptyList()), parseNrkSearch("{}"))
        assertNull(parseNrkSearch("not json"))
    }

    @Test
    fun seasonsAreReadFromTheShowsLinksNewestFirst() {
        val show = """
            {"seasonDisplayType": "month", "_links": {"seasons": [
              {"name": "202504", "href": "/radio/catalog/podcast/heia_fotball/seasons/202504", "title": "April 2025"},
              {"name": "202503", "title": "Mars 2025"},
              {"name": "202503", "title": "Mars 2025"},
              {"name": "", "title": "Uten navn"},
              {"name": "201406"}
            ]}}
        """.trimIndent()
        assertEquals(
            ShowSeasons(byMonth = true, listOf(Season("202504", "April 2025"), Season("202503", "Mars 2025"))),
            parseNrkSeasons(show),
        )
        assertEquals(
            ShowSeasons(byMonth = false, listOf(Season("forskningsfronten", "Forskningsfronten"))),
            parseNrkSeasons(
                """{"seasonDisplayType": "manual", "_links": {"seasons": [{"name": "forskningsfronten", "title": "Forskningsfronten"}]}}""",
            ),
        )
        assertEquals(ShowSeasons(byMonth = false, emptyList()), parseNrkSeasons("{}"))
        assertNull(parseNrkSeasons("not json"))
    }

    @Test
    fun categoriesAreReadInNrksOrder() {
        val pages = """
            {"pages": [{"id": "forstaa", "title": "Nyheter"}, {"id": "sport", "title": "Sport"},
              {"id": "sport", "title": "Sport"}, {"id": "", "title": "Uten id"}, {"id": "barn"}]}
        """.trimIndent()
        assertEquals(listOf(NrkCategory("forstaa", "Nyheter"), NrkCategory("sport", "Sport")), parseNrkCategories(pages))
        assertNull(parseNrkCategories("not json"))
    }

    @Test
    fun aCategoryKeepsOnlyRowsWithPodcastsAndJoinsItsUntitledRowsFirst() {
        val page = """
            {"sections": [
              {"type": "included", "included": {"title": "HERO 2", "plugs": [
                {"type": "podcast", "_links": {"podcast": "/podcasts/cold_front"},
                 "podcast": {"titles": {"title": "Cold Front"}}}]}},
              {"type": "included", "included": {"title": "Podkaster om fotball", "plugs": [
                {"type": "podcastEpisode",
                 "_links": {"podcastEpisode": "/podcasts/oppdatert/episodes/l_811", "podcast": "/podcasts/oppdatert"},
                 "podcastEpisode": {"titles": {"title": "Kampen om keeperplassen", "subtitle": "Nyland"},
                   "duration": "PT17M30S", "imageUrl": "https://gfx.nrk.no/abc", "podcast": {"titles": {"title": "Oppdatert"}}}},
                {"type": "podcastEpisode", "_links": {"podcast": "/podcasts/oppdatert"},
                 "podcastEpisode": {"titles": {"title": "Uten id"}}},
                {"type": "series", "_links": {"series": "/series/dagens"}, "series": {}}]}},
              {"type": "included", "included": {"title": "Kanaler", "plugs": [
                {"type": "channel", "_links": {"channel": "/mediaelement/p1"}, "channel": {}}]}},
              {"type": "included", "included": {"title": "HERO", "plugs": [
                {"type": "podcast", "_links": {"podcast": "/podcasts/loepetid"},
                 "podcast": {"titles": {"title": "Løpetid"}}},
                {"type": "podcast", "_links": {"podcast": "/podcasts/cold_front"},
                 "podcast": {"titles": {"title": "Cold Front"}}}]}}
            ]}
        """.trimIndent()
        assertEquals(
            listOf(
                CategoryRow(
                    null,
                    listOf(PodcastShow("cold_front", "Cold Front"), PodcastShow("loepetid", "Løpetid")),
                    emptyList(),
                ),
                CategoryRow(
                    "Podkaster om fotball",
                    emptyList(),
                    listOf(
                        PodcastEpisode(
                            id = "l_811",
                            showId = "oppdatert",
                            showTitle = "Oppdatert",
                            title = "Kampen om keeperplassen",
                            subtitle = "Nyland",
                            durationMs = 1_050_000,
                            imageUrl = "https://gfx.nrk.no/abc",
                        ),
                    ),
                ),
            ),
            parseNrkCategory(page),
        )
        assertEquals(emptyList<CategoryRow>(), parseNrkCategory("{}"))
        assertNull(parseNrkCategory("not json"))
    }

    @Test
    fun everyCatalogShowIdIsUniqueAndSafe() {
        val ids = PodcastCatalog.shows.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(ids.all { id -> id.all { it.isLetterOrDigit() || it == '_' } })
    }
}
