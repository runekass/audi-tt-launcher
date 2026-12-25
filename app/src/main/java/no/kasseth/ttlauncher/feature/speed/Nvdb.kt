package no.kasseth.ttlauncher.feature.speed

import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/*
 * Speed limits from NVDB, Statens vegvesen's road database (NLOD licence, no key). Object type 105,
 * "Fartsgrense", for motor traffic. Only a tile's corners are sent, never the car's own position.
 */

const val NvdbBase = "https://nvdbapiles.atlas.vegvesen.no"

/** NVDB asks every client to name itself. A generic name: nothing about the user. */
const val NvdbClient = "TTLauncher"

/** Property id of the limit in km/h on object type 105. */
private const val LimitProperty = 2021

/** Object type 721, "Fartsgrense, variabel", and its properties. */
private const val VariableType = 721
private const val VariableLimitProperty = 7023
private const val VariableKindProperty = 7016
private const val WeekdayProperty = 9401
private const val DateFromProperty = 7019
private const val DateToProperty = 7022
private const val TimeFromProperty = 7017
private const val TimeToProperty = 7018

/** The largest page NVDB returns. */
const val NvdbPageSize = 800

private const val EarthRadius = 6_371_000.0
private const val TileLat = 0.02
private const val TileLon = 0.04

data class GeoPoint(val lat: Double, val lon: Double)

/**
 * Which way a limit holds. [WITH] is travel in the order of the line's points, [AGAINST] the other way.
 * Most limits hold both ways; a road whose two directions differ has one stretch for each.
 */
enum class Travel { BOTH, WITH, AGAINST }

/**
 * One stretch of road with one limit. Long stretches cross several tiles and come with each of them.
 * A [rule] makes it a variable limit, type 721, that holds only at the times the rule gives. [placements]
 * are where NVDB places it on the road network, for finding the limit along the road ahead.
 */
data class LimitStretch(
    val id: Long,
    val kmh: Int,
    val lines: List<List<GeoPoint>>,
    val travel: Travel = Travel.BOTH,
    val rule: VariableRule? = null,
    val placements: List<LimitPlacement> = emptyList(),
)

/**
 * A limit on road link sequence [sequence] from relative position [from] to [to], lowest first. [travel] is
 * the way it holds along the sequence, from its lanes: odd lanes run with the sequence, even against it.
 */
data class LimitPlacement(val sequence: Long, val from: Double, val to: Double, val travel: Travel = Travel.BOTH)

/** 0.02° latitude by 0.04° longitude: about 2.2 km each way in southern Norway, 1.5 km wide in Finnmark. */
data class Tile(val row: Int, val col: Int) {
    val south get() = row * TileLat
    val west get() = col * TileLon

    /** west,south,east,north, as NVDB's kartutsnitt wants it. */
    fun bbox(): String = String.format(Locale.ROOT, "%.4f,%.4f,%.4f,%.4f", west, south, west + TileLon, south + TileLat)

    companion object {
        fun of(lat: Double, lon: Double) = Tile(floor(lat / TileLat).toInt(), floor(lon / TileLon).toInt())

        /** The tile under the position and any tile within [marginMeters] of it, so the next one is ready in time. */
        fun near(lat: Double, lon: Double, marginMeters: Double): Set<Tile> {
            val dLat = marginMeters / EarthRadius * 180 / PI
            val dLon = dLat / cos(lat * PI / 180).coerceAtLeast(0.1)
            return buildSet {
                for (la in listOf(lat - dLat, lat, lat + dLat)) {
                    for (lo in listOf(lon - dLon, lon, lon + dLon)) add(of(la, lo))
                }
            }
        }
    }
}

/** One page of a tile's limits for motor traffic; [start] is the token from the previous page. */
fun limitsUrl(tile: Tile, start: String? = null): String = objectsUrl(105, tile, start)

/** The same for the variable limits, type 721. */
fun variableLimitsUrl(tile: Tile, start: String? = null): String = objectsUrl(VariableType, tile, start)

private fun objectsUrl(type: Int, tile: Tile, start: String?): String = buildString {
    append(NvdbBase).append("/vegobjekter/api/v4/vegobjekter/").append(type)
    append("?kartutsnitt=").append(tile.bbox())
    append("&srid=4326&inkluder=egenskaper,geometri,lokasjon&trafikantgruppe=K&antall=").append(NvdbPageSize)
    if (start != null) append("&start=").append(java.net.URLEncoder.encode(start, "UTF-8"))
}

/** [next] is the start token of the next page, or null on the last page. */
data class LimitsPage(val stretches: List<LimitStretch>, val next: String?)

private val json = Json { ignoreUnknownKeys = true }

/** Null when the answer is not what NVDB sends, so nothing half-read is ever used. */
fun parseLimitsPage(text: String): LimitsPage? = parsePage(text, variable = false)

/** A page of type 721; every stretch carries its [LimitStretch.rule]. */
fun parseVariableLimitsPage(text: String): LimitsPage? = parsePage(text, variable = true)

