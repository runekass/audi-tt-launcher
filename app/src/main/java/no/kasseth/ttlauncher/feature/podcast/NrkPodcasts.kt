package no.kasseth.ttlauncher.feature.podcast

import java.net.URI
import java.net.URLEncoder
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import no.kasseth.ttlauncher.core.model.PodcastEpisode
import no.kasseth.ttlauncher.core.model.PodcastShow
import no.kasseth.ttlauncher.feature.radio.fetchText

/** One page of a show's episodes, newest first. [hasOlder] tells whether another page follows. */
data class EpisodePage(val episodes: List<PodcastEpisode>, val hasOlder: Boolean)

/** A group of a show's episodes: a month, such as "Juni 2014", or a named season. [id] is NRK's. */
data class Season(val id: String, val title: String)

/** A show's seasons, newest first as NRK lists them. [byMonth]: each season is a month. */
data class ShowSeasons(val byMonth: Boolean, val seasons: List<Season>)

/** One of NRK's categories on radio.nrk.no, such as Nyheter or Sport. */
data class NrkCategory(val id: String, val title: String)

/**
 * One row of a category page, as NRK's editors put it together: its podcasts and podcast episodes, in NRK's
 * order. [title] is null for the large pictures at the top of the page, which NRK gives no title.
 */
data class CategoryRow(val title: String?, val shows: List<PodcastShow>, val episodes: List<PodcastEpisode>)

/** What a search found: podcast shows, and single episodes of podcasts. Best match first. */
data class SearchFound(val shows: List<PodcastShow>, val episodes: List<PodcastEpisode>)

/** Where podcast shows, episodes and their audio come from. Every answer is null when it cannot be had. */
interface PodcastSource {
    /** Page [page] of the show's episodes, or of its season [seasonId], counting from 1 for the newest. */
    suspend fun episodes(showId: String, page: Int = 1, count: Int = PageSize, seasonId: String? = null): EpisodePage?

    suspend fun seasons(showId: String): ShowSeasons?

    /** The address of the episode's audio file. */
    suspend fun audioUrl(episodeId: String): String?

    suspend fun search(query: String): SearchFound?

    suspend fun categories(): List<NrkCategory>?

    /** The rows of the category's page that hold podcasts or podcast episodes. */
    suspend fun category(id: String): List<CategoryRow>?

    companion object {
        const val PageSize = 30
    }
}

/**
 * NRK's programme service, which NRK's own radio pages and app use. It is not documented, so it may change
 * without notice. Nothing about the user is sent: no account, no listening history.
 */
class NrkPodcastSource : PodcastSource {
    override suspend fun episodes(showId: String, page: Int, count: Int, seasonId: String?): EpisodePage? {
        val show = "$Base/radio/catalog/podcast/${safe(showId)}"
        val list = if (seasonId == null) "$show/episodes" else "$show/seasons/${safe(seasonId)}/episodes"
        return fetchText("$list?page=$page&pageSize=$count&sort=desc")?.let { parseNrkEpisodes(it, showId) }
    }

    override suspend fun seasons(showId: String): ShowSeasons? =
        fetchText("$Base/radio/catalog/podcast/${safe(showId)}")?.let(::parseNrkSeasons)

    override suspend fun audioUrl(episodeId: String): String? =
        fetchText("$Base/playback/manifest/podcast/${safe(episodeId)}")?.let(::parseNrkManifest)

    /** Only the words typed are sent. */
    override suspend fun search(query: String): SearchFound? {
        val words = query.trim().take(MaxQuery)
        if (words.isEmpty()) return SearchFound(emptyList(), emptyList())
        val encoded = URLEncoder.encode(words, "UTF-8")
        return fetchText("$Base/radio/search/search?q=$encoded&take=$SearchTake")?.let(::parseNrkSearch)
    }

    override suspend fun categories(): List<NrkCategory>? =
        fetchText("$Base/radio/pages")?.let(::parseNrkCategories)

    override suspend fun category(id: String): List<CategoryRow>? =
        fetchText("$Base/radio/pages/${safe(id)}")?.let(::parseNrkCategory)

