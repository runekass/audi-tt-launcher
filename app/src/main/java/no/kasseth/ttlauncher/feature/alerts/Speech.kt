package no.kasseth.ttlauncher.feature.alerts

import java.util.Locale
import kotlin.math.roundToInt

/** The language alerts are spoken in; [tags] are tried in order against the unit's voices. */
enum class SpeechLanguage(val tags: List<String>) {
    NORWEGIAN(listOf("nb-NO", "no-NO", "nb", "no")),
    ENGLISH(listOf("en-GB", "en-US", "en")),
    ;

    val locales: List<Locale> get() = tags.map(Locale::forLanguageTag)
}

/**
 * What is said for [alert]: its name and, when known, how far ahead, such as "Fotoboks om 300 meter".
 * Kept in code rather than as translated resources, so the screen stays in English whatever is spoken.
 */
fun spokenText(alert: Alert, language: SpeechLanguage): String {
    val name = alert.title ?: spokenName(alert.type, language)
    val meters = alert.metersAway?.takeIf { it > 0 } ?: return name
    return "$name ${distance(meters, language)}"
}

/** Rounded the way it is read: to 10 m under 100 m, to 50 m under 1 km, then to a tenth of a km. */
internal fun distance(meters: Int, language: SpeechLanguage): String {
    if (meters < 1000) {
        val step = if (meters < 100) 10 else 50
        val rounded = ((meters.toDouble() / step).roundToInt() * step).coerceAtLeast(step)
        if (rounded < 1000) {
            return when (language) {
                SpeechLanguage.NORWEGIAN -> "om $rounded meter"
                SpeechLanguage.ENGLISH -> "in $rounded metres"
            }
        }
    }
    val tenths = (meters / 100.0).roundToInt()
    val whole = tenths % 10 == 0
    return when (language) {
        SpeechLanguage.NORWEGIAN -> {
            val km = if (whole) "${tenths / 10}" else "${tenths / 10},${tenths % 10}"
            "om $km kilometer"
        }
        SpeechLanguage.ENGLISH -> {
            val km = if (whole) "${tenths / 10}" else "${tenths / 10}.${tenths % 10}"
            if (tenths == 10) "in 1 kilometre" else "in $km kilometres"
        }
    }
}

private fun spokenName(type: AlertType, language: SpeechLanguage): String = when (language) {
    SpeechLanguage.NORWEGIAN -> when (type) {
        AlertType.ACCIDENT -> "Ulykke"
        AlertType.ROAD_CLOSED -> "Stengt vei"
        AlertType.FERRY_CANCELLED -> "Ferge innstilt"
        AlertType.FERRY -> "Fergemelding"
        AlertType.LEVEL_CROSSING -> "Planovergang"
        AlertType.SPEED_CAMERA -> "Fotoboks"
        AlertType.AVERAGE_SPEED -> "Strekningsmåling"
        AlertType.SPEED_BUMP -> "Fartsdemper"
        AlertType.NEW_LIMIT -> "Ny fartsgrense"
        AlertType.SLIPPERY_ROAD -> "Fare for glatt vei"
        AlertType.WILDLIFE -> "Viltfare"
        AlertType.ROAD_WARNING -> "Trafikkmelding"
        AlertType.ROAD_WORKS -> "Vegarbeid"
        AlertType.ROUTE_CHANGED -> "Ny rute"
        AlertType.PEDESTRIAN_CROSSING -> "Gangfelt"
        AlertType.SERVICE -> "Service"
        AlertType.TOLL -> "Bomstasjon"
        AlertType.STOP -> "Stopp"
        AlertType.GIVE_WAY -> "Vikeplikt"
        AlertType.PRIORITY_END -> "Forkjørsveg slutter"
        AlertType.PRIORITY_ROAD -> "Forkjørsveg"
        AlertType.OVER_LIMIT -> "Over fartsgrensen"
    }
    SpeechLanguage.ENGLISH -> when (type) {
        AlertType.ACCIDENT -> "Accident"
        AlertType.ROAD_CLOSED -> "Road closed"
        AlertType.FERRY_CANCELLED -> "Ferry cancelled"
        AlertType.FERRY -> "Ferry message"
        AlertType.LEVEL_CROSSING -> "Level crossing"
        AlertType.SPEED_CAMERA -> "Speed camera"
        AlertType.AVERAGE_SPEED -> "Average speed check"
        AlertType.SPEED_BUMP -> "Speed bump"
        AlertType.NEW_LIMIT -> "New speed limit"
        AlertType.SLIPPERY_ROAD -> "Risk of slippery road"
        AlertType.WILDLIFE -> "Wildlife"
        AlertType.ROAD_WARNING -> "Traffic message"
        AlertType.ROAD_WORKS -> "Road works"
        AlertType.ROUTE_CHANGED -> "New route"
        AlertType.PEDESTRIAN_CROSSING -> "Pedestrian crossing"
        AlertType.SERVICE -> "Service due"
        AlertType.TOLL -> "Toll station"
        AlertType.STOP -> "Stop"
        AlertType.GIVE_WAY -> "Give way"
        AlertType.PRIORITY_END -> "End of priority road"
        AlertType.PRIORITY_ROAD -> "Priority road"
        AlertType.OVER_LIMIT -> "Over the speed limit"
    }
}
