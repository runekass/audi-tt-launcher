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
import no.kasseth.ttlauncher.feature.speed.GeoPoint
import no.kasseth.ttlauncher.feature.speed.NvdbBase
import no.kasseth.ttlauncher.feature.speed.Tile
import no.kasseth.ttlauncher.feature.speed.Travel
import no.kasseth.ttlauncher.feature.speed.parseWkt

/*
 * NVDB's road network, "vegnett", in segments: the links a car can drive on and the nodes that join them.
 * Checked against a real answer for a tile at Mastemyr (2026-12-25): 3,130 segments in four pages of
 * 1,000, about 600 KB compressed. Only a tile's corners are sent, never the car's position.
 */

/** The largest page the road network returns (its metadata says sidestørrelse 1000). */
const val RoadPageSize = 1000

/** One page of a tile's road network for motor traffic; [start] is the token from the previous page. */
fun roadNetworkUrl(tile: Tile, start: String? = null): String = buildString {
    append(NvdbBase).append("/vegnett/api/v4/veglenkesekvenser/segmentert")
    append("?kartutsnitt=").append(tile.bbox())
    append("&srid=4326&trafikantgruppe=K&antall=").append(RoadPageSize)
    if (start != null) append("&start=").append(java.net.URLEncoder.encode(start, "UTF-8"))
}

/** [next] is the start token of the next page, or null on the last page. */
data class RoadPage(val links: List<RoadLink>, val next: String?)

private val json = Json { ignoreUnknownKeys = true }

/**
 * Null when the answer is not what NVDB sends. On a divided road NVDB has both the centre line
 * ("Vegtrase") and each carriageway ("Kjørebane"); only the carriageways are kept, since that is where the
 * car is, and each carries [RoadLink.parent], its place on the centre line.
 */
fun parseRoadPage(text: String): RoadPage? = try {
    val root = json.parseToJsonElement(text).jsonObject
    val objects = root["objekter"]?.jsonArray ?: JsonArray(emptyList())
    val links = objects.mapNotNull { (it as? JsonObject)?.let(::parseLink) }
    val meta = root["metadata"]?.jsonObject
    val returned = meta?.get("returnert")?.jsonPrimitive?.intOrNull ?: objects.size
    val pageSize = meta?.get("sidestørrelse")?.jsonPrimitive?.intOrNull ?: RoadPageSize
    val next = meta?.get("neste")?.jsonObject?.get("start")?.jsonPrimitive?.content
    RoadPage(links, if (returned > 0 && returned >= pageSize) next else null)
} catch (_: Exception) {
    null
}

private fun parseLink(obj: JsonObject): RoadLink? {
    fun text(name: String) = obj[name]?.jsonPrimitive?.content
    if (text("detaljnivå") == "Vegtrase") return null
    val id = text("referanse") ?: return null
    val sequence = obj["veglenkesekvensid"]?.jsonPrimitive?.longOrNull ?: return null
    val from = obj["startposisjon"]?.jsonPrimitive?.doubleOrNull ?: return null
    val to = obj["sluttposisjon"]?.jsonPrimitive?.doubleOrNull ?: return null
    val startNode = text("startnode") ?: return null
    val endNode = text("sluttnode") ?: return null
    val wkt = (obj["geometri"] as? JsonObject)?.get("wkt")?.jsonPrimitive?.content ?: return null
    // A segment is one line; a multi-line one is joined in order.
    val points = parseWkt(wkt).flatten()
    if (points.size < 2) return null
    val system = ((obj["vegsystemreferanse"] as? JsonObject)?.get("vegsystem") as? JsonObject)
    val category = when (system?.get("vegkategori")?.jsonPrimitive?.content) {
        "E" -> RoadCategory.E
        "R" -> RoadCategory.R
        "F" -> RoadCategory.F
        "K" -> RoadCategory.K
        else -> RoadCategory.OTHER
    }
    val number = system?.get("nummer")?.jsonPrimitive?.intOrNull
    val road = number?.let {
        when (category) {
            RoadCategory.E -> "E$it"
            RoadCategory.R -> "Rv $it"
            RoadCategory.F -> "Fv $it"
            else -> null
        }
    }
    val street = ((obj["adresse"] as? JsonObject)?.get("navn"))?.jsonPrimitive?.content
    val kind = when (text("typeVeg_sosi")) {
        // The four values seen at Mastemyr; any other kind of road is kept as OTHER.
        "enkelBilveg", "kanalisertVeg" -> LinkKind.ROAD
        "rampe" -> LinkKind.RAMP
        "rundkjøring" -> LinkKind.ROUNDABOUT
        else -> LinkKind.OTHER
    }
    val parent = (obj["superstedfesting"] as? JsonObject)?.let { placement ->
        val parentSequence = placement["veglenkesekvensid"]?.jsonPrimitive?.longOrNull ?: return@let null
        val parentFrom = placement["startposisjon"]?.jsonPrimitive?.doubleOrNull ?: return@let null
        val parentTo = placement["sluttposisjon"]?.jsonPrimitive?.doubleOrNull ?: return@let null
        val way = placement["retning"]?.jsonPrimitive?.content
        if (way != "MED" && way != "MOT") return@let null
        ParentPlacement(parentSequence, parentFrom, parentTo, with = way == "MED")
    }
    val lanes = if (parent != null) {
        ((obj["superstedfesting"] as? JsonObject)?.get("kjørefelt") as? JsonArray)
    } else {
        obj["feltoversikt"] as? JsonArray
    }?.map { it.jsonPrimitive.content }.orEmpty()
    val travel = travelOfLanes(lanes, with = parent?.with ?: true)
    val section = parseSection(obj, category, number)
    return RoadLink(id, sequence, from, to, startNode, endNode, kind, category, road, street, points, parent, travel, section)
}

