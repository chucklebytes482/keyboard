package runee.`fun`.keyboard

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import runee.`fun`.keyboard.data.PasswordGenerator
import runee.`fun`.keyboard.data.SettingsRepository

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GeneratedPasswordsTest {
    @get:Rule val temporaryFolder = TemporaryFolder()

    private fun TestScope.newRepository(): SettingsRepository {
        val dir = temporaryFolder.newFolder()
        val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            dir.resolve("dictionary.preferences_pb")
        }
        return SettingsRepository(dataStore)
    }

    @Test
    fun batchSavesTwentySixPasswordsIntoPwdWithAutoShortcuts() = runTest {
        val repo = newRepository()
        val words = PasswordGenerator.generateBulk(12)
        val (saved, skipped) = repo.upsertGeneratedPasswords(words, SettingsRepository.FOLDER_KATA_SANDI, "id-ID")
        assertEquals(26, saved)
        assertEquals(0, skipped)

        val entries = repo.dictionaryFlow.first().filter { it.word in words }
        assertEquals(26, entries.size)
        assertTrue(entries.all { it.folder == SettingsRepository.FOLDER_KATA_SANDI })
        // Pintasan pwd + huruf awal kata, misalnya pwda, pwdb, ... pwdz
        assertEquals(
            ('a'..'z').map { "pwd$it" }.toSet(),
            entries.map { it.shortcut }.toSet()
        )
    }

    @Test
    fun secondBatchSkipsPasswordsThatAlreadyExist() = runTest {
        val repo = newRepository()
        val words = PasswordGenerator.generateBulk(10)
        repo.upsertGeneratedPasswords(words, SettingsRepository.FOLDER_KATA_SANDI, "id-ID")

        val (saved, skipped) = repo.upsertGeneratedPasswords(words, SettingsRepository.FOLDER_KATA_SANDI, "id-ID")
        assertEquals(0, saved)
        assertEquals(26, skipped)
        assertEquals(26, repo.dictionaryFlow.first().count { it.word in words })
    }

    @Test
    fun folderThatDoesNotAcceptGeneratedPasswordsIsRejected() = runTest {
        val repo = newRepository()
        val words = PasswordGenerator.generateBulk(11)
        for (folder in listOf(SettingsRepository.FOLDER_A2F, SettingsRepository.FOLDER_ENV, SettingsRepository.FOLDER_PHRS, SettingsRepository.FOLDER_NOMOR)) {
            try {
                repo.upsertGeneratedPasswords(words, folder, "id-ID")
                fail("folder '$folder' must reject generated passwords")
            } catch (expected: IllegalArgumentException) {
                // expected
            }
        }
        assertEquals(0, repo.dictionaryFlow.first().count { it.word in words })
    }
}
