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
import runee.`fun`.keyboard.data.EnvBackup
import runee.`fun`.keyboard.data.PasskeyBackup
import runee.`fun`.keyboard.data.PortableBackupEntry
import runee.`fun`.keyboard.data.SettingsRepository
import runee.`fun`.keyboard.data.SnipTransfer
import runee.`fun`.keyboard.data.backup.OpenPgpBackupCipher
import runee.`fun`.keyboard.model.KeyboardLanguage
import runee.`fun`.keyboard.model.PersonalDictionaryEntry

private class InMemoryBackupStorage(
    var bytes: ByteArray? = null,
    val plainFiles: MutableMap<String, ByteArray> = linkedMapOf(),
    val namedFiles: MutableMap<String, ByteArray> = linkedMapOf()
) : DeviceBackupStorage {
    var replaceCalls = 0
    override fun read(folderUri: String): ByteArray? = bytes
    override fun replace(folderUri: String, bytes: ByteArray, expected: ByteArray?) {
        replaceCalls++
        this.bytes = bytes
    }
    override fun readNamed(folderUri: String, name: String): ByteArray? = namedFiles[name]
    override fun writeNamed(folderUri: String, name: String, bytes: ByteArray) {
        namedFiles[name] = bytes
    }
    override fun readPlain(folderUri: String, name: String): ByteArray? = plainFiles[name]
    override fun writePlain(folderUri: String, name: String, bytes: ByteArray) {
        plainFiles[name] = bytes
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
    fun tamperedPgpAuthFailureStopsSyncAndLeavesFileAlone() = runTest {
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
    fun corruptPayloadInsideValidPgpIsRewrittenFromLocalData() = runTest {
        val repo = newRepo()
        repo.saveDeviceBackupTreeUri("content://backup")
        repo.upsertDictionaryEntry("Tetap Aman", "tta", KeyboardLanguage.INDONESIAN.code, "local-2")
        val password = "sandi-valid"
        val corruptJsonPgp = OpenPgpBackupCipher.encode("""{"invalid":true}""", password.toByteArray(Charsets.UTF_8))
        val storage = InMemoryBackupStorage(corruptJsonPgp)
        val manager = DeviceDictionaryBackupManager(repo, storage, FakeCipher)

        val result = manager.unlockAndSync(password)
        assertTrue(result is DeviceSyncResult.Synced)
        assertEquals(1, storage.replaceCalls)
        assertEquals("Tetap Aman", repo.getCurrentDictionary().single().word)
        val rewritten = DeviceBackupPayload.decode(
            OpenPgpBackupCipher.decode(storage.bytes!!, password.toByteArray(Charsets.UTF_8))
        )
        assertEquals(listOf("Tetap Aman"), rewritten.entries.map { it.entry.word })
    }

    @Test
    fun nonPgpMainBackupIsRewrittenFromLocalDataWithoutCopy() = runTest {
        val repo = newRepo()
        repo.saveDeviceBackupTreeUri("content://backup")
        repo.upsertDictionaryEntry("Data Lokal Utama", "dlu", KeyboardLanguage.INDONESIAN.code, "local-3")
        val password = "sandi-lokal"
        val storage = InMemoryBackupStorage("bukan pgp".toByteArray(Charsets.UTF_8))
        val manager = DeviceDictionaryBackupManager(repo, storage, FakeCipher)

        assertTrue(manager.unlockAndSync(password) is DeviceSyncResult.Synced)
        assertEquals(1, storage.replaceCalls)
        assertEquals("Data Lokal Utama", repo.getCurrentDictionary().single().word)
        val rewritten = DeviceBackupPayload.decode(
            OpenPgpBackupCipher.decode(storage.bytes!!, password.toByteArray(Charsets.UTF_8))
        )
        assertEquals(listOf("Data Lokal Utama"), rewritten.entries.map { it.entry.word })
        assertTrue(storage.namedFiles.keys.none { it.contains("rusak") })
        assertTrue(storage.plainFiles.keys.none { it.contains("rusak") })
    }

    @Test
    fun corruptEnvPasskeyAndSnipAreRewrittenFromLocalData() = runTest {
        val repo = newRepo()
        repo.saveDeviceBackupTreeUri("content://backup")
        repo.upsertDictionaryEntry(
            "Salam pembuka harian", "sph", KeyboardLanguage.INDONESIAN.code,
            "snip-1", SettingsRepository.FOLDER_BALASAN_CEPAT
        )
        repo.upsertDictionaryEntry(
            "API_KEY=nilai-lokal", "apik", KeyboardLanguage.INDONESIAN.code,
            "env-1", SettingsRepository.FOLDER_ENV
        )
        val password = "sandi-lokal"
        val passwordBytes = password.toByteArray(Charsets.UTF_8)
        val storage = InMemoryBackupStorage(
            bytes = OpenPgpBackupCipher.encode(
                DeviceBackupPayload(10L, emptyList(), emptyList()).encode(), passwordBytes
            ),
            plainFiles = linkedMapOf(
                SnipTransfer.FILE_NAME to """{"format":"asing","entries":[]}""".toByteArray(Charsets.UTF_8)
            ),
            namedFiles = linkedMapOf(
                EnvBackup.FILE_NAME to OpenPgpBackupCipher.encode(
                    """{"format":"asing","entries":[]}""", passwordBytes
                ),
                PasskeyBackup.FILE_NAME to "bukan pgp".toByteArray(Charsets.UTF_8)
            )
        )
        val manager = DeviceDictionaryBackupManager(repo, storage, FakeCipher)

        assertTrue(manager.unlockAndSync(password) is DeviceSyncResult.Synced)
        val env = EnvBackup.decode(
            OpenPgpBackupCipher.decode(storage.namedFiles[EnvBackup.FILE_NAME]!!, passwordBytes)
        )
        assertEquals(listOf("env-1"), env.entries.map { it.entry.id })
        val passkeys = PasskeyBackup.decodeWithAllowlist(
            OpenPgpBackupCipher.decode(storage.namedFiles[PasskeyBackup.FILE_NAME]!!, passwordBytes)
        )
        assertTrue(passkeys.passkeys.isEmpty())
        val snip = SnipTransfer.parseFile(storage.plainFiles[SnipTransfer.FILE_NAME]!!.toString(Charsets.UTF_8))
        assertEquals(listOf("Salam pembuka harian"), snip.entries.map { it.word })
        assertEquals(2, repo.getCurrentDictionary().size)
    }

    @Test
    fun wrongPasswordInNamedBackupStopsSyncBeforeAnyRewrite() = runTest {
        val repo = newRepo()
        repo.saveDeviceBackupTreeUri("content://backup")
        repo.upsertDictionaryEntry("Data Lokal Utama", "dlu", KeyboardLanguage.INDONESIAN.code, "local-4")
        val password = "sandi-lokal"
        val envWrongPassword = OpenPgpBackupCipher.encode(
            """{"format":"keyboard-env-backup","entries":[]}""",
            "sandi-lain".toByteArray(Charsets.UTF_8)
        )
        val passkeyCorrupt = "bukan pgp".toByteArray(Charsets.UTF_8)
        val snipCorrupt = "{rusak".toByteArray(Charsets.UTF_8)
        val mainValid = OpenPgpBackupCipher.encode(
            DeviceBackupPayload(10L, emptyList(), emptyList()).encode(),
            password.toByteArray(Charsets.UTF_8)
        )
        val storage = InMemoryBackupStorage(
            bytes = mainValid,
            plainFiles = linkedMapOf(SnipTransfer.FILE_NAME to snipCorrupt),
            namedFiles = linkedMapOf(
                EnvBackup.FILE_NAME to envWrongPassword,
                PasskeyBackup.FILE_NAME to passkeyCorrupt
            )
        )
        val manager = DeviceDictionaryBackupManager(repo, storage, FakeCipher)

        assertTrue(manager.unlockAndSync(password) is DeviceSyncResult.Error)
        assertEquals(0, storage.replaceCalls)
        assertArrayEquals(mainValid, storage.bytes)
        assertArrayEquals(envWrongPassword, storage.namedFiles[EnvBackup.FILE_NAME])
        assertArrayEquals(passkeyCorrupt, storage.namedFiles[PasskeyBackup.FILE_NAME])
        assertArrayEquals(snipCorrupt, storage.plainFiles[SnipTransfer.FILE_NAME])
        assertEquals("Data Lokal Utama", repo.getCurrentDictionary().single().word)
    }

    @Test
    fun deletedAndEditedSnipEntriesNeverResurrectOrDuplicateAfterSync() = runTest {
        val repo = newRepo()
        repo.saveDeviceBackupTreeUri("content://backup")
        val password = "sandi-snip-aman"
        repo.upsertDictionaryEntry("Salam pembuka harian", "sph", KeyboardLanguage.INDONESIAN.code, "snip-del", SettingsRepository.FOLDER_BALASAN_CEPAT)
        repo.upsertDictionaryEntry("Catatan kerja awal", "cka", KeyboardLanguage.INDONESIAN.code, "snip-edit", SettingsRepository.FOLDER_BALASAN_CEPAT)

        val storage = InMemoryBackupStorage()
        val manager = DeviceDictionaryBackupManager(repo, storage, FakeCipher)
        assertTrue(manager.unlockAndSync(password) is DeviceSyncResult.Synced)
        val firstSnipJson = storage.plainFiles[SnipTransfer.FILE_NAME]!!.toString(Charsets.UTF_8)
        assertTrue(firstSnipJson.contains("Salam pembuka harian"))
        assertTrue(firstSnipJson.contains("Catatan kerja awal"))

        // Hapus satu entri snip (pindah ke tmp) dan edit entri snip lain.
        repo.deleteEntriesAndFolders(setOf("snip-del"), emptySet())
        repo.upsertDictionaryEntry("Catatan kerja revisi", "cka", KeyboardLanguage.INDONESIAN.code, "snip-edit", SettingsRepository.FOLDER_BALASAN_CEPAT)

        // Sync ulang: entri terhapus tidak boleh kembali ke snip, entri hasil edit tidak boleh duplikat.
        assertTrue(manager.syncNow() is DeviceSyncResult.Synced)
        val entriesAfter = repo.getCurrentDictionary()
        assertEquals(2, entriesAfter.size)
        val deletedEntry = entriesAfter.single { it.id == "snip-del" }
        assertEquals(SettingsRepository.FOLDER_SAMPAH, deletedEntry.folder)
        assertEquals(SettingsRepository.FOLDER_BALASAN_CEPAT, deletedEntry.trashedFrom)
        val editedEntry = entriesAfter.single { it.id == "snip-edit" }
        assertEquals("Catatan kerja revisi", editedEntry.word)
        assertEquals(SettingsRepository.FOLDER_BALASAN_CEPAT, editedEntry.folder)

        val updatedSnipJson = storage.plainFiles[SnipTransfer.FILE_NAME]!!.toString(Charsets.UTF_8)
        assertTrue(!updatedSnipJson.contains("Salam pembuka harian"))
        assertTrue(!updatedSnipJson.contains("Catatan kerja awal"))
        assertTrue(updatedSnipJson.contains("Catatan kerja revisi"))
    }
}
