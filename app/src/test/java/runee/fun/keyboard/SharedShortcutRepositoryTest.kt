package runee.`fun`.keyboard

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import runee.`fun`.keyboard.data.SecretVault
import runee.`fun`.keyboard.data.SettingsRepository
import kotlinx.coroutines.flow.first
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SharedShortcutRepositoryTest {
    @get:Rule val temporaryFolder = TemporaryFolder()

    @Test
    fun blankA2fWebsiteCanBeFilledAndOldPwEntriesShareShortcut() = runTest {
        val dir = temporaryFolder.newFolder()
        val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            dir.resolve("dictionary.preferences_pb")
        }
        dataStore.edit {
            it[stringPreferencesKey("dictionary_json")] = """
                [
                    {"id":"mfa-1","word":"user@example.test","folder":"mfa","shortcut":"mfa","secretCipher":"opaque-test-value","updatedAtMillis":1},
                    {"id":"pwd-1","word":"Github","folder":"pwd","shortcut":"pwdg","updatedAtMillis":1},
                    {"id":"pwd-2","word":"Google","folder":"pwd","shortcut":"pwdg2","updatedAtMillis":2}
                ]
            """.trimIndent()
        }
        val repository = SettingsRepository(dataStore)
        repository.regenerateAutoShortcuts()
        // Sebelum diisi, pintasan otomatis kosong selama website kosong.
        assertEquals("", repository.dictionaryFlow.first().single { it.id == "mfa-1" }.shortcut)
        repository.upsertDictionaryEntry(
            "", "", "id-ID", "mfa-1", "mfa",
            email = "baru@example.test",
            website = "https://login.new.example/path",
            identity = "identitas baru"
        )
        val entries = repository.dictionaryFlow.first { list -> list.any { it.id == "pwd-2" && it.shortcut == "pwdg" } }
        val account = entries.single { it.id == "mfa-1" }
        assertEquals("baru@example.test\nnew.example", account.word)
        assertEquals("mfanewb", account.shortcut)
        assertEquals("identitas baru", account.identity)
        assertEquals("", account.note)
        assertEquals("opaque-test-value", account.secretCipher)
        assertTrue(account.updatedAtMillis > 1)
        assertEquals(listOf("pwdg", "pwdg"), entries.filter { it.folder == "pwd" }.map { it.shortcut })
    }

    @Test
    fun savedMfaArchivesReplacedWebsiteAndSeedWhileEmailUpdatesAndRpIdStaysIntact() = runTest {
        val dir = temporaryFolder.newFolder()
        val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            dir.resolve("dictionary.preferences_pb")
        }
        val initialSeedCipher = SecretVault.encrypt("JBSWY3DPEHPK3PXP")
        val nextSeedCipher = SecretVault.encrypt("GEZDGNBVGY3TQOJQ")
        dataStore.edit {
            it[stringPreferencesKey("dictionary_json")] = """
                [
                    {"id":"mfa-1","word":"user@example.test\nold.example","folder":"mfa","shortcut":"mfaoldu","secretCipher":"$initialSeedCipher","updatedAtMillis":1,"passkey_id":"pk-1"}
                ]
            """.trimIndent()
            it[stringPreferencesKey("passkeys_json")] = """
                [
                    {"credentialId":"pk-1","rpId":"login.old.example","userName":"user@example.test","userDisplayName":"user@example.test","userHandle":"h1","privateKeyCipher":"cipher-pk","signCount":2,"entryId":"mfa-1","fileName":"user-old.example.passkey.pgp","updatedAtMillis":1}
                ]
            """.trimIndent()
        }
        val repository = SettingsRepository(dataStore)
        // Ganti website dan seed -> nilai lama tersimpan aman di riwayat masing-masing, rpId passkey tetap utuh.
        repository.upsertDictionaryEntry(
            "", "", "id-ID", "mfa-1", "mfa",
            secretCipher = nextSeedCipher,
            email = "baru@example.test",
            website = "https://login.new.example/path",
            identity = "diperbarui"
        )
        val account = repository.dictionaryFlow.first().single { it.id == "mfa-1" }
        assertEquals("baru@example.test\nnew.example", account.word)
        assertEquals("mfanewb", account.shortcut)
        assertEquals("diperbarui", account.identity)
        assertEquals("", account.note)
        assertEquals(nextSeedCipher, account.secretCipher)
        assertEquals(listOf("old.example"), account.websiteHistory.map { it.website })
        assertEquals(listOf("JBSWY3DPEHPK3PXP"), account.totpHistory.map { SecretVault.decryptOrNull(it.secretCipher) })
        val passkey = repository.getPasskeys().single()
        assertEquals("baru@example.test", passkey.userName)
        assertEquals("baru@example.test", passkey.userDisplayName)
        assertEquals("login.old.example", passkey.rpId)
        assertEquals("baru-old.example.passkey.pgp", passkey.fileName)
        assertTrue(passkey.updatedAtMillis > 1)
    }

    @Test
    fun incompleteMfaEntryCanBeSavedAndCompletedAnytime() = runTest {
        val dir = temporaryFolder.newFolder()
        val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            dir.resolve("dictionary.preferences_pb")
        }
        val repository = SettingsRepository(dataStore)
        // Simpan entri mfa belum komplit (hanya email dan identitas, tanpa website dan tanpa seed).
        repository.upsertDictionaryEntry(
            word = "",
            shortcut = "",
            language = "id-ID",
            existingId = "mfa-inc",
            folder = "mfa",
            secretCipher = null,
            email = "budi@example.test",
            website = "",
            identity = "Akan dilengkapi nanti"
        )
        val first = repository.dictionaryFlow.first().single { it.id == "mfa-inc" }
        assertEquals("budi@example.test", first.word)
        assertEquals("", first.secretCipher)
        assertEquals("", first.shortcut)
        assertEquals("Akan dilengkapi nanti", first.identity)
        assertEquals("", first.note)
        // Lengkapi website dan seed kapan pun di kemudian hari.
        val encryptedSeed = SecretVault.encrypt("JBSWY3DPEHPK3PXP")
        repository.upsertDictionaryEntry(
            word = "",
            shortcut = "",
            language = "id-ID",
            existingId = "mfa-inc",
            folder = "mfa",
            secretCipher = encryptedSeed,
            email = "budi@example.test",
            website = "https://auth.github.com/login",
            identity = "Sudah lengkap"
        )
        val completed = repository.dictionaryFlow.first().single { it.id == "mfa-inc" }
        assertEquals("budi@example.test\ngithub.com", completed.word)
        assertEquals(encryptedSeed, completed.secretCipher)
        assertEquals("mfagithubb", completed.shortcut)
        assertEquals("Sudah lengkap", completed.identity)
        assertEquals("", completed.note)
    }

    @Test
    fun newPasswordEntryNeedsAtLeastSevenCharacters() = runTest {
        val dir = temporaryFolder.newFolder()
        val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            dir.resolve("dictionary.preferences_pb")
        }
        val repository = SettingsRepository(dataStore)
        try {
            repository.upsertDictionaryEntry("abcdef", "", "id-ID", folder = "pwd")
            fail("Kata sandi 6 karakter seharusnya ditolak")
        } catch (_: IllegalArgumentException) {
        }
        assertTrue(repository.dictionaryFlow.first().none { it.folder == "pwd" })
        repository.upsertDictionaryEntry("abcdefg", "", "id-ID", folder = "pwd")
        val saved = repository.dictionaryFlow.first().single { it.folder == "pwd" }
        assertEquals("abcde", saved.word)
        assertEquals("abcdefg", SettingsRepository.secretValueOf(saved))
    }

    @Test
    fun newSnipEntryNeedsAtLeastSevenCharacters() = runTest {
        val dir = temporaryFolder.newFolder()
        val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            dir.resolve("dictionary.preferences_pb")
        }
        val repository = SettingsRepository(dataStore)
        try {
            repository.upsertDictionaryEntry("pendek", "", "id-ID", folder = "snip")
            fail("Entri snip 6 karakter seharusnya ditolak")
        } catch (_: IllegalArgumentException) {
        }
        try {
            repository.upsertDictionaryEntry("www.ab.c", "", "id-ID", folder = "snip")
            fail("Entri snip di bawah 7 karakter setelah buang www. seharusnya ditolak")
        } catch (_: IllegalArgumentException) {
        }
        assertTrue(repository.dictionaryFlow.first().none { it.folder == "snip" })
        repository.upsertDictionaryEntry("1234567", "", "id-ID", folder = "snip")
        val saved = repository.dictionaryFlow.first().single { it.folder == "snip" }
        assertEquals("1234567", saved.word)
    }

    @Test
    fun newEnvEntryNeedsAtLeastSevenCharacters() = runTest {
        val dir = temporaryFolder.newFolder()
        val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            dir.resolve("dictionary.preferences_pb")
        }
        val repository = SettingsRepository(dataStore)
        try {
            repository.upsertDictionaryEntry("KEY=12", "", "id-ID", folder = "env")
            fail("Entri env 6 karakter seharusnya ditolak")
        } catch (_: IllegalArgumentException) {
        }
        assertTrue(repository.dictionaryFlow.first().none { it.folder == "env" })
        repository.upsertDictionaryEntry("KEY=123", "", "id-ID", folder = "env")
        val saved = repository.dictionaryFlow.first().single { it.folder == "env" }
        assertEquals("KEY=1", saved.word)
        assertEquals("KEY=123", SettingsRepository.secretValueOf(saved))
    }
}
