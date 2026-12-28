package no.kasseth.ttlauncher.feature.road

import kotlin.math.abs
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import no.kasseth.ttlauncher.feature.speed.NvdbBase
import no.kasseth.ttlauncher.feature.speed.NvdbPageSize
import no.kasseth.ttlauncher.feature.speed.Tile
import no.kasseth.ttlauncher.feature.speed.Travel

/*
 * Objects by the road from NVDB, for the road alerts. The types and properties are from NVDB's data
 * catalogue and were checked against real answers (Oslo and Mastemyr, 2026-12-25). Only a tile's corners
 * are sent, never the car's position.
 */

/**
 * The kinds alerted, with their NVDB object type. A sign plate (type 96) is one kind per sign: [plate] is
 * its sign number's value of property 5530. NVDB's firewall rejects "OR" in a filter, so each is its own
 * request.
 */
enum class RoadObjectKind(val nvdbType: Int, val plate: Int? = null) {
    /** ATK-punkt. */
    SPEED_CAMERA(162),

    /** Fartsdemper. */
    SPEED_BUMP(103),

    /** Jernbanekryssing, only those at road level. */
    LEVEL_CROSSING(100),

    /** Gangfelt. */
    PEDESTRIAN_CROSSING(174),

    /** Bomstasjon. */
    TOLL(45),

    /** Viltfare: a stretch, alerted where it begins. */
    WILDLIFE(291),

    /** Streknings-ATK: the average speed check, a stretch measured from its start to its end. */
    AVERAGE_SPEED(823),

    /** Forkjørsveg: a stretch, only for the diamond beside the speed sign; never alerted. Fetched without geometry. */
    PRIORITY_ROAD(596),

    /** Sign 202, Vikeplikt. */
    GIVE_WAY(96, plate = 7642),

    /** Sign 204, Stopp. */
    STOP(96, plate = 7643),

    /** Sign 208, Forkjørsveg slutter. */
    PRIORITY_END(96, plate = 7645),
}

/** Which side of its link sequence's own direction a plate stands on: NVDB's sideposisjon H and V. */
enum class PlateSide { RIGHT, LEFT }

/**
 * One object, placed on road link sequence [sequence] from relative position [from] to [to] (the same for
 * a point). [travel] is the way it holds along the sequence, such as a camera's direction of control:
 * [Travel.WITH] in the sequence's own direction. Most objects on a divided road are placed on its centre
 * line, which the road links know as [RoadLink.parent].
 *
 * An average speed check comes as its pieces, one per road segment, in the order they are driven: [lengthMeters]
 * is the whole check's length, [startMeters] how far from the check's start the car enters this piece, and
 * [pieceMeters] the piece's own length, all NVDB's own metres. [cameras] are the speed cameras NVDB links
 * to the check.
 *
 * A sign plate facing the traffic one way has that way as its [travel]. One facing out from the road
 * ("Parallelt fra veg") has a [side] instead and holds for no traffic on its own road: it is for a side
 * road, which [resolvePriorityObjects] finds.
 *
 * A give-way plate is [advance] when its sign post also has a distance plate (sign 802): it is for the end
 * of its road ahead, not for the place it stands.
 */
data class RoadObject(
    val id: Long,
    val kind: RoadObjectKind,
    val sequence: Long,
    val from: Double,
    val to: Double,
    val travel: Travel = Travel.BOTH,
    val lengthMeters: Double? = null,
    val startMeters: Double? = null,
    val pieceMeters: Double? = null,
    val cameras: List<Long> = emptyList(),
    val side: PlateSide? = null,
    val advance: Boolean = false,
)

// Property ids from the data catalogue.
private const val CameraDirection = 9527
private const val CrossingType = 1153
private const val BumpType = 1156
private const val TollDirection = 9414
private const val TollKind = 9390
private const val TollStatus = 13465
private const val AverageDirection = 9519
private const val AverageNumber = 12510
private const val SignNumber = 5530

/** Sign 802, Avstand: the value of [SignNumber] for a distance plate. */
private const val DistancePlate = 7781

/** Object type of a sign post (Skiltpunkt), the parent of its plates. */
private const val SignPostType = 95

/** Ansiktsside, rettet mot: which way a sign plate faces. */
private const val PlateFacing = 1894

/** Shorter average speed checks are pieces of one, as in the Eiksund tunnel, and are left out. */
private const val MinAverageMeters = 500.0

