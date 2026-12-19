package runee.`fun`.keyboard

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
        val totpIdx = SettingsRepository.PRIMARY_FOLDERS.indexOf(SettingsRepository.FOLDER_A2F)
        val envIdx = SettingsRepository.PRIMARY_FOLDERS.indexOf(SettingsRepository.FOLDER_ENV)
        val tmpIdx = SettingsRepository.PRIMARY_FOLDERS.indexOf(SettingsRepository.FOLDER_SAMPAH)
        assertTrue(totpIdx >= 0)
        assertEquals(totpIdx + 1, envIdx)
        assertEquals(envIdx + 1, tmpIdx)
        assertFalse(SettingsRepository.FOLDER_ENV in SettingsRepository.SUBFOLDER_PARENTS)
        assertFalse(SettingsRepository.FOLDER_ENV in SettingsRepository.OPEN_FIELD_FOLDERS)
        assertFalse(SettingsRepository.isShortcutLockedFolder(SettingsRepository.FOLDER_ENV))
        assertNullOrEmptySubfolderPath()
    }

    private fun assertNullOrEmptySubfolderPath() {
        assertEquals(null, SettingsRepository.splitSubfolderPath("env/Prod"))
        assertEquals("", SettingsRepository.subfolderPath(SettingsRepository.FOLDER_ENV, "Prod"))
    }

    @Test
    fun envRepository_savesAnyTextAndManualShortcut_andLocksEdits() = runTest {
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
        val apiEntry = entries.first { it.word.startsWith("API_KEY") }
        assertEquals(SettingsRepository.FOLDER_ENV, apiEntry.folder)
        assertEquals("", apiEntry.subfolder)
        assertEquals("", apiEntry.shortcut)

        val urlEntry = entries.first { it.word.startsWith("https://") }
        assertEquals("https://api.example.com/v1?k=123", urlEntry.word)
        assertEquals("apiurl", urlEntry.shortcut)

        // Isi entri env tetap terkunci, tetapi pintasannya dapat diubah kapanpun.
        try {
            repo.upsertDictionaryEntry(
                word = "API_KEY=edited",
                shortcut = "",
                language = "id-ID",
                existingId = apiEntry.id,
                folder = SettingsRepository.FOLDER_ENV
            )
            fail("Isi entri folder env yang sudah tersimpan seharusnya terkunci")
        } catch (_: IllegalArgumentException) {
        }
        repo.upsertDictionaryEntry(
            word = apiEntry.word,
            shortcut = "apikey2",
            language = "id-ID",
            existingId = apiEntry.id,
            folder = SettingsRepository.FOLDER_ENV
        )
        val updatedApi = repo.dictionaryFlow.first().first { it.id == apiEntry.id }
        assertEquals("API_KEY=sk-live-secret-999", updatedApi.word)
        assertEquals("apikey2", updatedApi.shortcut)
    }

    // Dialog berisi OutlinedTextField multiline + verticalScroll gagal di LEGACY (robolectric#8460).
    @Test
    @LooperMode(LooperMode.Mode.PAUSED)
    fun envDialog_showsEditableShortcutForNewEntry_andSaves() {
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
        composeRule.onNodeWithTag("dictionary_shortcut_input").assertIsEnabled()
        composeRule.onNodeWithTag("dictionary_word_input").performScrollTo().performTextInput("DB_PASSWORD=supersecret")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dictionary_shortcut_input").performScrollTo().performTextInput("dbpass")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("save_dictionary_button").performClick()
        composeRule.waitForIdle()
        assertEquals("DB_PASSWORD=supersecret", savedWord)
        assertEquals("dbpass", savedShortcut)
    }

    @Test
    @LooperMode(LooperMode.Mode.PAUSED)
    fun envDialog_locksWordAfterSaved_whileShortcutRemainsEditable() {
        val savedEnv = PersonalDictionaryEntry(
            id = "e1",
            word = "DB_PASSWORD=supersecret",
            shortcut = "dbpass",
            folder = SettingsRepository.FOLDER_ENV,
            updatedAtMillis = 100L
        )
        var savedShortcut = ""
        composeRule.setContent {
            KeyboardTheme(darkTheme = false) {
                DictionaryEntryDialog(
                    initialEntry = savedEnv,
                    defaultFolderPath = SettingsRepository.FOLDER_ENV,
                    isA2f = false,
                    onDismiss = {},
                    onSave = { _, shortcut, _, _, _, _, _, _, _ -> savedShortcut = shortcut }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dictionary_word_input").assertIsNotEnabled()
        composeRule.onNodeWithTag("dictionary_shortcut_input").assertIsEnabled()
        composeRule.onNodeWithTag("dictionary_shortcut_input").assertTextContains("dbpass")
        composeRule.onNodeWithTag("save_dictionary_button").assertIsEnabled()
        composeRule.onNodeWithTag("dictionary_shortcut_input").performScrollTo().performTextClearance()
        composeRule.onNodeWithTag("dictionary_shortcut_input").performTextInput("dbpass2")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("save_dictionary_button").performClick()
        composeRule.waitForIdle()
        assertEquals("dbpass2", savedShortcut)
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
    fun envSuggestions_showFirstFiveCodePoints_triggerByEnvAndPrefix_andInsertFullTextWithoutSpace() {
        val entries = listOf(
            PersonalDictionaryEntry(id = "1", word = "STRIPE_KEY=sk_test_12345", shortcut = "envs", folder = "env", updatedAtMillis = 10L),
            PersonalDictionaryEntry(id = "2", word = "API_KEY=alpha_12345", shortcut = "enva", folder = "env", updatedAtMillis = 20L),
            PersonalDictionaryEntry(id = "3", word = "🔑🔥🚀🔒💎SECRET", shortcut = "env🔑", folder = "env", updatedAtMillis = 30L)
        )

        // "env" menampilkan semua entri env secara alfabetis dengan label hanya 5 code point pertama
        val allEnv = DictionaryEngine.findFolderEntryChoices("env", entries)
        assertEquals(listOf("API_K", "STRIP", "🔑🔥🚀🔒💎"), allEnv.map { it.word })
        assertEquals(
            listOf("API_KEY=alpha_12345", "STRIPE_KEY=sk_test_12345", "🔑🔥🚀🔒💎SECRET"),
            allEnv.map { it.insertText }
        )

        // "env" + 1 karakter pertama menyaring entri env yang karakter pertamanya cocok
        val envA = DictionaryEngine.findFolderEntryChoices("enva", entries)
        assertEquals(listOf("API_K"), envA.map { it.word })
        assertEquals(listOf("API_KEY=alpha_12345"), envA.map { it.insertText })
        assertTrue(DictionaryEngine.findFolderEntryChoices("envz", entries).isEmpty())

        // Pemicu awalan 3 huruf di bilah saran menampilkan 5 huruf awal dan menyisipkan teks penuh tanpa spasi
        var tf = TextFieldValue("")
        val settings = KeyboardSettings()
        val controller = KeyboardController(TextFieldImeTarget(getValue = { tf }, setValue = { tf = it }))
        "str".forEach { controller.onCharacterTap(it.toString(), settings, entries) }
        assertEquals(listOf("STRIP"), controller.suggestions)
        controller.onSuggestionTap("STRIP", settings, entries)
        assertEquals("STRIPE_KEY=sk_test_12345", tf.text)

        // Pintasan "enva" lewat controller mengisi folderSuggestions lalu tap menyisipkan teks penuh
        tf = TextFieldValue("")
        controller.invalidateLocalWordCache()
        "enva".forEach { controller.onCharacterTap(it.toString(), settings, entries) }
        assertEquals(listOf("API_K"), controller.folderSuggestions)
        controller.onFolderWordTap("API_K", settings, entries)
        assertEquals("API_KEY=alpha_12345", tf.text)

        // Pintasan manual (prefiks >=3 huruf & persis) pada entri env menampilkan 5 code point awal dan menyisipkan teks penuh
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
                shortcut = "totpapplea",
                folder = SettingsRepository.FOLDER_A2F,
                secretCipher = "cipher-ap",
                updatedAtMillis = 5L
            ),
            PersonalDictionaryEntry(
                id = "t_ad",
                word = "ad@example.com\nadobe.com",
                shortcut = "totpadobea",
                folder = SettingsRepository.FOLDER_A2F,
                secretCipher = "cipher-ad",
                updatedAtMillis = 8L
            ),
            PersonalDictionaryEntry(
                id = "t_ms",
                word = "ms@example.com\nmicrosoft.com",
                shortcut = "totpmicrosoftm",
                folder = SettingsRepository.FOLDER_A2F,
                secretCipher = "cipher-ms",
                updatedAtMillis = 10L
            ),
            PersonalDictionaryEntry(
                id = "t_fb",
                word = "fb@example.com\nfacebook.com",
                shortcut = "totpfacebookf",
                folder = SettingsRepository.FOLDER_A2F,
                secretCipher = "cipher-fb",
                updatedAtMillis = 20L
            ),
            PersonalDictionaryEntry(
                id = "t_gg",
                word = "gg@example.com\ngoogle.com",
                shortcut = "totpgoogleg",
                folder = SettingsRepository.FOLDER_A2F,
                secretCipher = "cipher-gg",
                updatedAtMillis = 30L
            ),
            PersonalDictionaryEntry(
                id = "t_noseed",
                word = "empty@example.com\namazon.com",
                shortcut = "totpamazone",
                folder = SettingsRepository.FOLDER_A2F,
                secretCipher = "",
                updatedAtMillis = 40L
            )
        )

        // "to", "tot", "totp", dan angka setelah "totp" belum memunculkan pelengkapan domain TOTP.
        assertTrue(DictionaryEngine.getSuggestions("to", "", entries).suggestions.isEmpty())
        assertTrue(DictionaryEngine.getSuggestions("tot", "", entries).suggestions.isEmpty())
        assertTrue(DictionaryEngine.getSuggestions("totp", "", entries).suggestions.isEmpty())
        assertTrue(DictionaryEngine.getSuggestions("totp1", "", entries).suggestions.isEmpty())

        // Hanya setelah mengetik totp + huruf a-z (mis. "totpa"), domain aktif berawalan huruf itu muncul A-Z.
        assertEquals(
            listOf("totpadobe", "totpapple"),
            DictionaryEngine.getSuggestions("totpa", "", entries).suggestions
        )
        assertEquals(
            listOf("totpgoogle"),
            DictionaryEngine.getSuggestions("totpg", "", entries).suggestions
        )

        // Tap "totpgoogle" lewat KeyboardController: sisip tanpa spasi dan langsung aktifkan A2fChipsRow
        var tf = TextFieldValue("")
        val settings = KeyboardSettings()
        val controller = KeyboardController(
            target = TextFieldImeTarget(getValue = { tf }, setValue = { tf = it }),
            decryptSecret = { "JBSWY3DPEHPK3PXP" }
        )
        "totp".forEach { controller.onCharacterTap(it.toString(), settings, entries) }
        assertTrue(controller.suggestions.isEmpty())
        controller.onCharacterTap("g", settings, entries)
        assertEquals(listOf("totpgoogle"), controller.suggestions)

        controller.onSuggestionTap("totpgoogle", settings, entries)
        assertEquals("totpgoogle", tf.text)
        assertTrue("Tapping totpgoogle must immediately activate A2fChipsRow", controller.isA2fActive)
        assertEquals(1, controller.a2fChips.size)
        assertEquals(6, controller.a2fChips.first().code.length)

        // Tap chip kode A2F mengganti "totpgoogle" dengan kode 6 digit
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
                shortcut = "totpgooglez",
                folder = SettingsRepository.FOLDER_A2F,
                secretCipher = "cipher-zara",
                updatedAtMillis = 300L
            ),
            PersonalDictionaryEntry(
                id = "t_budi",
                word = "Budi@google.com\ngoogle.com",
                shortcut = "totpgoogleb",
                folder = SettingsRepository.FOLDER_A2F,
                secretCipher = "cipher-budi",
                updatedAtMillis = 200L
            ),
            PersonalDictionaryEntry(
                id = "t_admin",
                word = "admin@google.com\ngoogle.com",
                shortcut = "totpgooglea",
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
        "totpgoogle".forEach { controller.onCharacterTap(it.toString(), settings, entries) }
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
        composeRule.onNodeWithTag("dictionary_word_input").performScrollTo().performTextInput("SECRET_TOKEN=xyz123")
        composeRule.onNodeWithTag("dictionary_shortcut_input").performScrollTo().performTextInput("tok")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("save_dictionary_button").performClick()
        composeRule.waitForIdle()
        assertEquals("SECRET_TOKEN=xyz123", savedWord)
        assertEquals("tok", savedShortcut)
    }

    @Test
    @LooperMode(LooperMode.Mode.PAUSED)
    fun envShortcut_remainsEditableWhenSavedWhileWordLocked() {
        val savedEnv = PersonalDictionaryEntry(
            id = "e_saved",
            word = "SECRET_TOKEN=xyz123",
            shortcut = "tok",
            folder = SettingsRepository.FOLDER_ENV,
            updatedAtMillis = 100L
        )
        var updatedShortcut = ""
        composeRule.setContent {
            KeyboardTheme(darkTheme = false) {
                DictionaryEntryDialog(
                    initialEntry = savedEnv,
                    defaultFolderPath = SettingsRepository.FOLDER_ENV,
                    isA2f = false,
                    onDismiss = {},
                    onSave = { _, shortcut, _, _, _, _, _, _, _ ->
                        updatedShortcut = shortcut
                    }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dictionary_word_input").assertIsNotEnabled()
        composeRule.onNodeWithTag("dictionary_shortcut_input").assertIsEnabled().performScrollTo().performTextClearance()
        composeRule.onNodeWithTag("dictionary_shortcut_input").performTextInput("token")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("save_dictionary_button").assertIsEnabled().performClick()
        composeRule.waitForIdle()
        assertEquals("token", updatedShortcut)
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
                shortcut = "totpadobea",
                folder = SettingsRepository.FOLDER_A2F,
                secretCipher = "cipher-ad",
                updatedAtMillis = 5L
            ),
            PersonalDictionaryEntry(
                id = "t_am",
                word = "am@example.com\namazon.com",
                shortcut = "totpamazona",
                folder = SettingsRepository.FOLDER_A2F,
                secretCipher = "cipher-am",
                updatedAtMillis = 6L
            ),
            PersonalDictionaryEntry(
                id = "t_ap",
                word = "ap@example.com\napple.com",
                shortcut = "totpapplea",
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
        "totpa".forEach { controller.onCharacterTap(it.toString(), settings, entries) }
        assertEquals(listOf("totpadobe", "totpamazon", "totpapple"), controller.suggestions)

        // Tap "totpapple": berikutnya muncul paling depan saat mengetik "totpa"
        controller.onSuggestionTap("totpapple", settings, entries)
        assertEquals("totpapple", tf.text)
        assertTrue(recorded.any { it.first == DictionaryEngine.usageDomainKey("totpapple") })

        tf = TextFieldValue("")
        controller.invalidateLocalWordCache()
        fakeClock += 100L
        "totpa".forEach { controller.onCharacterTap(it.toString(), settings, entries) }
        assertEquals(listOf("totpapple", "totpadobe", "totpamazon"), controller.suggestions)

        // Tap chip A2F setelah mengetik "totpamazon" juga menggeser amazon ke paling depan
        tf = TextFieldValue("")
        controller.invalidateLocalWordCache()
        fakeClock += 100L
        "totpamazon".forEach { controller.onCharacterTap(it.toString(), settings, entries) }
        val amazonChip = controller.a2fChips.single()
        controller.onA2fChipTap(amazonChip, entries)

        tf = TextFieldValue("")
        controller.invalidateLocalWordCache()
        fakeClock += 100L
        "totpa".forEach { controller.onCharacterTap(it.toString(), settings, entries) }
        assertEquals(listOf("totpamazon", "totpapple", "totpadobe"), controller.suggestions)
    }
}
