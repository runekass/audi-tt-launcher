package no.kasseth.ttlauncher.feature.apps

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.util.Log
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import java.text.Collator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import no.kasseth.ttlauncher.core.model.AppHub
import no.kasseth.ttlauncher.core.model.AppShortcutConfig

/** [hub] is where the app belongs by its own category, or null. */
data class InstalledApp(
    val packageName: String,
    val activityName: String,
    val label: String,
    val hub: AppHub? = null,
) {
    val key: String get() = "$packageName/$activityName"

    fun toConfig() = AppShortcutConfig(packageName, activityName, label)
}

/** The chosen app, or another entry of the same package in case an update renamed its start screen. */
fun List<InstalledApp>.find(config: AppShortcutConfig): InstalledApp? =
    find { it.packageName == config.packageName && it.activityName == config.activityName }
        ?: find { it.packageName == config.packageName }

/** The apps in a hub: those that belong there, adjusted by the user's [choices] per package. */
fun List<InstalledApp>.inHub(hub: AppHub, choices: Map<AppHub, Map<String, Boolean>>): List<InstalledApp> =
    filter { app -> choices[hub]?.get(app.packageName) ?: (app.hub == hub) }

/** Well-known apps by name, because many apps do not declare a category. */
fun hubOf(packageName: String, category: Int): AppHub? = when {
    packageName in NavigationApps -> AppHub.NAVIGATION
    packageName in VideoApps -> AppHub.VIDEO
    category == ApplicationInfo.CATEGORY_MAPS -> AppHub.NAVIGATION
    category == ApplicationInfo.CATEGORY_VIDEO -> AppHub.VIDEO
    else -> null
}

private fun hubOf(info: ApplicationInfo) = hubOf(info.packageName, info.category)

private val NavigationApps =
    setOf("com.google.android.apps.maps", "com.waze", "com.here.app.maps", "com.sygic.aura")

private val VideoApps = setOf(
    "com.netflix.mediaclient",
    "no.nrk.tv",
    "no.tv2.sumo",
    "com.wbd.stream",
    "com.google.android.youtube",
    "org.videolan.vlc",
)

const val PLAY_STORE = "com.android.vending"

interface AppCatalog {
    /** Apps that can be opened, sorted by name. Updates when apps are installed or removed. */
    val apps: Flow<List<InstalledApp>>

    suspend fun icon(app: InstalledApp): ImageBitmap?
}

class AndroidAppCatalog(private val context: Context) : AppCatalog {
    private val packages = context.packageManager
    private val icons = LruCache<String, ImageBitmap>(ICON_CACHE_SIZE)

    override val apps: Flow<List<InstalledApp>> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                trySend(Unit)
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        send(Unit)
        awaitClose { context.unregisterReceiver(receiver) }
    }.conflate().map {
        icons.evictAll()
        query()
    }.flowOn(Dispatchers.IO)

    private fun query(): List<InstalledApp> {
        val collator = Collator.getInstance()
        return packages.queryIntentActivities(launcherIntent(), 0)
            .map { it.activityInfo }
            .filter { it.packageName != context.packageName }
            .map { InstalledApp(it.packageName, it.name, it.loadLabel(packages).toString(), hubOf(it.applicationInfo)) }
            .distinctBy { it.key }
            .sortedWith { a, b -> collator.compare(a.label, b.label) }
    }

    override suspend fun icon(app: InstalledApp): ImageBitmap? = icons[app.key] ?: withContext(Dispatchers.IO) {
        try {
            packages.getActivityIcon(ComponentName(app.packageName, app.activityName))
                .toBitmap(ICON_SIZE_PX, ICON_SIZE_PX)
                .asImageBitmap()
                .also { icons.put(app.key, it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Uninstalled a moment ago, or a broken icon. The name is still shown.
            Log.w("AppCatalog", "No icon for ${app.packageName}", e)
            null
        }
    }

    private companion object {
        const val ICON_SIZE_PX = 192
        const val ICON_CACHE_SIZE = 64
    }
}

private fun launcherIntent() = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)

/** Opens an app the way a home screen does, continuing where it was left. */
fun appIntent(packageName: String, activityName: String): Intent = launcherIntent()
    .setComponent(ComponentName(packageName, activityName))
    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
