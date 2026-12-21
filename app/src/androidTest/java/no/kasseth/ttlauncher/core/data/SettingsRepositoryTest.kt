package no.kasseth.ttlauncher.core.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import no.kasseth.ttlauncher.core.model.GlobalSettings
import no.kasseth.ttlauncher.core.model.StartupMode
import no.kasseth.ttlauncher.feature.profiles.SimulatedPhoneSource
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsRepositoryTest {
    private fun TestScope.newStore(): DataStore<Preferences> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { File(context.cacheDir, "${UUID.randomUUID()}.preferences_pb") },
        )
    }

    @Test
    fun settingsAreKeptAndUnknownValuesIgnored() = runTest {
        val store = newStore()
        val repository = DataStoreSettingsRepository(store)
        assertEquals(GlobalSettings(), repository.settings.first())

        repository.setStartupMode(StartupMode.AUTOMATIC)
        repository.setDiscoveryTimeout(15)
        repository.setLastProfile("p")
        assertEquals(GlobalSettings(StartupMode.AUTOMATIC, 15, "p"), repository.settings.first())

        store.edit { it[stringPreferencesKey("startup_mode")] = "FROM_NEWER_VERSION" }
        repository.setDiscoveryTimeout(9_999)
        assertEquals(GlobalSettings(lastProfileId = "p"), repository.settings.first())
    }

    @Test
    fun simulatedPhoneDelaysAreKept() = runTest {
        val phones = SimulatedPhoneSource(newStore())
        val id = phones.knownPhones[1].id
        assertEquals(emptyMap<String, Int>(), phones.delays.first())
        phones.setDelay(id, 4)
        assertEquals(mapOf(id to 4), phones.delays.first())
        phones.setDelay(id, null)
        assertEquals(emptyMap<String, Int>(), phones.delays.first())
    }
}
