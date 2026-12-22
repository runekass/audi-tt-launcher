package no.kasseth.ttlauncher.feature.podcast

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import no.kasseth.ttlauncher.core.data.PodcastProgressRepository
import no.kasseth.ttlauncher.core.data.ProfileRepository
import no.kasseth.ttlauncher.core.model.EpisodeProgress
import no.kasseth.ttlauncher.core.model.PlayingEpisode
import no.kasseth.ttlauncher.core.model.PodcastEpisode
import no.kasseth.ttlauncher.core.model.PodcastShow
import no.kasseth.ttlauncher.core.model.Profile
import no.kasseth.ttlauncher.core.model.resumePosition
import no.kasseth.ttlauncher.feature.radio.RadioControls
import no.kasseth.ttlauncher.feature.radio.RadioState
import no.kasseth.ttlauncher.feature.radio.RadioStatus

/**
 * The chosen show's episodes, newest first, as far back as fetched. [hasOlder]: NRK has more, fetched with
 * [PodcastViewModel.loadOlder]. [olderFailed]: the last try to fetch them failed.
 */
sealed interface EpisodeList {
    data object Loading : EpisodeList
    data object Failed : EpisodeList
    data class Ready(
        val episodes: List<PodcastEpisode>,
        val hasOlder: Boolean = false,
        val loadingOlder: Boolean = false,
        val olderFailed: Boolean = false,
    ) : EpisodeList
}

/** Searching NRK for shows and episodes. Every state but [Idle] carries what was searched for. */
sealed interface PodcastSearch {
    data object Idle : PodcastSearch
    data class Searching(val query: String) : PodcastSearch
    data class Failed(val query: String) : PodcastSearch
    data class Done(
        val query: String,
        val shows: List<PodcastShow>,
        val episodes: List<PodcastEpisode> = emptyList(),
    ) : PodcastSearch
}

/**
 * [shows] are the ones the active profile follows, in order, or every show in the catalog while it follows
 * none ([followsNone]). [show] is the one whose [episodes] are listed: the one chosen, or else the one
 * playing, or else the first. The one chosen may be a show found by [search] and not followed.
 */
data class PodcastUiState(
    val catalog: List<PodcastShow> = emptyList(),
    val followed: List<PodcastShow> = emptyList(),
    val search: PodcastSearch = PodcastSearch.Idle,
    val shows: List<PodcastShow> = emptyList(),
    val show: PodcastShow? = null,
    val episodes: EpisodeList = EpisodeList.Loading,
    val progress: Map<String, EpisodeProgress> = emptyMap(),
    val playing: PlayingEpisode? = null,
    val status: RadioStatus = RadioStatus.STOPPED,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
) {
    val followsNone: Boolean get() = followed.isEmpty()

    fun follows(show: PodcastShow): Boolean = followed.any { it.id == show.id }
}

/** How often the place in a playing episode is saved; also saved at once on pause. */
private const val SaveEveryMs = 10_000L

