package no.kasseth.ttlauncher.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import no.kasseth.ttlauncher.core.model.GlobalSettings
import no.kasseth.ttlauncher.core.model.SpeedMarginMode
import no.kasseth.ttlauncher.core.model.StartupMode
import no.kasseth.ttlauncher.core.model.ThemeId

interface SettingsRepository {
    /** Falls back to the defaults if the settings cannot be read. */
    val settings: Flow<GlobalSettings>
    suspend fun setStartupMode(mode: StartupMode)
    suspend fun setDiscoveryTimeout(seconds: Int)
    suspend fun setLastProfile(id: String)
    suspend fun setSpeedWarningSound(on: Boolean)
    suspend fun setSpeedMarginMode(mode: SpeedMarginMode)
    suspend fun setSpeedMarginKmh(kmh: Int)
    suspend fun setSpeedMarginPercent(percent: Int)
    /** [limit] is one of [GlobalSettings.SpeedLimitsWithMargin]. */
    suspend fun setSpeedWarningMargin(limit: Int, kmh: Int)
    suspend fun setSpeedWarningDelay(seconds: Int)
    /** [key] is one of the theme's colours; each theme remembers its own. */
    suspend fun setAccent(theme: ThemeId, key: String)
    suspend fun setOwnKeyboard(on: Boolean)

    /** Settings' Glass: Blurred (true) or Painted. */
    suspend fun setBlurredGlass(on: Boolean)
}

class DataStoreSettingsRepository(private val store: DataStore<Preferences>) : SettingsRepository {

    override val settings: Flow<GlobalSettings> = store.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { saved ->
            val defaults = GlobalSettings()
            GlobalSettings(
                startupMode = StartupMode.entries.find { it.name == saved[Mode] } ?: defaults.startupMode,
                discoveryTimeoutSeconds = saved[Timeout]?.takeIf { it in GlobalSettings.DiscoveryTimeouts }
                    ?: defaults.discoveryTimeoutSeconds,
                lastProfileId = saved[LastProfile],
                speedWarningSound = saved[SpeedSound] ?: defaults.speedWarningSound,
                speedMarginMode = SpeedMarginMode.entries.find { it.name == saved[MarginMode] } ?: defaults.speedMarginMode,
                speedMarginKmh = saved[OneMargin]?.takeIf { it in GlobalSettings.SpeedMargins } ?: defaults.speedMarginKmh,
                speedMarginPercent = saved[MarginPercent]?.takeIf { it in GlobalSettings.SpeedPercents }
                    ?: defaults.speedMarginPercent,
                speedWarningMargins = GlobalSettings.SpeedLimitsWithMargin.mapNotNull { limit ->
                    saved[marginKey(limit)]?.takeIf { it in GlobalSettings.SpeedMargins }?.let { limit to it }
                }.toMap(),
                speedWarningDelaySeconds = saved[SpeedDelay]?.takeIf { it in GlobalSettings.SpeedDelays }
                    ?: defaults.speedWarningDelaySeconds,
                accents = ThemeId.entries.mapNotNull { theme -> saved[accentKey(theme)]?.let { theme to it } }.toMap(),
                ownKeyboard = saved[OwnKeyboard] ?: defaults.ownKeyboard,
                blurredGlass = saved[BlurredGlass] ?: defaults.blurredGlass,
            )
        }

    override suspend fun setStartupMode(mode: StartupMode) {
        store.edit { it[Mode] = mode.name }
    }

    override suspend fun setDiscoveryTimeout(seconds: Int) {
        store.edit { it[Timeout] = seconds }
    }

    override suspend fun setLastProfile(id: String) {
        store.edit { it[LastProfile] = id }
    }

    override suspend fun setSpeedWarningSound(on: Boolean) {
        store.edit { it[SpeedSound] = on }
    }

    override suspend fun setSpeedMarginMode(mode: SpeedMarginMode) {
        store.edit { it[MarginMode] = mode.name }
    }

    override suspend fun setSpeedMarginKmh(kmh: Int) {
        store.edit {
            forgetOldMargins(it)
            it[OneMargin] = kmh.coerceIn(GlobalSettings.SpeedMargins)
        }
    }

    override suspend fun setSpeedMarginPercent(percent: Int) {
        store.edit {
            forgetOldMargins(it)
            it[MarginPercent] = percent.coerceIn(GlobalSettings.SpeedPercents)
        }
    }

    override suspend fun setSpeedWarningMargin(limit: Int, kmh: Int) {
        require(limit in GlobalSettings.SpeedLimitsWithMargin) { "No margin of its own for $limit" }
        store.edit {
            forgetOldMargins(it)
            it[marginKey(limit)] = kmh.coerceIn(GlobalSettings.SpeedMargins)
        }
    }

    /** Margins saved before the Norwegian default are never read; this tidies them away. */
    private fun forgetOldMargins(prefs: MutablePreferences) {
        prefs.remove(intPreferencesKey("speed_warning_margin_kmh"))
        prefs.remove(intPreferencesKey("speed_warning_margin_percent"))
        OldMarginLimits.forEach { prefs.remove(intPreferencesKey("speed_warning_margin_$it")) }
    }

    override suspend fun setSpeedWarningDelay(seconds: Int) {
        store.edit { it[SpeedDelay] = seconds.coerceIn(GlobalSettings.SpeedDelays) }
    }

    override suspend fun setAccent(theme: ThemeId, key: String) {
        store.edit { it[accentKey(theme)] = key }
    }

    override suspend fun setOwnKeyboard(on: Boolean) {
        store.edit { it[OwnKeyboard] = on }
    }

    override suspend fun setBlurredGlass(on: Boolean) {
        store.edit { it[BlurredGlass] = on }
    }

    private companion object {
        val Mode = stringPreferencesKey("startup_mode")
        val Timeout = intPreferencesKey("discovery_timeout_seconds")
        val LastProfile = stringPreferencesKey("last_profile_id")
        val SpeedSound = booleanPreferencesKey("speed_warning_sound")
        // The margins got new keys with the Norwegian default (+3 km/h, 3 %): margins saved before it, under
        // "speed_warning_margin_…", are dropped once, so everyone starts on the police's rule.
        val OneMargin = intPreferencesKey("speed_margin_kmh")
        val MarginMode = stringPreferencesKey("speed_warning_margin_mode")
        val MarginPercent = intPreferencesKey("speed_margin_percent")
        val SpeedDelay = intPreferencesKey("speed_warning_delay_seconds")
        val OwnKeyboard = booleanPreferencesKey("own_keyboard")
        val BlurredGlass = booleanPreferencesKey("blurred_glass")

        val OldMarginLimits = listOf(30, 50, 60, 80, 90, 110)

        fun marginKey(limit: Int) = intPreferencesKey("speed_margin_$limit")

        /** By the theme's name, which is also saved in the profiles and so never changes. */
        fun accentKey(theme: ThemeId) = stringPreferencesKey("accent_${theme.name}")
    }
}
