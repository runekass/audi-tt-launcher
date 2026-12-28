package no.kasseth.ttlauncher.feature.keyboard

/**
 * A change our keyboard makes to a field: the text from [start] until [end] becomes [text], and the cursor
 * goes after it.
 */
data class TextChange(val start: Int, val end: Int, val text: String) {
    val cursor: Int get() = start + text.length

    fun applyTo(old: CharSequence): String = old.substring(0, start) + text + old.substring(end)
}

/**
 * [typed] at the cursor, or in place of the selection from [selectionStart] to [selectionEnd] (in either
 * order). Null when it would make the text longer than [maxLength], so the field stays as it was.
 */
fun typedChange(text: CharSequence, selectionStart: Int, selectionEnd: Int, typed: String, maxLength: Int): TextChange? {
    if (typed.isEmpty()) return null
    val (start, end) = ordered(text, selectionStart, selectionEnd)
    if (text.length - (end - start) + typed.length > maxLength) return null
    return TextChange(start, end, typed)
}

/**
 * Backspace: removes the selection, or else the character before the cursor (both halves of one written
 * as two chars, such as an emoji pasted in). Null at the start of the text.
 */
fun backspaceChange(text: CharSequence, selectionStart: Int, selectionEnd: Int): TextChange? {
    val (start, end) = ordered(text, selectionStart, selectionEnd)
    if (start != end) return TextChange(start, end, "")
    if (start == 0) return null
    val pair = start >= 2 && text[start - 1].isLowSurrogate() && text[start - 2].isHighSurrogate()
    return TextChange(if (pair) start - 2 else start - 1, start, "")
}

private fun ordered(text: CharSequence, a: Int, b: Int): Pair<Int, Int> =
    minOf(a, b).coerceIn(0, text.length) to maxOf(a, b).coerceIn(0, text.length)

/** When a field wants a capital letter by itself. */
enum class Capitals {
    NONE,

    /** At the start, as for a name. */
    FIRST,

    /** At the start of each word, as for an address. */
    WORDS,
}

/**
 * Whether shift is on by itself with [before] in front of the cursor. Shift is worked out again after each
 * change, so shift goes back to small letters after one letter.
 */
fun capitalNext(capitals: Capitals, before: CharSequence): Boolean = when (capitals) {
    Capitals.NONE -> false
    Capitals.FIRST -> before.isBlank()
    Capitals.WORDS -> before.isEmpty() || before.last() == ' '
}

/** [key] as typed, a capital while [shifted]. */
fun letterFor(key: Char, shifted: Boolean): Char = if (shifted) key.uppercaseChar() else key

/** What a key press does to the field, and whether shift is on after it. */
data class KeyResult(val change: TextChange?, val shiftedAfter: Boolean)

/**
 * A key that types [typed] (a letter is made a capital while [shifted]) into [text] with the selection
 * [selectionStart] to [selectionEnd]. Shift is worked out from the text the press leaves, at once, so two
 * fast letters cannot both become capitals while the field catches up. A press that changes nothing (the
 * field is full) leaves shift as it was.
 */
fun pressTyping(
    text: CharSequence,
    selectionStart: Int,
    selectionEnd: Int,
    typed: Char,
    shifted: Boolean,
    capitals: Capitals,
    maxLength: Int,
): KeyResult {
    val change = typedChange(text, selectionStart, selectionEnd, letterFor(typed, shifted).toString(), maxLength)
        ?: return KeyResult(null, shifted)
    return KeyResult(change, shiftAfter(text, change, capitals))
}

/** Backspace, and whether shift is on after it (a capital again once a name is emptied). */
fun pressBackspace(text: CharSequence, selectionStart: Int, selectionEnd: Int, shifted: Boolean, capitals: Capitals): KeyResult {
    val change = backspaceChange(text, selectionStart, selectionEnd) ?: return KeyResult(null, shifted)
    return KeyResult(change, shiftAfter(text, change, capitals))
}

private fun shiftAfter(text: CharSequence, change: TextChange, capitals: Capitals): Boolean =
    capitalNext(capitals, change.applyTo(text).substring(0, change.cursor))

/** How long a held backspace waits before deleting again for the [repeat]th time (0 is the first), in ms. */
fun backspaceDelay(repeat: Int): Long = when {
    repeat <= 0 -> FirstRepeatDelay
    repeat < FastAfter -> RepeatDelay
    else -> FastRepeatDelay
}

const val FirstRepeatDelay = 450L
const val RepeatDelay = 90L
const val FastRepeatDelay = 45L

/** After this many repeats a held backspace goes faster. */
private const val FastAfter = 10

/** The length limit of a field that has none of its own, for our keyboard and for paste. */
const val DefaultMaxLength = 100
