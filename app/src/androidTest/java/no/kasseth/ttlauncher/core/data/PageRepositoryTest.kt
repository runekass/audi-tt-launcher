package no.kasseth.ttlauncher.core.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import no.kasseth.ttlauncher.core.model.AppHub
import no.kasseth.ttlauncher.core.model.DefaultHomeLayout
import no.kasseth.ttlauncher.core.model.GridRect
import no.kasseth.ttlauncher.core.model.LinkedPhone
import no.kasseth.ttlauncher.core.model.Page
import no.kasseth.ttlauncher.core.model.Phone
import no.kasseth.ttlauncher.core.model.ThemeId
import no.kasseth.ttlauncher.core.model.WidgetInstance
import no.kasseth.ttlauncher.core.model.WidgetType
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PageRepositoryTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val fileName = "page-repository-test.db"
    private lateinit var database: LauncherDatabase
    private lateinit var repository: PageRepository
    private lateinit var profiles: ProfileRepository

    private fun open() {
        database = Room.databaseBuilder(context, LauncherDatabase::class.java, fileName).build()
        repository = RoomPageRepository(database.pageDao(), firstPageName = { "Home" })
        profiles = RoomProfileRepository(database.profileDao(), firstName = { "Driver" }, guestName = { "Guest" })
    }

    private suspend fun pages(profileId: String = FIRST_PROFILE_ID): List<Page> = repository.pages(profileId).first()
    private suspend fun names() = pages().map { it.name }

    @Before
    fun setUp() = runTest {
        context.deleteDatabase(fileName)
        open()
        profiles.profiles.first()
    }

    @After
    fun tearDown() {
        database.close()
        context.deleteDatabase(fileName)
    }

    @Test
    fun firstStartCreatesOneDefaultPageOnlyOnce() = runTest {
        assertEquals(listOf("Home"), names())
        val again = pages()
        assertEquals(1, again.size)
        assertEquals(
            DefaultHomeLayout.widgets.map { it.type to it.rect }.toSet(),
            again.single().layout.widgets.map { it.type to it.rect }.toSet(),
        )
    }

    @Test
    fun changesSurviveReopeningTheDatabase() = runTest {
        pages()
        repository.add(FIRST_PROFILE_ID, "Music")
        repository.add(FIRST_PROFILE_ID, "Maps")
        repository.rename(pages()[1].id, "Radio")
        repository.move(pages()[2].id, -2)
        val before = pages()
        assertEquals(listOf("Maps", "Home", "Radio"), before.map { it.name })

        database.close()
        open()
        assertEquals(before, pages())
    }

    @Test
    fun movingStopsAtTheEnds() = runTest {
        pages()
        repository.add(FIRST_PROFILE_ID, "Two")
        repository.move(pages()[0].id, -1)
        repository.move(pages()[1].id, 5)
        assertEquals(listOf("Home", "Two"), names())
    }

    @Test
    fun deletingRemovesWidgetsButKeepsTheLastPage() = runTest {
        val home = pages().single()
        repository.add(FIRST_PROFILE_ID, "Two")
        repository.delete(home.id)
        assertEquals(listOf("Two"), names())
        database.query("SELECT COUNT(*) FROM widgets", null).use {
            assertTrue(it.moveToFirst())
            assertEquals(0, it.getInt(0))
        }

        repository.delete(pages().single().id)
        assertEquals(listOf("Two"), names())
    }

    @Test
    fun pageAddedAfterDeletingGoesLast() = runTest {
        pages()
        repository.add(FIRST_PROFILE_ID, "Two")
        repository.add(FIRST_PROFILE_ID, "Three")
        repository.delete(pages()[0].id)
        repository.add(FIRST_PROFILE_ID, "Four")
        assertEquals(listOf("Two", "Three", "Four"), names())
    }

    @Test
    fun savingALayoutReplacesOnlyThatPagesWidgets() = runTest {
        val home = pages().single()
        repository.add(FIRST_PROFILE_ID, "Two")
        val edited = home.layout.copy(
            widgets = listOf(home.layout.widgets.first().copy(rect = GridRect(3, 3, 1, 1))),
        )
        repository.saveLayout(home.id, edited)
        repository.saveLayout(
            pages()[1].id,
            edited.copy(widgets = listOf(WidgetInstance("new", WidgetType.CLOCK, GridRect(0, 0, 2, 1)))),
        )

        database.close()
        open()
        assertEquals(edited, pages()[0].layout)
        assertEquals("new", pages()[1].layout.widgets.single().id)
    }

    @Test
    fun profilesHaveSeparatePages() = runTest {
        pages()
        assertEquals(listOf("Home"), pages(GUEST_PROFILE_ID).map { it.name })
        repository.add(GUEST_PROFILE_ID, "Visitors")
        repository.move(pages(GUEST_PROFILE_ID)[1].id, -1)
        assertEquals(listOf("Visitors", "Home"), pages(GUEST_PROFILE_ID).map { it.name })
        assertEquals(listOf("Home"), names())

        repository.delete(pages().single().id)
        assertEquals("Each profile keeps its own last page", listOf("Home"), names())
    }

    @Test
    fun copiedProfileGetsItsOwnCopyOfThePages() = runTest {
        pages()
        repository.add(FIRST_PROFILE_ID, "Music")
        val phone = LinkedPhone(Phone("x", "Phone X"))
        profiles.linkPhone(FIRST_PROFILE_ID, phone)
        profiles.setTheme(FIRST_PROFILE_ID, ThemeId.SPORT)
        profiles.setInHub(FIRST_PROFILE_ID, AppHub.VIDEO, "tv", shown = true)
        profiles.setInHub(FIRST_PROFILE_ID, AppHub.VIDEO, "tv", shown = false)
        profiles.add("Copy", copyFrom = FIRST_PROFILE_ID)
        val all = profiles.profiles.first()
        assertEquals(listOf("Driver", "Copy", "Guest"), all.map { it.name })
        assertEquals(listOf(listOf(phone), emptyList(), emptyList()), all.map { it.phones })

        assertEquals(listOf(ThemeId.SPORT, ThemeId.SPORT, ThemeId.NEUTRAL), all.map { it.theme })
        val hidden = mapOf(AppHub.VIDEO to mapOf("tv" to false))
        assertEquals(listOf(hidden, hidden, emptyMap()), all.map { it.hubChoices })

        val original = pages()
        val copy = pages(all[1].id)
        assertEquals(original.map { it.name }, copy.map { it.name })
        assertEquals(
            original.map { page -> page.layout.widgets.map { it.type to it.rect } },
            copy.map { page -> page.layout.widgets.map { it.type to it.rect } },
        )
        repository.saveLayout(copy[0].id, copy[0].layout.copy(widgets = emptyList()))
        assertEquals(original, pages())
    }

    @Test
    fun phoneUseIsKeptPerProfile() = runTest {
        profiles.add("Passenger")
        val passenger = profiles.profiles.first()[1].id
        val phone = Phone("x", "Phone X")
        profiles.linkPhone(FIRST_PROFILE_ID, LinkedPhone(phone))
        profiles.linkPhone(passenger, LinkedPhone(phone))
        profiles.linkPhone(passenger, LinkedPhone(phone, calls = false))
        suspend fun phones() = profiles.profiles.first().take(2).map { it.phones }
        assertEquals(listOf(listOf(LinkedPhone(phone)), listOf(LinkedPhone(phone, calls = false, music = true))), phones())

        profiles.unlinkPhone(FIRST_PROFILE_ID, "x")
        assertEquals(listOf(emptyList(), listOf(LinkedPhone(phone, calls = false, music = true))), phones())
    }

    @Test
    fun deletedProfileTakesItsDataAlongAndDoesNotComeBack() = runTest {
        pages()
        profiles.linkPhone(FIRST_PROFILE_ID, LinkedPhone(Phone("x", "Phone X")))
        profiles.setInHub(FIRST_PROFILE_ID, AppHub.VIDEO, "tv", shown = true)
        profiles.delete(FIRST_PROFILE_ID)
        profiles.delete(GUEST_PROFILE_ID)
        profiles.rename(GUEST_PROFILE_ID, "Renamed")
        assertEquals(listOf("Guest"), profiles.profiles.first().map { it.name })
        listOf("pages", "widgets", "profile_phones", "profile_hub_apps").forEach { table ->
            database.query("SELECT COUNT(*) FROM $table", null).use {
                assertTrue(it.moveToFirst())
                assertEquals(table, 0, it.getInt(0))
            }
        }
    }
}
