package no.kasseth.ttlauncher.feature.traffic

import java.io.InputStream
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import java.time.OffsetDateTime
import kotlin.math.roundToInt
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import no.kasseth.ttlauncher.feature.speed.Travel

/** What an answer from the map service holds. */
sealed interface SituationAnswer {
    /**
     * A whole, valid answer. [messages] have an NVDB place; [unplaced] are accidents without one, kept for
     * the one use allowed (see [unplacedAccidentAlerts]); [dropped] counts the other records left out, by kind.
     */
    data class Messages(
        val messages: List<RoadMessage>,
        val unplaced: List<RoadMessage> = emptyList(),
        val dropped: Map<String, Int> = emptyMap(),
    ) : SituationAnswer

    /** An error page, a cut-off or damaged answer, or one the service cut short: never taken as "no messages". */
    data object Broken : SituationAnswer
}

private val json = Json { ignoreUnknownKeys = true }

/**
 * Reads the answer as it arrives, so the text is never held whole. Anything that is not a complete
 * FeatureCollection, as GeoServer's XML exception page or JSON cut off by a lost connection, is [SituationAnswer.Broken].
 */
@OptIn(ExperimentalSerializationApi::class)
fun parseSituations(stream: InputStream): SituationAnswer = try {
    parseSituations(json.decodeFromStream<JsonElement>(stream))
} catch (_: Exception) {
    SituationAnswer.Broken
}

fun parseSituations(text: String): SituationAnswer = try {
    parseSituations(json.parseToJsonElement(text))
} catch (_: Exception) {
    SituationAnswer.Broken
}

/** Only a FeatureCollection with all its features counts as an answer; an empty one means no messages. */
fun parseSituations(root: JsonElement): SituationAnswer {
    val obj = root as? JsonObject ?: return SituationAnswer.Broken
    if (obj.string("type") != "FeatureCollection") return SituationAnswer.Broken
    val features = obj["features"] as? JsonArray ?: return SituationAnswer.Broken
    val returned = obj.int("numberReturned")
    val matched = obj.int("numberMatched")
    if (returned != null && returned != features.size) return SituationAnswer.Broken
    if (returned != null && matched != null && matched > returned) return SituationAnswer.Broken
    val messages = mutableListOf<RoadMessage>()
    val unplaced = mutableListOf<RoadMessage>()
    val dropped = mutableMapOf<String, Int>()
    for (feature in features) {
        val situations = ((feature as? JsonObject)?.obj("properties"))?.get("data") as? JsonArray ?: continue
        for (entry in situations) {
            val situation = (entry as? JsonObject)?.obj("datex") ?: continue
            val situationId = situation.string("id") ?: continue
            val records = situation["situationRecord"] as? JsonArray ?: continue
            for (record in records) {
                val parsed = (record as? JsonObject)?.let { parseRecord(situationId, it) }
                when {
                    parsed == null -> dropped.merge("UNREADABLE", 1, Int::plus)
                    parsed.places.isNotEmpty() -> messages += parsed
                    parsed.kind == MessageKind.ACCIDENT -> unplaced += parsed
                    else -> dropped.merge(parsed.kind.name, 1, Int::plus)
                }
            }
        }
    }
    return SituationAnswer.Messages(messages, unplaced, dropped)
}

private fun parseRecord(situationId: String, record: JsonObject): RoadMessage? {
    val id = record.string("id") ?: return null
    val validityObj = record.obj("validity")
    // A suspended record does not hold now, whatever its times say.
    if (validityObj?.get("validityStatus").values().firstOrNull() == "suspended") return null
    val location = record.obj("locationReference")
    val references = location?.let { all(it, "externalReferencing") }.orEmpty()
        .flatMap { (it as? JsonArray)?.toList().orEmpty() }
        .filterIsInstance<JsonObject>()
    return RoadMessage(
        situationId = situationId,
        recordId = id,
        version = record["version"]?.let { (it as? JsonPrimitive)?.content?.toIntOrNull() } ?: 1,
        kind = kindOf(record),
        places = references.mapNotNull(::placeOf).distinct(),
        roads = location?.let { all(it, "roadNumber") }.orEmpty()
            .mapNotNull { (it as? JsonPrimitive)?.content?.let(::nvdbRoadName) }.toSet(),
        placeText = location?.let { all(it, "locationDescription") }?.firstNotNullOfOrNull { it.texts().firstOrNull() },
        text = commentOf(record),
        validity = validityOf(validityObj?.obj("validityTimeSpecification")),
        risk = record["probabilityOfOccurrence"].values().firstOrNull() == "riskOf",
        speedLimitKmh = (record["temporarySpeedLimit"] as? JsonPrimitive)?.doubleOrNull?.roundToInt()?.takeIf { it in 5..130 },
        lat = location?.let { all(it, "coordinatesForDisplay") }?.firstNotNullOfOrNull { (it as? JsonObject)?.double("latitude") },
        lon = location?.let { all(it, "coordinatesForDisplay") }?.firstNotNullOfOrNull { (it as? JsonObject)?.double("longitude") },
    )
}

