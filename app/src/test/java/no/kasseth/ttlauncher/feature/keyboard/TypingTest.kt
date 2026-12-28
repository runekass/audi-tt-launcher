package no.kasseth.ttlauncher.feature.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TypingTest {

    /** Types [typed] into [text] with the cursor or selection at [start]..[end], as the keyboard does. */
    private fun type(text: String, start: Int, end: Int, typed: String, max: Int = 50): Pair<String, Int>? =
        typedChange(text, start, end, typed, max)?.let { it.applyTo(text) to it.cursor }

    private fun back(text: String, start: Int, end: Int = start): Pair<String, Int>? =
        backspaceChange(text, start, end)?.let { it.applyTo(text) to it.cursor }

    @Test
    fun `a letter goes in at the cursor`() {
        assertEquals("Oslo" to 2, type("Olo", 1, 1, "s"))
        assertEquals("Oslo" to 4, type("Osl", 3, 3, "o"))
        assertEquals("a" to 1, type("", 0, 0, "a"))
    }

    @Test
    fun `a letter replaces the selection, in either direction`() {
        assertEquals("Bgen" to 1, type("Oslogen", 0, 4, "B"))
        assertEquals("Bgen" to 1, type("Oslogen", 4, 0, "B"))
    }

    @Test
    fun `backspace removes the selection`() {
        assertEquals("gen" to 0, back("Oslogen", 0, 4))
        assertEquals("Osgen" to 2, back("Oslogen", 4, 2))
    }

    @Test
    fun `backspace removes the character before the cursor, and nothing at the start`() {
        assertEquals("Osl" to 3, back("Oslo", 4))
        assertEquals("slo" to 0, back("Oslo", 1))
        assertNull(back("Oslo", 0))
        assertNull(back("", 0))
    }

    @Test
    fun `backspace removes both halves of a character written as two`() {
        val text = "a🚗"
        assertEquals("a" to 1, back(text, 3))
    }

    @Test
    fun `the length limit holds when typing`() {
        assertEquals("abc" to 3, type("ab", 2, 2, "c", max = 3))
        assertNull(type("abc", 3, 3, "d", max = 3))
        // A full field still takes a letter in place of a selection.
        assertEquals("abd" to 3, type("abc", 2, 3, "d", max = 3))
    }

    @Test
    fun `the length limit holds for more than one character, as when pasting`() {
        assertNull(type("abc", 3, 3, "de", max = 4))
        assertEquals("abcd" to 4, type("abc", 3, 3, "d", max = 4))
        assertEquals("ade" to 3, type("abc", 1, 3, "de", max = 3))
    }

    @Test
    fun `a name gets a capital first, and shift goes back after one letter`() {
        assertTrue(capitalNext(Capitals.FIRST, ""))
        val first = letterFor('r', capitalNext(Capitals.FIRST, ""))
        assertEquals('R', first)
        assertFalse(capitalNext(Capitals.FIRST, "R"))
        assertEquals('u', letterFor('u', capitalNext(Capitals.FIRST, "R")))
        // Not after a space in the middle of a name.
        assertFalse(capitalNext(Capitals.FIRST, "Rune "))
        // After everything is deleted, a capital again.
        assertTrue(capitalNext(Capitals.FIRST, ""))
    }

    @Test
    fun `two fast letters do not both become capitals`() {
        // Shift comes from each press itself, not from the field once it has caught up.
        val first = pressTyping("", 0, 0, 'm', shifted = true, Capitals.FIRST, maxLength = 50)
        assertEquals("M", first.change?.applyTo(""))
        assertFalse(first.shiftedAfter)
        val second = pressTyping("M", 1, 1, 'o', first.shiftedAfter, Capitals.FIRST, maxLength = 50)
        assertEquals("Mo", second.change?.applyTo("M"))
        assertFalse(second.shiftedAfter)
    }

    @Test
    fun `shift tapped in a name gives one capital, then small letters`() {
        val capital = pressTyping("Rune", 4, 4, 'k', shifted = true, Capitals.FIRST, maxLength = 50)
        assertEquals("RuneK", capital.change?.applyTo("Rune"))
        assertFalse(capital.shiftedAfter)
    }

    @Test
    fun `a full field leaves shift as it was`() {
        val full = pressTyping("abc", 3, 3, 'd', shifted = true, Capitals.NONE, maxLength = 3)
        assertNull(full.change)
        assertTrue(full.shiftedAfter)
    }

    @Test
    fun `shift comes back when a name is emptied, and after a space in an address`() {
        assertTrue(pressBackspace("R", 1, 1, shifted = false, Capitals.FIRST).shiftedAfter)
        assertTrue(pressTyping("Kong", 4, 4, ' ', shifted = false, Capitals.WORDS, maxLength = 50).shiftedAfter)
        assertFalse(pressBackspace("Ru", 2, 2, shifted = false, Capitals.FIRST).shiftedAfter)
    }

    @Test
    fun `an address gets a capital at each word`() {
        assertTrue(capitalNext(Capitals.WORDS, ""))
        assertTrue(capitalNext(Capitals.WORDS, "Kong "))
        assertFalse(capitalNext(Capitals.WORDS, "Kong O"))
    }

    @Test
    fun `a search gets no capital by itself`() {
        assertFalse(capitalNext(Capitals.NONE, ""))
        assertEquals('ø', letterFor('ø', false))
        assertEquals('Ø', letterFor('ø', true))
        assertEquals('Å', letterFor('å', true))
    }

    @Test
    fun `a held backspace waits, then repeats, then goes faster`() {
        assertEquals(FirstRepeatDelay, backspaceDelay(0))
        assertEquals(RepeatDelay, backspaceDelay(1))
        assertEquals(RepeatDelay, backspaceDelay(9))
        assertEquals(FastRepeatDelay, backspaceDelay(10))
        assertEquals(FastRepeatDelay, backspaceDelay(100))
    }
}
