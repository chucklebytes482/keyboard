package runee.`fun`.keyboard.data

import java.security.SecureRandom

/**
 * Generator kata sandi massal untuk folder pwd.
 *
 * Pola tiap kata (panjang n, 10 sampai 15):
 * - posisi 1: huruf besar, berurutan A sampai Z (jadi satu batch berisi 26 kata);
 * - posisi 2 sampai n-2: huruf kecil acak a-z;
 * - posisi n-1: satu digit acak 0-9;
 * - posisi n: satu simbol acak dari ! - _
 */
object PasswordGenerator {
    const val MIN_LENGTH = 10
    const val MAX_LENGTH = 15
    const val SYMBOLS = "!-_"

    private const val UPPER = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
    private const val LOWER = "abcdefghijklmnopqrstuvwxyz"
    private const val DIGITS = "0123456789"
    private val random = SecureRandom()

    /** Satu batch: 26 kata sandi, satu per huruf awal A sampai Z. */
    fun generateBulk(length: Int): List<String> {
        require(length in MIN_LENGTH..MAX_LENGTH) { "Panjang harus $MIN_LENGTH sampai $MAX_LENGTH, bukan $length" }
        return UPPER.map { first -> oneWord(length, first) }
    }

    private fun oneWord(length: Int, first: Char): String = buildString {
        append(first)
        repeat(length - 3) { append(LOWER[random.nextInt(LOWER.length)]) }
        append(DIGITS[random.nextInt(DIGITS.length)])
        append(SYMBOLS[random.nextInt(SYMBOLS.length)])
    }
}
