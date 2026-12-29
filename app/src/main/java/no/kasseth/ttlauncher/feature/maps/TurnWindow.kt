package no.kasseth.ttlauncher.feature.maps

import com.google.android.libraries.mapsplatform.turnbyturn.model.LaneDirection.LaneShape
import com.google.android.libraries.mapsplatform.turnbyturn.model.Maneuver

/*
 * The turn window's plain logic: when it shows, what it shows and how the turn is drawn, from the Navigation
 * SDK's Maneuver value. Plain Kotlin, so it can be tested. The window stands in place of the radio card on the
 * map start page, after Rune's map-turn-target picture (2026-12-28).
 */

/** The window opens this far before a turn, and stays while the next turn is this near too. */
const val TurnWindowMeters = 150

/** Google's updates come about once a second; one older than this is not shown, as the car may have turned. */
const val TurnDataOldMillis = 5_000L

/** How the way to go leaves the junction. */
enum class TurnKind { STRAIGHT, TURN, KEEP, FORK, ON_RAMP, OFF_RAMP, MERGE, U_TURN }

/** What a large icon stands for, where a drawing of roads would not help. */
enum class TurnIcon { DESTINATION, FERRY, FERRY_TRAIN }

/**
 * How a turn is drawn. Angles are in degrees from straight ahead, negative to the left: 45 is slight, 90 a
 * normal turn, 135 sharp, 180 back the way the car came.
 */
sealed interface TurnShape {
    data class Road(val angle: Float, val kind: TurnKind) : TurnShape

    /**
     * A roundabout entered from below, driven [clockwise] or not, left at [exit] degrees (0 straight on, 90 to
     * the right, ±180 back); null when Google does not say which way out.
     */
    data class Roundabout(val exit: Float?, val clockwise: Boolean) : TurnShape

    data class Large(val icon: TurnIcon) : TurnShape

    /** A value the launcher does not know: Google's own arrow is shown, large. */
    data object Google : TurnShape
}

private const val Slight = 45f
private const val Normal = 90f
private const val Sharp = 135f
private const val Back = 180f
private const val Keep = 25f
private const val Fork = 30f

