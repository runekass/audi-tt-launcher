package no.kasseth.ttlauncher.feature.radio

import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import no.kasseth.ttlauncher.core.data.ProfileRepository
import no.kasseth.ttlauncher.core.model.AppHub
import no.kasseth.ttlauncher.core.model.LinkedPhone
import no.kasseth.ttlauncher.core.model.NowPlaying
import no.kasseth.ttlauncher.core.model.PlayingEpisode
import no.kasseth.ttlauncher.core.model.PodcastEpisode
import no.kasseth.ttlauncher.core.model.PodcastShow
import no.kasseth.ttlauncher.core.model.Profile
import no.kasseth.ttlauncher.core.model.RadioStation
import no.kasseth.ttlauncher.core.model.ThemeId
import kotlinx.coroutines.flow.flowOf
import no.kasseth.ttlauncher.core.model.StationLists
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RadioViewModelTest {
    private val a = RadioStation("a", "A", "https://a")
    private val b = RadioStation("b", "B", "https://b")
    private val c = RadioStation("c", "C", "https://c")
    private val stations = listOf(a, b, c)

    /** Plays at once, like a player with a perfect connection. */
    private class FakeControls : RadioControls {
        override val state = MutableStateFlow(RadioState())
        val played = mutableListOf<Pair<String, List<String>>>()
        override fun play(station: RadioStation, queue: List<RadioStation>) {
            played += station.id to queue.map { it.id }
            state.value = RadioState(station.id, RadioStatus.PLAYING)
            this.playerQueue = queue.map { it.id }
        }
        var playerQueue = emptyList<String>()
        override fun setQueue(queue: List<RadioStation>) {
            this.playerQueue = queue.map { it.id }
        }
        override fun playEpisode(episode: PodcastEpisode, audioUrl: String, startMs: Long) {
            state.value = RadioState(
                status = RadioStatus.PLAYING,
                episode = PlayingEpisode(episode.id, episode.showId, episode.showTitle, episode.title),
                positionMs = startMs,
            )
        }
        var resumed = 0
        override fun resume() {
            resumed++
            state.update { it.copy(status = RadioStatus.PLAYING) }
        }
        override fun stop() = state.update { it.copy(status = RadioStatus.STOPPED) }
        val skips = mutableListOf<Int>()
        override fun next() {
            skips += 1
        }
        override fun previous() {
            skips += -1
        }
    }

    private class FakeProfiles(private val failing: Boolean = false) : ProfileRepository {
        override val profiles: Flow<List<Profile>> = emptyFlow()
        val favorites = mutableListOf<Triple<String, String, Boolean>>()
        val lastStations = mutableListOf<Pair<String, String>>()
        override suspend fun add(name: String, copyFrom: String?) = Unit
        override suspend fun rename(id: String, name: String) = Unit
        override suspend fun delete(id: String) = Unit
        override suspend fun setTheme(id: String, theme: ThemeId) = Unit
        override suspend fun setInHub(profileId: String, hub: AppHub, packageName: String, shown: Boolean) = Unit
        override suspend fun linkPhone(profileId: String, phone: LinkedPhone) = Unit
        override suspend fun unlinkPhone(profileId: String, phoneId: String) = Unit
        override suspend fun setRadioFavorite(profileId: String, stationId: String, favorite: Boolean) {
            if (failing) throw IOException("disk full")
            favorites += Triple(profileId, stationId, favorite)
        }
        override suspend fun setLastStation(profileId: String, stationId: String) {
            lastStations += profileId to stationId
        }
        val orders = mutableListOf<Pair<String, List<String>>>()
        override suspend fun orderRadioFavorites(profileId: String, stationIds: List<String>) {
            orders += profileId to stationIds
        }
        val favoritesOnly = mutableListOf<Pair<String, Boolean>>()
        override suspend fun setRadioFavoritesOnly(profileId: String, favoritesOnly: Boolean) {
            this.favoritesOnly += profileId to favoritesOnly
        }
        override suspend fun setPodcastFollowed(profileId: String, show: PodcastShow, followed: Boolean) = Unit
    }

    private val controls = FakeControls()
    private val profiles = MutableStateFlow<List<Profile>?>(null)
    private val activeId = MutableStateFlow<String?>("anna")

    private val asked = mutableListOf<String>()
    private var guideSays: NowPlaying? = null
    private val guide = ProgrammeGuide { channel ->
        asked += channel
        guideSays
    }

    private fun viewModel(repository: ProfileRepository = FakeProfiles(), all: List<RadioStation> = stations) =
        RadioViewModel(controls, repository, profiles, activeId, guide, flowOf(StationLists(all, all)))

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun withAnEpisodeLoadedTheWidgetSkipsInItAndPausesAndResumesIt() = runTest {
        val repository = FakeProfiles()
        profiles.value = listOf(Profile("anna", "Anna", lastStationId = "b"))
        val model = viewModel(repository)
        controls.playEpisode(PodcastEpisode("e1", "drivkraft", "Drivkraft", "Episode 1"), "https://podkast.nrk.no/e1.mp3", 0)
        model.next()
        model.previous()
        assertEquals(listOf(1, -1), controls.skips)
        assertEquals(emptyList<String>(), controls.played.map { it.first })
        model.playOrStop()
        assertEquals(RadioStatus.STOPPED, model.uiState.value.status)
        model.playOrStop()
        assertEquals(1, controls.resumed)
        // The episode is not a station: the last station stays, and the radio's own button plays it.
        assertEquals(emptyList<Pair<String, String>>(), repository.lastStations)
        assertEquals(b, model.uiState.value.station)
        assertEquals(RadioStatus.STOPPED, model.uiState.value.stationStatus)
        model.playOrStopStation()
        assertEquals(listOf("b"), controls.played.map { it.first })
    }

    @Test
    fun showsTheProfilesLastStationUntilSomethingIsPlaying() = runTest {
        profiles.value = listOf(Profile("anna", "Anna", lastStationId = "b"))
        val model = viewModel()
        assertEquals(b, model.uiState.value.station)
        model.playOrStop()
        assertEquals(listOf("b" to listOf("a", "b", "c")), controls.played)
    }

    @Test
    fun withNothingShownPlayStartsTheFirstFavourite() = runTest {
        profiles.value = listOf(Profile("anna", "Anna", radioFavorites = listOf("c", "a")))
        val model = viewModel()
        model.playOrStop()
        assertEquals(listOf("c" to listOf("a", "b", "c")), controls.played)
    }

    @Test
    fun withTheStarFilledNextAndPreviousWrapAroundTheFavourites() = runTest {
        profiles.value = listOf(Profile("anna", "Anna", radioFavorites = listOf("c", "a"), radioFavoritesOnly = true))
        val model = viewModel()
        model.play(a)
        model.next()
        model.previous()
        model.previous()
        assertEquals(listOf("a", "c", "a", "c"), controls.played.map { it.first })
        assertEquals(listOf("c", "a"), controls.playerQueue)
    }

    @Test
    fun withoutTheStarAPlayingFavouriteStepsThroughEveryStation() = runTest {
        profiles.value = listOf(Profile("anna", "Anna", radioFavorites = listOf("c", "a")))
        val model = viewModel()
        model.play(a)
        model.next()
        assertEquals(listOf("a", "b"), controls.played.map { it.first })
    }

    @Test
    fun fillingTheStarIsSavedAndThePlayerStepsThroughFavouritesFromAnyStation() = runTest {
        profiles.value = listOf(Profile("anna", "Anna", radioFavorites = listOf("c", "a")))
        val repository = FakeProfiles()
        val model = viewModel(repository)
        model.play(b)
        assertEquals(listOf("a", "b", "c"), controls.playerQueue)

        model.toggleFavoritesOnly()
        assertEquals(listOf("anna" to true), repository.favoritesOnly)
        // As if saved: the profile comes back with the star filled.
        profiles.value = listOf(Profile("anna", "Anna", radioFavorites = listOf("c", "a"), radioFavoritesOnly = true))
        // B is not a favourite, so it stays first and the steering wheel's Next goes to the first favourite.
        assertEquals(listOf("b", "c", "a"), controls.playerQueue)
        model.next()
        assertEquals("c", controls.played.last().first)
        assertEquals(listOf("c", "a"), controls.playerQueue)
    }

    @Test
    fun nextOnASilentRadioPlays() = runTest {
        profiles.value = listOf(Profile("anna", "Anna", lastStationId = "c"))
        viewModel().next()
        assertEquals(listOf("a"), controls.played.map { it.first })
    }

    @Test
    fun stopsWhenPlaying() = runTest {
        val model = viewModel()
        model.play(a)
        model.playOrStop()
        assertEquals(RadioStatus.STOPPED, model.uiState.value.status)
    }

    @Test
    fun everyStartedStationIsRememberedForTheActiveProfile() = runTest {
        val repository = FakeProfiles()
        val model = viewModel(repository)
        model.play(a)
        // As if changed with the steering wheel.
        controls.state.value = RadioState("b", RadioStatus.CONNECTING)
        controls.state.value = RadioState("b", RadioStatus.PLAYING)
        advanceUntilIdle()
        assertEquals(listOf("anna" to "a", "anna" to "b"), repository.lastStations)
    }

    @Test
    fun nowPlayingIsOnlyShownWhilePlaying() = runTest {
        val model = viewModel()
        controls.state.value = RadioState("a", RadioStatus.RECONNECTING, nowPlaying = "Old song")
        assertNull(model.uiState.value.nowPlaying)
        controls.state.value = RadioState("a", RadioStatus.PLAYING, nowPlaying = "Band - New song")
        assertEquals(NowPlaying(title = "New song", artist = "Band"), model.uiState.value.nowPlaying)
        assertEquals(emptyList<String>(), asked)
    }

    @Test
    fun nrkStationsAskTheGuideEvery30SecondsAndPreferItsAnswer() = runTest {
        val nrk = RadioStation("nrk", "NRK", "https://nrk", nrkChannel = "p3")
        val model = viewModel(all = listOf(nrk))
        controls.state.value = RadioState("nrk", RadioStatus.PLAYING, nowPlaying = "Siesta: Stream says")
        runCurrent()
        // The guide knew nothing, so the stream's text is shown.
        assertEquals(NowPlaying(programme = "Siesta", title = "Stream says"), model.uiState.value.nowPlaying)

        guideSays = NowPlaying(programme = "Siesta", title = "Ordinary", artist = "Alex Warren")
        advanceTimeBy(30_001)
        assertEquals(guideSays, model.uiState.value.nowPlaying)
        assertEquals(listOf("p3", "p3"), asked)

        controls.state.value = RadioState("nrk", RadioStatus.STOPPED)
        advanceTimeBy(60_000)
        assertEquals(listOf("p3", "p3"), asked)
        assertNull(model.uiState.value.nowPlaying)
    }

    @Test
    fun movingAFavouriteSavesTheNewOrderButNotAMoveOffTheEnd() = runTest {
        profiles.value = listOf(Profile("anna", "Anna", radioFavorites = listOf("c", "a", "b")))
        val repository = FakeProfiles()
        val model = viewModel(repository)
        model.moveFavorite(b, -1)
        model.moveFavorite(c, -1)
        assertEquals(listOf("anna" to listOf("c", "b", "a")), repository.orders)
    }

    @Test
    fun favouritesAreSavedForTheActiveProfileAndFailuresReported() = runTest {
        val repository = FakeProfiles()
        viewModel(repository).setFavorite(b, true)
        assertEquals(listOf(Triple("anna", "b", true)), repository.favorites)

        val failing = viewModel(FakeProfiles(failing = true))
        var failures = 0
        val collecting = launch(UnconfinedTestDispatcher(testScheduler)) { failing.saveFailures.collect { failures++ } }
        failing.setFavorite(b, true)
        advanceUntilIdle()
        assertEquals(1, failures)
        collecting.cancel()
    }

    private fun viewModelWith(lists: Flow<StationLists>) =
        RadioViewModel(controls, FakeProfiles(), profiles, activeId, guide, lists)

    @Test
    fun aHiddenStationPlaysOnAndStaysOnTheWallUntilAnotherIsChosen() = runTest {
        profiles.value = listOf(Profile("anna", "Anna", radioFavorites = listOf("b", "c")))
        val lists = MutableStateFlow(StationLists(stations, stations))
        val model = viewModelWith(lists)
        model.play(b)
        lists.value = StationLists(listOf(a, c), stations)
        assertEquals(b, model.uiState.value.station)
        assertEquals(RadioStatus.PLAYING, model.uiState.value.stationStatus)
        assertEquals(listOf(a, b, c), model.uiState.value.stations)
        // Its favourite is kept but not shown.
        assertEquals(listOf("c"), model.uiState.value.favorites)
        model.next()
        assertEquals("c", controls.played.last().first)
        assertEquals(listOf(a, c), model.uiState.value.stations)
    }

    @Test
    fun aDeletedStationPlaysOnUntilAnotherIsChosen() = runTest {
        val added = RadioStation("rb-x", "X", "https://x", added = true)
        val all = stations + added
        val lists = MutableStateFlow(StationLists(all, all))
        val model = viewModelWith(lists)
        model.play(added)
        lists.value = StationLists(stations, stations)
        assertEquals(added, model.uiState.value.station)
        assertEquals(listOf(a, b, c, added), model.uiState.value.stations)
        model.next()
        assertEquals(stations, model.uiState.value.stations)
    }

    @Test
    fun aHiddenLastStationIsNotStartedAgain() = runTest {
        profiles.value = listOf(Profile("anna", "Anna", lastStationId = "b"))
        val model = viewModelWith(flowOf(StationLists(listOf(a, c), stations)))
        assertNull(model.uiState.value.station)
        model.playOrStop()
        assertEquals("a", controls.played.single().first)
    }

    @Test
    fun nextAndPreviousWorkWithOneTwoFiveAndFortyStations() = runTest {
        for (count in listOf(1, 2, 5, 40)) {
            val all = (1..count).map { RadioStation("s$it", "Station $it", "https://s$it") }
            controls.played.clear()
            val model = viewModelWith(flowOf(StationLists(all, all)))
            model.play(all.first())
            model.next()
            model.previous()
            model.previous()
            val expected = listOf(all[0], all[1 % count], all[0], all[Math.floorMod(-1, count)]).map { it.id }
            assertEquals("with $count stations", expected, controls.played.map { it.first })
            assertEquals("with $count stations", all, model.uiState.value.stations)
        }
    }
}
