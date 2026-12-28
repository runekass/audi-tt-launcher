package no.kasseth.ttlauncher.feature.radio

import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.Locale
import no.kasseth.ttlauncher.core.model.isHttps
import no.kasseth.ttlauncher.core.model.isPlaylistPath

/** Why a stream address was refused or could not be read. */
enum class StreamProblem { NOT_HTTPS, NO_ANSWER, NOT_AUDIO }

/** The address to play, or why there is none. */
sealed interface Resolved {
    data class Stream(val url: String) : Resolved
    data class Refused(val problem: StreamProblem) : Resolved
}

/**
 * Follows a station's address to the stream itself, one hop at a time, so every redirect is seen: any hop that is not
 * HTTPS is refused, as the app blocks unencrypted streams. A PLS or M3U playlist is read and its first
 * HTTPS entry followed. Blocks while it asks; call it off the main thread.
 */
class StreamResolver(private val userAgent: String, private val timeoutMs: Int = 6_000) {
    fun resolve(url: String): Resolved = follow(url, hops = 0, playlists = 0)

    private fun follow(url: String, hops: Int, playlists: Int): Resolved {
        if (!isHttps(url)) return Resolved.Refused(StreamProblem.NOT_HTTPS)
        if (hops > MaxHops) return Resolved.Refused(StreamProblem.NO_ANSWER)
        val connection = try {
            URL(url).openConnection() as HttpURLConnection
        } catch (_: Exception) {
            return Resolved.Refused(StreamProblem.NO_ANSWER)
        }
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = timeoutMs
            connection.readTimeout = timeoutMs
            connection.setRequestProperty("User-Agent", userAgent)
            val code = connection.responseCode
            if (code in 300..399) {
                val location = connection.getHeaderField("Location") ?: return Resolved.Refused(StreamProblem.NO_ANSWER)
                val next = runCatching { URI(url).resolve(location.trim()).toString() }.getOrNull()
                    ?: return Resolved.Refused(StreamProblem.NO_ANSWER)
                return follow(next, hops + 1, playlists)
            }
            if (code !in 200..299) return Resolved.Refused(StreamProblem.NO_ANSWER)
            if (!isPlaylist(connection.contentType, url)) return Resolved.Stream(url)
            if (playlists >= MaxPlaylists) return Resolved.Refused(StreamProblem.NOT_AUDIO)
            val text = connection.inputStream.use { input -> readAtMost(input, MaxPlaylistBytes) }
            val entries = playlistEntries(text)
            if (entries.isEmpty()) return Resolved.Refused(StreamProblem.NOT_AUDIO)
            // Only an encrypted entry is followed; a playlist of plain http streams is refused.
            val entry = entries.firstOrNull(::isHttps) ?: return Resolved.Refused(StreamProblem.NOT_HTTPS)
            return follow(entry, hops + 1, playlists + 1)
        } catch (_: Exception) {
            return Resolved.Refused(StreamProblem.NO_ANSWER)
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val MaxHops = 6
        const val MaxPlaylists = 2
        const val MaxPlaylistBytes = 64 * 1024
    }
}

/** At most [limit] bytes of [input] as text: a playlist is small, a stream never ends. */
private fun readAtMost(input: java.io.InputStream, limit: Int): String {
    val buffer = ByteArray(limit)
    var read = 0
    while (read < limit) {
        val n = input.read(buffer, read, limit - read)
        if (n < 0) break
        read += n
    }
    return String(buffer, 0, read, Charsets.UTF_8)
}

private val ByteOrderMark = 0xFEFF.toChar().toString()

/** Whether an answer is a PLS or M3U playlist, by its type or, failing that, by its address. HLS is not. */
fun isPlaylist(contentType: String?, url: String): Boolean {
    val type = contentType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT)
    return when (type) {
        "audio/x-scpls", "audio/scpls", "application/pls+xml", "audio/mpegurl", "audio/x-mpegurl",
        "video/x-ms-asf", "application/xspf+xml",
        -> true
        // HLS is left out of the app; its playlists are not followed.
        "application/vnd.apple.mpegurl", "application/x-mpegurl" -> false
        null, "", "text/plain", "application/octet-stream" -> isPlaylistPath(url)
        else -> false
    }
}

/** The stream addresses in a PLS ("File1=…") or M3U (one per line, # for comments) playlist, in order. */
fun playlistEntries(text: String): List<String> =
    text.lineSequence()
        .map { it.trim().removePrefix(ByteOrderMark) }
        .mapNotNull { line ->
            when {
                line.isEmpty() || line.startsWith("#") || line.startsWith("[") -> null
                line.startsWith("File", ignoreCase = true) && '=' in line -> line.substringAfter('=').trim()
                '=' in line && !line.contains("://") -> null
                line.contains("://") -> line
                else -> null
            }
        }
        .filter { it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) }
        .toList()
