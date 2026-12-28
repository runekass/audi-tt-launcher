package no.kasseth.ttlauncher.core.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import no.kasseth.ttlauncher.core.model.RadioStation

/**
 * A station Rune found in the directory and saved, for every profile. [id] is "rb-" and the directory's
 * station id, so favourites and the last station keep pointing at it. [position] is the order added.
 */
@Entity(tableName = "added_stations")
data class AddedStationEntity(
    @PrimaryKey val id: String,
    val name: String,
    val streamUrl: String,
    val logoUrl: String?,
    val resolveOnPlay: Boolean,
    val position: Int,
)

/** A built-in station Rune has hidden. Its favourites stay saved, so putting it back brings them back. */
@Entity(tableName = "hidden_stations")
data class HiddenStationEntity(@PrimaryKey val stationId: String)

fun AddedStationEntity.toStation() = RadioStation(
    id = id,
    name = name,
    streamUrl = streamUrl,
    logoUrl = logoUrl,
    added = true,
    resolveOnPlay = resolveOnPlay,
)
