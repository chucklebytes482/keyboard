package runee.`fun`.keyboard.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import runee.`fun`.keyboard.model.PersonalDictionaryEntry

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EnvBackupTest {

    private fun entry(
        id: String,
        folder: String,
        shortcut: String = id,
        word: String = "val-$id",
        deleted: Boolean = false,
        trashedFrom: String = "",
        updatedAt: Long = 100L,
        seed: String? = null
    ) = PortableBackupEntry(
        entry = PersonalDictionaryEntry(
            id = id,
            shortcut = shortcut,
            word = word,
            folder = folder,
            deleted = deleted,
            trashedFrom = trashedFrom,
            updatedAtMillis = updatedAt
        ),
        seed = seed
    )

    @Test
    fun encodeDecode_roundTripsEnvOnly() {
        val envEntry = entry(id = "e1", folder = "env", shortcut = "GITHUB_PAT", word = "ghp_1", seed = "ghp_secret_value")
        val payload = DeviceBackupPayload(
            updatedAtMillis = 42L,
            folders = listOf("env", "snip", "snip/tautan", "pwd/12", "a2f"),
            entries = listOf(envEntry)
        )
        val decoded = EnvBackup.decode(EnvBackup.encode(payload))
        assertEquals(42L, decoded.updatedAtMillis)
        assertEquals(listOf("env"), decoded.folders)
        assertEquals(1, decoded.entries.size)
        assertEquals("e1", decoded.entries[0].entry.id)
        assertEquals("ghp_secret_value", decoded.entries[0].seed)
    }

    @Test
    fun partitionPredicates_areMutuallyExclusive() {
        val envActive = entry(id = "e1", folder = "env")
        val envTrashed = entry(id = "e2", folder = SettingsRepository.FOLDER_SAMPAH, trashedFrom = "env", deleted = false)
        val snipActive = entry(id = "s1", folder = "snip")
        val snipDeleted = entry(id = "s2", folder = "snip", deleted = true)
        val general = entry(id = "a1", folder = "a2f")

        assertTrue(EnvBackup.isEnvEntry(envActive))
        assertFalse(EnvBackup.isActiveSnipEntry(envActive))

        assertTrue(EnvBackup.isEnvEntry(envTrashed))
        assertFalse(EnvBackup.isActiveSnipEntry(envTrashed))

        assertFalse(EnvBackup.isEnvEntry(snipActive))
        assertTrue(EnvBackup.isActiveSnipEntry(snipActive))

        assertFalse(EnvBackup.isEnvEntry(snipDeleted))
        assertFalse(EnvBackup.isActiveSnipEntry(snipDeleted))

        assertFalse(EnvBackup.isEnvEntry(general))
        assertFalse(EnvBackup.isActiveSnipEntry(general))
    }

    @Test
    fun combineForMerge_keepsLatestByUpdatedAtWithoutDuplicates() {
        val oldEnv = entry(id = "e1", folder = "env", updatedAt = 10L, seed = "old")
        val newEnv = entry(id = "e1", folder = "env", updatedAt = 20L, seed = "new")
        val other = entry(id = "a1", folder = "a2f", updatedAt = 15L)

        val main = DeviceBackupPayload(15L, listOf("a2f"), listOf(oldEnv, other))
        val env = DeviceBackupPayload(20L, listOf("env"), listOf(newEnv))
        val merged = EnvBackup.combineForMerge(main, env)!!

        assertEquals(20L, merged.updatedAtMillis)
        assertEquals(listOf("a2f", "env"), merged.folders)
        assertEquals(2, merged.entries.size)
        assertEquals("new", merged.entries.first { it.entry.id == "e1" }.seed)
    }
}
