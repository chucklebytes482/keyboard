package runee.`fun`.keyboard.data.backup

/**
 * Kontrak enkripsi/dekripsi kontainer cadangan otomatis (OpenPGP).
 * Memisahkan detail format kriptografi dari logika sinkronisasi kamus.
 */
interface BackupCipher {
    fun encode(json: String, password: ByteArray): ByteArray
    fun decode(file: ByteArray, password: ByteArray): String
}

/** Kata sandi salah, ciphertext diubah di luar aplikasi, atau integritas MDC/AEAD gagal. */
class BackupAuthException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)

/** Berkas bukan kontainer OpenPGP simetris yang sah atau tidak memiliki proteksi integritas. */
class BackupFormatException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)

/** Aturan validasi kata sandi cadangan perangkat (UTF-8, spasi tepi diabaikan, maks. 128 byte). */
object BackupPasswordRules {
    const val MAX_PASSWORD_BYTES = 128

    fun trimPassword(password: String): String = password.trim()

    fun isValidPassword(password: String): Boolean {
        val bytes = trimPassword(password).toByteArray(Charsets.UTF_8)
        return try {
            bytes.isNotEmpty() && bytes.size <= MAX_PASSWORD_BYTES
        } finally {
            bytes.fill(0)
        }
    }
}
