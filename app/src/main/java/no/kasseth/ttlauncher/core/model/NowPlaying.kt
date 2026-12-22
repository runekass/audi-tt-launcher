package no.kasseth.ttlauncher.core.model

/**
 * What a station says is on. Every part is optional, because stations differ in what they send.
 * [title] is the song, or the item within the programme; [imageUrl] is a cover or programme picture.
 */
data class NowPlaying(
    val programme: String? = null,
    val title: String? = null,
    val artist: String? = null,
    val imageUrl: String? = null,
) {
    val isEmpty: Boolean get() = programme == null && title == null && artist == null

    /** "Song – Artist", or whichever of the two is known; null if neither is. */
    val song: String? get() = listOfNotNull(title, artist).joinToString(" – ").ifEmpty { null }

    /** Everything on one line, for small spaces. */
    val oneLine: String get() = listOfNotNull(programme, song).joinToString(" · ")
}

/**
 * Reads the text a station sends with its audio. NRK sends "Programme: item", sometimes ending in ", Artist";
 * commercial stations send "Artist - Song", or the programme name alone. Anything else is shown as it is.
 */
fun parseStreamTitle(text: String?, station: RadioStation?): NowPlaying? {
    val clean = text?.trim()?.takeIf { it.isNotEmpty() && !it.equals(station?.name, ignoreCase = true) }
        ?: return null
    if (station?.nrkChannel != null) {
        val programme = clean.substringBefore(": ", missingDelimiterValue = "").trim()
        val rest = clean.substringAfter(": ", missingDelimiterValue = clean).trim()
        return NowPlaying(programme = programme.ifEmpty { null }, title = rest.ifEmpty { null })
            .takeUnless { it.isEmpty }
    }
    val artist = clean.substringBefore(" - ", missingDelimiterValue = "").trim()
    val song = clean.substringAfter(" - ", missingDelimiterValue = "").trim()
    return if (artist.isNotEmpty() && song.isNotEmpty()) {
        NowPlaying(title = song, artist = artist)
    } else {
        NowPlaying(programme = clean)
    }
}
