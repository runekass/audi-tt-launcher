package no.kasseth.ttlauncher.core.data

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import no.kasseth.ttlauncher.core.model.GridRect
import no.kasseth.ttlauncher.core.model.WidgetInstance
import no.kasseth.ttlauncher.core.model.WidgetType
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MigrationTest {
    private val fileName = "migration-test.db"

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), LauncherDatabase::class.java)

    @Test
    fun version1PagesSurviveAndThePlaceholderBecomesARealShortcut() = runTest {
        helper.createDatabase(fileName, 1).use { db ->
            db.execSQL("INSERT INTO pages VALUES ('p', 'My page', 0, 4, 4)")
            db.execSQL("INSERT INTO widgets VALUES ('c', 'p', 'CLOCK', 0, 0, 2, 2)")
            db.execSQL("INSERT INTO widgets VALUES ('s', 'p', 'SAMPLE_SHORTCUT', 2, 0, 1, 1)")
        }
        helper.runMigrationsAndValidate(fileName, 2, true, *AllMigrations).close()

        val context = ApplicationProvider.getApplicationContext<Context>()
        val database = Room.databaseBuilder(context, LauncherDatabase::class.java, fileName)
            .addMigrations(*AllMigrations)
            .build()
        try {
            val page = database.pageDao().observePages().first().single().toPage()
            assertEquals("My page", page.name)
            assertEquals(
                listOf(
                    WidgetInstance("c", WidgetType.CLOCK, GridRect(0, 0, 2, 2)),
                    WidgetInstance("s", WidgetType.APP_SHORTCUT, GridRect(2, 0, 1, 1)),
                ),
                page.layout.widgets,
            )
        } finally {
            database.close()
        }
    }
}
