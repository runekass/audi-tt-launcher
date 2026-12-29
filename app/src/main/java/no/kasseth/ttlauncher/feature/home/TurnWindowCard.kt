package no.kasseth.ttlauncher.feature.home

import android.graphics.Bitmap
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.feature.maps.TurnIcon
import no.kasseth.ttlauncher.feature.maps.TurnKind
import no.kasseth.ttlauncher.feature.maps.TurnLane
import no.kasseth.ttlauncher.feature.maps.TurnShape
import no.kasseth.ttlauncher.feature.maps.TurnWindowContent
import no.kasseth.ttlauncher.feature.maps.formatDistance
import no.kasseth.ttlauncher.feature.maps.roundaboutSweep
import no.kasseth.ttlauncher.ui.theme.MapCard

/** Google's updates come about once a second; the bar moves to each over that time, so it never runs ahead. */
private const val BarMillis = 1_000

/**
 * The turn window, after Rune's picture: the distance and the arrow at the top with the road's name under
 * them, a thin line, then the bar of the way to the turn at the left and a drawing of the turn, with the lanes
 * under it when Google gives them. [arrow] is Google's own arrow, shown large for a turn the launcher does not
 * know.
 */
@Composable
fun TurnWindowCard(content: TurnWindowContent, arrow: Bitmap?, modifier: Modifier = Modifier) {
    val distance = formatDistance(content.meters)
    val description = content.road?.let { stringResource(R.string.map_next_turn, distance, it) } ?: distance
    val accent = MaterialTheme.colorScheme.primary
    val divider = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    // Forward smoothly over the second to Google's next update; back (a new turn) at once, so never ahead.
    val bar = remember { Animatable(content.progress) }
    LaunchedEffect(content.progress) {
        if (content.progress < bar.value) bar.snapTo(content.progress) else bar.animateTo(content.progress, tween(BarMillis, easing = LinearEasing))
    }
    val progress = bar.value
    MapCard(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().clearAndSetSemantics { contentDescription = description }) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(distance, Modifier.weight(1f), fontSize = 40.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                TurnSign(content.shape, arrow, accent, Modifier.size(48.dp))
            }
            Text(
                content.road.orEmpty(),
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 2.dp),
                fontSize = 20.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Box(Modifier.padding(top = 12.dp).fillMaxWidth().height(1.dp).background(divider))
            Row(Modifier.weight(1f).fillMaxWidth().padding(start = 22.dp, end = 12.dp, top = 18.dp, bottom = 18.dp)) {
                ProgressBar(progress, accent, Modifier.width(6.dp).fillMaxHeight())
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    TurnPicture(content.shape, content.exitNumber, arrow, accent, Modifier.weight(1f).fillMaxWidth())
                    if (content.lanes.isNotEmpty()) Lanes(content.lanes, accent, Modifier.fillMaxWidth().height(40.dp))
                }
            }
        }
    }
}

/** Filled from the bottom as the car nears the turn. */
@Composable
private fun ProgressBar(progress: Float, accent: Color, modifier: Modifier) {
    Box(modifier.clip(RoundedCornerShape(3.dp)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f))) {
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(progress.coerceIn(0f, 1f))
                .clip(RoundedCornerShape(3.dp)).background(accent),
        )
    }
}

/** The small sign at the top right: the arrow alone, the large icon, or Google's arrow. */
@Composable
private fun TurnSign(shape: TurnShape, arrow: Bitmap?, accent: Color, modifier: Modifier) {
    when (shape) {
        is TurnShape.Large -> Icon(painterResource(iconOf(shape.icon)), contentDescription = null, modifier = modifier, tint = accent)
        TurnShape.Google -> arrow?.let { Image(it.asImageBitmap(), contentDescription = null, modifier = modifier) }
        else -> Canvas(modifier) { drawTurn(shape, accent, roads = false) }
    }
}

