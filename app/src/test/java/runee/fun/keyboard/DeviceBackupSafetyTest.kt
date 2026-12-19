package runee.`fun`.keyboard

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import runee.`fun`.keyboard.data.DeviceBackupPayload
import runee.`fun`.keyboard.data.DeviceBackupStorage
import runee.`fun`.keyboard.data.DeviceDictionaryBackupManager
import runee.`fun`.keyboard.data.DeviceSyncResult
import runee.`fun`.keyboard.data.PortableBackupEntry
import runee.`fun`.keyboard.data.SettingsRepository
import runee.`fun`.keyboard.data.backup.OpenPgpBackupCipher
import runee.`fun`.keyboard.model.KeyboardLanguage
import runee.`fun`.keyboard.model.PersonalDictionaryEntry

private class InMemoryBackupStorage(var bytes: ByteArray? = null) : DeviceBackupStorage {
    var replaceCalls = 0
    override fun read(folderUri: String): ByteArray? = bytes
    override fun replace(folderUri: String, bytes: ByteArray, expected: ByteArray?) {
        replaceCalls++
        this.bytes = bytes
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DeviceBackupSafetyTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private fun TestScope.newRepo(): SettingsRepository {
        val dir = temporaryFolder.newFolder()
        val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            dir.resolve("settings.preferences_pb")
        }
        return SettingsRepository(dataStore)
    }

    @Test
    fun antiOverwriteEmptyLocalDoesNotOverwriteExistingBackup() = runTest {
        val repo = newRepo()
        repo.saveDeviceBackupTreeUri("content://backup")
        val password = "sandi-aman"
        val existingEmptyPgp = OpenPgpBackupCipher.encode(
            DeviceBackupPayload(10L, emptyList(), emptyList()).encode(),
            password.toByteArray(Charsets.UTF_8)
        )
        val storage = InMemoryBackupStorage(existingEmptyPgp)
        val manager = DeviceDictionaryBackupManager(repo, storage, FakeCipher)

        val result = manager.unlockAndSync(password)
        assertTrue(result is DeviceSyncResult.Synced)
        assertEquals(0, storage.replaceCalls)
        assertArrayEquals(existingEmptyPgp, storage.bytes)
    }

    @Test
    fun tamperedPgpIsIgnoredAndLocalDataWins() = runTest {
        val repo = newRepo()
        repo.saveDeviceBackupTreeUri("content://backup")
        repo.upsertDictionaryEntry("Data Lokal Utama", "dlu", KeyboardLanguage.INDONESIAN.code, "local-1")
        val password = "sandi-lokal"
        val validPgp = OpenPgpBackupCipher.encode(
            DeviceBackupPayload(500L, emptyList(), listOf(
                PortableBackupEntry(
                    PersonalDictionaryEntry(
                        id = "remote-1",
                        word = "Dari Luar",
                        shortcut = "drl",
                        folder = SettingsRepository.FOLDER_BALASAN_CEPAT,
                        updatedAtMillis = 500L
                    )
                )
            )).encode(),
            password.toByteArray(Charsets.UTF_8)
        )
        val tampered = validPgp.copyOf().apply { this[lastIndex] = (this[lastIndex].toInt() xor 0x5A).toByte() }
        val storage = InMemoryBackupStorage(tampered)
        val manager = DeviceDictionaryBackupManager(repo, storage, FakeCipher)

        val result = manager.unlockAndSync(password)
        assertTrue(result is DeviceSyncResult.Error)
        assertEquals(0, storage.replaceCalls)
        val localEntries = repo.getCurrentDictionary()
        assertEquals(1, localEntries.size)
        assertEquals("Data Lokal Utama", localEntries.single().word)
    }

    @Test
    fun corruptPayloadInsideValidPgpIsIgnoredAndLocalDataWins() = runTest {
        val repo = newRepo()
        repo.saveDeviceBackupTreeUri("content://backup")
        repo.upsertDictionaryEntry("Tetap Aman", "tta", KeyboardLanguage.INDONESIAN.code, "local-2")
        val password = "sandi-valid"
        val corruptJsonPgp = OpenPgpBackupCipher.encode("""{"invalid":true}""", password.toByteArray(Charsets.UTF_8))
        val storage = InMemoryBackupStorage(corruptJsonPgp)
        val manager = DeviceDictionaryBackupManager(repo, storage, FakeCipher)

        val result = manager.unlockAndSync(password)
        assertTrue(result is DeviceSyncResult.Error)
        assertEquals(0, storage.replaceCalls)
        assertEquals("Tetap Aman", repo.getCurrentDictionary().single().word)
    }
}
