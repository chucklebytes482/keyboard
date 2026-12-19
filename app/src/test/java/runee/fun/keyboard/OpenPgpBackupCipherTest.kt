package runee.`fun`.keyboard

import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import org.bouncycastle.bcpg.ArmoredOutputStream
import org.bouncycastle.bcpg.CompressionAlgorithmTags
import org.bouncycastle.bcpg.HashAlgorithmTags
import org.bouncycastle.bcpg.SymmetricKeyAlgorithmTags
import org.bouncycastle.openpgp.PGPCompressedDataGenerator
import org.bouncycastle.openpgp.PGPEncryptedDataGenerator
import org.bouncycastle.openpgp.PGPLiteralData
import org.bouncycastle.openpgp.PGPLiteralDataGenerator
import org.bouncycastle.openpgp.operator.bc.BcPBEKeyEncryptionMethodGenerator
import org.bouncycastle.openpgp.operator.bc.BcPGPDataEncryptorBuilder
import org.bouncycastle.openpgp.operator.bc.BcPGPDigestCalculatorProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import runee.`fun`.keyboard.data.backup.BackupAuthException
import runee.`fun`.keyboard.data.backup.BackupFormatException
import runee.`fun`.keyboard.data.backup.BackupPasswordRules
import runee.`fun`.keyboard.data.backup.OpenPgpBackupCipher

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OpenPgpBackupCipherTest {

    @Test
    fun roundTripUtf8AndNonDeterministicCiphertext() {
        val json = """{"format":"keyboard-device-backup","text":"Halo dunia 🔒 — kamus 2026"}"""
        val password = "sandi-openpgp-kuat".toByteArray(Charsets.UTF_8)

        val first = OpenPgpBackupCipher.encode(json, password)
        val second = OpenPgpBackupCipher.encode(json, password)

        assertFalse(first.contentEquals(second))
        assertEquals(json, OpenPgpBackupCipher.decode(first, password))
        assertEquals(json, OpenPgpBackupCipher.decode(second, password))
    }

    @Test
    fun wrongPasswordAndTamperedCiphertextAreRejected() {
        val json = """{"format":"keyboard-device-backup","updatedAtMillis":1,"folders":[],"entries":[]}"""
        val password = "sandi-benar".toByteArray(Charsets.UTF_8)
        val encrypted = OpenPgpBackupCipher.encode(json, password)

        assertThrows(BackupAuthException::class.java) {
            OpenPgpBackupCipher.decode(encrypted, "sandi-salah".toByteArray(Charsets.UTF_8))
        }

        // Ubah byte akhir (MDC / ciphertext): integritas OpenPGP wajib menolak.
        val tamperedTail = encrypted.copyOf().apply { this[lastIndex] = (this[lastIndex].toInt() xor 0xFF).toByte() }
        assertThrows(BackupAuthException::class.java) {
            OpenPgpBackupCipher.decode(tamperedTail, password)
        }

        // Ubah byte tengah ciphertext: integritas OpenPGP wajib menolak.
        val mid = encrypted.size / 2
        val tamperedMid = encrypted.copyOf().apply { this[mid] = (this[mid].toInt() xor 0x01).toByte() }
        assertThrows(BackupAuthException::class.java) {
            OpenPgpBackupCipher.decode(tamperedMid, password)
        }
    }

    @Test
    fun nonPgpAndRandomBinaryBytesThrowFormatException() {
        val password = "sandi-uji".toByteArray(Charsets.UTF_8)
        assertThrows(BackupFormatException::class.java) {
            OpenPgpBackupCipher.decode(ByteArray(0), password)
        }
        assertThrows(BackupFormatException::class.java) {
            OpenPgpBackupCipher.decode("bukan-berkas-pgp".toByteArray(Charsets.UTF_8), password)
        }
        assertThrows(BackupFormatException::class.java) {
            OpenPgpBackupCipher.decode(ByteArray(64) { 0x42 }, password)
        }
    }

    @Test
    fun decodesArmoredAndCompressedStandardOpenPgpFiles() {
        val json = """{"format":"keyboard-device-backup","note":"kompatibel-gnupg"}"""
        val password = "sandi-gnupg".toByteArray(Charsets.UTF_8)
        val plain = json.toByteArray(Charsets.UTF_8)

        // Simulasikan berkas OpenPGP standar terkompresi ZLIB + ASCII Armor (seperti output GnuPG/Kleopatra).
        val compressedBuf = ByteArrayOutputStream()
        val compGen = PGPCompressedDataGenerator(CompressionAlgorithmTags.ZLIB)
        compGen.open(compressedBuf).use { compOut ->
            val litGen = PGPLiteralDataGenerator()
            litGen.open(compOut, PGPLiteralData.UTF8, "backup.json", plain.size.toLong(), PGPLiteralData.NOW)
                .use { it.write(plain) }
            litGen.close()
        }
        compGen.close()
        val compressedBytes = compressedBuf.toByteArray()

        val encBuf = ByteArrayOutputStream()
        ArmoredOutputStream(encBuf).use { armored ->
            val encGen = PGPEncryptedDataGenerator(
                BcPGPDataEncryptorBuilder(SymmetricKeyAlgorithmTags.AES_256)
                    .setWithIntegrityPacket(true)
                    .setSecureRandom(SecureRandom())
            )
            encGen.addMethod(
                BcPBEKeyEncryptionMethodGenerator(
                    "sandi-gnupg".toCharArray(),
                    BcPGPDigestCalculatorProvider().get(HashAlgorithmTags.SHA256),
                    0x60
                ).setSecureRandom(SecureRandom())
            )
            encGen.open(armored, compressedBytes.size.toLong()).use { it.write(compressedBytes) }
            encGen.close()
        }

        val armoredBytes = encBuf.toByteArray()
        assertTrue(armoredBytes.decodeToString().contains("BEGIN PGP MESSAGE"))
        assertEquals(json, OpenPgpBackupCipher.decode(armoredBytes, password))
    }

    @Test
    fun passwordRulesTrimAndEnforceByteBounds() {
        assertEquals("abc", BackupPasswordRules.trimPassword("  abc 	"))
        assertFalse(BackupPasswordRules.isValidPassword(""))
        assertFalse(BackupPasswordRules.isValidPassword("   "))
        assertTrue(BackupPasswordRules.isValidPassword("a".repeat(128)))
        assertFalse(BackupPasswordRules.isValidPassword("a".repeat(129)))
        assertTrue(BackupPasswordRules.isValidPassword("🔒".repeat(32)))
        assertFalse(BackupPasswordRules.isValidPassword("🔒".repeat(33)))
        assertNotEquals("abc", " abc ")
    }
}
