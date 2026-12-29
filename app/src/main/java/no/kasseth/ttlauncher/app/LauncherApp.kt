package no.kasseth.ttlauncher.app

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.core.model.AppHub
import no.kasseth.ttlauncher.core.model.AppShortcutConfig
import no.kasseth.ttlauncher.core.model.DefaultHomeLayout
import no.kasseth.ttlauncher.core.model.Page
import no.kasseth.ttlauncher.core.model.ThemeId
import java.io.IOException
import no.kasseth.ttlauncher.feature.alerts.AlertPrefs
import no.kasseth.ttlauncher.feature.alerts.AlertTestScreen
import no.kasseth.ttlauncher.feature.alerts.AlertsScreen
import no.kasseth.ttlauncher.feature.road.TripsScreen
import no.kasseth.ttlauncher.feature.apps.AppsScreen
import no.kasseth.ttlauncher.feature.apps.InstalledApp
import no.kasseth.ttlauncher.feature.apps.find
import no.kasseth.ttlauncher.feature.editor.EditorScreen
import no.kasseth.ttlauncher.feature.home.ConfirmPanel
import no.kasseth.ttlauncher.feature.home.DockActions
import no.kasseth.ttlauncher.feature.home.DockItem
import no.kasseth.ttlauncher.feature.home.HomeScreen
import no.kasseth.ttlauncher.feature.home.HomeUiState
import no.kasseth.ttlauncher.feature.home.HomeViewModel
import no.kasseth.ttlauncher.feature.home.MapButtonAction
import no.kasseth.ttlauncher.feature.home.MapPageIndex
import no.kasseth.ttlauncher.feature.home.mapButtonAction
import no.kasseth.ttlauncher.feature.home.pagerPageCount
import no.kasseth.ttlauncher.feature.home.savedPageAt
import no.kasseth.ttlauncher.feature.home.ManagePagesScreen
import no.kasseth.ttlauncher.feature.home.SettingsScreen
import no.kasseth.ttlauncher.feature.profiles.ManageProfilesScreen
import no.kasseth.ttlauncher.feature.profiles.ProfileChooser
import no.kasseth.ttlauncher.feature.profiles.ProfileOffer
import no.kasseth.ttlauncher.feature.profiles.ProfilePage
import no.kasseth.ttlauncher.feature.profiles.ProfileViewModel
import no.kasseth.ttlauncher.feature.profiles.SimulatedPhones
import no.kasseth.ttlauncher.feature.profiles.ThemePicker
import no.kasseth.ttlauncher.feature.profiles.StartupPhase
import no.kasseth.ttlauncher.feature.profiles.StartupScreen
import no.kasseth.ttlauncher.feature.podcast.PodcastHandle
import no.kasseth.ttlauncher.feature.podcast.PodcastViewModel
import no.kasseth.ttlauncher.feature.radio.LocalRadio
import no.kasseth.ttlauncher.feature.radio.RadioHandle
import no.kasseth.ttlauncher.feature.radio.ExoTrialPlayer
import no.kasseth.ttlauncher.feature.radio.RadioScreen
import no.kasseth.ttlauncher.feature.radio.StationEditing
import no.kasseth.ttlauncher.feature.radio.StationTester
import no.kasseth.ttlauncher.feature.speed.SpeedWarningScreen
import no.kasseth.ttlauncher.feature.maps.GuidanceState
import no.kasseth.ttlauncher.feature.maps.LocalMapControls
import no.kasseth.ttlauncher.feature.maps.MapButtonsState
import no.kasseth.ttlauncher.feature.maps.MapControls
import no.kasseth.ttlauncher.feature.maps.NavigationScreen
import no.kasseth.ttlauncher.feature.maps.Place
import no.kasseth.ttlauncher.feature.maps.PlaceNameScreen
import no.kasseth.ttlauncher.feature.maps.PlaceSearchScreen
import no.kasseth.ttlauncher.feature.radio.RadioViewModel
import no.kasseth.ttlauncher.feature.keyboard.WithLauncherKeyboard
import no.kasseth.ttlauncher.feature.widgets.rememberCurrentTime
import no.kasseth.ttlauncher.ui.theme.LauncherTheme
import no.kasseth.ttlauncher.ui.theme.LocalBlurredGlass
import no.kasseth.ttlauncher.ui.theme.screenBackground

