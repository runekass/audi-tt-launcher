package no.kasseth.ttlauncher.app

import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.center
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import android.Manifest
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import no.kasseth.ttlauncher.feature.maps.MapAvailability
import no.kasseth.ttlauncher.feature.maps.mapAvailability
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
        override fun before() {
            val launcher = ApplicationProvider.getApplicationContext<LauncherApplication>()
            launcher.database.clearAllTables()
            runBlocking { launcher.settingsStore.edit { it.clear() } }
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    @Before
    fun waitForPages() = waitForText("Media")

    @OptIn(ExperimentalTestApi::class)
    private fun waitForText(text: String) = compose.waitUntilAtLeastOneExists(hasText(text), 5_000)

    /** Edit, Pages and Profiles are in Settings since the dock was given Navigation, Media and Phone. */
    private fun openWhenParked(button: String) {
        compose.onNodeWithText("Settings").performClick()
        compose.onNodeWithText(if (button == "Edit") "Edit this page" else button).performClick()
        compose.onNodeWithText("I am parked").performClick()
    }

    private fun addEmptyPage() {
        compose.onNodeWithText("Add page").performClick()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Empty"))
        compose.onNodeWithText("Empty").performClick()
    }

    private fun widget(description: String) = compose.onNodeWithContentDescription(description)

    @Test
    fun showsLandscapeHomeWithRadioAndDock() {
        assertEquals(Configuration.ORIENTATION_LANDSCAPE, compose.activity.resources.configuration.orientation)
        compose.onAllNodesWithText("Choose a station").assertCountEquals(1)
        compose.onNodeWithText("Settings").assertIsDisplayed().assertHasClickAction()
        click("Settings")
        compose.onNodeWithText("Android settings").assertIsDisplayed().assertHasClickAction()
        compose.onNodeWithText("Home app").assertIsDisplayed().assertHasClickAction()
        compose.onNodeWithContentDescription("Home").performClick()
        waitForText("Media")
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
        openWhenParked("Pages")
        addEmptyPage()
        waitForText("Page 2")
        compose.onNodeWithContentDescription("Rename Page 2").performClick()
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
        openWhenParked("Pages")
        compose.onNodeWithContentDescription("Delete Home").assertIsNotEnabled()
        addEmptyPage()
        waitForText("Page 2")

        compose.onNodeWithContentDescription("Delete Page 2").performClick()
        Espresso.pressBack()
        waitForText("Add page")
        compose.onNodeWithText("Page 2").assertIsDisplayed()

        compose.onNodeWithContentDescription("Delete Page 2").performClick()
        compose.onNodeWithText("Delete").performClick()
        waitForText("Add page")
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Page 2").fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun widgetsCanBeResizedMovedAddedAndSaved() {
        openWhenParked("Edit")
        // Dragging by one row's height; the clock fills four rows.
        val clock = "Clock, column 1, row 1, size 2 by 4"
        val rowStep = widget(clock).fetchSemanticsNode().size.height / 4f
        widget(clock).performClick()
        widget("Resize Clock").performTouchInput { drag(Offset(0f, -2 * rowStep)) }
        widget("Clock, column 1, row 1, size 2 by 2").performTouchInput { drag(Offset(0f, 2 * rowStep)) }
        widget("Clock, column 1, row 3, size 2 by 2").assertIsDisplayed()

        compose.onNodeWithText("Add widget").performClick()
        compose.onNodeWithText("Clock").performClick()
        widget("Clock, column 1, row 1, size 2 by 2").assertIsDisplayed()
        compose.onNodeWithText("Save").performClick()
        waitForText("Media")

        compose.activityRule.scenario.recreate()
        waitForText("Media")
        openWhenParked("Edit")
        widget("Clock, column 1, row 1, size 2 by 2").assertIsDisplayed()
        widget("Clock, column 1, row 3, size 2 by 2").assertIsDisplayed()
    }

    @Test
    fun droppingOnAnotherWidgetPutsItBack() {
        openWhenParked("Edit")
        val radio = "Internet radio, column 3, row 1, size 2 by 2"
        widget(radio).performTouchInput { drag(Offset(0f, height.toFloat())) }
        widget(radio).assertIsDisplayed()
        compose.onNodeWithText("Undo").assertIsNotEnabled()
    }

    @Test
    fun cancellingAsksBeforeDiscardingChanges() {
        openWhenParked("Edit")
        widget("Internet radio, column 3, row 1, size 2 by 2").performClick()
        compose.onNodeWithText("Remove").performClick()
        Espresso.pressBack()
        compose.onNodeWithText("Keep editing").performClick()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Discard").performClick()
        waitForText("Media")
        compose.onAllNodesWithText("Choose a station").assertCountEquals(1)
    }

    @Test
    fun longPressStillAsksWhetherParked() {
        compose.onAllNodesWithText("Choose a station")[0].performTouchInput { longClick() }
        compose.onNodeWithText("I am parked").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        waitForText("Media")
    }

    @Test
    fun appCanBeChosenForAShortcutAndIsKept() {
        val shortcut = "App shortcut, column 3, row 3, size 2 by 2"
        // Tapping a shortcut without an app leads to the editor.
        compose.onNodeWithText("Tap to choose an app").performClick()
        compose.onNodeWithText("I am parked").performClick()
        widget(shortcut).performClick()
        compose.onNodeWithText("Choose app").performClick()
        waitForScrollable()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Settings"))
        compose.onNodeWithText("Settings").performClick()
        compose.onNodeWithText("Save").performClick()

        // One is the shortcut, the other the dock button.
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Settings").fetchSemanticsNodes().size == 2 }
        compose.activityRule.scenario.recreate()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Settings").fetchSemanticsNodes().size == 2 }
    }

    @Test
    fun destinationCanBeAddedAndIsKept() {
        compose.onNodeWithText("Tap to choose an app").performClick()
        click("I am parked")
        widget("App shortcut, column 3, row 3, size 2 by 2").performClick()
        click("Remove")
        click("Add widget")
        click("Destination")
        compose.onNodeWithText("Name, for example Home").performTextInput("Hjem")
        compose.onNodeWithText("Address").performTextInput("Storgata 1, Oslo")
        click("Save")
        waitForText("Set destination")
        click("Save")

        waitForText("Directions to")
        compose.activityRule.scenario.recreate()
        waitForText("Hjem")
        compose.onNodeWithText("Directions to").assertIsDisplayed()
    }

    @Test
    fun longPressOnShortcutAsksWhetherParked() {
        compose.onNodeWithText("Tap to choose an app").performTouchInput { longClick() }
        compose.onNodeWithText("I am parked").assertIsDisplayed()
    }

    private fun click(text: String) = compose.onNodeWithText(text).performClick()

    private fun manageProfiles() {
        click("Settings")
        click("Profiles")
        click("Manage")
        click("I am parked")
    }

    @Test
    fun profilesHaveTheirOwnPagesAndTheChoiceIsKept() {
        openWhenParked("Pages")
        addEmptyPage()
        waitForText("Page 2")
        click("Done")
        waitForText("1 of 2")

        manageProfiles()
        click("Add profile")
        waitForText("Profile 2")
        compose.onNodeWithContentDescription("Rename Profile 2").performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("Anna")
        click("Save")
        waitForText("Anna")
        click("Done")
        click("Anna")
        waitForText("Media")
        compose.onNodeWithText("Anna").assertIsDisplayed()
        compose.onAllNodesWithText("1 of 2").assertCountEquals(0)

        compose.activityRule.scenario.recreate()
        waitForText("Anna")
        manageProfiles()
        click("Startup")
        click("Run startup now")
        waitForText("Media")
        compose.onNodeWithText("Anna").assertIsDisplayed()

        click("Settings")
        click("Profiles")
        click("Driver")
        waitForText("1 of 2")
    }

    @Test
    fun alwaysAskShowsTheChooserAndBackDoesNotSkipIt() {
        manageProfiles()
        click("Startup")
        click("Always ask")
        waitForText("Shows the profile chooser every time.")
        click("Run startup now")
        waitForText("Who is driving?")
        compose.onAllNodesWithText("Cancel").assertCountEquals(0)
        Espresso.pressBack()
        click("Guest")
        waitForText("Media")
        compose.onNodeWithText("Guest").assertIsDisplayed()
    }

    @Test
    fun simulatedPhonesOfTwoProfilesAskWhoIsDriving() {
        manageProfiles()
        click("Add profile")
        waitForText("Profile 2")
        listOf("Driver" to "Phone A", "Profile 2" to "Phone B").forEach { (profile, phone) ->
            compose.onNodeWithContentDescription("Phones for $profile").performClick()
            compose.onNodeWithText("SIMULATED phones, for testing on the emulator.").assertIsDisplayed()
            compose.onNodeWithContentDescription("Calls with $phone").performClick()
            waitForChosen("Calls with ", 1)
            click("Done")
        }
        click("Startup")
        click("Automatic")
        waitForText("Look for phones for")
        // Phones A and B connect after one second.
        listOf(0, 1).forEach { compose.onAllNodesWithText("1 s")[it].performScrollTo().performClick() }
        click("Run startup now")
        waitForText("Who is driving?")
        compose.onAllNodesWithText("SIMULATED phone connected").assertCountEquals(2)
        click("Profile 2")
        waitForText("Media")
        compose.onNodeWithText("Profile 2").assertIsDisplayed()
    }

    private fun waitForSelected(text: String, count: Int) = compose.waitUntil(5_000) {
        compose.onAllNodes(hasText(text) and isSelected()).fetchSemanticsNodes().size == count
    }

    /** For icon buttons, which have a description instead of text. */
    private fun waitForChosen(description: String, count: Int) = compose.waitUntil(5_000) {
        compose.onAllNodes(hasContentDescription(description, substring = true) and isSelected())
            .fetchSemanticsNodes().size == count
    }

    @Test
    fun everyPhoneHasSeparatePhoneAndMusicButtons() {
        manageProfiles()
        compose.onNodeWithContentDescription("Phones for Driver").performClick()
        waitForText("Pair a new phone")
        compose.onAllNodes(hasContentDescription("Calls with ", substring = true)).assertCountEquals(3)
        compose.onAllNodes(hasContentDescription("Music from ", substring = true)).assertCountEquals(3)
        compose.onNodeWithContentDescription("Calls with Phone A").performClick()
        waitForChosen("Calls with ", 1)
        waitForChosen("Music from ", 0)
        compose.onNodeWithContentDescription("Music from Phone A").performClick()
        waitForChosen("Music from ", 1)
        compose.onNodeWithContentDescription("Calls with Phone A").performClick()
        waitForChosen("Calls with ", 0)
        waitForChosen("Music from ", 1)
    }

    @Test
    fun themeBelongsToTheProfileAndIsKept() {
        manageProfiles()
        compose.onNodeWithContentDescription("Theme for Driver").performClick()
        waitForSelected("Neutral", 1)
        click("Sport")
        waitForSelected("Sport", 1)
        waitForSelected("Neutral", 0)
        click("Done")
        compose.onNodeWithContentDescription("Theme for Guest").performClick()
        waitForText("Theme for Guest")
        waitForSelected("Neutral", 1)
        click("Done")

        compose.activityRule.scenario.recreate()
        waitForText("Startup")
        compose.onNodeWithContentDescription("Theme for Driver").performClick()
        waitForSelected("Sport", 1)
    }

    @Test
    fun layoutCanStartAPageAndReplaceOne() {
        openWhenParked("Pages")
        click("Add page")
        Espresso.pressBack()
        click("Add page")
        click("Radio")
        waitForText("Done")
        waitForText("Radio")
        click("Done")
        waitForText("1 of 2")

        openWhenParked("Edit")
        click("Layouts")
        click("Classic")
        widget("Clock, column 1, row 1, size 2 by 3").assertIsDisplayed()
        click("Undo")
        widget("Clock, column 1, row 1, size 2 by 4").assertIsDisplayed()
        click("Layouts")
        click("Wide")
        click("Save")
        waitForText("Media")
        compose.activityRule.scenario.recreate()
        waitForText("Media")
        openWhenParked("Edit")
        widget("Clock, column 1, row 1, size 4 by 2").assertIsDisplayed()
        widget("Internet radio, column 1, row 3, size 2 by 2").assertIsDisplayed()
    }

    /** Uses the emulator's Settings app as a stand-in for a video app. */
    @Test
    fun appAddedToVideoAsksWhetherParkedFromEveryTab() {
        click("Apps")
        waitForScrollable()
        click("Video")
        click("Choose apps")
        click("I am parked")
        waitForText("Apps under Video")
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Settings"))
        click("Settings")
        waitForSelected("Settings", 1)
        click("Done")

        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Settings"))
        click("Settings")
        compose.onNodeWithText("Only watch video while parked.").assertIsDisplayed()
        click("Cancel")
        click("All apps")
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Settings"))
        click("Settings")
        compose.onNodeWithText("Only watch video while parked.").assertIsDisplayed()
        Espresso.pressBack()
        compose.onNodeWithContentDescription("Home").performClick()
        waitForText("Media")
    }

    /** Taps, long presses and swipes on the map must reach the launcher, not the map. */
    @Test
    fun mapWidgetLeavesTouchesToTheLauncher() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION).forEach {
            instrumentation.uiAutomation.grantRuntimePermission(compose.activity.packageName, it)
        }
        openWhenParked("Pages")
        addEmptyPage()
        waitForText("Page 2")
        click("Done")
        openWhenParked("Edit")
        click("Layouts")
        click("Navigation")
        click("Save")
        waitForText("Media")

        val map = compose.onNodeWithText(
            when (mapAvailability(compose.activity)) {
                MapAvailability.READY -> "Finding position…"
                MapAvailability.NO_KEY -> "The map needs a Google Maps key. See README."
                MapAvailability.NO_PLAY_SERVICES -> "The map needs Google Play services, which this unit does not have."
            },
            useUnmergedTree = true,
        )
        map.performTouchInput { longClick() }
        compose.onNodeWithText("I am parked").assertIsDisplayed()
        click("Cancel")
        waitForText("1 of 2")
        map.performTouchInput { swipeLeft() }
        waitForText("2 of 2")
    }

    @OptIn(ExperimentalTestApi::class)
    private fun waitForScrollable() = compose.waitUntilAtLeastOneExists(hasScrollToNodeAction(), 10_000)
}

private fun TouchInjectionScope.drag(by: Offset) = swipe(center, center + by, durationMillis = 400)
