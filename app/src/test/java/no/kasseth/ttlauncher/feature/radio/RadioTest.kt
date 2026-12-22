package no.kasseth.ttlauncher.feature.radio

import androidx.media3.common.MediaMetadata
import no.kasseth.ttlauncher.core.model.RadioStation
import no.kasseth.ttlauncher.core.model.radioQueue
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
    fun aPlayingFavouriteStepsThroughFavouritesInTheirOrder() =
        assertEquals(listOf(c, a), radioQueue(all, favourites = listOf("c", "a"), current = "a"))

    @Test
    fun anyOtherStationStepsThroughAll() {
        assertEquals(all, radioQueue(all, favourites = listOf("c"), current = "b"))
        assertEquals(all, radioQueue(all, favourites = listOf("c"), current = null))
    }

    @Test
    fun removedStationsAreLeftOutOfFavourites() =
        assertEquals(listOf(b), radioQueue(all, favourites = listOf("gone", "b"), current = "b"))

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
}
