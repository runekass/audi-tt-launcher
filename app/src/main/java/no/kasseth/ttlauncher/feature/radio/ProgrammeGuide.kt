package no.kasseth.ttlauncher.feature.radio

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
    override suspend fun nowOn(nrkChannel: String): NowPlaying? =
        fetchText("https://psapi.nrk.no/channels/$nrkChannel/liveelements/now")?.let(::parseNrkLiveElements)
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
