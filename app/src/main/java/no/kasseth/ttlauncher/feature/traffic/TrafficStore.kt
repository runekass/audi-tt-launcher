package no.kasseth.ttlauncher.feature.traffic

import java.io.File
import java.util.Locale

/** The copy of the road messages in use: what was fetched, when (wall clock), and for which box. */
data class TrafficCopy(
    val fetchedAt: Long,
    val box: TrafficBox,
    val messages: List<RoadMessage>,
    val unplaced: List<RoadMessage>,
)

/**
 * The last good answer on disk, so the messages are there again after a restart with their true age. A new
 * answer is first written to a file of its own and only replaces the saved one once it has been read as a
 * whole, valid answer: an error page, an XML exception or JSON cut off keeps the last good copy.
 */
class TrafficStore(private val dir: File) {
    private val answer = File(dir, "situations.json")
    private val meta = File(dir, "situations.meta")

    /** A fresh file for a download to go into. */
    fun downloadFile(): File {
        dir.mkdirs()
        return File(dir, "situations.download")
    }

    /**
     * Reads [download]. When it is a valid answer it becomes the saved copy, fetched at [fetchedAt] for
     * [box]; otherwise it is thrown away and the saved copy stays. Returns what the download held.
     */
    fun receive(download: File, box: TrafficBox, fetchedAt: Long): SituationAnswer {
        val parsed = try {
            download.inputStream().buffered().use(::parseSituations)
        } catch (_: Exception) {
            SituationAnswer.Broken
        }
        if (parsed !is SituationAnswer.Messages) {
            download.delete()
            return parsed
        }
        if (!download.renameTo(answer)) {
            download.delete()
            return parsed
        }
        writeMeta(fetchedAt, box)
        return parsed
    }

    /** The saved copy, or null when there is none or it cannot be read. */
    fun load(): TrafficCopy? {
        val (fetchedAt, box) = readMeta() ?: return null
        if (!answer.exists()) return null
        val parsed = try {
            answer.inputStream().buffered().use(::parseSituations)
        } catch (_: Exception) {
            SituationAnswer.Broken
        }
        return (parsed as? SituationAnswer.Messages)?.let { TrafficCopy(fetchedAt, box, it.messages, it.unplaced) }
    }

    private fun writeMeta(fetchedAt: Long, box: TrafficBox) {
        val temp = File(dir, "situations.meta.new")
        temp.writeText("$fetchedAt\n${box.encode()}\n")
        if (!temp.renameTo(meta)) temp.delete()
    }

    private fun readMeta(): Pair<Long, TrafficBox>? = try {
        val lines = meta.readLines()
        val at = lines.getOrNull(0)?.trim()?.toLongOrNull()
        val box = lines.getOrNull(1)?.let(TrafficBox::decode)
        if (at == null || box == null) null else at to box
    } catch (_: Exception) {
        null
    }
}

/** Cached road references and section lengths from NVDB are asked for again after this long. */
const val RoadRefCacheMillis = 30L * 24 * 60 * 60_000

/**
 * NVDB's road reference for message positions, and the subsection lengths of road sections, kept on disk
 * since they seldom change. Only what was looked up is in it: message positions and road sections, never
 * the car's position. An answer that is no usable road is remembered as such; a failed request is not.
 */
