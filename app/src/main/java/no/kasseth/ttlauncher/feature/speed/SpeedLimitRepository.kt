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

    /** Both the ordinary and the variable limits, or nothing: a tile without its variable limits could chime wrongly. */
    private suspend fun download(tile: Tile): List<LimitStretch>? {
        val ordinary = pages({ limitsUrl(tile, it) }, ::parseLimitsPage) ?: return null
        val variable = pages({ variableLimitsUrl(tile, it) }, ::parseVariableLimitsPage) ?: return null
        return ordinary + variable
    }

    private suspend fun pages(url: (String?) -> String, parse: (String) -> LimitsPage?): List<LimitStretch>? {
        val all = mutableListOf<LimitStretch>()
        var start: String? = null
        repeat(MaxPages) {
            val page = fetch(url(start))?.let(parse) ?: return null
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
        val (fetchedAt, stretches) = decodeTileLines(lines) ?: return null
        return Saved(fetchedAt, stretches)
    }

    /**
     * A file from before variable and one-way limits is still used offline, but counts as stale so it is
     * fetched again as soon as there is a connection.
     */
    private fun decodeTileLines(lines: List<String>): Pair<Long, List<LimitStretch>>? {
        val header = lines.firstOrNull() ?: return null
        val old = header.toLongOrNull()
        if (old != null) {
            val stretches = decodeOldStretches(lines.drop(1)) ?: return null
            return minOf(old, now() - FreshForMillis) to stretches
        }
        return decodeTileText(lines)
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

/** The tile file's format. The first files had only the fetch time on the first line. */
private const val TileFormat = "2"

/**
 * First line `2;fetch time`, then one stretch a line:
 * `id;kmh;travel;rule;lat lon,lat lon|lat lon,...`, with travel B, W or A and rule `-` for an ordinary limit.
 */
internal fun encodeTile(fetchedAt: Long, stretches: List<LimitStretch>): String = buildString {
    append(TileFormat).append(';').append(fetchedAt).append('\n')
    stretches.forEach { stretch ->
        append(stretch.id).append(';').append(stretch.kmh).append(';')
        append(stretch.travel.name.first()).append(';')
        append(stretch.rule?.encode() ?: "-").append(';')
        append(encodeLines(stretch.lines))
        append('\n')
    }
}

/** The fetch time and stretches of a tile file, or null if it is damaged or of an unknown format. */
internal fun decodeTileText(lines: List<String>): Pair<Long, List<LimitStretch>>? {
    val (version, fetchedAt) = lines.firstOrNull()?.split(';')?.takeIf { it.size == 2 } ?: return null
    if (version != TileFormat) return null
    return (fetchedAt.toLongOrNull() ?: return null) to (decodeStretches(lines.drop(1)) ?: return null)
}

private fun encodeLines(lines: List<List<GeoPoint>>) =
    lines.joinToString("|") { line -> line.joinToString(",") { "${it.lat} ${it.lon}" } }

private fun decodeLines(text: String): List<List<GeoPoint>>? = text.split('|').map { line ->
    line.split(',').map { point ->
        val (lat, lon) = point.split(' ').takeIf { it.size == 2 } ?: return null
        GeoPoint(lat.toDoubleOrNull() ?: return null, lon.toDoubleOrNull() ?: return null)
    }
}

/** Null if any line is damaged, so a half-written file is never trusted. */
internal fun decodeStretches(lines: List<String>): List<LimitStretch>? = lines.filter { it.isNotBlank() }.map { row ->
    val fields = row.split(';')
    if (fields.size != 5) return null
    val id = fields[0].toLongOrNull() ?: return null
    val kmh = fields[1].toIntOrNull() ?: return null
    val travel = Travel.entries.find { it.name.first().toString() == fields[2] } ?: return null
    val rule = if (fields[3] == "-") null else VariableRule.decode(fields[3]) ?: return null
    LimitStretch(id, kmh, decodeLines(fields[4]) ?: return null, travel, rule)
}

/** The first format, `id;kmh;lines`: limits that hold both ways. */
internal fun decodeOldStretches(lines: List<String>): List<LimitStretch>? = lines.filter { it.isNotBlank() }.map { row ->
    val fields = row.split(';')
    if (fields.size != 3) return null
    val id = fields[0].toLongOrNull() ?: return null
    val kmh = fields[1].toIntOrNull() ?: return null
    LimitStretch(id, kmh, decodeLines(fields[2]) ?: return null)
}
