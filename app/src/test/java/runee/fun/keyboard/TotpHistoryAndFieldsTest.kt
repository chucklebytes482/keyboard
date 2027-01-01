package runee.`fun`.keyboard

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import runee.`fun`.keyboard.data.DeviceBackupPayload
import runee.`fun`.keyboard.data.DictionaryEngine
import runee.`fun`.keyboard.data.PasskeyNaming
import runee.`fun`.keyboard.data.PortableBackupEntry
import runee.`fun`.keyboard.data.PortablePasskey
import runee.`fun`.keyboard.data.SecretVault
import runee.`fun`.keyboard.data.SettingsRepository
import runee.`fun`.keyboard.data.TotpGenerator
import runee.`fun`.keyboard.model.KeyboardLanguage
import runee.`fun`.keyboard.model.PasskeyHistoryItem
import runee.`fun`.keyboard.model.PersonalDictionaryEntry
import runee.`fun`.keyboard.model.TotpHistoryItem
import runee.`fun`.keyboard.model.WebsiteHistoryItem
import runee.`fun`.keyboard.ui.screens.A2fFieldUpdates
import runee.`fun`.keyboard.ui.screens.DictionaryEntryDialog
import runee.`fun`.keyboard.ui.theme.KeyboardTheme
import java.io.File
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TotpHistoryAndFieldsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun newRepository(): SettingsRepository {
        val file = File.createTempFile("totp_hist_${UUID.randomUUID()}", ".preferences_pb")
        file.deleteOnExit()
        val dataStore = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
            produceFile = { file }
        )
        return SettingsRepository(dataStore)
    }

    @Test
    fun websiteTotpAndPasskeyHistoryCapAtThreeAndRestoreSafely() = runBlocking {
        val repo = newRepository()
        val entryId = "totp-hist-1"
        val seeds = listOf(
            "JBSWY3DPEHPK3PXP",
            "JBSWY3DPEHPK3PXQ",
            "JBSWY3DPEHPK3PXR",
            "JBSWY3DPEHPK3PXS",
            "JBSWY3DPEHPK3PXT",
            "JBSWY3DPEHPK3PXU",
            "JBSWY3DPEHPK3PXV"
        )
        repo.upsertDictionaryEntry(
            word = "",
            shortcut = "",
            language = KeyboardLanguage.INDONESIAN.code,
            existingId = entryId,
            folder = SettingsRepository.FOLDER_A2F,
            secretCipher = SecretVault.encrypt(seeds[0]),
            email = "user@example.com",
            website = "site0.com",
            username = "karim01",
            identity = "ID-001\nKantor Pusat"
        )
        // Rotasi 6 kali website dan seed TOTP -> riwayat harus dibatasi maksimal 3 terbaru.
        for (i in 1..6) {
            repo.upsertDictionaryEntry(
                word = "",
                shortcut = "",
                language = KeyboardLanguage.INDONESIAN.code,
                existingId = entryId,
                folder = SettingsRepository.FOLDER_A2F,
                secretCipher = SecretVault.encrypt(seeds[i]),
                email = "user@example.com",
                website = "site$i.com",
                username = "karim01",
                identity = "ID-001\nKantor Pusat"
            )
        }
        val afterRotate = repo.dictionaryFlow.first().first { it.id == entryId }
        assertEquals("user@example.com\nsite6.com", afterRotate.word)
        assertEquals(3, afterRotate.websiteHistory.size)
        assertEquals(listOf("site5.com", "site4.com", "site3.com"), afterRotate.websiteHistory.map { it.website })
        assertEquals(3, afterRotate.totpHistory.size)
        assertEquals(seeds[6], SecretVault.decryptOrNull(afterRotate.secretCipher))
        assertEquals(
            listOf(seeds[5], seeds[4], seeds[3]),
            afterRotate.totpHistory.map { SecretVault.decryptOrNull(it.secretCipher) }
        )

        // Pulihkan seed[3] dan site3.com dari riwayat -> nilai aktif sebelumnya (seed[6], site6.com) otomatis terdorong ke riwayat teratas.
        val restoreCipher = afterRotate.totpHistory.first { SecretVault.decryptOrNull(it.secretCipher) == seeds[3] }.secretCipher
        repo.upsertDictionaryEntry(
            word = "",
            shortcut = "",
            language = KeyboardLanguage.INDONESIAN.code,
            existingId = entryId,
            folder = SettingsRepository.FOLDER_A2F,
            email = "user@example.com",
            website = "site3.com",
            username = "karim01",
            identity = "ID-001\nKantor Pusat",
            restoredSecretCipher = restoreCipher
        )
        val afterRestore = repo.dictionaryFlow.first().first { it.id == entryId }
        assertEquals("user@example.com\nsite3.com", afterRestore.word)
        assertEquals(seeds[3], SecretVault.decryptOrNull(afterRestore.secretCipher))
        assertEquals("site6.com", afterRestore.websiteHistory.first().website)
        assertFalse(afterRestore.websiteHistory.any { it.website == "site3.com" })
        assertEquals(seeds[6], SecretVault.decryptOrNull(afterRestore.totpHistory.first().secretCipher))
        assertFalse(afterRestore.totpHistory.any { SecretVault.decryptOrNull(it.secretCipher) == seeds[3] })

        // Simpan 2 passkey berurutan ke entri yang sama -> passkey lama masuk passkeyHistory, lalu lepas via clearPasskey.
        repo.savePasskey(
            credentialId = "credFirst1234567890",
            rpId = "site3.com",
            userName = "user@example.com",
            userDisplayName = "User",
            userHandle = "uh1",
            privateKeyPkcs8B64Url = "privKey1"
        )
        repo.savePasskey(
            credentialId = "credSecond987654321",
            rpId = "site3.com",
            userName = "user@example.com",
            userDisplayName = "User",
            userHandle = "uh1",
            privateKeyPkcs8B64Url = "privKey2"
        )
        val afterSecondPk = repo.dictionaryFlow.first().first { it.id == entryId }
        assertEquals("credSecond987654321", afterSecondPk.passkeyId)
        // Keduanya aktif bersamaan (maksimal 3), belum ada yang masuk riwayat.
        assertEquals(listOf("credFirst1234567890", "credSecond987654321"), afterSecondPk.passkeyIds)
        assertEquals(emptyList<String>(), afterSecondPk.passkeyHistory.map { it.credentialId })

        // Lepas passkey aktif lewat tombol X -> kunci privat tetap aman di storage, ID pindah ke riwayat.
        repo.upsertDictionaryEntry(
            word = "",
            shortcut = "",
            language = KeyboardLanguage.INDONESIAN.code,
            existingId = entryId,
            folder = SettingsRepository.FOLDER_A2F,
            email = "user@example.com",
            website = "site3.com",
            username = "karim01",
            identity = "ID-001\nKantor Pusat",
            clearPasskey = true
        )
        val afterClearPk = repo.dictionaryFlow.first().first { it.id == entryId }
        assertEquals("", afterClearPk.passkeyId)
        assertEquals(
            listOf("credSecond987654321"),
            afterClearPk.passkeyHistory.map { it.credentialId }
        )
        assertEquals(2, repo.getPasskeys().size)

        // Sinkronisasi ulang backup passkey tidak boleh memasang kembali passkey yang sengaja dilepas ke riwayat.
        repo.mergePasskeysFromBackup(
            listOf(
                PortablePasskey(
                    credentialId = "credSecond987654321",
                    rpId = "site3.com",
                    userName = "user@example.com",
                    userDisplayName = "User",
                    userHandle = "uh1",
                    privateKeyPkcs8B64Url = "privKey2",
                    signCount = 3L,
                    fileName = "user-site3.com.passkey.pgp",
                    updatedAtMillis = System.currentTimeMillis() + 5_000L
                )
            )
        )
        val afterMergePk = repo.dictionaryFlow.first().first { it.id == entryId }
        assertEquals("", afterMergePk.passkeyId)
        assertEquals(3L, repo.getPasskeys().first { it.credentialId == "credSecond987654321" }.signCount)
    }

    @Test
    fun backupPayloadRoundTripsAllHistoriesUsernameIdentityAndIncompleteTotp() = runBlocking {
        val repo1 = newRepository()
        val seedActive = "JBSWY3DPEHPK3PXP"
        val seedOld = "GEZDGNBVGY3TQOJQ"
        val entry = PersonalDictionaryEntry(
            id = "bk-totp-1",
            word = "user@example.com\ngithub.com",
            shortcut = "mfagithubu",
            folder = SettingsRepository.FOLDER_A2F,
            secretCipher = SecretVault.encrypt(seedActive),
            username = "pengguna_dev",
            identity = "NIK 3215\nKarawang",
            websiteHistory = listOf(WebsiteHistoryItem("gitlab.com", 100L)),
            totpHistory = listOf(TotpHistoryItem(SecretVault.encrypt(seedOld), 200L)),
            passkeyHistory = listOf(PasskeyHistoryItem("credOld123456789", "github.com", "user@example.com", 300L)),
            updatedAtMillis = 500L
        )
        val incomplete = PersonalDictionaryEntry(
            id = "bk-totp-2",
            word = "",
            shortcut = "",
            folder = SettingsRepository.FOLDER_A2F,
            username = "only_user",
            updatedAtMillis = 501L
        )
        val payload = DeviceBackupPayload(
            updatedAtMillis = 501L,
            folders = listOf(SettingsRepository.FOLDER_A2F),
            entries = listOf(
                PortableBackupEntry.fromLocal(entry),
                PortableBackupEntry.fromLocal(incomplete)
            )
        )
        val encoded = payload.encode()
        assertFalse(encoded.contains("secretCipher"))
        val decoded = DeviceBackupPayload.decode(encoded)
        val merged = repo1.mergeDeviceBackup(decoded)
        val restored = merged.entries.first { it.id == "bk-totp-1" }
        assertEquals("pengguna_dev", restored.username)
        assertEquals("NIK 3215\nKarawang", restored.identity)
        assertEquals("", restored.note)
        assertEquals(listOf("gitlab.com"), restored.websiteHistory.map { it.website })
        assertEquals(seedActive, SecretVault.decryptOrNull(restored.secretCipher))
        assertEquals(listOf(TotpGenerator.normalizeBase32(seedOld)), restored.totpHistory.map { SecretVault.decryptOrNull(it.secretCipher) })
        assertEquals(listOf("credOld123456789"), restored.passkeyHistory.map { it.credentialId })
        val restoredIncomplete = merged.entries.first { it.id == "bk-totp-2" }
        assertEquals("only_user", restoredIncomplete.username)
    }

    @Test
    fun keyboardSuggestionsIncludeUsernameAndMultiLineIdentityFromTotp() {
        val active = PersonalDictionaryEntry(
            id = "s1",
            word = "budi@example.com\ngithub.com",
            shortcut = "mfagithubb",
            folder = SettingsRepository.FOLDER_A2F,
            username = "budi_handle",
            identity = "Karyawan 9912\nDivisi Produk",
            updatedAtMillis = 100L
        )
        val trashed = PersonalDictionaryEntry(
            id = "s2",
            word = "old@example.com\nold.com",
            folder = SettingsRepository.FOLDER_SAMPAH,
            trashedFrom = SettingsRepository.FOLDER_A2F,
            username = "budi_trashed",
            identity = "Karyawan lama",
            updatedAtMillis = 90L
        )
        val entries = listOf(active, trashed)
        val userSugg = DictionaryEngine.getSuggestions("bud", "", entries).suggestions
        assertTrue(userSugg.contains("budi_handle"))
        assertFalse(userSugg.contains("budi_trashed"))

        val idLine1 = DictionaryEngine.getSuggestions("kar", "", entries).suggestions
        assertTrue(idLine1.contains("Karyawan 9912"))
        assertFalse(idLine1.contains("Karyawan lama"))

        val idLine2 = DictionaryEngine.getSuggestions("div", "", entries).suggestions
        assertTrue(idLine2.contains("Divisi Produk"))
    }

    @Test
    @LooperMode(LooperMode.Mode.PAUSED)
    fun dictionaryEntryDialog_clearButtonsAndSeparateHistoryPopupsWorkForWebsiteTotpAndPasskey() {
        val oldSeed = "JBSWY3DPEHPK3PXP"
        val activeSeed = "GEZDGNBVGY3TQOJQ"
        val oldCipher = SecretVault.encrypt(oldSeed)
        val activeCipher = SecretVault.encrypt(activeSeed)
        val entry = PersonalDictionaryEntry(
            id = "ui-hist-1",
            word = "user@example.com\ngithub.com",
            shortcut = "mfagithubu",
            folder = SettingsRepository.FOLDER_A2F,
            secretCipher = activeCipher,
            passkeyId = "ACTIVEPK12345678",
            username = "devuser",
            identity = "Identitas A",
            websiteHistory = listOf(WebsiteHistoryItem("gitlab.com", 1_700_000_000_000L)),
            totpHistory = listOf(TotpHistoryItem(oldCipher, 1_700_000_000_000L)),
            passkeyHistory = listOf(PasskeyHistoryItem("HISTORPK99887766", "github.com", "user@example.com", 1_700_000_000_000L)),
            updatedAtMillis = 1_700_000_100_000L
        )
        var capturedSite = ""
        var capturedUpdates: A2fFieldUpdates? = null
        composeRule.setContent {
            KeyboardTheme(darkTheme = false) {
                DictionaryEntryDialog(
                    initialEntry = entry,
                    defaultFolderPath = SettingsRepository.FOLDER_A2F,
                    isA2f = true,
                    onDismiss = {},
                    onSave = { _, _, _, _, _, _, _, _, _ -> },
                    onSaveA2f = { _, _, _, _, _, _, website, _, updates ->
                        capturedSite = website
                        capturedUpdates = updates
                    }
                )
            }
        }
        composeRule.waitForIdle()

        // Passkey menampilkan 8 karakter awalan tanpa titik-titik.
        composeRule.onNodeWithTag("a2f_passkey_id_input")
            .performScrollTo()
            .assertTextContains("ACTIVEPK")

        // 1. Klik X pada website -> langsung kosong & terbuka tanpa dialog konfirmasi.
        composeRule.onNodeWithTag("a2f_website_input").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithTag("a2f_website_clear_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("a2f_website_input").assertIsEnabled()

        // Buka popup riwayat website dan pulihkan "gitlab.com".
        composeRule.onNodeWithTag("a2f_website_history_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("a2f_history_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("gitlab.com").assertIsDisplayed()
        composeRule.onNodeWithTag("a2f_history_restore_1").performClick()
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithTag("a2f_history_dialog").fetchSemanticsNodes().isEmpty())

        // 2. Klik X pada TOTP -> terbuka untuk input seed, lalu buka riwayat TOTP (tidak menampilkan secret polos).
        composeRule.onNodeWithTag("a2f_secret_input").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithTag("a2f_totp_clear_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("a2f_secret_input").assertIsEnabled()
        composeRule.onNodeWithTag("a2f_totp_history_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("a2f_history_dialog").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("a2f_history_restore_0").fetchSemanticsNodes().isNotEmpty())
        composeRule.onNodeWithTag("a2f_history_restore_1").performClick()
        composeRule.waitForIdle()

        // 3. Klik X pada Passkey -> langsung kosong, lalu pulihkan HISTORPK dari popup riwayat Passkey.
        composeRule.onNodeWithTag("a2f_passkey_id_input").performScrollTo()
        composeRule.onNodeWithTag("a2f_passkey_clear_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("a2f_passkey_history_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("a2f_history_dialog").assertIsDisplayed()
        composeRule.onNodeWithText(PasskeyNaming.shortId("HISTORPK99887766")).assertIsDisplayed()
        composeRule.onNodeWithTag("a2f_history_restore_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("a2f_passkey_id_input")
            .performScrollTo()
            .assertTextContains("HISTORPK")

        // Simpan dan verifikasi hasil akhir.
        composeRule.onNodeWithTag("save_dictionary_button").assertIsEnabled().performClick()
        composeRule.waitForIdle()
        assertEquals("gitlab.com", capturedSite)
        assertNotNull(capturedUpdates)
        assertEquals(oldCipher, capturedUpdates?.restoredSecretCipher)
        assertEquals("HISTORPK99887766", capturedUpdates?.restoredPasskeyId)
        assertFalse(capturedUpdates!!.clearWebsite)
        assertFalse(capturedUpdates!!.clearSecret)
        assertFalse(capturedUpdates!!.clearPasskey)
    }
}
