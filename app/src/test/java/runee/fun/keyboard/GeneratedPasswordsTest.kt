package runee.`fun`.keyboard

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import runee.`fun`.keyboard.data.DeviceBackupPayload
import runee.`fun`.keyboard.data.PasswordGenerator
import runee.`fun`.keyboard.data.PortableBackupEntry
import runee.`fun`.keyboard.data.SettingsRepository
import runee.`fun`.keyboard.model.KeyboardLanguage
import runee.`fun`.keyboard.model.PersonalDictionaryEntry

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GeneratedPasswordsTest {
    @get:Rule val temporaryFolder = TemporaryFolder()

    private val target8 = SettingsRepository.generatorSubfolderPath(8)
    private val target12 = SettingsRepository.generatorSubfolderPath(12)
    private val target24 = SettingsRepository.generatorSubfolderPath(24)

    private fun TestScope.newRepository(): SettingsRepository {
        val dir = temporaryFolder.newFolder()
        val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            dir.resolve("dictionary.preferences_pb")
        }
        return SettingsRepository(dataStore)
    }

    @Test
    fun savesAll26WordsToLengthSubfolderWithAutoShortcut() = runTest {
        val repo = newRepository()
        val words = PasswordGenerator.generateBulk(12)

        val (saved, skipped) = repo.upsertGeneratedPasswords(words, target12, "id-ID")
        assertEquals(26, saved)
        assertEquals(0, skipped)

        val entries = repo.dictionaryFlow.first().filter { SettingsRepository.secretValueOf(it) in words }
        assertEquals(26, entries.size)
        assertTrue(entries.all { it.folder == SettingsRepository.FOLDER_KATA_SANDI && it.subfolder == "12" })
        // Pintasan pwd + huruf awal kata, misalnya pwda, pwdb, ... pwdz
        assertEquals(
            ('a'..'z').map { "pwd$it" }.toSet(),
            entries.map { it.shortcut }.toSet()
        )
    }

    @Test
    fun secondBatchSkipsPasswordsThatAlreadyExist() = runTest {
        val repo = newRepository()
        val words = PasswordGenerator.generateBulk(12)
        repo.upsertGeneratedPasswords(words, target12, "id-ID")

        val (saved, skipped) = repo.upsertGeneratedPasswords(words, target12, "id-ID")
        assertEquals(0, saved)
        assertEquals(26, skipped)
        assertEquals(26, repo.dictionaryFlow.first().count { SettingsRepository.secretValueOf(it) in words })
    }

    @Test
    fun wordWithFirstLetterAlreadyInSubfolderIsSkipped() = runTest {
        val repo = newRepository()
        repo.upsertGeneratedPasswords(PasswordGenerator.generateBulk(12), target12, "id-ID")

        val (saved, skipped) = repo.upsertGeneratedPasswords(PasswordGenerator.generateBulk(12), target12, "id-ID")
        assertEquals(0, saved)
        assertEquals(26, skipped)
        assertEquals(26, repo.dictionaryFlow.first().count { it.subfolder == "12" })
    }

    @Test
    fun firstLetterCheckIgnoresCaseAndKeepsOtherLetters() = runTest {
        val repo = newRepository()
        repo.upsertGeneratedPasswords(listOf("kSecretPw!1"), target12, "id-ID")

        val (saved, skipped) = repo.upsertGeneratedPasswords(listOf("KAnotherOne!", "LAnotherTwo!"), target12, "id-ID")
        assertEquals(1, saved)
        assertEquals(1, skipped)
        val entries = repo.dictionaryFlow.first()
        assertTrue(entries.any { SettingsRepository.secretValueOf(it) == "LAnotherTwo!" && it.subfolder == "12" })
        assertFalse(entries.any { SettingsRepository.secretValueOf(it) == "KAnotherOne!" })
    }

    @Test
    fun sameFirstLetterInOtherLengthSubfolderDoesNotBlock() = runTest {
        val repo = newRepository()
        repo.upsertGeneratedPasswords(PasswordGenerator.generateBulk(12), target12, "id-ID")

        val (saved, skipped) = repo.upsertGeneratedPasswords(PasswordGenerator.generateBulk(24), target24, "id-ID")
        assertEquals(26, saved)
        assertEquals(0, skipped)
    }

    @Test
    fun folderThatIsNotPermanentGeneratorSubfolderIsRejected() = runTest {
        val repo = newRepository()
        val words = PasswordGenerator.generateBulk(24)
        val rejected = listOf(
            SettingsRepository.FOLDER_KATA_SANDI,
            SettingsRepository.subfolderPath(SettingsRepository.FOLDER_KATA_SANDI, "Bank"),
            SettingsRepository.FOLDER_BALASAN_CEPAT,
            SettingsRepository.FOLDER_A2F,
            SettingsRepository.FOLDER_PHRS,
            SettingsRepository.FOLDER_SAMPAH,
            "pwd/",
            SettingsRepository.subfolderPath(SettingsRepository.FOLDER_BALASAN_CEPAT, "8"),
            "Kustom"
        )
        for (folder in rejected) {
            try {
                repo.upsertGeneratedPasswords(words, folder, "id-ID")
                fail("folder '$folder' must reject generated passwords")
            } catch (expected: IllegalArgumentException) {
                // expected
            }
        }
        assertEquals(0, repo.dictionaryFlow.first().count { SettingsRepository.secretValueOf(it) in words })
    }

    @Test
    fun acceptsOnlyPermanentLengthSubfolders() {
        assertFalse(SettingsRepository.acceptsGeneratedPasswords(target8))
        assertTrue(SettingsRepository.acceptsGeneratedPasswords(target12))
        assertTrue(SettingsRepository.acceptsGeneratedPasswords(target24))
        assertFalse(SettingsRepository.acceptsGeneratedPasswords("pwd/Bank"))
        assertFalse(SettingsRepository.acceptsGeneratedPasswords(SettingsRepository.FOLDER_KATA_SANDI))
        assertFalse(SettingsRepository.acceptsGeneratedPasswords(SettingsRepository.FOLDER_BALASAN_CEPAT))
        assertFalse(SettingsRepository.acceptsGeneratedPasswords("snip/8"))
    }

    @Test
    fun permanentSubfoldersAndContentsCannotBeDeletedRenamedOrMoved_whileLegacyPwd8CanBeDeleted() = runTest {
        val repo = newRepository()
        repo.upsertGeneratedPasswords(PasswordGenerator.generateBulk(12), target12, "id-ID")
        // Masih bisa tambah sandi manual lewat tombol + di dalam pwd/12
        repo.upsertDictionaryEntry("ManualPass!12", "", KeyboardLanguage.INDONESIAN.code, folder = target12)

        val entriesIn12 = repo.dictionaryFlow.first().filter { SettingsRepository.entryFolderPath(it) == target12 }
        assertEquals(27, entriesIn12.size)

        // Tidak bisa hapus entri ataupun folder permanen pwd/12
        repo.deleteEntriesAndFolders(entriesIn12.map { it.id }.toSet(), setOf(target12))
        assertTrue(target12 in repo.foldersFlow.first())
        assertEquals(27, repo.dictionaryFlow.first().count { SettingsRepository.entryFolderPath(it) == target12 })
        assertTrue(repo.dictionaryFlow.first().none { it.folder == SettingsRepository.FOLDER_SAMPAH })

        // Tidak bisa ganti nama pwd/12 atau memindahkan entri keluar dari pwd/12
        repo.renameFolder(target12, "pwd/Lain")
        assertTrue(target12 in repo.foldersFlow.first())
        assertEquals(0, repo.moveEntriesToSubfolder(entriesIn12.map { it.id }.toSet(), SettingsRepository.FOLDER_KATA_SANDI))
        // Tambah subfolder manual di pwd kini ditolak.
        repo.createSubfolder(SettingsRepository.FOLDER_KATA_SANDI, "Lain")
        assertFalse("pwd/Lain" in repo.foldersFlow.first())
        assertEquals(0, repo.moveEntriesToSubfolder(entriesIn12.map { it.id }.toSet(), "pwd/Lain"))

        // Folder lama pwd/8 yang sudah ada di data tetap bisa dihapus.
        repo.upsertDictionaryEntry("ManualOld!8", "", KeyboardLanguage.INDONESIAN.code, folder = target8)
        assertTrue(target8 in repo.foldersFlow.first())
        repo.deleteEntriesAndFolders(emptySet(), setOf(target8))
        assertFalse(target8 in repo.foldersFlow.first())
    }

    @Test
    fun completedGeneratorLengthsTracksCompletenessAcrossBothSubfolders() = runTest {
        val repo = newRepository()
        val batch12 = PasswordGenerator.generateBulk(12)
        repo.upsertGeneratedPasswords(batch12.dropLast(1), target12, "id-ID")
        assertTrue(SettingsRepository.completedGeneratorLengths(repo.dictionaryFlow.first()).isEmpty())

        repo.upsertGeneratedPasswords(listOf(batch12.last()), target12, "id-ID")
        assertEquals(setOf(12), SettingsRepository.completedGeneratorLengths(repo.dictionaryFlow.first()))
        assertFalse(SettingsRepository.allGeneratorLengthsCompleted(repo.dictionaryFlow.first()))

        repo.upsertGeneratedPasswords(PasswordGenerator.generateBulk(24), target24, "id-ID")
        assertTrue(SettingsRepository.allGeneratorLengthsCompleted(repo.dictionaryFlow.first()))
    }

    @Test
    fun mergeDeviceBackupRoutesGeneratorEntriesToLengthSubfolderAndCombinesEntries() = runTest {
        val repo = newRepository()
        val localA12 = PasswordGenerator.generateBulk(12).first()
        repo.upsertGeneratedPasswords(listOf(localA12), target12, "id-ID")
        val localEntry = repo.dictionaryFlow.first().single { SettingsRepository.secretValueOf(it) == localA12 }

        // File cadangan lain berisi entri pola generator 12 & 24 di pwd root/subfolder lain,
        // ditambah tombstone untuk entri permanen lokal (harus diabaikan).
        val remoteA12 = PasswordGenerator.generateBulk(12).first { it != localA12 }
        val remoteB24 = PasswordGenerator.generateBulk(24)[1]
        val remotePayload = DeviceBackupPayload(
            updatedAtMillis = 9_999L,
            folders = listOf(SettingsRepository.FOLDER_KATA_SANDI, "pwd/Lama"),
            entries = listOf(
                PortableBackupEntry(
                    PersonalDictionaryEntry(
                        id = "rem_a12",
                        word = remoteA12,
                        shortcut = "pwda",
                        folder = SettingsRepository.FOLDER_KATA_SANDI,
                        subfolder = "",
                        updatedAtMillis = 5_000L
                    )
                ),
                PortableBackupEntry(
                    PersonalDictionaryEntry(
                        id = "rem_b24",
                        word = remoteB24,
                        shortcut = "pwdb",
                        folder = SettingsRepository.FOLDER_KATA_SANDI,
                        subfolder = "Lama",
                        updatedAtMillis = 5_000L
                    )
                ),
                PortableBackupEntry(
                    localEntry.copy(deleted = true, updatedAtMillis = 9_000L)
                )
            )
        )

        val snap = repo.mergeDeviceBackup(remotePayload)
        val pwd12Entries = snap.entries.filter { SettingsRepository.entryFolderPath(it) == target12 && !it.deleted }
        val pwd24Entries = snap.entries.filter { SettingsRepository.entryFolderPath(it) == target24 && !it.deleted }

        // Keduanya digabung di pwd/12 dan entri 24 karakter otomatis masuk ke pwd/24
        assertEquals(setOf(localA12, remoteA12), pwd12Entries.map { SettingsRepository.secretValueOf(it) }.toSet())
        assertEquals(listOf(remoteB24), pwd24Entries.map { SettingsRepository.secretValueOf(it) })
        assertTrue(target12 in snap.folders)
        assertTrue(target24 in snap.folders)
    }

    @Test
    fun oneClickGenerateAllLengthsCreates12_24InExactOrder() = runTest {
        val repo = newRepository()
        repo.createSubfolder(SettingsRepository.FOLDER_KATA_SANDI, "kerja")

        val (saved, skipped) = repo.generateAllLengthPasswordBatches()
        assertEquals(52, saved)
        assertEquals(0, skipped)

        val pwdSubfolders = repo.foldersFlow.first().filter { SettingsRepository.parentFolderOf(it) == SettingsRepository.FOLDER_KATA_SANDI }
        assertEquals(listOf(target12, target24), pwdSubfolders)
        assertTrue(SettingsRepository.allGeneratorLengthsCompleted(repo.dictionaryFlow.first()))

        // normalizeOrderedFolders tetap mengurutkan 12, 24 meski masukan acak
        val reordered = SettingsRepository.normalizeOrderedFolders(
            listOf(target24, "pwd/kerja", target12),
            emptyList()
        ).filter { SettingsRepository.parentFolderOf(it) == SettingsRepository.FOLDER_KATA_SANDI }
        assertEquals(listOf(target12, target24, "pwd/kerja"), reordered)
    }

    @Test
    fun recordSuggestionUsagePersistsTimestampsAcrossReads() = runTest {
        val repo = newRepository()
        repo.recordSuggestionUsage("entry:pwd_1", 1_500L)
        repo.recordSuggestionUsage("domain:mfagoogle", 2_500L)
        // Timestamp yang lebih kecil tidak menurunkan nilai terakhir
        repo.recordSuggestionUsage("entry:pwd_1", 900L)

        val map = repo.suggestionLastUsedFlow.first()
        assertEquals(1_500L, map["entry:pwd_1"])
        assertEquals(2_500L, map["domain:mfagoogle"])
    }
}
