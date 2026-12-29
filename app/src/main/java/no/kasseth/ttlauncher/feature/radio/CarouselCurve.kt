package no.kasseth.ttlauncher.feature.radio

import kotlin.math.floor

/*
 * The media screen after Rune's target picture (media-screen-target.png, 2026-12-27), in dp on the
 * 1024 x 600 screen, with 0 at the screen's top left. The stations stand as one curved wall: low and wide
 * in the middle, taller and narrower towards both edges, as seen from inside a ring. Every tile is a
 * trapezoid whose left and right edges take the wall's height at that x, so the tops and bottoms form one
 * unbroken line. The large tile and the card lie over the wall, left of the middle.
 */

/** The width the frame is drawn for; on a wider or narrower screen x is scaled. */
const val FrameWidth = 1024f

/** The wall's middle line, from the top of the screen. */
const val WallMiddle = 269f

/** The wall's height at these x, linear between them and beyond the ends. */
private val WallHeights = listOf(
    0f to 186f, 55f to 162f, 126f to 136f, 230f to 92f, 336f to 77f, 620f to 80f,
    686f to 86f, 757f to 97f, 830f to 114f, 904f to 139f, 983f to 180f, 1024f to 204f,
)

/**
 * The slots' left and right edges at rest, from [FirstSlot]. Slot 0 is behind the large tile, and the
 * ones at either end are just off the screen, so a tile slides in rather than appears.
 */
private val Slots = listOf(
    -91f to -19f, -13f to 55f, 61f to 130f, 136f to 330f,
    336f to 402f, 407f to 473f, 478f to 544f, 549f to 615f, 620f to 686f, 691f to 757f,
    762f to 830f, 835f to 904f, 909f to 983f, 989f to 1068f, 1074f to 1160f,
)

/** The leftmost slot, off the screen; slot 0 is the current station's. */
const val FirstSlot = -3

/** The rightmost slot, off the screen. */
val LastSlot: Int = FirstSlot + Slots.lastIndex

/** The large tile, over slot 0: x from [LargeLeft] to [LargeRight], y from [LargeTop] to [LargeBottom]. */
const val LargeLeft = 126f
const val LargeRight = 332f
const val LargeTop = 168f
const val LargeBottom = 374f
const val LargeRadius = 14f

/** The logo's plate inside the large tile. */
const val LargePlate = 164f

/** The card, joined to the large tile's right edge and lower than it. */
const val CardLeft = LargeRight
const val CardRight = 604f
const val CardTop = 190f
const val CardBottom = 352f

/**
 * The card's left edge and width, in dp, on a stage [sx] times as wide as the frame. The large tile keeps its
 * size, so the card starts at its right edge to stay joined to it, and ends where the frame's card ends.
 */
fun mediaCardSpan(sx: Float): Pair<Float, Float> {
    val left = LargeLeft * sx + (LargeRight - LargeLeft)
    return left to (CardRight * sx - left)
}

/** The tabs' text is centred at this y, and their line at this y. */
const val TabsMiddle = 67f
const val TabsLine = 90f

/**
 * The touch area of the bar of favourites or shows, with its ‹ › buttons: 64 dp, round the bar's 48 dp
 * from y 437 to 485 in Rune's target.
 */
const val BarTop = 429f
const val BarBottom = 493f

/** The previous and next buttons over the wall: centred at these x and this y, this wide. */
const val StepLeftX = 48f
const val StepRightX = 976f
const val StepY = 269f
const val StepSize = 64f

/** The reflection starts this far under the wall's lower edge and has faded out this far below it. */
const val ReflectionGap = 3f
const val ReflectionFade = 95f
const val ReflectionStrength = 0.4f

/** Under the large tile the mirror is this share of [ReflectionStrength], as in Rune's original. */
const val LargeMirrorShare = 1f / 3f

/**
 * How strong the mirror of a tile [position] steps from the large tile is, as a share of
 * [ReflectionStrength]: [LargeMirrorShare] under the large tile, full from one step away, and in between
 * while the row slides.
 */