/** Where one piece of a check ends and the next begins, NVDB's metres may differ by this much. */
private const val ChainSlackMeters = 1.0

/** Object type of the speed cameras an average speed check is linked to. */
private const val CameraType = 162

/**
 * One page of a tile's objects of [kind] for motor traffic; [start] is the token from the previous page. An
 * average speed check comes with its road segments, each with its own metres, and the cameras linked to it.
 */
fun roadObjectsUrl(kind: RoadObjectKind, tile: Tile, start: String? = null): String = buildString {
    append(NvdbBase).append("/vegobjekter/api/v4/vegobjekter/").append(kind.nvdbType)
    append("?kartutsnitt=").append(tile.bbox())
    append("&srid=4326&inkluder=egenskaper,lokasjon")
    if (kind == RoadObjectKind.AVERAGE_SPEED) append(",vegsegmenter,relasjoner")
    // A give-way plate's sign post, to tell an advance sign by the distance plate on the same post.
    if (kind == RoadObjectKind.GIVE_WAY) append(",relasjoner")
    // A priority road comes whole wherever it touches the tile, 130 KB a tile with its line; without it, 2 KB.
    // Where it lies on the road links is kept, and the tile's own road network shows where that is.
    if (kind == RoadObjectKind.PRIORITY_ROAD || kind.plate != null) append("&inkludergeometri=ingen")
    kind.plate?.let { append("&egenskap=").append(java.net.URLEncoder.encode("$SignNumber=$it", "UTF-8")) }
    append("&trafikantgruppe=K&antall=").append(NvdbPageSize)
    if (start != null) append("&start=").append(java.net.URLEncoder.encode(start, "UTF-8"))
}

/**
 * [next] is the start token of the next page, or null on the last page. [posts] are the sign posts of each
 * give-way plate, by the plate's id.
 */
data class RoadObjectPage(val objects: List<RoadObject>, val next: String?, val posts: Map<Long, Set<Long>> = emptyMap())

private val json = Json { ignoreUnknownKeys = true }

/**
 * One page of a tile's distance plates (sign 802), only their sign posts: 0.3 KB a tile compressed (at most
 * 0.7 KB on 20 tiles with give-way plates, 2026-12-28).
 */
fun distancePlatesUrl(tile: Tile, start: String? = null): String = buildString {
    append(NvdbBase).append("/vegobjekter/api/v4/vegobjekter/96")
    append("?kartutsnitt=").append(tile.bbox())
    append("&srid=4326&inkluder=relasjoner&inkludergeometri=ingen")
    append("&egenskap=").append(java.net.URLEncoder.encode("$SignNumber=$DistancePlate", "UTF-8"))
    append("&trafikantgruppe=K&antall=").append(NvdbPageSize)
    if (start != null) append("&start=").append(java.net.URLEncoder.encode(start, "UTF-8"))
}

/** [posts] are the sign posts the page's distance plates stand on. */
data class SignPostPage(val posts: Set<Long>, val next: String?)

/** Null when the answer is not what NVDB sends. */
fun parseDistancePlatePage(text: String): SignPostPage? = try {
    val root = json.parseToJsonElement(text).jsonObject
    val objects = root["objekter"]?.jsonArray ?: JsonArray(emptyList())
    val posts = objects.flatMap { (it as? JsonObject)?.let(::signPosts).orEmpty() }.toSet()
    SignPostPage(posts, nextStart(root, objects.size))
} catch (_: Exception) {
    null
}

