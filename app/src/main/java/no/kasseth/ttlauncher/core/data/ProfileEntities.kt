package no.kasseth.ttlauncher.core.data

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey
import androidx.room.Relation
import no.kasseth.ttlauncher.core.model.AppHub
import no.kasseth.ttlauncher.core.model.LinkedPhone
import no.kasseth.ttlauncher.core.model.Phone
import no.kasseth.ttlauncher.core.model.PodcastShow
import no.kasseth.ttlauncher.core.model.Profile
import no.kasseth.ttlauncher.core.model.ThemeId

@Entity(tableName = "profiles")
data class ProfileEntity(
    @PrimaryKey val id: String,
    val name: String,
    val position: Int,
    val isGuest: Boolean,
    @ColumnInfo(defaultValue = "NEUTRAL") val theme: String = ThemeId.NEUTRAL.name,
    /** The station last started in this profile, offered again when the radio is off. */
    val lastStationId: String? = null,
    /** Next and Previous step through the favourites only, rather than every station. */
    @ColumnInfo(defaultValue = "0") val radioFavoritesOnly: Boolean = false,
)

/** A phone can belong to several profiles, and a profile can have several phones. */
@Entity(
    tableName = "profile_phones",
    primaryKeys = ["profileId", "phoneId"],
    foreignKeys = [
        ForeignKey(
            entity = ProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["profileId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class ProfilePhoneEntity(
    val profileId: String,
    val phoneId: String,
    val phoneName: String,
    @ColumnInfo(defaultValue = "1") val calls: Boolean,
    @ColumnInfo(defaultValue = "1") val music: Boolean,
)

/** The user's choice to show or hide an app in a hub. No row means the app follows its own category. */
@Entity(
    tableName = "profile_hub_apps",
    primaryKeys = ["profileId", "hub", "packageName"],
    foreignKeys = [
        ForeignKey(
            entity = ProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["profileId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class ProfileHubAppEntity(val profileId: String, val hub: String, val packageName: String, val shown: Boolean)

/** A favourite radio station of a profile. [stationId] may name a station that a later version removed. */
@Entity(
    tableName = "radio_favorites",
    primaryKeys = ["profileId", "stationId"],
    foreignKeys = [
        ForeignKey(
            entity = ProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["profileId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class RadioFavoriteEntity(val profileId: String, val stationId: String, val position: Int)

/**
 * A podcast show a profile follows. [showId] may name a show that NRK has since removed. [title] is NRK's,
 * kept so shows found by searching can be listed without asking NRK; empty for rows from version 9.
 */
@Entity(
    tableName = "podcast_follows",
    primaryKeys = ["profileId", "showId"],
    foreignKeys = [
        ForeignKey(
            entity = ProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["profileId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class PodcastFollowEntity(
    val profileId: String,
    val showId: String,
    val position: Int,
    @ColumnInfo(defaultValue = "") val title: String = "",
)

data class ProfileWithDetails(
    @Embedded val profile: ProfileEntity,
    @Relation(parentColumn = "id", entityColumn = "profileId") val phones: List<ProfilePhoneEntity>,
    @Relation(parentColumn = "id", entityColumn = "profileId") val hubApps: List<ProfileHubAppEntity>,
    @Relation(parentColumn = "id", entityColumn = "profileId") val radioFavorites: List<RadioFavoriteEntity>,
    @Relation(parentColumn = "id", entityColumn = "profileId") val podcastFollows: List<PodcastFollowEntity>,
)

fun ProfileWithDetails.toProfile() = Profile(
    id = profile.id,
    name = profile.name,
    isGuest = profile.isGuest,
    phones = phones.filter { it.calls || it.music }
        .map { LinkedPhone(Phone(it.phoneId, it.phoneName), it.calls, it.music) }.sortedBy { it.phone.name },
    theme = ThemeId.entries.find { it.name == profile.theme } ?: ThemeId.NEUTRAL,
    hubChoices = AppHub.entries.associateWith { hub ->
        hubApps.filter { it.hub == hub.name }.associate { it.packageName to it.shown }
    }.filterValues { it.isNotEmpty() },
    radioFavorites = radioFavorites.sortedBy { it.position }.map { it.stationId },
    lastStationId = profile.lastStationId,
    radioFavoritesOnly = profile.radioFavoritesOnly,
    podcastShows = podcastFollows.sortedBy { it.position }.map { PodcastShow(it.showId, it.title) },
)
