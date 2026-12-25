package no.kasseth.ttlauncher.feature.alerts

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

/** How long the mute holds: until the ignition goes off, for an hour, or until turned on again. */
enum class MuteMode { TRIP, HOUR, UNTIL_ON }

/** Settings > Alerts. [levels] holds only the types changed from their default. */
data class AlertPrefs(
    val enabled: Boolean = true,
    val language: SpeechLanguage = SpeechLanguage.NORWEGIAN,
    val muteMode: MuteMode = MuteMode.TRIP,
    /** Set by a mute in [MuteMode.UNTIL_ON], which is kept over restarts. */
    val mutedUntilOn: Boolean = false,
    val levels: Map<AlertType, AlertLevel> = emptyMap(),
) {
    fun levelFor(type: AlertType): AlertLevel = levels[type] ?: type.defaultLevel

    /** The setting for [alert]: its type's, and no more than [Alert.alsoFollows]'s when it has one. */
    fun levelFor(alert: Alert): AlertLevel {
        val own = levelFor(alert.type)
        return alert.alsoFollows?.let { minOf(own, levelFor(it)) } ?: own
    }
}

/** Kept in the launcher's settings file; damaged or unknown values fall back to the defaults. */
class AlertSettings(private val store: DataStore<Preferences>) {
    val prefs: Flow<AlertPrefs> = store.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map(::prefsOf)

    suspend fun setEnabled(on: Boolean) = store.edit { it[Enabled] = on }

    suspend fun setLanguage(language: SpeechLanguage) = store.edit { it[Language] = language.name }

    suspend fun setMuteMode(mode: MuteMode) = store.edit { it[Mute] = mode.name }

    suspend fun setMutedUntilOn(muted: Boolean) = store.edit { it[MutedUntilOn] = muted }

    suspend fun setLevel(type: AlertType, level: AlertLevel) = store.edit { it[levelKey(type)] = level.name }

    private companion object {
        val Enabled = booleanPreferencesKey("alerts_enabled")
        val Language = stringPreferencesKey("alerts_language")
        val Mute = stringPreferencesKey("alerts_mute_mode")
        val MutedUntilOn = booleanPreferencesKey("alerts_muted_until_on")

        fun levelKey(type: AlertType) = stringPreferencesKey("alerts_level_${type.name}")
    }

    private fun prefsOf(p: Preferences) = AlertPrefs(
        enabled = p[Enabled] ?: true,
        language = enumOrNull<SpeechLanguage>(p[Language]) ?: SpeechLanguage.NORWEGIAN,
        muteMode = enumOrNull<MuteMode>(p[Mute]) ?: MuteMode.TRIP,
        mutedUntilOn = p[MutedUntilOn] ?: false,
        levels = AlertType.entries.mapNotNull { type ->
            enumOrNull<AlertLevel>(p[levelKey(type)])?.let { type to it }
        }.toMap(),
    )
}

internal inline fun <reified E : Enum<E>> enumOrNull(name: String?): E? =
    enumValues<E>().firstOrNull { it.name == name }