    private companion object {
        const val MaxQuery = 100

        /** Shows of every kind are counted before the podcasts are picked out, so ask for plenty. */
        const val SearchTake = 30
        const val Base = "https://psapi.nrk.no"

        /** Ids come from NRK or the catalog, but are kept to the characters NRK uses all the same. */
        fun safe(id: String) = id.filter { it.isLetterOrDigit() || it == '_' || it == '-' }
    }
}

private val PodcastJson = Json { ignoreUnknownKeys = true }

@Serializable
private data class SeasonLink(val name: String? = null, val title: String? = null)

@Serializable
private data class ShowLinks(val seasons: List<SeasonLink> = emptyList())

@Serializable
private data class ShowAnswer(
    @SerialName("_links") val links: ShowLinks? = null,
    val seasonDisplayType: String? = null,
)

/** The show's seasons, without any lacking an id or title. NRK calls shows grouped by month "month". */
internal fun parseNrkSeasons(json: String): ShowSeasons? {
    val answer = decode<ShowAnswer>(json) ?: return null
    val seasons = answer.links?.seasons.orEmpty().mapNotNull { link ->
        Season(link.name.clean() ?: return@mapNotNull null, link.title.clean() ?: return@mapNotNull null)
    }.distinctBy { it.id }
    return ShowSeasons(byMonth = answer.seasonDisplayType == "month", seasons = seasons)
}

@Serializable
private data class PageLink(val id: String? = null, val title: String? = null)

@Serializable
private data class PagesAnswer(val pages: List<PageLink> = emptyList())

/** NRK's categories, in NRK's order. */
internal fun parseNrkCategories(json: String): List<NrkCategory>? {
    val answer = decode<PagesAnswer>(json) ?: return null
    return answer.pages.mapNotNull { page ->
        NrkCategory(page.id.clean() ?: return@mapNotNull null, page.title.clean() ?: return@mapNotNull null)
    }.distinctBy { it.id }
}

@Serializable
private data class PlugShow(val titles: Titles? = null)

@Serializable
private data class PlugEpisode(
    val titles: Titles? = null,
    val duration: String? = null,
    val imageUrl: String? = null,
    val podcast: PlugShow? = null,
)

@Serializable
private data class PlugPodcast(val titles: Titles? = null)

@Serializable
private data class PlugLinks(val podcast: String? = null, val podcastEpisode: String? = null)

@Serializable
private data class Plug(
    val type: String? = null,
    @SerialName("_links") val links: PlugLinks? = null,
    val podcast: PlugPodcast? = null,
    val podcastEpisode: PlugEpisode? = null,
)

@Serializable
private data class Included(val title: String? = null, val plugs: List<Plug> = emptyList())

@Serializable
private data class Section(val included: Included? = null)

@Serializable
private data class CategoryAnswer(val sections: List<Section> = emptyList())

/** NRK names the large pictures at the top of a page "HERO", "HERO 2" and so on; listeners never see it. */
private val HeroTitle = Regex("^HERO\\b.*", RegexOption.IGNORE_CASE)

/**
 * The rows of a category page with podcasts or podcast episodes in them, each item once in its row. Radio
 * programmes, live channels and other kinds are left out: NRK plays them another way. NRK's untitled rows
 * of large pictures, spread down the page, are joined into one row first.
 */
internal fun parseNrkCategory(json: String): List<CategoryRow>? {
    val answer = decode<CategoryAnswer>(json) ?: return null
    val rows = answer.sections.mapNotNull { section ->
        val included = section.included ?: return@mapNotNull null
        val plugs = included.plugs
        val shows = plugs.filter { it.type == "podcast" }.mapNotNull { plug ->
            val id = lastPart(plug.links?.podcast) ?: return@mapNotNull null
            PodcastShow(id, plug.podcast?.titles?.title.clean() ?: return@mapNotNull null)
        }.distinctBy { it.id }
        val episodes = plugs.filter { it.type == "podcastEpisode" }.mapNotNull { plug ->
            val episode = plug.podcastEpisode ?: return@mapNotNull null
            val showId = lastPart(plug.links?.podcast) ?: return@mapNotNull null
            PodcastEpisode(
                id = lastPart(plug.links?.podcastEpisode) ?: return@mapNotNull null,
                showId = showId,
                showTitle = episode.podcast?.titles?.title.clean() ?: showId,
                title = episode.titles?.title.clean() ?: return@mapNotNull null,
                subtitle = episode.titles?.subtitle.clean(),
                durationMs = isoDurationMs(episode.duration),
                imageUrl = episode.imageUrl.clean()?.takeIf { it.startsWith("https://") },
            )
        }.distinctBy { it.id }
        if (shows.isEmpty() && episodes.isEmpty()) return@mapNotNull null
        CategoryRow(included.title.clean()?.takeUnless { HeroTitle.matches(it) }, shows, episodes)
    }
    val (featured, titled) = rows.partition { it.title == null }
    if (featured.isEmpty()) return titled
    val joined = CategoryRow(
        null,
        featured.flatMap { it.shows }.distinctBy { it.id },
        featured.flatMap { it.episodes }.distinctBy { it.id },
    )
    return listOf(joined) + titled
}