/** The drawing of the turn, as large as there is room for. */
@Composable
private fun TurnPicture(shape: TurnShape, exitNumber: Int?, arrow: Bitmap?, accent: Color, modifier: Modifier) {
    when (shape) {
        is TurnShape.Large -> Box(modifier, contentAlignment = Alignment.Center) {
            Icon(painterResource(iconOf(shape.icon)), contentDescription = null, modifier = Modifier.size(120.dp), tint = accent)
        }
        TurnShape.Google -> Box(modifier, contentAlignment = Alignment.Center) {
            arrow?.let { Image(it.asImageBitmap(), contentDescription = null, modifier = Modifier.size(140.dp)) }
        }
        else -> {
            val measurer = rememberTextMeasurer()
            val number = MaterialTheme.colorScheme.onSurface
            Canvas(modifier.clipToBounds()) {
                drawTurn(shape, accent, roads = true)
                if (shape is TurnShape.Roundabout && exitNumber != null) {
                    val ring = roundabout(this)
                    val text = measurer.measure(exitNumber.toString(), TextStyle(color = number, fontSize = 26.sp, fontWeight = FontWeight.Bold))
                    drawText(text, topLeft = Offset(ring.centre.x - text.size.width / 2f, ring.centre.y - text.size.height / 2f))
                }
            }
        }
    }
}

/** The lanes side by side, the ones to take in the accent. */
@Composable
private fun Lanes(lanes: List<TurnLane>, accent: Color, modifier: Modifier) {
    val other = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
    Row(modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
        lanes.forEach { lane ->
            Canvas(Modifier.size(32.dp)) {
                val colour = if (lane.recommended) accent else other
                lane.angles.forEach { angle -> drawArrow(arrowPath(TurnShape.Road(angle, TurnKind.TURN), size.width, size.height), colour, size.width * 0.12f, glow = false) }
            }
        }
    }
}

private fun iconOf(icon: TurnIcon) = when (icon) {
    TurnIcon.DESTINATION -> R.drawable.ic_status_arrival
    TurnIcon.FERRY, TurnIcon.FERRY_TRAIN -> R.drawable.ic_ferry
}

/* The drawing. Angles are degrees from straight up, positive to the right, as in TurnShape. */

private val RoadFill = Color(0xFF3A4553)
private val RoadEdge = Color(0xFF8E9DAF).copy(alpha = 0.55f)

private fun dir(angle: Float): Offset {
    val r = Math.toRadians(angle.toDouble())
    return Offset(sin(r).toFloat(), -cos(r).toFloat())
}

private class Ring(val centre: Offset)

private fun roundabout(scope: DrawScope): Ring = with(scope) {
    Ring(Offset(size.width / 2, size.height * 0.42f))
}

/** The car's road and the others at the junction; the car always comes from the bottom middle. */
private fun roadPaths(shape: TurnShape, w: Float, h: Float): List<Path> {
    val cx = w / 2
    val jy = h * 0.5f
    val far = min(w, h) * 0.62f
    fun line(from: Offset, to: Offset) = Path().apply { moveTo(from.x, from.y); lineTo(to.x, to.y) }
    val junction = Offset(cx, jy)
    return when (shape) {
        is TurnShape.Roundabout -> {
            val c = Offset(cx, h * 0.42f)
            val r = min(w * 0.24f, h * 0.2f)
            val exits = (listOf(0f, -90f, 90f) + listOfNotNull(shape.exit)).distinct().filter { abs(it) < 180f }
            listOf(
                Path().apply { addOval(Rect(c, r)) },
                line(Offset(cx, h), Offset(cx, c.y + r)),
            ) + exits.map { e -> line(c + dir(e) * r, c + dir(e) * (r + far)) }
        }
        is TurnShape.Road -> when (shape.kind) {
            TurnKind.STRAIGHT -> listOf(line(Offset(cx, h), Offset(cx, 0f)))
            TurnKind.U_TURN -> listOf(uTurnPath(shape.angle, w, h, endY = h))
            TurnKind.KEEP, TurnKind.FORK -> listOf(
                line(Offset(cx, h), junction),
                line(junction, junction + dir(-abs(shape.angle)) * far),
                line(junction, junction + dir(abs(shape.angle)) * far),
            )
            TurnKind.MERGE -> {
                val side = -sign(shape.angle)
                val car = if (side == 0f) Offset(cx, h) else Offset(cx + side * w * 0.3f, h)
                val other = if (side == 0f) Offset(cx - w * 0.3f, h) else Offset(cx, h)
                listOf(line(other, junction), line(car, junction), line(junction, Offset(cx, 0f)))
            }
            TurnKind.OFF_RAMP -> {
                val ramp = Offset(cx, h * 0.62f)
                listOf(line(Offset(cx, h), Offset(cx, 0f)), line(ramp, ramp + dir(shape.angle) * far))
            }
            TurnKind.TURN, TurnKind.ON_RAMP -> {
                val roads = mutableListOf(line(Offset(cx, h), junction), line(junction, Offset(cx, 0f)), line(junction, junction + dir(shape.angle) * far))
                // A crossing: at a right angle the road goes on at the other side too.
                if (shape.kind == TurnKind.TURN && abs(shape.angle) == 90f) roads += line(junction, junction + dir(-shape.angle) * far)
                roads
            }
        }
        else -> emptyList()
    }
}

