package no.kasseth.ttlauncher.feature.podcast

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import no.kasseth.ttlauncher.core.data.PodcastProgressRepository
import no.kasseth.ttlauncher.core.data.ProfileRepository
import no.kasseth.ttlauncher.core.model.AppHub
import no.kasseth.ttlauncher.core.model.EpisodeProgress
import no.kasseth.ttlauncher.core.model.LinkedPhone
import no.kasseth.ttlauncher.core.model.PlayingEpisode
import no.kasseth.ttlauncher.core.model.PodcastEpisode
import no.kasseth.ttlauncher.core.model.PodcastShow
import no.kasseth.ttlauncher.core.model.Profile
import no.kasseth.ttlauncher.core.model.RadioStation
import no.kasseth.ttlauncher.core.model.ThemeId
import no.kasseth.ttlauncher.feature.radio.RadioControls
import no.kasseth.ttlauncher.feature.radio.RadioState
import no.kasseth.ttlauncher.feature.radio.RadioStatus
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PodcastViewModelTest {
    private val drivkraft = PodcastShow("drivkraft", "Drivkraft")
    private val krim = PodcastShow("krimrommet", "Krimrommet")
    private val catalog = listOf(drivkraft, krim)
    private val e1 = PodcastEpisode("e1", "drivkraft", "Drivkraft", "Episode 1", durationMs = 600_000)
    private val e2 = PodcastEpisode("e2", "krimrommet", "Krimrommet", "Case 2", durationMs = 900_000)

    private class FakeControls : RadioControls {
        override val state = MutableStateFlow(RadioState())
        val started = mutableListOf<Triple<String, String, Long>>()
        override fun play(station: RadioStation, queue: List<RadioStation>) = Unit
        override fun setQueue(queue: List<RadioStation>) = Unit
        override fun playEpisode(episode: PodcastEpisode, audioUrl: String, startMs: Long) {
            started += Triple(episode.id, audioUrl, startMs)
            state.value = RadioState(
                status = RadioStatus.CONNECTING,
                episode = PlayingEpisode(episode.id, episode.showId, episode.showTitle, episode.title),
                positionMs = startMs,
                durationMs = episode.durationMs,
            )
        }
        override fun resume() = state.update { it.copy(status = RadioStatus.PLAYING) }
        override fun stop() = state.update { it.copy(status = RadioStatus.STOPPED) }
        override fun next() = Unit
        override fun previous() = Unit
        fun at(status: RadioStatus, positionMs: Long) = state.update { it.copy(status = status, positionMs = positionMs) }
    }

    private class FakeSource(private val audio: String? = "https://podkast.nrk.no/fil/x.mp3") : PodcastSource {
        val asked = mutableListOf<Pair<String, Int>>()
        var episodes: Map<String, List<PodcastEpisode>> = emptyMap()
        var pageSize = 30
        var failing = false
        /** A season's episodes are kept under "show/season". */
        override suspend fun episodes(showId: String, page: Int, count: Int, seasonId: String?): EpisodePage? {
            val key = if (seasonId == null) showId else "$showId/$seasonId"
            asked += key to page
            if (failing) return null
            val all = episodes[key] ?: return null
            return EpisodePage(all.drop((page - 1) * pageSize).take(pageSize), hasOlder = all.size > page * pageSize)
        }
        var seasons: ShowSeasons? = null
        val seasonsAsked = mutableListOf<String>()
        override suspend fun seasons(showId: String): ShowSeasons? {
            seasonsAsked += showId
            return seasons
        }
        var categories: List<NrkCategory>? = null
        var categoriesAsked = 0
        override suspend fun categories(): List<NrkCategory>? {
            categoriesAsked++
            return categories
        }
        var rows: Map<String, List<CategoryRow>> = emptyMap()
        val categoryAsked = mutableListOf<String>()
        override suspend fun category(id: String): List<CategoryRow>? {
            categoryAsked += id
            return rows[id]
        }
        override suspend fun audioUrl(episodeId: String) = audio
        var found: SearchFound? = SearchFound(emptyList(), emptyList())
        val searches = mutableListOf<String>()
        override suspend fun search(query: String): SearchFound? {
            searches += query
            return found
        }
    }

    private class FakeProgress : PodcastProgressRepository {
        override val progress = MutableStateFlow<Map<String, EpisodeProgress>>(emptyMap())
        val saved = mutableListOf<EpisodeProgress>()
        override suspend fun save(progress: EpisodeProgress) {
            saved += progress
            this.progress.update { it + (progress.episodeId to progress) }
        }
    }

    private class FakeProfiles : ProfileRepository {
        override val profiles: Flow<List<Profile>> = emptyFlow()
        val follows = mutableListOf<Triple<String, PodcastShow, Boolean>>()
        override suspend fun add(name: String, copyFrom: String?) = Unit
        override suspend fun rename(id: String, name: String) = Unit
        override suspend fun delete(id: String) = Unit
        override suspend fun setTheme(id: String, theme: ThemeId) = Unit
        override suspend fun setInHub(profileId: String, hub: AppHub, packageName: String, shown: Boolean) = Unit
        override suspend fun linkPhone(profileId: String, phone: LinkedPhone) = Unit
        override suspend fun unlinkPhone(profileId: String, phoneId: String) = Unit
        override suspend fun setRadioFavorite(profileId: String, stationId: String, favorite: Boolean) = Unit
        override suspend fun orderRadioFavorites(profileId: String, stationIds: List<String>) = Unit
        override suspend fun setLastStation(profileId: String, stationId: String) = Unit
        override suspend fun setRadioFavoritesOnly(profileId: String, favoritesOnly: Boolean) = Unit
        override suspend fun setPodcastFollowed(profileId: String, show: PodcastShow, followed: Boolean) {
            follows += Triple(profileId, show, followed)
        }
    }

    private val controls = FakeControls()
    private val source = FakeSource().apply { episodes = mapOf("drivkraft" to listOf(e1), "krimrommet" to listOf(e2)) }
    private val progress = FakeProgress()
    private val repository = FakeProfiles()
    private val profiles = MutableStateFlow<List<Profile>?>(listOf(Profile("anna", "Anna")))
    private val activeId = MutableStateFlow<String?>("anna")

    private fun viewModel(source: PodcastSource = this.source) =
        PodcastViewModel(controls, repository, progress, source, profiles, activeId, catalog)

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun followingNothingListsEveryShowAndTheFirstShowsEpisodes() = runTest {
        val state = viewModel().uiState.value
        assertTrue(state.followsNone)
        assertEquals(catalog, state.shows)
        assertEquals(drivkraft, state.show)
        assertEquals(EpisodeList.Ready(listOf(e1)), state.episodes)
    }

    @Test
    fun followedShowsAreListedInTheirOrderAndChoosingOneListsItsEpisodes() = runTest {
        val found = PodcastShow("hele_historien", "Hele historien")
        // Version 9 saved no titles: the catalog's is used, or else the id.
        val follows = listOf(PodcastShow("krimrommet", ""), found, PodcastShow("gone", ""), drivkraft)
        profiles.value = listOf(Profile("anna", "Anna", podcastShows = follows))
        val model = viewModel()
        assertEquals(listOf(krim, found, PodcastShow("gone", "gone"), drivkraft), model.uiState.value.shows)
        assertEquals(krim, model.uiState.value.show)
        model.choose(drivkraft)
        assertEquals(EpisodeList.Ready(listOf(e1)), model.uiState.value.episodes)
    }

    @Test
    fun aFailedListCanBeAskedForAgain() = runTest {
        val flaky = FakeSource()
        val model = viewModel(flaky)
        assertEquals(EpisodeList.Failed, model.uiState.value.episodes)
        flaky.episodes = mapOf("drivkraft" to listOf(e1))
        model.retry()
        assertEquals(EpisodeList.Ready(listOf(e1)), model.uiState.value.episodes)
    }

    @Test
    fun anEpisodeStartsAFewSecondsBeforeWhereItWasLeft() = runTest {
        progress.progress.value = mapOf("e1" to EpisodeProgress("e1", "drivkraft", 120_000, 600_000))
        val model = viewModel()
        model.play(e1)
        assertEquals(listOf(Triple("e1", "https://podkast.nrk.no/fil/x.mp3", 115_000L)), controls.started)
    }

    @Test
    fun withoutAnAudioFileNothingStartsAndTheUserIsTold() = runTest {
        val model = viewModel(FakeSource(audio = null).apply { episodes = source.episodes })
        var told = 0
        val watching = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.failures.collect { told++ } }
        model.play(e1)
        assertEquals(emptyList<Any>(), controls.started)
        assertEquals(1, told)
        watching.cancel()
    }

    @Test
    fun thePlaceIsSavedEveryTenSecondsWhilePlayingAndAtOnceOnPause() = runTest {
        val model = viewModel()
        model.play(e1)
        // Still loading: nothing saved.
        assertEquals(emptyList<Any>(), progress.saved)
        controls.at(RadioStatus.PLAYING, 1_000)
        controls.at(RadioStatus.PLAYING, 5_000)
        controls.at(RadioStatus.PLAYING, 11_000)
        controls.at(RadioStatus.PLAYING, 12_000)
        controls.at(RadioStatus.STOPPED, 13_500)
        assertEquals(listOf(1_000L, 11_000L, 13_500L), progress.saved.map { it.positionMs })
        assertEquals(EpisodeProgress("e1", "drivkraft", 13_500, 600_000), progress.saved.last())
        assertEquals(RadioStatus.STOPPED, model.uiState.value.status)
    }

    @Test
    fun followingIsSavedForTheActiveProfileWithTheShowsTitle() = runTest {
        viewModel().setFollowed(krim, true)
        assertEquals(listOf(Triple("anna", krim, true)), repository.follows)
    }

    @Test
    fun searchingListsWhatNrkFindsAndAShowFoundCanBeOpenedWithoutFollowingIt() = runTest {
        val found = PodcastShow("hele_historien", "Hele historien")
        val e3 = PodcastEpisode("e3", "hele_historien", "Hele historien", "Del 1")
        source.found = SearchFound(listOf(found), listOf(e3))
        source.episodes = source.episodes + ("hele_historien" to listOf(e3))
        val model = viewModel()
        model.search("  historie ")
        assertEquals(listOf("historie"), source.searches)
        assertEquals(PodcastSearch.Done("historie", listOf(found), listOf(e3)), model.uiState.value.search)
        model.choose(found)
        assertEquals(found, model.uiState.value.show)
        assertEquals(EpisodeList.Ready(listOf(e3)), model.uiState.value.episodes)
        assertTrue(model.uiState.value.followsNone)
        model.clearSearch()
        assertEquals(PodcastSearch.Idle, model.uiState.value.search)
    }

    @Test
    fun aFailedOrEmptySearchSaysSoAndBlankSearchesAreNotSent() = runTest {
        val model = viewModel()
        model.search("   ")
        assertEquals(PodcastSearch.Idle, model.uiState.value.search)
        assertEquals(emptyList<String>(), source.searches)
        source.found = null
        model.search("krim")
        assertEquals(PodcastSearch.Failed("krim"), model.uiState.value.search)
        source.found = SearchFound(emptyList(), emptyList())
        model.search("zzz")
        assertEquals(PodcastSearch.Done("zzz", emptyList()), model.uiState.value.search)
    }

    @Test
    fun olderEpisodesAreAddedAPageAtATimeUntilTheOldest() = runTest {
        val many = (1..5).map { PodcastEpisode("h$it", "drivkraft", "Drivkraft", "Episode $it") }
        source.episodes = mapOf("drivkraft" to many)
        source.pageSize = 2
        val model = viewModel()
        assertEquals(EpisodeList.Ready(many.take(2), hasOlder = true), model.uiState.value.episodes)
        model.loadOlder()
        assertEquals(EpisodeList.Ready(many.take(4), hasOlder = true), model.uiState.value.episodes)
        model.loadOlder()
        assertEquals(EpisodeList.Ready(many, hasOlder = false), model.uiState.value.episodes)
        // Nothing more to ask for.
        model.loadOlder()
        assertEquals(listOf(1, 2, 3), source.asked.map { it.second })
    }

    @Test
    fun aFailedPageOfOlderEpisodesKeepsTheListAndCanBeTriedAgain() = runTest {
        val many = (1..3).map { PodcastEpisode("h$it", "drivkraft", "Drivkraft", "Episode $it") }
        source.episodes = mapOf("drivkraft" to many)
        source.pageSize = 2
        val model = viewModel()
        source.failing = true
        model.loadOlder()
        assertEquals(EpisodeList.Ready(many.take(2), hasOlder = true, olderFailed = true), model.uiState.value.episodes)
        source.failing = false
        model.loadOlder()
        assertEquals(EpisodeList.Ready(many, hasOlder = false), model.uiState.value.episodes)
    }

    @Test
    fun seasonsAreFetchedWhenAskedForAndOnceForEachShow() = runTest {
        val months = ShowSeasons(byMonth = true, listOf(Season("201406", "Juni 2014")))
        val model = viewModel()
        assertNull(model.uiState.value.seasons)
        assertEquals(emptyList<String>(), source.seasonsAsked)
        model.loadSeasons()
        assertEquals(SeasonList.Failed, model.uiState.value.seasons)
        source.seasons = months
        model.loadSeasons()
        assertEquals(SeasonList.Ready(months), model.uiState.value.seasons)
        model.choose(krim)
        assertNull(model.uiState.value.seasons)
        model.choose(drivkraft)
        model.loadSeasons()
        assertEquals(SeasonList.Ready(months), model.uiState.value.seasons)
        assertEquals(listOf("drivkraft", "drivkraft"), source.seasonsAsked)
    }

    @Test
    fun aChosenSeasonListsItsEpisodesUntilAnotherShowIsChosen() = runTest {
        val june = Season("201406", "Juni 2014")
        val old = PodcastEpisode("old", "drivkraft", "Drivkraft", "VM-start")
        source.episodes = source.episodes + ("drivkraft/201406" to listOf(old))
        val model = viewModel()
        model.chooseSeason(june)
        assertEquals(june, model.uiState.value.season)
        assertEquals(EpisodeList.Ready(listOf(old)), model.uiState.value.episodes)
        model.chooseSeason(null)
        assertEquals(EpisodeList.Ready(listOf(e1)), model.uiState.value.episodes)
        model.chooseSeason(june)
        model.choose(krim)
        model.choose(drivkraft)
        assertNull(model.uiState.value.season)
        assertEquals(EpisodeList.Ready(listOf(e1)), model.uiState.value.episodes)
    }

    @Test
    fun searchingAShowSendsItsNameAndKeepsOnlyItsEpisodes() = runTest {
        val other = PodcastEpisode("x1", "krimrommet", "Krimrommet", "Solskjær")
        val hit = PodcastEpisode("d9", "drivkraft", "Drivkraft", "Solskjær og Molde")
        source.found = SearchFound(listOf(krim), listOf(other, hit))
        val model = viewModel()
        model.searchShow(" solskjær ")
        assertEquals(listOf("Drivkraft solskjær"), source.searches)
        assertEquals(PodcastSearch.Done("solskjær", emptyList(), listOf(hit)), model.uiState.value.showSearch)
        assertEquals(PodcastSearch.Idle, model.uiState.value.search)
        model.choose(krim)
        assertEquals(PodcastSearch.Idle, model.uiState.value.showSearch)
    }

    @Test
    fun categoriesAreFetchedOnceAndAgainOnlyAfterAFailure() = runTest {
        val sport = NrkCategory("sport", "Sport")
        val model = viewModel()
        assertNull(model.uiState.value.browse.categories)
        model.loadCategories()
        assertEquals(Fetched.Failed, model.uiState.value.browse.categories)
        source.categories = listOf(sport)
        model.loadCategories()
        model.loadCategories()
        assertEquals(Fetched.Ready(listOf(sport)), model.uiState.value.browse.categories)
        assertEquals(2, source.categoriesAsked)
    }

    @Test
    fun aCategoryOpenedListsItsRowsAndIsFetchedAfreshEachTime() = runTest {
        val sport = NrkCategory("sport", "Sport")
        val row = CategoryRow("Podkaster om fotball", listOf(krim), listOf(e1))
        val model = viewModel()
        model.openCategory(sport)
        assertEquals(NrkBrowse(open = sport, rows = Fetched.Failed), model.uiState.value.browse)
        source.rows = mapOf("sport" to listOf(row))
        model.openCategory(sport)
        assertEquals(NrkBrowse(open = sport, rows = Fetched.Ready(listOf(row))), model.uiState.value.browse)
        model.closeCategory()
        assertEquals(NrkBrowse(), model.uiState.value.browse)
        assertEquals(listOf("sport", "sport"), source.categoryAsked)
    }

    @Test
    fun searchingAShowAlsoFindsTheEpisodesListedWhoseTitlesHoldTheWords() = runTest {
        val model = viewModel()
        model.searchShow("SODE 1")
        assertEquals(listOf(e1), (model.uiState.value.showSearch as PodcastSearch.Done).episodes)
        source.found = null
        model.searchShow("noe")
        assertEquals(PodcastSearch.Failed("noe"), model.uiState.value.showSearch)
    }
}
