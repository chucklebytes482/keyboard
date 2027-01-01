package runee.`fun`.keyboard

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.input.TextFieldValue
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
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
import org.robolectric.annotation.LooperMode
import runee.`fun`.keyboard.data.DictionaryEngine
import runee.`fun`.keyboard.data.SettingsRepository
import runee.`fun`.keyboard.ime.KeyboardController
import runee.`fun`.keyboard.ime.KeyboardView
import runee.`fun`.keyboard.ime.TextFieldImeTarget
import runee.`fun`.keyboard.model.KeyboardSettings
import runee.`fun`.keyboard.model.PersonalDictionaryEntry
import runee.`fun`.keyboard.ui.screens.DictionaryEntryDialog
import runee.`fun`.keyboard.ui.screens.DictionaryScreen
import runee.`fun`.keyboard.ui.theme.KeyboardTheme

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@LooperMode(LooperMode.Mode.LEGACY)
class EnvFolderAndTotpAutocompleteTest {

    @get:Rule
    val composeRule = createComposeRule()

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun primaryFolders_includeEnvDirectlyBelowTotp_andDisallowSubfolders() {
        assertEquals(
            listOf(
                SettingsRepository.FOLDER_BALASAN_CEPAT,
                SettingsRepository.FOLDER_A2F,
                SettingsRepository.FOLDER_KATA_SANDI,
                SettingsRepository.FOLDER_ENV,
                SettingsRepository.FOLDER_PHRS,
                SettingsRepository.FOLDER_SAMPAH
            ),
            SettingsRepository.PRIMARY_FOLDERS
        )
        assertFalse(SettingsRepository.FOLDER_ENV in SettingsRepository.SUBFOLDER_PARENTS)
        assertTrue(SettingsRepository.FOLDER_ENV in SettingsRepository.OPEN_FIELD_FOLDERS)
        assertFalse(SettingsRepository.isShortcutLockedFolder(SettingsRepository.FOLDER_ENV))
        assertNullOrEmptySubfolderPath()
    }

    private fun assertNullOrEmptySubfolderPath() {
        assertEquals(null, SettingsRepository.splitSubfolderPath("env/Prod"))
        assertEquals("", SettingsRepository.subfolderPath(SettingsRepository.FOLDER_ENV, "Prod"))
    }

    @Test
    fun envRepository_savesAnyTextAndManualShortcut_andAllowsEditsWithHistory() = runTest {
        val dir = temporaryFolder.newFolder()
        val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            dir.resolve("env_repo.preferences_pb")
        }
        val repo = SettingsRepository(dataStore)

        // Subfolder di dalam env ditolak (createSubfolder tidak menambah subfolder apa pun)
        repo.createSubfolder(SettingsRepository.FOLDER_ENV, "Prod")
        assertFalse("env/Prod" in repo.foldersFlow.first())

        // Menerima teks bebas apa pun (termasuk multi-baris, simbol, URL tanpa dipotong) dan pintasan manual opsional
        repo.upsertDictionaryEntry(
            word = "https://api.example.com/v1?k=123",
            shortcut = "ApiUrl",
            language = "id-ID",
            folder = SettingsRepository.FOLDER_ENV
        )
        repo.upsertDictionaryEntry(
            word = "API_KEY=sk-live-secret-999",
            shortcut = "",
            language = "id-ID",
            folder = SettingsRepository.FOLDER_ENV
        )

        val entries = repo.dictionaryFlow.first()
        assertEquals(2, entries.size)
        val apiEntry = entries.first { SettingsRepository.envValueOf(it)?.startsWith("API_KEY") == true }
        assertEquals(SettingsRepository.FOLDER_ENV, apiEntry.folder)
        assertEquals("", apiEntry.subfolder)
        assertEquals("", apiEntry.shortcut)

        val urlEntry = entries.first { SettingsRepository.envValueOf(it)?.startsWith("https://") == true }
        assertEquals("https://api.example.com/v1?k=123", SettingsRepository.envValueOf(urlEntry))
        assertFalse(urlEntry.word.contains("api.example.com"))
        assertTrue(urlEntry.secretCipher.isNotBlank())
        assertEquals("apiurl", urlEntry.shortcut)