/** Up, round and back down beside, to the side [angle] says. */
private fun uTurnPath(angle: Float, w: Float, h: Float, endY: Float, startY: Float = h): Path {
    val s = sign(angle).takeIf { it != 0f } ?: -1f
    val r = w * 0.17f
    val x0 = w / 2 - s * r
    val top = h * 0.3f
    return Path().apply {
        moveTo(x0, startY)
        lineTo(x0, top + r)
        val rect = Rect(Offset(x0 + s * r, top + r), r)
        arcTo(rect, 180f.takeIf { s > 0 } ?: 0f, if (s > 0) 180f else -180f, false)
        lineTo(x0 + 2 * s * r, endY)
    }
}

/** The way to go, from near the bottom to its end. */
private fun arrowPath(shape: TurnShape, w: Float, h: Float): Path {
    val cx = w / 2
    val jy = h * 0.5f
    val far = min(w, h) * 0.5f
    val start = Offset(cx, h * 0.94f)
    val bend = min(w, h) * 0.12f
    return Path().apply {
        moveTo(start.x, start.y)
        when (shape) {
            is TurnShape.Roundabout -> {
                val c = Offset(cx, h * 0.42f)
                val r = min(w * 0.24f, h * 0.2f)
                lineTo(cx, c.y + r)
                val exit = shape.exit
                // A whole round is drawn just short of 360, as a path's arc of 360 draws nothing.
                val sweep = if (exit == null) 90f else roundaboutSweep(exit, shape.clockwise).coerceAtMost(359f)
                arcTo(Rect(c, r), 90f, if (shape.clockwise) sweep else -sweep, false)
                if (exit != null) {
                    val out = c + dir(exit) * (r + far * 0.9f)
                    lineTo(out.x, out.y)
                }
            }
            is TurnShape.Road -> when (shape.kind) {
                TurnKind.STRAIGHT -> lineTo(cx, h * 0.1f)
                TurnKind.U_TURN -> addPath(uTurnPath(shape.angle, w, h, endY = h * 0.9f, startY = h * 0.94f))
                TurnKind.MERGE -> {
                    val side = -sign(shape.angle)
                    val from = Offset(cx + side * w * 0.3f * 0.88f, h * 0.94f)
                    moveTo(from.x, from.y)
                    lineTo(cx, jy)
                    lineTo(cx, h * 0.1f)
                }
                TurnKind.OFF_RAMP -> {
                    val ramp = Offset(cx, h * 0.62f)
                    lineTo(cx, ramp.y + bend)
                    val into = ramp + dir(shape.angle) * bend
                    quadraticTo(cx, ramp.y, into.x, into.y)
                    val end = ramp + dir(shape.angle) * far
                    lineTo(end.x, end.y)
                }
                else -> {
                    val a = shape.angle
                    lineTo(cx, jy + bend)
                    val junction = Offset(cx, jy)
                    val into = junction + dir(a) * bend
                    quadraticTo(cx, jy, into.x, into.y)
                    val end = junction + dir(a) * far
                    lineTo(end.x, end.y)
                }
            }
            else -> Unit
        }
    }
}

