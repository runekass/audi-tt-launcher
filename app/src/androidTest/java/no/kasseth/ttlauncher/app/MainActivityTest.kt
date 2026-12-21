package no.kasseth.ttlauncher.app

import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.Lifecycle
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun showsLandscapeHomeWithLabelledSamplesAndDock() {
        assertEquals(Configuration.ORIENTATION_LANDSCAPE, compose.activity.resources.configuration.orientation)
        compose.onAllNodesWithText("SAMPLE").assertCountEquals(2)
        compose.onNodeWithText("Settings").assertIsDisplayed().assertHasClickAction()
        compose.onNodeWithText("Home app").assertIsDisplayed().assertHasClickAction()
    }

    @Test
    fun backDoesNotCloseHome() {
        Espresso.pressBack()
        compose.waitForIdle()
        assertEquals(Lifecycle.State.RESUMED, compose.activityRule.scenario.state)
    }

    @Test
    fun isOfferedAsHomeApp() {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val candidates = compose.activity.packageManager
            .queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
        assertTrue(candidates.any { it.activityInfo.packageName == compose.activity.packageName })
    }
}
