package no.kasseth.ttlauncher.app

import android.app.Application
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.svg.SvgDecoder
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.core.data.AllMigrations
import no.kasseth.ttlauncher.core.net.NetworkStatus
import no.kasseth.ttlauncher.core.data.DataStoreSettingsRepository
import no.kasseth.ttlauncher.core.data.LauncherDatabase
import no.kasseth.ttlauncher.core.data.PageRepository
import no.kasseth.ttlauncher.core.data.PodcastProgressRepository
import no.kasseth.ttlauncher.core.data.RoomPodcastProgressRepository
import no.kasseth.ttlauncher.core.data.ProfileRepository
import no.kasseth.ttlauncher.core.data.RoomPageRepository
import no.kasseth.ttlauncher.core.data.RoomProfileRepository
import no.kasseth.ttlauncher.core.data.SettingsRepository
import no.kasseth.ttlauncher.core.data.RoomStationRepository
import no.kasseth.ttlauncher.core.data.StationRepository
import no.kasseth.ttlauncher.feature.apps.AndroidAppCatalog
import no.kasseth.ttlauncher.feature.apps.AppCatalog
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import no.kasseth.ttlauncher.feature.maps.applyDirectionsLanguage
import no.kasseth.ttlauncher.feature.alerts.AlertCentre
import no.kasseth.ttlauncher.feature.alerts.AlertSettings
import java.io.IOException
import java.security.MessageDigest
import no.kasseth.ttlauncher.core.net.httpCall
import no.kasseth.ttlauncher.feature.maps.GooglePlaces
import no.kasseth.ttlauncher.feature.maps.Guidance
import no.kasseth.ttlauncher.feature.maps.PlaceSearch
import no.kasseth.ttlauncher.feature.maps.certificateHeader
import no.kasseth.ttlauncher.feature.speed.GeoPoint
import no.kasseth.ttlauncher.feature.maps.GuidanceState
import no.kasseth.ttlauncher.feature.maps.NavigationSettings
import no.kasseth.ttlauncher.feature.profiles.BluetoothPhoneSource
import no.kasseth.ttlauncher.feature.profiles.PhoneSource
import no.kasseth.ttlauncher.feature.radio.RadioBrowser
import no.kasseth.ttlauncher.feature.radio.RadioPlayer
import no.kasseth.ttlauncher.feature.radio.StationCatalog
import no.kasseth.ttlauncher.feature.radio.StationEditor
import no.kasseth.ttlauncher.feature.radio.StreamResolver
import no.kasseth.ttlauncher.feature.road.RoadTracker
import no.kasseth.ttlauncher.feature.road.TripRecorder
import no.kasseth.ttlauncher.feature.road.TripSettings
import no.kasseth.ttlauncher.feature.road.RoadAlertModel
import no.kasseth.ttlauncher.feature.speed.SpeedSignModel
import no.kasseth.ttlauncher.feature.traffic.TrafficModel
import no.kasseth.ttlauncher.feature.profiles.SimulatedPhoneSource
import no.kasseth.ttlauncher.feature.profiles.UnavailablePhoneSource

/** Holds the objects that live as long as the app. */
class LauncherApplication : Application(), SingletonImageLoader.Factory {
    private val scope = MainScope()

    override fun onCreate() {
        super.onCreate()
        // Google's directions follow the launcher's language, which follows Settings > Alerts > Spoken in.
        scope.launch {
            alertSettings.prefs.map { it.language }.distinctUntilChanged().collect {
                applyDirectionsLanguage(this@LauncherApplication, it)
            }
        }
        // Google allows a place's position to be kept for 30 days: older ones go at every start.
        scope.launch {
            try {
                navigationSettings.dropOldPositions()
            } catch (_: IOException) {
                // Tried again at the next start; an old position is never used meanwhile.
            }
        }
    }