private fun parsePage(text: String, variable: Boolean): LimitsPage? = try {
    val root = json.parseToJsonElement(text).jsonObject
    val objects = root["objekter"]?.jsonArray ?: JsonArray(emptyList())
    val stretches = objects.mapNotNull { element ->
        val obj = element as? JsonObject ?: return@mapNotNull null
        val id = obj["id"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
        val properties = obj["egenskaper"]?.jsonArray?.mapNotNull { it as? JsonObject }.orEmpty()
        fun property(id: Int) = properties.firstOrNull { it["id"]?.jsonPrimitive?.intOrNull == id }?.get("verdi")?.jsonPrimitive
        val kmh = property(if (variable) VariableLimitProperty else LimitProperty)?.intOrNull ?: return@mapNotNull null
        val rule = if (variable) {
            VariableRule.fromNvdb(
                kind = VariableKind.fromNvdb(property(VariableKindProperty)?.content),
                weekday = property(WeekdayProperty)?.content,
                dateFrom = property(DateFromProperty)?.content,
                dateTo = property(DateToProperty)?.content,
                timeFrom = property(TimeFromProperty)?.content,
                timeTo = property(TimeToProperty)?.content,
            )
        } else {
            null
        }
        val wkt = obj["geometri"]?.jsonObject?.get("wkt")?.jsonPrimitive?.content ?: return@mapNotNull null
        val lines = parseWkt(wkt).filter { it.size >= 2 }
        val location = obj["lokasjon"] as? JsonObject
        val travel = travelOf(location)
        if (kmh <= 0 || lines.isEmpty()) null else LimitStretch(id, kmh, lines, travel, rule, placementsOf(location))
    }
    val meta = root["metadata"]?.jsonObject
    val returned = meta?.get("returnert")?.jsonPrimitive?.intOrNull ?: objects.size
    val pageSize = meta?.get("sidestørrelse")?.jsonPrimitive?.intOrNull ?: NvdbPageSize
    val next = meta?.get("neste")?.jsonObject?.get("start")?.jsonPrimitive?.content
    LimitsPage(stretches, if (returned > 0 && returned >= pageSize) next else null)
} catch (_: Exception) {
    null
}

/**
 * Which way the limit holds, from where NVDB places it. Only a placement on certain lanes makes it
 * one-way: odd lanes run in the road link's direction, even lanes against it. The geometry runs with the
 * link when placed MED and against it when placed MOT (seen on E18 at Mastemyr). To be sure, it must be
 * one link, one placement direction and lanes all odd or all even. Anything else holds both ways.
 */
internal fun travelOf(location: JsonObject?): Travel {
    val placements = (location?.get("stedfestinger") as? JsonArray)?.mapNotNull { it as? JsonObject }
    if (placements.isNullOrEmpty()) return Travel.BOTH
    val links = placements.map { it["veglenkesekvensid"]?.jsonPrimitive?.longOrNull }.toSet()
    if (links.size != 1 || links.first() == null) return Travel.BOTH
    val way = placements.map { it["retning"]?.jsonPrimitive?.content }.toSet().singleOrNull()
    if (way != "MED" && way != "MOT") return Travel.BOTH
    val lanes = placements.flatMap { placement ->
        (placement["kjørefelt"] as? JsonArray)?.map { it.jsonPrimitive.content }.orEmpty().ifEmpty { return Travel.BOTH }
    }
    val parities = lanes.map { lane -> lane.takeWhile(Char::isDigit).toIntOrNull()?.rem(2) ?: return Travel.BOTH }.toSet()
    val withLink = when (parities.singleOrNull()) {
        1 -> true
        0 -> false
        else -> return Travel.BOTH
    }
    return if (withLink == (way == "MED")) Travel.WITH else Travel.AGAINST
}

/**
 * Where a limit lies on the road network. A placement whose numbers are missing is left out; one without
 * lanes, or with lanes both ways or of no number, holds both ways.
 */
internal fun placementsOf(location: JsonObject?): List<LimitPlacement> {
    val placements = (location?.get("stedfestinger") as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
    return placements.mapNotNull { placement ->
        val sequence = placement["veglenkesekvensid"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
        val from = placement["startposisjon"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
        val to = placement["sluttposisjon"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
        val lanes = (placement["kjørefelt"] as? JsonArray)?.map { it.jsonPrimitive.content }.orEmpty()
        val parities = lanes.map { lane -> lane.takeWhile(Char::isDigit).toIntOrNull()?.rem(2) }.toSet()
        val travel = when {
            lanes.isEmpty() -> Travel.BOTH
            parities == setOf(1) -> Travel.WITH
            parities == setOf(0) -> Travel.AGAINST
            else -> Travel.BOTH
        }
        LimitPlacement(sequence, minOf(from, to), maxOf(from, to), travel)
    }
}

/**
 * LINESTRING and MULTILINESTRING, with or without Z. NVDB's WGS 84 puts latitude first.
 * Anything else gives no lines.
 */
fun parseWkt(wkt: String): List<List<GeoPoint>> {
    val text = wkt.trim()
    val upper = text.uppercase(Locale.ROOT)
    if (!upper.startsWith("LINESTRING") && !upper.startsWith("MULTILINESTRING")) return emptyList()
    val body = text.substringAfter('(', "").substringBeforeLast(')', "")
    val parts = if (upper.startsWith("MULTI")) {
        Regex("""\(([^()]*)\)""").findAll(body).map { it.groupValues[1] }.toList()
    } else {
        listOf(body)
    }
    return parts.map { part ->
        part.split(',').mapNotNull { point ->
            val numbers = point.trim().split(Regex("\\s+"))
            val lat = numbers.getOrNull(0)?.toDoubleOrNull()
            val lon = numbers.getOrNull(1)?.toDoubleOrNull()
            if (lat == null || lon == null) null else GeoPoint(lat, lon)
        }
    }
}
