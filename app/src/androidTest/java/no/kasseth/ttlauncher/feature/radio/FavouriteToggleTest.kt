package no.kasseth.ttlauncher.feature.radio

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import no.kasseth.ttlauncher.core.model.RadioStation
import no.kasseth.ttlauncher.feature.podcast.PodcastHandle
import no.kasseth.ttlauncher.feature.podcast.PodcastUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A long press on the large station adds it to the favourites, and the next one removes it again. Before the
 * fix the toggle kept the favourites from when the screen opened, so it only ever added.
 *
 * Only on the emulator, never on the head unit: instrumented tests erase the app's data there.
 */
@RunWith(AndroidJUnit4::class)
class FavouriteToggleTest {
    @get:Rule
    val compose = createComposeRule()

    private val stations = listOf(
        RadioStation("one", "Station One", "https://example.invalid/one"),
        RadioStation("two", "Station Two", "https://example.invalid/two"),
    )

    @Test
    fun aSecondLongPressRemovesTheFavourite() {
        var favorites by mutableStateOf(emptyList<String>())
        compose.setContent {
            RadioScreen(
                radio = RadioHandle(RadioUiState(stations = stations, favorites = favorites, station = stations[0]), {}, {}, {}, {}),
                podcast = noPodcasts(),
                onPlay = {},
                onPlayOrStopStation = {},
                onSetFavorite = { station, favorite -> favorites = if (favorite) favorites + station.id else favorites - station.id },
                onMoveFavorite = { _, _ -> },
                onClose = {},
            )
        }
        val large = compose.onNode(hasContentDescription("Station One") and isSelected())
        large.performTouchInput { longClick() }
        compose.waitForIdle()
        assertEquals(listOf("one"), favorites)
        large.performTouchInput { longClick() }
        compose.waitForIdle()
        assertEquals(emptyList<String>(), favorites)
    }

    private fun noPodcasts() = PodcastHandle(
        state = PodcastUiState(),
        onChoose = {}, onPlay = {}, onPlayOrPause = {}, onSkipBack = {}, onSkipForward = {}, onRetry = {},
        onSetFollowed = { _, _ -> }, onSearch = {}, onClearSearch = {}, onLoadOlder = {}, onLoadSeasons = {},
        onChooseSeason = {}, onSearchShow = {}, onClearShowSearch = {}, onLoadCategories = {}, onOpenCategory = {},
        onCloseCategory = {},
    )
}
