package no.kasseth.ttlauncher.feature.radio

import java.net.URLEncoder
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import no.kasseth.ttlauncher.core.model.isHttps

/**
 * A station in Radio Browser's open directory (api.radio-browser.info), with its field names as the API's
 * documentation gives them. [lastcheckok] and [hls] are 0 or 1. [bitrate] is in kbit/s, as the stations
 * report it. The directory's data is public domain.
 */
@Serializable
data class DirectoryStation(
    @SerialName("stationuuid") val uuid: String,
    val name: String,
    val url: String,
    @SerialName("url_resolved") val urlResolved: String? = null,
    val favicon: String? = null,
    val countrycode: String? = null,
    val codec: String? = null,
    val bitrate: Int = 0,
    val hls: Int = 0,
    val lastcheckok: Int = 0,
)

/** What a search of the directory gave. */
sealed interface DirectoryAnswer {
    data class Found(val stations: List<DirectoryStation>) : DirectoryAnswer

    /** No server answered: no internet, or the directory is down. */
    data object Unreachable : DirectoryAnswer

    /** A server answered with something that is not a station list. */
    data object Broken : DirectoryAnswer
}

/** The codecs the app's player plays from a plain stream. HLS is left out (Rune, 2026-12-28). */
private val PlayableCodecs = setOf("MP3", "AAC", "AAC+", "OGG", "OPUS")

/** Whether [station] can be added: working at the last check, a codec the player plays, not HLS, and HTTPS throughout. */
fun playable(station: DirectoryStation): Boolean =
    station.lastcheckok == 1 &&
        station.hls == 0 &&
        station.codec?.uppercase(Locale.ROOT) in PlayableCodecs &&
        isHttps(station.url) &&
        isHttps(station.urlResolved ?: station.url)

private val json = Json { ignoreUnknownKeys = true }

/** The stations in a search answer, or null if it is not one. */
fun parseDirectoryStations(text: String): List<DirectoryStation>? =
    runCatching { json.decodeFromString<List<DirectoryStation>>(text) }.getOrNull()

/** The servers' names in the directory's server list, such as "de1.api.radio-browser.info". */
fun parseDirectoryServers(text: String): List<String>? = runCatching {
    json.decodeFromString<List<DirectoryServer>>(text).map { it.name }.filter { it.endsWith(".api.radio-browser.info") }.distinct()
}.getOrNull()

@Serializable
private data class DirectoryServer(val name: String)

/**
 * Searches Radio Browser. Asks the server list first, as the directory asks clients to, and tries the
 * servers in random order until one answers. Sends only the search and a generic client name.
 */
class RadioBrowser(
    private val userAgent: String,
    private val fetch: suspend (url: String, headers: Map<String, String>) -> String? =
        { url, headers -> fetchText(url, timeoutMs = 8_000, headers = headers) },
) {
    private var servers: List<String>? = null

    /** Stations whose name contains [query], most listened to first; in Norway only with [norwayOnly]. */
    suspend fun search(query: String, norwayOnly: Boolean): DirectoryAnswer {
        val params = buildList {
            add("name" to query.trim())
            if (norwayOnly) add("countrycode" to "NO")
            add("hidebroken" to "true")
            // The app refuses unencrypted streams, so only HTTPS ones are asked for; each is checked again.
            add("is_https" to "true")
            add("order" to "clickcount")
            add("reverse" to "true")
            add("limit" to "60")
        }.joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v, "UTF-8")}" }
        var broken = false
        for (server in serverList() ?: return DirectoryAnswer.Unreachable) {
            val text = ask("https://$server/json/stations/search?$params") ?: continue
            val stations = parseDirectoryStations(text)
            if (stations == null) {
                broken = true
                continue
            }
            return DirectoryAnswer.Found(stations.filter(::playable))
        }
        return if (broken) DirectoryAnswer.Broken else DirectoryAnswer.Unreachable
    }

    /**
     * Counts one listen to [uuid], as the directory asks for each station played. Only sent for a Test play,
     * not for everyday listening (Rune, 2026-12-28). Failures are ignored.
     */
    suspend fun countClick(uuid: String) {
        val server = serverList()?.firstOrNull() ?: return
        ask("https://$server/json/url/${URLEncoder.encode(uuid, "UTF-8")}")
    }

    private suspend fun serverList(): List<String>? {
        servers?.let { return it }
        val text = ask("https://all.api.radio-browser.info/json/servers") ?: return null
        return parseDirectoryServers(text)?.takeIf { it.isNotEmpty() }?.shuffled()?.also { servers = it }
    }

    private suspend fun ask(url: String): String? = try {
        fetch(url, mapOf("User-Agent" to userAgent))
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}