fun mirrorShare(position: Float): Float {
    val away = kotlin.math.abs(position).coerceAtMost(1f)
    return LargeMirrorShare + (1f - LargeMirrorShare) * away
}

/** The wall fades to the background over this much at the left and the right edge. */
const val EdgeFadeLeft = 72f
const val EdgeFadeRight = 80f

/** The one soft glow on the background. */
const val GlowX = 512f
const val GlowY = 415f

/** The wall's height at [x], from the middle line's [WallMiddle] half up and half down. */
fun wallHeight(x: Float): Float {
    // Past either end the first or last part goes on in a straight line.
    val i = when (val first = WallHeights.indexOfFirst { it.first >= x }) {
        -1 -> WallHeights.lastIndex
        0 -> 1
        else -> first
    }
    val (x0, h0) = WallHeights[i - 1]
    val (x1, h1) = WallHeights[i]
    return h0 + (h1 - h0) * (x - x0) / (x1 - x0)
}

/** The wall's top and bottom at [x]. */
fun wallTop(x: Float): Float = WallMiddle - wallHeight(x) / 2
fun wallBottom(x: Float): Float = WallMiddle + wallHeight(x) / 2

/**
 * A tile on the wall: its left and right edges, and its top and bottom at each, which are the wall's
 * there. The corners go clockwise from the top left in [corners].
 */
data class WallTile(val left: Float, val right: Float) {
    val topLeft get() = wallTop(left)
    val bottomLeft get() = wallBottom(left)
    val topRight get() = wallTop(right)
    val bottomRight get() = wallBottom(right)

    /** x, y of the top left, top right, bottom right and bottom left corners. */
    fun corners(): FloatArray = floatArrayOf(left, topLeft, right, topRight, right, bottomRight, left, bottomLeft)

    /** The same, mirrored under the wall's lower edge with [ReflectionGap] between. */
    fun mirrored(): FloatArray = floatArrayOf(
        left, bottomLeft + ReflectionGap + (bottomLeft - topLeft),
        right, bottomRight + ReflectionGap + (bottomRight - topRight),
        right, bottomRight + ReflectionGap,
        left, bottomLeft + ReflectionGap,
    )
}

/**
 * The tile [slot] steps right of the current station (negative is left). Between whole steps, as while
 * the row slides, its edges are between those of the slots either side, so it moves along the same curve
 * and the gaps stay as they are. Null outside the slots.
 */
fun wallTile(slot: Float): WallTile? {
    val i = slot - FirstSlot
    if (i < 0f || i > Slots.lastIndex) return null
    val lo = floor(i).toInt().coerceAtMost(Slots.lastIndex - 1)
    val t = i - lo
    val (l0, r0) = Slots[lo]
    val (l1, r1) = Slots[lo + 1]
    return WallTile(l0 + (l1 - l0) * t, r0 + (r1 - r0) * t)
}

/** The slot whose tile is under [x] at rest, or null in a gap or outside the slots. */
fun slotAt(x: Float): Int? = Slots.indexOfFirst { (l, r) -> x in l..r }.takeIf { it >= 0 }?.let { it + FirstSlot }

/** The station in [slot] when station [base] is current, round the ring of [count] stations. */
fun stationInSlot(base: Int, slot: Int, count: Int): Int = Math.floorMod(base + slot, count)

/**
 * The solid plate, as 0xRRGGBB, behind the logos whose background is see-through, from Rune's target
 * picture; null for a logo that brings its own background, which then fills the tile.
 */
fun logoPlate(stationId: String): Long? = when (stationId) {
    "nrk-p1-trondelag" -> 0x12306B
    "nrk-p2" -> 0x5A1230
    "nrk-nyheter" -> 0x0B4A63
    "nrk-klassisk" -> 0x5B1F52
    "nrk-jazz" -> 0x35206E
    "p4" -> 0xFFFFFF
    "radio-rock" -> 0x000000
    else -> null
}
