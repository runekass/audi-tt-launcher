package no.kasseth.ttlauncher.feature.radio

import androidx.media3.common.MediaMetadata
import java.io.File
import no.kasseth.ttlauncher.core.model.NowPlaying
import no.kasseth.ttlauncher.core.model.RadioStation
import no.kasseth.ttlauncher.core.model.moved
import no.kasseth.ttlauncher.core.model.parseStreamTitle
import no.kasseth.ttlauncher.core.model.playerQueue
import no.kasseth.ttlauncher.core.model.radioQueue
import no.kasseth.ttlauncher.core.model.stepIn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RadioTest {
    private val a = RadioStation("a", "A", "https://a")
    private val b = RadioStation("b", "B", "https://b")
    private val c = RadioStation("c", "C", "https://c")
    private val all = listOf(a, b, c)

    @Test
    fun withTheStarFilledNextStepsThroughFavouritesInTheirOrder() =
        assertEquals(listOf(c, a), radioQueue(all, favourites = listOf("c", "a"), favouritesOnly = true))

    @Test
    fun withoutTheStarOrWithoutFavouritesNextStepsThroughAll() {
        assertEquals(all, radioQueue(all, favourites = listOf("c"), favouritesOnly = false))
        assertEquals(all, radioQueue(all, favourites = emptyList(), favouritesOnly = true))
        assertEquals(all, radioQueue(all, favourites = listOf("gone"), favouritesOnly = true))
    }

    @Test
    fun removedStationsAreLeftOutOfFavourites() =
        assertEquals(listOf(b), radioQueue(all, favourites = listOf("gone", "b"), favouritesOnly = true))

    @Test
    fun stepsWrapAroundAndAStationOutsideTheQueueGoesToItsEnds() {
        val favourites = listOf(c, a)
        assertEquals(c, stepIn(favourites, "a", 1))
        assertEquals(a, stepIn(favourites, "c", -1))
        assertEquals(c, stepIn(favourites, "b", 1))
        assertEquals(a, stepIn(favourites, "b", -1))
        assertNull(stepIn(emptyList(), "b", 1))
    }

    @Test
    fun thePlayerGetsThePlayingStationFirstIfItIsOutsideTheQueue() {
        assertEquals(listOf(b, c, a), playerQueue(listOf(c, a), b))
        assertEquals(listOf(c, a), playerQueue(listOf(c, a), a))
    }

    @Test
    fun catalogHasUniqueIdsAndSecureAddresses() {
        val stations = StationCatalog.stations
        assertEquals(stations.size, stations.map { it.id }.toSet().size)
        assertTrue(stations.all { it.streamUrl.startsWith("https://") && it.name.isNotBlank() })
    }

    /** Ids are stored as favourites and last station; changing one silently loses them. */
    @Test
    fun catalogIdsStayTheSame() = assertEquals(
        listOf(
            "nrk-p1-trondelag", "nrk-p2", "nrk-p3", "nrk-mp3", "nrk-nyheter", "nrk-klassisk", "nrk-jazz",
            "p4", "p5-hits", "nrj", "radio-norge", "radio-rock",
        ),
        StationCatalog.stations.map { it.id },
    )

    @Test
    fun nowPlayingIgnoresTitlesThatOnlyRepeatTheStation() {
        fun title(text: String?) = MediaMetadata.Builder().setTitle(text).build()
        assertEquals("Morgen med P3", nowPlaying(title(" Morgen med P3 "), b))
        assertNull(nowPlaying(title("b"), b))
        assertNull(nowPlaying(title("  "), b))
        assertNull(nowPlaying(title(null), b))
    }

    @Test
    fun movingStopsAtTheEnds() {
        val ids = listOf("a", "b", "c")
        assertEquals(listOf("b", "a", "c"), moved(ids, "b", -1))
        assertEquals(listOf("a", "c", "b"), moved(ids, "b", 1))
        assertEquals(ids, moved(ids, "a", -1))
        assertEquals(ids, moved(ids, "c", 5))
        assertEquals(ids, moved(ids, "gone", 1))
    }

    @Test
    fun carouselHasNoEnds() {
        assertEquals(0f, wrap(0f, 12), 0f)
        assertEquals(1f, wrap(-11f, 12), 0f)
        assertEquals(-1f, wrap(11f, 12), 0f)
        assertEquals(-6f, wrap(6f, 12), 0f)
        assertEquals(0.5f, wrap(12.5f, 12), 0f)
    }

    @Test
    fun everyLogoIsSecureAndEveryBundledLogoExists() {
        val stations = StationCatalog.stations
        assertTrue(stations.mapNotNull { it.logoUrl }.all { it.startsWith("https://") })
        // Unit tests run in the module folder.
        val missing = stations.mapNotNull { it.logoAsset }.filterNot { File("src/main/assets/logos/$it").isFile }
        assertEquals(emptyList<String>(), missing)
    }

    private val nrk = RadioStation("nrk-p3", "NRK P3", "https://p3", nrkChannel = "p3")

    @Test
    fun nrkStreamTitlesAreProgrammeThenItem() {
        assertEquals(
            NowPlaying(programme = "Siesta", title = "Vi sjekker livsgnisten"),
            parseStreamTitle("Siesta: Vi sjekker livsgnisten", nrk),
        )
        assertEquals(NowPlaying(title = "Dagsnytt"), parseStreamTitle("Dagsnytt", nrk))
    }

    @Test
    fun otherStreamTitlesAreArtistAndSongOrTheProgramme() {
        assertEquals(
            NowPlaying(title = "Ordinary", artist = "Alex Warren"),
            parseStreamTitle("Alex Warren - Ordinary", a),
        )
        assertEquals(
            NowPlaying(programme = "P4 direkte med Jan Normann"),
            parseStreamTitle("P4 direkte med Jan Normann", a),
        )
        assertNull(parseStreamTitle(" A ", a))
        assertNull(parseStreamTitle("", a))
        assertNull(parseStreamTitle(null, a))
    }

    @Test
    fun nowPlayingFitsOnOneLine() {
        assertEquals(
            "Siesta · Ordinary – Alex Warren",
            NowPlaying(programme = "Siesta", title = "Ordinary", artist = "Alex Warren").oneLine,
        )
        assertEquals("Siesta", NowPlaying(programme = "Siesta").oneLine)
    }

    @Test
    fun nrkGuideTakesTheElementOnNow() {
        val json = """
            [
              {"title":"Old song","description":"Old band","type":"Music","relativeTimeType":"Past"},
              {"title":"Ordinary","description":"Alex Warren","type":"Music","programTitle":"Siesta",
               "imageUrl":"https://gfx.nrk.no/cover","relativeTimeType":"Present","startTime":"/Date(1)/"},
              {"title":"Next song","type":"Music","relativeTimeType":"Future"}
            ]
        """.trimIndent()
        assertEquals(
            NowPlaying("Siesta", "Ordinary", "Alex Warren", "https://gfx.nrk.no/cover"),
            parseNrkLiveElements(json),
        )
    }

    @Test
    fun nrkGuideKeepsDescriptionsOfTalkAndInsecureImagesOut() {
        val json = """
            [{"title":"Dagsnytt","description":"Nyheter fra NRK","type":"News",
              "imageUrl":"http://gfx.nrk.no/x","relativeTimeType":"Present"}]
        """.trimIndent()
        assertEquals(NowPlaying(title = "Dagsnytt"), parseNrkLiveElements(json))
        assertNull(parseNrkLiveElements("[]"))
        assertNull(parseNrkLiveElements("not json"))
    }
}
