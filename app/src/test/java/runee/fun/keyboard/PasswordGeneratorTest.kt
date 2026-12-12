package runee.`fun`.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import runee.`fun`.keyboard.data.PasswordGenerator

class PasswordGeneratorTest {

    @Test
    fun batchHasTwentySixWordsOnePerLetterInOrder() {
        val words = PasswordGenerator.generateBulk(12)
        assertEquals(26, words.size)
        assertEquals(('A'..'Z').toList(), words.map { it.first() })
        assertEquals(26, words.toSet().size)
    }

    @Test
    fun everyWordMatchesPatternForEveryAllowedLength() {
        for (n in PasswordGenerator.MIN_LENGTH..PasswordGenerator.MAX_LENGTH) {
            val pattern = Regex("^[A-Z][a-z]{${n - 3}}[0-9][!_-]$")
            PasswordGenerator.generateBulk(n).forEach { word ->
                assertEquals("length for $n", n, word.length)
                assertTrue("pattern for '$word' at length $n", pattern.matches(word))
                assertTrue("symbol of '$word'", word.last() in PasswordGenerator.SYMBOLS)
            }
        }
    }

    @Test
    fun symbolSetIsExactlyBangHyphenUnderscore() {
        assertEquals("!-_", PasswordGenerator.SYMBOLS)
        assertEquals(setOf('!', '-', '_'), PasswordGenerator.SYMBOLS.toSet())
    }

    @Test
    fun lengthOutsideTenToFifteenIsRejected() {
        listOf(PasswordGenerator.MIN_LENGTH - 1, PasswordGenerator.MAX_LENGTH + 1, 0).forEach { bad ->
            try {
                PasswordGenerator.generateBulk(bad)
                fail("length $bad must be rejected")
            } catch (expected: IllegalArgumentException) {
                // expected
            }
        }
    }

    @Test
    fun consecutiveBatchesAreRandomInTheTail() {
        val first = PasswordGenerator.generateBulk(15)
        val second = PasswordGenerator.generateBulk(15)
        assertTrue("two batches should not be identical", first != second)
    }
}
