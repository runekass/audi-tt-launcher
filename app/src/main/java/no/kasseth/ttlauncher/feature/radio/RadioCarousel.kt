package no.kasseth.ttlauncher.feature.radio

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toArgb
import coil3.compose.LocalPlatformContext
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.core.model.RadioStation
import no.kasseth.ttlauncher.ui.theme.IceBlue
import no.kasseth.ttlauncher.ui.theme.edgeGlow
import no.kasseth.ttlauncher.ui.theme.tintOf

/** A swipe this long moves the row one station: about one tile on the wall. */
private val SwipeStep = 70.dp

/** The size the logos are laid out at before they are bent onto the wall. */
private val LogoSize = 164.dp

/** The logos' corners on the wall and in the large tile. */
private val LogoCorner = 5.dp

/** The slots drawn: one more at each end than there are, so a tile is never missing while the row moves. */
private val DrawnSlots = (FirstSlot - 1)..(LastSlot + 1)

/** The slots that can be tapped: those on the screen, except the large tile's. */
private val TappedSlots = (FirstSlot + 1..LastSlot - 1).filter { it != 0 }

/**
 * The media screen's colours, from the theme: a nearly black [screen] with one soft [glow], the [card]'s
 * glass and its [edge]. Made from Rune's target picture in ice blue, and turned to the chosen colour.
 */
class MediaColors(
    val screen: Color,
    val glow: Color,
    val card: Color,
    val edge: Color,
    val lit: Color,
    /** The large tile: its edge, the light just inside it, its glass from top to bottom, and its glow. */
    val tileEdge: Color,
    val tileInner: Color,
    val tileTop: Color,
    val tileBottom: Color,
    val tileGlow: Color,
)

@Composable
fun mediaColors(): MediaColors {
    val accent = MaterialTheme.colorScheme.primary
    return remember(accent) {
        val base = IceBlue.color
        MediaColors(
            screen = tintOf(Color(0xFF03060F), accent, base),
            glow = tintOf(Color(0xFF113A54), accent, base),
            card = tintOf(Color(0xFF0C1A2A), accent, base).copy(alpha = 0.8f),
            edge = tintOf(Color(0xFF3A5F7C), accent, base),
            lit = accent,
            tileEdge = tintOf(Color(0xFF6CC3E0), accent, base),
            tileInner = tintOf(Color(0xFF307D9C), accent, base),
            tileTop = tintOf(Color(0xFF1B3040), accent, base),
            tileBottom = tintOf(Color(0xFF203849), accent, base),
            tileGlow = tintOf(Color(0xFF54CDEE), accent, base),
        )
    }
}

/**
 * The media screen's background: [MediaColors.screen] with one wide, soft glow low in the middle, the same
 * shape in every theme.
 */
@Composable
fun MediaBackground(modifier: Modifier = Modifier) {
    val colors = mediaColors()
    Canvas(modifier.fillMaxSize()) {
        drawRect(colors.screen)
        val sx = size.width / (FrameWidth * density)
        val centre = Offset(GlowX * sx * density, GlowY * density)
        val radius = 560.dp.toPx() * sx
        // Squashed to lie wide and low.
        drawContext.transform.scale(1f, 0.55f, centre)
        drawCircle(
            Brush.radialGradient(
                0f to colors.glow,
                0.45f to colors.glow.copy(alpha = 0.55f),
                1f to Color.Transparent,
                center = centre,
                radius = radius,
            ),
            radius = radius,
            center = centre,
        )
        drawContext.transform.scale(1f, 1f / 0.55f, centre)
    }
}

