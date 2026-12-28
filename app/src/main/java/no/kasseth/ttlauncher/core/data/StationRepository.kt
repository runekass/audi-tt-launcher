package no.kasseth.ttlauncher.core.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import no.kasseth.ttlauncher.core.model.RadioStation
import no.kasseth.ttlauncher.core.model.StationLists
import no.kasseth.ttlauncher.core.model.stationLists

/** The car's stations: the app's own, the ones added from the directory, and which are hidden. */
interface StationRepository {
    /** Starts with the app's own stations, so the radio works before the saved ones are read, or if they cannot be. */
    val lists: StateFlow<StationLists>

    suspend fun hide(id: String)
    suspend fun restore(id: String)
    suspend fun add(station: RadioStation)

    /** Deletes an added station, also from every profile's favourites and last station. */
    suspend fun delete(id: String)
}

class RoomStationRepository(
    private val dao: StationDao,
    private val builtIn: List<RadioStation>,
    scope: CoroutineScope,
) : StationRepository {
    private val initial = stationLists(builtIn, emptyList(), emptySet())

    override val lists: StateFlow<StationLists> =
        combine(dao.observeAdded(), dao.observeHidden()) { added, hidden ->
            stationLists(builtIn, added.map { it.toStation() }, hidden.toSet())
        }
            // A database that cannot be read leaves the app's own stations.
            .catch { emit(initial) }
            .stateIn(scope, SharingStarted.Eagerly, initial)

    override suspend fun hide(id: String) = dao.hide(HiddenStationEntity(id))

    override suspend fun restore(id: String) = dao.restore(id)

    override suspend fun add(station: RadioStation) = dao.add(
        AddedStationEntity(
            id = station.id,
            name = station.name,
            streamUrl = station.streamUrl,
            logoUrl = station.logoUrl,
            resolveOnPlay = station.resolveOnPlay,
            position = 0,
        ),
    )

    override suspend fun delete(id: String) = dao.delete(id)
}
