package no.kasseth.ttlauncher.feature.maps

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Google's free Navigation SDK routes a month (the "Navigation Request" SKU). */
const val FreeRoutesPerMonth = 1_000

/** From here on, the Navigation screen and each new route say that few free routes are left. */
const val WarnRoutesFrom = 900

/** Google bills by the month in Pacific time, so the count starts again when that month does. */
private val BillingZone = ZoneId.of("America/Los_Angeles")
private val MonthFormat = DateTimeFormatter.ofPattern("yyyy-MM")

fun billingMonth(now: Instant): String = MonthFormat.format(now.atZone(BillingZone))

/** The routes asked of Google in [month]. */
data class RouteBudget(val month: String, val used: Int = 0) {
    /** The same budget seen in [month]: a new month starts from nothing. */
    fun on(month: String) = if (month == this.month) this else RouteBudget(month)

    val left: Int get() = (FreeRoutesPerMonth - used).coerceAtLeast(0)
    val exhausted: Boolean get() = used >= FreeRoutesPerMonth
    val low: Boolean get() = used >= WarnRoutesFrom

    /** One more route, or null when the free ones are used up. */
    fun take(): RouteBudget? = if (exhausted) null else copy(used = used + 1)
}

/** Google place calls of each kind allowed a month (Rune: 9,000, under the 10,000 free). */
const val PlaceCallsPerMonth = 9_000

enum class PlaceCall { SUGGEST, DETAILS }

/** The Google place calls made in [month]. */
data class PlaceBudget(val month: String, val suggest: Int = 0, val details: Int = 0) {
    fun on(month: String) = if (month == this.month) this else PlaceBudget(month)

    fun used(kind: PlaceCall) = if (kind == PlaceCall.SUGGEST) suggest else details

    /** One more call of [kind], or null when the month's are used up. */
    fun take(kind: PlaceCall): PlaceBudget? = when {
        used(kind) >= PlaceCallsPerMonth -> null
        kind == PlaceCall.SUGGEST -> copy(suggest = suggest + 1)
        else -> copy(details = details + 1)
    }
}

/**
 * The month's route count, the recent places, the voice and the kind of map, kept in the settings file. Each route asked for counts,
 * even one Google does not bill, so the count can only be on the safe side. Recent places stay on the
 * unit and are never logged.
 */
class NavigationSettings(private val store: DataStore<Preferences>, private val clock: () -> Instant = Instant::now) {
    private val saved = store.data.catch { if (it is IOException) emit(emptyPreferences()) else throw it }

    val budget: Flow<RouteBudget> = saved.map { budgetOf(it) }

    val recent: Flow<List<Place>> = saved.map { decodePlaces(it[Recent]) }

    /** Whether Google's voice reads the directions; on until turned off, and kept for the next route. */
    val voice: Flow<Boolean> = saved.map { it[Voice] ?: true }

    suspend fun setVoice(on: Boolean) {
        store.edit { it[Voice] = on }
    }

    /** The kind of map, from the map's layers button. */
    val layer: Flow<MapLayer> = saved.map { mapLayerOf(it[Layer]) }

    suspend fun setLayer(layer: MapLayer) {
        store.edit { it[Layer] = layer.name }
    }

    /** Counts one route and returns the new budget, or null without counting when none are left. */
    suspend fun takeRoute(): RouteBudget? {
        var taken: RouteBudget? = null
        store.edit { prefs ->
            taken = budgetOf(prefs).take()
            taken?.let {
                prefs[Month] = it.month
                prefs[Used] = it.used
            }
        }
        return taken
    }

    suspend fun currentBudget(): RouteBudget = budget.first()

    suspend fun addRecent(place: Place) {
        store.edit { it[Recent] = encodePlaces(decodePlaces(it[Recent]).withRecent(place)) }
    }

    suspend fun recentNow(): List<Place> = recent.first()

    /** Gives [place] among the recent places the name [newName], numbered if another place has it. */
    suspend fun rename(place: Place, newName: String) {
        store.edit { it[Recent] = encodePlaces(decodePlaces(it[Recent]).renamed(place, newName)) }
    }

    /** Drops the positions of Google places fetched more than [PositionKeepDays] days ago. */
    suspend fun dropOldPositions() {
        store.edit { prefs ->
            val places = decodePlaces(prefs[Recent])
            val kept = places.withoutOldPositions(clock().toEpochMilli())
            if (kept != places) prefs[Recent] = encodePlaces(kept)
        }
    }

    /** Counts one Google place call of [kind]; false without counting when the month's are used up. */
    suspend fun takePlaceCall(kind: PlaceCall): Boolean {
        var taken = false
        store.edit { prefs ->
            val month = billingMonth(clock())
            val stored = prefs[PlacesMonth]?.let { PlaceBudget(it, prefs[PlacesSuggest] ?: 0, prefs[PlacesDetails] ?: 0) }
            val next = (stored ?: PlaceBudget(month)).on(month).take(kind) ?: return@edit
            prefs[PlacesMonth] = next.month
            prefs[PlacesSuggest] = next.suggest
            prefs[PlacesDetails] = next.details
            taken = true
        }
        return taken
    }

    private fun budgetOf(prefs: Preferences): RouteBudget {
        val month = billingMonth(clock())
        val stored = prefs[Month]?.let { RouteBudget(it, prefs[Used] ?: 0) } ?: RouteBudget(month)
        return stored.on(month)
    }

    private companion object {
        val Month = stringPreferencesKey("navigation_routes_month")
        val Used = intPreferencesKey("navigation_routes_used")
        val Recent = stringPreferencesKey("navigation_recent_places")
        val Voice = booleanPreferencesKey("navigation_voice")
        val Layer = stringPreferencesKey("map_layer")
        val PlacesMonth = stringPreferencesKey("places_month")
        val PlacesSuggest = intPreferencesKey("places_suggest_used")
        val PlacesDetails = intPreferencesKey("places_details_used")
    }
}
