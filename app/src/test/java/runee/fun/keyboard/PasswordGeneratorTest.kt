package runee.`fun`.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
        assertEquals(listOf(12, 24), PasswordGenerator.LENGTH_OPTIONS)
        for (n in PasswordGenerator.LENGTH_OPTIONS) {
            val lengthDigits = n.toString()
            val consonantCount = n - 2 - lengthDigits.length
            val pattern = Regex("^[A-Z][b-df-hj-np-tv-z]{${consonantCount}}${lengthDigits}!$")
            PasswordGenerator.generateBulk(n).forEach { word ->
                assertEquals("length for $n", n, word.length)
                assertTrue("pattern for '$word' at length $n", pattern.matches(word))
                assertEquals("last symbol of '$word'", '!', word.last())
                assertEquals("matchedLengthOption for '$word'", n, PasswordGenerator.matchedLengthOption(word))
            }
        }
    }

    @Test
    fun matchedLengthOptionRejectsNonGeneratorWords() {
        assertNull(PasswordGenerator.matchedLengthOption("Abcdef12?"))
        assertNull(PasswordGenerator.matchedLengthOption("Abcdef8!"))
        assertNull(PasswordGenerator.matchedLengthOption("kSecretPw!1"))
        assertNull(PasswordGenerator.matchedLengthOption("Abcdefghijklmnop18!"))
    }

    @Test
    fun digitsBeforeSymbolEqualChosenLength() {
        for (n in PasswordGenerator.LENGTH_OPTIONS) {
            val lengthDigits = n.toString()
            PasswordGenerator.generateBulk(n).forEach { word ->
                assertEquals(
                    "digits of '$word'",
                    lengthDigits,
                    word.substring(word.length - 1 - lengthDigits.length, word.length - 1)
                )
            }
        }
    }

    @Test
    fun noVowelFromSecondLetterOn() {
        for (n in PasswordGenerator.LENGTH_OPTIONS) {
            PasswordGenerator.generateBulk(n).forEach { word ->
                assertTrue("first letter of '$word' is uppercase", word.first().isUpperCase())
                assertTrue("no vowel in '$word' after first letter", word.drop(1).none { it.lowercaseChar() in "aeiou" })
            }
        }
    }

    @Test
    fun lastSymbolIsAlwaysBang() {
        assertEquals('!', PasswordGenerator.LAST_SYMBOL)
    }

    @Test
    fun lengthOutsideOptionsIsRejected() {
        // Regresi: panjang di luar pilihan (12, 24), termasuk 8, 15, dan 18 yang lama, harus ditolak.
        listOf(0, 7, 8, 9, 10, 11, 13, 14, 15, 16, 17, 18, 20, 23, 25).forEach { bad ->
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
        val first = PasswordGenerator.generateBulk(24)
        val second = PasswordGenerator.generateBulk(24)
        assertTrue("two batches should not be identical", first != second)
    }
}
