package no.kasseth.ttlauncher.feature.radio

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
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
import no.kasseth.ttlauncher.core.model.Profile
import no.kasseth.ttlauncher.core.model.RadioStation
import no.kasseth.ttlauncher.core.model.radioQueue

/**
 * [station] is the one in the player, or else the active profile's last station, or null if neither is known.
 * [favorites] are the active profile's, in order.
 */
data class RadioUiState(
    val stations: List<RadioStation> = emptyList(),
    val favorites: List<String> = emptyList(),
    val station: RadioStation? = null,
    val status: RadioStatus = RadioStatus.STOPPED,
    val nowPlaying: String? = null,
)

class RadioViewModel(
    private val controls: RadioControls,
    private val repository: ProfileRepository,
    profiles: StateFlow<List<Profile>?>,
    private val activeId: StateFlow<String?>,
    private val stations: List<RadioStation> = StationCatalog.stations,
) : ViewModel() {

    private val activeProfile = combine(profiles, activeId) { all, id -> all?.find { it.id == id } }

    val uiState: StateFlow<RadioUiState> = combine(controls.state, activeProfile) { radio, profile ->
        RadioUiState(
            stations = stations,
            favorites = profile?.radioFavorites.orEmpty(),
            station = stations.find { it.id == radio.stationId } ?: stations.find { it.id == profile?.lastStationId },
            status = radio.status,
            nowPlaying = radio.nowPlaying.takeIf { radio.status == RadioStatus.PLAYING },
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
    }

    fun play(station: RadioStation) {
        controls.play(station, radioQueue(stations, uiState.value.favorites, station.id))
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
        val queue = radioQueue(stations, state.favorites, current.id)
        val index = queue.indexOfFirst { it.id == current.id }
        play(queue[Math.floorMod(index + offset, queue.size)])
    }

    private fun firstChoice(state: RadioUiState): RadioStation? =
        state.favorites.firstNotNullOfOrNull { id -> stations.find { it.id == id } } ?: stations.firstOrNull()

    fun setFavorite(station: RadioStation, favorite: Boolean) =
        save { profileId -> repository.setRadioFavorite(profileId, station.id, favorite) }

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
