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
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.feature.maps.TurnIcon
import no.kasseth.ttlauncher.feature.maps.TurnKind
import no.kasseth.ttlauncher.feature.maps.TurnLane
import no.kasseth.ttlauncher.feature.maps.TurnShape
import no.kasseth.ttlauncher.feature.maps.TurnWindowContent
import no.kasseth.ttlauncher.feature.maps.formatDistance
import no.kasseth.ttlauncher.feature.maps.ArrowGlowWidth
import no.kasseth.ttlauncher.feature.maps.TurnLine
import no.kasseth.ttlauncher.feature.maps.TurnSegment
import no.kasseth.ttlauncher.feature.maps.TurnStyle
import no.kasseth.ttlauncher.feature.maps.roundaboutRing
import no.kasseth.ttlauncher.feature.maps.turnDrawing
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
        else -> Canvas(modifier) { drawTurn(shape, accent, TurnStyle.SIGN) }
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
                drawTurn(shape, accent, TurnStyle.PICTURE)
                if (shape is TurnShape.Roundabout && exitNumber != null) {
                    val ring = roundaboutRing(size.width, size.height)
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
                lane.angles.forEach { angle ->
                    val kind = if (abs(angle) == 180f) TurnKind.U_TURN else TurnKind.TURN
                    drawTurn(TurnShape.Road(angle, kind), colour, TurnStyle.LANE)
                }
            }
        }
    }
}

private fun iconOf(icon: TurnIcon) = when (icon) {
    TurnIcon.DESTINATION -> R.drawable.ic_status_arrival
    TurnIcon.FERRY, TurnIcon.FERRY_TRAIN -> R.drawable.ic_ferry
}

/* The drawing: the geometry is TurnDrawing's (plain Kotlin, tested to stay inside); this only paints it. */

private val RoadFill = Color(0xFF3A4553)
private val RoadEdge = Color(0xFF8E9DAF).copy(alpha = 0.55f)

private fun TurnLine.path(): Path = Path().apply {
    moveTo(start.x, start.y)
    segments.forEach { s ->
        when (s) {
            is TurnSegment.Line -> lineTo(s.to.x, s.to.y)
            is TurnSegment.Curve -> quadraticTo(s.control.x, s.control.y, s.to.x, s.to.y)
            is TurnSegment.Arc -> arcTo(Rect(s.centre, s.radius), s.startDegrees, s.sweepDegrees, false)
        }
    }
}

/** The roads in grey with light edges, then the way to go glowing over them, with its head. */
private fun DrawScope.drawTurn(shape: TurnShape, accent: Color, style: TurnStyle) {
    val drawing = turnDrawing(shape, size.width, size.height, style) ?: return
    val roads = drawing.roads.map { it.path() } + listOfNotNull(drawing.ring?.let { Path().apply { addOval(Rect(it.centre, it.radius)) } })
    if (roads.isNotEmpty()) {
        val edge = Stroke(drawing.roadWidth + 3.dp.toPx(), cap = StrokeCap.Butt, join = StrokeJoin.Round)
        val fill = Stroke(drawing.roadWidth, cap = StrokeCap.Butt, join = StrokeJoin.Round)
        roads.forEach { drawPath(it, RoadEdge, style = edge) }
        roads.forEach { drawPath(it, RoadFill, style = fill) }
    }
    val path = drawing.arrow.path()
    val round = { w: Float -> Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round) }
    val width = drawing.arrowWidth
    if (drawing.glow) {
        drawPath(path, accent.copy(alpha = 0.16f), style = round(width * ArrowGlowWidth))
        drawPath(path, accent.copy(alpha = 0.32f), style = round(width * 1.9f))
    }
    drawPath(path, accent, style = round(width))
    val (tip, left, right) = drawing.head
    drawPath(Path().apply { moveTo(tip.x, tip.y); lineTo(left.x, left.y); lineTo(right.x, right.y); close() }, accent)
}

/** Every roundabout's small sign at its size in the window: counterclockwise above, clockwise below. */
@Preview(widthDp = 8 * 56 + 8, heightDp = 2 * 56 + 8, backgroundColor = 0xFF0F1A26, showBackground = true)
@Composable
private fun RoundaboutSignsPreview() {
    no.kasseth.ttlauncher.ui.theme.LauncherTheme(no.kasseth.ttlauncher.core.model.ThemeId.ELEGANCE) {
        val accent = MaterialTheme.colorScheme.primary
        Column(Modifier.padding(4.dp)) {
            listOf(false, true).forEach { clockwise ->
                Row {
                    listOf(-135f, -90f, -45f, 0f, 45f, 90f, 135f, 180f).forEach { exit ->
                        TurnSign(TurnShape.Roundabout(exit, clockwise), null, accent, Modifier.padding(4.dp).size(48.dp))
                    }
                }
            }
        }
    }
}

/** Every drawing at once, to look at them side by side. */
@Preview(widthDp = 1620, heightDp = 2556, backgroundColor = 0xFF0F1A26, showBackground = true)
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
    ).map { it to emptyList<TurnLane>() } + listOf(
        // The last row with lanes, the ones to take in the accent.
        TurnShape.Road(90f, TurnKind.TURN) to listOf(TurnLane(listOf(-90f), false), TurnLane(listOf(0f), false), TurnLane(listOf(0f, 90f), true), TurnLane(listOf(90f), true)),
        TurnShape.Road(-90f, TurnKind.TURN) to listOf(TurnLane(listOf(-180f, -90f), true), TurnLane(listOf(0f), false), TurnLane(listOf(45f), false)),
        TurnShape.Road(0f, TurnKind.STRAIGHT) to listOf(TurnLane(listOf(-90f, 0f), true), TurnLane(listOf(0f), true), TurnLane(listOf(135f), false)),
        TurnShape.Road(25f, TurnKind.KEEP) to listOf(TurnLane(listOf(0f), false), TurnLane(listOf(0f), false), TurnLane(listOf(45f), true)),
        TurnShape.Road(-45f, TurnKind.TURN) to listOf(TurnLane(listOf(-45f), true), TurnLane(listOf(0f), false)),
        TurnShape.Roundabout(90f, false) to listOf(TurnLane(listOf(0f), false), TurnLane(listOf(90f), true)),
    )
    no.kasseth.ttlauncher.ui.theme.LauncherTheme(no.kasseth.ttlauncher.core.model.ThemeId.ELEGANCE) {
        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            shapes.chunked(6).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { (shape, lanes) ->
                        Box(Modifier.size(width = 258.dp, height = 408.dp)) {
                            TurnWindowCard(
                                TurnWindowContent(80, "Vanvikbakkan", shape, lanes, if (shape is TurnShape.Roundabout) 2 else null, 0.45f),
                                arrow = null,
                            )
                        }
                    }
                }
            }
        }
    }
}
