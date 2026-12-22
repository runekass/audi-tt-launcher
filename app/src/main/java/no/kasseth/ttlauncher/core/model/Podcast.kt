package no.kasseth.ttlauncher.core.model

/** [id] is stored with the shows a profile follows: changing it loses them. */
data class PodcastShow(val id: String, val title: String, val imageUrl: String? = null)

/** [date] is when it was published, as NRK writes it (ISO 8601), or null if unknown. */
data class PodcastEpisode(
    val id: String,
    val showId: String,
    val showTitle: String,
    val title: String,
    val subtitle: String? = null,
    val date: String? = null,
    val durationMs: Long = 0,
    val imageUrl: String? = null,
)

/** How far an episode has been heard. [durationMs] is 0 if unknown. */
data class EpisodeProgress(val episodeId: String, val showId: String, val positionMs: Long, val durationMs: Long) {
    /** Heard to the end, or so near that the rest is only the closing tune. */
    val finished: Boolean get() = durationMs > 0 && positionMs >= durationMs - FinishedMarginMs

    companion object {
        const val FinishedMarginMs = 30_000L
    }
}

/** Starting again this much before where it stopped, so the last sentence is heard again. */
const val ResumeOverlapMs = 5_000L

/** Where to start an episode: where it stopped, a little earlier, or from the start if it was finished. */
fun resumePosition(progress: EpisodeProgress?): Long = when {
    progress == null || progress.finished -> 0L
    else -> (progress.positionMs - ResumeOverlapMs).coerceAtLeast(0L)
}

/** [positionMs] moved by [offsetMs], kept inside the episode. A [durationMs] of 0 means the end is unknown. */
fun skipped(positionMs: Long, durationMs: Long, offsetMs: Long): Long {
    val moved = (positionMs + offsetMs).coerceAtLeast(0L)
    return if (durationMs > 0) moved.coerceAtMost(durationMs) else moved
}

/** "57:13" or "1:02:05". */
fun formatDuration(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val hours = total / 3600
    val minutes = total / 60 % 60
    val seconds = total % 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds) else "%d:%02d".format(minutes, seconds)
}

/** The episode the player holds, read from the player's own item. */
data class PlayingEpisode(
    val episodeId: String,
    val showId: String,
    val showTitle: String,
    val title: String,
    val imageUrl: String? = null,
)

/**
 * The player's media id for an episode. Starts with [PodcastMediaPrefix], so it never clashes with a station.
 */
fun episodeMediaId(showId: String, episodeId: String) = "$PodcastMediaPrefix$showId/$episodeId"

/** The show and episode ids in a media id made by [episodeMediaId], or null for anything else. */
fun parseEpisodeMediaId(mediaId: String?): Pair<String, String>? {
    if (mediaId == null || !mediaId.startsWith(PodcastMediaPrefix)) return null
    val parts = mediaId.removePrefix(PodcastMediaPrefix).split('/')
    return if (parts.size == 2 && parts.all { it.isNotEmpty() }) parts[0] to parts[1] else null
}

const val PodcastMediaPrefix = "nrkpodcast/"
