package no.kasseth.ttlauncher.feature.radio

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign
import no.kasseth.ttlauncher.core.model.RadioStation
import no.kasseth.ttlauncher.ui.theme.LocalSkin
import no.kasseth.ttlauncher.ui.theme.Tile

private val CurrentSize = 168.dp
private val OtherSize = 112.dp

/** Distance between neighbouring logos away from the middle; less than [OtherSize], so they overlap a little. */
private val Step = 96.dp

/** How far from the middle the first neighbour sits. */
private val FirstOffset = CurrentSize / 2 + 8.dp + OtherSize / 2

/** Where the playing station stands, as a share of the width. The rest is to the right, under [info]. */
private const val CentreAt = 0.34f

/**
 * Every station as a curved row of logos on a floor, like the MBUX radio: the playing one large and lit in
 * the middle, the others smaller, turned and dimmer the further away they are, each with a faint reflection.
 * Those on the right lie behind [info] and are dimmed most. The row slides when the station changes.
 * A tap on a logo plays that station; a long press on the one in the middle calls [onLongPress], described
 * to TalkBack by [longPressLabel].
 */
@Composable
fun RadioCarousel(
    stations: List<RadioStation>,
    current: RadioStation?,
    onPlay: (RadioStation) -> Unit,
    onLongPress: (RadioStation) -> Unit,
    longPressLabel: (RadioStation) -> String,
    modifier: Modifier = Modifier,
    info: @Composable BoxWithConstraintsScope.() -> Unit,
) {
    val count = stations.size
    val index = stations.indexOfFirst { it.id == current?.id }.coerceAtLeast(0)
    val position = remember { Animatable(index.toFloat()) }
    LaunchedEffect(index, count) {
        if (count == 0) return@LaunchedEffect
        // Take the short way round, so going from the last station to the first moves one step.
        val from = position.value.roundToInt()
        val delta = Math.floorMod(index - from + count / 2, count) - count / 2
        position.animateTo((from + delta).toFloat(), spring(stiffness = Spring.StiffnessMediumLow))
    }
    val glow = MaterialTheme.colorScheme.primary
    // How far a swipe has moved the row, in steps, until the finger lifts.
    val swipe = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val stepPx = with(LocalDensity.current) { Step.toPx() }
    val latestStations by rememberUpdatedState(stations)
    val latestCurrent by rememberUpdatedState(current)
    val latestOnPlay by rememberUpdatedState(onPlay)

    BoxWithConstraints(
        modifier.clipToBounds().pointerInput(count) {
            if (count == 0) return@pointerInput
            detectHorizontalDragGestures(
                onHorizontalDrag = { change, dx ->
                    change.consume()
                    scope.launch { swipe.snapTo(swipe.value - dx / stepPx) }
                },
                onDragEnd = {
                    // Settle on the nearest station and play it; the row then stays there.
                    scope.launch {
                        val landed = position.value + swipe.value
                        position.snapTo(landed)
                        swipe.snapTo(0f)
                        val target = landed.roundToInt()
                        val station = latestStations[Math.floorMod(target, count)]
                        if (station.id != latestCurrent?.id) latestOnPlay(station)
                        position.animateTo(target.toFloat(), spring(stiffness = Spring.StiffnessMediumLow))
                    }
                },
                onDragCancel = { scope.launch { swipe.animateTo(0f) } },
            )
        },
    ) {
        val centreX = maxWidth * CentreAt
        val centreY = maxHeight * 0.64f
        Floor(centreX, centreY + CurrentSize / 2, glow)
        val shown = position.value + swipe.value

        for (i in stations.indices) {
            val station = stations[i]
            // Distance from the middle in steps, wrapped so the row has no ends.
            val d = wrap(i - shown, count)
            val a = abs(d)
            if (a > count / 2f || a > 7f) continue
            val size = sizeAt(a)
            val x = centreX + xAt(a) * d.sign - size / 2
            // Further away is further back on the floor, so a little higher.
            val y = centreY - size / 2 - 4.dp * a.coerceAtMost(4f)
            val alpha = alphaAt(d)
            val turn = (-d * 7f).coerceIn(-35f, 35f)
            val lit = a < 0.5f
            val z = -a

            Logo(
                station = station,
                lit = lit,
                glow = glow,
                onClick = { if (!lit) onPlay(station) },
                onLongClick = if (lit) ({ onLongPress(station) }) else null,
                longClickLabel = if (lit) longPressLabel(station) else null,
                modifier = Modifier.zIndex(z).offset(x, y).size(size).graphicsLayer {
                    this.alpha = alpha
                    rotationY = turn
                    cameraDistance = 12f * density
                },
            )
            Reflection(
                station = station,
                size = size,
                modifier = Modifier.zIndex(z).offset(x, y + size + 6.dp).graphicsLayer {
                    this.alpha = alpha * 0.22f
                    rotationY = turn
                    cameraDistance = 12f * density
                },
            )
        }
        Box(Modifier.zIndex(10f).fillMaxSize()) { this@BoxWithConstraints.info() }
    }
}

