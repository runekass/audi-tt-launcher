package no.kasseth.ttlauncher.core.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import no.kasseth.ttlauncher.core.model.ThemeId
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AccentSettingsTest {
    private val folder = TemporaryFolder()
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    @Before
    fun setUp() = folder.create()

    @After
    fun tearDown() {
        scope.cancel()
        folder.delete()
    }

    private fun repository() = DataStoreSettingsRepository(
        PreferenceDataStoreFactory.create(scope = scope) { File(folder.root, "settings.preferences_pb") },
    )

    @Test
    fun noColourIsChosenAtFirst() = runBlocking {
        assertEquals(emptyMap<ThemeId, String>(), repository().settings.first().accents)
    }

    @Test
    fun eachThemeRemembersItsOwnColour() = runBlocking {
        val repository = repository()
        repository.setAccent(ThemeId.ELEGANCE, "coral")
        repository.setAccent(ThemeId.SPORT, "white")
        repository.setAccent(ThemeId.ELEGANCE, "violet")
        assertEquals(
            mapOf(ThemeId.ELEGANCE to "violet", ThemeId.SPORT to "white"),
            repository.settings.first().accents,
        )
    }
}