/** The road reference of a road in use, without arms; null for anything else. */
private fun parseSection(obj: JsonObject, category: RoadCategory, number: Int?): RoadSection? {
    if (category == RoadCategory.OTHER || number == null) return null
    val reference = obj["vegsystemreferanse"] as? JsonObject ?: return null
    val system = reference["vegsystem"] as? JsonObject ?: return null
    if (system["fase"]?.jsonPrimitive?.content != "V") return null
    val part = reference["strekning"] as? JsonObject ?: return null
    if (part["arm"]?.jsonPrimitive?.content != "false") return null
    val metering = when (part["retning"]?.jsonPrimitive?.content) {
        "MED" -> true
        "MOT" -> false
        else -> return null
    }
    return RoadSection(
        road = roadReferenceName(category, number),
        county = obj["fylke"]?.jsonPrimitive?.intOrNull,
        section = part["strekning"]?.jsonPrimitive?.intOrNull ?: return null,
        subsection = part["delstrekning"]?.jsonPrimitive?.intOrNull ?: return null,
        fromMeter = part["fra_meter"]?.jsonPrimitive?.doubleOrNull ?: return null,
        toMeter = part["til_meter"]?.jsonPrimitive?.doubleOrNull ?: return null,
        metering = metering,
    )
}

/** NVDB's name for a road in a road reference: "EV6", "RV13", "FV715", "KV8270". */
fun roadReferenceName(category: RoadCategory, number: Int): String = when (category) {
    RoadCategory.E -> "EV$number"
    RoadCategory.R -> "RV$number"
    RoadCategory.F -> "FV$number"
    RoadCategory.K -> "KV$number"
    RoadCategory.OTHER -> "PV$number"
}

/**
 * One-way when every lane has the same parity: odd lanes run in the metering direction, even lanes against
 * it, as for the speed limits. [with] is whether the points run the metering way. On E6 at Mastemyr the
 * east carriageway has lanes 1 and 3 and its points run north, as traffic on the right does.
 */
internal fun travelOfLanes(lanes: List<String>, with: Boolean): Travel {
    if (lanes.isEmpty()) return Travel.BOTH
    val parities = lanes.map { lane -> lane.takeWhile(Char::isDigit).toIntOrNull()?.rem(2) ?: return Travel.BOTH }.toSet()
    val odd = when (parities.singleOrNull()) {
        1 -> true
        0 -> false
        else -> return Travel.BOTH
    }
    return if (odd == with) Travel.WITH else Travel.AGAINST
}

/** The tile file's format, so a change can be recognised and the tile fetched again. */
private const val RoadTileFormat = "R2"

/** The format before the road reference was kept: still read, but fetched again when there is a network. */
private const val OldRoadTileFormat = "R1"

