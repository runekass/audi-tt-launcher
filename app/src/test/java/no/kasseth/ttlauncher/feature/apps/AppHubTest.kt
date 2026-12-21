package no.kasseth.ttlauncher.feature.apps

import android.content.pm.ApplicationInfo
import no.kasseth.ttlauncher.core.model.AppHub
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppHubTest {
    private val maps = InstalledApp("maps", "maps.Main", "Maps", AppHub.NAVIGATION)
    private val tv = InstalledApp("tv", "tv.Main", "TV", AppHub.VIDEO)
    private val other = InstalledApp("other", "other.Main", "Other")
    private val apps = listOf(maps, tv, other)

    @Test
    fun `apps follow their category until the user decides`() {
        assertEquals(listOf(tv), apps.inHub(AppHub.VIDEO, emptyMap()))
        val choices = mapOf(AppHub.VIDEO to mapOf("tv" to false, "other" to true, "uninstalled" to true))
        assertEquals(listOf(other), apps.inHub(AppHub.VIDEO, choices))
        assertEquals(listOf(maps), apps.inHub(AppHub.NAVIGATION, choices))
    }

    @Test
    fun `category comes from the known list first, then from the app`() {
        assertEquals(AppHub.VIDEO, hubOf("no.nrk.tv", ApplicationInfo.CATEGORY_UNDEFINED))
        assertEquals(AppHub.NAVIGATION, hubOf("com.waze", ApplicationInfo.CATEGORY_SOCIAL))
        assertEquals(AppHub.VIDEO, hubOf("x", ApplicationInfo.CATEGORY_VIDEO))
        assertEquals(AppHub.NAVIGATION, hubOf("x", ApplicationInfo.CATEGORY_MAPS))
        assertNull(hubOf("x", ApplicationInfo.CATEGORY_AUDIO))
    }
}