    /** Station logos and programme pictures. NRK's logos are SVG. */
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(SvgDecoder.Factory()) }
            .build()

    val database: LauncherDatabase by lazy {
        Room.databaseBuilder(this, LauncherDatabase::class.java, LauncherDatabase.FILE_NAME)
            .addMigrations(*AllMigrations)
            .build()
    }

    /** Damaged settings are replaced by the defaults. */
    val settingsStore: DataStore<Preferences> by lazy {
        PreferenceDataStoreFactory.create(
            corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
            produceFile = { preferencesDataStoreFile("settings") },
        )
    }

    val settingsRepository: SettingsRepository by lazy { DataStoreSettingsRepository(settingsStore) }

    val navigationSettings: NavigationSettings by lazy { NavigationSettings(settingsStore) }

    /** The app's one watch on the network and the mobile signal, listened to only while something uses it. */
    val network: NetworkStatus by lazy { NetworkStatus(this, scope) }

    /** Lives as long as the app, so guidance goes on while other screens are shown. */
    val guidance: Guidance by lazy {
        val debuggable = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        Guidance(this, navigationSettings, simulate = debuggable && isEmulator(), places = { googlePlaces })
    }

    /**
     * Google's place search with the app's key, sent as Google asks for a key restricted to Android apps:
     * with the package name and the SHA-1 of the certificate this app is signed with, read from the app
     * itself. Null without a key. The key is never logged.
     */
    val googlePlaces: GooglePlaces? by lazy {
        val key = runCatching {
            packageManager.getApplicationInfo(packageName, PackageManager.GET_META_DATA)
                .metaData?.getString("com.google.android.geo.API_KEY")
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: return@lazy null
        val certificate = signingCertificateSha1() ?: return@lazy null
        GooglePlaces(key, packageName, certificateHeader(certificate), ::httpCall)
    }

    private fun signingCertificateSha1(): ByteArray? = runCatching {
        val info = packageManager.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        val signing = info.signingInfo ?: return@runCatching null
        // The certificate the app is signed with now (the history would start with the oldest).
        val first = signing.apkContentsSigners?.firstOrNull() ?: return@runCatching null
        MessageDigest.getInstance("SHA-1").digest(first.toByteArray())
    }.getOrNull()

    /** One opening of the place search: Google first, Android's address lookup when Google cannot be used. */
    fun placeSearch(): PlaceSearch = PlaceSearch(
        places = googlePlaces,
        lookup = guidance::search,
        takeCall = { kind -> runCatching { navigationSettings.takePlaceCall(kind) }.getOrDefault(false) },
        position = { road.location.value?.let { GeoPoint(it.latitude, it.longitude) } },
        recent = { runCatching { navigationSettings.recentNow() }.getOrDefault(emptyList()) },
    )

    /** Every alert and its sound, for as long as the app runs. */
    val alerts: AlertCentre by lazy {
        val googleSpeaks = combine(guidance.state, navigationSettings.voice) { route, voice ->
            route is GuidanceState.Guiding && voice
        }
        AlertCentre(this, alertSettings, googleSpeaks)
    }

    val alertSettings: AlertSettings by lazy { AlertSettings(settingsStore) }

    val tripSettings: TripSettings by lazy { TripSettings(settingsStore) }

    /** Recorded trips, kept on the unit only, when turned on in Settings. */
    val trips: TripRecorder by lazy { TripRecorder(this) }

    /** The car's position and road for the whole app; kept going behind other apps by RoadService. */
    val road: RoadTracker by lazy { RoadTracker(this, trips, tripSettings) }

    /** The speed limit and over-limit warning, also while another app is in front. */
    val speedSign: SpeedSignModel by lazy {
        SpeedSignModel(this, road, settingsRepository, alerts, network, temporaryLimit = { traffic.temporaryLimit.value })
    }

    /** Statens vegvesen's road messages on the road ahead, through the alert centre, and temporary limits for the sign. */
    val traffic: TrafficModel by lazy { TrafficModel(this, road, alerts, guidance) }

    /** Speed cameras, bumps, crossings, toll stations and wildlife from NVDB, through the alert centre. */
    val roadAlerts: RoadAlertModel by lazy { RoadAlertModel(road, speedSign, alerts) }

    val profileRepository: ProfileRepository by lazy {
        RoomProfileRepository(
            database.profileDao(),
            firstName = { getString(R.string.profile_first) },
            guestName = { getString(R.string.profile_guest) },
        )
    }

    /**
     * Real paired phones on real hardware, in debug builds too, since that is what goes on the XTRONS.
     * Simulated phones only in a debug build on the emulator, and never in a release build.
     */
    val phoneSource: PhoneSource by lazy {
        val debuggable = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        when {
            debuggable && isEmulator() -> SimulatedPhoneSource(settingsStore)
            packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH) -> BluetoothPhoneSource(this)
            else -> UnavailablePhoneSource
        }
    }

    private fun isEmulator(): Boolean =
        Build.HARDWARE in setOf("ranchu", "goldfish") || Build.FINGERPRINT.startsWith("generic")

    val appCatalog: AppCatalog by lazy { AndroidAppCatalog(this) }

    /** Lives as long as the app, so the radio keeps playing while screens come and go. */
    val radioPlayer: RadioPlayer by lazy { RadioPlayer(this) }

    /** The app's own stations, those added from the directory, and which are hidden; the same for every profile. */
    val stations: StationRepository by lazy { RoomStationRepository(database.stationDao(), StationCatalog.stations, scope) }

    /** A generic client name for the station directory and stream addresses: nothing about Rune. */
    val clientName: String by lazy {
        val version = runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull() ?: "0"
        "TTLauncher/$version"
    }

    val radioBrowser: RadioBrowser by lazy { RadioBrowser(clientName) }

    val streamResolver: StreamResolver by lazy { StreamResolver(clientName) }

    /** Hides, puts back, adds and deletes stations; in the app's scope, so a change is saved even if the screen closes. */
    val stationEditor: StationEditor by lazy { StationEditor(stations, radioBrowser, scope) }

    val podcastProgress: PodcastProgressRepository by lazy { RoomPodcastProgressRepository(database.podcastDao()) }

    val pageRepository: PageRepository by lazy {
        RoomPageRepository(database.pageDao(), firstPageName = { getString(R.string.page_home) })
    }
}
