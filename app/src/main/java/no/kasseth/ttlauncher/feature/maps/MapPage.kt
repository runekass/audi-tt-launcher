package no.kasseth.ttlauncher.feature.maps

/*
 * The map start page's plain logic: where its cards are, the map's padding, the camera's heading and what
 * the top bar and the arrival card show. Plain Kotlin, so it can be tested. Places are in dp on the
 * 1024 x 600 screen, after Rune's map-turn-target picture (2026-12-28).
 */

/** A rectangle in dp on the screen. */
data class DpRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width get() = right - left
    val height get() = bottom - top
}

object MapPageLayout {
    /** The screen the places are given for. */
    const val Width = 1024f

    /** The map runs from the top bar down to the dock. */
    const val MapTop = 56f
    const val MapBottom = 518f

    /** The arrival, only while guiding. */
    val Arrival = DpRect(19f, 83f, 285f, 151f)

    /** The car's speed and the limit. */
    val Speed = DpRect(27f, 353f, 285f, 491f)

    /** The radio; the map's buttons stand above it. */
    val Radio = DpRect(739f, 353f, 997f, 491f)

    /** Alerts stand at the top between the cards, never over the speed or the limit. */
    const val AlertLeft = 300f
    const val AlertRight = 724f
    const val AlertTop = 66f

    /** The gap between the map's buttons and the radio card under them. */
    const val ButtonsAboveRadio = 12f
}

/** The map's padding in dp: Google keeps its logo and copyright inside it, and centres the camera in it. */
data class MapPadding(val start: Float, val top: Float, val end: Float, val bottom: Float)

/**
 * The start page's map padding. Left and right clear the cards by the same amount, so the car is in the
 * middle between them and Google's logo and copyright line, at the bottom left of the padding, are clear of
 * the speed card. The top pushes the car down to the level of the cards, where the picture has it.
 */
val StartPagePadding: MapPadding = run {
    val side = MapPageLayout.AlertLeft
    val mapHeight = MapPageLayout.MapBottom - MapPageLayout.MapTop
    val bottom = 8f
    // The car at the middle of the speed and radio cards' height, in the map's own coordinates.
    val car = (MapPageLayout.Speed.top + MapPageLayout.Speed.bottom) / 2 - MapPageLayout.MapTop
    MapPadding(start = side, top = 2 * car - mapHeight + bottom, end = side, bottom = bottom)
}

/** Below this speed the GPS heading is noise, so the camera keeps the heading it had. About 11 km/h. */
const val HeadingFromSpeedMps = 3f

/** A heading less sure than this is not used. */
const val HeadingAccuracyDegrees = 30f

/**
 * The camera's heading, in degrees: the car's [bearing] while it moves and the GPS trusts it, otherwise the
 * [previous] heading, so the map does not spin at a red light or while parked. Null until one is known.
 */
fun cameraHeading(previous: Float?, bearing: Float?, speedMps: Float?, bearingAccuracy: Float?): Float? {
    val trusted = bearing != null && speedMps != null && speedMps >= HeadingFromSpeedMps &&
        (bearingAccuracy == null || bearingAccuracy <= HeadingAccuracyDegrees)
    return if (trusted) bearing.mod(360f) else previous
}

/** The next turn as the start page's top bar shows it: [road] is left out when Google gives none. */
data class TopBarTurn(val road: String?, val meters: Int)

/** Only while guiding and Google is on the route; nothing while it finds a new one, as the turn may be old. */
fun topBarTurn(guiding: Boolean, turn: NextTurn?): TopBarTurn? {
    if (!guiding || turn == null || !turn.enRoute) return null
    val meters = turn.metersToTurn ?: return null
    return TopBarTurn(turn.road?.trim()?.takeIf { it.isNotEmpty() }, meters)
}

/**
 * The arrival card: the time left, the distance left when known, and [liveTraffic] only while the map
 * shows traffic that is live. Only while guiding, and only when Google has given the time left.
 */
data class ArrivalCard(val secondsLeft: Int, val metersLeft: Int?, val liveTraffic: Boolean)

fun arrivalCard(guiding: Boolean, turn: NextTurn?, online: Boolean, trafficShown: Boolean): ArrivalCard? {
    if (!guiding || turn == null) return null
    val seconds = turn.secondsLeft ?: return null
    return ArrivalCard(seconds, turn.metersLeft, liveTraffic = online && trafficShown)
}
