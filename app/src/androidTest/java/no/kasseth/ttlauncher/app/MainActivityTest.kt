package no.kasseth.ttlauncher.app

import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityTest {
    /** Runs before the activity starts, so every test begins with the default page. */
    @get:Rule(order = 0)
    val emptyDatabase = object : ExternalResource() {
        override fun before() =
            ApplicationProvider.getApplicationContext<LauncherApplication>().database.clearAllTables()
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    @Before
    fun waitForPages() = waitForText("Pages")

    @OptIn(ExperimentalTestApi::class)
    private fun waitForText(text: String) = compose.waitUntilAtLeastOneExists(hasText(text), 5_000)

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

    @Test
    fun addedAndRenamedPageCanBeSwipedToAndSurvivesRecreation() {
        compose.onNodeWithText("Pages").performClick()
        compose.onNodeWithText("Add page").performClick()
        waitForText("Page 2")
        compose.onAllNodesWithText("Rename")[1].performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("Music")
        compose.onNodeWithText("Save").performClick()
        waitForText("Music")
        compose.onNodeWithText("Done").performClick()

        compose.onNodeWithText("1 of 2").assertIsDisplayed()
        compose.onRoot().performTouchInput { swipeLeft() }
        waitForText("2 of 2")
        compose.onNodeWithText("Music").assertIsDisplayed()

        compose.activityRule.scenario.recreate()
        waitForText("2 of 2")
        compose.onNodeWithText("Home").performClick()
        waitForText("1 of 2")
    }

    @Test
    fun deletingAsksFirstAndBackCancels() {
        compose.onNodeWithText("Pages").performClick()
        compose.onNodeWithText("Delete").assertIsNotEnabled()
        compose.onNodeWithText("Add page").performClick()
        waitForText("Page 2")

        compose.onAllNodesWithText("Delete")[1].performClick()
        Espresso.pressBack()
        waitForText("Add page")
        compose.onNodeWithText("Page 2").assertIsDisplayed()

        compose.onAllNodesWithText("Delete")[1].performClick()
        compose.onNodeWithText("Delete").performClick()
        waitForText("Add page")
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Page 2").fetchSemanticsNodes().isEmpty() }
    }
}
