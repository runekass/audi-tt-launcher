package no.kasseth.ttlauncher.feature.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyLayoutTest {

    private val letters = keyboardKeys(symbols = false)
    private val symbols = keyboardKeys(symbols = true)

    private fun chars(keys: List<Key>, row: Int) =
        keys.filter { it.row == row && it.kind == KeyKind.CHAR }.joinToString("") { it.char.toString() }

    @Test
    fun `the letters are in the picture's rows`() {
        assertEquals("qwertyuiopå", chars(letters, 0))
        assertEquals("asdfghjkløæ", chars(letters, 1))
        assertEquals("zxcvbnm", chars(letters, 2))
        assertEquals(",.", chars(letters, 3))
        assertEquals(
            listOf(KeyKind.LAYER, KeyKind.CHAR, KeyKind.SPACE, KeyKind.CHAR, KeyKind.ACTION),
            letters.filter { it.row == 3 }.map { it.kind },
        )
        assertEquals(KeyKind.SHIFT, letters.first { it.row == 2 }.kind)
        assertEquals(KeyKind.BACKSPACE, letters.last { it.row == 2 }.kind)
    }

    @Test
    fun `123 has the digits and what addresses and names need`() {
        assertEquals("1234567890-", chars(symbols, 0))
        val all = symbols.filter { it.kind == KeyKind.CHAR }.map { it.char }.toSet()
        "-/.,&()':#+@°\"".forEach { assertTrue("$it", it in all) }
        assertTrue(symbols.none { it.kind == KeyKind.SHIFT })
    }

    @Test
    fun `the keys are 78 by 45 with 11 between, the second row set in as in the picture`() {
        for (keys in listOf(letters, symbols)) {
            for (row in listOf(0, 2, 3)) {
                val inRow = keys.filter { it.row == row }.sortedBy { it.left }
                inRow.zipWithNext().forEach { (a, b) -> assertEquals(KeyGap, b.left - a.right, 0.01f) }
                // These rows end 28 from both sides (the signs' third row has no shift at its start).
                if (keys === letters || row != 2) assertEquals(28f, inRow.first().left, 0.01f)
                assertEquals(KeyboardFrame - 28f, inRow.last().right, 0.01f)
            }
            keys.filter { it.kind == KeyKind.CHAR && (it.row == 0 || it.row == 2) }.forEach { assertEquals(KeyWidth, it.width, 0.01f) }
            // The second row: 11 keys 74 wide from x 66 to 996, about 11.6 apart.
            val second = keys.filter { it.row == 1 }.sortedBy { it.left }
            assertEquals(11, second.size)
            assertEquals(66f, second.first().left, 0.01f)
            assertEquals(996f, second.last().right, 0.01f)
            second.forEach { assertEquals(74f, it.width, 0.01f) }
            second.zipWithNext().forEach { (a, b) -> assertEquals(11.6f, b.left - a.right, 0.01f) }
        }
        assertEquals(404f - 371f - KeyHeight / 2, letters.first().top, 0.01f)
    }

    @Test
    fun `a tap in the gap between two keys goes to the nearer one`() {
        val q = letters.first { it.char == 'q' }
        val w = letters.first { it.char == 'w' }
        val y = RowCentres[0]
        assertEquals(q, keyAt(letters, q.right + KeyGap / 2 - 0.5f, y))
        assertEquals(w, keyAt(letters, q.right + KeyGap / 2 + 0.5f, y))
    }

    @Test
    fun `a tap between rows goes to the nearer row`() {
        val x = letters.first { it.char == 'e' }.centreX
        val between = (RowCentres[0] + RowCentres[1]) / 2
        assertEquals('e', keyAt(letters, x, between - 1f)?.char)
        assertEquals('d', keyAt(letters, x, between + 1f)?.char)
    }

    @Test
    fun `the keys at the edges reach the edges`() {
        assertEquals('q', keyAt(letters, 0f, 0f)?.char)
        assertEquals('å', keyAt(letters, KeyboardFrame, 0f)?.char)
        // The second row is set in, but A still reaches the left edge and Æ the right.
        assertEquals('a', keyAt(letters, 0f, RowCentres[1])?.char)
        assertEquals('a', keyAt(letters, 60f, RowCentres[1])?.char)
        assertEquals('æ', keyAt(letters, KeyboardFrame, RowCentres[1])?.char)
        assertEquals(KeyKind.LAYER, keyAt(letters, 0f, KeyboardHeight)?.kind)
        assertEquals(KeyKind.ACTION, keyAt(letters, KeyboardFrame, KeyboardHeight)?.kind)
        assertNull(keyAt(letters, -1f, 10f))
        assertNull(keyAt(letters, 10f, KeyboardHeight + 1f))
    }

    @Test
    fun `every point on the keyboard hits exactly one key`() {
        var x = 0f
        while (x <= KeyboardFrame) {
            var y = 0f
            while (y <= KeyboardHeight) {
                val hits = letters.count { key ->
                    val area = touchArea(letters, key)
                    x >= area.left && x < area.right && y >= area.top && y < area.bottom
                }
                if (x < KeyboardFrame && y < KeyboardHeight) assertEquals("at $x,$y", 1, hits)
                y += 3.7f
            }
            x += 2.9f
        }
    }

    @Test
    fun `the keys go from the middle's colour to the sides'`() {
        assertEquals(1f, sideShare(letters.first { it.char == 'q' }), 0.01f)
        assertEquals(1f, sideShare(letters.first { it.char == 'å' }), 0.01f)
        assertTrue(sideShare(letters.first { it.char == 'y' }) < 0.01f)
    }
}
