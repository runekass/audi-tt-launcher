package no.kasseth.ttlauncher.feature.road

import java.time.LocalDateTime
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import no.kasseth.ttlauncher.feature.alerts.Alert
import no.kasseth.ttlauncher.feature.alerts.AlertLevel
import no.kasseth.ttlauncher.feature.alerts.AlertType
import no.kasseth.ttlauncher.feature.speed.LimitPlacement
import no.kasseth.ttlauncher.feature.speed.LimitStretch

/** A change of limit is shown from this long before it, as a camera is. */
private const val NextLimitLeadSeconds = 15.0
private const val MinNextLimitMeters = 100.0

/** A change this close ahead is where the car already is: the sign shows it. */
private const val NearestChangeMeters = 5.0

/** The limit just past a change is read this far in, clear of rounding at the change itself. */
private const val ProbeMeters = 1.0

/** A change shown and then gone from ahead this close to the car was passed. */
private const val PassedMeters = 30.0

private const val AlertLifeMillis = 3_000L

/** Ends of placements this many metres apart count as touching: rounding at a node must not open a gap. */
private const val Slack = 0.01

/** The same for relative positions on a sequence. */
private const val PositionSlack = 1e-6

/** The speed limits by the sequence they are placed on. */
class LimitIndex(stretches: Collection<LimitStretch>) {
    private val bySequence: Map<Long, List<Pair<LimitStretch, LimitPlacement>>> =
        stretches.flatMap { stretch -> stretch.placements.map { stretch to it } }.groupBy { it.second.sequence }

    val isEmpty: Boolean get() = bySequence.isEmpty()

    fun on(sequence: Long): List<Pair<LimitStretch, LimitPlacement>> = bySequence[sequence].orEmpty()
}

/** Limit [stretch] holds on the road ahead from [startMeters] to [endMeters] ahead of the car. */
data class LimitAhead(val stretch: LimitStretch, val startMeters: Double, val endMeters: Double)

/**
 * The limits on [pieces] of the road ahead that hold for the way the car drives: placed on the piece's own
 * sequence or, on a divided road, on its centre line. Limits on other roads, however close, never count.
 */
fun limitsAhead(pieces: List<AheadPiece>, index: LimitIndex): List<LimitAhead> {
    if (index.isEmpty) return emptyList()
    val found = mutableListOf<LimitAhead>()
    for (piece in pieces) {
        val link = piece.link
        if (link.length <= 0.0) continue
        val low = min(piece.fromOffset, piece.toOffset)
        val high = max(piece.fromOffset, piece.toOffset)
        fun add(stretch: LimitStretch, a: Double, b: Double) {
            val from = max(min(a, b), low)
            val to = min(max(a, b), high)
            if (to < from - Slack) return
            val one = piece.startMeters + abs(from - piece.fromOffset)
            val two = piece.startMeters + abs(to - piece.fromOffset)
            found += LimitAhead(stretch, min(one, two), max(one, two))
        }
        // The piece's own sequence: driven forward is the sequence's own way.
        val span = link.to - link.from
        if (span > 0) {
            for ((stretch, placement) in index.on(link.sequence)) {
                if (!placement.travel.holdsFor(piece.forward)) continue
                add(stretch, (placement.from - link.from) / span * link.length, (placement.to - link.from) / span * link.length)
            }
        }
        val parent = link.parent ?: continue
        val pLow = min(parent.from, parent.to)
        val pHigh = max(parent.from, parent.to)
        if (pHigh <= pLow) continue
        val alongParent = piece.forward == parent.with
        fun offsetOf(at: Double): Double {
            val share = ((at - pLow) / (pHigh - pLow)).coerceIn(0.0, 1.0)
            return (if (parent.with) share else 1 - share) * link.length
        }
        for ((stretch, placement) in index.on(parent.sequence)) {
            if (!placement.travel.holdsFor(alongParent)) continue
            if (placement.to < pLow - PositionSlack || placement.from > pHigh + PositionSlack) continue
            add(stretch, offsetOf(placement.from), offsetOf(placement.to))
        }
    }
    return found
}

/**
 * The limit [meters] ahead: the one ordinary limit there, or a variable limit there while its schedule
 * holds. Null when it cannot be known: no limit, two that differ, or a variable limit whose schedule is not
 * known.
 */
internal fun limitAt(meters: Double, ahead: List<LimitAhead>, now: LocalDateTime): LimitAhead? {
    val there = ahead.filter { meters >= it.startMeters - Slack && meters <= it.endMeters + Slack }
    val ordinary = there.filter { it.stretch.rule == null }
    if (ordinary.map { it.stretch.kmh }.toSet().size != 1) return null
    val variable = there.filter { it.stretch.rule != null }
    if (variable.any { it.stretch.rule!!.appliesAt(now) == null }) return null
    return variable.filter { it.stretch.rule!!.appliesAt(now) == true }.minByOrNull { it.stretch.kmh } ?: ordinary.first()
}

