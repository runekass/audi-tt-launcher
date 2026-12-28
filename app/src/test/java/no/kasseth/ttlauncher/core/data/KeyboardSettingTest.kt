package no.kasseth.ttlauncher.core.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.rules.TemporaryFolder

class KeyboardSettingTest {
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
    fun theLaunchersOwnKeyboardIsTheDefault() = runBlocking {
        assertTrue(repository().settings.first().ownKeyboard)
    }

    @Test
    fun androidsKeyboardIsRememberedAndCanBeUndone() = runBlocking {
        val repository = repository()
        repository.setOwnKeyboard(false)
        assertFalse(repository.settings.first().ownKeyboard)
        repository.setOwnKeyboard(true)
        assertTrue(repository.settings.first().ownKeyboard)
    }
}
