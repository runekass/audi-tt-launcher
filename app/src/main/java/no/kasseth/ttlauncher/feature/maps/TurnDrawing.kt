package no.kasseth.ttlauncher.feature.maps

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * The geometry of the turn window's drawings, in plain Kotlin so its bounds can be tested; the card only paints
 * it. Angles of a turn are degrees from straight up, positive to the right, as in TurnShape. The car always
 * comes from the bottom middle.
 */

/** Where a drawing is used: the large picture with roads and glow, the small sign at the top, or one lane. */
enum class TurnStyle { PICTURE, SIGN, LANE }

/** A part of a line. An arc's angles are as in Compose's `Path.arcTo`: 0 is to the right, positive is clockwise. */
sealed interface TurnSegment {
    data class Line(val to: Offset) : TurnSegment
    data class Curve(val control: Offset, val to: Offset) : TurnSegment
    data class Arc(val centre: Offset, val radius: Float, val startDegrees: Float, val sweepDegrees: Float) : TurnSegment
}

/** A line from [start] through [segments]. */
data class TurnLine(val start: Offset, val segments: List<TurnSegment>)

/** A ring road. */
data class TurnRing(val centre: Offset, val radius: Float)

/**
 * One drawing: the roads (only those Google's manoeuvre says are there), the way to go, its head as a filled
 * triangle (tip, left, right), and the widths to draw them in.
 */
data class TurnDrawing(
    val roads: List<TurnLine>,
    val ring: TurnRing?,
    val arrow: TurnLine,
    val head: List<Offset>,
    val roadWidth: Float,
    val arrowWidth: Float,
    val glow: Boolean,
)

/** The glow's widest stroke, as a share of the arrow's width. */
const val ArrowGlowWidth = 3.2f

/** The head reaches this far past the line's end, and its back corners this far out to each side. */
private const val HeadLength = 1.2f
private const val HeadBack = 0.6f
private const val HeadHalfWidth = 1.25f

/** Room kept free round the arrow's end, as a share of the arrow's width: its glow, or else its head's corners. */
private val EndRoomGlow = ArrowGlowWidth / 2
private val EndRoomPlain = sqrt(HeadBack * HeadBack + HeadHalfWidth * HeadHalfWidth)

/** Free room at the drawing's edge beyond the arrow and its glow, in pixels. */
private const val EdgeMargin = 2f

fun direction(angle: Float): Offset {
    val r = Math.toRadians(angle.toDouble())
    return Offset(sin(r).toFloat(), -cos(r).toFloat())
}

/** The roundabout's ring in the picture: above the middle, so the way in has room below it. */
fun roundaboutRing(w: Float, h: Float) = TurnRing(Offset(w / 2, h * 0.42f), min(w * 0.24f, h * 0.2f))

/** Room left round the small ring of the sign and a lane, as a share of the arrow's width. */
private const val SmallRingRoom = 1.1f

/**
 * The ring of the small sign and a lane: in the middle of the arrow's box and small enough that the way in
 * and every exit, up, down or to a side, have a straight part longer than the arrow is wide.
 */
private fun smallRing(box: Rect, width: Float) =
    TurnRing(box.center, max(min(box.width, box.height) / 2 - width * SmallRingRoom, width * 0.5f))

/**
 * The way the arrow's head points: out of the roundabout along the exit, up for straight on and a merge, down
 * for a U-turn, else along the turn. Null for a roundabout whose exit Google did not give.
 */
fun wayOut(shape: TurnShape): Offset? = when (shape) {
    is TurnShape.Roundabout -> shape.exit?.let { direction(it) }
    is TurnShape.Road -> when (shape.kind) {
        TurnKind.STRAIGHT, TurnKind.MERGE -> Offset(0f, -1f)
        TurnKind.U_TURN -> Offset(0f, 1f)
        else -> direction(shape.angle)
    }
    else -> null
}

/** The drawing of [shape] in a box of [w] x [h], or null for a shape drawn as an icon. */
fun turnDrawing(shape: TurnShape, w: Float, h: Float, style: TurnStyle): TurnDrawing? {
    if (shape !is TurnShape.Road && shape !is TurnShape.Roundabout) return null
    val small = min(w, h)
    val road = small * 0.17f
    val width = when (style) {
        TurnStyle.PICTURE -> road * 0.42f
        TurnStyle.SIGN -> w * 0.13f
        TurnStyle.LANE -> w * 0.12f
    }
    val glow = style == TurnStyle.PICTURE
    // The arrow's ends stay this far from every edge, so its head and glow are inside.
    val inset = width * (if (glow) EndRoomGlow else EndRoomPlain) + EdgeMargin
    val box = Rect(inset, inset, w - inset, h - inset)
    val ring = if (style == TurnStyle.PICTURE) roundaboutRing(w, h) else smallRing(box, width)
    val geometry = Geometry(w, h, small, box, ring, width)
    val arrow = geometry.arrow(shape)
    return TurnDrawing(
        roads = if (style == TurnStyle.PICTURE) geometry.roads(shape) else emptyList(),
        ring = if (style == TurnStyle.PICTURE && shape is TurnShape.Roundabout) ring else null,
        arrow = arrow,
        head = head(arrow, width, wayOut(shape)),
        roadWidth = road,
        arrowWidth = width,
        glow = glow,
    )
}

