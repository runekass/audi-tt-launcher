package no.kasseth.ttlauncher.feature.traffic

import java.util.Locale
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import no.kasseth.ttlauncher.feature.road.AheadPiece
import no.kasseth.ttlauncher.feature.road.RoadPosition
import no.kasseth.ttlauncher.feature.road.meters
import no.kasseth.ttlauncher.feature.speed.GeoPoint
import no.kasseth.ttlauncher.feature.speed.NvdbBase

/*
 * Beyond the road tiles around the car, "ahead" and the distance come from NVDB's road reference: road,
 * section, subsection and metre, never from a straight line. Checked against real answers (2026-12-26):
 * `/vegnett/api/v4/veg?veglenkesekvens=0.5@72360` gives "FV715 S3D1 m3712" in 420 bytes, and a whole
 * section's segments (`vegsystemreferanse=FV715S3`, with `fylke`) give each subsection's length, 3–41 KB.
 * Only message positions and road sections are sent to NVDB, never the car's position.
 */

/**
 * A point in the road reference: [road] such as "FV715" in [county], section [section], subsection
 * [subsection], [meter] metres in. [metering] is true when the metres grow the way of the sequence there.
 */
data class RoadRef(
    val road: String,
    val county: Int?,
    val section: Int,
    val subsection: Int,
    val meter: Double,
    val metering: Boolean = true,
) : Comparable<RoadRef> {
    override fun compareTo(other: RoadRef): Int =
        compareValuesBy(this, other, { it.section }, { it.subsection }, { it.meter })

    /** Same road in the same county: county roads share numbers across counties. */
    fun sameRoad(other: RoadRef) = road == other.road && county != null && county == other.county
}

/** The car's place in the road reference, and whether the metres grow the way it drives. */
data class CarRef(val at: RoadRef, val metresGrow: Boolean)

/** Where the car is in the road reference, from its link; null off a referenced road, or when its way is not known. */
fun carRef(position: RoadPosition): CarRef? {
    val section = position.link.section ?: return null
    val forward = position.forward ?: return null
    val meter = position.link.meterAt(position.offset) ?: return null
    return CarRef(
        RoadRef(section.road, section.county, section.section, section.subsection, meter, section.metering),
        metresGrow = section.metering == forward,
    )
}

/** Road references are looked up only for messages this near in a straight line, on the car's road number. */
const val LookUpWithinMeters = 40_000.0

/**
 * The message positions whose road reference is wanted: the ends of the places of messages on the car's
 * road number (or without one) that are not on the road tiles ahead and lie near enough. Only these are
 * sent to NVDB, so a busy box does not ask about every road in it.
 */
fun refsWanted(car: CarRef?, here: GeoPoint, pieces: List<AheadPiece>, messages: List<RoadMessage>): List<Pair<Long, Double>> {
    car ?: return emptyList()
    return messages.asSequence()
        .filter { it.roads.isEmpty() || car.at.road in it.roads }
        .filter { m -> val lat = m.lat; val lon = m.lon; lat == null || lon == null || meters(here, GeoPoint(lat, lon)) <= LookUpWithinMeters }
        .flatMap { it.places.asSequence() }
        .filter { placeAhead(pieces, it) == null }
        .flatMap { sequenceOf(it.sequence to it.from, it.sequence to it.to) }
        .distinct()
        .toList()
}

/** The lengths of the subsections of one section, by subsection number. */
typealias SubsectionLengths = Map<Int, Double>

/** Where to ask NVDB for a sequence position's road reference. */
fun roadRefUrl(sequence: Long, position: Double): String =
    String.format(Locale.ROOT, "%s/vegnett/api/v4/veg?veglenkesekvens=%.8f@%d", NvdbBase, position, sequence)

/** Where to ask for the segments of section [section] of [road] in [county], for its subsections' lengths. */
fun sectionUrl(road: String, county: Int, section: Int): String =
    "$NvdbBase/vegnett/api/v4/veglenkesekvenser/segmentert?vegsystemreferanse=$road" +
        "S$section&fylke=$county&srid=4326&antall=1000&trafikantgruppe=K"

private val json = Json { ignoreUnknownKeys = true }

/**
 * The road reference in an answer from `/veg`, or null when it is no road in use, an arm such as a ramp,
 * or not readable. The county is the first two digits of the municipality, as 5054 is in Trøndelag (50).
 */