/** The drawing for Google's [maneuver] (`Maneuver`); [TurnShape.Google] for one not known here. */
fun turnShape(maneuver: Int?): TurnShape = when (maneuver) {
    Maneuver.DEPART, Maneuver.STRAIGHT, Maneuver.NAME_CHANGE -> TurnShape.Road(0f, TurnKind.STRAIGHT)
    Maneuver.DESTINATION, Maneuver.DESTINATION_LEFT, Maneuver.DESTINATION_RIGHT -> TurnShape.Large(TurnIcon.DESTINATION)
    Maneuver.TURN_LEFT -> TurnShape.Road(-Normal, TurnKind.TURN)
    Maneuver.TURN_RIGHT -> TurnShape.Road(Normal, TurnKind.TURN)
    Maneuver.TURN_SLIGHT_LEFT -> TurnShape.Road(-Slight, TurnKind.TURN)
    Maneuver.TURN_SLIGHT_RIGHT -> TurnShape.Road(Slight, TurnKind.TURN)
    Maneuver.TURN_SHARP_LEFT -> TurnShape.Road(-Sharp, TurnKind.TURN)
    Maneuver.TURN_SHARP_RIGHT -> TurnShape.Road(Sharp, TurnKind.TURN)
    Maneuver.TURN_KEEP_LEFT -> TurnShape.Road(-Keep, TurnKind.KEEP)
    Maneuver.TURN_KEEP_RIGHT -> TurnShape.Road(Keep, TurnKind.KEEP)
    // Clockwise seen from above: round to the right and back.
    Maneuver.TURN_U_TURN_CLOCKWISE -> TurnShape.Road(Back, TurnKind.U_TURN)
    Maneuver.TURN_U_TURN_COUNTERCLOCKWISE -> TurnShape.Road(-Back, TurnKind.U_TURN)
    Maneuver.MERGE_UNSPECIFIED -> TurnShape.Road(0f, TurnKind.MERGE)
    Maneuver.MERGE_LEFT -> TurnShape.Road(-Keep, TurnKind.MERGE)
    Maneuver.MERGE_RIGHT -> TurnShape.Road(Keep, TurnKind.MERGE)
    Maneuver.FORK_LEFT -> TurnShape.Road(-Fork, TurnKind.FORK)
    Maneuver.FORK_RIGHT -> TurnShape.Road(Fork, TurnKind.FORK)
    Maneuver.ON_RAMP_UNSPECIFIED -> TurnShape.Road(0f, TurnKind.ON_RAMP)
    Maneuver.ON_RAMP_LEFT -> TurnShape.Road(-Normal, TurnKind.ON_RAMP)
    Maneuver.ON_RAMP_RIGHT -> TurnShape.Road(Normal, TurnKind.ON_RAMP)
    Maneuver.ON_RAMP_KEEP_LEFT -> TurnShape.Road(-Keep, TurnKind.ON_RAMP)
    Maneuver.ON_RAMP_KEEP_RIGHT -> TurnShape.Road(Keep, TurnKind.ON_RAMP)
    Maneuver.ON_RAMP_SLIGHT_LEFT -> TurnShape.Road(-Slight, TurnKind.ON_RAMP)
    Maneuver.ON_RAMP_SLIGHT_RIGHT -> TurnShape.Road(Slight, TurnKind.ON_RAMP)
    Maneuver.ON_RAMP_SHARP_LEFT -> TurnShape.Road(-Sharp, TurnKind.ON_RAMP)
    Maneuver.ON_RAMP_SHARP_RIGHT -> TurnShape.Road(Sharp, TurnKind.ON_RAMP)
    Maneuver.ON_RAMP_U_TURN_CLOCKWISE -> TurnShape.Road(Back, TurnKind.U_TURN)
    Maneuver.ON_RAMP_U_TURN_COUNTERCLOCKWISE -> TurnShape.Road(-Back, TurnKind.U_TURN)
    Maneuver.OFF_RAMP_UNSPECIFIED -> TurnShape.Road(Keep, TurnKind.OFF_RAMP)
    Maneuver.OFF_RAMP_LEFT -> TurnShape.Road(-Normal, TurnKind.OFF_RAMP)
    Maneuver.OFF_RAMP_RIGHT -> TurnShape.Road(Normal, TurnKind.OFF_RAMP)
    Maneuver.OFF_RAMP_KEEP_LEFT -> TurnShape.Road(-Keep, TurnKind.OFF_RAMP)
    Maneuver.OFF_RAMP_KEEP_RIGHT -> TurnShape.Road(Keep, TurnKind.OFF_RAMP)
    Maneuver.OFF_RAMP_SLIGHT_LEFT -> TurnShape.Road(-Slight, TurnKind.OFF_RAMP)
    Maneuver.OFF_RAMP_SLIGHT_RIGHT -> TurnShape.Road(Slight, TurnKind.OFF_RAMP)
    Maneuver.OFF_RAMP_SHARP_LEFT -> TurnShape.Road(-Sharp, TurnKind.OFF_RAMP)
    Maneuver.OFF_RAMP_SHARP_RIGHT -> TurnShape.Road(Sharp, TurnKind.OFF_RAMP)
    Maneuver.OFF_RAMP_U_TURN_CLOCKWISE -> TurnShape.Road(Back, TurnKind.U_TURN)
    Maneuver.OFF_RAMP_U_TURN_COUNTERCLOCKWISE -> TurnShape.Road(-Back, TurnKind.U_TURN)
    Maneuver.ROUNDABOUT_CLOCKWISE, Maneuver.ROUNDABOUT_EXIT_CLOCKWISE -> TurnShape.Roundabout(null, clockwise = true)
    Maneuver.ROUNDABOUT_COUNTERCLOCKWISE, Maneuver.ROUNDABOUT_EXIT_COUNTERCLOCKWISE -> TurnShape.Roundabout(null, clockwise = false)
    Maneuver.ROUNDABOUT_STRAIGHT_CLOCKWISE -> TurnShape.Roundabout(0f, clockwise = true)
    Maneuver.ROUNDABOUT_STRAIGHT_COUNTERCLOCKWISE -> TurnShape.Roundabout(0f, clockwise = false)
    Maneuver.ROUNDABOUT_LEFT_CLOCKWISE -> TurnShape.Roundabout(-Normal, clockwise = true)
    Maneuver.ROUNDABOUT_LEFT_COUNTERCLOCKWISE -> TurnShape.Roundabout(-Normal, clockwise = false)
    Maneuver.ROUNDABOUT_RIGHT_CLOCKWISE -> TurnShape.Roundabout(Normal, clockwise = true)
    Maneuver.ROUNDABOUT_RIGHT_COUNTERCLOCKWISE -> TurnShape.Roundabout(Normal, clockwise = false)
    Maneuver.ROUNDABOUT_SLIGHT_LEFT_CLOCKWISE -> TurnShape.Roundabout(-Slight, clockwise = true)
    Maneuver.ROUNDABOUT_SLIGHT_LEFT_COUNTERCLOCKWISE -> TurnShape.Roundabout(-Slight, clockwise = false)
    Maneuver.ROUNDABOUT_SLIGHT_RIGHT_CLOCKWISE -> TurnShape.Roundabout(Slight, clockwise = true)
    Maneuver.ROUNDABOUT_SLIGHT_RIGHT_COUNTERCLOCKWISE -> TurnShape.Roundabout(Slight, clockwise = false)
    Maneuver.ROUNDABOUT_SHARP_LEFT_CLOCKWISE -> TurnShape.Roundabout(-Sharp, clockwise = true)
    Maneuver.ROUNDABOUT_SHARP_LEFT_COUNTERCLOCKWISE -> TurnShape.Roundabout(-Sharp, clockwise = false)
    Maneuver.ROUNDABOUT_SHARP_RIGHT_CLOCKWISE -> TurnShape.Roundabout(Sharp, clockwise = true)
    Maneuver.ROUNDABOUT_SHARP_RIGHT_COUNTERCLOCKWISE -> TurnShape.Roundabout(Sharp, clockwise = false)
    // All the way round: clockwise ends at +180, counterclockwise at -180 (roundaboutSweep).
    Maneuver.ROUNDABOUT_U_TURN_CLOCKWISE -> TurnShape.Roundabout(Back, clockwise = true)
    Maneuver.ROUNDABOUT_U_TURN_COUNTERCLOCKWISE -> TurnShape.Roundabout(-Back, clockwise = false)
    Maneuver.FERRY_BOAT -> TurnShape.Large(TurnIcon.FERRY)
    Maneuver.FERRY_TRAIN -> TurnShape.Large(TurnIcon.FERRY_TRAIN)
    else -> TurnShape.Google
}

