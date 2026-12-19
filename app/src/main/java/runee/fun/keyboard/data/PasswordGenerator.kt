package runee.`fun`.keyboard.data

import java.security.SecureRandom

/**
 * Generator kata sandi massal (26 batch): satu kata per huruf awal A sampai Z.
 *
 * Pola tiap kata (panjang n, n salah satu dari [LENGTH_OPTIONS]):
 * - posisi 1: huruf besar, berurutan A sampai Z (jadi satu batch berisi 26 kata);
 * - huruf kecil acak dari konsonan saja (tanpa a, e, i, o, u) mengisi sisa panjang;
 * - sebelum akhir: digit panjang kata, misalnya "8" untuk n = 8 atau "24" untuk n = 24;
 * - posisi terakhir: selalu "!".
 */
object PasswordGenerator {
    /** Pilihan panjang yang ditawarkan dialog. Panjang lain ditolak. */
    val LENGTH_OPTIONS: List<Int> = listOf(8, 12, 24)
    const val LAST_SYMBOL = '!'

    private const val UPPER = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
    private const val CONSONANTS = "bcdfghjklmnpqrstvwxyz"
    private val random = SecureRandom()

    fun generateBulk(length: Int): List<String> {
        require(length in LENGTH_OPTIONS) { "Invalid password length: $length" }
        return UPPER.map { first -> oneWord(length, first) }
    }

    /**
     * Kembalikan panjang opsi ([LENGTH_OPTIONS]) jika [word] cocok persis dengan pola generator,
     * atau null jika bukan kata sandi hasil aturan generator.
     */
    fun matchedLengthOption(word: String): Int? {
        val trimmed = word.trim()
        val length = LENGTH_OPTIONS.firstOrNull { it == trimmed.length } ?: return null
        val lengthDigits = length.toString()
        val suffix = "$lengthDigits$LAST_SYMBOL"
        if (trimmed[0] !in 'A'..'Z' || !trimmed.endsWith(suffix)) return null
        val middle = trimmed.substring(1, trimmed.length - suffix.length)
        val expectedMiddleLength = length - 2 - lengthDigits.length
        if (middle.length != expectedMiddleLength) return null
        return if (middle.all { it in CONSONANTS }) length else null
    }

    private fun oneWord(length: Int, first: Char): String = buildString {
        val lengthDigits = length.toString()
        val consonantCount = length - 2 - lengthDigits.length
        append(first)
        repeat(consonantCount) { append(CONSONANTS[random.nextInt(CONSONANTS.length)]) }
        append(lengthDigits)
        append(LAST_SYMBOL)
    }
}
