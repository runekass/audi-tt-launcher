package no.kasseth.ttlauncher.feature.radio

import kotlin.math.ceil
import kotlin.math.floor

/*
 * The shape of the media screen's carousel, after Rune's media picture, in dp. The current tile stands left
 * of the middle with the glass card beside it; the tiles just right of it lie behind the card, dimmed; past
 * the card they are bright and grow towards the right edge, turned as on a curved wall. Two or three turned
 * tiles show on the left.
 */

/** The current tile's size. */
const val CurrentTile = 200f

/** Where the current tile's middle stands, as a share of the width. */
const val CurrentAt = 0.23f

/** The card's right edge, as a share of the width. */
const val CardEndAt = 0.61f

/** Room between the current tile and the card. */
const val CardGap = 8f

/** How many tiles at most show left of the current one. */
const val TilesLeft = 3

private const val LeftSizes0 = 150f
private const val LeftShrink = 14f
private const val LeftOverlap = 0.55f

/** How much of the first tile on the left lies behind the current one, as a share of its size. */
private const val LeftFirstIn = 0.1f
private const val BehindSize = 90f
private const val BehindStep = 76f
private const val BehindAlpha = 0.28f
private const val PastFirstSize = 110f
private const val PastGrowth = 15f
private const val PastOverlap = 0.88f
private const val PastGap = 12f

/**
 * Where a tile stands: [x] is its middle from the carousel's left edge, [size] its width and height, [alpha]
 * its brightness, [turn] its rotation about the vertical axis in degrees, and [z] what lies in front: higher
 * is nearer. [behindCard] is true for the dimmed tiles under the card.
 */
data class TilePose(val x: Float, val size: Float, val alpha: Float, val turn: Float, val z: Float, val behindCard: Boolean)

/** The card's left and right edges for a carousel [width] dp wide. */
fun cardSpan(width: Float): Pair<Float, Float> = width * CurrentAt + CurrentTile / 2 + CardGap to width * CardEndAt

/** The poses at whole steps from the current tile: index 0 is [TilesLeft] steps left of it. */
private fun anchors(width: Float): List<TilePose> {
    val centre = width * CurrentAt
    // Left: turned tiles, each partly behind the one nearer the middle.
    val left = mutableListOf<TilePose>()
    var size = LeftSizes0
    var x = centre - CurrentTile / 2 - size * LeftFirstIn
    for (step in 1..TilesLeft) {
        left += TilePose(x, size, (1f - 0.2f * step).coerceAtLeast(0.35f), 22f + 8f * step, -step.toFloat(), false)
        val next = size - LeftShrink
        x -= (size / 2 + next / 2) * LeftOverlap
        size = next
    }
    val current = TilePose(centre, CurrentTile, 1f, 0f, 100f, false)
    val (cardStart, cardEnd) = cardSpan(width)
    val right = mutableListOf<TilePose>()
    // Behind the card: small, nearly flat and dim, as many as fit under it.
    x = cardStart + BehindSize / 2 + 4f
    var step = 1
    while (x + BehindSize / 2 <= cardEnd + 10f) {
        right += TilePose(x, BehindSize, BehindAlpha, -8f, step.toFloat(), true)
        x += BehindStep
        step++
    }
    // Past the card: bright, larger and more turned towards the edge, each over the one before.
    size = PastFirstSize
    x = cardEnd + PastGap + size / 2
    var past = 0
    while (x - size / 2 < width) {
        right += TilePose(x, size, 1f, -(18f + 6f * past).coerceAtMost(42f), 20f + past, false)
        val next = size + PastGrowth
        x += (size / 2 + next / 2) * PastOverlap
        size = next
        past++
    }
    return left.reversed() + current + right
}

/**
 * The pose of a tile [d] steps right of the current one (negative is left), for a carousel [width] dp wide.
 * Between whole steps, as while the row slides, the pose is between those of the steps either side. Null
 * where no tile shows: more than [TilesLeft] left, or past the right edge.
 */
fun carouselPose(d: Float, width: Float): TilePose? {
    val all = anchors(width)
    val i = d + TilesLeft
    if (i < 0f || i > all.lastIndex.toFloat()) return null
    val lo = floor(i).toInt()
    val hi = ceil(i).toInt()
    if (lo == hi) return all[lo]
    val t = i - lo
    val a = all[lo]
    val b = all[hi]
    fun mix(p: Float, q: Float) = p + (q - p) * t
    return TilePose(mix(a.x, b.x), mix(a.size, b.size), mix(a.alpha, b.alpha), mix(a.turn, b.turn), mix(a.z, b.z), if (t < 0.5f) a.behindCard else b.behindCard)
}

/** How many tiles show right of the current one for a carousel [width] dp wide. */
fun tilesRight(width: Float): Int = anchors(width).size - TilesLeft - 1

/**
 * [d] moved into the steps the carousel shows, for a row of [count] stations without ends: about a third of
 * them left, at most [TilesLeft], and the rest right, where there is room. With 12 stations, -3 to 8.
 */
fun wrapSteps(d: Float, count: Int): Float {
    if (count == 0) return d
    val left = minOf(TilesLeft, (count - 1) / 3)
    val m = ((d + left) % count + count) % count
    return m - left
}
