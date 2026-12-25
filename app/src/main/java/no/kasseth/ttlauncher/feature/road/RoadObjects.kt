package no.kasseth.ttlauncher.feature.road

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

/** The kinds alerted, with their NVDB object type. */
enum class RoadObjectKind(val nvdbType: Int) {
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
}

/**
 * One object, placed on road link sequence [sequence] from relative position [from] to [to] (the same for
 * a point). [travel] is the way it holds along the sequence, such as a camera's direction of control:
 * [Travel.WITH] in the sequence's own direction. Most objects on a divided road are placed on its centre
 * line, which the road links know as [RoadLink.parent]. [lengthMeters] is the whole object's length
 * along the road, over all its placements, for an average speed check.
 */
data class RoadObject(
    val id: Long,
    val kind: RoadObjectKind,
    val sequence: Long,
    val from: Double,
    val to: Double,
    val travel: Travel = Travel.BOTH,
    val lengthMeters: Double? = null,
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

/** Shorter average speed checks are pieces of one, as in the Eiksund tunnel, and are left out. */
private const val MinAverageMeters = 500.0

/** One page of a tile's objects of [kind] for motor traffic; [start] is the token from the previous page. */
fun roadObjectsUrl(kind: RoadObjectKind, tile: Tile, start: String? = null): String = buildString {
    append(NvdbBase).append("/vegobjekter/api/v4/vegobjekter/").append(kind.nvdbType)
    append("?kartutsnitt=").append(tile.bbox())
    append("&srid=4326&inkluder=egenskaper,lokasjon&trafikantgruppe=K&antall=").append(NvdbPageSize)
    if (start != null) append("&start=").append(java.net.URLEncoder.encode(start, "UTF-8"))
}

/** [next] is the start token of the next page, or null on the last page. */
data class RoadObjectPage(val objects: List<RoadObject>, val next: String?)

private val json = Json { ignoreUnknownKeys = true }

/** Null when the answer is not what NVDB sends. An object placed on several sequences gives one each. */
fun parseRoadObjectPage(kind: RoadObjectKind, text: String): RoadObjectPage? = try {
    val root = json.parseToJsonElement(text).jsonObject
    val objects = root["objekter"]?.jsonArray ?: JsonArray(emptyList())
    val parsed = objects.flatMap { element -> (element as? JsonObject)?.let { parseObject(kind, it) }.orEmpty() }
    val meta = root["metadata"]?.jsonObject
    val returned = meta?.get("returnert")?.jsonPrimitive?.intOrNull ?: objects.size
    val pageSize = meta?.get("sidestørrelse")?.jsonPrimitive?.intOrNull ?: NvdbPageSize
    val next = meta?.get("neste")?.jsonObject?.get("start")?.jsonPrimitive?.content
    RoadObjectPage(parsed, if (returned > 0 && returned >= pageSize) next else null)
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
    var length: Double? = null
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
        RoadObjectKind.AVERAGE_SPEED -> {
            // Pieces without the check's number are not a check of their own.
            if (property(AverageNumber).isNullOrBlank()) return emptyList()
            metering = meteringWay(property(AverageDirection))
            length = averageLength(location)?.takeIf { it >= MinAverageMeters } ?: return emptyList()
        }
    }
    val travel = metering?.let { withMetering ->
        val sequenceWithMetering = sequenceRunsMetering(location) ?: return@let Travel.BOTH
        if (withMetering == sequenceWithMetering) Travel.WITH else Travel.AGAINST
    } ?: Travel.BOTH
    val placements = (location?.get("stedfestinger") as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
    return placements.mapNotNull { placement ->
        val sequence = placement["veglenkesekvensid"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
        val point = placement["relativPosisjon"]?.jsonPrimitive?.doubleOrNull
        val from = point ?: placement["startposisjon"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
        val to = point ?: placement["sluttposisjon"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
        RoadObject(id, kind, sequence, minOf(from, to), maxOf(from, to), travel, length)
    }
}

private val Bumps = setOf(null, "Fartshump", "Fartsputer", "Opphøyd kryssområde")

/**
 * An average speed check's length, from its road references: the metres from and to on each part of the
 * road it covers (Norvikmyra-Mølnåsen on Rv 83: 272.9 + 3,236.1 = 3,509 m). Null without them.
 */
private fun averageLength(location: JsonObject?): Double? {
    val references = (location?.get("vegsystemreferanser") as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
    if (references.isEmpty()) return null
    return references.sumOf { reference ->
        val part = reference["strekning"] as? JsonObject ?: return null
        val from = part["fra_meter"]?.jsonPrimitive?.doubleOrNull ?: return null
        val to = part["til_meter"]?.jsonPrimitive?.doubleOrNull ?: return null
        kotlin.math.abs(to - from)
    }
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
private const val ObjectTileFormat = "O2"

/**
 * First line `O2;fetch time`, then one object a line, split by tabs: id, kind, sequence, from, to, travel
 * and length (`-` when none).
 */
internal fun encodeObjectTile(fetchedAt: Long, objects: List<RoadObject>): String = buildString {
    append(ObjectTileFormat).append(';').append(fetchedAt).append('\n')
    objects.forEach {
        listOf(
            it.id.toString(), it.kind.name, it.sequence.toString(), it.from.toString(), it.to.toString(),
            it.travel.name.first().toString(), it.lengthMeters?.toString() ?: "-",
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
        if (f.size != 7) return null
        RoadObject(
            id = f[0].toLongOrNull() ?: return null,
            kind = RoadObjectKind.entries.find { it.name == f[1] } ?: return null,
            sequence = f[2].toLongOrNull() ?: return null,
            from = f[3].toDoubleOrNull() ?: return null,
            to = f[4].toDoubleOrNull() ?: return null,
            travel = Travel.entries.find { it.name.first().toString() == f[5] } ?: return null,
            lengthMeters = if (f[6] == "-") null else f[6].toDoubleOrNull() ?: return null,
        )
    }
    return time to objects
}
