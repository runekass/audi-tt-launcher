package no.kasseth.ttlauncher.feature.traffic

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import no.kasseth.ttlauncher.feature.speed.Travel

/*
 * Road messages from Statens vegvesen's map service (WFS layer datex_3_1:Situation): the same DATEX II
 * situations as the DATEX server, as GeoJSON, for a box around the car, without a login. Checked against a
 * real answer (2026-12-26): for all of Norway the same 998 records, ids and versions as DATEX at the same
 * moment. Each record says where it lies on NVDB's road network, so it is matched by road link sequence,
 * never by distance alone.
 */

/** What a record is about, from its type field; ordered from the most to the least important. */
enum class MessageKind {
    ACCIDENT,

    /** The road is closed: closed, closed for the winter, or closed at night within its hours. */
    CLOSED,

    /** A ferry that is cancelled, suspended, withdrawn or not running. */
    FERRY_STOPPED,

    LANDSLIDE,
    FLOOD,
    CONVOY,
    WIND,
    ANIMALS,

    /** Closed for short spells, as for blasting. */
    SHORT_CLOSURES,

    /** Lanes closed, narrowed or moved, or traffic in one lane against the other way. */
    LANES,

    /** Road works, traffic lights or manual direction. */
    ROAD_WORKS,

    /** An object on the road, or damage to it. */
    OBSTRUCTION,

    /** A ferry with some departures cancelled (DATEX "cancellations"): it may still run. */
    FERRY_SOME_CANCELLED,

    /** A ferry with delays, whatever their cause. */
    FERRY_DELAYED,

    /** A ferry departure that is fully booked. */
    FERRY_FULLY_BOOKED,

    /** A ferry with a temporarily changed timetable. */
    FERRY_TIMETABLE,

    /** A ferry whose load capacity is changed. */
    FERRY_CAPACITY,

    /** A ferry with restrictions for long vehicles. */
    FERRY_LONG_VEHICLES,

    /** A temporary speed limit: never alerted on its own, it changes the speed sign. */
    SPEED_LIMIT,

    /** A diversion: never alerted on its own. */
    DIVERSION,

    /**
     * A ferry message that says nothing to alert: "other" (such as a lift out of order), on schedule, a
     * shuttle, an ice road, or no information. Never alerted.
     */
    FERRY,

    OTHER,
}

/**
 * Where a record lies on NVDB's road network: road link sequence [sequence] from relative position [from]
 * to [to] (the same for a point), holding for traffic [travel] the sequence's own way. From the
 * `NVDB;LINE;ROADWAY` and `NVDB;POINT;ROADWAY` references, such as `1004616;0.0397;0.0447;BOTH`.
 */
data class NvdbPlace(val sequence: Long, val from: Double, val to: Double, val travel: Travel)

/** Hours of a day, Norwegian clock time; [end] before [start] runs past midnight. */
data class DayHours(val start: LocalTime, val end: LocalTime)

/**
 * One of a record's periods: from [from] to [until], and within it only on [days] (all days when empty)
 * and within [hours] (all day when empty).
 */
data class ValidPeriod(
    val from: Instant?,
    val until: Instant?,
    val hours: List<DayHours> = emptyList(),
    val days: Set<DayOfWeek> = emptySet(),
)

/** When a record holds: from [start] to [end] (until further notice without one), and in one of [periods] if any. */
data class Validity(val start: Instant?, val end: Instant?, val periods: List<ValidPeriod> = emptyList())

/**
 * One record of a situation. [roads] are the road numbers it names, in NVDB's form ("FV715", "EV6").
 * [placeText] is where it is in words, [text] what it says, both in Norwegian. [risk] for "risk of" rather
 * than certain. [speedLimitKmh] is the temporary limit, when the record gives a number. [lat], [lon] are
 * for display only, and for the one use where nothing else exists: an accident without an NVDB place.
 */
data class RoadMessage(
    val situationId: String,
    val recordId: String,
    val version: Int,
    val kind: MessageKind,
    val places: List<NvdbPlace>,
    val roads: Set<String>,
    val placeText: String?,
    val text: String?,
    val validity: Validity,
    val risk: Boolean = false,
    val speedLimitKmh: Int? = null,
    val lat: Double? = null,
    val lon: Double? = null,
) {
    /** A record is one of a situation's; record ids repeat across situations, so both make the key. */
    val key: String get() = "$situationId/$recordId"
}

/** A ferry message that is alerted: its place is the whole crossing, from quay to quay. */
val MessageKind.isFerry: Boolean
    get() = this in AlertedFerryKinds

private val AlertedFerryKinds = setOf(
    MessageKind.FERRY_STOPPED, MessageKind.FERRY_SOME_CANCELLED, MessageKind.FERRY_DELAYED, MessageKind.FERRY_FULLY_BOOKED,
    MessageKind.FERRY_TIMETABLE, MessageKind.FERRY_CAPACITY, MessageKind.FERRY_LONG_VEHICLES,
)

/** DATEX's road number, such as "F715", "E6", "R13" or "K8270", in NVDB's form "FV715"; null for others. */
fun nvdbRoadName(datex: String): String? {
    val text = datex.trim().uppercase()
    if (text.length < 2) return null
    val category = text[0]
    val number = text.substring(1).toIntOrNull() ?: return null
    return when (category) {
        'E', 'R', 'F', 'K' -> "${category}V$number"
        else -> null
    }
}