class RoadRefCache(
    private val dir: File,
    private val fetch: suspend (String) -> String?,
    private val wallClock: () -> Long = System::currentTimeMillis,
) {
    private val refsFile = File(dir, "refs.txt")
    private val sectionsFile = File(dir, "sections.txt")
    private val refs = HashMap<String, RoadRef?>()
    private val sections = HashMap<String, SubsectionLengths?>()
    private var loaded = false

    fun ref(sequence: Long, position: Double): RoadRef? = refs[refKey(sequence, position)]
    fun hasRef(sequence: Long, position: Double) = refKey(sequence, position) in refs

    fun lengths(road: String, county: Int, section: Int): SubsectionLengths? = sections[sectionKey(road, county, section)]
    fun hasLengths(road: String, county: Int, section: Int) = sectionKey(road, county, section) in sections

    /** Reads what was saved before; old files are thrown away. Called once, off the main thread. */
    fun loadSaved() {
        if (loaded) return
        loaded = true
        readLines(refsFile).forEach { line ->
            val (key, value) = line.split('|').takeIf { it.size == 2 } ?: return@forEach
            refs[key] = if (value == "-") null else decodeRef(value) ?: return@forEach
        }
        readLines(sectionsFile).forEach { line ->
            val (key, value) = line.split('|').takeIf { it.size == 2 } ?: return@forEach
            sections[key] = if (value == "-") null else decodeLengths(value) ?: return@forEach
        }
    }

    /** Asks NVDB for the reference at a position; false when the request failed and should be tried later. */
    suspend fun lookUpRef(sequence: Long, position: Double): Boolean {
        val text = fetch(roadRefUrl(sequence, position)) ?: return false
        val ref = parseRoadRef(text)
        val key = refKey(sequence, position)
        refs[key] = ref
        append(refsFile, "$key|${ref?.let(::encodeRef) ?: "-"}")
        return true
    }

    /** Asks NVDB for a section's subsection lengths; false when the request failed. */
    suspend fun lookUpLengths(road: String, county: Int, section: Int): Boolean {
        val text = fetch(sectionUrl(road, county, section)) ?: return false
        val lengths = parseSubsectionLengths(text, road)?.takeIf { it.isNotEmpty() }
        val key = sectionKey(road, county, section)
        sections[key] = lengths
        append(sectionsFile, "$key|${lengths?.let(::encodeLengths) ?: "-"}")
        return true
    }

    private fun readLines(file: File): List<String> = try {
        val lines = file.readLines()
        val created = lines.firstOrNull()?.toLongOrNull()
        if (created == null || wallClock() - created !in 0..RoadRefCacheMillis) {
            file.delete()
            emptyList()
        } else {
            lines.drop(1)
        }
    } catch (_: Exception) {
        emptyList()
    }

    private fun append(file: File, line: String) {
        try {
            dir.mkdirs()
            if (!file.exists()) file.writeText("${wallClock()}\n")
            file.appendText("$line\n")
        } catch (_: Exception) {
            // Kept in memory only; asked again after a restart.
        }
    }
}

private fun refKey(sequence: Long, position: Double) = String.format(Locale.ROOT, "%d@%.8f", sequence, position)

private fun sectionKey(road: String, county: Int, section: Int) = "$road $county $section"

private fun encodeRef(ref: RoadRef) = String.format(
    Locale.ROOT, "%s %s %d %d %.1f %s",
    ref.road, ref.county?.toString() ?: "-", ref.section, ref.subsection, ref.meter, if (ref.metering) "M" else "O",
)

private fun decodeRef(text: String): RoadRef? {
    val p = text.split(' ')
    if (p.size != 6) return null
    return RoadRef(
        road = p[0],
        county = p[1].toIntOrNull(),
        section = p[2].toIntOrNull() ?: return null,
        subsection = p[3].toIntOrNull() ?: return null,
        meter = p[4].toDoubleOrNull() ?: return null,
        metering = when (p[5]) {
            "M" -> true
            "O" -> false
            else -> return null
        },
    )
}

private fun encodeLengths(lengths: SubsectionLengths) =
    lengths.entries.sortedBy { it.key }.joinToString(",") { String.format(Locale.ROOT, "%d:%.1f", it.key, it.value) }

private fun decodeLengths(text: String): SubsectionLengths? = text.split(',').associate { part ->
    val (number, length) = part.split(':').takeIf { it.size == 2 } ?: return null
    (number.toIntOrNull() ?: return null) to (length.toDoubleOrNull() ?: return null)
}
