package no.kasseth.ttlauncher.feature.maps

import kotlin.math.max
import kotlin.math.min

/*
 * The map start page's plain logic: where its cards are, the map's padding, the camera's heading and what
 * the top bar and the arrival card show. Plain Kotlin, so it can be tested. The places are given in dp on the
 * 1024 x 600 screen at 160 dpi, after Rune's map-turn-target picture (2026-12-28), and scaled to the space a
 * screen has ([mapPageGeometry]).
 */

/** A rectangle in dp on the screen. */
data class DpRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width get() = right - left
    val height get() = bottom - top

    fun overlaps(other: DpRect) = left < other.right && other.left < right && top < other.bottom && other.top < bottom
}

/** The places in the picture, on the page Rune's pictures show: 1024 dp across, the dock below at 518. */
object MapPageLayout {
    const val Width = 1024f

    /** The top bar is the same on every screen and is not scaled, as the Home corner is everywhere. */
    const val MapTop = 56f
    const val MapBottom = 518f

    val Arrival = DpRect(19f, 83f, 285f, 151f)
    val Speed = DpRect(27f, 353f, 285f, 491f)
    val Radio = DpRect(739f, 353f, 997f, 491f)

    /** Alerts stand at the top between the cards, this far from them and below the top bar. */
    const val AlertGap = 15f
    const val AlertBelowBar = 10f

    /** The map's buttons stand this far above the radio card. */
    const val ButtonsAboveRadio = 12f

    /** The least room between the arrival card and the speed card. */
    const val CardsApart = 12f

    /** The notes about the position and traffic stand this far above the map's bottom, over Google's logo. */
    const val NotesAboveBottom = 36f

    /** The padding's bottom, under Google's logo. */
    const val PaddingBottom = 8f
}

/** Every touch area is this large where there is room, and never smaller than [MinTouch]. */
const val Touch = 64f
const val MinTouch = 48f

/** The page is never scaled smaller than this; a screen that small would need its own layout. */
private const val MinScale = 0.5f

/** The map's padding in dp: Google keeps its logo and copyright inside it, and centres the camera in it. */
data class MapPadding(val start: Float, val top: Float, val end: Float, val bottom: Float)

/**
 * Where the start page's parts are on a page [width] x [height] dp (from the top of the screen to the dock),
 * in dp from its top left. [scale] is how much the cards and their contents are scaled from the picture: never
 * larger, smaller only when the page has less room. The radio card is anchored to the right, the speed and
 * radio cards to the dock, the arrival card to the top left. Alerts and notes stand between the cards.
 */
data class MapPageGeometry(
    val width: Float,
    val height: Float,
    val scale: Float,
    val arrival: DpRect,
    val speed: DpRect,
    val radio: DpRect,
    val alerts: DpRect,
    /** The map's buttons stand in here, above the radio card. */
    val buttons: DpRect,
    val padding: MapPadding,
    val notesAboveBottom: Float,
    /** The turn window, in place of the radio card, while it is open ([withTurnWindow]); else null. */
    val turnWindow: DpRect? = null,
) {
    val mapTop get() = MapPageLayout.MapTop
    val mapHeight get() = height - MapPageLayout.MapTop

    /** The size, in the scaled dp the cards are drawn in, that keeps a touch area at least [MinTouch] real dp. */
    fun touch(size: Float = Touch): Float = max(size, MinTouch / scale)
}

