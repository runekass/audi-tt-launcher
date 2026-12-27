package no.kasseth.ttlauncher.feature.radio

/**
 * A see-through logo's drawn part fills this share of its plate along its longest side, centred, as in
 * Rune's target picture; the empty space round it in the file is cropped first.
 */
const val LogoShare = 0.78f

/**
 * The widths a picture [from] pixels wide is halved through on its way down to [to], each with smoothing,
 * so no step shrinks it more than twice and fine lines do not break up. A last, smaller step to [to] is
 * not in the list. Empty when it is not made smaller by half or more.
 */
fun halvingSteps(from: Int, to: Int): List<Int> {
    val steps = mutableListOf<Int>()
    var width = from
    while (to > 0 && width / 2 >= to) {
        width /= 2
        steps += width
    }
    return steps
}

/** Pixels at least this opaque (of 255) count as drawn. */
const val DrawnAlpha = 16

/**
 * The smallest box round the drawn pixels of an ARGB picture [width] x [height], as left, top, right and
 * bottom with right and bottom just past it; null when nothing is drawn.
 */
fun drawnBounds(pixels: IntArray, width: Int, height: Int, minAlpha: Int = DrawnAlpha): IntArray? {
    var left = width
    var top = height
    var right = -1
    var bottom = -1
    for (y in 0 until height) {
        val row = y * width
        for (x in 0 until width) {
            if ((pixels[row + x] ushr 24) >= minAlpha) {
                if (x < left) left = x
                if (x > right) right = x
                if (y < top) top = y
                bottom = y
            }
        }
    }
    return if (right < 0) null else intArrayOf(left, top, right + 1, bottom + 1)
}
