package no.kasseth.ttlauncher.ui.theme

/*
 * The corner buttons' shape, in dp from the screen's top left corner, after Rune's media-screen target and
 * HomeScreen picture (2026-12-28). Plain Kotlin, so it can be tested.
 */

/** A point in dp. */
data class CornerPoint(val x: Float, val y: Float)

/** Which top corner of the screen a corner button sits in. */
enum class CornerSide { START, END }

object CornerGeometry {
    /** The shape's width along the screen's top edge, and its height at the screen's side. */
    const val Width = 105f
    const val Height = 56.5f

    /** The touch area: the whole shape, and at least 64 dp high, as every button used while driving. */
    const val TouchHeight = 64f

    /** The outline: straight from the top edge down, a rounded corner, then straight to the side. */
    val Top = CornerPoint(105f, 0f)
    val SlantEnd = CornerPoint(74f, 47f)
    val Control = CornerPoint(67.7f, 56.5f)
    val CurveEnd = CornerPoint(56f, 56.5f)
    val Side = CornerPoint(0f, 56.5f)

    /** Where the icon's centre is, in the start corner. */
    val IconCentre = CornerPoint(38f, 28.5f)

    /** The outline's line, and how far an icon's glow reaches. */
    const val Line = 1.2f
    const val Glow = 4f

    /** [point] in the corner at [side], inside the button's own box: the end corner is the start one mirrored. */
    fun place(point: CornerPoint, side: CornerSide): CornerPoint =
        if (side == CornerSide.START) point else point.copy(x = Width - point.x)

    /** [point] in the screen's coordinates, on a screen [screenWidth] wide. */
    fun onScreen(point: CornerPoint, side: CornerSide, screenWidth: Float): CornerPoint {
        val placed = place(point, side)
        return if (side == CornerSide.START) placed else placed.copy(x = screenWidth - Width + placed.x)
    }
}