private enum class Destination {
    HOME, CONFIRM_EDIT, CONFIRM_PAGES, PAGES, PROFILE, PROFILES, CONFIRM_PROFILES, MANAGE_PROFILES, STARTUP, APPS,
    SETTINGS, SPEED_WARNING, NAVIGATION, CONFIRM_NAVIGATION_TERMS, CONFIRM_SEARCH, SEARCH, RADIO,
    CONFIRM_RENAME_PLACE, RENAME_PLACE,
    ALERTS, CONFIRM_ALERT_TEST, ALERT_TEST, TRIPS, THEME,
}

/** [homePresses] emits each time the device's Home button is pressed. */
@Composable
fun LauncherApp(
    viewModel: HomeViewModel,
    profileViewModel: ProfileViewModel,
    radioViewModel: RadioViewModel,
    podcastViewModel: PodcastViewModel,
    homePresses: Flow<Unit>,
    onOpenApp: (InstalledApp?, AppShortcutConfig) -> Unit,
    onNavigate: (Place) -> Unit,
    onContinueInMaps: () -> Unit,
    onOpenSettings: () -> Unit,
    onChooseHomeApp: () -> Unit,
) {
    val context = LocalContext.current
    val launcher = context.applicationContext as LauncherApplication
    val guidance = launcher.guidance
    val route by guidance.state.collectAsStateWithLifecycle()
    val routeName = when (val current = route) {
        GuidanceState.Idle -> null
        is GuidanceState.Routing -> current.name
        is GuidanceState.Guiding -> current.name
    }
    var termsAccepted by remember { mutableStateOf(guidance.termsAccepted()) }
    LaunchedEffect(viewModel, profileViewModel, radioViewModel) {
        merge(viewModel.saveFailures, profileViewModel.saveFailures, radioViewModel.saveFailures).collect {
            Toast.makeText(context, R.string.pages_save_failed, Toast.LENGTH_LONG).show()
        }
    }
    LaunchedEffect(podcastViewModel) {
        podcastViewModel.failures.collect {
            Toast.makeText(context, R.string.podcast_play_failed, Toast.LENGTH_LONG).show()
        }
    }

    val session by profileViewModel.session.collectAsStateWithLifecycle()
    val profiles = profileViewModel.profiles.collectAsStateWithLifecycle().value.orEmpty()
    val activeProfile = profiles.find { it.id == session.activeId }

    val theme = activeProfile?.theme ?: ThemeId.NEUTRAL
    val globalSettings by profileViewModel.settings.collectAsStateWithLifecycle()
    val accents = globalSettings.accents
    LauncherTheme(theme, accents[theme]) {
        WithLauncherKeyboard(globalSettings.ownKeyboard) {
        CompositionLocalProvider(LocalBlurredGlass provides globalSettings.blurredGlass) {
        Surface(
            modifier = Modifier.fillMaxSize().screenBackground(),
            color = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
        ) {
            val connected by profileViewModel.connectedProfiles.collectAsStateWithLifecycle()
            val simulatedDelays = profileViewModel.simulatedDelays?.collectAsStateWithLifecycle()?.value
            val simulated = simulatedDelays != null

            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val loadFailed = state == HomeUiState.LoadFailed
            val pages = when (val current = state) {
                HomeUiState.Loading -> null
                HomeUiState.LoadFailed -> listOf(Page("fallback", stringResource(R.string.page_home), DefaultHomeLayout))
                is HomeUiState.Ready -> current.pages.takeIf { current.profileId == session.activeId }
            }

            val editor by viewModel.editor.collectAsStateWithLifecycle()
            var destination by rememberSaveable { mutableStateOf(Destination.HOME) }
            // The tab the Apps screen opens on: the dock's Navigation opens it on navigation apps.
            var appsHub by rememberSaveable { mutableStateOf<AppHub?>(null) }
            // The recent place being renamed; Back from its editor leads to the Navigation screen.
            var renamingPlace by remember { mutableStateOf<Place?>(null) }
            // The map on the whole screen above the dock, from the map's own button.
            var mapFullscreen by rememberSaveable { mutableStateOf(false) }
            // The map's round buttons, hidden until the map is tapped.
            val mapButtons = remember { MapButtonsState() }
            // Each profile starts on the map page; its saved pages follow.
            val pagerState = key(session.activeId) { rememberPagerState { pagerPageCount(pages.orEmpty().size) } }
            val scope = rememberCoroutineScope()
            // Home always leads to the map page.
            val goHome = {
                destination = Destination.HOME
                mapFullscreen = false
                scope.launch { pagerState.scrollToPage(MapPageIndex) }
                Unit
            }

            LaunchedEffect(homePresses, pagerState) {
                homePresses.collect {
                    goHome()
                    mapFullscreen = false
                    viewModel.discardEditing()
                    pagerState.scrollToPage(0)
                }
            }

            val busy = destination != Destination.HOME || editor != null
            LaunchedEffect(busy) {
                // The profile must not change while the user is changing something.
                if (busy) profileViewModel.stopWaiting()
            }

            val apps by viewModel.apps.collectAsStateWithLifecycle()
            val now = rememberCurrentTime()
            val editing = editor
            val radioState by radioViewModel.uiState.collectAsStateWithLifecycle()
            // The Test play of a station found in the directory, apart from the radio's own player.
            val stationEditing = remember(launcher) {
                StationEditing(
                    launcher.stationEditor,
                    StationTester(
                        launcher.radioPlayer,
                        launcher.streamResolver::resolve,
                        { ExoTrialPlayer(launcher, launcher.streamResolver) },
                        scope,
                    ),
                )
            }
            val radio = RadioHandle(
                state = radioState,
                onPlayOrStop = radioViewModel::playOrStop,
                onNext = radioViewModel::next,
                onPrevious = radioViewModel::previous,
                onOpen = { destination = Destination.RADIO },
                onToggleFavoritesOnly = radioViewModel::toggleFavoritesOnly,
            )

            // The same dock on the home screen and the radio screen.
            val dock = DockActions(
                onApps = {
                    appsHub = null
                    destination = Destination.APPS
                },
                // Map: the map page, and on it the Navigation screen, where a running route is ended.
                onNavigation = {
                    when (mapButtonAction(destination == Destination.HOME, pagerState.currentPage, mapFullscreen)) {
                        MapButtonAction.OPEN_NAVIGATION -> destination = Destination.NAVIGATION
                        MapButtonAction.SHOW_MAP_PAGE -> goHome()
                    }
                },
                onMedia = { destination = Destination.RADIO },
                // Calls come with Bluetooth, in Milestone 5; the button stays dimmed until the pairing is fixed.
                onPhone = null,
                onSettings = { destination = Destination.SETTINGS },
            )

            when {
                session.phase == StartupPhase.LOADING -> Unit
                session.phase == StartupPhase.CHOOSING -> ProfileChooser(
                    profiles = profiles,
                    activeId = null,
                    connected = connected,
                    simulated = simulated,
                    onChoose = profileViewModel::choose,
                )
                editing != null -> EditorScreen(
                    editor = editing,
                    apps = apps,
                    now = now,
                    onSelect = { viewModel.edit { select(it) } },
                    onPlace = { id, rect -> viewModel.edit { place(id, rect) } },
                    onAdd = viewModel::addWidget,
                    onConfigure = { id, config -> viewModel.edit { configure(id, config) } },
                    onTemplate = viewModel::applyTemplate,
                    onRemove = { viewModel.edit { remove(it) } },
                    onUndo = { viewModel.edit { undo() } },
                    onSave = viewModel::saveEditing,
                    onClose = viewModel::discardEditing,
                )
                destination == Destination.PROFILE && activeProfile != null -> ProfilePage(
                    profile = activeProfile,
                    onHome = goHome,
                    onSwitch = { destination = Destination.PROFILES },
                    onManage = { destination = Destination.CONFIRM_PROFILES }.takeUnless { loadFailed },
                )
                destination == Destination.PROFILES -> {
                    BackHandler(onBack = goHome)
                    ProfileChooser(
                        profiles = profiles,
                        activeId = session.activeId,
                        connected = connected,
                        simulated = simulated,
                        onChoose = {
                            profileViewModel.choose(it)
                            goHome()
                        },
                        onManage = { destination = Destination.CONFIRM_PROFILES },
                        onCancel = goHome,
                    )
                }
                destination == Destination.MANAGE_PROFILES -> ManageProfilesScreen(
                    profiles = profiles,
                    knownPhones = profileViewModel.knownPhones.collectAsStateWithLifecycle().value,
                    canLinkPhones = profileViewModel.canLinkPhones,
                    onRefreshPhones = profileViewModel::refreshPhones,
                    simulated = simulated,
                    onAdd = profileViewModel::add,
                    onCopy = profileViewModel::copy,
                    onRename = profileViewModel::rename,
                    onDelete = profileViewModel::delete,
                    onSetPhoneUse = profileViewModel::setPhoneUse,
                    onSetTheme = profileViewModel::setTheme,
                    accents = accents,
                    onSetAccent = profileViewModel::setAccent,
                    onStartup = { destination = Destination.STARTUP },
                    onDone = { destination = Destination.PROFILES },
                )
                destination == Destination.STARTUP -> StartupScreen(
                    settings = profileViewModel.settings.collectAsStateWithLifecycle().value,
                    automaticAvailable = profileViewModel.automaticAvailable,
                    simulated = simulatedDelays?.let {
                        SimulatedPhones(profileViewModel.simulatedPhones, it, profileViewModel::setSimulatedDelay)
                    },
                    onMode = profileViewModel::setStartupMode,
                    onTimeout = profileViewModel::setDiscoveryTimeout,
                    onRunStartup = {
                        goHome()
                        profileViewModel.startUp()
                    },
                    onDone = { destination = Destination.MANAGE_PROFILES },
                )
                destination == Destination.APPS -> AppsScreen(
                    apps = apps,
                    hubChoices = activeProfile?.hubChoices.orEmpty(),
                    onOpen = { onOpenApp(it, it.toConfig()) },
                    onSetInHub = activeProfile?.let { profile ->
                        { hub, app, shown -> profileViewModel.setInHub(profile.id, hub, app, shown) }
                    },
                    onClose = goHome,
                    initialHub = appsHub,
                )
                destination == Destination.SETTINGS -> SettingsScreen(
                    onAndroidSettings = onOpenSettings,
                    onChooseHomeApp = onChooseHomeApp,
                    // The map page is fixed: Edit this page is for the saved pages.
                    onEdit = { destination = Destination.CONFIRM_EDIT }
                        .takeUnless { loadFailed || pages == null || savedPageAt(pagerState.currentPage) == null },
                    onPages = { destination = Destination.CONFIRM_PAGES }.takeUnless { loadFailed || pages == null },
                    onProfiles = { destination = Destination.PROFILES }.takeUnless { loadFailed },
                    onSpeedWarning = { destination = Destination.SPEED_WARNING },
                    onAlerts = { destination = Destination.ALERTS },
                    onTrips = { destination = Destination.TRIPS },
                    onTheme = { destination = Destination.THEME }.takeUnless { loadFailed || activeProfile == null },
                    ownKeyboard = globalSettings.ownKeyboard,
                    onOwnKeyboard = profileViewModel::setOwnKeyboard,
                    blurredGlass = globalSettings.blurredGlass,
                    onBlurredGlass = profileViewModel::setBlurredGlass,
                    onClose = goHome,
                )
                destination == Destination.THEME && activeProfile != null -> {
                    val back = { destination = Destination.SETTINGS }
                    BackHandler(onBack = back)
                    Column(
                        modifier = Modifier.safeDrawingPadding().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ThemePicker(
                            profileName = activeProfile.name,
                            current = activeProfile.theme,
                            accents = accents,
                            onPick = { profileViewModel.setTheme(activeProfile.id, it) },
                            onPickAccent = profileViewModel::setAccent,
                            onDone = back,
                        )
                    }
                }
                destination == Destination.NAVIGATION -> {
                    val navigation = launcher.navigationSettings
                    val recent by navigation.recent.collectAsStateWithLifecycle(emptyList())
                    val budget by navigation.budget.collectAsStateWithLifecycle(null)
                    val voice by navigation.voice.collectAsStateWithLifecycle(true)
                    val go = { place: Place ->
                        onNavigate(place)
                        goHome()
                    }
                    NavigationScreen(
                        route = routeName,
                        recent = recent,
                        budget = budget,
                        termsAccepted = termsAccepted,
                        voice = voice,
                        onVoice = { on -> scope.launch { guidance.setVoice(on) } },
                        onGo = go,
                        onRename = { place ->
                            renamingPlace = place
                            destination = Destination.CONFIRM_RENAME_PLACE
                        },
                        onEnd = guidance::stop,
                        onSearch = {
                            destination =
                                if (termsAccepted) Destination.CONFIRM_SEARCH else Destination.CONFIRM_NAVIGATION_TERMS
                        },
                        onTerms = { destination = Destination.CONFIRM_NAVIGATION_TERMS },
                        onApps = {
                            appsHub = AppHub.NAVIGATION
                            destination = Destination.APPS
                        },
                        onHome = goHome,
                    )
                }
                destination == Destination.CONFIRM_NAVIGATION_TERMS -> {
                    val activity = LocalActivity.current
                    val title = stringResource(R.string.navigation_terms_title)
                    ConfirmParked(
                        question = stringResource(R.string.parked_question_navigation),
                        onConfirm = {
                            destination = Destination.NAVIGATION
                            if (activity != null) {
                                guidance.showTerms(activity, title) { accepted ->
                                    termsAccepted = guidance.termsAccepted()
                                    if (!accepted) {
                                        Toast.makeText(context, R.string.navigation_terms_declined, Toast.LENGTH_LONG).show()
                                    }
                                }
                            }
                        },
                        onCancel = { destination = Destination.NAVIGATION },
                    )
                }
                destination == Destination.CONFIRM_SEARCH -> ConfirmParked(
                    question = stringResource(R.string.parked_question_navigation),
                    onConfirm = { destination = Destination.SEARCH },
                    onCancel = { destination = Destination.NAVIGATION },
                )
                destination == Destination.CONFIRM_RENAME_PLACE -> ConfirmParked(
                    question = stringResource(R.string.parked_question_rename_place),
                    onConfirm = { destination = Destination.RENAME_PLACE },
                    onCancel = { destination = Destination.NAVIGATION },
                )
                destination == Destination.RENAME_PLACE -> {
                    val place = renamingPlace
                    val done = {
                        renamingPlace = null
                        destination = Destination.NAVIGATION
                    }
                    if (place == null) {
                        LaunchedEffect(Unit) { done() }
                    } else {
                        Column {
                            PlaceNameScreen(
                                name = place.name,
                                onHome = goHome,
                                onSave = { name ->
                                    scope.launch {
                                        try {
                                            launcher.navigationSettings.rename(place, name)
                                        } catch (_: IOException) {
                                            Toast.makeText(context, R.string.pages_save_failed, Toast.LENGTH_LONG).show()
                                        }
                                    }
                                    done()
                                },
                                onCancel = done,
                            )
                        }
                    }
                }
                destination == Destination.SEARCH -> PlaceSearchScreen(
                    search = remember { launcher.placeSearch() },
                    onGo = { place ->
                        onNavigate(place)
                        goHome()
                    },
                    onBack = { destination = Destination.NAVIGATION },
                    onHome = goHome,
                )
                destination == Destination.SPEED_WARNING -> {
                    val settings by profileViewModel.settings.collectAsStateWithLifecycle()
                    SpeedWarningScreen(
                        settings = settings,
                        onSound = profileViewModel::setSpeedWarningSound,
                        onDelay = profileViewModel::setSpeedWarningDelay,
                        onMode = profileViewModel::setSpeedMarginMode,
                        onKmh = profileViewModel::setSpeedMarginKmh,
                        onPercent = profileViewModel::setSpeedMarginPercent,
                        onSignMargin = profileViewModel::setSpeedWarningMargin,
                        onHome = goHome,
                        onBack = { destination = Destination.SETTINGS },
                    )
                }
                destination == Destination.ALERTS -> {
                    val alerts = launcher.alerts
                    val prefs by alerts.settings.prefs.collectAsStateWithLifecycle(AlertPrefs())
                    val muted by alerts.muted.collectAsStateWithLifecycle()
                    val voice by alerts.voice.collectAsStateWithLifecycle()
                    val roadMessages by launcher.traffic.status.collectAsStateWithLifecycle()
                    val save = { block: suspend () -> Unit ->
                        scope.launch {
                            try {
                                block()
                            } catch (_: IOException) {
                                // The row stays as it was and can be tapped again.
                            }
                        }
                        Unit
                    }
                    AlertsScreen(
                        prefs = prefs,
                        muted = muted,
                        voice = voice,
                        roadMessages = roadMessages,
                        onEnabled = { on -> save { alerts.settings.setEnabled(on) } },
                        onMuted = { on -> if (on) alerts.mute() else alerts.unmute() },
                        onMuteMode = { mode -> save { alerts.settings.setMuteMode(mode) } },
                        onLanguage = { language -> save { alerts.settings.setLanguage(language) } },
                        onLevel = { type, level -> save { alerts.settings.setLevel(type, level) } },
                        onTest = { destination = Destination.CONFIRM_ALERT_TEST },
                        onHome = goHome,
                        onBack = { destination = Destination.SETTINGS },
                    )
                }
                destination == Destination.TRIPS -> {
                    val record by launcher.tripSettings.record.collectAsStateWithLifecycle(false)
                    val summary by launcher.trips.summary.collectAsStateWithLifecycle()
                    var message by remember { mutableStateOf<String?>(null) }
                    val resources = androidx.compose.ui.platform.LocalResources.current
                    val copyFailed = stringResource(R.string.trips_copy_failed)
                    val deleted = stringResource(R.string.trips_deleted)
                    TripsScreen(
                        record = record,
                        summary = summary,
                        message = message,
                        onRecord = { on ->
                            scope.launch {
                                try {
                                    launcher.tripSettings.setRecord(on)
                                } catch (_: IOException) {
                                    // The row stays as it was and can be tapped again.
                                }
                            }
                        },
                        onCopy = {
                            scope.launch {
                                val count = launcher.trips.copyToDownloads()
                                message = if (count > 0) {
                                    resources.getString(
                                        R.string.trips_copied,
                                        resources.getQuantityString(R.plurals.trips_count, count, count),
                                    )
                                } else {
                                    copyFailed
                                }
                            }
                        },
                        onDelete = {
                            scope.launch {
                                launcher.trips.deleteAll()
                                message = deleted
                            }
                        },
                        onHome = goHome,
                        onBack = { destination = Destination.SETTINGS },
                    )
                }
                destination == Destination.CONFIRM_ALERT_TEST -> ConfirmParked(
                    question = stringResource(R.string.parked_question_alerts),
                    onConfirm = { destination = Destination.ALERT_TEST },
                    onCancel = { destination = Destination.ALERTS },
                )
                destination == Destination.ALERT_TEST -> AlertTestScreen(
                    onSend = launcher.alerts::sendTest,
                    onHome = goHome,
                    onBack = { destination = Destination.ALERTS },
                )
                destination == Destination.RADIO -> RadioScreen(
                    radio = radio,
                    podcast = PodcastHandle(
                        state = podcastViewModel.uiState.collectAsStateWithLifecycle().value,
                        onChoose = podcastViewModel::choose,
                        onPlay = podcastViewModel::play,
                        onPlayOrPause = podcastViewModel::playOrPause,
                        onSkipBack = podcastViewModel::skipBack,
                        onSkipForward = podcastViewModel::skipForward,
                        onRetry = podcastViewModel::retry,
                        onSetFollowed = podcastViewModel::setFollowed,
                        onSearch = podcastViewModel::search,
                        onClearSearch = podcastViewModel::clearSearch,
                        onLoadOlder = podcastViewModel::loadOlder,
                onLoadSeasons = podcastViewModel::loadSeasons,
                onChooseSeason = podcastViewModel::chooseSeason,
                onSearchShow = podcastViewModel::searchShow,
                onClearShowSearch = podcastViewModel::clearShowSearch,
                onLoadCategories = podcastViewModel::loadCategories,
                onOpenCategory = podcastViewModel::openCategory,
                onCloseCategory = podcastViewModel::closeCategory,
                    ),
                    onPlay = radioViewModel::play,
                    onPlayOrStopStation = radioViewModel::playOrStopStation,
                    onSetFavorite = radioViewModel::setFavorite,
                    onMoveFavorite = radioViewModel::moveFavorite,
                    // The media screen has its own menu; Home (the corner and Back) leads out, and a running
                    // route is reached and ended from Home's dock.
                    onClose = goHome,
                    stationEditing = stationEditing,
                )
                pages == null -> Unit
                // Also for the profile page while no profile is loaded.
                loadFailed || destination == Destination.HOME || destination == Destination.PROFILE -> {
                    val offer by profileViewModel.offer.collectAsStateWithLifecycle()
                    val mapControls = MapControls(
        fullscreen = mapFullscreen,
        onToggleFullscreen = { mapFullscreen = !mapFullscreen },
        onContinueInMaps = {
            mapFullscreen = false
            onContinueInMaps()
        },
        buttons = mapButtons,
    )
                    CompositionLocalProvider(LocalRadio provides radio, LocalMapControls provides mapControls) {
                    HomeScreen(
                        profileName = activeProfile?.name.orEmpty(),
                        pages = pages,
                        pagerState = pagerState,
                        apps = apps,
                        now = now,
                        onOpenApp = { onOpenApp(apps?.find(it), it) },
                        onNavigate = { onNavigate(Place.of(it)) },
                        onHome = { scope.launch { pagerState.animateScrollToPage(MapPageIndex) } },
                        onProfile = { destination = Destination.PROFILE }.takeUnless { loadFailed || activeProfile == null },
                        dock = dock,
                        mapFullscreen = mapFullscreen && !loadFailed,
                        onExitMapFullscreen = { mapFullscreen = false },
                        onEdit = { destination = Destination.CONFIRM_EDIT }.takeUnless { loadFailed },
                        noticeIsError = loadFailed,
                        notice = when {
                            loadFailed -> stringResource(R.string.pages_load_failed)
                            session.phase != StartupPhase.WAITING -> null
                            simulated -> stringResource(R.string.startup_waiting_simulated)
                            else -> stringResource(R.string.startup_waiting)
                        },
                        banner = if (offer.isEmpty()) {
                            null
                        } else {
                            {
                                ProfileOffer(
                                    offered = offer,
                                    simulated = simulated,
                                    onSwitch = profileViewModel::choose,
                                    onChoose = { destination = Destination.PROFILES },
                                    onDismiss = profileViewModel::dismissOffer,
                                )
                            }
                        },
                    )
                    }
                }
                destination == Destination.PAGES -> ManagePagesScreen(
                    pages = pages,
                    onAdd = viewModel::addPage,
                    onRename = viewModel::renamePage,
                    onMove = viewModel::movePage,
                    onDelete = viewModel::deletePage,
                    onDone = goHome,
                )
                else -> ConfirmParked(
                    onConfirm = {
                        when (destination) {
                            Destination.CONFIRM_PAGES -> destination = Destination.PAGES
                            Destination.CONFIRM_PROFILES -> destination = Destination.MANAGE_PROFILES
                            else -> {
                                // The page shown, not the map page; Home would lead away from it.
                                destination = Destination.HOME
                                savedPageAt(pagerState.currentPage)?.let(pages::getOrNull)?.let(viewModel::startEditing)
                            }
                        }
                    },
                    // Back to the page the long press was on.
                    onCancel = { destination = Destination.HOME },
                )
            }
        }
        }
        }
    }
}

/** Stands in for a real parked signal, which the car has not been shown to provide. */
@Composable
private fun ConfirmParked(
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    question: String = stringResource(R.string.parked_question),
) {
    BackHandler(onBack = onCancel)
    ConfirmPanel(
        question = question,
        confirmLabel = stringResource(R.string.parked_confirm),
        onConfirm = onConfirm,
        onCancel = onCancel,
        modifier = Modifier.safeDrawingPadding().padding(16.dp),
    )
}
