package runee.`fun`.keyboard

import runee.`fun`.keyboard.data.BackupCodec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VxencFileSafetyTest {
    private val password = "sandi-uji-8".toByteArray()
    private val plain = "rahasia: nilai uji 123".toByteArray()

    @Test fun wrongPasswordAndTamperingFail() {
        val file = BackupCodec.encodeBytes(plain, password)
        assertThrows(BackupCodec.AuthenticationException::class.java) {
            BackupCodec.decodeBytes(file, "salah-total".toByteArray())
        }
        // Salt (14), id berkas (46), tag header (71, 101), data (128), dan byte terakhir: satu bit saja harus gagal.
        for (index in listOf(14, 46, 71, 101, 128, file.lastIndex)) {
            val modified = file.copyOf().apply { this[index] = (this[index].toInt() xor 1).toByte() }
            assertThrows("indeks $index", BackupCodec.AuthenticationException::class.java) {
                BackupCodec.decodeBytes(modified, password)
            }
        }
    }

    @Test fun truncatedOrForeignFilesAreRejected() {
        val file = BackupCodec.encodeBytes(plain, password)
        assertThrows(IllegalArgumentException::class.java) { BackupCodec.decodeBytes(file.copyOf(file.size - 1), password) }
        assertThrows(IllegalArgumentException::class.java) { BackupCodec.decodeBytes(plain, password) }
        assertThrows(IllegalArgumentException::class.java) { BackupCodec.decodeBytes(ByteArray(127), password) }
    }

    @Test fun encryptedFileDoesNotContainPlaintext() {
        val file = BackupCodec.encodeBytes(plain, password)
        val text = String(file, Charsets.ISO_8859_1)
        assertFalse(text.contains("rahasia"))
        assertFalse(file.copyOfRange(128, file.size).contentEquals(plain))
    }

    @Test fun newPasswordNeedsEightCharactersAfterTrimming() {
        assertFalse(BackupCodec.isValidNewPassword("1234567"))
        assertFalse(BackupCodec.isValidNewPassword(" 1234567 \t"))
        assertFalse(BackupCodec.isValidNewPassword(""))
        assertTrue(BackupCodec.isValidNewPassword("12345678"))
        assertTrue(BackupCodec.isValidNewPassword("\t12345678  "))
        assertTrue(BackupCodec.isValidNewPassword("🔒🔒🔒🔒🔒🔒🔒🔒"))
    }

    @Test fun newPasswordLimitIsOneHundredTwentyEightBytes() {
        assertTrue(BackupCodec.isValidNewPassword("a".repeat(128)))
        assertFalse(BackupCodec.isValidNewPassword("a".repeat(129)))
        assertTrue(BackupCodec.isValidNewPassword("🔒".repeat(32)))
        assertFalse(BackupCodec.isValidNewPassword("🔒".repeat(33)))
    }

    @Test fun changePasswordIsOldPasswordThenNewPassword() {
        val file = BackupCodec.encodeBytes(plain, password)
        val newPassword = "sandi-baru-9".toByteArray()
        val decrypted = BackupCodec.decodeBytes(file, password)
        val reencrypted = BackupCodec.encodeBytes(decrypted, newPassword)
        decrypted.fill(0)
        assertThrows(BackupCodec.AuthenticationException::class.java) {
            BackupCodec.decodeBytes(reencrypted, password)
        }
        assertArrayEquals(plain, BackupCodec.decodeBytes(reencrypted, newPassword))
    }
}
