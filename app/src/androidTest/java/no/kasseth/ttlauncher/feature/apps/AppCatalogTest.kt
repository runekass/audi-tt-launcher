package no.kasseth.ttlauncher.feature.apps

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppCatalogTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val catalog = AndroidAppCatalog(context)

    @Test
    fun listsOtherAppsWithIconsButNotItself() = runTest {
        val apps = catalog.apps.first()
        assertTrue(apps.none { it.packageName == context.packageName })
        assertNotNull(catalog.icon(apps.first { it.packageName == "com.android.settings" }))
    }

    @Test
    fun missingAppHasNoIcon() = runTest {
        assertNull(catalog.icon(InstalledApp("com.example.missing", "com.example.missing.Main", "Missing")))
    }
}
