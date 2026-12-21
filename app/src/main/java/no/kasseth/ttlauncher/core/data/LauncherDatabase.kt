package no.kasseth.ttlauncher.core.data

import androidx.room.Database
import androidx.room.RoomDatabase

/** Any change to the entities needs a higher version, a migration and a migration test. */
@Database(entities = [PageEntity::class, WidgetEntity::class], version = 1, exportSchema = true)
abstract class LauncherDatabase : RoomDatabase() {
    abstract fun pageDao(): PageDao

    companion object {
        const val FILE_NAME = "launcher.db"
    }
}
