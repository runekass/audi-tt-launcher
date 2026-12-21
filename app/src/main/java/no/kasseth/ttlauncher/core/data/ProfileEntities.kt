package no.kasseth.ttlauncher.core.data

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey
import androidx.room.Relation
import no.kasseth.ttlauncher.core.model.LinkedPhone
import no.kasseth.ttlauncher.core.model.Phone
import no.kasseth.ttlauncher.core.model.Profile

@Entity(tableName = "profiles")
data class ProfileEntity(
    @PrimaryKey val id: String,
    val name: String,
    val position: Int,
    val isGuest: Boolean,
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

data class ProfileWithPhones(
    @Embedded val profile: ProfileEntity,
    @Relation(parentColumn = "id", entityColumn = "profileId") val phones: List<ProfilePhoneEntity>,
)

fun ProfileWithPhones.toProfile() = Profile(
    id = profile.id,
    name = profile.name,
    isGuest = profile.isGuest,
    phones = phones.filter { it.calls || it.music }
        .map { LinkedPhone(Phone(it.phoneId, it.phoneName), it.calls, it.music) }.sortedBy { it.phone.name },
)
