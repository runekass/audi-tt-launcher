package no.kasseth.ttlauncher.feature.road

import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import no.kasseth.ttlauncher.feature.speed.FreshForMillis
import no.kasseth.ttlauncher.feature.speed.RetryAfterMillis
import no.kasseth.ttlauncher.feature.speed.Tile
import no.kasseth.ttlauncher.feature.speed.UsableForMillis

/** A tile in a city needs four pages (Mastemyr: 3,130 links); more than this is a fault. */
private const val MaxRoadPages = 12

/**
 * The road network by tile, kept in memory and in [dir], with the same rules as the speed limits: fresh
 * for a week, usable for a month without a connection, not tried again for 30 s after a failure. A tile
 * saved in the old format, without the road reference, is usable but not fresh, so it is fetched again.
 * [fetch] returns a page's text or null on any failure.
 */
class RoadNetworkRepository(
    private val dir: File?,
    private val fetch: suspend (String) -> String?,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private class Saved(val fetchedAt: Long, val links: List<RoadLink>, val current: Boolean = true)

    private val memory = mutableMapOf<Tile, Saved>()
    private val failedAt = mutableMapOf<Tile, Long>()
    private val mutex = Mutex()

    /** The links of each tile that can be had, null for a tile that cannot be had yet. */
    suspend fun load(tiles: Set<Tile>): Map<Tile, List<RoadLink>?> = mutex.withLock {
        // Tiles far from the car are dropped from memory; they are still on file.
        memory.keys.retainAll(tiles)
        tiles.associateWith { tile(it)?.links }
    }

    private suspend fun tile(tile: Tile): Saved? {
        val time = now()
        val saved = memory[tile] ?: read(tile)?.also { memory[tile] = it }
        val age = saved?.let { time - it.fetchedAt }
        if (saved != null && saved.current && age != null && age in 0 until FreshForMillis) return saved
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

    private suspend fun download(tile: Tile): List<RoadLink>? {
        val all = mutableListOf<RoadLink>()
        var start: String? = null
        repeat(MaxRoadPages) {
            val page = fetch(roadNetworkUrl(tile, start))?.let(::parseRoadPage) ?: return null
            all += page.links
            start = page.next ?: return all.distinctBy { it.id }
        }
        return null
    }

    private fun file(tile: Tile) = dir?.let { File(it, "${tile.row}_${tile.col}.txt") }

    private fun read(tile: Tile): Saved? = try {
        file(tile)?.takeIf { it.exists() }?.readLines()?.let(::decodeRoadTile)?.let { Saved(it.fetchedAt, it.links, it.current) }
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
            temporary.writeText(encodeRoadTile(saved.fetchedAt, saved.links))
            temporary.renameTo(target)
        } catch (_: Exception) {
            // Only a cache: the tile is fetched again next time.
        }
    }
}
