package no.kasseth.ttlauncher.app

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.ui.fit.FitScreen
import no.kasseth.ttlauncher.core.model.AppShortcutConfig
import no.kasseth.ttlauncher.core.model.GOOGLE_MAPS
import no.kasseth.ttlauncher.feature.maps.GuidanceProblem
import no.kasseth.ttlauncher.feature.maps.GuidanceState
import no.kasseth.ttlauncher.feature.maps.Place
import no.kasseth.ttlauncher.feature.maps.navigationUri
import no.kasseth.ttlauncher.feature.maps.searchUri
import no.kasseth.ttlauncher.feature.apps.InstalledApp
import no.kasseth.ttlauncher.feature.apps.LocalAppIcons
import no.kasseth.ttlauncher.feature.apps.appIntent
import no.kasseth.ttlauncher.feature.home.HomeViewModel
import no.kasseth.ttlauncher.feature.profiles.ProfileViewModel
import no.kasseth.ttlauncher.feature.podcast.NrkPodcastSource
import no.kasseth.ttlauncher.feature.podcast.PodcastViewModel
import no.kasseth.ttlauncher.feature.radio.NrkProgrammeGuide
import no.kasseth.ttlauncher.feature.radio.RadioViewModel
import no.kasseth.ttlauncher.feature.road.RoadService

class MainActivity : ComponentActivity() {

    private val launcher get() = application as LauncherApplication

    private val homePresses = Channel<Unit>(Channel.CONFLATED)

    private val profileViewModel: ProfileViewModel by viewModels {
        viewModelFactory {
            initializer {
                ProfileViewModel(launcher.profileRepository, launcher.settingsRepository, launcher.phoneSource)
            }
        }
    }

    private val viewModel: HomeViewModel by viewModels {
        viewModelFactory {
            initializer { HomeViewModel(launcher.pageRepository, launcher.appCatalog, profileViewModel.activeId) }
        }
    }

    private val radioViewModel: RadioViewModel by viewModels {
        viewModelFactory {
            initializer {
                RadioViewModel(
                    launcher.radioPlayer,
                    launcher.profileRepository,
                    profileViewModel.profiles,
                    profileViewModel.activeId,
                    NrkProgrammeGuide(),
                    launcher.stations.lists,
                )
            }
        }
    }

    private val podcastViewModel: PodcastViewModel by viewModels {
        viewModelFactory {
            initializer {
                PodcastViewModel(
                    launcher.radioPlayer,
                    launcher.profileRepository,
                    launcher.podcastProgress,
                    NrkPodcastSource(),
                    profileViewModel.profiles,
                    profileViewModel.activeId,
                )
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Early, so the radio widget shows what is already playing.
        launcher.radioPlayer.connect()
        val homePressFlow = homePresses.receiveAsFlow()
        setContent {
            // A home screen has nothing behind it, so Back must not close it.
            BackHandler {}
            // At least 1024 x 600 dp on every screen, as the launcher is laid out for the head unit at 160 dpi.
            FitScreen {
                CompositionLocalProvider(LocalAppIcons provides launcher.appCatalog::icon) {
                    LauncherApp(
                        viewModel = viewModel,
                        profileViewModel = profileViewModel,
                        radioViewModel = radioViewModel,
                        podcastViewModel = podcastViewModel,
                        homePresses = homePressFlow,
                        onOpenApp = ::openApp,
                        onNavigate = ::navigate,
                        onContinueInMaps = ::continueInMaps,
                        onOpenSettings = { openSettings(Settings.ACTION_SETTINGS) },
                        onChooseHomeApp = { openSettings(Settings.ACTION_HOME_SETTINGS) },
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        startRoad()
    }

    /**
     * The road position, speed sign and road alerts for the whole app, kept going behind other apps by
     * [RoadService]. Started each time the launcher is shown, since Android allows the service only from the front.
     */
    fun startRoad() {
        RoadService.start(this)
        launcher.road.start()
        launcher.speedSign.start()
        launcher.roadAlerts.start()
        launcher.traffic.start()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) homePresses.trySend(Unit)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // The system restores its bars after dialogs and other apps, so hide them on every return.
        if (hasFocus) hideSystemBars()
    }

    private fun hideSystemBars() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    /** [app] is null if it is not in the list of installed apps; the saved details are then tried. */
    private fun openApp(app: InstalledApp?, config: AppShortcutConfig) {
        val target = app?.toConfig() ?: config
        start(
            appIntent(target.packageName, target.activityName),
            failure = getString(R.string.app_open_failed, target.label),
        )
    }

    /**
     * Guidance in the launcher's map. Google Maps opens only when the launcher cannot guide: the month's
     * free routes are used up, no route was found, or the Navigation SDK did not start. The address is
     * never logged.
     */
    private fun navigate(destination: Place) {
        lifecycleScope.launch {
            val guidance = launcher.guidance
            if (guidance.state.value is GuidanceState.Routing) return@launch
            when (val problem = guidance.start(this@MainActivity, destination)) {
                null -> {
                    val budget = launcher.navigationSettings.currentBudget()
                    if (budget.low) toast(getString(R.string.navigation_routes_left, budget.left))
                }
                GuidanceProblem.CANCELLED -> Unit
                GuidanceProblem.TERMS -> toast(getString(R.string.navigation_problem_terms))
                GuidanceProblem.NOT_FOUND -> toast(getString(R.string.navigation_problem_not_found))
                GuidanceProblem.UNREACHABLE -> toast(getString(R.string.navigation_problem_unreachable))
                GuidanceProblem.BUDGET, GuidanceProblem.NO_ROUTE, GuidanceProblem.UNAVAILABLE -> {
                    toast(getString(fallbackText(problem)))
                    openDirections(destination)
                }
            }
        }
    }

    /**
     * Hands the running route to the Google Maps app, which finds its own route there, and ends the
     * launcher's, so the two do not both speak. Without Google Maps the route goes on in the launcher.
     */
    private fun continueInMaps() {
        val guidance = launcher.guidance
        val place = guidance.destination ?: return
        val directions = Intent(Intent.ACTION_VIEW, navigationUri(place).toUri())
            .setPackage(GOOGLE_MAPS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            startActivity(directions)
        } catch (_: ActivityNotFoundException) {
            toast(getString(R.string.navigation_maps_missing))
            return
        }
        guidance.stop()
    }

    private fun fallbackText(problem: GuidanceProblem) = when (problem) {
        GuidanceProblem.BUDGET -> R.string.navigation_problem_budget
        GuidanceProblem.NO_ROUTE -> R.string.navigation_problem_no_route
        else -> R.string.navigation_problem_unavailable
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    /** Directions in Google Maps, or else the place in another map app. */
    private fun openDirections(place: Place) {
        val directions = Intent(Intent.ACTION_VIEW, Uri.parse(navigationUri(place)))
            .setPackage(GOOGLE_MAPS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            startActivity(directions)
        } catch (_: ActivityNotFoundException) {
            start(
                Intent(Intent.ACTION_VIEW, Uri.parse(searchUri(place))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                failure = getString(R.string.destination_no_map_app),
            )
        }
    }

    private fun openSettings(action: String) =
        start(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), getString(R.string.settings_unavailable))

    private fun start(intent: Intent, failure: String) {
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, failure, Toast.LENGTH_LONG).show()
        } catch (_: SecurityException) {
            Toast.makeText(this, failure, Toast.LENGTH_LONG).show()
        }
    }
}
