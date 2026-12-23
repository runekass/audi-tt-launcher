package no.kasseth.ttlauncher.core.data

import androidx.datastore.core.DataStore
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
import no.kasseth.ttlauncher.core.model.StartupMode

interface SettingsRepository {
    /** Falls back to the defaults if the settings cannot be read. */
    val settings: Flow<GlobalSettings>
    suspend fun setStartupMode(mode: StartupMode)
    suspend fun setDiscoveryTimeout(seconds: Int)
    suspend fun setLastProfile(id: String)
    suspend fun setSpeedWarningSound(on: Boolean)
    /** [limit] is one of [GlobalSettings.SpeedLimitsWithMargin]. */
    suspend fun setSpeedWarningMargin(limit: Int, kmh: Int)
    suspend fun setSpeedWarningDelay(seconds: Int)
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
                speedWarningMargins = GlobalSettings.SpeedLimitsWithMargin.associateWith { limit ->
                    // The single margin of the first version is the start for every limit.
                    listOf(saved[marginKey(limit)], saved[OneMargin], GlobalSettings.DefaultSpeedMargin)
                        .firstNotNullOf { it?.takeIf { kmh -> kmh in GlobalSettings.SpeedMargins } }
                },
                speedWarningDelaySeconds = saved[SpeedDelay]?.takeIf { it in GlobalSettings.SpeedDelays }
                    ?: defaults.speedWarningDelaySeconds,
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

    override suspend fun setSpeedWarningMargin(limit: Int, kmh: Int) {
        require(limit in GlobalSettings.SpeedLimitsWithMargin) { "No margin of its own for $limit" }
        store.edit { it[marginKey(limit)] = kmh.coerceIn(GlobalSettings.SpeedMargins) }
    }

    override suspend fun setSpeedWarningDelay(seconds: Int) {
        store.edit { it[SpeedDelay] = seconds.coerceIn(GlobalSettings.SpeedDelays) }
    }

    private companion object {
        val Mode = stringPreferencesKey("startup_mode")
        val Timeout = intPreferencesKey("discovery_timeout_seconds")
        val LastProfile = stringPreferencesKey("last_profile_id")
        val SpeedSound = booleanPreferencesKey("speed_warning_sound")
        val OneMargin = intPreferencesKey("speed_warning_margin_kmh")
        val SpeedDelay = intPreferencesKey("speed_warning_delay_seconds")

        fun marginKey(limit: Int) = intPreferencesKey("speed_warning_margin_$limit")
    }
}