/**
 * First line `R2;fetch time`, then one link a line, fields split by tabs since street names can hold
 * anything else: id, sequence, from, to, start node, end node, kind, category, road, street, parent
 * (`sequence from to W|A` or `-`), travel (B, W or A), points `lat lon,lat lon,...` and the road reference
 * (`road county section subsection from to M|O`, county `-` when unknown, or `-`). Empty road and street are `-`.
 * The old format `R1` has no road reference.
 */
internal fun encodeRoadTile(fetchedAt: Long, links: List<RoadLink>): String = buildString {
    append(RoadTileFormat).append(';').append(fetchedAt).append('\n')
    links.forEach { link ->
        val parent = link.parent?.let { "${it.sequence} ${it.from} ${it.to} ${if (it.with) 'W' else 'A'}" } ?: "-"
        val section = link.section?.let {
            "${it.road} ${it.county ?: "-"} ${it.section} ${it.subsection} ${it.fromMeter} ${it.toMeter} ${if (it.metering) 'M' else 'O'}"
        } ?: "-"
        listOf(
            link.id, link.sequence.toString(), link.from.toString(), link.to.toString(), link.startNode, link.endNode,
            link.kind.name, link.category.name, link.road.clean(), link.street.clean(), parent,
            link.travel.name.first().toString(),
            link.points.joinToString(",") { "${it.lat} ${it.lon}" },
            section,
        ).joinTo(this, "\t")
        append('\n')
    }
}

/** A tile file read back. [current] is false for the old format, which lacks the road reference. */
data class DecodedRoadTile(val fetchedAt: Long, val links: List<RoadLink>, val current: Boolean)

private fun String?.clean() = this?.replace('\t', ' ')?.replace('\n', ' ')?.ifBlank { null } ?: "-"

/** The fetch time and links of a tile file, or null if any of it is damaged or of an unknown format. */
internal fun decodeRoadTile(lines: List<String>): DecodedRoadTile? {
    val (version, fetchedAt) = lines.firstOrNull()?.split(';')?.takeIf { it.size == 2 } ?: return null
    val fields = when (version) {
        RoadTileFormat -> 14
        OldRoadTileFormat -> 13
        else -> return null
    }
    val time = fetchedAt.toLongOrNull() ?: return null
    val links = lines.drop(1).filter { it.isNotBlank() }.map { row ->
        val f = row.split('\t')
        if (f.size != fields) return null
        val section = if (fields == 13 || f[13] == "-") null else {
            val s = f[13].split(' ').takeIf { it.size == 7 } ?: return null
            RoadSection(
                road = s[0],
                county = if (s[1] == "-") null else s[1].toIntOrNull() ?: return null,
                section = s[2].toIntOrNull() ?: return null,
                subsection = s[3].toIntOrNull() ?: return null,
                fromMeter = s[4].toDoubleOrNull() ?: return null,
                toMeter = s[5].toDoubleOrNull() ?: return null,
                metering = when (s[6]) {
                    "M" -> true
                    "O" -> false
                    else -> return null
                },
            )
        }
        val parent = if (f[10] == "-") null else {
            val p = f[10].split(' ').takeIf { it.size == 4 } ?: return null
            ParentPlacement(
                p[0].toLongOrNull() ?: return null,
                p[1].toDoubleOrNull() ?: return null,
                p[2].toDoubleOrNull() ?: return null,
                with = p[3] == "W",
            )
        }
        val travel = Travel.entries.find { it.name.first().toString() == f[11] } ?: return null
        val points = f[12].split(',').map { point ->
            val (lat, lon) = point.split(' ').takeIf { it.size == 2 } ?: return null
            GeoPoint(lat.toDoubleOrNull() ?: return null, lon.toDoubleOrNull() ?: return null)
        }
        if (points.size < 2) return null
        RoadLink(
            id = f[0],
            sequence = f[1].toLongOrNull() ?: return null,
            from = f[2].toDoubleOrNull() ?: return null,
            to = f[3].toDoubleOrNull() ?: return null,
            startNode = f[4],
            endNode = f[5],
            kind = LinkKind.entries.find { it.name == f[6] } ?: return null,
            category = RoadCategory.entries.find { it.name == f[7] } ?: return null,
            road = f[8].takeUnless { it == "-" },
            street = f[9].takeUnless { it == "-" },
            points = points,
            parent = parent,
            travel = travel,
            section = section,
        )
    }
    return DecodedRoadTile(time, links, current = version == RoadTileFormat)
}
