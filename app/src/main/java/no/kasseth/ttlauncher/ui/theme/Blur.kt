package no.kasseth.ttlauncher.ui.theme

/**
 * A soft copy of an alpha picture [width] x [height] (values 0 to 255), blurred by about [radius] pixels:
 * three box blurs each way, which is close to a Gaussian. Made once for a glow, never while drawing.
 * The picture should have [radius] empty pixels round what is drawn, so the glow is not cut off.
 */
fun blurAlpha(alpha: IntArray, width: Int, height: Int, radius: Int): IntArray {
    require(alpha.size == width * height)
    if (radius <= 0) return alpha.copyOf()
    // Three boxes of this half width spread about as far as one Gaussian of the radius.
    val half = maxOf(1, radius / 2)
    var a = alpha.copyOf()
    var b = IntArray(a.size)
    repeat(3) {
        boxPass(a, b, width, height, half, horizontal = true)
        boxPass(b, a, width, height, half, horizontal = false)
    }
    return a
}

private fun boxPass(from: IntArray, to: IntArray, width: Int, height: Int, half: Int, horizontal: Boolean) {
    val lines = if (horizontal) height else width
    val length = if (horizontal) width else height
    val span = 2 * half + 1
    for (line in 0 until lines) {
        fun at(i: Int): Int {
            if (i < 0 || i >= length) return 0
            return if (horizontal) from[line * width + i] else from[i * width + line]
        }
        var sum = 0
        for (i in -half..half) sum += at(i)
        for (i in 0 until length) {
            val value = (sum + span / 2) / span
            if (horizontal) to[line * width + i] = value else to[i * width + line] = value
            sum += at(i + half + 1) - at(i - half)
        }
    }
}
