package no.kasseth.ttlauncher.core.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import no.kasseth.ttlauncher.core.model.DefaultHomeLayout
import no.kasseth.ttlauncher.core.model.GridRect
import no.kasseth.ttlauncher.core.model.Page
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

    private fun open() {
        database = Room.databaseBuilder(context, LauncherDatabase::class.java, fileName).build()
        repository = RoomPageRepository(database.pageDao(), firstPageName = { "Home" })
    }

    private suspend fun pages(): List<Page> = repository.pages.first()
    private suspend fun names() = pages().map { it.name }

    @Before
    fun setUp() {
        context.deleteDatabase(fileName)
        open()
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
        repository.add("Music")
        repository.add("Maps")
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
        repository.add("Two")
        repository.move(pages()[0].id, -1)
        repository.move(pages()[1].id, 5)
        assertEquals(listOf("Home", "Two"), names())
    }

    @Test
    fun deletingRemovesWidgetsButKeepsTheLastPage() = runTest {
        val home = pages().single()
        repository.add("Two")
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
        repository.add("Two")
        repository.add("Three")
        repository.delete(pages()[0].id)
        repository.add("Four")
        assertEquals(listOf("Two", "Three", "Four"), names())
    }

    @Test
    fun savingALayoutReplacesOnlyThatPagesWidgets() = runTest {
        val home = pages().single()
        repository.add("Two")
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
}
