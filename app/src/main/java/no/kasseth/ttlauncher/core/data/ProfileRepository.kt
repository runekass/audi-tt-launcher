package no.kasseth.ttlauncher.core.data

import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import no.kasseth.ttlauncher.core.model.AppHub
import no.kasseth.ttlauncher.core.model.LinkedPhone
import no.kasseth.ttlauncher.core.model.PodcastShow
import no.kasseth.ttlauncher.core.model.Profile
import no.kasseth.ttlauncher.core.model.ThemeId

/** Also used by [Migration2To3], so these must not change. */
const val FIRST_PROFILE_ID = "driver"
const val GUEST_PROFILE_ID = "guest"

interface ProfileRepository {
    /** Profiles in display order. Always includes the guest profile. */
    val profiles: Flow<List<Profile>>

    /**
     * The new profile gets copies of the pages, theme, hub apps, radio choices and followed shows of [copyFrom], or the standard
     * ones if null.
     */
    suspend fun add(name: String, copyFrom: String? = null)

    /** Has no effect on the guest profile; neither has [delete]. */
    suspend fun rename(id: String, name: String)
    suspend fun delete(id: String)
    suspend fun setTheme(id: String, theme: ThemeId)

    /** Shows or hides an app in a hub, whatever its own category. */
    suspend fun setInHub(profileId: String, hub: AppHub, packageName: String, shown: Boolean)

    /** Links the phone, or updates what it is used for. */
    suspend fun linkPhone(profileId: String, phone: LinkedPhone)
    suspend fun unlinkPhone(profileId: String, phoneId: String)

    /** A new favourite comes after the others. */
    suspend fun setRadioFavorite(profileId: String, stationId: String, favorite: Boolean)

    /** Puts the favourites in the order of [stationIds]. */
    suspend fun orderRadioFavorites(profileId: String, stationIds: List<String>)
    suspend fun setLastStation(profileId: String, stationId: String)

    /** Whether Next and Previous step through the favourites only. */
    suspend fun setRadioFavoritesOnly(profileId: String, favoritesOnly: Boolean)

    /** A newly followed show comes after the others. */
    suspend fun setPodcastFollowed(profileId: String, show: PodcastShow, followed: Boolean)
}

class RoomProfileRepository(
    private val dao: ProfileDao,
    private val firstName: () -> String,
    private val guestName: () -> String,
) : ProfileRepository {

    override val profiles: Flow<List<Profile>> = flow {
        dao.ensureDefaults(
            first = ProfileEntity(FIRST_PROFILE_ID, firstName(), position = 0, isGuest = false),
            guest = ProfileEntity(GUEST_PROFILE_ID, guestName(), position = 0, isGuest = true),
        )
        emitAll(dao.observeProfiles().map { profiles -> profiles.map { it.toProfile() } })
    }

    override suspend fun add(name: String, copyFrom: String?) =
        dao.append(ProfileEntity(UUID.randomUUID().toString(), name, position = 0, isGuest = false), copyFrom)

    override suspend fun rename(id: String, name: String) = dao.rename(id, name)
    override suspend fun delete(id: String) = dao.delete(id)
    override suspend fun setTheme(id: String, theme: ThemeId) = dao.setTheme(id, theme.name)

    override suspend fun setInHub(profileId: String, hub: AppHub, packageName: String, shown: Boolean) =
        dao.setHubApps(listOf(ProfileHubAppEntity(profileId, hub.name, packageName, shown)))

    override suspend fun linkPhone(profileId: String, phone: LinkedPhone) =
        dao.linkPhone(ProfilePhoneEntity(profileId, phone.id, phone.phone.name, phone.calls, phone.music))

    override suspend fun unlinkPhone(profileId: String, phoneId: String) = dao.unlinkPhone(profileId, phoneId)

    override suspend fun setRadioFavorite(profileId: String, stationId: String, favorite: Boolean) =
        if (favorite) dao.addFavorite(profileId, stationId) else dao.removeFavorite(profileId, stationId)

    override suspend fun orderRadioFavorites(profileId: String, stationIds: List<String>) =
        dao.orderFavorites(profileId, stationIds)

    override suspend fun setLastStation(profileId: String, stationId: String) = dao.setLastStation(profileId, stationId)

    override suspend fun setRadioFavoritesOnly(profileId: String, favoritesOnly: Boolean) =
        dao.setRadioFavoritesOnly(profileId, favoritesOnly)

    override suspend fun setPodcastFollowed(profileId: String, show: PodcastShow, followed: Boolean) =
        if (followed) dao.followShow(profileId, show.id, show.title) else dao.unfollowShow(profileId, show.id)
}
