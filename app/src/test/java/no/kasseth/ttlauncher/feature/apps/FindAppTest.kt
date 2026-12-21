package no.kasseth.ttlauncher.feature.apps

import no.kasseth.ttlauncher.core.model.AppShortcutConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FindAppTest {
    private val first = InstalledApp("com.maps", "com.maps.First", "First")
    private val second = InstalledApp("com.maps", "com.maps.Second", "Second")
    private val apps = listOf(first, second)

    @Test
    fun `exact start screen wins`() =
        assertEquals(second, apps.find(AppShortcutConfig("com.maps", "com.maps.Second", "Second")))

    @Test
    fun `renamed start screen falls back to the same app`() =
        assertEquals(first, apps.find(AppShortcutConfig("com.maps", "com.maps.Old", "Maps")))

    @Test
    fun `uninstalled app is not found`() =
        assertNull(apps.find(AppShortcutConfig("com.other", "com.other.Main", "Other")))
}
