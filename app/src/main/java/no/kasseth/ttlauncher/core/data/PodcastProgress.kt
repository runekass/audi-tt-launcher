package no.kasseth.ttlauncher.core.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import no.kasseth.ttlauncher.core.model.EpisodeProgress

/**
 * How far an episode has been heard. Shared by all profiles: it describes the episode, not the driver,
 * and the car usually has one listener at a time. [updatedAt] is milliseconds since 1970.
 */
@Entity(tableName = "episode_progress")
data class EpisodeProgressEntity(
    @PrimaryKey val episodeId: String,
    val showId: String,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long,
)

@Dao
interface PodcastDao {
    @Query("SELECT * FROM episode_progress")
    fun observeProgress(): Flow<List<EpisodeProgressEntity>>

    @Upsert
    suspend fun saveProgress(progress: EpisodeProgressEntity)

    /** Keeps the newest [keep]; older ones are forgotten so the table does not grow for ever. */
    @Query(
        "DELETE FROM episode_progress WHERE episodeId NOT IN " +
            "(SELECT episodeId FROM episode_progress ORDER BY updatedAt DESC LIMIT :keep)",
    )
    suspend fun trimProgress(keep: Int)
}

interface PodcastProgressRepository {
    /** By episode id. */
    val progress: Flow<Map<String, EpisodeProgress>>
    suspend fun save(progress: EpisodeProgress)
}

class RoomPodcastProgressRepository(
    private val dao: PodcastDao,
    private val now: () -> Long = System::currentTimeMillis,
) : PodcastProgressRepository {
    override val progress: Flow<Map<String, EpisodeProgress>> = dao.observeProgress().map { rows ->
        rows.associate { it.episodeId to EpisodeProgress(it.episodeId, it.showId, it.positionMs, it.durationMs) }
    }

    override suspend fun save(progress: EpisodeProgress) {
        dao.saveProgress(
            EpisodeProgressEntity(progress.episodeId, progress.showId, progress.positionMs, progress.durationMs, now()),
        )
        dao.trimProgress(KeepEpisodes)
    }

    private companion object {
        const val KeepEpisodes = 500
    }
}