fun mapPageGeometry(width: Float, height: Float): MapPageGeometry {
    val l = MapPageLayout
    val mapHeight = height - l.MapTop
    val arrivalTop = l.Arrival.top - l.MapTop
    val bottomGap = l.MapBottom - l.Speed.bottom
    val sideGap = l.Width - l.Radio.right
    // Down the left: the arrival card, room, the speed card. Down the right: a row of the map's buttons, which
    // are never smaller than 48 real dp, then the radio card.
    val left = arrivalTop + l.Arrival.height + l.CardsApart + l.Speed.height + bottomGap
    val right = arrivalTop + l.ButtonsAboveRadio + l.Radio.height + bottomGap
    val scale = minOf(1f, width / l.Width, mapHeight / left, (mapHeight - MinTouch) / right).coerceAtLeast(MinScale)

    val arrival = DpRect(
        l.Arrival.left * scale,
        l.MapTop + arrivalTop * scale,
        (l.Arrival.left + l.Arrival.width) * scale,
        l.MapTop + (arrivalTop + l.Arrival.height) * scale,
    )
    val cardBottom = height - bottomGap * scale
    val cardTop = cardBottom - l.Speed.height * scale
    val speed = DpRect(l.Speed.left * scale, cardTop, (l.Speed.left + l.Speed.width) * scale, cardBottom)
    val radio = DpRect(width - (sideGap + l.Radio.width) * scale, cardTop, width - sideGap * scale, cardBottom)
    val alerts = DpRect(
        speed.right + l.AlertGap * scale,
        l.MapTop + l.AlertBelowBar * scale,
        radio.left - l.AlertGap * scale,
        cardTop,
    )
    val buttons = DpRect(radio.left, arrival.top, radio.right, cardTop - l.ButtonsAboveRadio * scale)
    // The same on both sides, so the car is in the middle between the cards; the top puts it at their height.
    val bottom = l.PaddingBottom * scale
    val car = (cardTop + cardBottom) / 2 - l.MapTop
    val padding = MapPadding(
        start = alerts.left,
        top = max(0f, 2 * car - mapHeight + bottom),
        end = width - alerts.right,
        bottom = bottom,
    )
    return MapPageGeometry(width, height, scale, arrival, speed, radio, alerts, buttons, padding, l.NotesAboveBottom * scale)
}

/** How the map's [count] round buttons stand in their place: one above the other where they fit, else in a row. */
data class MapButtonsPlacement(val size: Float, val gap: Float, val inRow: Boolean)

fun mapButtonsPlacement(area: DpRect, count: Int): MapButtonsPlacement {
    val n = count.coerceAtLeast(1)
    fun fits(length: Float, size: Float, gap: Float) = n * size + (n - 1) * gap <= length
    return when {
        fits(area.height, Touch, 12f) -> MapButtonsPlacement(Touch, 12f, inRow = false)
        area.height >= Touch && fits(area.width, Touch, 12f) -> MapButtonsPlacement(Touch, 12f, inRow = true)
        else -> {
            val across = (area.width - (n - 1) * 8f) / n
            MapButtonsPlacement(min(min(Touch, area.height), across).coerceAtLeast(MinTouch), 8f, inRow = true)
        }
    }
}

/**
 * Where the next turn stands in the top bar, in dp from the left, after the picture: the road name centred at
 * the middle (512 of 1024), the distance ending at 729 and the arrow at 752-776, scaled with the width. When the
 * signs at the right are nearer, the distance and arrow move left of them. The road name's box ends [Gap] short of
 * the name tab and of the distance, so a long name is cut with dots there; it is centred on the middle while it
 * can be, and null when there is no room for it.
 */
data class TurnPlaces(val nameLeft: Float, val nameRight: Float, val distanceRight: Float, val arrowLeft: Float) {
    val hasName get() = nameRight - nameLeft >= MinNameWidth
}

const val TurnArrow = 24f
private const val Gap = 12f
private const val MinNameWidth = 40f

fun topBarTurnPlaces(width: Float, tabRight: Float, signsLeft: Float, distanceWidth: Float): TurnPlaces {
    val sx = width / MapPageLayout.Width
    val centre = width / 2
    var distanceRight = centre + (729f - 512f) * sx
    var arrowLeft = centre + (752f - 512f) * sx
    val overflow = arrowLeft + TurnArrow + Gap - signsLeft
    if (overflow > 0) {
        distanceRight -= overflow
        arrowLeft -= overflow
    }
    val distanceLeft = distanceRight - distanceWidth
    val from = tabRight + Gap
    val to = distanceLeft - Gap
    val half = min(centre - from, to - centre)
    return if (half * 2 >= MinNameWidth) {
        TurnPlaces(centre - half, centre + half, distanceRight, arrowLeft)
    } else {
        TurnPlaces(from, max(from, to), distanceRight, arrowLeft)
    }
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
