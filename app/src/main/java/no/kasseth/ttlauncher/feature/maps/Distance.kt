package no.kasseth.ttlauncher.feature.maps

import java.util.Locale
import kotlin.math.roundToInt

/**
 * A distance for the driver: metres in steps of 10 below 1 km (50 above 300 m), kilometres with one
 * decimal below 10 km, whole kilometres after that.
 */
fun formatDistance(meters: Int, locale: Locale = Locale.getDefault()): String = when {
    meters < 300 -> "${(meters / 10.0).roundToInt() * 10} m"
    meters < 950 -> "${(meters / 50.0).roundToInt() * 50} m"
    meters < 9_950 -> String.format(locale, "%.1f km", meters / 1_000.0)
    else -> "${(meters / 1_000.0).roundToInt()} km"
}