/**
 * Every station on one curved wall, after Rune's target picture (see [wallTile]), with the current one in
 * the large tile left of the middle and [card] joined to it. The wall has a faded mirror below it and fades
 * into the background at both screen edges. When there are fewer stations than slots, they repeat round
 * the ring. The row slides along the curve when the station changes, and can be swiped. Laid out in the
 * screen's coordinates: this fills the screen from its top left, and other parts lie over it.
 *
 * A tap on the large tile calls [onTapCurrent] (the radio's play and stop: [playing] shows which), a long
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
    card: @Composable ColumnScope.() -> Unit,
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
    // How far a swipe has moved the row, in steps, until the finger lifts.
    val swipe = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val stepPx = with(LocalDensity.current) { SwipeStep.toPx() }
    val latestStations by rememberUpdatedState(stations)
    val latestCurrent by rememberUpdatedState(current)
    val latestOnPlay by rememberUpdatedState(onPlay)
    val colors = mediaColors()
    // The row's place, read only where it is drawn, so sliding redraws without laying anything out again.
    val shown = remember { derivedStateOf { position.value + swipe.value } }
    // The station in slot 0, which changes only once a step.
    val base by remember { derivedStateOf { floor(shown.value).toInt() } }
    // The station nearest slot 0, which also changes only once a step: read straight from [shown], it would
    // compose the screen again for every frame of a slide.
    val rest by remember { derivedStateOf { shown.value.roundToInt() } }
    val density = LocalDensity.current
    val pictures = rememberTilePictures(
        stations,
        side = with(density) { LogoSize.roundToPx() },
        corner = with(density) { LogoCorner.toPx() },
        nameColor = MaterialTheme.colorScheme.onSurface.toArgb(),
        context = LocalPlatformContext.current,
    )

    BoxWithConstraints(
        modifier.fillMaxSize().pointerInput(count) {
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
        if (count == 0) return@BoxWithConstraints
        val sx = maxWidth.value / FrameWidth

        // The mirror, in one layer with one fade that follows the wall's lower edge, and the wall over it.
        // Both only draw: sliding reads the row's place here and lays nothing out again.
        Canvas(Modifier.fillMaxSize().reflectionFade(sx)) { drawWall(stations, pictures, shown.value, sx, mirrored = true) }
        Canvas(Modifier.fillMaxSize()) { drawWall(stations, pictures, shown.value, sx, mirrored = false) }
        EdgeFades(colors.screen, sx)

        // What can be tapped on the wall, where its tiles stand at rest.
        for (slot in TappedSlots) {
            val tile = wallTile(slot.toFloat()) ?: continue
            val station = stations[stationInSlot(rest, slot, count)]
            val top = minOf(tile.topLeft, tile.topRight)
            val bottom = maxOf(tile.bottomLeft, tile.bottomRight)
            Box(
                Modifier.offset((tile.left * sx).dp, top.dp)
                    .size(((tile.right - tile.left) * sx).dp, (bottom - top).dp)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onPlay(station) }
                    .semantics { contentDescription = station.name },
            )
        }

        LargeTile(
            stations = stations,
            pictures = pictures,
            base = base,
            rest = rest,
            shown = shown,
            playing = playing,
            colors = colors,
            onClick = onTapCurrent,
            clickLabel = tapLabel,
            onLongClick = { onLongPress(stations[Math.floorMod(rest, count)]) },
            longClickLabel = longPressLabel(stations[Math.floorMod(rest, count)]),
            modifier = Modifier.offset((LargeLeft * sx).dp, LargeTop.dp).size((LargeRight - LargeLeft).dp),
        )
        MediaCard(Modifier.offset((CardLeft * sx).dp, CardTop.dp).size(((CardRight - CardLeft) * sx).dp, (CardBottom - CardTop).dp), card)
    }
}

/** Smooth, with mipmaps, for the tile pictures. */
private val TilePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)

/**
 * Every tile on the wall, or its mirror, with the row at [shown]: each station's prepared picture bent onto
 * its trapezoid by a four-corner matrix. Under the large tile the mirror is weaker (see [mirrorShare]).
 * A station whose picture is not made yet shows nothing.
 */
private fun DrawScope.drawWall(stations: List<RadioStation>, pictures: Map<String, TilePicture>, shown: Float, sx: Float, mirrored: Boolean) {
    val count = stations.size
    val base = floor(shown).toInt()
    val from = FloatArray(8)
    val to = FloatArray(8)
    val matrix = android.graphics.Matrix()
    drawIntoCanvas { canvas ->
        val native = canvas.nativeCanvas
        for (slot in DrawnSlots) {
            val position = slot + base - shown
            val tile = wallTile(position) ?: continue
            val picture = pictures[stations[stationInSlot(base, slot, count)].id] ?: continue
            // The picture's square, inside its empty border, goes onto the tile's corners.
            val a = TilePad.toFloat()
            val b = (TilePad + picture.side).toFloat()
            floatArrayOf(a, a, b, a, b, b, a, b).copyInto(from)
            val corners = if (mirrored) tile.mirrored() else tile.corners()
            for (i in 0 until 4) {
                to[2 * i] = corners[2 * i] * sx * density
                to[2 * i + 1] = corners[2 * i + 1] * density
            }
            matrix.setPolyToPoly(from, 0, to, 0, 4)
            TilePaint.alpha = if (mirrored) (255 * mirrorShare(position)).roundToInt() else 255
            native.save()
            native.concat(matrix)
            native.drawBitmap(picture.bitmap, 0f, 0f, TilePaint)
            native.restore()
        }
    }
}

