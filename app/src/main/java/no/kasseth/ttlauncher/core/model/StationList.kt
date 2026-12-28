package no.kasseth.ttlauncher.core.model

import java.net.URI
import java.util.Locale

/**
 * The car's stations: [visible] are on the wall, in the search, in the favourites and in Next and Previous;
 * [all] are every station the app knows, also hidden ones, which may still be playing. Built-in stations
 * come first, in the app's order, then the added ones in the order they were added.
 */
data class StationLists(val visible: List<RadioStation>, val all: List<RadioStation>) {
    /** The built-in stations Rune has hidden, which can be put back. */
    val hidden: List<RadioStation> get() = all.filter { station -> visible.none { it.id == station.id } && !station.added }
}

/** The lists from the app's [builtIn] stations, the [added] ones and the ids of the hidden built-in ones. */
fun stationLists(builtIn: List<RadioStation>, added: List<RadioStation>, hiddenIds: Set<String>): StationLists {
    val all = builtIn + added.filter { station -> builtIn.none { it.id == station.id } }
    return StationLists(visible = all.filterNot { it.id in hiddenIds && !it.added }, all = all)
}

/**
 * What the wall shows: the visible stations, and [inPlayer], the station loaded in the player, when it was
 * hidden or deleted while it played: it stays, in its own place or else last, until another is chosen.
 */
fun wallStations(lists: StationLists, inPlayer: RadioStation?): List<RadioStation> = when {
    inPlayer == null || lists.visible.any { it.id == inPlayer.id } -> lists.visible
    lists.all.any { it.id == inPlayer.id } ->
        lists.all.filter { station -> station.id == inPlayer.id || lists.visible.any { it.id == station.id } }
    else -> lists.visible + inPlayer
}

/** The last visible station cannot be removed, so the radio always has one. */
fun canRemove(lists: StationLists, id: String): Boolean = lists.visible.size > 1 || lists.visible.none { it.id == id }

/**
 * A stream address reduced to what tells two stations apart: the host and path, without scheme, port,
 * query, a trailing slash or letter case. "https://Lyd.nrk.no/p3/" and "http://lyd.nrk.no/p3?x=1" are the same.
 */
fun streamKey(url: String): String? {
    val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return null
    val host = uri.host?.lowercase(Locale.ROOT)?.removePrefix("www.") ?: return null
    val path = uri.path.orEmpty().trimEnd('/').lowercase(Locale.ROOT)
    return host + path
}

/** The station in [stations] with the same stream as any of [urls], or null if there is none. */
fun stationWithStream(stations: List<RadioStation>, vararg urls: String?): RadioStation? {
    val keys = urls.mapNotNull { it?.let(::streamKey) }.toSet()
    if (keys.isEmpty()) return null
    return stations.find { streamKey(it.streamUrl) in keys }
}

fun isHttps(url: String?): Boolean = url != null && runCatching { URI(url.trim()).scheme.equals("https", ignoreCase = true) }.getOrDefault(false)

/**
 * The address saved for a station found in the directory: its resolved address, unless that holds a session
 * or a token, which would stop working; then the station's own address, resolved again each time it is
 * played ([resolveOnPlay]). Null if the one to be saved is not HTTPS: the app refuses unencrypted streams.
 */
data class SavedAddress(val url: String, val resolveOnPlay: Boolean)

fun addressToSave(url: String, resolved: String?): SavedAddress? {
    val chosen = resolved?.takeIf { it.isNotBlank() } ?: url
    if (!isHttps(chosen)) return null
    if (chosen != url && expires(chosen)) {
        return if (isHttps(url)) SavedAddress(url.trim(), resolveOnPlay = true) else null
    }
    // A playlist the directory could not see through is read each time it is played.
    return SavedAddress(chosen.trim(), resolveOnPlay = isPlaylistPath(chosen))
}

/** Query names that streaming services use for sessions, tokens and signed addresses. */
private val ExpiringNames = listOf(
    "token", "session", "sid", "sig", "signature", "expires", "exp", "auth", "hdnts", "hdnea", "hdntl", "policy",
    "key-pair-id", "jwt", "nonce", "access", "ticket", "listenerid", "uid",
)

/** Whether [url] holds something that expires: a session, a token or a signature, in its query or path. */
fun expires(url: String): Boolean {
    val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return false
    val names = uri.rawQuery.orEmpty().split('&').map { it.substringBefore('=').lowercase(Locale.ROOT) }
    if (names.any { name -> ExpiringNames.any { name == it || name.endsWith("_$it") || name.startsWith("${it}_") } }) return true
    val path = uri.rawPath.orEmpty().lowercase(Locale.ROOT)
    return ExpiringNames.any { ";$it=" in path || "/$it=" in path }
}

/** Whether [url]'s path ends in a playlist (PLS or M3U, not HLS's M3U8), which the player cannot play itself. */
fun isPlaylistPath(url: String): Boolean {
    val path = runCatching { URI(url.trim()).path }.getOrNull()?.lowercase(Locale.ROOT) ?: return false
    return path.endsWith(".pls") || path.endsWith(".m3u") || path.endsWith(".asx") || path.endsWith(".xspf")
}