/** A line in the accent with a soft glow and a head at its end. */
private fun DrawScope.drawArrow(path: Path, colour: Color, width: Float, glow: Boolean = true) {
    val round = { w: Float -> Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round) }
    if (glow) {
        drawPath(path, colour.copy(alpha = 0.16f), style = round(width * 3.2f))
        drawPath(path, colour.copy(alpha = 0.32f), style = round(width * 1.9f))
    }
    drawPath(path, colour, style = round(width))
    // The head: along the last part of the path.
    val measure = androidx.compose.ui.graphics.PathMeasure().apply { setPath(path, false) }
    val length = measure.length
    if (length <= 0f) return
    val end = measure.getPosition(length)
    val back = measure.getPosition((length - width * 1.2f).coerceAtLeast(0f))
    val d = (end - back).let { v -> val n = v.getDistance(); if (n == 0f) Offset(0f, -1f) else v / n }
    val normal = Offset(-d.y, d.x)
    val tip = end + d * width * 1.2f
    val head = Path().apply {
        moveTo(tip.x, tip.y)
        val l = end - d * width * 0.6f + normal * width * 1.25f
        val r = end - d * width * 0.6f - normal * width * 1.25f
        lineTo(l.x, l.y)
        lineTo(r.x, r.y)
        close()
    }
    drawPath(head, colour)
}

/** The roads in grey with light edges, then the way to go glowing over them. */
private fun DrawScope.drawTurn(shape: TurnShape, accent: Color, roads: Boolean) {
    val w = size.width
    val h = size.height
    val road = min(w, h) * 0.17f
    if (roads) {
        val paths = roadPaths(shape, w, h)
        val edge = Stroke(road + 3.dp.toPx(), cap = StrokeCap.Butt, join = StrokeJoin.Round)
        val fill = Stroke(road, cap = StrokeCap.Butt, join = StrokeJoin.Round)
        paths.forEach { drawPath(it, RoadEdge, style = edge) }
        paths.forEach { drawPath(it, RoadFill, style = fill) }
    }
    drawArrow(arrowPath(shape, w, h), accent, if (roads) road * 0.42f else w * 0.13f, glow = roads)
}

/** Every drawing at once, to look at them side by side. */
@Preview(widthDp = 1620, heightDp = 2140, backgroundColor = 0xFF0F1A26, showBackground = true)
@Composable
private fun TurnShapesPreview() {
    val shapes = listOf(
        TurnShape.Road(0f, TurnKind.STRAIGHT), TurnShape.Road(-45f, TurnKind.TURN), TurnShape.Road(45f, TurnKind.TURN),
        TurnShape.Road(-90f, TurnKind.TURN), TurnShape.Road(90f, TurnKind.TURN), TurnShape.Road(-135f, TurnKind.TURN),
        TurnShape.Road(135f, TurnKind.TURN), TurnShape.Road(-180f, TurnKind.U_TURN), TurnShape.Road(180f, TurnKind.U_TURN),
        TurnShape.Road(-25f, TurnKind.KEEP), TurnShape.Road(25f, TurnKind.KEEP), TurnShape.Road(-30f, TurnKind.FORK),
        TurnShape.Road(30f, TurnKind.FORK), TurnShape.Road(-25f, TurnKind.MERGE), TurnShape.Road(25f, TurnKind.MERGE),
        TurnShape.Road(0f, TurnKind.MERGE), TurnShape.Road(90f, TurnKind.ON_RAMP), TurnShape.Road(-45f, TurnKind.ON_RAMP),
        TurnShape.Road(25f, TurnKind.OFF_RAMP), TurnShape.Road(-90f, TurnKind.OFF_RAMP), TurnShape.Roundabout(90f, false),
        TurnShape.Roundabout(0f, false), TurnShape.Roundabout(-90f, false), TurnShape.Roundabout(-180f, false),
        TurnShape.Roundabout(45f, false), TurnShape.Roundabout(-135f, false), TurnShape.Roundabout(null, false),
        TurnShape.Roundabout(-90f, true), TurnShape.Large(TurnIcon.FERRY), TurnShape.Large(TurnIcon.DESTINATION),
    )
    no.kasseth.ttlauncher.ui.theme.LauncherTheme(no.kasseth.ttlauncher.core.model.ThemeId.ELEGANCE) {
        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            shapes.chunked(6).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { shape ->
                        Box(Modifier.size(width = 258.dp, height = 408.dp)) {
                            TurnWindowCard(
                                TurnWindowContent(80, "Vanvikbakkan", shape, emptyList(), if (shape is TurnShape.Roundabout) 2 else null, 0.45f),
                                arrow = null,
                            )
                        }
                    }
                }
            }
        }
    }
}
