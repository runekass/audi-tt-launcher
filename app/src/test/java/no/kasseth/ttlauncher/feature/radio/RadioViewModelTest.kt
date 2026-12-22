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
import no.kasseth.ttlauncher.core.model.Profile
import no.kasseth.ttlauncher.core.model.RadioStation
import no.kasseth.ttlauncher.core.model.ThemeId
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
        }
        override fun stop() = state.update { it.copy(status = RadioStatus.STOPPED) }
        override fun next() = Unit
        override fun previous() = Unit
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
        RadioViewModel(controls, repository, profiles, activeId, guide, all)

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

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
        assertEquals(listOf("c" to listOf("c", "a")), controls.played)
    }

    @Test
    fun nextAndPreviousWrapAroundTheFavourites() = runTest {
        profiles.value = listOf(Profile("anna", "Anna", radioFavorites = listOf("c", "a")))
        val model = viewModel()
        model.play(a)
        model.next()
        model.previous()
        model.previous()
        assertEquals(listOf("a", "c", "a", "c"), controls.played.map { it.first })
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
}
