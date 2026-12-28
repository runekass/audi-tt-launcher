package no.kasseth.ttlauncher.core.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
abstract class StationDao {
    @Query("SELECT * FROM added_stations ORDER BY position, id")
    abstract fun observeAdded(): Flow<List<AddedStationEntity>>

    @Query("SELECT stationId FROM hidden_stations")
    abstract fun observeHidden(): Flow<List<String>>

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM added_stations")
    protected abstract suspend fun nextPosition(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract suspend fun insert(station: AddedStationEntity)

    /** Adds the station after the others. Has no effect if it is already saved. */
    @Transaction
    open suspend fun add(station: AddedStationEntity) = insert(station.copy(position = nextPosition()))

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun hide(hidden: HiddenStationEntity)

    @Query("DELETE FROM hidden_stations WHERE stationId = :stationId")
    abstract suspend fun restore(stationId: String)

    @Query("DELETE FROM added_stations WHERE id = :id")
    protected abstract suspend fun deleteAdded(id: String)

    @Query("DELETE FROM radio_favorites WHERE stationId = :id")
    protected abstract suspend fun deleteFavorites(id: String)

    @Query("UPDATE profiles SET lastStationId = NULL WHERE lastStationId = :id")
    protected abstract suspend fun forgetLastStation(id: String)

    /** Deletes an added station, and takes it out of every profile's favourites and last station. */
    @Transaction
    open suspend fun delete(id: String) {
        deleteAdded(id)
        deleteFavorites(id)
        forgetLastStation(id)
    }
}
