package no.kasseth.ttlauncher.feature.radio

import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import no.kasseth.ttlauncher.core.model.NowPlaying

/** Tells what is on a station right now, beyond what the stream itself says. */
fun interface ProgrammeGuide {
    /** Null when unknown, including when the service cannot be reached. */
    suspend fun nowOn(nrkChannel: String): NowPlaying?
}

/**
 * NRK's programme service, which NRK's own radio pages use. It is not documented, so it may change
 * without notice; the stream's own title is then shown instead. Nothing about the user is sent.
 */
class NrkProgrammeGuide : ProgrammeGuide {
    override suspend fun nowOn(nrkChannel: String): NowPlaying? = withContext(Dispatchers.IO) {
        try {
            val connection = URL("https://psapi.nrk.no/channels/$nrkChannel/liveelements/now")
                .openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 5_000
                connection.readTimeout = 5_000
                connection.setRequestProperty("Accept", "application/json")
                if (connection.responseCode != HttpURLConnection.HTTP_OK) return@withContext null
                parseNrkLiveElements(connection.inputStream.bufferedReader().use { it.readText() })
            } finally {
                connection.disconnect()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }
}

@Serializable
private data class LiveElement(
    val title: String? = null,
    val description: String? = null,
    val type: String? = null,
    val imageUrl: String? = null,
    val programTitle: String? = null,
    val relativeTimeType: String? = null,
)

private val GuideJson = Json { ignoreUnknownKeys = true }

/** The element marked as on now. For music, [LiveElement.description] holds the artists. */
internal fun parseNrkLiveElements(json: String): NowPlaying? {
    val elements = try {
        GuideJson.decodeFromString<List<LiveElement>>(json)
    } catch (_: IllegalArgumentException) {
        return null
    }
    val present = elements.lastOrNull { it.relativeTimeType == "Present" } ?: return null
    val music = present.type == "Music"
    return NowPlaying(
        programme = present.programTitle.clean(),
        title = present.title.clean(),
        artist = present.description.clean().takeIf { music },
        imageUrl = present.imageUrl.clean()?.takeIf { it.startsWith("https://") },
    ).takeUnless { it.isEmpty }
}

private fun String?.clean(): String? = this?.trim()?.takeIf { it.isNotEmpty() }
