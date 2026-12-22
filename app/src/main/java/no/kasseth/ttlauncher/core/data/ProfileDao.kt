package no.kasseth.ttlauncher.core.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import java.util.UUID
import kotlinx.coroutines.flow.Flow

@Dao
abstract class ProfileDao {
    /** The guest profile comes last. */
    @Transaction
    @Query("SELECT * FROM profiles ORDER BY isGuest, position, id")
    abstract fun observeProfiles(): Flow<List<ProfileWithDetails>>

    @Query("SELECT COUNT(*) FROM profiles")
    protected abstract suspend fun count(): Int

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM profiles WHERE isGuest = 0")
    protected abstract suspend fun nextPosition(): Int

    @Insert
    protected abstract suspend fun insert(profile: ProfileEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract suspend fun insertIfMissing(profile: ProfileEntity)

    @Query("UPDATE profiles SET name = :name WHERE id = :id AND isGuest = 0")
    abstract suspend fun rename(id: String, name: String)

    @Query("UPDATE profiles SET theme = :theme WHERE id = :id")
    abstract suspend fun setTheme(id: String, theme: String)

    @Query("SELECT theme FROM profiles WHERE id = :id")
    protected abstract suspend fun themeOf(id: String): String?

    @Query("UPDATE profiles SET lastStationId = :stationId WHERE id = :id")
    abstract suspend fun setLastStation(id: String, stationId: String)

    @Query("SELECT lastStationId FROM profiles WHERE id = :id")
    protected abstract suspend fun lastStationOf(id: String): String?

    @Query("UPDATE profiles SET radioFavoritesOnly = :favoritesOnly WHERE id = :id")
    abstract suspend fun setRadioFavoritesOnly(id: String, favoritesOnly: Boolean)

    @Query("SELECT radioFavoritesOnly FROM profiles WHERE id = :id")
    protected abstract suspend fun radioFavoritesOnlyOf(id: String): Boolean?

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM radio_favorites WHERE profileId = :profileId")
    protected abstract suspend fun nextFavoritePosition(profileId: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract suspend fun insertFavorites(favorites: List<RadioFavoriteEntity>)

    /** Adds [stationId] after the profile's other favourites. Has no effect if it already is one. */
    @Transaction
    open suspend fun addFavorite(profileId: String, stationId: String) =
        insertFavorites(listOf(RadioFavoriteEntity(profileId, stationId, nextFavoritePosition(profileId))))

    @Query("DELETE FROM radio_favorites WHERE profileId = :profileId AND stationId = :stationId")
    abstract suspend fun removeFavorite(profileId: String, stationId: String)

    @Query("SELECT * FROM radio_favorites WHERE profileId = :profileId")
    protected abstract suspend fun favoritesOf(profileId: String): List<RadioFavoriteEntity>

    @Query("UPDATE radio_favorites SET position = :position WHERE profileId = :profileId AND stationId = :stationId")
    protected abstract suspend fun setFavoritePosition(profileId: String, stationId: String, position: Int)

    /**
     * Puts the profile's favourites in the order of [stationIds]. Ids that are not favourites are ignored;
     * favourites missing from the list keep their order after the others.
     */
    @Transaction
    open suspend fun orderFavorites(profileId: String, stationIds: List<String>) {
        val rest = favoritesOf(profileId).sortedBy { it.position }.map { it.stationId }.filterNot { it in stationIds }
        (stationIds.distinct() + rest).forEachIndexed { i, id -> setFavoritePosition(profileId, id, i) }
    }

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM podcast_follows WHERE profileId = :profileId")
    protected abstract suspend fun nextFollowPosition(profileId: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract suspend fun insertFollows(follows: List<PodcastFollowEntity>)

    /** Adds [showId] after the profile's other shows. Has no effect if it is already followed. */
    @Transaction
    open suspend fun followShow(profileId: String, showId: String, title: String) =
        insertFollows(listOf(PodcastFollowEntity(profileId, showId, nextFollowPosition(profileId), title)))

    @Query("DELETE FROM podcast_follows WHERE profileId = :profileId AND showId = :showId")
    abstract suspend fun unfollowShow(profileId: String, showId: String)

    @Query("SELECT * FROM podcast_follows WHERE profileId = :profileId")
    protected abstract suspend fun followsOf(profileId: String): List<PodcastFollowEntity>

    /** Also deletes the profile's pages, widgets, phone links, favourites and followed shows. */
    @Query("DELETE FROM profiles WHERE id = :id AND isGuest = 0")
    abstract suspend fun delete(id: String)

    /** Also updates a phone that is already linked. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun linkPhone(phone: ProfilePhoneEntity)

    @Query("DELETE FROM profile_phones WHERE profileId = :profileId AND phoneId = :phoneId")
    abstract suspend fun unlinkPhone(profileId: String, phoneId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun setHubApps(choices: List<ProfileHubAppEntity>)

    @Query("SELECT * FROM profile_hub_apps WHERE profileId = :profileId")
    protected abstract suspend fun hubAppsOf(profileId: String): List<ProfileHubAppEntity>

    @Transaction
    @Query("SELECT * FROM pages WHERE profileId = :profileId")
    protected abstract suspend fun pagesOf(profileId: String): List<PageWithWidgets>

    @Insert
    protected abstract suspend fun insertPages(pages: List<PageEntity>)

    @Insert
    protected abstract suspend fun insertWidgets(widgets: List<WidgetEntity>)

    /** [first] is only created when there are no profiles at all, so it does not return after being deleted. */
    @Transaction
    open suspend fun ensureDefaults(first: ProfileEntity, guest: ProfileEntity) {
        if (count() == 0) insert(first)
        insertIfMissing(guest)
    }

    /**
     * Adds [profile] after the existing ones. Pages, theme, hub apps, radio choices and followed shows are copied from [copyFrom]
     * if given; phones are not.
     */
    @Transaction
    open suspend fun append(profile: ProfileEntity, copyFrom: String?) {
        val theme = copyFrom?.let { themeOf(it) } ?: profile.theme
        val lastStation = copyFrom?.let { lastStationOf(it) }
        val favoritesOnly = copyFrom?.let { radioFavoritesOnlyOf(it) } ?: profile.radioFavoritesOnly
        insert(
            profile.copy(
                position = nextPosition(),
                theme = theme,
                lastStationId = lastStation,
                radioFavoritesOnly = favoritesOnly,
            ),
        )
        val copies = copyFrom?.let { pagesOf(it) }.orEmpty().map { source ->
            val page = source.page.copy(id = newId(), profileId = profile.id)
            PageWithWidgets(page, source.widgets.map { it.copy(id = newId(), pageId = page.id) })
        }
        insertPages(copies.map { it.page })
        insertWidgets(copies.flatMap { it.widgets })
        if (copyFrom != null) {
            setHubApps(hubAppsOf(copyFrom).map { it.copy(profileId = profile.id) })
            insertFavorites(favoritesOf(copyFrom).map { it.copy(profileId = profile.id) })
            insertFollows(followsOf(copyFrom).map { it.copy(profileId = profile.id) })
        }
    }

    private fun newId() = UUID.randomUUID().toString()
}
