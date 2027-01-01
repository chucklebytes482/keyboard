package runee.`fun`.keyboard

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import runee.`fun`.keyboard.data.PortableBackupEntry
import runee.`fun`.keyboard.data.SettingsRepository
import runee.`fun`.keyboard.model.KeyboardLanguage
import runee.`fun`.keyboard.model.PersonalDictionaryEntry

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SubfolderTest {
    private val pwd = SettingsRepository.FOLDER_KATA_SANDI
    private val snip = SettingsRepository.FOLDER_BALASAN_CEPAT

    private fun entry(
        id: String,
        folder: String,
        subfolder: String = "",
        deleted: Boolean = false
    ) = PersonalDictionaryEntry(
        id = id,
        word = "kata $id",
        shortcut = "s$id",
        folder = folder,
        subfolder = subfolder,
        updatedAtMillis = 1L,
        deleted = deleted
    )

    @Test
    fun subfolderNameIsTrimmedAndSlashesRemoved() {
        assertEquals("Bank Kartu", SettingsRepository.normalizeSubfolderName("  Bank / Kartu  "))
        assertEquals("Bank", SettingsRepository.normalizeSubfolderName("Bank\\"))
        assertEquals("", SettingsRepository.normalizeSubfolderName("   "))
        assertEquals("", SettingsRepository.normalizeSubfolderName(null))
        assertEquals("", SettingsRepository.normalizeSubfolderName("."))
        assertEquals("", SettingsRepository.normalizeSubfolderName(".."))
    }

    @Test
    fun subfolderOnlyAllowedUnderPwdAndSnip() {
        assertEquals("pwd/Bank", SettingsRepository.subfolderPath(pwd, "Bank"))
        assertEquals("snip/Chat", SettingsRepository.subfolderPath(snip, "Chat"))
        assertEquals("", SettingsRepository.subfolderPath("Gmail", "Bank"))
        assertEquals("", SettingsRepository.subfolderPath(pwd, "  "))
    }

    @Test
    fun splitAndParentOfSubfolderPath() {
        assertEquals(pwd to "Bank", SettingsRepository.splitSubfolderPath("pwd/Bank"))
        assertNull(SettingsRepository.splitSubfolderPath("pwd"))
        assertNull(SettingsRepository.splitSubfolderPath("Gmail/Bank"))
        assertNull(SettingsRepository.splitSubfolderPath("snip/ "))
        assertEquals(snip, SettingsRepository.parentFolderOf("snip/Chat"))
        assertEquals("", SettingsRepository.parentFolderOf(snip))
        assertEquals("", SettingsRepository.parentFolderOf("Gmail"))
    }

    @Test
    fun folderListItemKeepsSubfolderPath() {
        assertEquals("pwd/Bank", SettingsRepository.normalizeFolderListItem("pwd/Bank"))
        assertEquals("Gmail", SettingsRepository.normalizeFolderListItem("Gmail"))
        assertEquals(pwd, SettingsRepository.normalizeFolderListItem("PWD"))
    }

    @Test
    fun orderedFoldersIncludeSubfoldersOfEntries() {
        val folders = SettingsRepository.normalizeOrderedFolders(
            explicitFolders = listOf("pwd/Bank"),
            entries = listOf(entry("1", pwd, "Kartu"))
        )
        assertTrue("pwd/Bank" in folders)
        assertTrue("pwd/Kartu" in folders)
        assertTrue(pwd in folders)
    }

    @Test
    fun entryOutsideSubfolderParentLosesSubfolder() {
        val normalized = SettingsRepository.normalizeEntryFolder(entry("1", "Gmail", "Bank"))
        assertEquals("Gmail", normalized.folder)
        assertEquals("", normalized.subfolder)
        assertEquals("pwd/Bank", SettingsRepository.entryFolderPath(entry("2", pwd, "Bank")))
        assertEquals(pwd, SettingsRepository.entryFolderPath(entry("3", pwd)))
    }

    @Test
    fun onlyActiveEntriesInMainFolderMoveToSubfolder() {
        assertTrue(SettingsRepository.movableToSubfolder(entry("1", pwd), pwd, "Bank"))
        assertTrue(SettingsRepository.movableToSubfolder(entry("2", snip), snip, "Chat"))
        assertFalse(SettingsRepository.movableToSubfolder(entry("3", snip), pwd, "Bank"))
        assertFalse(SettingsRepository.movableToSubfolder(entry("4", SettingsRepository.FOLDER_SAMPAH), pwd, "Bank"))
        assertFalse(SettingsRepository.movableToSubfolder(entry("5", pwd, deleted = true), pwd, "Bank"))
        assertFalse(SettingsRepository.movableToSubfolder(entry("6", pwd, "bank"), pwd, "Bank"))
        assertFalse(SettingsRepository.movableToSubfolder(entry("7", "Gmail"), "Gmail", "Bank"))
    }

    @Test
    fun subfolderEntryCanMoveBackToMainFolder() {
        // Nama kosong = folder utama: hanya entri yang ada di subfolder yang boleh pindah ke sana.
        assertTrue(SettingsRepository.movableToSubfolder(entry("9", pwd, "Bank"), pwd, ""))
        assertFalse(SettingsRepository.movableToSubfolder(entry("8", pwd), pwd, ""))
        assertFalse(SettingsRepository.movableToSubfolder(entry("10", pwd, "Bank", deleted = true), pwd, ""))
    }

    @Test
    fun subfolderNameFromInputAcceptsNameOrSamePathOnly() {
        assertEquals("Kas", SettingsRepository.subfolderNameFromInput(pwd, "Kas"))
        assertEquals("Kas", SettingsRepository.subfolderNameFromInput(pwd, "pwd/Kas"))
        assertEquals("snip Kas", SettingsRepository.subfolderNameFromInput(pwd, "snip/Kas"))
        assertEquals("", SettingsRepository.subfolderNameFromInput(pwd, "  "))
    }

    @Test
    fun descendantCheckUsesWholeFolderPath() {
        assertTrue(SettingsRepository.isSameOrDescendantFolder("pwd", "pwd"))
        assertTrue(SettingsRepository.isSameOrDescendantFolder("pwd/Bank", "pwd"))
        assertTrue(SettingsRepository.isSameOrDescendantFolder("pwd/Bank", "pwd/Bank"))
        assertFalse(SettingsRepository.isSameOrDescendantFolder("pwd", "pwd/Bank"))
        assertFalse(SettingsRepository.isSameOrDescendantFolder("pwd/Kartu", "pwd/Bank"))
        // Folder kustom bernama "pwd Bank" tidak boleh dianggap subfolder pwd.
        assertFalse(SettingsRepository.isSameOrDescendantFolder("pwd Bank", "pwd"))
    }

    @Test
    fun subfolderSurvivesBackupJsonRoundTrip() {
        val original = entry("1", pwd, "Bank")
        val decoded = PortableBackupEntry.fromJson(PortableBackupEntry(original, null).toJson())
        assertEquals("Bank", decoded.entry.subfolder)
        assertEquals(pwd, decoded.entry.folder)
    }

    @Test
    fun subfolderIsNotWrittenForEntriesOutsideSubfolders() {
        val json = PortableBackupEntry(entry("1", "Gmail"), null).toJson()
        assertFalse(json.has("subfolder"))
    }

    @RunWith(RobolectricTestRunner::class)
    @Config(sdk = [36])
    class Persistence {
        @get:Rule val temporaryFolder = TemporaryFolder()
        private val pwd = SettingsRepository.FOLDER_KATA_SANDI
        private val snip = SettingsRepository.FOLDER_BALASAN_CEPAT

        private suspend fun TestScope.newRepository(initialDictionaryJson: String? = null): SettingsRepository {
            val dir = temporaryFolder.newFolder()
            val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope) {
                dir.resolve("dictionary.preferences_pb")
            }
            if (initialDictionaryJson != null) {
                dataStore.edit { it[stringPreferencesKey("dictionary_json")] = initialDictionaryJson }
            }
            return SettingsRepository(dataStore)
        }

        @Test
        fun editingOldSubfolderEntryKeepsItsSubfolder() = runTest {
            val repo = newRepository(
                """[{"id":"pwd-1","word":"Github","folder":"pwd","shortcut":"pwdg","subfolder":"Bank","updatedAtMillis":1}]"""
            )
            repo.upsertDictionaryEntry("Github", "pwdg", KeyboardLanguage.INDONESIAN.code, existingId = "pwd-1", folder = "pwd")
            val saved = repo.dictionaryFlow.first().single { it.id == "pwd-1" }
            assertEquals("pwd", saved.folder)
            assertEquals("Bank", saved.subfolder)
        }

        @Test
        fun createSubfolderInPwdIsBlockedWhileSnipAllowsSubfolders() = runTest {
            val repo = newRepository()
            repo.createSubfolder(pwd, "Bank")
            assertFalse("pwd/Bank" in repo.foldersFlow.first())
            repo.createSubfolder(snip, "Kerja")
            repo.upsertDictionaryEntry("Rekening BCA", "", KeyboardLanguage.INDONESIAN.code, folder = "snip/Kerja")
            val saved = repo.dictionaryFlow.first().single { it.word == "Rekening BCA" }
            assertEquals(snip, saved.folder)
            assertEquals("Kerja", saved.subfolder)
            assertTrue("snip/Kerja" in repo.foldersFlow.first())
        }

        @Test
        fun createSubfolderIgnoresDuplicateNameIgnoringCase() = runTest {
            val repo = newRepository()
            repo.createSubfolder(snip, "Chat")
            repo.createSubfolder(snip, "chat")
            assertEquals(1, repo.foldersFlow.first().count { it.equals("snip/Chat", ignoreCase = true) })
        }

        @Test
        fun moveEntriesToSubfolderOnlyMovesMatchingActiveEntries() = runTest {
            val repo = newRepository(
                """[
                    {"id":"a","word":"Satu teks","folder":"snip","shortcut":"sa","updatedAtMillis":1},
                    {"id":"b","word":"Dua teks","folder":"snip","shortcut":"sb","updatedAtMillis":1},
                    {"id":"c","word":"Tiga teks","folder":"tmp","shortcut":"sc","updatedAtMillis":1}
                ]"""
            )
            repo.createSubfolder(snip, "Kerja")
            val moved = repo.moveEntriesToSubfolder(setOf("a", "c"), "snip/Kerja")
            assertEquals(1, moved)
            val list = repo.dictionaryFlow.first()
            assertEquals("Kerja", list.single { it.id == "a" }.subfolder)
            assertEquals("", list.single { it.id == "b" }.subfolder)
            assertEquals("", list.single { it.id == "c" }.subfolder)
        }

        @Test
        fun renameSubfolderUpdatesEntriesAndFolders() = runTest {
            val repo = newRepository(
                """[{"id":"a","word":"Satu","folder":"pwd","shortcut":"sa","subfolder":"Bank","updatedAtMillis":1}]"""
            )
            repo.renameFolder("pwd/Bank", "pwd/Kas")
            val saved = repo.dictionaryFlow.first().single { it.id == "a" }
            assertEquals(pwd, saved.folder)
            assertEquals("Kas", saved.subfolder)
            val folders = repo.foldersFlow.first()
            assertTrue("pwd/Kas" in folders)
            assertFalse("pwd/Bank" in folders)

            repo.renameFolder("pwd/Kas", "Simpanan")
            assertEquals("Simpanan", repo.dictionaryFlow.first().single { it.id == "a" }.subfolder)
            assertTrue("pwd/Simpanan" in repo.foldersFlow.first())
        }

        @Test
        fun moveBackToMainFolderClearsSubfolder() = runTest {
            val repo = newRepository(
                """[{"id":"a","word":"Satu","folder":"pwd","shortcut":"sa","subfolder":"Bank","updatedAtMillis":1}]"""
            )
            assertEquals(1, repo.moveEntriesToSubfolder(setOf("a"), pwd))
            val saved = repo.dictionaryFlow.first().single { it.id == "a" }
            assertEquals(pwd, saved.folder)
            assertEquals("", saved.subfolder)
        }

        @Test
        fun deletingSubfolderEntryClearsSubfolderAndRemembersMainFolder() = runTest {
            val repo = newRepository(
                """[{"id":"a","word":"Satu","folder":"pwd","shortcut":"sa","subfolder":"Bank","updatedAtMillis":1}]"""
            )
            repo.deleteEntriesAndFolders(setOf("a"), emptySet())
            val trashed = repo.dictionaryFlow.first().single { it.id == "a" }
            assertEquals(SettingsRepository.FOLDER_SAMPAH, trashed.folder)
            assertEquals("", trashed.subfolder)
            assertEquals("pwd/Bank", trashed.trashedFrom)
        }

        @Test
        fun deletingSubfolderMovesItsEntriesToTrashAndRestoringRecreatesIt() = runTest {
            val repo = newRepository(
                """[{"id":"a","word":"Satu","folder":"pwd","shortcut":"sa","subfolder":"Bank","updatedAtMillis":1}]"""
            )
            assertTrue("pwd/Bank" in repo.foldersFlow.first())
            repo.deleteEntriesAndFolders(emptySet(), setOf("pwd/Bank"))
            val trashed = repo.dictionaryFlow.first().single { it.id == "a" }
            assertEquals(SettingsRepository.FOLDER_SAMPAH, trashed.folder)
            assertFalse("pwd/Bank" in repo.foldersFlow.first())

            repo.restoreFromTrash(setOf("a"))
            val restored = repo.dictionaryFlow.first().single { it.id == "a" }
            assertEquals(pwd, restored.folder)
            assertEquals("Bank", restored.subfolder)
            assertEquals("", restored.trashedFrom)
            assertTrue("pwd/Bank" in repo.foldersFlow.first())
        }
    }
}