/**
 * Keeps what is drawn only under the wall's lower edge, from [ReflectionStrength] there to nothing
 * [ReflectionFade] below, in narrow strips so the fade follows the curve.
 */
private fun Modifier.reflectionFade(sx: Float): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithCache {
        val strip = 4.dp.toPx()
        val strips = generateSequence(0f) { it + strip }.takeWhile { it < size.width }.map { x ->
            val wallX = (x + strip / 2) / (sx * density)
            val start = (wallBottom(wallX) + ReflectionGap) * density
            x to Brush.verticalGradient(
                0f to Color.White.copy(alpha = ReflectionStrength),
                1f to Color.Transparent,
                startY = start,
                endY = start + ReflectionFade * density,
            )
        }.toList()
        onDrawWithContent {
            drawContent()
            for ((x, brush) in strips) {
                drawRect(brush, topLeft = Offset(x, 0f), size = Size(strip, size.height), blendMode = BlendMode.DstIn)
            }
        }
    }

/** The wall fading into the background at the left and right screen edges. */
@Composable
private fun EdgeFades(screen: Color, sx: Float) {
    Canvas(Modifier.fillMaxSize()) {
        val left = EdgeFadeLeft * sx * density
        val right = EdgeFadeRight * sx * density
        drawRect(Brush.horizontalGradient(0f to screen, 1f to screen.copy(alpha = 0f), startX = 0f, endX = left), size = Size(left, size.height))
        drawRect(
            Brush.horizontalGradient(0f to screen.copy(alpha = 0f), 1f to screen, startX = size.width - right, endX = size.width),
            topLeft = Offset(size.width - right, 0f),
            size = Size(right, size.height),
        )
    }
}

/**
 * The current station, large and lit, with a small sign for what a tap does: play when stopped, stop when
 * playing. While the row slides, the logo goes over to the next one's. [onLongClick] adds or removes the
 * favourite; the labels tell TalkBack what a tap and a long press do.
 */
@Composable
private fun LargeTile(
    stations: List<RadioStation>,
    pictures: Map<String, TilePicture>,
    base: Int,
    rest: Int,
    shown: State<Float>,
    playing: Boolean,
    colors: MediaColors,
    onClick: () -> Unit,
    clickLabel: String,
    onLongClick: () -> Unit,
    longClickLabel: String,
    modifier: Modifier,
) {
    val count = stations.size
    val shape = RoundedCornerShape(LargeRadius.dp)
    val station = stations[Math.floorMod(rest, count)]
    val edge = colors.tileEdge
    Box(
        modifier
            .largeTileLight(colors)
            .semantics(mergeDescendants = true) {
                contentDescription = station.name
                selected = true
            }
            .clip(shape)
            .combinedClickable(
                onClick = onClick,
                onClickLabel = clickLabel,
                onLongClick = onLongClick,
                onLongClickLabel = longClickLabel,
            ),
        contentAlignment = Alignment.Center,
    ) {
        // The prepared pictures, as on the wall; while the row slides, one goes over into the next.
        Canvas(Modifier.size(LargePlate.dp)) {
            val t = (shown.value - base).coerceIn(0f, 1f)
            drawIntoCanvas { canvas ->
                for (step in 0..1) {
                    val picture = pictures[stations[Math.floorMod(base + step, count)].id] ?: continue
                    TilePaint.alpha = (255 * if (step == 0) 1f - t else t).roundToInt()
                    // Its square fills this space; at the head unit's density that is one pixel to one.
                    val scale = size.width / picture.side
                    canvas.nativeCanvas.save()
                    canvas.nativeCanvas.scale(scale, scale)
                    canvas.nativeCanvas.drawBitmap(picture.bitmap, -TilePad.toFloat(), -TilePad.toFloat(), TilePaint)
                    canvas.nativeCanvas.restore()
                }
            }
        }
        Box(
            Modifier.align(Alignment.BottomEnd).padding(8.dp).size(36.dp)
                .background(colors.screen.copy(alpha = 0.85f), CircleShape)
                .border(1.dp, edge, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(if (playing) R.drawable.ic_radio_stop else R.drawable.ic_radio_play),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = colors.lit,
            )
        }
    }
}

/**
 * The large tile's light, after Rune's target: a close, bright glow of about 5 dp and a wide, weak one
 * gone after about 25 dp outside its edge; glass from [MediaColors.tileTop] to a little lighter at the
 * bottom inside, lit from the edge inwards over about 11 dp; and a 1.5 dp edge. All gradients: no blur and
 * no steps. Used by the radio's large station and the podcast's picture.
 */