/** The sign posts (type 95) an object is a child of. */
private fun signPosts(obj: JsonObject): Set<Long> {
    val parents = ((obj["relasjoner"] as? JsonObject)?.get("foreldre") as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
    return parents
        .filter { ((it["type"] as? JsonObject)?.get("id"))?.jsonPrimitive?.intOrNull == SignPostType }
        .flatMap { (it["vegobjekter"] as? JsonArray)?.mapNotNull { id -> id.jsonPrimitive.longOrNull }.orEmpty() }
        .toSet()
}

private fun nextStart(root: JsonObject, count: Int): String? {
    val meta = root["metadata"]?.jsonObject
    val returned = meta?.get("returnert")?.jsonPrimitive?.intOrNull ?: count
    val pageSize = meta?.get("sidestørrelse")?.jsonPrimitive?.intOrNull ?: NvdbPageSize
    val next = meta?.get("neste")?.jsonObject?.get("start")?.jsonPrimitive?.content
    return if (returned > 0 && returned >= pageSize) next else null
}

/** Null when the answer is not what NVDB sends. An object placed on several sequences gives one each. */
fun parseRoadObjectPage(kind: RoadObjectKind, text: String): RoadObjectPage? = try {
    val root = json.parseToJsonElement(text).jsonObject
    val objects = root["objekter"]?.jsonArray ?: JsonArray(emptyList())
    val parsed = objects.flatMap { element -> (element as? JsonObject)?.let { parseObject(kind, it) }.orEmpty() }
    val posts = if (kind != RoadObjectKind.GIVE_WAY) emptyMap() else objects.mapNotNull { element ->
        val obj = element as? JsonObject ?: return@mapNotNull null
        val id = obj["id"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
        signPosts(obj).takeIf { it.isNotEmpty() }?.let { id to it }
    }.toMap()
    RoadObjectPage(parsed, nextStart(root, objects.size), posts)
} catch (_: Exception) {
    null
}

private fun parseObject(kind: RoadObjectKind, obj: JsonObject): List<RoadObject> {
    val id = obj["id"]?.jsonPrimitive?.longOrNull ?: return emptyList()
    val properties = obj["egenskaper"]?.jsonArray?.mapNotNull { it as? JsonObject }.orEmpty()
    fun property(propertyId: Int): String? = properties
        .firstOrNull { it["id"]?.jsonPrimitive?.intOrNull == propertyId }
        ?.get("verdi")?.jsonPrimitive?.content
    val location = obj["lokasjon"] as? JsonObject
    var metering: Boolean? = null
    var side: PlateSide? = null
    when (kind) {
        RoadObjectKind.SPEED_CAMERA -> metering = meteringWay(property(CameraDirection))
        // Only at road level: "I plan" with or without lights and barriers, never a bridge or underpass.
        RoadObjectKind.LEVEL_CROSSING -> if (property(CrossingType)?.startsWith("I plan") != true) return emptyList()
        // Humps, cushions and raised junctions; no type mostly means a hump. Rumble strips and narrowings
        // are no bump to slow down for.
        RoadObjectKind.SPEED_BUMP -> if (property(BumpType) !in Bumps) return emptyList()
        RoadObjectKind.PEDESTRIAN_CROSSING -> Unit
        RoadObjectKind.TOLL -> {
            if (property(TollKind) == "Ferjeinnkrevingspunkt") return emptyList()
            if (property(TollStatus) == "Innkreving avsluttet") return emptyList()
            metering = meteringWay(property(TollDirection))
        }
        RoadObjectKind.WILDLIFE -> Unit
        RoadObjectKind.AVERAGE_SPEED -> return checkPieces(id, obj, property(AverageNumber), meteringWay(property(AverageDirection)))
        RoadObjectKind.PRIORITY_ROAD -> Unit
        RoadObjectKind.GIVE_WAY, RoadObjectKind.STOP, RoadObjectKind.PRIORITY_END -> {
            // Only a plate whose facing is known: one way along the road, or out from it to one side.
            when (val facing = property(PlateFacing)) {
                "Parallelt fra veg" -> side = plateSide(location) ?: return emptyList()
                else -> metering = when (facing) {
                    "Trafikk i metreringsretning" -> true
                    "Trafikk mot metreringsretning" -> false
                    else -> return emptyList()
                }
            }
        }
    }
    val sequenceWithMetering = sequenceRunsMetering(location)
    // A plate whose way cannot be told holds for nobody, rather than for both ways.
    if (metering != null && sequenceWithMetering == null && kind.plate != null) return emptyList()
    val travel = metering?.let { withMetering ->
        if (sequenceWithMetering == null) return@let Travel.BOTH
        if (withMetering == sequenceWithMetering) Travel.WITH else Travel.AGAINST
    } ?: Travel.BOTH
    val placements = (location?.get("stedfestinger") as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
    return placements.mapNotNull { placement ->
        val sequence = placement["veglenkesekvensid"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
        val point = placement["relativPosisjon"]?.jsonPrimitive?.doubleOrNull
        val from = point ?: placement["startposisjon"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
        val to = point ?: placement["sluttposisjon"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
        RoadObject(id, kind, sequence, minOf(from, to), maxOf(from, to), travel, side = side)
    }
}

/**
 * The side a plate stands on, against its link sequence's own direction, not the metering: checked on 2,035
 * plates and sign posts in Indre Fosen with their own position (2026-12-27), 2,033 of them on the side this
 * gives, all 41 on links metered against the link among them. Null for one on the middle or not told.
 */
private fun plateSide(location: JsonObject?): PlateSide? {
    val placement = (location?.get("stedfestinger") as? JsonArray)?.singleOrNull() as? JsonObject ?: return null
    return when (placement["sideposisjon"]?.jsonPrimitive?.content) {
        "H" -> PlateSide.RIGHT
        "V" -> PlateSide.LEFT
        else -> null
    }
}

private val Bumps = setOf(null, "Fartshump", "Fartsputer", "Opphøyd kryssområde")

/** One road segment of an average speed check: where it lies, its own metres and its place in the road's metering. */
private class CheckSegment(
    val sequence: Long,
    val from: Double,
    val to: Double,
    val meters: Double,
    val road: String,
    val part: Int,
    val subPart: Int,
    val fromMeter: Double,
    val toMeter: Double,
    val sequenceWithMetering: Boolean,
)

/**
 * An average speed check as its pieces, in the order they are driven. Its road segments are put in the
 * order of the road's metres (part, sub-part, metre), turned around for a check against the metering, and
 * each piece is given its own metres and where it starts in the check. Without its number, with a direction
 * not known, on more than one road, shorter than 500 m, or when the segments do not follow on from each
 * other (Rv 80 by Bodø, where the metres jump to a carriageway of its own), it is left out: no check is
 * better than one measured wrong.
 */
private fun checkPieces(id: Long, obj: JsonObject, number: String?, withMetering: Boolean?): List<RoadObject> {
    if (number.isNullOrBlank() || withMetering == null) return emptyList()
    val segments = (obj["vegsegmenter"] as? JsonArray)?.map { element ->
        (element as? JsonObject)?.let(::checkSegment) ?: return emptyList()
    }.orEmpty()
    if (segments.isEmpty() || segments.map { it.road }.toSet().size != 1) return emptyList()
    val ordered = segments.sortedWith(compareBy({ it.part }, { it.subPart }, { it.fromMeter }))
    for ((a, b) in ordered.zipWithNext()) {
        val followsOn = if (a.part == b.part && a.subPart == b.subPart) {
            abs(b.fromMeter - a.toMeter) <= ChainSlackMeters
        } else {
            b.fromMeter <= ChainSlackMeters
        }
        if (!followsOn) return emptyList()
    }
    val length = segments.sumOf { it.meters }
    if (length < MinAverageMeters) return emptyList()
    val cameras = linkedCameras(obj)
    var start = 0.0
    return (if (withMetering) ordered else ordered.asReversed()).map { segment ->
        val travel = if (withMetering == segment.sequenceWithMetering) Travel.WITH else Travel.AGAINST
        RoadObject(
            id, RoadObjectKind.AVERAGE_SPEED, segment.sequence, minOf(segment.from, segment.to), maxOf(segment.from, segment.to),
            travel, length, startMeters = start, pieceMeters = segment.meters, cameras = cameras,
        ).also { start += segment.meters }
    }
}

private fun checkSegment(segment: JsonObject): CheckSegment? {
    val reference = segment["vegsystemreferanse"] as? JsonObject ?: return null
    val system = reference["vegsystem"] as? JsonObject
    val part = reference["strekning"] as? JsonObject ?: return null
    val road = listOf("vegkategori", "fase", "nummer").joinToString(" ") { system?.get(it)?.jsonPrimitive?.content.orEmpty() }
    return CheckSegment(
        sequence = segment["veglenkesekvensid"]?.jsonPrimitive?.longOrNull ?: return null,
        from = segment["startposisjon"]?.jsonPrimitive?.doubleOrNull ?: return null,
        to = segment["sluttposisjon"]?.jsonPrimitive?.doubleOrNull ?: return null,
        meters = segment["lengde"]?.jsonPrimitive?.doubleOrNull?.takeIf { it >= 0 } ?: return null,
        road = road,
        part = part["strekning"]?.jsonPrimitive?.intOrNull ?: return null,
        subPart = part["delstrekning"]?.jsonPrimitive?.intOrNull ?: return null,
        fromMeter = part["fra_meter"]?.jsonPrimitive?.doubleOrNull ?: return null,
        toMeter = part["til_meter"]?.jsonPrimitive?.doubleOrNull ?: return null,
        sequenceWithMetering = when (part["retning"]?.jsonPrimitive?.content) {
            "MED" -> true
            "MOT" -> false
            else -> return null
        },
    )
}

/** The speed cameras NVDB links to a check, as its children of type 162 (34 of 88 checks, 2026-12-25). */
private fun linkedCameras(obj: JsonObject): List<Long> {
    val children = ((obj["relasjoner"] as? JsonObject)?.get("barn") as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
    return children
        .filter { ((it["type"] as? JsonObject)?.get("id"))?.jsonPrimitive?.intOrNull == CameraType }
        .flatMap { (it["vegobjekter"] as? JsonArray)?.mapNotNull { id -> id.jsonPrimitive.longOrNull }.orEmpty() }
}

/** "Med metreringsretning" (camera) or "Med metrering" (toll) is true, "Mot …" false, both ways null. */
private fun meteringWay(value: String?): Boolean? = when {
    value == null -> null
    value.startsWith("Med") -> true
    value.startsWith("Mot") -> false
    else -> null
}

/**
 * Whether the sequence the object lies on runs the road's metering way, from its road reference. Checked on
 * E18 Mosseveien and at Svartskog: both sequences run north towards Oslo, are marked MOT, and the cameras
 * named "mot Oslo" control against the metering, those named "mot Moss" with it. Null when the references disagree or say nothing.
 */
private fun sequenceRunsMetering(location: JsonObject?): Boolean? {
    val references = (location?.get("vegsystemreferanser") as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
    val ways = references.mapNotNull { reference ->
        ((reference["strekning"] as? JsonObject)?.get("retning"))?.jsonPrimitive?.content
    }.toSet()
    return when (ways.singleOrNull()) {
        "MED" -> true
        "MOT" -> false
        else -> null
    }
}

/** The tile file's format, so a change can be recognised and the tile fetched again. */
private const val ObjectTileFormat = "O5"

/**
 * First line `O5;fetch time`, then one object a line, split by tabs: id, kind, sequence, from, to, travel,
 * length, start and piece metres (`-` when none), the linked cameras (`-`, or ids split by commas), a
 * plate's side (`-`, `R` or `L`) and whether it is an advance sign (`A`, or `-`).
 */
internal fun encodeObjectTile(fetchedAt: Long, objects: List<RoadObject>): String = buildString {
    append(ObjectTileFormat).append(';').append(fetchedAt).append('\n')
    objects.forEach {
        listOf(
            it.id.toString(), it.kind.name, it.sequence.toString(), it.from.toString(), it.to.toString(),
            it.travel.name.first().toString(), it.lengthMeters?.toString() ?: "-",
            it.startMeters?.toString() ?: "-", it.pieceMeters?.toString() ?: "-",
            it.cameras.ifEmpty { null }?.joinToString(",") ?: "-",
            it.side?.name?.first()?.toString() ?: "-",
            if (it.advance) "A" else "-",
        ).joinTo(this, "\t")
        append('\n')
    }
}

/** The fetch time and objects of a tile file, or null if any of it is damaged or of an unknown format. */
internal fun decodeObjectTile(lines: List<String>): Pair<Long, List<RoadObject>>? {
    val (version, fetchedAt) = lines.firstOrNull()?.split(';')?.takeIf { it.size == 2 } ?: return null
    if (version != ObjectTileFormat) return null
    val time = fetchedAt.toLongOrNull() ?: return null
    val objects = lines.drop(1).filter { it.isNotBlank() }.map { row ->
        val f = row.split('\t')
        if (f.size != 12) return null
        val (length, start, piece) = f.subList(6, 9).map { if (it == "-") null else it.toDoubleOrNull() ?: return null }
        RoadObject(
            id = f[0].toLongOrNull() ?: return null,
            kind = RoadObjectKind.entries.find { it.name == f[1] } ?: return null,
            sequence = f[2].toLongOrNull() ?: return null,
            from = f[3].toDoubleOrNull() ?: return null,
            to = f[4].toDoubleOrNull() ?: return null,
            travel = Travel.entries.find { it.name.first().toString() == f[5] } ?: return null,
            lengthMeters = length,
            startMeters = start,
            pieceMeters = piece,
            cameras = if (f[9] == "-") emptyList() else f[9].split(',').map { it.toLongOrNull() ?: return null },
            side = if (f[10] == "-") null else PlateSide.entries.find { it.name.first().toString() == f[10] } ?: return null,
            advance = when (f[11]) {
                "A" -> true
                "-" -> false
                else -> return null
            },
        )
    }
    return time to objects
}
