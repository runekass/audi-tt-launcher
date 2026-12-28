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
import no.kasseth.ttlauncher.core.model.Profile
import no.kasseth.ttlauncher.core.model.WidgetInstance
import no.kasseth.ttlauncher.core.model.WidgetType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
        helper.runMigrationsAndValidate(fileName, 11, true, *AllMigrations).close()
        assertUpgraded()
    }

    /** Version 2 is what was first installed on the head unit. */
    @Test
    fun version2PagesMoveToTheFirstProfileWithTheirWidgets() = runTest {
        helper.createDatabase(fileName, 2).use { db ->
            db.execSQL("INSERT INTO pages VALUES ('p', 'My page', 0, 4, 4)")
            db.execSQL("INSERT INTO widgets VALUES ('c', 'p', 'CLOCK', 0, 0, 2, 2, NULL)")
            db.execSQL("INSERT INTO widgets VALUES ('s', 'p', 'APP_SHORTCUT', 2, 0, 1, 1, NULL)")
        }
        helper.runMigrationsAndValidate(fileName, 11, true, *AllMigrations).close()
        assertUpgraded()
    }

    @Test
    fun version3PhonesAreUsedForBothAndProfilesGetTheNeutralTheme() {
        helper.createDatabase(fileName, 3).use { db ->
            db.execSQL("INSERT INTO profiles VALUES ('driver', 'Driver', 0, 0)")
            db.execSQL("INSERT INTO profile_phones VALUES ('driver', 'x', 'Phone X')")
        }
        helper.runMigrationsAndValidate(fileName, 11, true, *AllMigrations).use { db ->
            db.query("SELECT phoneId, calls, music FROM profile_phones").use {
                assertTrue(it.moveToFirst())
                assertEquals(listOf("x", "1", "1"), (0..2).map(it::getString))
            }
            db.query("SELECT theme FROM profiles").use {
                assertTrue(it.moveToFirst())
                assertEquals("NEUTRAL", it.getString(0))
            }
        }
    }

    /** Version 6 is the one with profiles, themes and the sample radio. */
    @Test
    fun version6SampleRadioBecomesTheRealRadioAndProfilesHaveNoFavourites() {
        helper.createDatabase(fileName, 6).use { db ->
            db.execSQL("INSERT INTO profiles VALUES ('driver', 'Driver', 0, 0, 'SPORT')")
            db.execSQL("INSERT INTO pages VALUES ('p', 'driver', 'My page', 0, 4, 4)")
            db.execSQL("INSERT INTO widgets VALUES ('r', 'p', 'SAMPLE_RADIO', 2, 0, 2, 2, NULL)")
        }
        helper.runMigrationsAndValidate(fileName, 11, true, *AllMigrations).use { db ->
            db.query("SELECT type FROM widgets").use {
                assertTrue(it.moveToFirst())
                assertEquals("RADIO", it.getString(0))
            }
            db.query("SELECT theme, lastStationId FROM profiles").use {
                assertTrue(it.moveToFirst())
                assertEquals("SPORT", it.getString(0))
                assertTrue(it.isNull(1))
            }
            db.query("SELECT COUNT(*) FROM radio_favorites").use {
                assertTrue(it.moveToFirst())
                assertEquals(0, it.getInt(0))
            }
        }
    }

    /** Version 7 has radio favourites; Next and Previous keep stepping through every station. */
    @Test
    fun version7ProfilesKeepTheirFavouritesAndStepThroughEveryStation() {
        helper.createDatabase(fileName, 7).use { db ->
            db.execSQL("INSERT INTO profiles VALUES ('driver', 'Driver', 0, 0, 'SPORT', 'p3')")
            db.execSQL("INSERT INTO radio_favorites VALUES ('driver', 'p3', 0)")
        }
        helper.runMigrationsAndValidate(fileName, 11, true, *AllMigrations).use { db ->
            db.query("SELECT lastStationId, radioFavoritesOnly FROM profiles").use {
                assertTrue(it.moveToFirst())
                assertEquals("p3", it.getString(0))
                assertEquals(0, it.getInt(1))
            }
            db.query("SELECT COUNT(*) FROM radio_favorites").use {
                assertTrue(it.moveToFirst())
                assertEquals(1, it.getInt(0))
            }
        }
    }

    /** Version 8 has the star; profiles follow no podcasts and no episode has been heard yet. */
    @Test
    fun version8ProfilesKeepTheStarAndFollowNoPodcasts() {
        helper.createDatabase(fileName, 8).use { db ->
            db.execSQL("INSERT INTO profiles VALUES ('driver', 'Driver', 0, 0, 'SPORT', 'p3', 1)")
        }
        helper.runMigrationsAndValidate(fileName, 11, true, *AllMigrations).use { db ->
            db.query("SELECT radioFavoritesOnly FROM profiles").use {
                assertTrue(it.moveToFirst())
                assertEquals(1, it.getInt(0))
            }
            db.query("SELECT (SELECT COUNT(*) FROM podcast_follows) + (SELECT COUNT(*) FROM episode_progress)").use {
                assertTrue(it.moveToFirst())
                assertEquals(0, it.getInt(0))
            }
            // Deleting a profile also deletes the shows it follows.
            db.execSQL("PRAGMA foreign_keys = ON")
            db.execSQL("INSERT INTO podcast_follows VALUES ('driver', 'drivkraft', 0)")
            db.execSQL("DELETE FROM profiles WHERE id = 'driver'")
            db.query("SELECT COUNT(*) FROM podcast_follows").use {
                assertTrue(it.moveToFirst())
                assertEquals(0, it.getInt(0))
            }
        }
    }

    /** Version 9 saved followed shows without their titles; they keep their order with an empty title. */
    @Test
    fun version9FollowedShowsKeepTheirOrderWithoutATitle() {
        helper.createDatabase(fileName, 9).use { db ->
            db.execSQL("INSERT INTO profiles VALUES ('driver', 'Driver', 0, 0, 'SPORT', 'p3', 0)")
            db.execSQL("INSERT INTO podcast_follows VALUES ('driver', 'krimrommet', 0)")
            db.execSQL("INSERT INTO podcast_follows VALUES ('driver', 'drivkraft', 1)")
        }
        helper.runMigrationsAndValidate(fileName, 11, true, *AllMigrations).use { db ->
            db.query("SELECT showId, title FROM podcast_follows ORDER BY position").use {
                assertTrue(it.moveToFirst())
                assertEquals(listOf("krimrommet", ""), (0..1).map(it::getString))
                assertTrue(it.moveToNext())
                assertEquals("drivkraft", it.getString(0))
            }
        }
    }

    /**
     * Version 10 is what is on the head unit now. Everything saved stays: profiles, favourites, the last
     * station, followed shows and episode progress; no station is added or hidden.
     */
    @Test
    fun version10KeepsEverythingAndHidesNoStation() {
        helper.createDatabase(fileName, 10).use { db ->
            db.execSQL("INSERT INTO profiles VALUES ('driver', 'Driver', 0, 0, 'SPORT', 'p4', 1)")
            db.execSQL("INSERT INTO radio_favorites VALUES ('driver', 'nrj', 0)")
            db.execSQL("INSERT INTO radio_favorites VALUES ('driver', 'p4', 1)")
            db.execSQL("INSERT INTO podcast_follows VALUES ('driver', 'krimrommet', 0, 'Krimrommet')")
            db.execSQL("INSERT INTO episode_progress VALUES ('e1', 'krimrommet', 1000, 2000, 3)")
        }
        helper.runMigrationsAndValidate(fileName, 11, true, *AllMigrations).use { db ->
            db.query("SELECT lastStationId, radioFavoritesOnly FROM profiles").use {
                assertTrue(it.moveToFirst())
                assertEquals("p4", it.getString(0))
                assertEquals(1, it.getInt(1))
            }
            db.query("SELECT stationId FROM radio_favorites ORDER BY position").use {
                assertTrue(it.moveToFirst())
                assertEquals("nrj", it.getString(0))
                assertTrue(it.moveToNext())
                assertEquals("p4", it.getString(0))
            }
            db.query("SELECT (SELECT COUNT(*) FROM podcast_follows) + (SELECT COUNT(*) FROM episode_progress)").use {
                assertTrue(it.moveToFirst())
                assertEquals(2, it.getInt(0))
            }
            db.query("SELECT (SELECT COUNT(*) FROM added_stations) + (SELECT COUNT(*) FROM hidden_stations)").use {
                assertTrue(it.moveToFirst())
                assertEquals(0, it.getInt(0))
            }
        }
    }

    private suspend fun assertUpgraded() {

        val context = ApplicationProvider.getApplicationContext<Context>()
        val database = Room.databaseBuilder(context, LauncherDatabase::class.java, fileName)
            .addMigrations(*AllMigrations)
            .build()
        try {
            val page = database.pageDao().observePages(FIRST_PROFILE_ID).first().single().toPage()
            assertEquals("My page", page.name)
            val profiles = database.profileDao().observeProfiles().first().map { it.toProfile() }
            assertEquals(
                listOf(Profile(FIRST_PROFILE_ID, "Driver"), Profile(GUEST_PROFILE_ID, "Guest", isGuest = true)),
                profiles,
            )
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