@OptIn(ExperimentalCoroutinesApi::class)
class PodcastViewModel(
    private val controls: RadioControls,
    private val profiles: ProfileRepository,
    private val progress: PodcastProgressRepository,
    private val source: PodcastSource,
    allProfiles: StateFlow<List<Profile>?>,
    private val activeId: StateFlow<String?>,
    private val catalog: List<PodcastShow> = PodcastCatalog.shows,
) : ViewModel() {

    private val chosenShow = MutableStateFlow<PodcastShow?>(null)
    private val search = MutableStateFlow<PodcastSearch>(PodcastSearch.Idle)
    private var searching: Job? = null

    /** Bumped by [retry], so a failed list is asked for again. */
    private val attempt = MutableStateFlow(0)

    /** Asks for the next page of older episodes of the show listed. */
    private val older = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Shows saved without a title, from database version 9, take the catalog's, or else their id. */
    private val followed = combine(allProfiles, activeId) { all, id ->
        all?.find { it.id == id }?.podcastShows.orEmpty().map { show ->
            if (show.title.isNotBlank()) show else catalog.find { it.id == show.id } ?: PodcastShow(show.id, show.id)
        }
    }.distinctUntilChanged()

    private val shownShow = combine(followed, chosenShow, controls.state) { followed, chosen, radio ->
        val shows = showsFor(followed)
        chosen ?: shows.find { it.id == radio.episode?.showId } ?: shows.firstOrNull()
    }.distinctUntilChanged()

    private val episodes = combine(shownShow, attempt) { show, _ -> show }
        .flatMapLatest { show ->
            if (show == null) {
                flowOf<EpisodeList>(EpisodeList.Failed)
            } else {
                flow<EpisodeList> {
                    emit(EpisodeList.Loading)
                    val first = source.episodes(show.id, page = 1)
                    if (first == null) {
                        emit(EpisodeList.Failed)
                        return@flow
                    }
                    var list = EpisodeList.Ready(first.episodes, first.hasOlder)
                    var page = 1
                    emit(list)
                    older.collect {
                        if (!list.hasOlder || list.loadingOlder) return@collect
                        list = list.copy(loadingOlder = true, olderFailed = false)
                        emit(list)
                        val next = source.episodes(show.id, page = page + 1)
                        list = if (next == null) {
                            list.copy(loadingOlder = false, olderFailed = true)
                        } else {
                            page++
                            // NRK may shift its pages when a new episode comes out meanwhile.
                            val known = list.episodes.mapTo(HashSet()) { it.id }
                            EpisodeList.Ready(list.episodes + next.episodes.filterNot { it.id in known }, next.hasOlder)
                        }
                        emit(list)
                    }
                }
            }
        }

    private val parts = combine(followed, shownShow, episodes, progress.progress) { followed, show, episodes, heard ->
        PodcastUiState(
            catalog = catalog,
            followed = followed,
            shows = showsFor(followed),
            show = show,
            episodes = episodes,
            progress = heard,
        )
    }

    val uiState: StateFlow<PodcastUiState> = combine(parts, controls.state, search) { state, radio, search ->
        state.copy(
            search = search,
            playing = radio.episode,
            status = if (radio.episode != null) radio.status else RadioStatus.STOPPED,
            positionMs = radio.positionMs,
            durationMs = radio.durationMs,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, PodcastUiState(catalog = catalog, shows = catalog))

    private val _failures = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Emits when an episode cannot be started or a choice cannot be saved. */
    val failures: SharedFlow<Unit> = _failures.asSharedFlow()

    init {
        viewModelScope.launch { savePlaces() }
    }

    private fun showsFor(followed: List<PodcastShow>): List<PodcastShow> = followed.ifEmpty { catalog }

    /** Lists the episodes of [show], which need not be followed. */
    fun choose(show: PodcastShow) {
        chosenShow.value = show
    }

    /** Searches NRK for podcast shows; a new search replaces one still running. */
    fun search(query: String) {
        val words = query.trim()
        searching?.cancel()
        if (words.isEmpty()) {
            search.value = PodcastSearch.Idle
            return
        }
        search.value = PodcastSearch.Searching(words)
        searching = viewModelScope.launch {
            search.value = source.search(words)?.let { PodcastSearch.Done(words, it.shows, it.episodes) }
                ?: PodcastSearch.Failed(words)
        }
    }

    fun clearSearch() {
        searching?.cancel()
        search.value = PodcastSearch.Idle
    }

    fun retry() {
        attempt.value++
    }

    /** Adds the next page of older episodes to the list, if NRK has more. */
    fun loadOlder() {
        older.tryEmit(Unit)
    }

    /** Plays [episode] from where it was left, asking NRK for its audio file first. */
    fun play(episode: PodcastEpisode) {
        viewModelScope.launch {
            val url = source.audioUrl(episode.id)
            if (url == null) {
                _failures.tryEmit(Unit)
                return@launch
            }
            controls.playEpisode(episode, url, resumePosition(uiState.value.progress[episode.id]))
        }
    }

    /** Pauses the episode playing, or resumes the one loaded. */
    fun playOrPause() {
        val state = uiState.value
        when {
            state.playing == null -> Unit
            state.status != RadioStatus.STOPPED -> controls.stop()
            else -> controls.resume()
        }
    }

    fun skipBack() {
        if (uiState.value.playing != null) controls.previous()
    }

    fun skipForward() {
        if (uiState.value.playing != null) controls.next()
    }

    fun setFollowed(show: PodcastShow, followed: Boolean) {
        val profileId = activeId.value ?: return
        viewModelScope.launch {
            try {
                profiles.setPodcastFollowed(profileId, show, followed)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _failures.tryEmit(Unit)
            }
        }
    }

    /**
     * Saves the place in the episode every [SaveEveryMs] while it plays, and when it pauses, stops or ends.
     * Nothing is saved while it is still loading, when the player may not have reached the start point yet.
     */
    private suspend fun savePlaces() {
        var last: RadioState? = null
        var savedAt: Long? = null
        controls.state.collect { now ->
            val before = last
            last = now
            val episode = now.episode ?: return@collect
            val sameEpisode = before?.episode?.episodeId == episode.episodeId
            if (!sameEpisode) savedAt = null
            val playing = now.status == RadioStatus.PLAYING
            val paused = sameEpisode && now.status == RadioStatus.STOPPED && before.status == RadioStatus.PLAYING
            val due = playing && savedAt.let { it == null || kotlin.math.abs(now.positionMs - it) >= SaveEveryMs }
            if (!due && !paused) return@collect
            savedAt = now.positionMs
            val place = EpisodeProgress(episode.episodeId, episode.showId, now.positionMs, now.durationMs)
            try {
                progress.save(place)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Losing one saved place is harmless; the next one follows in a few seconds.
            }
        }
    }
}
