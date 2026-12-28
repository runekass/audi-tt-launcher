package no.kasseth.ttlauncher.feature.keyboard

import kotlin.math.abs

/** What a key does. */
enum class KeyKind { CHAR, SHIFT, BACKSPACE, LAYER, SPACE, ACTION }

/**
 * One key, in dp on a keyboard [KeyboardFrame] wide and [KeyboardHeight] high: [row] 0 is the top one.
 * [char] is what a [KeyKind.CHAR] key types (small, for a letter).
 */
data class Key(val kind: KeyKind, val row: Int, val left: Float, val width: Float, val char: Char = ' ') {
    val right: Float get() = left + width
    val centreX: Float get() = left + width / 2
    val top: Float get() = RowCentres[row] - KeyHeight / 2
}

/** A key's touch area, in the same dp. */
data class TouchArea(val left: Float, val top: Float, val right: Float, val bottom: Float)

/**
 * After Rune's keyboard-target picture (dp on 1024 x 600): the keyboard takes y 371 to 600, its rows are
 * centred at y 404, 459, 513 and 568, and letter keys are 78 x 45 with 11 between them.
 */
const val KeyboardFrame = 1024f
const val KeyboardHeight = 229f
const val KeyHeight = 45f
const val KeyGap = 11f
const val KeyWidth = 78f
const val KeyRadius = 6f
private const val Margin = 28f
/** Shift, backspace, 123 and Search: two keys and the gap between. */
const val WideKeyWidth = 2 * KeyWidth + KeyGap
private const val SpaceWidth = 5 * KeyWidth + 4 * KeyGap
val RowCentres = listOf(33f, 88f, 142f, 197f)

/** The second row is set in as in the picture: 11 keys 74 wide from x 66 to 996, about 11.6 apart. */
const val SecondRowStart = 66f
const val SecondRowKeyWidth = 74f
const val SecondRowGap = (KeyboardFrame - Margin - SecondRowStart - 11 * SecondRowKeyWidth) / 10

private const val LetterRow1 = "qwertyuiopå"
private const val LetterRow2 = "asdfghjkløæ"
private const val LetterRow3 = "zxcvbnm"
private const val SymbolRow1 = "1234567890-"
private const val SymbolRow2 = "/&()':#+@°\""
private const val SymbolRow3 = "!?;%*=_"

/** The keys, letters or (with [symbols]) digits and signs; the bottom row is the same in both. */
fun keyboardKeys(symbols: Boolean): List<Key> = buildList {
    addAll(charRow(0, if (symbols) SymbolRow1 else LetterRow1, Margin))
    addAll(charRow(1, if (symbols) SymbolRow2 else LetterRow2, SecondRowStart, SecondRowKeyWidth, SecondRowGap))
    // Shift only means something for letters; its place stays empty among the signs.
    if (!symbols) add(Key(KeyKind.SHIFT, 2, Margin, WideKeyWidth))
    addAll(charRow(2, if (symbols) SymbolRow3 else LetterRow3, Margin + WideKeyWidth + KeyGap))
    add(Key(KeyKind.BACKSPACE, 2, KeyboardFrame - Margin - WideKeyWidth, WideKeyWidth))
    var x = Margin
    fun next(kind: KeyKind, width: Float, char: Char = ' ') {
        add(Key(kind, 3, x, width, char))
        x += width + KeyGap
    }
    next(KeyKind.LAYER, WideKeyWidth)
    next(KeyKind.CHAR, KeyWidth, ',')
    next(KeyKind.SPACE, SpaceWidth, ' ')
    next(KeyKind.CHAR, KeyWidth, '.')
    next(KeyKind.ACTION, WideKeyWidth)
}

private fun charRow(row: Int, chars: String, start: Float, width: Float = KeyWidth, gap: Float = KeyGap) =
    chars.mapIndexed { i, c -> Key(KeyKind.CHAR, row, start + i * (width + gap), width, c) }

/**
 * Each key's touch area takes half of every gap round it, and those at the ends of a row, and in the top
 * and bottom rows, reach the keyboard's edges, so a tap anywhere on the keyboard hits a key.
 */
fun touchArea(keys: List<Key>, key: Key): TouchArea {
    val row = keys.filter { it.row == key.row }.sortedBy { it.left }
    val i = row.indexOf(key)
    val left = if (i <= 0) 0f else (row[i - 1].right + key.left) / 2
    val right = if (i >= row.lastIndex) KeyboardFrame else (key.right + row[i + 1].left) / 2
    val top = if (key.row == 0) 0f else (RowCentres[key.row - 1] + RowCentres[key.row]) / 2
    val bottom = if (key.row == RowCentres.lastIndex) KeyboardHeight else (RowCentres[key.row] + RowCentres[key.row + 1]) / 2
    return TouchArea(left, top, right, bottom)
}

/** The key whose touch area holds ([x], [y]), or null outside the keyboard. */
fun keyAt(keys: List<Key>, x: Float, y: Float): Key? {
    if (x < 0f || x > KeyboardFrame || y < 0f || y > KeyboardHeight) return null
    return keys.firstOrNull { key ->
        val area = touchArea(keys, key)
        x >= area.left && x < area.right && y >= area.top && y < area.bottom
    } ?: keys.firstOrNull { key ->
        // The right and bottom edges themselves.
        val area = touchArea(keys, key)
        x >= area.left && x <= area.right && y >= area.top && y <= area.bottom
    }
}

/**
 * How far [key] is towards the sides, 0 in the middle to 1 at the outermost keys: the keys go from the
 * middle's colour to the sides' as in the picture.
 */
fun sideShare(key: Key): Float {
    val middle = KeyboardFrame / 2
    val outermost = middle - Margin - KeyWidth / 2
    return (abs(key.centreX - middle) / outermost).coerceIn(0f, 1f)
}