        // Pintasan dan nilai env bisa diubah kapan pun; nilai lama masuk riwayat.
        repo.upsertDictionaryEntry(
            word = "API_KEY=sk-live-secret-999",
            shortcut = "apikey2",
            language = "id-ID",
            existingId = apiEntry.id,
            folder = SettingsRepository.FOLDER_ENV
        )
        var edited = repo.dictionaryFlow.first().single { it.id == apiEntry.id }
        assertEquals("apikey2", edited.shortcut)
        assertTrue(edited.envHistory.isEmpty())
        repo.upsertDictionaryEntry(
            word = "API_KEY=sk-live-secret-baru",
            shortcut = "apikey3",
            language = "id-ID",
            existingId = apiEntry.id,
            folder = SettingsRepository.FOLDER_ENV
        )
        edited = repo.dictionaryFlow.first().single { it.id == apiEntry.id }
        assertEquals("apikey3", edited.shortcut)
        assertEquals("API_KEY=sk-live-secret-baru", SettingsRepository.envValueOf(edited))
        assertEquals(1, edited.envHistory.size)
        assertEquals(
            "API_KEY=sk-live-secret-999",
            runee.`fun`.keyboard.data.SecretVault.decryptSecretOrNull(edited.envHistory.single().secretCipher)
        )
    }

    @Test
    fun availableEnvHistory_offersReplacedValue_excludesActiveAndDuplicates() {
        fun cipher(value: String) =
            runee.`fun`.keyboard.data.SecretVault.encryptSecret(value)
        val entry = PersonalDictionaryEntry(
            id = "e_hist",
            word = "OLD=1234567",
            folder = SettingsRepository.FOLDER_ENV,
            secretCipher = cipher("OLD=1234567"),
            updatedAtMillis = 100L,
            envHistory = listOf(
                runee.`fun`.keyboard.model.EnvHistoryItem(cipher("NEW=1234567"), 90L),
                runee.`fun`.keyboard.model.EnvHistoryItem(cipher("OLDER=12345"), 80L),
                runee.`fun`.keyboard.model.EnvHistoryItem(cipher("OLDER=12345"), 70L),
                runee.`fun`.keyboard.model.EnvHistoryItem(cipher("OLDEST=1234"), 60L)
            )
        )
        // Nilai sedang diganti: nilai tersimpan ditawarkan paling depan,
        // nilai aktif dan duplikat dibuang, maksimal 3.
        val replaced = SettingsRepository.availableEnvHistory(entry, "NEW=1234567")
        assertEquals(
            listOf("OLD=1234567", "OLDER=12345", "OLDEST=1234"),
            replaced.map {
                runee.`fun`.keyboard.data.SecretVault.decryptSecretOrNull(it.secretCipher)
            }
        )
        // Nilai tak berubah: nilai aktif tidak ditawarkan, riwayat apa adanya.
        val unchanged = SettingsRepository.availableEnvHistory(entry, "OLD=1234567")
        assertEquals(
            listOf("NEW=1234567", "OLDER=12345", "OLDEST=1234"),
            unchanged.map {
                runee.`fun`.keyboard.data.SecretVault.decryptSecretOrNull(it.secretCipher)
            }
        )
    }

    // Dialog berisi OutlinedTextField multiline + verticalScroll gagal di LEGACY (robolectric#8460).
    @Test
    @LooperMode(LooperMode.Mode.PAUSED)
    fun envDialog_newEntry_unlockedForManualTyping_andPasteFillsAndLocks() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("env", "DB_PASSWORD=supersecret"))
        var savedWord = ""
        var savedShortcut = ""
        composeRule.setContent {
            KeyboardTheme(darkTheme = false) {
                DictionaryEntryDialog(
                    initialEntry = null,
                    defaultFolderPath = SettingsRepository.FOLDER_ENV,
                    isA2f = false,
                    onDismiss = {},
                    onSave = { word, shortcut, _, _, _, _, _, _, _ ->
                        savedWord = word
                        savedShortcut = shortcut
                    }
                )
            }
        }
        composeRule.waitForIdle()
        // Entri env baru langsung terbuka untuk diketik manual; ikon tempel mengisi lalu mengunci kolom.
        composeRule.onNodeWithTag("dictionary_word_input").assertIsEnabled()
        composeRule.onNodeWithTag("dictionary_shortcut_input").assertIsEnabled()
        composeRule.onNodeWithTag("env_paste_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dictionary_word_input").assertIsNotEnabled()
        composeRule.onNodeWithTag("dictionary_shortcut_input").performScrollTo().performTextInput("dbpass")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("save_dictionary_button").performClick()
        composeRule.waitForIdle()
        assertEquals("DB_PASSWORD=supersecret", savedWord)
        assertEquals("dbpass", savedShortcut)
    }

    @Test
    @LooperMode(LooperMode.Mode.PAUSED)
    fun envDialog_newEntry_manualTypingAndSaves() {
        var savedWord = ""
        var savedShortcut = ""
        composeRule.setContent {
            KeyboardTheme(darkTheme = false) {
                DictionaryEntryDialog(
                    initialEntry = null,
                    defaultFolderPath = SettingsRepository.FOLDER_ENV,
                    isA2f = false,
                    onDismiss = {},
                    onSave = { word, shortcut, _, _, _, _, _, _, _ ->
                        savedWord = word
                        savedShortcut = shortcut
                    }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dictionary_word_input").assertIsEnabled()
        composeRule.onNodeWithTag("dictionary_word_input").performTextInput("MANUAL_NEW=123456")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dictionary_shortcut_input").performScrollTo().performTextInput("mnew")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("save_dictionary_button").performClick()
        composeRule.waitForIdle()
        assertEquals("MANUAL_NEW=123456", savedWord)
        assertEquals("mnew", savedShortcut)
    }

    @Test
    @LooperMode(LooperMode.Mode.PAUSED)
    fun envDialog_wordLockedShortcutEditableAfterSaved_withoutCloneIcon() {
        val savedEnv = PersonalDictionaryEntry(
            id = "e1",
            word = "DB_PASSWORD=supersecret",
            shortcut = "dbpass",
            folder = SettingsRepository.FOLDER_ENV,
            updatedAtMillis = 100L
        )
        composeRule.setContent {
            KeyboardTheme(darkTheme = false) {
                DictionaryEntryDialog(
                    initialEntry = savedEnv,
                    defaultFolderPath = SettingsRepository.FOLDER_ENV,
                    isA2f = false,
                    onDismiss = {},
                    onSave = { _, _, _, _, _, _, _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dictionary_word_input").assertIsNotEnabled()
        composeRule.onNodeWithTag("dictionary_shortcut_input").assertIsEnabled()
        composeRule.onNodeWithTag("dictionary_shortcut_input").assertTextContains("dbpass")
        composeRule.onNodeWithTag("save_dictionary_button").assertExists()
        assertTrue(composeRule.onAllNodesWithTag("clone_env_button").fetchSemanticsNodes().isEmpty())
    }

    @Test
    @LooperMode(LooperMode.Mode.PAUSED)
    fun envDialog_clearAndPasteButtons_replaceEntryWithinTwoLines() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("env", "NEW_TOKEN=abcdef123456"))
        var savedWord = ""
        val savedEnv = PersonalDictionaryEntry(
            id = "e2",
            word = "OLD_TOKEN=123456\nLINE2=abcdef\nLINE3=abcdef\nLINE4=abcdef\nLINE5=abcdef",
            shortcut = "oldtok",
            folder = SettingsRepository.FOLDER_ENV,
            updatedAtMillis = 100L
        )
        composeRule.setContent {
            KeyboardTheme(darkTheme = false) {
                DictionaryEntryDialog(
                    initialEntry = savedEnv,
                    defaultFolderPath = SettingsRepository.FOLDER_ENV,
                    isA2f = false,
                    onDismiss = {},
                    onSave = { word, _, _, _, _, _, _, _, _ -> savedWord = word }
                )
            }
        }
        composeRule.waitForIdle()
        // Kolom entri terkunci dan entri panjang tampil maksimal 2 baris.
        composeRule.onNodeWithTag("dictionary_word_input").assertIsNotEnabled()
        val fieldBounds = composeRule.onNodeWithTag("dictionary_word_input")
            .fetchSemanticsNode().boundsInRoot
        assertTrue("env field must stay within two lines", fieldBounds.height < 120f)
        // Ikon kali dan tempel sejajar judul dialog di kanan atas, tanpa baris
        // terpisah di atas kolom, agar ruang dialog tetap ringkas.
        val titleBounds = composeRule.onNodeWithTag("dictionary_entry_title")
            .fetchSemanticsNode().boundsInRoot
        val clearBounds = composeRule.onNodeWithTag("env_clear_button")
            .fetchSemanticsNode().boundsInRoot
        val pasteBounds = composeRule.onNodeWithTag("env_paste_button")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(
            "clear icon must align with the dialog title",
            clearBounds.top < titleBounds.bottom && clearBounds.bottom > titleBounds.top
        )
        assertTrue(
            "paste icon must align with the dialog title",
            pasteBounds.top < titleBounds.bottom && pasteBounds.bottom > titleBounds.top
        )
        assertTrue("clear icon must sit above the field", clearBounds.bottom <= fieldBounds.top + 1f)
        assertTrue("paste icon must sit above the field", pasteBounds.bottom <= fieldBounds.top + 1f)
        assertTrue("paste icon must align to the field right edge", pasteBounds.right >= fieldBounds.right - 1f)
        assertTrue("clear icon must be left of paste icon", clearBounds.right <= pasteBounds.left + 1f)
        // Ikon kali mengosongkan isi dan membuka kolom untuk ditulis manual.
        composeRule.onNodeWithTag("env_clear_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("env_clear_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("dictionary_word_input").assertIsEnabled()
        // Ikon tempel mengganti isi dari papan klip dan mengunci kembali; nilai lama masuk riwayat saat disimpan di repository.
        composeRule.onNodeWithTag("env_paste_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dictionary_word_input").assertIsNotEnabled()
        composeRule.onNodeWithTag("dictionary_word_input").assertTextContains("NEW_TOKEN=abcdef123456")
        composeRule.onNodeWithTag("save_dictionary_button").performClick()
        composeRule.waitForIdle()
        assertEquals("NEW_TOKEN=abcdef123456", savedWord)
    }

    @Test
    @LooperMode(LooperMode.Mode.PAUSED)
    fun envDialog_clearUnlocksManualTypingAndSaves() {
        var savedWord = ""
        val savedEnv = PersonalDictionaryEntry(
            id = "e3",
            word = "OLD_TOKEN=123456",
            shortcut = "oldtok",
            folder = SettingsRepository.FOLDER_ENV,
            updatedAtMillis = 100L
        )
        composeRule.setContent {
            KeyboardTheme(darkTheme = false) {
                DictionaryEntryDialog(
                    initialEntry = savedEnv,
                    defaultFolderPath = SettingsRepository.FOLDER_ENV,
                    isA2f = false,
                    onDismiss = {},
                    onSave = { word, _, _, _, _, _, _, _, _ -> savedWord = word }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dictionary_word_input").assertIsNotEnabled()
        composeRule.onNodeWithTag("env_clear_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dictionary_word_input").assertIsEnabled()
        composeRule.onNodeWithTag("dictionary_word_input").performTextInput("MANUAL_ENV=12345")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dictionary_word_input").assertIsEnabled()
        composeRule.onNodeWithTag("env_clear_button").assertIsEnabled()
        composeRule.onNodeWithTag("save_dictionary_button").performClick()
        composeRule.waitForIdle()
        assertEquals("MANUAL_ENV=12345", savedWord)
    }

    @Test
    @Config(qualifiers = "w411dp-h1300dp")
    fun snipAndEnvFolders_sortNewestFirst_andEnvHasNoSubfolderButton() {
        val entries = listOf(
            PersonalDictionaryEntry(id = "s_old", word = "Alpha snip", folder = "snip", updatedAtMillis = 10L),
            PersonalDictionaryEntry(id = "s_new", word = "Zeta snip", folder = "snip", updatedAtMillis = 50L),
            PersonalDictionaryEntry(id = "e_old", word = "APP_OLD=1", folder = "env", updatedAtMillis = 20L),
            PersonalDictionaryEntry(id = "e_new", word = "Z_NEW=2", folder = "env", updatedAtMillis = 90L)
        )
        composeRule.setContent {
            KeyboardTheme(darkTheme = false) {
                DictionaryScreen(
                    settings = KeyboardSettings(),
                    dictionary = entries,
                    folders = emptyList(),
                    onUpsertEntry = { _, _, _, _, _, _, _, _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        // Buka folder snip -> terbaru (s_new) di atas s_old
        composeRule.onNodeWithTag("folder_item_snip").performClick()
        composeRule.waitForIdle()
        val sNewBounds = composeRule.onNodeWithTag("dictionary_item_s_new").fetchSemanticsNode().boundsInRoot
        val sOldBounds = composeRule.onNodeWithTag("dictionary_item_s_old").fetchSemanticsNode().boundsInRoot
        assertTrue("snip newest entry must appear above older entry", sNewBounds.bottom <= sOldBounds.top + 1f)

        composeRule.onNodeWithTag("breadcrumb_root").performClick()
        composeRule.waitForIdle()

        // Buka folder env -> terbaru (e_new) di atas e_old, dan tidak ada tombol subfolder
        composeRule.onNodeWithTag("folder_item_env").performClick()
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithTag("add_subfolder_button").fetchSemanticsNodes().isEmpty())
        val eNewBounds = composeRule.onNodeWithTag("dictionary_item_e_new").fetchSemanticsNode().boundsInRoot
        val eOldBounds = composeRule.onNodeWithTag("dictionary_item_e_old").fetchSemanticsNode().boundsInRoot
        assertTrue("env newest entry must appear above older entry", eNewBounds.bottom <= eOldBounds.top + 1f)
    }

    @Test
    fun envSuggestions_onlyManualShortcut_noEnvFolderTrigger() {
        val entries = listOf(
            PersonalDictionaryEntry(id = "1", word = "STRIPE_KEY=sk_test_12345", shortcut = "enva", folder = "env", updatedAtMillis = 10L),
            PersonalDictionaryEntry(id = "2", word = "API_KEY=alpha_12345", shortcut = "apik", folder = "env", updatedAtMillis = 20L),
            PersonalDictionaryEntry(id = "3", word = "🔑🔥🚀🔒💎SECRET", shortcut = "env🔑", folder = "env", updatedAtMillis = 30L)
        )

        // Mengetik "env" tidak lagi menampilkan entri env.
        assertTrue(DictionaryEngine.getSuggestions("env", "", entries).suggestions.isEmpty())
        // Isi nilai env juga bukan pemicu saran.
        assertTrue(DictionaryEngine.getSuggestions("str", "", entries).suggestions.isEmpty())

        // Regresi: pintasan manual "enva" tetap muncul walau ada entri env lain
        // yang nilainya diawali A (dulu tertutup pemicu folder env+huruf).
        var tf = TextFieldValue("")
        val settings = KeyboardSettings()
        val controller = KeyboardController(TextFieldImeTarget(getValue = { tf }, setValue = { tf = it }))
        "enva".forEach { controller.onCharacterTap(it.toString(), settings, entries) }
        assertEquals(listOf("STRIP"), controller.suggestions)
        controller.onSuggestionTap("STRIP", settings, entries)
        assertEquals("STRIPE_KEY=sk_test_12345", tf.text)

        // Pintasan manual (prefiks >=3 huruf & persis) menampilkan 5 code point awal dan menyisipkan teks penuh
        val manualEntries = listOf(
            PersonalDictionaryEntry(
                id = "m1",
                word = "OPENAI_KEY=sk-manual-987",
                shortcut = "oaikey",
                folder = "env",
                updatedAtMillis = 40L
            )
        )
        tf = TextFieldValue("")
        controller.invalidateLocalWordCache()
        "oai".forEach { controller.onCharacterTap(it.toString(), settings, manualEntries) }
        assertEquals(listOf("OPENA"), controller.suggestions)
        controller.onSuggestionTap("OPENA", settings, manualEntries)
        assertEquals("OPENAI_KEY=sk-manual-987", tf.text)

        tf = TextFieldValue("")
        controller.invalidateLocalWordCache()
        "oaikey".forEach { controller.onCharacterTap(it.toString(), settings, manualEntries) }
        assertEquals(listOf("OPENA"), controller.suggestions)
        controller.onSuggestionTap("OPENA", settings, manualEntries)
        assertEquals("OPENAI_KEY=sk-manual-987", tf.text)
    }

    @Test
    fun totpAutocomplete_requiresTotpPlusLetter_andTapActivatesA2fChips() {
        val entries = listOf(
            PersonalDictionaryEntry(
                id = "t_ap",
                word = "ap@example.com\napple.com",
                shortcut = "mfaapplea",
                folder = SettingsRepository.FOLDER_A2F,
                secretCipher = "cipher-ap",
                updatedAtMillis = 5L
            ),
            PersonalDictionaryEntry(
                id = "t_ad",
                word = "ad@example.com\nadobe.com",
                shortcut = "mfaadobea",
                folder = SettingsRepository.FOLDER_A2F,
                secretCipher = "cipher-ad",
                updatedAtMillis = 8L
            ),
            PersonalDictionaryEntry(
                id = "t_ms",
                word = "ms@example.com\nmicrosoft.com",
                shortcut = "mfamicrosoftm",
                folder = SettingsRepository.FOLDER_A2F,
                secretCipher = "cipher-ms",
                updatedAtMillis = 10L
            ),
            PersonalDictionaryEntry(
                id = "t_fb",
                word = "fb@example.com\nfacebook.com",
                shortcut = "mfafacebookf",
                folder = SettingsRepository.FOLDER_A2F,
                secretCipher = "cipher-fb",
                updatedAtMillis = 20L
            ),
            PersonalDictionaryEntry(
                id = "t_gg",
                word = "gg@example.com\ngoogle.com",
                shortcut = "mfagoogleg",
                folder = SettingsRepository.FOLDER_A2F,
                secretCipher = "cipher-gg",
                updatedAtMillis = 30L
            ),
            PersonalDictionaryEntry(
                id = "t_noseed",
                word = "empty@example.com\namazon.com",
                shortcut = "mfaamazone",
                folder = SettingsRepository.FOLDER_A2F,
                secretCipher = "",
                updatedAtMillis = 40L
            )
        )

        // "mf", "mfa", dan angka setelah "mfa" belum memunculkan pelengkapan domain TOTP.
        assertTrue(DictionaryEngine.getSuggestions("mf", "", entries).suggestions.isEmpty())
        assertTrue(DictionaryEngine.getSuggestions("mfa", "", entries).suggestions.isEmpty())
        assertTrue(DictionaryEngine.getSuggestions("mfa", "", entries).suggestions.isEmpty())
        assertTrue(DictionaryEngine.getSuggestions("mfa1", "", entries).suggestions.isEmpty())

        // Hanya setelah mengetik totp + huruf a-z (mis. "mfaa"), domain aktif berawalan huruf itu muncul A-Z.
        assertEquals(
            listOf("mfaadobe", "mfaapple"),
            DictionaryEngine.getSuggestions("mfaa", "", entries).suggestions
        )
        assertEquals(
            listOf("mfagoogle"),
            DictionaryEngine.getSuggestions("mfag", "", entries).suggestions
        )

        // Tap "mfagoogle" lewat KeyboardController: sisip tanpa spasi dan langsung aktifkan A2fChipsRow
        var tf = TextFieldValue("")
        val settings = KeyboardSettings()
        val controller = KeyboardController(
            target = TextFieldImeTarget(getValue = { tf }, setValue = { tf = it }),
            decryptSecret = { "JBSWY3DPEHPK3PXP" }
        )
        "mfa".forEach { controller.onCharacterTap(it.toString(), settings, entries) }
        assertTrue(controller.suggestions.isEmpty())
        controller.onCharacterTap("g", settings, entries)
        assertEquals(listOf("mfagoogle"), controller.suggestions)

        controller.onSuggestionTap("mfagoogle", settings, entries)
        assertEquals("mfagoogle", tf.text)
        assertTrue("Tapping mfagoogle must immediately activate A2fChipsRow", controller.isA2fActive)
        assertEquals(1, controller.a2fChips.size)
        assertEquals(6, controller.a2fChips.first().code.length)

        // Tap chip kode A2F mengganti "mfagoogle" dengan kode 6 digit
        val code = controller.a2fChips.first().code
        controller.onA2fChipTap(controller.a2fChips.first(), entries)
        assertEquals(code, tf.text)
        assertFalse(controller.isA2fActive)
    }

    @Test
    fun suggestionBar_sortsAllMixedMatchesAlphabetically() {
        val entries = listOf(
            PersonalDictionaryEntry(id = "1", word = "Zebra utama", folder = "", updatedAtMillis = 500L),
            PersonalDictionaryEntry(id = "2", word = "Alpha satu", shortcut = "zebraku", folder = "", updatedAtMillis = 10L),
            PersonalDictionaryEntry(id = "3", word = "Zebra kedua", folder = "", updatedAtMillis = 5L)
        )
        val res = DictionaryEngine.getSuggestions("zeb", "", entries)
        assertEquals(listOf("Alpha satu", "Zebra kedua", "Zebra utama"), res.suggestions)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun a2fChipsRow_displaysMatchingAccountsInAlphabeticalOrder() {
        val entries = listOf(
            PersonalDictionaryEntry(
                id = "t_zara",
                word = "zara@google.com\ngoogle.com",
                shortcut = "mfagooglez",
                folder = SettingsRepository.FOLDER_A2F,
                secretCipher = "cipher-zara",
                updatedAtMillis = 300L
            ),
            PersonalDictionaryEntry(
                id = "t_budi",
                word = "Budi@google.com\ngoogle.com",
                shortcut = "mfagoogleb",
                folder = SettingsRepository.FOLDER_A2F,
                secretCipher = "cipher-budi",
                updatedAtMillis = 200L
            ),
            PersonalDictionaryEntry(
                id = "t_admin",
                word = "admin@google.com\ngoogle.com",
                shortcut = "mfagooglea",
                folder = SettingsRepository.FOLDER_A2F,
                secretCipher = "cipher-admin",
                updatedAtMillis = 100L
            )
        )
        var tf by mutableStateOf(TextFieldValue(""))
        val settings = KeyboardSettings()
        val controller = KeyboardController(
            target = TextFieldImeTarget(getValue = { tf }, setValue = { tf = it }),
            decryptSecret = { "JBSWY3DPEHPK3PXP" }
        )
        "mfagoogle".forEach { controller.onCharacterTap(it.toString(), settings, entries) }
        assertEquals(
            listOf("admin@google.com", "Budi@google.com", "zara@google.com"),
            controller.a2fChips.map { it.email }
        )

        composeRule.setContent {
            KeyboardTheme(darkTheme = false) {
                KeyboardView(
                    controller = controller,
                    settings = settings,
                    personalEntries = entries,
                    clipboardItems = emptyList(),
                    onPasteClipboard = {},
                    onCopySelectionToClipboard = {}
                )
            }
        }
        composeRule.waitForIdle()

        val chips = composeRule.onAllNodesWithTag("a2f_chip").fetchSemanticsNodes()
        assertEquals(3, chips.size)
        val adminBounds = composeRule.onNodeWithText("admin@google.com").fetchSemanticsNode().boundsInRoot
        val budiBounds = composeRule.onNodeWithText("Budi@google.com").fetchSemanticsNode().boundsInRoot
        val zaraBounds = composeRule.onNodeWithText("zara@google.com").fetchSemanticsNode().boundsInRoot
        assertTrue("admin chip must be left of Budi chip", adminBounds.right <= budiBounds.left + 1f)
        assertTrue("Budi chip must be left of zara chip", budiBounds.right <= zaraBounds.left + 1f)
    }

    @Test
    @LooperMode(LooperMode.Mode.PAUSED)
    fun envShortcut_startsEmptyWhenNew_andCanBeSaved() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("env", "SECRET_TOKEN=xyz123"))
        var savedWord = ""
        var savedShortcut = ""
        composeRule.setContent {
            KeyboardTheme(darkTheme = false) {
                DictionaryEntryDialog(
                    initialEntry = null,
                    defaultFolderPath = SettingsRepository.FOLDER_ENV,
                    isA2f = false,
                    onDismiss = {},
                    onSave = { word, shortcut, _, _, _, _, _, _, _ ->
                        savedWord = word
                        savedShortcut = shortcut
                    }
                )
            }
        }
        composeRule.waitForIdle()
        val shortcutNode = composeRule.onNodeWithTag("dictionary_shortcut_input").assertIsEnabled()
        val shortcutConfig = shortcutNode.fetchSemanticsNode().config
        val initialShortcutText = if (SemanticsProperties.EditableText in shortcutConfig) {
            shortcutConfig[SemanticsProperties.EditableText].text
        } else {
            ""
        }
        assertEquals("", initialShortcutText)
        composeRule.onNodeWithTag("env_paste_button").performClick()
        composeRule.onNodeWithTag("dictionary_shortcut_input").performScrollTo().performTextInput("tok")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("save_dictionary_button").performClick()
        composeRule.waitForIdle()
        assertEquals("SECRET_TOKEN=xyz123", savedWord)
        assertEquals("tok", savedShortcut)
    }

    @Test
    @LooperMode(LooperMode.Mode.PAUSED)
    fun envWordLockedAndShortcutEditableWhenSaved() {
        // Kolom nilai env terkunci setelah disimpan; pintasan tetap bisa diubah kapan pun.
        val savedEnv = PersonalDictionaryEntry(
            id = "e_saved",
            word = "SECRET_TOKEN=abc12345",
            shortcut = "tok",
            folder = SettingsRepository.FOLDER_ENV,
            updatedAtMillis = 100L
        )
        composeRule.setContent {
            KeyboardTheme(darkTheme = false) {
                DictionaryEntryDialog(
                    initialEntry = savedEnv,
                    defaultFolderPath = SettingsRepository.FOLDER_ENV,
                    isA2f = false,
                    onDismiss = {},
                    onSave = { _, _, _, _, _, _, _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dictionary_word_input").assertIsNotEnabled()
        composeRule.onNodeWithTag("dictionary_shortcut_input").assertIsEnabled()
    }

    @Test
    @LooperMode(LooperMode.Mode.PAUSED)
    fun lockedFolder_pwd_doesNotAddShortcutInputColumn() {
        composeRule.setContent {
            KeyboardTheme(darkTheme = false) {
                DictionaryEntryDialog(
                    initialEntry = null,
                    defaultFolderPath = SettingsRepository.FOLDER_KATA_SANDI,
                    isA2f = false,
                    onDismiss = {},
                    onSave = { _, _, _, _, _, _, _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithTag("dictionary_shortcut_input").fetchSemanticsNodes().isEmpty())
    }

    @Test
    @LooperMode(LooperMode.Mode.PAUSED)
    fun lockedFolder_totp_doesNotAddShortcutInputColumn() {
        composeRule.setContent {
            KeyboardTheme(darkTheme = false) {
                DictionaryEntryDialog(
                    initialEntry = null,
                    defaultFolderPath = SettingsRepository.FOLDER_A2F,
                    isA2f = true,
                    onDismiss = {},
                    onSave = { _, _, _, _, _, _, _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithTag("dictionary_shortcut_input").fetchSemanticsNodes().isEmpty())
    }

    @Test
    @LooperMode(LooperMode.Mode.PAUSED)
    fun lockedFolder_phrs_doesNotAddShortcutInputColumn() {
        composeRule.setContent {
            KeyboardTheme(darkTheme = false) {
                DictionaryEntryDialog(
                    initialEntry = null,
                    defaultFolderPath = SettingsRepository.FOLDER_PHRS,
                    isA2f = false,
                    onDismiss = {},
                    onSave = { _, _, _, _, _, _, _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithTag("dictionary_shortcut_input").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun suggestionBar_pwdAndTotpDomainAutocomplete_orderByLastUsedInController() {
        val entries = listOf(
            PersonalDictionaryEntry(
                id = "p_first",
                word = "AlphaOne11",
                shortcut = "pwda",
                folder = SettingsRepository.FOLDER_KATA_SANDI,
                updatedAtMillis = 10L
            ),
            PersonalDictionaryEntry(
                id = "p_second",
                word = "AlphaTwo22",
                shortcut = "pwda",
                folder = SettingsRepository.FOLDER_KATA_SANDI,
                updatedAtMillis = 20L
            ),
            PersonalDictionaryEntry(
                id = "t_ad",
                word = "ad@example.com\nadobe.com",
                shortcut = "mfaadobea",
                folder = SettingsRepository.FOLDER_A2F,
                secretCipher = "cipher-ad",
                updatedAtMillis = 5L
            ),
            PersonalDictionaryEntry(
                id = "t_am",
                word = "am@example.com\namazon.com",
                shortcut = "mfaamazona",
                folder = SettingsRepository.FOLDER_A2F,
                secretCipher = "cipher-am",
                updatedAtMillis = 6L
            ),
            PersonalDictionaryEntry(
                id = "t_ap",
                word = "ap@example.com\napple.com",
                shortcut = "mfaapplea",
                folder = SettingsRepository.FOLDER_A2F,
                secretCipher = "cipher-ap",
                updatedAtMillis = 7L
            )
        )
        var tf by mutableStateOf(TextFieldValue(""))
        val settings = KeyboardSettings()
        val recorded = mutableListOf<Pair<String, Long>>()
        var fakeClock = 1_000L
        val controller = KeyboardController(
            target = TextFieldImeTarget(getValue = { tf }, setValue = { tf = it }),
            decryptSecret = { "JBSWY3DPEHPK3PXP" },
            nowMillis = { fakeClock },
            onRecordSuggestionUsage = { k, ts -> recorded += k to ts }
        )

        // 1. Folder pwd: awal urut terbaru diubah ("…o22" lalu "…e11", 3 karakter akhir sesuai PWD_VISIBLE_TAIL_CHARS)
        "pwda".forEach { controller.onCharacterTap(it.toString(), settings, entries) }
        assertEquals(listOf("…o22", "…e11"), controller.folderSuggestions)
        controller.onFolderWordTap("…e11", settings, entries)
        assertEquals("AlphaOne11", tf.text)
        assertTrue(recorded.any { it.first == DictionaryEngine.usageEntryKey("p_first") })

        // Ketik "pwda" lagi: entri yang terakhir dipakai ("…e11") sekarang muncul paling depan
        tf = TextFieldValue("")
        controller.invalidateLocalWordCache()
        fakeClock += 100L
        "pwda".forEach { controller.onCharacterTap(it.toString(), settings, entries) }
        assertEquals(listOf("…e11", "…o22"), controller.folderSuggestions)

        // 2. Pelengkapan domain totp: awal urut A-Z
        tf = TextFieldValue("")
        controller.invalidateLocalWordCache()
        fakeClock += 100L
        "mfaa".forEach { controller.onCharacterTap(it.toString(), settings, entries) }
        assertEquals(listOf("mfaadobe", "mfaamazon", "mfaapple"), controller.suggestions)

        // Tap "mfaapple": berikutnya muncul paling depan saat mengetik "mfaa"
        controller.onSuggestionTap("mfaapple", settings, entries)
        assertEquals("mfaapple", tf.text)
        assertTrue(recorded.any { it.first == DictionaryEngine.usageDomainKey("mfaapple") })

        tf = TextFieldValue("")
        controller.invalidateLocalWordCache()
        fakeClock += 100L
        "mfaa".forEach { controller.onCharacterTap(it.toString(), settings, entries) }
        assertEquals(listOf("mfaapple", "mfaadobe", "mfaamazon"), controller.suggestions)

        // Tap chip A2F setelah mengetik "mfaamazon" juga menggeser amazon ke paling depan
        tf = TextFieldValue("")
        controller.invalidateLocalWordCache()
        fakeClock += 100L
        "mfaamazon".forEach { controller.onCharacterTap(it.toString(), settings, entries) }
        val amazonChip = controller.a2fChips.single()
        controller.onA2fChipTap(amazonChip, entries)

        tf = TextFieldValue("")
        controller.invalidateLocalWordCache()
        fakeClock += 100L
        "mfaa".forEach { controller.onCharacterTap(it.toString(), settings, entries) }
        assertEquals(listOf("mfaamazon", "mfaapple", "mfaadobe"), controller.suggestions)
    }

    @Test
    fun legacyTotpTriggerAndFolderAliasAreRejected() {
        val entries = listOf(
            PersonalDictionaryEntry(
                id = "m1",
                word = "budi@gmail.com\ngoogle.com",
                shortcut = "mfagoogleb",
                folder = SettingsRepository.FOLDER_A2F,
                secretCipher = "cipher",
                updatedAtMillis = 100L
            )
        )
        assertEquals(listOf("mfagoogle"), DictionaryEngine.getSuggestions("mfag", "", entries).suggestions)
        assertTrue(DictionaryEngine.getSuggestions("totpg", "", entries).suggestions.isEmpty())
        assertEquals(listOf("m1"), DictionaryEngine.findA2fEntries("mfagoogleb", entries).map { it.id })
        assertTrue(DictionaryEngine.findA2fEntries("totpgoogleb", entries).isEmpty())
        assertEquals("totp", SettingsRepository.normalizeFolderPath("totp"))
        assertEquals("mfa", SettingsRepository.normalizeFolderPath("mfa"))
    }
}
