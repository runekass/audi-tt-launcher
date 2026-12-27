package no.kasseth.ttlauncher.feature.radio

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.core.model.RadioStation
import no.kasseth.ttlauncher.ui.theme.LocalSkin
import no.kasseth.ttlauncher.ui.theme.Tile

/** The current tile's middle stands this far down the carousel; the reflections take the room below. */
val TileMiddle = 150.dp

/** A swipe this long moves the row one station. */
private val SwipeStep = 90.dp

/** Reflections show this much of their tile, at most this bright. */
private const val ReflectionShare = 0.4f
private const val ReflectionAlpha = 0.35f

/**
 * Every station as a curved wall of logos on a floor, after Rune's media picture (see [carouselPose]): the
 * current one large and lit left of the middle with [card] beside it, the ones under the card dimmed, the
 * ones past it bright and growing towards the edge. Each has a faded, flipped copy below it, all drawn in
 * one layer. The row slides when the station changes and can be swiped.
 *
 * A tap on the current logo calls [onTapCurrent] (the radio's play and stop: [playing] shows which), a long
 * press on it [onLongPress] (a favourite, described to TalkBack by [longPressLabel]); a tap on another plays it.
 */
@Composable
fun RadioCarousel(
    stations: List<RadioStation>,
    current: RadioStation?,
    playing: Boolean,
    onPlay: (RadioStation) -> Unit,
    onTapCurrent: () -> Unit,
    onLongPress: (RadioStation) -> Unit,
    longPressLabel: (RadioStation) -> String,
    tapLabel: String,
    modifier: Modifier = Modifier,
    card: @Composable BoxScope.() -> Unit,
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
    val stepPx = with(LocalDensity.current) { SwipeStep.toPx() }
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
        val width = maxWidth.value
        val (cardStart, cardEnd) = cardSpan(width)
        val centreX = (width * CurrentAt).dp
        Floor(centreX, TileMiddle + (CurrentTile / 2).dp, glow)
        val shown = position.value + swipe.value
        // Each station's distance from the middle in steps, and where that puts it.
        val steps = stations.indices.map { i -> wrapSteps(i - shown, count) }
        val poses = stations.indices.mapNotNull { i -> carouselPose(steps[i], width)?.let { i to it } }

        Reflections(Modifier.zIndex(-1000f).fillMaxSize()) {
            for ((i, pose) in poses) {
                val size = pose.size.dp
                Box(
                    Modifier.offset((pose.x - pose.size / 2).dp, TileMiddle + size / 2 + 4.dp)
                        .size(size, size * ReflectionShare)
                        .clipToBounds()
                        .graphicsLayer {
                            alpha = pose.alpha * ReflectionAlpha
                            rotationY = pose.turn
                            cameraDistance = 12f * density
                        },
                ) {
                    Box(Modifier.wrapContentHeight(Alignment.Top, unbounded = true).size(size).graphicsLayer { scaleY = -1f }) {
                        Tile(Modifier.fillMaxSize()) { StationLogo(stations[i], Modifier.fillMaxSize().padding(10.dp)) }
                    }
                }
            }
        }

        for ((i, pose) in poses) {
            val station = stations[i]
            val lit = kotlin.math.abs(steps[i]) < 0.5f
            val size = pose.size.dp
            Logo(
                station = station,
                lit = lit,
                playing = playing,
                glow = glow,
                onClick = { if (lit) onTapCurrent() else onPlay(station) },
                clickLabel = if (lit) tapLabel else null,
                onLongClick = if (lit) ({ onLongPress(station) }) else null,
                longClickLabel = if (lit) longPressLabel(station) else null,
                modifier = Modifier.zIndex(pose.z).offset((pose.x - pose.size / 2).dp, TileMiddle - size / 2).size(size).graphicsLayer {
                    alpha = pose.alpha
                    rotationY = pose.turn
                    cameraDistance = 12f * density
                },
            )
        }
        Box(
            Modifier.zIndex(50f)
                .offset(cardStart.dp, TileMiddle - (CurrentTile / 2).dp)
                .size((cardEnd - cardStart).dp, CurrentTile.dp),
            content = card,
        )
    }
}

/**
 * The flipped copies under the tiles, in one layer with one fade from top to bottom, so the cost does not
 * grow with the number of stations. No blur.
 */
@Composable
fun Reflections(modifier: Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                val top = (TileMiddle + 40.dp).toPx()
                val bottom = (TileMiddle + (CurrentTile / 2).dp + (CurrentTile * ReflectionShare).dp + 8.dp).toPx()
                drawRect(
                    Brush.verticalGradient(0f to Color.White, 1f to Color.Transparent, startY = top, endY = bottom),
                    blendMode = BlendMode.DstIn,
                )
            }
            .clearAndSetSemantics {},
        content = content,
    )
}

/** A flipped copy of [content] under a tile of [size] whose left is at [x] and top at [top]: for the podcast's picture. */
@Composable
fun ReflectionOf(size: Dp, x: Dp, top: Dp, content: @Composable () -> Unit) {
    Box(
        Modifier.offset(x, top + size + 4.dp).size(size, size * ReflectionShare).clipToBounds()
            .graphicsLayer { alpha = ReflectionAlpha },
    ) {
        Box(Modifier.wrapContentHeight(Alignment.Top, unbounded = true).size(size).graphicsLayer { scaleY = -1f }) { content() }
    }
}

/** The glass card beside the current tile: the skin's tile, a little see-through, in its frame. */
@Composable
fun GlassCard(modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val skin = LocalSkin.current
    androidx.compose.foundation.layout.Column(
        modifier
            .clip(skin.shape)
            .background(skin.tile, skin.shape, alpha = 0.8f)
            .border(skin.barBorder, skin.shape)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        content = content,
    )
}

/** A light pool under the current station. */
@Composable
fun Floor(centreX: Dp, floorY: Dp, glow: Color) {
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

/**
 * [onLongClick] is null where a long press does nothing; the labels tell TalkBack what a tap and a long
 * press do. The lit one has a small sign for what a tap does: play when stopped, stop when playing.
 */
@Composable
private fun Logo(
    station: RadioStation,
    lit: Boolean,
    playing: Boolean,
    glow: Color,
    onClick: () -> Unit,
    clickLabel: String?,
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
            .combinedClickable(
                onClick = onClick,
                onClickLabel = clickLabel,
                onLongClick = onLongClick,
                onLongClickLabel = longClickLabel,
            ),
    ) {
        Tile(Modifier.fillMaxSize().then(if (lit) Modifier.border(3.dp, glow, shape) else Modifier)) {
            StationLogo(station, Modifier.fillMaxSize().padding(if (lit) 18.dp else 10.dp))
        }
        if (lit) {
            Box(
                Modifier.align(Alignment.BottomEnd).padding(10.dp).size(40.dp)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f), CircleShape)
                    .border(1.dp, glow, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(if (playing) R.drawable.ic_radio_stop else R.drawable.ic_radio_play),
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                    tint = glow,
                )
            }
        }
    }
}
