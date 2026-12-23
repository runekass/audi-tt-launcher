package no.kasseth.ttlauncher.feature.speed

import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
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

/** The largest page NVDB returns. */
const val NvdbPageSize = 800

private const val EarthRadius = 6_371_000.0
private const val TileLat = 0.02
private const val TileLon = 0.04

data class GeoPoint(val lat: Double, val lon: Double)

/** One stretch of road with one limit. Long stretches cross several tiles and come with each of them. */
data class LimitStretch(val id: Long, val kmh: Int, val lines: List<List<GeoPoint>>)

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
fun limitsUrl(tile: Tile, start: String? = null): String = buildString {
    append(NvdbBase).append("/vegobjekter/api/v4/vegobjekter/105")
    append("?kartutsnitt=").append(tile.bbox())
    append("&srid=4326&inkluder=egenskaper,geometri&trafikantgruppe=K&antall=").append(NvdbPageSize)
    if (start != null) append("&start=").append(java.net.URLEncoder.encode(start, "UTF-8"))
}

/** [next] is the start token of the next page, or null on the last page. */
data class LimitsPage(val stretches: List<LimitStretch>, val next: String?)

private val json = Json { ignoreUnknownKeys = true }

/** Null when the answer is not what NVDB sends, so nothing half-read is ever used. */
fun parseLimitsPage(text: String): LimitsPage? = try {
    val root = json.parseToJsonElement(text).jsonObject
    val objects = root["objekter"]?.jsonArray ?: JsonArray(emptyList())
    val stretches = objects.mapNotNull { element ->
        val obj = element as? JsonObject ?: return@mapNotNull null
        val id = obj["id"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
        val kmh = obj["egenskaper"]?.jsonArray
            ?.map { it.jsonObject }
            ?.firstOrNull { it["id"]?.jsonPrimitive?.intOrNull == LimitProperty }
            ?.get("verdi")?.jsonPrimitive?.intOrNull
            ?: return@mapNotNull null
        val wkt = obj["geometri"]?.jsonObject?.get("wkt")?.jsonPrimitive?.content ?: return@mapNotNull null
        val lines = parseWkt(wkt).filter { it.size >= 2 }
        if (kmh <= 0 || lines.isEmpty()) null else LimitStretch(id, kmh, lines)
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