/** A light pool under the playing station. */
@Composable
private fun Floor(centreX: Dp, floorY: Dp, glow: Color) {
    Canvas(Modifier.fillMaxSize()) {
        val centre = Offset(centreX.toPx(), floorY.toPx() + 10.dp.toPx())
        val radius = 360.dp.toPx()
        // Squashed vertically to lie flat.
        drawContext.transform.scale(1f, 0.16f, centre)
        drawCircle(
            brush = Brush.radialGradient(listOf(glow.copy(alpha = 0.45f), Color.Transparent), centre, radius),
            radius = radius,
            center = centre,
        )
        drawContext.transform.scale(1f, 1f / 0.16f, centre)
    }
}

/** [onLongClick] is null where a long press does nothing; [longClickLabel] tells TalkBack what it does. */
@Composable
private fun Logo(
    station: RadioStation,
    lit: Boolean,
    glow: Color,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    longClickLabel: String?,
    modifier: Modifier,
) {
    val shape = LocalSkin.current.shape
    Box(
        modifier
            .drawBehind {
                if (lit) {
                    drawCircle(
                        Brush.radialGradient(listOf(glow.copy(alpha = 0.5f), Color.Transparent)),
                        radius = size.maxDimension * 0.8f,
                    )
                }
            }
            .semantics(mergeDescendants = true) {
                contentDescription = station.name
                selected = lit
            }
            .clip(shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = longClickLabel),
    ) {
        Tile(Modifier.fillMaxSize().then(if (lit) Modifier.border(3.dp, glow, shape) else Modifier)) {
            StationLogo(station, Modifier.fillMaxSize().padding(if (lit) 16.dp else 10.dp))
        }
    }
}

/** The lower part of the logo, upside down and fading out, as if on a glossy floor. */
@Composable
private fun Reflection(station: RadioStation, size: Dp, modifier: Modifier) {
    Box(
        modifier
            .size(size, size * 0.45f)
            .clipToBounds()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(
                    Brush.verticalGradient(listOf(Color.White, Color.Transparent)),
                    size = Size(this.size.width, this.size.height),
                    blendMode = BlendMode.DstIn,
                )
            }
            .clearAndSetSemantics {},
    ) {
        Box(
            Modifier.wrapContentHeight(Alignment.Top, unbounded = true).size(size)
                .graphicsLayer { scaleY = -1f },
        ) {
            Tile(Modifier.fillMaxSize()) { StationLogo(station, Modifier.fillMaxSize().padding(10.dp)) }
        }
    }
}

/** [d] moved into -count/2 until count/2. */
internal fun wrap(d: Float, count: Int): Float {
    if (count == 0) return d
    val m = ((d % count) + count) % count
    return if (m >= count / 2f) m - count else m
}

private fun sizeAt(a: Float): Dp =
    if (a <= 1f) CurrentSize + (OtherSize - CurrentSize) * a else OtherSize * (1f - 0.05f * (a - 1f))

private fun xAt(a: Float): Dp = if (a <= 1f) FirstOffset * a else FirstOffset + Step * (a - 1f) * (1f - 0.03f * (a - 1f))

/** Dimmer further away; those on the right, behind the programme text, dimmer still. */
private fun alphaAt(d: Float): Float {
    val a = abs(d)
    if (a <= 1f) return 1f - 0.2f * a
    val fade = if (d > 0) 0.38f - 0.03f * (a - 1f) else 0.8f - 0.15f * (a - 1f)
    return fade.coerceIn(0.15f, 1f)
}
