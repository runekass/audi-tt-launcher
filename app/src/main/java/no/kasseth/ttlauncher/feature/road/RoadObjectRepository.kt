package no.kasseth.ttlauncher.feature.road

import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import no.kasseth.ttlauncher.feature.speed.FreshForMillis
import no.kasseth.ttlauncher.feature.speed.RetryAfterMillis
import no.kasseth.ttlauncher.feature.speed.Tile
import no.kasseth.ttlauncher.feature.speed.UsableForMillis

/** A tile in a city has about a hundred bumps and crossings, so a page of 800 is mostly enough. */
private const val MaxObjectPages = 6

/**
 * The road objects by tile, kept in memory and in [dir], with the same rules as the road network: fresh for
 * a week, usable for a month without a connection, not tried again for 30 s after a failure. A tile needs
 * every kind; one that fails leaves the tile to be fetched again. [fetch] returns a page's text or null.
 */
class RoadObjectRepository(
    private val dir: File?,
    private val fetch: suspend (String) -> String?,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private class Saved(val fetchedAt: Long, val objects: List<RoadObject>)

    private val memory = mutableMapOf<Tile, Saved>()
    private val failedAt = mutableMapOf<Tile, Long>()
    private val mutex = Mutex()

    /** The objects of each tile that can be had, null for a tile that cannot be had yet. */
    suspend fun load(tiles: Set<Tile>): Map<Tile, List<RoadObject>?> = mutex.withLock {
        memory.keys.retainAll(tiles)
        tiles.associateWith { tile(it)?.objects }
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

    private suspend fun download(tile: Tile): List<RoadObject>? {
        val distancePosts = downloadDistancePosts(tile) ?: return null
        val all = mutableListOf<RoadObject>()
        for (kind in RoadObjectKind.entries) {
            all += downloadKind(kind, tile, distancePosts) ?: return null
        }
        return all
    }

    /** The sign posts in [tile] with a distance plate (802). A plate and its post's other plates share a point. */
    private suspend fun downloadDistancePosts(tile: Tile): Set<Long>? {
        val found = mutableSetOf<Long>()
        var start: String? = null
        repeat(MaxObjectPages) {
            val page = fetch(distancePlatesUrl(tile, start))?.let(::parseDistancePlatePage) ?: return null
            found += page.posts
            start = page.next ?: return found
        }
        return null
    }

    private suspend fun downloadKind(kind: RoadObjectKind, tile: Tile, distancePosts: Set<Long>): List<RoadObject>? {
        val found = mutableListOf<RoadObject>()
        var start: String? = null
        repeat(MaxObjectPages) {
            val page = fetch(roadObjectsUrl(kind, tile, start))?.let { parseRoadObjectPage(kind, it) } ?: return null
            found += page.objects.map { obj ->
                if (page.posts[obj.id].orEmpty().any { it in distancePosts }) obj.copy(advance = true) else obj
            }
            start = page.next ?: return found.distinct()
        }
        return null
    }

    private fun file(tile: Tile) = dir?.let { File(it, "${tile.row}_${tile.col}.txt") }

    private fun read(tile: Tile): Saved? = try {
        file(tile)?.takeIf { it.exists() }?.readLines()?.let(::decodeObjectTile)?.let { (time, objects) -> Saved(time, objects) }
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
            temporary.writeText(encodeObjectTile(saved.fetchedAt, saved.objects))
            temporary.renameTo(target)
        } catch (_: Exception) {
            // Only a cache: the tile is fetched again next time.
        }
    }
}
