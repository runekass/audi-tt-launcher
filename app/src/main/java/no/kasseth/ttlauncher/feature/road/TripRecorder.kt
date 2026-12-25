package no.kasseth.ttlauncher.feature.road

import android.content.ContentValues
import android.content.Context
import android.location.Location
import android.os.Environment
import android.provider.MediaStore
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import java.io.File
import java.io.IOException
import java.io.Writer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A gap this long starts a new trip. */
const val NewTripAfterMillis = 10L * 60 * 1000

/** The oldest trips are deleted beyond this many. */
const val MaxTrips = 30

/** Trips are written in lines of [TripHeader]'s fields. */
const val TripHeader = "elapsed_ms,time_ms,lat,lon,accuracy_m,bearing,bearing_accuracy,speed_mps,speed_accuracy,provider"

/** Settings > Trips. Off unless turned on. */
class TripSettings(private val store: DataStore<Preferences>) {
    val record: Flow<Boolean> = store.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { it[Record] ?: false }

    suspend fun setRecord(on: Boolean) = store.edit { it[Record] = on }

    private companion object {
        val Record = booleanPreferencesKey("trips_record")
    }
}

data class TripSummary(val count: Int, val bytes: Long)

/**
 * Records the GPS positions of each trip to the app's own storage on the unit, for testing the road
 * matching on real drives. Only when turned on in Settings, never in the system log, never sent anywhere,
 * and copied out only when the driver asks ([copyToDownloads]). One file a trip, the oldest deleted after
 * [MaxTrips].
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TripRecorder(private val context: Context) {
    private val dir = File(context.filesDir, "trips")
    private val io = Dispatchers.IO.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + io)
    private var writer: Writer? = null
    private var lastWrite = 0L
    private var lines = 0

    private val _summary = MutableStateFlow(TripSummary(0, 0))
    val summary: StateFlow<TripSummary> = _summary.asStateFlow()

    init {
        scope.launch { refresh() }
    }

    fun record(location: Location) {
        val line = lineOf(location)
        val time = location.elapsedRealtimeNanos / 1_000_000
        scope.launch {
            try {
                if (writer == null || time - lastWrite > NewTripAfterMillis) start()
                writer?.apply {
                    write(line)
                    write("\n")
                    // Flushed every ten positions, so little is lost when the power is cut.
                    if (++lines % 10 == 0) flush()
                }
                lastWrite = time
            } catch (_: IOException) {
                close()
            }
        }
    }

    /** Ends the trip being written, as when recording is turned off. */
    fun finish() {
        scope.launch {
            close()
            refresh()
        }
    }

    suspend fun deleteAll() = withContext(io) {
        close()
        dir.listFiles()?.forEach { it.delete() }
        refresh()
    }

    /** Copies every trip to Download/TTLauncher, where a file manager can reach it. Returns how many were copied. */
    suspend fun copyToDownloads(): Int = withContext(io) {
        writer?.flush()
        val resolver = context.contentResolver
        var copied = 0
        trips().forEach { file ->
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, file.name)
                put(MediaStore.Downloads.MIME_TYPE, "text/csv")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/TTLauncher")
            }
            val uri = try {
                resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            } catch (_: Exception) {
                null
            } ?: return@forEach
            try {
                resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } } ?: return@forEach
                copied++
            } catch (_: Exception) {
                resolver.delete(uri, null, null)
            }
        }
        copied
    }

    private fun start() {
        close()
        dir.mkdirs()
        val name = "trip-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date()) + ".csv"
        writer = File(dir, name).bufferedWriter().apply {
            write(TripHeader)
            write("\n")
        }
        lines = 0
        trips().dropLast(MaxTrips).forEach { it.delete() }
        refresh()
    }

    private fun close() {
        try {
            writer?.close()
        } catch (_: IOException) {
            // The trip so far is kept as it is.
        }
        writer = null
    }

    private fun trips(): List<File> = dir.listFiles { file -> file.name.endsWith(".csv") }.orEmpty().sortedBy { it.name }

    private fun refresh() {
        val files = trips()
        _summary.value = TripSummary(files.size, files.sumOf { it.length() })
    }
}

private fun lineOf(l: Location): String = listOf(
    l.elapsedRealtimeNanos / 1_000_000,
    l.time,
    l.latitude,
    l.longitude,
    l.accuracy.takeIf { l.hasAccuracy() },
    l.bearing.takeIf { l.hasBearing() },
    l.bearingAccuracyDegrees.takeIf { l.hasBearingAccuracy() },
    l.speed.takeIf { l.hasSpeed() },
    l.speedAccuracyMetersPerSecond.takeIf { l.hasSpeedAccuracy() },
    l.provider,
).joinToString(",") { it?.toString().orEmpty() }