fun parseRoadRef(text: String): RoadRef? = try {
    val root = json.parseToJsonElement(text) as JsonObject
    val reference = root["vegsystemreferanse"] as JsonObject
    val system = reference["vegsystem"] as JsonObject
    val part = reference["strekning"] as JsonObject
    val category = (system["vegkategori"] as JsonPrimitive).content
    val number = (system["nummer"] as JsonPrimitive).intOrNull
    val usable = (system["fase"] as? JsonPrimitive)?.content == "V" && (part["arm"] as? JsonPrimitive)?.content == "false"
    val metering = when ((part["retning"] as? JsonPrimitive)?.content) {
        "MED" -> true
        "MOT" -> false
        else -> null
    }
    val municipality = (root["kommune"] as? JsonPrimitive)?.intOrNull
    if (!usable || number == null || metering == null || category !in setOf("E", "R", "F", "K")) {
        null
    } else {
        RoadRef(
            road = "${category}V$number",
            county = municipality?.div(100),
            section = (part["strekning"] as JsonPrimitive).intOrNull ?: return null,
            subsection = (part["delstrekning"] as JsonPrimitive).intOrNull ?: return null,
            meter = (part["meter"] as JsonPrimitive).doubleOrNull ?: return null,
            metering = metering,
        )
    }
} catch (_: Exception) {
    null
}

/**
 * Each subsection's length from a section's segments: the largest end metre of the road's own segments,
 * arms left out. Null when not readable, or when the answer has more pages than one (not seen; then the
 * lengths would be short).
 */
fun parseSubsectionLengths(text: String, road: String): SubsectionLengths? = try {
    val root = json.parseToJsonElement(text) as JsonObject
    val objects = root["objekter"] as JsonArray
    val meta = root["metadata"] as? JsonObject
    val returned = (meta?.get("returnert") as? JsonPrimitive)?.intOrNull ?: objects.size
    val pageSize = (meta?.get("sidestørrelse") as? JsonPrimitive)?.intOrNull ?: 1000
    if (returned >= pageSize) {
        null
    } else {
        val lengths = mutableMapOf<Int, Double>()
        for (item in objects) {
            val reference = (item as? JsonObject)?.get("vegsystemreferanse") as? JsonObject ?: continue
            val system = reference["vegsystem"] as? JsonObject ?: continue
            val part = reference["strekning"] as? JsonObject ?: continue
            val name = "${(system["vegkategori"] as? JsonPrimitive)?.content}V${(system["nummer"] as? JsonPrimitive)?.content}"
            if (name != road || (system["fase"] as? JsonPrimitive)?.content != "V") continue
            if ((part["arm"] as? JsonPrimitive)?.content != "false") continue
            val subsection = (part["delstrekning"] as? JsonPrimitive)?.intOrNull ?: continue
            val end = (part["til_meter"] as? JsonPrimitive)?.doubleOrNull ?: continue
            lengths[subsection] = maxOf(lengths[subsection] ?: 0.0, end)
        }
        lengths
    }
} catch (_: Exception) {
    null
}

/**
 * Metres along the road from [from] to [to], where [to] comes after [from] in the road reference: what is
 * left of [from]'s subsection, every whole subsection between, and [to]'s metres into its own. [lengths]
 * gives a section's subsections, null when not known yet; then the distance is not known either.
 */
fun metersBetween(from: RoadRef, to: RoadRef, lengths: (Int) -> SubsectionLengths?): Double? {
    require(from <= to)
    if (from.section == to.section && from.subsection == to.subsection) return to.meter - from.meter
    val first = lengths(from.section)?.get(from.subsection) ?: return null
    var total = (first - from.meter).coerceAtLeast(0.0)
    for (section in from.section..to.section) {
        val subsections = lengths(section) ?: return null
        for ((number, length) in subsections.toSortedMap()) {
            val after = section > from.section || number > from.subsection
            val before = section < to.section || number < to.subsection
            if (after && before) total += length
        }
    }
    return total + to.meter
}

/**
 * Metres ahead of the car along its road to a place from [a] to [b] (the same for a point) that holds for
 * traffic whose metres grow ([forGrowing]) or fall ([forFalling]); 0 when the car is inside it. Null when
 * the place is behind, on another road, does not hold the way the car drives, or the distance is not known.
 */
fun metersAheadOnRoad(
    car: CarRef,
    a: RoadRef,
    b: RoadRef,
    forGrowing: Boolean,
    forFalling: Boolean,
    lengths: (Int) -> SubsectionLengths?,
): Double? {
    if (!car.at.sameRoad(a) || !car.at.sameRoad(b)) return null
    if (if (car.metresGrow) !forGrowing else !forFalling) return null
    val low = minOf(a, b)
    val high = maxOf(a, b)
    return if (car.metresGrow) {
        when {
            high < car.at -> null
            low <= car.at -> 0.0
            else -> metersBetween(car.at, low, lengths)
        }
    } else {
        when {
            low > car.at -> null
            high >= car.at -> 0.0
            else -> metersBetween(high, car.at, lengths)
        }
    }
}