/** "oppdatert" from "/podcasts/oppdatert". */
private fun lastPart(path: String?): String? = path.clean()?.substringAfterLast('/').clean()

/** "PT14M57S" in milliseconds; 0 if NRK's length cannot be read. */
private fun isoDurationMs(iso: String?): Long = try {
    iso?.let { java.time.Duration.parse(it).toMillis().coerceAtLeast(0) } ?: 0
} catch (_: Exception) {
    0
}

/** Search answers write "uri" where the catalog writes "url". */
@Serializable
private data class FoundImage(val uri: String? = null, val width: Int = 0)

@Serializable
private data class Found(
    val seriesId: String? = null,
    val episodeId: String? = null,
    val type: String? = null,
    val title: String? = null,
    val seriesTitle: String? = null,
    val date: String? = null,
    val images: List<FoundImage> = emptyList(),
    @SerialName("images_1_1") val squareImages: List<FoundImage> = emptyList(),
)

@Serializable
private data class FoundList(val results: List<Found> = emptyList())

@Serializable
private data class SearchResults(val series: FoundList? = null, val episodes: FoundList? = null)

@Serializable
private data class SearchAnswer(val results: SearchResults? = null)

/**
 * The podcasts and podcast episodes among the search results, each once. Seasons of a podcast
 * ("customSeason") and radio programmes ("series") are left out: the first are in their podcast, the
 * second NRK plays another way. Episodes found have no length: the search does not say.
 */
internal fun parseNrkSearch(json: String): SearchFound? {
    val answer = decode<SearchAnswer>(json) ?: return null
    val shows = answer.results?.series?.results.orEmpty()
        .filter { it.type == "podcast" }
        .mapNotNull { found ->
            val id = found.seriesId.clean() ?: return@mapNotNull null
            PodcastShow(id, found.title.clean() ?: return@mapNotNull null)
        }
        .distinctBy { it.id }
    val episodes = answer.results?.episodes?.results.orEmpty()
        .filter { it.type == "podcastEpisode" }
        .mapNotNull { found ->
            val id = found.episodeId.clean() ?: return@mapNotNull null
            val showId = found.seriesId.clean() ?: return@mapNotNull null
            PodcastEpisode(
                id = id,
                showId = showId,
                showTitle = found.seriesTitle.clean() ?: showId,
                title = found.title.clean() ?: return@mapNotNull null,
                date = found.date.clean(),
                imageUrl = (found.squareImages.ifEmpty { found.images })
                    .map { Image(it.uri, it.width) }.pick(),
            )
        }
        .distinctBy { it.id }
    return SearchFound(shows, episodes)
}

@Serializable
private data class Titles(val title: String? = null, val subtitle: String? = null)

@Serializable
private data class Image(val url: String? = null, val width: Int = 0)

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
private data class Href(val href: String? = null)

@Serializable
private data class PageLinks(val next: Href? = null)

@Serializable
private data class EpisodesAnswer(
    @SerialName("_embedded") val embedded: Embedded? = null,
    @SerialName("_links") val links: PageLinks? = null,
)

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

/** Episodes without an id or title are left out. NRK links to the next page while there is one. */
internal fun parseNrkEpisodes(json: String, showId: String): EpisodePage? {
    val answer = decode<EpisodesAnswer>(json) ?: return null
    val episodes = answer.embedded?.episodes.orEmpty().mapNotNull { episode ->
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
    return EpisodePage(episodes, hasOlder = episodes.isNotEmpty() && answer.links?.next?.href != null)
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