/** How far from [from] along the unit [d] stays inside [box], at most [most]. */
private fun reach(from: Offset, d: Offset, box: Rect, most: Float): Float {
    var t = most
    if (d.x > 0f) t = min(t, (box.right - from.x) / d.x)
    if (d.x < 0f) t = min(t, (box.left - from.x) / d.x)
    if (d.y > 0f) t = min(t, (box.bottom - from.y) / d.y)
    if (d.y < 0f) t = min(t, (box.top - from.y) / d.y)
    return max(t, 0f)
}

private class Geometry(val w: Float, val h: Float, small: Float, val box: Rect, val ring: TurnRing, val width: Float) {
    val cx = w / 2
    val junction = Offset(cx, h * 0.5f)
    val roadFar = small * 0.62f
    val arrowFar = small * 0.5f
    val bend = small * 0.12f
    val start = Offset(cx, box.bottom)

    fun line(from: Offset, to: Offset) = TurnLine(from, listOf(TurnSegment.Line(to)))

    /** The arrow's end: [most] along [d] from [from], or less where the box ends. */
    fun end(from: Offset, d: Offset, most: Float) = from + d * reach(from, d, box, most)

    fun roads(shape: TurnShape): List<TurnLine> = when (shape) {
        // The ring, the way in and the exit to take; Google says nothing of the others.
        is TurnShape.Roundabout -> {
            listOfNotNull(
                line(Offset(cx, h), ring.centre + Offset(0f, ring.radius)),
                shape.exit?.takeIf { abs(it) < 180f }?.let { e ->
                    val d = direction(e)
                    line(ring.centre + d * ring.radius, ring.centre + d * (ring.radius + roadFar))
                },
            )
        }
        is TurnShape.Road -> when (shape.kind) {
            TurnKind.STRAIGHT -> listOf(line(Offset(cx, h), Offset(cx, 0f)))
            TurnKind.U_TURN -> listOf(uTurn(shape.angle, startY = h, endY = h))
            // The manoeuvre itself says the other way is there.
            TurnKind.KEEP, TurnKind.FORK -> listOf(
                line(Offset(cx, h), junction),
                line(junction, junction + direction(-abs(shape.angle)) * roadFar),
                line(junction, junction + direction(abs(shape.angle)) * roadFar),
            )
            TurnKind.MERGE -> {
                val side = -sign(shape.angle)
                val car = if (side == 0f) Offset(cx, h) else Offset(cx + side * w * 0.3f, h)
                val other = if (side == 0f) Offset(cx - w * 0.3f, h) else Offset(cx, h)
                listOf(line(other, junction), line(car, junction), line(junction, Offset(cx, 0f)))
            }
            TurnKind.OFF_RAMP -> {
                val ramp = Offset(cx, h * 0.62f)
                listOf(line(Offset(cx, h), Offset(cx, 0f)), line(ramp, ramp + direction(shape.angle) * roadFar))
            }
            // Only the car's road to the junction and the road to take: no made-up road on or opposite.
            TurnKind.TURN, TurnKind.ON_RAMP -> listOf(
                line(Offset(cx, h), junction),
                line(junction, junction + direction(shape.angle) * roadFar),
            )
        }
        else -> emptyList()
    }

    /** Up, round and back down beside, to the side [angle] says. */
    fun uTurn(angle: Float, startY: Float, endY: Float): TurnLine {
        val s = sign(angle).takeIf { it != 0f } ?: -1f
        val r = w * 0.17f
        val x0 = cx - s * r
        val top = h * 0.3f
        return TurnLine(
            Offset(x0, startY),
            listOf(
                TurnSegment.Line(Offset(x0, top + r)),
                TurnSegment.Arc(Offset(cx, top + r), r, if (s > 0) 180f else 0f, if (s > 0) 180f else -180f),
                TurnSegment.Line(Offset(x0 + 2 * s * r, endY)),
            ),
        )
    }