/**
 * How far round a roundabout the way goes, in degrees, from the entry at the bottom to [exit]: always
 * forward in the way it is driven, more than 0 and at most 360. Counterclockwise (right-hand traffic), a
 * right exit is a quarter, straight on a half, a left exit three quarters.
 */
fun roundaboutSweep(exit: Float, clockwise: Boolean): Float {
    val sweep = if (clockwise) exit + Back else Back - exit
    return when {
        sweep <= 0f -> sweep + 360f
        sweep > 360f -> sweep - 360f
        else -> sweep
    }
}

/** One lane at the turn: its arrows' angles, and whether Google says to take it. */
data class TurnLane(val angles: List<Float>, val recommended: Boolean)

/** A lane's arrow from Google's `LaneDirection.LaneShape`; null for an unknown shape. */
fun laneAngle(shape: Int): Float? = when (shape) {
    LaneShape.STRAIGHT -> 0f
    LaneShape.SLIGHT_LEFT -> -Slight
    LaneShape.SLIGHT_RIGHT -> Slight
    LaneShape.NORMAL_LEFT -> -Normal
    LaneShape.NORMAL_RIGHT -> Normal
    LaneShape.SHARP_LEFT -> -Sharp
    LaneShape.SHARP_RIGHT -> Sharp
    LaneShape.U_TURN_LEFT -> -Back
    LaneShape.U_TURN_RIGHT -> Back
    else -> null
}

/**
 * Lanes are shown only when they help: two or more, with at least one Google says to take, and not all of
 * them, and every lane with an arrow it knows.
 */
fun lanesShown(lanes: List<TurnLane>): List<TurnLane> {
    if (lanes.size < 2 || lanes.any { it.angles.isEmpty() }) return emptyList()
    val taken = lanes.count { it.recommended }
    return if (taken in 1 until lanes.size) lanes else emptyList()
}

/** What the turn window shows; [progress] is 0 where it opens and 1 at the turn. */
data class TurnWindowContent(
    val meters: Int,
    val road: String?,
    val shape: TurnShape,
    val lanes: List<TurnLane>,
    /** The roundabout's exit to take, counted by Google; only in a roundabout, only when Google gives it. */
    val exitNumber: Int?,
    val progress: Float,
)

/** 0 at [TurnWindowMeters] before the turn, 1 at it. */
fun turnProgress(meters: Int): Float = (1f - meters.toFloat() / TurnWindowMeters).coerceIn(0f, 1f)

/**
 * The window while guiding, when Google is on the route, the next turn is [TurnWindowMeters] or nearer and
 * the update is fresh; null otherwise. It closes after the turn by itself, as Google then gives the next one,
 * and stays when that is near too. [now] and the turn's time are elapsed-realtime milliseconds.
 */
fun turnWindow(guiding: Boolean, turn: NextTurn?, now: Long): TurnWindowContent? {
    if (!guiding || turn == null || !turn.enRoute) return null
    val meters = turn.metersToTurn ?: return null
    if (meters < 0 || meters > TurnWindowMeters) return null
    val at = turn.at ?: return null
    if (now - at > TurnDataOldMillis) return null
    val shape = turnShape(turn.maneuver)
    return TurnWindowContent(
        meters = meters,
        road = turn.road?.trim()?.takeIf { it.isNotEmpty() },
        shape = shape,
        lanes = lanesShown(turn.lanes),
        exitNumber = turn.roundaboutExit?.takeIf { shape is TurnShape.Roundabout && it > 0 },
        progress = turnProgress(meters),
    )
}

/**
 * The page with the turn window open: the window in place of the radio card, from the arrival card's top to
 * the radio card's bottom; the map's buttons in a column at its left; the alerts and the map's padding ending
 * left of the buttons, so neither the window nor the buttons cover an alert.
 */
fun MapPageGeometry.withTurnWindow(): MapPageGeometry {
    val window = DpRect(radio.left, arrival.top, radio.right, radio.bottom)
    val gap = MapPageLayout.ButtonsAboveRadio * scale
    // The buttons are drawn at their real size, not scaled with the cards.
    val across = Touch
    val buttons = DpRect(window.left - gap - across, window.top, window.left - gap, window.bottom)
    val alerts = alerts.copy(right = buttons.left - MapPageLayout.AlertGap * scale)
    return copy(turnWindow = window, buttons = buttons, alerts = alerts, padding = padding.copy(end = width - alerts.right))
}
