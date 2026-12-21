package no.kasseth.ttlauncher.core.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
abstract class PageDao {
    @Transaction
    @Query("SELECT * FROM pages WHERE profileId = :profileId ORDER BY position, id")
    abstract fun observePages(profileId: String): Flow<List<PageWithWidgets>>

    @Query("SELECT id FROM pages WHERE profileId = :profileId ORDER BY position, id")
    protected abstract suspend fun orderedIds(profileId: String): List<String>

    /** Ids of all pages in the same profile as page [id]. */
    @Query("SELECT id FROM pages WHERE profileId = (SELECT profileId FROM pages WHERE id = :id) ORDER BY position, id")
    protected abstract suspend fun siblingIds(id: String): List<String>

    @Insert
    protected abstract suspend fun insertPage(page: PageEntity)

    @Insert
    protected abstract suspend fun insertWidgets(widgets: List<WidgetEntity>)

    @Query("UPDATE pages SET name = :name WHERE id = :id")
    abstract suspend fun rename(id: String, name: String)

    @Query("UPDATE pages SET position = :position WHERE id = :id")
    protected abstract suspend fun setPosition(id: String, position: Int)

    @Query("DELETE FROM pages WHERE id = :id")
    protected abstract suspend fun deleteById(id: String)

    @Query("DELETE FROM widgets WHERE pageId = :pageId")
    protected abstract suspend fun deleteWidgets(pageId: String)

    /** Makes [widgets] the only ones on the page. */
    @Transaction
    open suspend fun replaceWidgets(pageId: String, widgets: List<WidgetEntity>) {
        deleteWidgets(pageId)
        insertWidgets(widgets)
    }

    /** Creates a profile's first page, unless it already has pages. */
    @Transaction
    open suspend fun insertIfEmpty(page: PageEntity, widgets: List<WidgetEntity>) {
        if (orderedIds(page.profileId).isEmpty()) {
            insertPage(page)
            insertWidgets(widgets)
        }
    }

    /** Adds [page] with [widgets] after the profile's existing ones, whatever position it carries. */
    @Transaction
    open suspend fun append(page: PageEntity, widgets: List<WidgetEntity>) {
        val ids = orderedIds(page.profileId)
        savePositions(ids)
        insertPage(page.copy(position = ids.size))
        insertWidgets(widgets)
    }

    /** Moves a page by [offset] places, stopping at either end. */
    @Transaction
    open suspend fun move(id: String, offset: Int) {
        val ids = siblingIds(id).toMutableList()
        val from = ids.indexOf(id)
        if (from < 0) return
        val to = (from + offset).coerceIn(ids.indices)
        ids.add(to, ids.removeAt(from))
        savePositions(ids)
    }

    /** Deletes a page and its widgets. A profile's last remaining page is kept. */
    @Transaction
    open suspend fun deleteUnlessLast(id: String) {
        if (siblingIds(id).size > 1) deleteById(id)
    }

    private suspend fun savePositions(ids: List<String>) {
        ids.forEachIndexed { position, id -> setPosition(id, position) }
    }
}
