package no.kasseth.ttlauncher.feature.podcast

import java.net.URI
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import no.kasseth.ttlauncher.core.model.PodcastEpisode
import no.kasseth.ttlauncher.core.model.PodcastShow
import no.kasseth.ttlauncher.feature.radio.fetchText

/** Where podcast shows, episodes and their audio come from. Every answer is null when it cannot be had. */
interface PodcastSource {
    suspend fun show(showId: String): PodcastShow?

    /** The newest episodes first. */
    suspend fun episodes(showId: String, count: Int = EpisodePage): List<PodcastEpisode>?

    /** The address of the episode's audio file. */
    suspend fun audioUrl(episodeId: String): String?

    companion object {
        const val EpisodePage = 30
    }
}

/**
 * NRK's programme service, which NRK's own radio pages and app use. It is not documented, so it may change
 * without notice. Nothing about the user is sent: no account, no listening history.
 */
class NrkPodcastSource : PodcastSource {
    override suspend fun show(showId: String): PodcastShow? =
        fetchText("$Base/radio/catalog/podcast/${safe(showId)}")?.let(::parseNrkShow)

    override suspend fun episodes(showId: String, count: Int): List<PodcastEpisode>? =
        fetchText("$Base/radio/catalog/podcast/${safe(showId)}/episodes?pageSize=$count&sort=desc")
            ?.let { parseNrkEpisodes(it, showId) }

    override suspend fun audioUrl(episodeId: String): String? =
        fetchText("$Base/playback/manifest/podcast/${safe(episodeId)}")?.let(::parseNrkManifest)

    private companion object {
        const val Base = "https://psapi.nrk.no"

        /** Ids come from NRK or the catalog, but are kept to the characters NRK uses all the same. */
        fun safe(id: String) = id.filter { it.isLetterOrDigit() || it == '_' || it == '-' }
    }
}

private val PodcastJson = Json { ignoreUnknownKeys = true }

@Serializable
private data class Titles(val title: String? = null, val subtitle: String? = null)

@Serializable
private data class Image(val url: String? = null, val width: Int = 0)

@Serializable
private data class Series(
    val id: String? = null,
    val titles: Titles? = null,
    val squareImage: List<Image> = emptyList(),
    val image: List<Image> = emptyList(),
)

@Serializable
private data class ShowAnswer(val series: Series? = null)

@Serializable
private data class SeriesLink(val name: String? = null, val title: String? = null)

@Serializable
private data class EpisodeLinks(val series: SeriesLink? = null)

@Serializable
private data class Episode(
    val episodeId: String? = null,
    val titles: Titles? = null,
    val originalTitle: String? = null,
    val date: String? = null,
    val durationInSeconds: Long = 0,
    val squareImage: List<Image> = emptyList(),
    val image: List<Image> = emptyList(),
    @SerialName("_links") val links: EpisodeLinks? = null,
)

@Serializable
private data class Embedded(val episodes: List<Episode> = emptyList())

@Serializable
private data class EpisodesAnswer(@SerialName("_embedded") val embedded: Embedded? = null)

@Serializable
private data class Asset(val url: String? = null, val format: String? = null)

@Serializable
private data class Playable(val assets: List<Asset> = emptyList())

@Serializable
private data class Manifest(val playability: String? = null, val playable: Playable? = null)

/** The picture closest to [width] pixels wide, preferring a larger one. Only https addresses. */
private fun List<Image>.pick(width: Int = 600): String? {
    val usable = filter { it.url?.startsWith("https://") == true }
    return (usable.filter { it.width >= width }.minByOrNull { it.width } ?: usable.maxByOrNull { it.width })?.url
}

private inline fun <reified T> decode(json: String): T? = try {
    PodcastJson.decodeFromString<T>(json)
} catch (_: IllegalArgumentException) {
    null
}

internal fun parseNrkShow(json: String): PodcastShow? {
    val series = decode<ShowAnswer>(json)?.series ?: return null
    val id = series.id.clean() ?: return null
    val title = series.titles?.title.clean() ?: return null
    return PodcastShow(id, title, series.squareImage.pick() ?: series.image.pick())
}

/** Episodes without an id or title are left out. */
internal fun parseNrkEpisodes(json: String, showId: String): List<PodcastEpisode>? {
    val answer = decode<EpisodesAnswer>(json) ?: return null
    return answer.embedded?.episodes.orEmpty().mapNotNull { episode ->
        val id = episode.episodeId.clean() ?: return@mapNotNull null
        val title = episode.titles?.title.clean() ?: return@mapNotNull null
        PodcastEpisode(
            id = id,
            showId = showId,
            showTitle = episode.links?.series?.title.clean() ?: episode.originalTitle.clean() ?: showId,
            title = title,
            subtitle = episode.titles?.subtitle.clean(),
            date = episode.date.clean(),
            durationMs = episode.durationInSeconds.coerceAtLeast(0) * 1000,
            imageUrl = episode.squareImage.pick() ?: episode.image.pick(),
        )
    }
}

/** The episode's MP3 file, only if NRK says it can be played and the file is on NRK's own server. */
internal fun parseNrkManifest(json: String): String? {
    val manifest = decode<Manifest>(json) ?: return null
    if (manifest.playability != "playable") return null
    return manifest.playable?.assets.orEmpty()
        .mapNotNull { it.url.clean() }
        .firstOrNull(::isNrkAudio)
}

/** Episode audio is only played from NRK's podcast file server, over https. */
fun isNrkAudio(url: String): Boolean {
    val uri = try {
        URI(url)
    } catch (_: Exception) {
        return false
    }
    return uri.scheme == "https" && uri.host == NrkAudioHost
}

const val NrkAudioHost = "podkast.nrk.no"

private fun String?.clean(): String? = this?.trim()?.takeIf { it.isNotEmpty() }