    fun arrow(shape: TurnShape): TurnLine = when (shape) {
        is TurnShape.Roundabout -> {
            val exit = shape.exit
            // A whole round is drawn just short of 360, as a path's arc of 360 draws nothing.
            val sweep = if (exit == null) 90f else roundaboutSweep(exit, shape.clockwise).coerceAtMost(359f)
            val parts = mutableListOf<TurnSegment>(
                TurnSegment.Line(ring.centre + Offset(0f, ring.radius)),
                TurnSegment.Arc(ring.centre, ring.radius, 90f, if (shape.clockwise) sweep else -sweep),
            )
            if (exit != null) parts += TurnSegment.Line(end(ring.centre, direction(exit), ring.radius + arrowFar * 0.9f))
            TurnLine(start, parts)
        }
        is TurnShape.Road -> when (shape.kind) {
            TurnKind.STRAIGHT -> TurnLine(start, listOf(TurnSegment.Line(Offset(cx, box.top))))
            TurnKind.U_TURN -> uTurn(shape.angle, startY = box.bottom, endY = box.bottom)
            TurnKind.MERGE -> {
                val side = -sign(shape.angle)
                TurnLine(
                    Offset(cx + side * w * 0.3f * 0.88f, box.bottom),
                    listOf(TurnSegment.Line(junction), TurnSegment.Line(Offset(cx, box.top))),
                )
            }
            TurnKind.OFF_RAMP -> bent(Offset(cx, h * 0.62f), shape.angle)
            else -> bent(junction, shape.angle)
        }
        else -> TurnLine(start, emptyList())
    }

    /**
     * Up to [turnAt], a soft bend, then out along [angle] as far as there is room. A way back down is bent higher
     * where the box is too short below for a straight part one arrow width long after the bend.
     */
    fun bent(turnAt: Offset, angle: Float): TurnLine {
        val d = direction(angle)
        val at = if (d.y > 0f) Offset(turnAt.x, min(turnAt.y, box.bottom - (bend + width + 1f) * d.y)) else turnAt
        return TurnLine(
            start,
            listOf(
                TurnSegment.Line(Offset(cx, at.y + bend)),
                TurnSegment.Curve(at, at + d * bend),
                TurnSegment.Line(end(at, d, arrowFar)),
            ),
        )
    }
}

/** Points along the line, every few pixels, for the head's direction and for the bounds. */
fun TurnLine.points(step: Float = 1f): List<Offset> {
    val out = mutableListOf(start)
    var at = start
    for (s in segments) {
        when (s) {
            is TurnSegment.Line -> {
                val n = max(1, ((s.to - at).getDistance() / step).toInt())
                for (i in 1..n) out += lerp(at, s.to, i / n.toFloat())
                at = s.to
            }
            is TurnSegment.Curve -> {
                val n = max(2, (((s.control - at).getDistance() + (s.to - s.control).getDistance()) / step).toInt())
                for (i in 1..n) {
                    val t = i / n.toFloat()
                    out += lerp(lerp(at, s.control, t), lerp(s.control, s.to, t), t)
                }
                at = s.to
            }
            is TurnSegment.Arc -> {
                val n = max(2, (abs(s.sweepDegrees) / 180f * Math.PI.toFloat() * s.radius / step).toInt())
                for (i in 0..n) {
                    val a = Math.toRadians((s.startDegrees + s.sweepDegrees * i / n).toDouble())
                    out += s.centre + Offset(cos(a).toFloat(), sin(a).toFloat()) * s.radius
                }
                at = out.last()
            }
        }
    }
    return out
}

private fun lerp(a: Offset, b: Offset, t: Float) = a + (b - a) * t

/**
 * The head at the line's end: tip, left corner, right corner. It points the [way] out when that is known, not
 * along the line's last points, which on a short exit would still be the ring's arc; else along the last part.
 */
private fun head(line: TurnLine, width: Float, way: Offset?): List<Offset> {
    val points = line.points(0.5f)
    val end = points.last()
    val back = points.lastOrNull { (end - it).getDistance() >= width * 0.5f } ?: points.first()
    val d = way ?: (end - back).let { v -> val n = v.getDistance(); if (n == 0f) Offset(0f, -1f) else v / n }
    val normal = Offset(-d.y, d.x)
    return listOf(
        end + d * width * HeadLength,
        end - d * width * HeadBack + normal * width * HeadHalfWidth,
        end - d * width * HeadBack - normal * width * HeadHalfWidth,
    )
}

/** Everything the arrow paints: its line with the glow or round ends, and its head. */
fun TurnDrawing.arrowBounds(): Rect {
    val half = arrowWidth * (if (glow) ArrowGlowWidth else 1f) / 2
    val line = arrow.points()
    return Rect(
        min(line.minOf { it.x } - half, head.minOf { it.x }),
        min(line.minOf { it.y } - half, head.minOf { it.y }),
        max(line.maxOf { it.x } + half, head.maxOf { it.x }),
        max(line.maxOf { it.y } + half, head.maxOf { it.y }),
    )
}