/**
 * The kind from the record's type field, as DATEX names them. The values were seen in the real answer of
 * 2026-12-26; any other value of a known field falls back to that field's general kind.
 */
internal fun kindOf(record: JsonObject): MessageKind {
    fun has(field: String) = record[field] != null && record[field] !is kotlinx.serialization.json.JsonNull
    val values = { field: String -> record[field].values() }
    return when {
        has("accidentType") -> MessageKind.ACCIDENT
        has("roadOrCarriagewayOrLaneManagementType") -> when (values("roadOrCarriagewayOrLaneManagementType").firstOrNull()) {
            "roadClosed", "closedPermanentlyForTheWinter", "overnightClosures", "carriagewayClosures" -> MessageKind.CLOSED
            "intermittentShortTermClosures" -> MessageKind.SHORT_CLOSURES
            else -> MessageKind.LANES
        }
        has("environmentalObstructionType") -> {
            val value = values("environmentalObstructionType").firstOrNull().orEmpty().lowercase()
            when {
                "flood" in value -> MessageKind.FLOOD
                listOf("slip", "slide", "rock", "avalanche", "mud").any { it in value } -> MessageKind.LANDSLIDE
                else -> MessageKind.OBSTRUCTION
            }
        }
        has("animalPresenceType") -> MessageKind.ANIMALS
        has("poorEnvironmentType") ->
            if (values("poorEnvironmentType").any { "wind" in it.lowercase() || "gale" in it.lowercase() || "storm" in it.lowercase() }) {
                MessageKind.WIND
            } else {
                MessageKind.OTHER
            }
        has("generalNetworkManagementType") ->
            if (values("generalNetworkManagementType").firstOrNull() == "convoyService") MessageKind.CONVOY else MessageKind.ROAD_WORKS
        has("roadMaintenanceType") || has("constructionWorkType") -> MessageKind.ROAD_WORKS
        has("speedManagementType") || has("temporarySpeedLimit") -> MessageKind.SPEED_LIMIT
        has("reroutingManagementType") -> MessageKind.DIVERSION
        has("transitServiceType") ->
            if (values("transitServiceType").firstOrNull() == "ferry") ferryKind(values("transitServiceInformation").firstOrNull()) else MessageKind.OTHER
        has("obstructionType") || has("infrastructureDamageType") -> MessageKind.OBSTRUCTION
        else -> MessageKind.OTHER
    }
}

/** `sequence;from;to;WAY` for a stretch, `sequence;position;WAY` for a point; anything else is not a place. */
internal fun placeOf(reference: JsonObject): NvdbPlace? {
    val system = reference.string("externalReferencingSystem") ?: return null
    val code = reference.string("externalLocationCode") ?: return null
    val parts = code.split(';')
    val travel = when (parts.lastOrNull()) {
        "BOTH" -> Travel.BOTH
        "WITH" -> Travel.WITH
        "AGAINST" -> Travel.AGAINST
        else -> return null
    }
    val sequence = parts.firstOrNull()?.toLongOrNull() ?: return null
    return when (system) {
        "NVDB;LINE;ROADWAY" -> {
            if (parts.size != 4) return null
            val a = parts[1].toDoubleOrNull() ?: return null
            val b = parts[2].toDoubleOrNull() ?: return null
            NvdbPlace(sequence, minOf(a, b), maxOf(a, b), travel)
        }
        "NVDB;POINT;ROADWAY" -> {
            if (parts.size != 3) return null
            val at = parts[1].toDoubleOrNull() ?: return null
            NvdbPlace(sequence, at, at, travel)
        }
        else -> null
    }?.takeIf { it.from in 0.0..1.0 && it.to in 0.0..1.0 }
}

