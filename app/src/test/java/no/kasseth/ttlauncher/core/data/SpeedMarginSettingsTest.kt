package no.kasseth.ttlauncher.core.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SpeedMarginSettingsTest {
    private val folder = TemporaryFolder()
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    @Before
    fun setUp() = folder.create()

    @After
    fun tearDown() {
        scope.cancel()
        folder.delete()
    }

    private fun store() = PreferenceDataStoreFactory.create(scope = scope) { File(folder.root, "settings.preferences_pb") }

    @Test
    fun marginsSavedBeforeTheNorwegianDefaultAreDropped() = runBlocking {
        val store = store()
        store.edit {
            it[intPreferencesKey("speed_warning_margin_kmh")] = 5
            it[intPreferencesKey("speed_warning_margin_percent")] = 10
            it[intPreferencesKey("speed_warning_margin_80")] = 7
        }
        val repository = DataStoreSettingsRepository(store)
        val settings = repository.settings.first()
        assertEquals(3, settings.speedMarginKmh)
        assertEquals(3, settings.speedMarginPercent)
        assertEquals(emptyMap<Int, Int>(), settings.speedWarningMargins)

        repository.setSpeedWarningMargin(20, 4)
        val saved = store.data.first()
        assertNull(saved[intPreferencesKey("speed_warning_margin_kmh")])
        assertNull(saved[intPreferencesKey("speed_warning_margin_80")])
        assertEquals(mapOf(20 to 4), repository.settings.first().speedWarningMargins)
    }
}
