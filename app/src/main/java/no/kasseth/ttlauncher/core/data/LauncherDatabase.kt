package no.kasseth.ttlauncher.core.data

import androidx.room.Database
import androidx.room.RoomDatabase

/** Any change to the entities needs a higher version, a migration and a migration test. */
@Database(
    entities = [
        ProfileEntity::class,
        ProfilePhoneEntity::class,
        ProfileHubAppEntity::class,
        RadioFavoriteEntity::class,
        PodcastFollowEntity::class,
        EpisodeProgressEntity::class,
        PageEntity::class,
        WidgetEntity::class,
        AddedStationEntity::class,
        HiddenStationEntity::class,
    ],
    version = 11,
    exportSchema = true,
)
abstract class LauncherDatabase : RoomDatabase() {
    abstract fun pageDao(): PageDao
    abstract fun profileDao(): ProfileDao
    abstract fun podcastDao(): PodcastDao
    abstract fun stationDao(): StationDao

    companion object {
        const val FILE_NAME = "launcher.db"
    }
}
