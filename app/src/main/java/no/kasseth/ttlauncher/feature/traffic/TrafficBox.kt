package no.kasseth.ttlauncher.feature.traffic

import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

/** The box must reach at least this far from the car every way, so 20 km ahead is covered until the next fetch. */
const val BoxReachMeters = 35_000.0

/** The box's half size, measured where a degree of longitude is shortest, so it holds across the whole box. */
const val BoxHalfMeters = 50_000.0

/**
 * The centre is rounded to this many degrees, about 5.6 km north–south and 2–5 km east–west, so the car's
 * own position is never sent: only a box of about 100 km around a rounded point.
 */
private const val CentreStepLat = 0.05
private const val CentreStepLon = 0.1

private const val MetersPerDegree = 6_371_000.0 * PI / 180

/** Statens vegvesen's map service; its layer with the DATEX situations, as GeoJSON. */
private const val WfsBase = "https://ogckart-sn1.atlas.vegvesen.no/wfs"

/** A box in degrees, to fetch the messages in. */
data class TrafficBox(val south: Double, val west: Double, val north: Double, val east: Double) {
    fun contains(lat: Double, lon: Double) = lat in south..north && lon in west..east

    /** Metres from [lat], [lon] to the nearest edge; negative outside. */
    fun reachMeters(lat: Double, lon: Double): Double {
        val ns = min(north - lat, lat - south) * MetersPerDegree
        val ew = min(east - lon, lon - west) * MetersPerDegree * cos(lat * PI / 180)
        return min(ns, ew)
    }

    /**
     * The request for the box. WFS 2.0 with this coordinate system takes latitude first; checked against a
     * real answer around Vanvikan (2026-12-26), whose messages all lay inside the box asked for.
     */
    fun url(): String = String.format(
        Locale.ROOT,
        "%s?service=wfs&version=2.0.0&request=GetFeature&typeNames=datex_3_1:Situation" +
            "&outputFormat=application/json&srsName=EPSG:4326&bbox=%.4f,%.4f,%.4f,%.4f,urn:ogc:def:crs:EPSG::4326",
        WfsBase, south, west, north, east,
    )

    fun encode(): String = String.format(Locale.ROOT, "%.4f %.4f %.4f %.4f", south, west, north, east)

    companion object {
        fun decode(text: String): TrafficBox? {
            val p = text.trim().split(' ').mapNotNull { it.toDoubleOrNull() }
            return if (p.size == 4) TrafficBox(p[0], p[1], p[2], p[3]) else null
        }
    }
}

/** The box for a car at [lat], [lon]: about 50 km each way from a rounded point near it. */
fun trafficBox(lat: Double, lon: Double): TrafficBox {
    val centreLat = round(lat / CentreStepLat) * CentreStepLat
    val centreLon = round(lon / CentreStepLon) * CentreStepLon
    val halfLat = BoxHalfMeters / MetersPerDegree
    // A degree of longitude is shortest at the edge nearest the pole, so the width is set there.
    val poleward = min(abs(centreLat) + halfLat, 89.0)
    val halfLon = BoxHalfMeters / (MetersPerDegree * max(cos(poleward * PI / 180), 0.01))
    return TrafficBox(centreLat - halfLat, centreLon - halfLon, centreLat + halfLat, centreLon + halfLon)
}

/** Whether the car has come so near the box's edge that a new box is needed now. */
fun needsNewBox(box: TrafficBox?, lat: Double, lon: Double): Boolean = box == null || box.reachMeters(lat, lon) < BoxReachMeters

/** Rounds down to whole minutes for the age shown. */
fun minutesOld(ageMillis: Long): Int = floor(ageMillis / 60_000.0).toInt().coerceAtLeast(0)
