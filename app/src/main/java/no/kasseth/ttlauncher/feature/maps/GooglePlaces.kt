package no.kasseth.ttlauncher.feature.maps

import java.util.Locale
import kotlin.math.roundToLong
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import no.kasseth.ttlauncher.core.net.HttpAnswer
import no.kasseth.ttlauncher.core.net.HttpRequest
import no.kasseth.ttlauncher.feature.speed.GeoPoint

/** The countries searched (Rune, 2026-12-28). */
val PlaceRegions = listOf("no", "se", "dk")

/** Places near the car come first, within this many metres; farther ones are still found (a bias only). */
const val PlaceBiasMeters = 50_000.0

private const val AutocompleteUrl = "https://places.googleapis.com/v1/places:autocomplete"
private const val DetailsUrl = "https://places.googleapis.com/v1/places/"

/** Only what the list shows, so the answer stays small. */
private const val AutocompleteFields =
    "suggestions.placePrediction.placeId,suggestions.placePrediction.structuredFormat.mainText.text," +
        "suggestions.placePrediction.structuredFormat.secondaryText.text"

/** Id and position only: the Essentials price, and nothing that may not be kept. */
private const val DetailsFields = "id,location"

/**
 * A suggestion from Google: its [placeId], and [main] and [secondary] text, which may be shown in the
 * suggestion list only. They are never saved, logged, or shown on or beside a map.
 */
data class Suggestion(val placeId: String, val main: String, val secondary: String?)

/** A place's position from Place Details. Kept for at most [PositionKeepDays] days. */
data class PlaceFix(val placeId: String, val lat: Double, val lon: Double)

/** What a call to Google gave. */
sealed interface PlacesAnswer<out T> {
    data class Found<T>(val value: T) : PlacesAnswer<T>

    /** Google answered with an error, such as 403 (not allowed) or 429 (too many). */
    data class Refused(val code: Int) : PlacesAnswer<Nothing>

    /** Nothing came back: no network or a timeout. */
    data object Unreachable : PlacesAnswer<Nothing>

    /** An answer the app could not read. */
    data object Broken : PlacesAnswer<Nothing>
}

/**
 * The car's position for the bias, rounded to two decimals (about 1 km north-south, less east-west), so
 * Google is not told exactly where the car is.
 */
fun roundedBias(point: GeoPoint): GeoPoint = GeoPoint(round2(point.lat), round2(point.lon))

private fun round2(value: Double) = (value * 100).roundToLong() / 100.0

/** Google's place IDs are letters, digits, '-' and '_'; anything else is not put in an address. */
fun isPlaceId(id: String): Boolean = id.isNotEmpty() && id.length <= 512 && id.all { it.isLetterOrDigit() || it == '-' || it == '_' }

/** The Autocomplete (New) request: Norway, Sweden and Denmark, with a 50 km bias round [bias] if known. */
fun autocompleteBody(input: String, bias: GeoPoint?, sessionToken: String, language: String = "nb"): String =
    buildJsonObject {
        put("input", input)
        put("includedRegionCodes", JsonArray(PlaceRegions.map(::JsonPrimitive)))
        put("languageCode", language)
        put("sessionToken", sessionToken)
        if (bias != null) {
            val rounded = roundedBias(bias)
            put(
                "locationBias",
                buildJsonObject {
                    put(
                        "circle",
                        buildJsonObject {
                            put("center", buildJsonObject { put("latitude", rounded.lat); put("longitude", rounded.lon) })
                            put("radius", PlaceBiasMeters)
                        },
                    )
                },
            )
        }
    }.toString()

private val json = Json { ignoreUnknownKeys = true }

/** The place suggestions in an Autocomplete answer, or null if it is not one. Query suggestions are left out. */
fun parseSuggestions(text: String): List<Suggestion>? = runCatching {
    val root = json.parseToJsonElement(text).jsonObject
    val suggestions = root["suggestions"]?.jsonArray ?: return@runCatching emptyList()
    suggestions.mapNotNull { item ->
        val prediction = (item as? JsonObject)?.get("placePrediction") as? JsonObject ?: return@mapNotNull null
        val id = prediction.string("placeId")?.takeIf(::isPlaceId) ?: return@mapNotNull null
        val format = prediction["structuredFormat"] as? JsonObject
        val main = (format?.get("mainText") as? JsonObject)?.string("text") ?: return@mapNotNull null
        val secondary = (format["secondaryText"] as? JsonObject)?.string("text")?.takeIf { it.isNotBlank() }
        Suggestion(id, main, secondary)
    }
}.getOrNull()

/** The id and position in a Place Details answer, or null if it is not one. */
fun parseDetails(text: String): PlaceFix? = runCatching {
    val root = json.parseToJsonElement(text).jsonObject
    val id = root.string("id")?.takeIf(::isPlaceId) ?: return@runCatching null
    val location = root["location"]?.jsonObject ?: return@runCatching null
    val lat = location["latitude"]!!.jsonPrimitive.double
    val lon = location["longitude"]!!.jsonPrimitive.double
    if (lat !in -90.0..90.0 || lon !in -180.0..180.0) null else PlaceFix(id, lat, lon)
}.getOrNull()

private fun JsonObject.string(name: String): String? = (this[name] as? JsonPrimitive)?.takeIf { it.isString }?.content

/** The app's signing certificate as Google wants it in X-Android-Cert: SHA-1, hex, upper case, no colons. */
fun certificateHeader(sha1: ByteArray): String = sha1.joinToString("") { "%02X".format(Locale.ROOT, it) }

/**
 * Google's Places API (New) over plain web calls, with the app's own key. The key goes in the
 * X-Goog-Api-Key header, never in the address; X-Android-Package and X-Android-Cert let Google check the
 * key's Android restriction. Neither the key, the text typed nor the answers are logged. Every call is
 * one try: an error is returned at once, never retried.
 */
class GooglePlaces(
    private val apiKey: String,
    private val packageName: String,
    private val certificate: String,
    private val http: suspend (HttpRequest) -> HttpAnswer?,
) {
    private val headers get() = mapOf(
        "X-Goog-Api-Key" to apiKey,
        "X-Android-Package" to packageName,
        "X-Android-Cert" to certificate,
    )

    suspend fun suggest(input: String, bias: GeoPoint?, sessionToken: String): PlacesAnswer<List<Suggestion>> {
        val request = HttpRequest(
            AutocompleteUrl,
            headers + ("X-Goog-FieldMask" to AutocompleteFields),
            body = autocompleteBody(input, bias, sessionToken),
        )
        return call(request, ::parseSuggestions)
    }

    /** The position of [placeId]; with [sessionToken], this ends the search's session. */
    suspend fun details(placeId: String, sessionToken: String?): PlacesAnswer<PlaceFix> {
        if (!isPlaceId(placeId)) return PlacesAnswer.Broken
        val token = sessionToken?.takeIf(::isPlaceId)?.let { "?sessionToken=$it" }.orEmpty()
        val request = HttpRequest("$DetailsUrl$placeId$token", headers + ("X-Goog-FieldMask" to DetailsFields))
        return call(request) { text -> parseDetails(text)?.takeIf { it.placeId == placeId } }
    }

    private suspend fun <T> call(request: HttpRequest, parse: (String) -> T?): PlacesAnswer<T> {
        val answer = try {
            http(request)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } ?: return PlacesAnswer.Unreachable
        if (answer.code !in 200..299) return PlacesAnswer.Refused(answer.code)
        return parse(answer.text)?.let { PlacesAnswer.Found(it) } ?: PlacesAnswer.Broken
    }
}
