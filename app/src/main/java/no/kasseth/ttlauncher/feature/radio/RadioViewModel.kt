package no.kasseth.ttlauncher.feature.radio

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import no.kasseth.ttlauncher.core.data.ProfileRepository
import no.kasseth.ttlauncher.core.model.NowPlaying
import no.kasseth.ttlauncher.core.model.Profile
import no.kasseth.ttlauncher.core.model.RadioStation
import no.kasseth.ttlauncher.core.model.moved
import no.kasseth.ttlauncher.core.model.parseStreamTitle
import no.kasseth.ttlauncher.core.model.playerQueue
import no.kasseth.ttlauncher.core.model.radioQueue
import no.kasseth.ttlauncher.core.model.stepIn

/**
 * [station] is the one in the player, or else the active profile's last station, or null if neither is known.
 * [favorites] are the active profile's, in order. With [favoritesOnly], Next and Previous step through them only.
 */
data class RadioUiState(
    val stations: List<RadioStation> = emptyList(),
    val favorites: List<String> = emptyList(),
    val favoritesOnly: Boolean = false,
    val station: RadioStation? = null,
    val status: RadioStatus = RadioStatus.STOPPED,
    val nowPlaying: NowPlaying? = null,
)

/** How often NRK's programme service is asked what is on, while an NRK station plays. */
private val GuideInterval = 30.seconds

/**
 * [guide] is asked what is on while an NRK station plays; what it says is preferred over the stream's own
 * text, which is used whenever the guide knows nothing.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RadioViewModel(
    private val controls: RadioControls,
    private val repository: ProfileRepository,
    profiles: StateFlow<List<Profile>?>,
    private val activeId: StateFlow<String?>,
    private val guide: ProgrammeGuide,
    private val stations: List<RadioStation> = StationCatalog.stations,
) : ViewModel() {

    private val activeProfile = combine(profiles, activeId) { all, id -> all?.find { it.id == id } }

    private val guideNow: Flow<NowPlaying?> = controls.state
        .map { radio ->
            stations.find { it.id == radio.stationId }?.nrkChannel?.takeIf { radio.status == RadioStatus.PLAYING }
        }
        .distinctUntilChanged()
        .flatMapLatest { channel ->
            if (channel == null) {
                flowOf(null)
            } else {
                flow {
                    emit(null)
                    while (true) {
                        emit(guide.nowOn(channel))
                        delay(GuideInterval)
                    }
                }
            }
        }

    val uiState: StateFlow<RadioUiState> = combine(controls.state, activeProfile, guideNow) { radio, profile, fromGuide ->
        val station = stations.find { it.id == radio.stationId } ?: stations.find { it.id == profile?.lastStationId }
        val playing = radio.status == RadioStatus.PLAYING
        RadioUiState(
            stations = stations,
            favorites = profile?.radioFavorites.orEmpty(),
            favoritesOnly = profile?.radioFavoritesOnly ?: false,
            station = station,
            status = radio.status,
            nowPlaying = if (playing) fromGuide ?: parseStreamTitle(radio.nowPlaying, station) else null,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, RadioUiState(stations = stations))

    private val _saveFailures = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val saveFailures: SharedFlow<Unit> = _saveFailures.asSharedFlow()

    init {
        // Also catches stations changed with the steering wheel or the notification.
        viewModelScope.launch {
            controls.state
                .filter { it.status != RadioStatus.STOPPED }
                .mapNotNull { it.stationId }
                .distinctUntilChanged()
                .collect { stationId -> save { profileId -> repository.setLastStation(profileId, stationId) } }
        }
        // Keeps the player's list in step when the star or the favourites change, or the station changes from
        // outside the launcher, so the steering wheel steps through the same stations as the launcher.
        viewModelScope.launch {
            uiState
                .map { state -> state.station.takeIf { state.status != RadioStatus.STOPPED }?.let { queueFor(it, state) } }
                .distinctUntilChanged()
                .collect { queue -> if (queue != null) controls.setQueue(queue) }
        }
    }

    private fun queueFor(station: RadioStation, state: RadioUiState) =
        playerQueue(radioQueue(stations, state.favorites, state.favoritesOnly), station)

    fun play(station: RadioStation) {
        controls.play(station, queueFor(station, uiState.value))
    }

    /** Switches between stepping through the favourites only and through every station. */
    fun toggleFavoritesOnly() {
        val favoritesOnly = !uiState.value.favoritesOnly
        save { profileId -> repository.setRadioFavoritesOnly(profileId, favoritesOnly) }
    }

    /** Starts the shown station, or the first favourite or station if none is shown yet; stops if playing. */
    fun playOrStop() {
        val state = uiState.value
        if (state.status != RadioStatus.STOPPED) {
            controls.stop()
        } else {
            (state.station ?: firstChoice(state))?.let(::play)
        }
    }

    fun next() = step(1)
    fun previous() = step(-1)

    /** Always plays: in a car, Next on a silent radio means "play something else". */
    private fun step(offset: Int) {
        val state = uiState.value
        val current = state.station
        if (current == null) {
            firstChoice(state)?.let(::play)
            return
        }
        stepIn(radioQueue(stations, state.favorites, state.favoritesOnly), current.id, offset)?.let(::play)
    }

    private fun firstChoice(state: RadioUiState): RadioStation? =
        state.favorites.firstNotNullOfOrNull { id -> stations.find { it.id == id } } ?: stations.firstOrNull()

    fun setFavorite(station: RadioStation, favorite: Boolean) =
        save { profileId -> repository.setRadioFavorite(profileId, station.id, favorite) }

    /** Moves the favourite [offset] places: -1 is one up, towards number 1. */
    fun moveFavorite(station: RadioStation, offset: Int) {
        val current = uiState.value.favorites
        val order = moved(current, station.id, offset)
        if (order != current) save { profileId -> repository.orderRadioFavorites(profileId, order) }
    }

    private fun save(change: suspend (profileId: String) -> Unit) {
        val profileId = activeId.value ?: return
        viewModelScope.launch {
            try {
                change(profileId)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _saveFailures.tryEmit(Unit)
            }
        }
    }
}