fun Modifier.largeTileLight(colors: MediaColors): Modifier = drawWithCache {
    val radius = LargeRadius.dp.toPx()
    val rect = androidx.compose.ui.geometry.Rect(Offset.Zero, size)
    val glass = Brush.verticalGradient(listOf(colors.tileTop, colors.tileBottom))
    val edgeWidth = 1.5.dp.toPx()
    val corner = androidx.compose.ui.geometry.CornerRadius(radius)
    val rounded = androidx.compose.ui.graphics.Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(rect, corner)) }
    val closeGlowMask = Brush.verticalGradient(
        0f to Color.White.copy(alpha = CloseGlowTop),
        ((size.height - radius) / size.height) to Color.White.copy(alpha = CloseGlowTop),
        1f to Color.White.copy(alpha = CloseGlowBottom),
        startY = 0f,
        endY = size.height,
    )
    onDrawWithContent {
        edgeGlow(rect, radius, 25.dp.toPx(), colors.tileGlow.copy(alpha = 0.16f))
        // The close glow, weak along the top and sides and brighter along the bottom, as in Rune's original:
        // drawn whole in its own layer, then faded by a mask from top to bottom.
        val close = 5.dp.toPx()
        drawContext.canvas.saveLayer(rect.inflate(close), androidx.compose.ui.graphics.Paint())
        edgeGlow(rect, radius, close, colors.tileGlow)
        drawRect(closeGlowMask, topLeft = Offset(-close, -close), size = Size(size.width + 2 * close, size.height + 2 * close), blendMode = BlendMode.DstIn)
        drawContext.canvas.restore()
        drawRoundRect(glass, cornerRadius = corner)
        clipPath(rounded) { edgeGlow(rect, radius, 11.dp.toPx(), colors.tileInner, inside = true) }
        drawContent()
        drawRoundRect(
            colors.tileEdge,
            topLeft = Offset(edgeWidth / 2, edgeWidth / 2),
            size = Size(size.width - edgeWidth, size.height - edgeWidth),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius - edgeWidth / 2),
            style = androidx.compose.ui.graphics.drawscope.Stroke(edgeWidth),
        )
    }
}

/** The large tile's close glow along its top and sides, and along its bottom. */
private const val CloseGlowTop = 0.15f
private const val CloseGlowBottom = 0.35f

/** The card joined to the large tile's right edge: dark glass, about 80 % opaque, with a thin edge. */
@Composable
fun MediaCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val colors = mediaColors()
    val shape = RoundedCornerShape(topEnd = LargeRadius.dp, bottomEnd = LargeRadius.dp)
    Column(
        modifier
            .clip(shape)
            .background(colors.card)
            .border(1.dp, colors.edge, shape)
            .padding(start = 20.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        content = content,
    )
}

/**
 * A faded mirror of [content], [ReflectionGap] under its lower edge at [bottom] and as wide as it, for the
 * podcast's picture in the large tile: [LargeMirrorShare] of [ReflectionStrength] at the top, gone
 * [ReflectionFade] below.
 */
@Composable
fun MirrorOf(left: Float, bottom: Float, side: Float, content: @Composable () -> Unit) {
    Box(
        Modifier.offset(left.dp, (bottom + ReflectionGap).dp).size(side.dp, ReflectionFade.dp)
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen; clip = true }
            .drawWithContent {
                drawContent()
                drawRect(
                    Brush.verticalGradient(0f to Color.White.copy(alpha = ReflectionStrength * LargeMirrorShare), 1f to Color.Transparent),
                    blendMode = BlendMode.DstIn,
                )
            }
            .clearAndSetSemantics {},
    ) {
        Box(Modifier.layout { m, c ->
            val s = side.dp.roundToPx()
            val p = m.measure(Constraints.fixed(s, s))
            layout(c.maxWidth, c.maxHeight) { p.place(0, 0) }
        }.graphicsLayer { scaleY = -1f }) {
            content()
        }
    }
}

/** The first line in the card: the station's or the show's name, 20 semibold. */
@Composable
fun CardName(text: String) {
    androidx.compose.material3.Text(
        text,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.SemiBold,
        fontFamily = no.kasseth.ttlauncher.ui.theme.LocalSkin.current.font,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Any other line in the card, 17. */
@Composable
fun CardLine(text: String, color: Color = Color.Unspecified, maxLines: Int = 1) {
    androidx.compose.material3.Text(
        text,
        color = color,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}
