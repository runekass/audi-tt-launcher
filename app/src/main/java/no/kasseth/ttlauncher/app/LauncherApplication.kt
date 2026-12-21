package no.kasseth.ttlauncher.app

import android.app.Application
import androidx.room.Room
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.core.data.AllMigrations
import no.kasseth.ttlauncher.core.data.LauncherDatabase
import no.kasseth.ttlauncher.core.data.PageRepository
import no.kasseth.ttlauncher.core.data.RoomPageRepository
import no.kasseth.ttlauncher.feature.apps.AndroidAppCatalog
import no.kasseth.ttlauncher.feature.apps.AppCatalog

/** Holds the objects that live as long as the app. */
class LauncherApplication : Application() {
    val database: LauncherDatabase by lazy {
        Room.databaseBuilder(this, LauncherDatabase::class.java, LauncherDatabase.FILE_NAME)
            .addMigrations(*AllMigrations)
            .build()
    }

    val appCatalog: AppCatalog by lazy { AndroidAppCatalog(this) }

    val pageRepository: PageRepository by lazy {
        RoomPageRepository(database.pageDao(), firstPageName = { getString(R.string.page_home) })
    }
}