/** The first limit on the road ahead that differs from the one where the car is, [meters] ahead. */
data class LimitChange(val stretch: LimitStretch, val meters: Double) {
    val kmh: Int get() = stretch.kmh
}

/**
 * The next place within [maxMeters] where the limit is no longer [currentKmh], following the road ahead
 * from limit to limit. Null when there is none, or when the limit on the way there cannot be known, since
 * the change could then be earlier.
 */
internal fun nextLimitChange(ahead: List<LimitAhead>, currentKmh: Int, maxMeters: Double, now: LocalDateTime): LimitChange? {
    val ends = ahead.flatMap { listOf(it.startMeters, it.endMeters) }
        .filter { it >= NearestChangeMeters && it <= maxMeters }
        .distinct()
        .sorted()
    for (end in ends) {
        val after = limitAt(end + ProbeMeters, ahead, now) ?: return null
        if (after.stretch.kmh != currentKmh) return LimitChange(after.stretch, end)
    }
    return null
}

/** What to tell the alert centre about the limit ahead after one position. */
data class NextLimitPlan(val posts: List<Alert>, val passed: List<String>)

/**
 * The next speed limit, such as "60 in 300 m", alerted 15 s before it like a camera when the limit on the
 * car's road ahead differs from the one on the sign. Found by where NVDB places the limits on the road, on
 * the car's own road and in its direction only. A chime only when the limit drops and the car is over the
 * new one, as the speed warning judges it; otherwise an icon. Nothing while the road is unsure, and nothing
 * when the limit where the car is does not agree with the speed sign, since one of them is then wrong.
 */
class NextLimitPlanner {
    private var shown: Pair<String, Double>? = null

    /**
     * [liveKmh] is the speed sign's limit when live; in a tunnel, on an estimated position, the road's own is
     * used instead. [keptKmh] is the limit the sign keeps while it cannot match the current one, as on some
     * divided roads; on a sure road position the road's limit is used when it is the same. [warningSpeed] is the speed over which the speed warning counts the car as over a limit.
     */
    fun update(
        position: RoadPosition?,
        pieces: List<AheadPiece>,
        index: LimitIndex,
        liveKmh: Int?,
        speedKmh: Int?,
        warningSpeed: (Int) -> Int,
        now: Long,
        today: LocalDateTime = LocalDateTime.now(),
        keptKmh: Int? = null,
    ): NextLimitPlan {
        val speed = position?.speedMps?.toDouble()
        val ahead = if (position != null && position.certainty != Certainty.UNSURE) limitsAhead(pieces, index) else emptyList()
        // The limit where the car is, by the road; it must agree with a live sign, and stands in for it in a
        // tunnel. On a sure road it also stands when it is the limit the sign keeps, so nothing shown disagrees.
        val current = limitAt(ProbeMeters, ahead, today)?.stretch?.kmh?.takeIf { road ->
            when {
                liveKmh != null -> liveKmh == road
                position?.certainty == Certainty.ESTIMATED -> true
                else -> position?.certainty == Certainty.SURE && keptKmh == road
            }
        }
        val lead = max(MinNextLimitMeters, (speed ?: 0.0) * NextLimitLeadSeconds)
        val change = current?.let { nextLimitChange(ahead, it, lead, today) }
        val key = change?.let(::limitKey)
        val passed = mutableListOf<String>()
        shown?.let { (lastKey, lastMeters) ->
            if (lastKey != key && lastMeters <= max(PassedMeters, (speed ?: 0.0) * 2)) passed += lastKey
        }
        shown = null
        if (change == null || key == null || current == null) return NextLimitPlan(emptyList(), passed)
        shown = key to change.meters
        val drop = change.kmh < current
        val over = speedKmh != null && speedKmh > warningSpeed(change.kmh)
        val alert = Alert(
            key = key,
            type = AlertType.NEW_LIMIT,
            expiresAt = now + AlertLifeMillis,
            wants = if (drop && over) AlertLevel.CHIME else AlertLevel.ICON,
            metersAway = change.meters.roundToInt(),
            secondsAway = speed?.takeIf { it >= 1.0 }?.let { (change.meters / it).roundToInt() },
            limitKmh = change.kmh,
        )
        return NextLimitPlan(listOf(alert), passed)
    }

    fun reset() {
        shown = null
    }
}

/** The alert centre's key for the change into limit stretch [change]. */
fun limitKey(change: LimitChange) = "limit-${change.stretch.id}-${change.kmh}"
