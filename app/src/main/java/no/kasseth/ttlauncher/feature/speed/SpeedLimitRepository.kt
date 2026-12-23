package no.kasseth.ttlauncher.feature.speed

import android.content.Context
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import no.kasseth.ttlauncher.feature.radio.fetchText

/** A tile is fetched again after a week; until then, and up to a month without a connection, the saved one is used. */
const val FreshForMillis = 7L * 24 * 60 * 60 * 1000
const val UsableForMillis = 30L * 24 * 60 * 60 * 1000

/** After a failed fetch, the same tile is not tried again for this long. */
const val RetryAfterMillis = 30_000L

/** A tile in a city needs one or two pages; more than this is a fault. */
private const val MaxPages = 6

sealed interface Limits {
    data object Loading : Limits

    /** The tile under the car could not be fetched and none is saved. */
    data object Offline : Limits

    data class Ready(val stretches: List<LimitStretch>) : Limits
}

/**
 * Speed limits by tile, kept in memory and in [dir], so they last through tunnels, places without coverage
 * and restarts. [fetch] returns a page's text or null on any failure.
 */
class SpeedLimitRepository(
    private val dir: File?,
    private val fetch: suspend (String) -> String?,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private class Saved(val fetchedAt: Long, val stretches: List<LimitStretch>)

    private val memory = mutableMapOf<Tile, Saved>()
    private val failedAt = mutableMapOf<Tile, Long>()
    private val mutex = Mutex()

    /** The limits of [center] and [around]; neighbours that cannot be had yet are left out. */
    suspend fun load(center: Tile, around: Set<Tile>): Limits = mutex.withLock {
        val tiles = listOf(center) + (around - center)
        val found = tiles.associateWith { tile(it) }
        val centerSaved = found[center] ?: return@withLock Limits.Offline
        val stretches = (listOf(centerSaved) + found.values.filterNotNull())
            .flatMap { it.stretches }
            .distinctBy { it.id }
        Limits.Ready(stretches)
    }

    /** Whether [tile] is in memory and young enough to use. */
    suspend fun has(tile: Tile): Boolean = mutex.withLock {
        val age = memory[tile]?.let { now() - it.fetchedAt }
        age != null && age in 0 until UsableForMillis
    }

    private suspend fun tile(tile: Tile): Saved? {
        val time = now()
        val saved = memory[tile] ?: read(tile)?.also { memory[tile] = it }
        val age = saved?.let { time - it.fetchedAt }
        if (saved != null && age != null && age in 0 until FreshForMillis) return saved
        val usable = saved?.takeIf { age != null && age in 0 until UsableForMillis }
        val lastFailure = failedAt[tile]
        if (lastFailure != null && time - lastFailure in 0 until RetryAfterMillis) return usable
        val fetched = download(tile)
        if (fetched == null) {
            failedAt[tile] = time
            return usable
        }
        failedAt.remove(tile)
        val fresh = Saved(time, fetched)
        memory[tile] = fresh
        write(tile, fresh)
        return fresh
    }

    private suspend fun download(tile: Tile): List<LimitStretch>? {
        val all = mutableListOf<LimitStretch>()
        var start: String? = null
        repeat(MaxPages) {
            val page = fetch(limitsUrl(tile, start))?.let(::parseLimitsPage) ?: return null
            all += page.stretches
            start = page.next ?: return all
        }
        return null
    }

    private fun file(tile: Tile) = dir?.let { File(it, "${tile.row}_${tile.col}.txt") }

    private fun read(tile: Tile): Saved? = try {
        file(tile)?.takeIf { it.exists() }?.readLines()?.let(::decodeTile)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private fun write(tile: Tile, saved: Saved) {
        try {
            val target = file(tile) ?: return
            target.parentFile?.mkdirs()
            val temporary = File(target.parentFile, target.name + ".tmp")
            temporary.writeText(encodeTile(saved.fetchedAt, saved.stretches))
            temporary.renameTo(target)
        } catch (_: Exception) {
            // Only a cache: the tile is fetched again next time.
        }
    }

    private fun decodeTile(lines: List<String>): Saved? {
        val fetchedAt = lines.firstOrNull()?.toLongOrNull() ?: return null
        return Saved(fetchedAt, decodeStretches(lines.drop(1)) ?: return null)
    }

    companion object {
        @Volatile private var instance: SpeedLimitRepository? = null

        fun get(context: Context): SpeedLimitRepository = instance ?: synchronized(this) {
            instance ?: SpeedLimitRepository(
                dir = File(context.applicationContext.cacheDir, "nvdb-speed"),
                fetch = { url -> fetchText(url, timeoutMs = 10_000, headers = mapOf("X-Client" to NvdbClient)) },
            ).also { instance = it }
        }
    }
}

/** First line the fetch time, then one stretch a line: `id;kmh;lat lon,lat lon|lat lon,...`. */
internal fun encodeTile(fetchedAt: Long, stretches: List<LimitStretch>): String = buildString {
    append(fetchedAt).append('\n')
    stretches.forEach { stretch ->
        append(stretch.id).append(';').append(stretch.kmh).append(';')
        append(stretch.lines.joinToString("|") { line -> line.joinToString(",") { "${it.lat} ${it.lon}" } })
        append('\n')
    }
}

/** Null if any line is damaged, so a half-written file is never trusted. */
internal fun decodeStretches(lines: List<String>): List<LimitStretch>? = lines.filter { it.isNotBlank() }.map { row ->
    val fields = row.split(';')
    if (fields.size != 3) return null
    val id = fields[0].toLongOrNull() ?: return null
    val kmh = fields[1].toIntOrNull() ?: return null
    val polylines = fields[2].split('|').map { line ->
        line.split(',').map { point ->
            val (lat, lon) = point.split(' ').takeIf { it.size == 2 } ?: return null
            GeoPoint(lat.toDoubleOrNull() ?: return null, lon.toDoubleOrNull() ?: return null)
        }
    }
    LimitStretch(id, kmh, polylines)
}
