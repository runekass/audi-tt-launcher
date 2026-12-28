package no.kasseth.ttlauncher.feature.radio

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import no.kasseth.ttlauncher.core.data.StationRepository
import no.kasseth.ttlauncher.core.model.RadioStation
import no.kasseth.ttlauncher.core.model.SavedAddress
import no.kasseth.ttlauncher.core.model.StationLists
import no.kasseth.ttlauncher.core.model.addressToSave
import no.kasseth.ttlauncher.core.model.canRemove
import no.kasseth.ttlauncher.core.model.isHttps
import no.kasseth.ttlauncher.core.model.stationWithStream

/**
 * What Settings does with the car's stations: hides and puts back the app's own, deletes the added ones,
 * searches the directory and saves what was found. Changes are made in [scope], which outlives the screen;
 * a change that cannot be saved is left out, and the stations stay as they were.
 */
class StationEditor(
    private val repository: StationRepository,
    private val directory: RadioBrowser,
    private val scope: CoroutineScope,
) {
    val lists get() = repository.lists

    fun hide(station: RadioStation) {
        // The last visible station stays, so the radio always has one.
        if (station.added || !canRemove(repository.lists.value, station.id)) return
        change { repository.hide(station.id) }
    }

    fun restore(station: RadioStation) = change { repository.restore(station.id) }

    fun delete(station: RadioStation) {
        if (!station.added || !canRemove(repository.lists.value, station.id)) return
        change { repository.delete(station.id) }
    }

    fun save(station: RadioStation) = change { repository.add(station) }

    suspend fun search(query: String, norwayOnly: Boolean): DirectoryAnswer = directory.search(query, norwayOnly)

    /** Counts a listen in the directory, for a Test play only. */
    fun countClick(found: DirectoryStation) = change { directory.countClick(found.uuid) }

    private fun change(block: suspend () -> Unit) {
        scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Nothing is shown: the lists stay as they were, which is what the screen shows.
            }
        }
    }
}

/** The id an added station is saved under: the directory's own, so it stays the same if found again. */
fun addedStationId(found: DirectoryStation) = "rb-${found.uuid}"

/** The station the app already has with [found]'s stream or id, so it is not added twice. */
fun alreadyInApp(found: DirectoryStation, lists: StationLists): RadioStation? =
    lists.all.find { it.id == addedStationId(found) } ?: stationWithStream(lists.all, found.url, found.urlResolved)

/** What would be saved for [found] under [name], or null if its address is refused (not HTTPS). */
fun stationToSave(found: DirectoryStation, name: String): RadioStation? {
    val address: SavedAddress = addressToSave(found.url, found.urlResolved) ?: return null
    return RadioStation(
        id = addedStationId(found),
        name = name.trim().ifEmpty { found.name.trim() },
        streamUrl = address.url,
        logoUrl = found.favicon?.trim()?.takeIf(::isHttps),
        added = true,
        resolveOnPlay = address.resolveOnPlay,
    )
}
