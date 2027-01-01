package runee.`fun`.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import runee.`fun`.keyboard.data.PortableBackupEntry
import runee.`fun`.keyboard.data.SettingsRepository
import runee.`fun`.keyboard.model.PersonalDictionaryEntry

@RunWith(RobolectricTestRunner::class)
class EncryptedFoldersTest {
    @Test
    fun `semua folder selain snip terenkripsi dan migrasi plaintext`() {
        for (folder in listOf("pwd", "env", "kerja")) {
            val legacy = PersonalDictionaryEntry(
                id = folder, word = "rahasia-$folder-123456", folder = folder, updatedAtMillis = 1L
            )
            assertTrue(SettingsRepository.isLegacyPlaintextEnv(legacy))
            val migrated = SettingsRepository.migrateLegacyEnvEntry(legacy)
            assertTrue(migrated.secretCipher.isNotBlank())
            assertFalse(migrated.word.contains("123456"))
            assertEquals(legacy.word, SettingsRepository.secretValueOf(migrated))
            val portable = PortableBackupEntry.fromLocal(migrated)
            assertEquals(legacy.word, portable.seed)
            assertFalse(portable.entry.word.contains("123456"))
            val decoded = PortableBackupEntry.fromJson(portable.toJson())
            assertEquals(legacy.word, decoded.seed)
        }
        val snip = PersonalDictionaryEntry(id = "s", word = "halo dunia", folder = "snip")
        assertFalse(SettingsRepository.isLegacyPlaintextEnv(snip))
        assertEquals(snip, SettingsRepository.migrateLegacyEnvEntry(snip))
    }

    @Test
    fun `backup lama plaintext dimigrasi`() {
        val legacy = PersonalDictionaryEntry(
            id = "p1", word = "PasswordLama123", folder = "pwd", updatedAtMillis = 1L
        )
        val decoded = PortableBackupEntry.fromJson(PortableBackupEntry(legacy, null).toJson())
        assertEquals("PasswordLama123", decoded.seed)
        assertFalse(decoded.entry.word.contains("Lama123"))
    }
}