private fun commentOf(record: JsonObject): String? {
    val comments = (record["generalPublicComment"] as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty()
    // The note made from the message's fields first, then any description written by hand.
    val ordered = comments.sortedBy { if (it["commentType"].values().firstOrNull() == "dataProcessingNote") 0 else 1 }
    return ordered.flatMap { it["comment"].texts() }
        .map { it.replace('|', ' ').replace(Regex("\\s+"), " ").trim() }
        .filter { it.isNotEmpty() }
        .distinct()
        .joinToString(" ")
        .ifEmpty { null }
}

private fun validityOf(spec: JsonObject?): Validity {
    if (spec == null) return Validity(null, null)
    val periods = (spec["validPeriod"] as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty().map { period ->
        ValidPeriod(
            from = period.string("startOfPeriod")?.let(::instantOf),
            until = period.string("endOfPeriod")?.let(::instantOf),
            hours = (period["recurringTimePeriodOfDay"] as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty().mapNotNull { hours ->
                val start = hours.string("startTimeOfPeriod")?.let(::clockTimeOf) ?: return@mapNotNull null
                val end = hours.string("endTimeOfPeriod")?.let(::clockTimeOf) ?: return@mapNotNull null
                DayHours(start, end)
            },
            days = (period["recurringDayWeekMonthPeriod"] as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty()
                .flatMap { it["applicableDay"].values() }
                .mapNotNull(::dayOf)
                .toSet(),
        )
    }
    return Validity(spec.string("overallStartTime")?.let(::instantOf), spec.string("overallEndTime")?.let(::instantOf), periods)
}

internal fun instantOf(text: String): Instant? = try {
    OffsetDateTime.parse(text).toInstant()
} catch (_: Exception) {
    null
}

/**
 * The hours are Norwegian clock time: they say +01:00 also on summer dates, where the message's own text
 * gives the same clock times ("gyldig mellom 07:00 og 19:00"), so the offset is not used.
 */
internal fun clockTimeOf(text: String): LocalTime? = try {
    LocalTime.parse(text.take(8))
} catch (_: Exception) {
    null
}

private fun dayOf(text: String): DayOfWeek? = DayOfWeek.entries.find { it.name.equals(text, ignoreCase = true) }

/** Every value named [name] anywhere under [element]. */
private fun all(element: JsonElement, name: String): List<JsonElement> {
    val found = mutableListOf<JsonElement>()
    fun walk(e: JsonElement) {
        when (e) {
            is JsonObject -> e.forEach { (key, value) ->
                if (key == name) found += value else walk(value)
            }
            is JsonArray -> e.forEach(::walk)
            else -> Unit
        }
    }
    walk(element)
    return found
}

/** DATEX's enum values come as `{"value": x}` or a list of them. */
private fun JsonElement?.values(): List<String> = when (this) {
    is JsonObject -> listOfNotNull((this["value"] as? JsonPrimitive)?.takeIf { it.isString }?.content)
    is JsonArray -> flatMap { it.values() }
    is JsonPrimitive -> if (isString) listOf(content) else emptyList()
    else -> emptyList()
}

/** A multilingual text, `{"values": {"value": [{"value": text, "lang": "no"}]}}`. */
private fun JsonElement?.texts(): List<String> {
    val list = ((this as? JsonObject)?.obj("values"))?.get("value") as? JsonArray ?: return emptyList()
    return list.filterIsInstance<JsonObject>().mapNotNull { it.string("value") }
}

private fun JsonObject.obj(name: String): JsonObject? = this[name] as? JsonObject

private fun JsonObject.string(name: String): String? = (this[name] as? JsonPrimitive)?.takeIf { it.isString }?.content

private fun JsonObject.int(name: String): Int? = (this[name] as? JsonPrimitive)?.intOrNull

private fun JsonObject.double(name: String): Double? = (this[name] as? JsonPrimitive)?.doubleOrNull
