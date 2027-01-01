package runee.`fun`.keyboard

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import kotlin.math.abs
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import runee.`fun`.keyboard.data.DictionaryEngine
import runee.`fun`.keyboard.data.FontStyleConverter
import runee.`fun`.keyboard.data.PasswordGenerator
import runee.`fun`.keyboard.data.SettingsRepository
import runee.`fun`.keyboard.ime.KeyboardController
import runee.`fun`.keyboard.ime.KeyboardView
import runee.`fun`.keyboard.ime.TextFieldImeTarget
import runee.`fun`.keyboard.model.KeyboardLanguage
import runee.`fun`.keyboard.model.KeyboardSettings
import runee.`fun`.keyboard.model.PersonalDictionaryEntry
import runee.`fun`.keyboard.ui.screens.DictionaryEntryDialog
import runee.`fun`.keyboard.ui.screens.DictionaryScreen
import runee.`fun`.keyboard.ui.theme.KeyboardTheme

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@LooperMode(LooperMode.Mode.LEGACY)
class AuditRegressionTest {

    @get:Rule
    val composeRule = createComposeRule()

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private fun TestScope.newRepository(): SettingsRepository {
        val dir = temporaryFolder.newFolder()
        val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            dir.resolve("dictionary.preferences_pb")
        }
        return SettingsRepository(dataStore)
    }

    @Test
    fun fontStyleConverter_keepsHyphenAndHashWhenReseedingWord() {
        assertEquals(10 to "mfamy-bank", FontStyleConverter.extractCurrentWordRawAndPlain("halo mfamy-bank"))
        assertEquals(6 to "topic#", FontStyleConverter.extractCurrentWordRawAndPlain("lihat topic#"))

        val entries = listOf(
            PersonalDictionaryEntry(
                id = "a1",
                word = "budi@x.com\nmy-bank.com",
                shortcut = "mfamy-bankb",
                folder = SettingsRepository.FOLDER_A2F,
                secretCipher = "cipher-bank",
                updatedAtMillis = 10L
            )
        )
        var tf = TextFieldValue("")
        val settings = KeyboardSettings()
        val controller = KeyboardController(
            target = TextFieldImeTarget(getValue = { tf }, setValue = { tf = it }),
            decryptSecret = { "JBSWY3DPEHPK3PXP" }
        )
        "mfam".forEach { controller.onCharacterTap(it.toString(), settings, entries) }
        assertEquals(listOf("mfamy-bank"), controller.suggestions)

        controller.onSuggestionTap("mfamy-bank", settings, entries)
        assertEquals("mfamy-bank", tf.text)
        assertTrue("Hyphenated domain shortcut must activate A2fChipsRow after tap", controller.isA2fActive)
        assertEquals(1, controller.a2fChips.size)
    }

    @Test
    fun cursorJumpAndTrackpadClearStaleSuggestionsAndA2fChips() {
        val entries = listOf(
            PersonalDictionaryEntry(
                id = "a1",
                word = "budi@google.com\ngoogle.com",
                shortcut = "mfagoogleb",
                folder = SettingsRepository.FOLDER_A2F,
                secretCipher = "cipher-g",
                updatedAtMillis = 10L
            ),
            PersonalDictionaryEntry(
                id = "p1",
                word = "AlphaPass!23",
                shortcut = "pwda",
                folder = SettingsRepository.FOLDER_KATA_SANDI,
                updatedAtMillis = 10L
            )
        )
        var tf = TextFieldValue("catatan ")
        val settings = KeyboardSettings()
        val controller = KeyboardController(
            target = TextFieldImeTarget(getValue = { tf }, setValue = { tf = it }),
            decryptSecret = { "JBSWY3DPEHPK3PXP" }
        )

        "mfagoogle".forEach { controller.onCharacterTap(it.toString(), settings, entries) }
        assertTrue(controller.isA2fActive)
        assertEquals(1, controller.a2fChips.size)

        controller.onSpacebarTrackpadStep(-3)
        assertFalse(controller.isA2fActive)
        assertTrue(controller.a2fChips.isEmpty())
        assertTrue(controller.suggestions.isEmpty())
        assertTrue(controller.folderSuggestions.isEmpty())

        tf = TextFieldValue("catatan ", TextRange("catatan ".length))
        controller.invalidateLocalWordCache()
        "pwda".forEach { controller.onCharacterTap(it.toString(), settings, entries) }
        assertEquals(1, controller.folderSuggestions.size)

        controller.onSelectionUpdatedFromIme(hasSelection = true, externalJump = true)
        assertTrue(controller.folderSuggestions.isEmpty())
        assertTrue(controller.suggestions.isEmpty())
        assertFalse(controller.isA2fActive)
    }

    @Test
    fun trashedEntriesDoNotBlockEmailTriggersShortcutsOrA2fTap() {
        val trashedEmailBlocker = PersonalDictionaryEntry(
            id = "t_ema",
            word = "sampah",
            shortcut = "ema",
            folder = SettingsRepository.FOLDER_SAMPAH,
            trashedFrom = "Custom",
            updatedAtMillis = 10L
        )
        val activeA2f = PersonalDictionaryEntry(
            id = "a_active",
            word = "andi@google.com\ngoogle.com",
            shortcut = "mfagooglea",
            folder = SettingsRepository.FOLDER_A2F,
            secretCipher = "cipher-a",
            updatedAtMillis = 20L
        )
        val trashedA2f = PersonalDictionaryEntry(
            id = "a_trash",
            word = "trash@google.com\ngoogle.com",
            shortcut = "mfagooglet",
            folder = SettingsRepository.FOLDER_SAMPAH,
            trashedFrom = SettingsRepository.FOLDER_A2F,
            secretCipher = "cipher-t",
            updatedAtMillis = 20L
        )

        val emailChoices = DictionaryEngine.findPagedShortcutChoices("ema", listOf(trashedEmailBlocker, activeA2f))
        assertEquals(listOf("andi@google.com"), emailChoices.map { it.word })

        val trashedDotShortcut = PersonalDictionaryEntry(
            id = "t_dot",
            word = "sampah",
            shortcut = "a.bol",
            folder = SettingsRepository.FOLDER_SAMPAH,
            trashedFrom = "Custom",
            updatedAtMillis = 10L
        )
        val activeBola = PersonalDictionaryEntry(
            id = "w_bola",
            word = "bola",
            shortcut = "",
            folder = "Custom",
            updatedAtMillis = 20L
        )
        var tf = TextFieldValue("")
        val settings = KeyboardSettings()
        val controller = KeyboardController(
            target = TextFieldImeTarget(getValue = { tf }, setValue = { tf = it }),
            decryptSecret = { "JBSWY3DPEHPK3PXP" }
        )
        "mfagoogle".forEach { controller.onCharacterTap(it.toString(), settings, listOf(activeA2f)) }
        val chip = controller.a2fChips.single()
        val beforeTap = tf.text
        controller.onA2fChipTap(chip, listOf(trashedA2f.copy(id = chip.entryId)))
        assertEquals(beforeTap, tf.text)

        tf = TextFieldValue("")
        controller.invalidateLocalWordCache()
        // Trashed dot shortcut must not attach '.' into active word token
        val dotEntries = listOf(trashedDotShortcut, activeBola)
        "a.bol".forEach { controller.onCharacterTap(it.toString(), settings, dotEntries) }
        assertEquals("a.bol", tf.text)
        assertEquals(listOf("bola"), controller.suggestions)
    }

    @Test
    fun snipTriggersNotShadowedByEarlierCustomEntryWithSameFirstLine() {
        val entries = listOf(
            PersonalDictionaryEntry(
                id = "c1",
                word = "Di rumah",
                shortcut = "",
                folder = "Catatan",
                updatedAtMillis = 10L
            ),
            PersonalDictionaryEntry(
                id = "s1",
                word = "Di rumah\nLantai 2",
                shortcut = "",
                folder = SettingsRepository.FOLDER_BALASAN_CEPAT,
                updatedAtMillis = 20L
            )
        )
        assertTrue(DictionaryEngine.hasSnipTriggerPrefix("di ", entries))
    }

    @Test
    fun settingsRepository_guardsFolderRenameNumEditGeneratedSubfolderCaseAndNoopRestore() = runTest {
        val repo = newRepository()

        // Rename custom folder into primary folder must be rejected
        repo.createFolder("Kerja")
        repo.upsertDictionaryEntry("Catatan kerja", "ck", KeyboardLanguage.INDONESIAN.code, folder = "Kerja")
        repo.renameFolder("Kerja", "mfa")
        assertTrue("Kerja" in repo.foldersFlow.first())
        assertEquals("Kerja", repo.dictionaryFlow.first().single { SettingsRepository.secretValueOf(it) == "Catatan kerja" }.folder)

        // Generated passwords go to permanent length subfolders (8, 12, 24) and preserve a single folder path
        val (saved1, skipped1) = repo.upsertGeneratedPasswords(listOf("kSecretPw!1"), "pwd/12", KeyboardLanguage.INDONESIAN.code)
        assertEquals(1, saved1)
        assertEquals(0, skipped1)
        val (saved2, skipped2) = repo.upsertGeneratedPasswords(listOf("KAnotherOne!", "LAnotherTwo!"), "pwd/12", KeyboardLanguage.INDONESIAN.code)
        assertEquals(1, saved2)
        assertEquals(1, skipped2)
        val pwdEntries = repo.dictionaryFlow.first().filter { it.folder == SettingsRepository.FOLDER_KATA_SANDI }
        assertTrue(pwdEntries.all { it.subfolder == "12" })
        assertEquals(1, repo.foldersFlow.first().count { it.equals("pwd/12", ignoreCase = true) })

        // Restoring non-existent IDs must not flip pendingChanges
        val snap = repo.mergeDeviceBackup(null)
        repo.markDeviceBackupSynced(snap, 100L, "ok")
        assertFalse(repo.getCurrentSyncLocalState().pendingChanges)
        repo.restoreFromTrash(setOf("does_not_exist"))
        assertFalse(repo.getCurrentSyncLocalState().pendingChanges)
    }

    @Test
    @LooperMode(LooperMode.Mode.PAUSED)
    fun dictionaryEntryDialog_trashedA2fEntryDisplaysA2fFieldsReadOnly() {
        val trashedA2f = PersonalDictionaryEntry(
            id = "t_a2f",
            word = "user@example.com\nexample.com",
            shortcut = "mfaexampleu",
            folder = SettingsRepository.FOLDER_SAMPAH,
            trashedFrom = SettingsRepository.FOLDER_A2F,
            identity = "Catatan",
            updatedAtMillis = 50L
        )
        composeRule.setContent {
            KeyboardTheme(darkTheme = false) {
                DictionaryEntryDialog(
                    initialEntry = trashedA2f,
                    defaultFolderPath = SettingsRepository.FOLDER_SAMPAH,
                    isA2f = false,
                    onDismiss = {},
                    onSave = { _, _, _, _, _, _, _, _, _ -> },
                    onRestore = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("a2f_website_input").assertIsDisplayed()
        composeRule.onNodeWithTag("a2f_email_input").assertIsDisplayed()
        composeRule.onNodeWithTag("restore_dictionary_button").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("dictionary_word_input").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun a2fChips_lazyDecryptsOnlyVisiblePageAndReusesCacheAcrossPages() {
        val entries = ('a'..'g').mapIndexed { index, ch ->
            PersonalDictionaryEntry(
                id = "t_$ch",
                word = "$ch@google.com\ngoogle.com",
                shortcut = "mfagoogle$ch",
                folder = SettingsRepository.FOLDER_A2F,
                secretCipher = "cipher-$index",
                updatedAtMillis = (index + 1) * 10L
            )
        }
        val decryptCalls = mutableListOf<String>()
        var clockMillis = 60_000L
        var tf = TextFieldValue("")
        val settings = KeyboardSettings()
        val controller = KeyboardController(
            target = TextFieldImeTarget(getValue = { tf }, setValue = { tf = it }),
            decryptSecret = { cipher ->
                decryptCalls += cipher
                "JBSWY3DPEHPK3PXP"
            },
            nowMillis = { clockMillis }
        )

        "mfagoogle".forEach { controller.onCharacterTap(it.toString(), settings, entries) }
        assertTrue(controller.isA2fActive)
        assertEquals(7, controller.a2fChips.size)
        // Hanya halaman 0 (indeks 0..2) yang didekripsi saat awal muncul.
        assertEquals(listOf("cipher-0", "cipher-1", "cipher-2"), decryptCalls)
        // Preload halaman non-sebelahan (halaman 2 saat aktif di halaman 0) harus ditolak.
        controller.onA2fPagesVisible(activePage = 0, preloadPage = 2)
        assertEquals(listOf("cipher-0", "cipher-1", "cipher-2"), decryptCalls)
        assertTrue(controller.a2fChips.take(3).all { it.code.length == 6 })
        assertTrue(controller.a2fChips.drop(3).all { it.code.isEmpty() })

        // Geser ke halaman 1: hanya indeks 3..5 yang didekripsi; halaman 2 tetap belum disentuh.
        controller.onA2fPagesVisible(activePage = 1)
        assertEquals(
            listOf("cipher-0", "cipher-1", "cipher-2", "cipher-3", "cipher-4", "cipher-5"),
            decryptCalls
        )
        assertTrue(controller.a2fChips.subList(3, 6).all { it.code.length == 6 })
        assertEquals("", controller.a2fChips[6].code)

        // Kembali ke halaman 0 di jendela 30 detik yang sama: pakai cache, nol dekripsi baru.
        controller.onA2fPagesVisible(activePage = 0)
        assertEquals(6, decryptCalls.size)

        // Pindah ke halaman 2 lalu masuk jendela 30 detik baru: refresh hanya mendekripsi halaman aktif (2).
        controller.onA2fPagesVisible(activePage = 2)
        assertEquals(7, decryptCalls.size)
        assertEquals("cipher-6", decryptCalls.last())
        assertTrue(controller.a2fChips[6].code.length == 6)

        clockMillis += 30_000L
        controller.refreshA2fCode()
        assertEquals(8, decryptCalls.size)
        assertEquals("cipher-6", decryptCalls.last())
        assertTrue(controller.a2fChips[6].code.length == 6)
        assertTrue(controller.a2fChips.take(6).all { it.code.isEmpty() })
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun a2fChipsRow_swipeLoadsNextPageLazilyAndHandlesDecryptFailureSafely() {
        val entries = ('a'..'i').mapIndexed { index, ch ->
            PersonalDictionaryEntry(
                id = "t_$ch",
                word = "$ch@google.com\ngoogle.com",
                shortcut = "mfagoogle$ch",
                folder = SettingsRepository.FOLDER_A2F,
                secretCipher = "cipher-$index",
                updatedAtMillis = (index + 1) * 10L
            )
        }
        val decryptCalls = mutableListOf<String>()
        var tf by mutableStateOf(TextFieldValue(""))
        val settings = KeyboardSettings()
        val controller = KeyboardController(
            target = TextFieldImeTarget(getValue = { tf }, setValue = { tf = it }),
            decryptSecret = { cipher ->
                decryptCalls += cipher
                if (cipher == "cipher-4") null else "JBSWY3DPEHPK3PXP"
            },
            nowMillis = { 59_000L }
        )

        "mfagoogle".forEach { controller.onCharacterTap(it.toString(), settings, entries) }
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

        // Awalnya hanya halaman 0 yang didekripsi.
        assertEquals(setOf("cipher-0", "cipher-1", "cipher-2"), decryptCalls.toSet())
        composeRule.onNodeWithText("a@google.com").assertIsDisplayed()

        // Geser kiri ke halaman 1: halaman 1 didekripsi, halaman 2 (g..i) belum didekripsi.
        composeRule.onNodeWithTag("paged_suggestions").performTouchInput { swipeLeft(durationMillis = 80) }
        composeRule.waitForIdle()

        assertTrue(decryptCalls.containsAll(listOf("cipher-3", "cipher-4", "cipher-5")))
        assertFalse(
            "Halaman 2 tidak boleh didekripsi saat baru geser ke halaman 1; decryptCalls=$decryptCalls",
            decryptCalls.any { it in setOf("cipher-6", "cipher-7", "cipher-8") }
        )
        composeRule.onNodeWithText("d@google.com").assertIsDisplayed()
        assertEquals(KeyboardController.A2F_UNAVAILABLE_CODE, controller.a2fChips[4].code)

        // Geser kiri lagi ke halaman 2: barulah halaman 2 didekripsi secara lazy.
        composeRule.onNodeWithTag("paged_suggestions").performTouchInput { swipeLeft(durationMillis = 80) }
        composeRule.waitForIdle()

        assertTrue(decryptCalls.containsAll(listOf("cipher-6", "cipher-7", "cipher-8")))
        composeRule.onNodeWithText("g@google.com").assertIsDisplayed()
    }

    @Test
    fun envNoFolderTrigger_withoutManualShortcut_noSuggestion() {
        val entryWithoutShortcut = PersonalDictionaryEntry(
            id = "e_auto",
            word = "API_KEY=prod_secret_999",
            shortcut = "",
            folder = SettingsRepository.FOLDER_ENV,
            updatedAtMillis = 10L
        )
        // Folder env tidak punya pemicu nama folder; tanpa pintasan manual tidak ada saran.
        assertTrue(DictionaryEngine.getSuggestions("env", "", listOf(entryWithoutShortcut)).suggestions.isEmpty())
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun suggestionChipsRow_pagesWhenMoreThanThreeSuggestionsAndSwipeShowsRemaining() {
        val entries = listOf(
            PersonalDictionaryEntry(id = "p1", word = "katalog", updatedAtMillis = 10L),
            PersonalDictionaryEntry(id = "p2", word = "kategori", updatedAtMillis = 20L),
            PersonalDictionaryEntry(id = "p3", word = "katak", updatedAtMillis = 30L),
            PersonalDictionaryEntry(id = "p4", word = "katup", updatedAtMillis = 40L),
            PersonalDictionaryEntry(id = "p5", word = "katun", updatedAtMillis = 50L)
        )
        var tf by mutableStateOf(TextFieldValue(""))
        val settings = KeyboardSettings()
        val controller = KeyboardController(
            target = TextFieldImeTarget(getValue = { tf }, setValue = { tf = it })
        )

        "ka".forEach { controller.onCharacterTap(it.toString(), settings, entries) }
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

        // Saat saran <= 3, belum memakai pager geser maupun petunjuk animasi tepi
        assertTrue(composeRule.onAllNodesWithTag("paged_suggestions").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("suggestion_pager_hint_next").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("suggestion_pager_hint_prev").fetchSemanticsNodes().isEmpty())

        // Ketik huruf ke-3 ('t') -> muncul 5 saran terurut A-Z di dalam pager geser
        controller.onCharacterTap("t", settings, entries)
        composeRule.waitForIdle()

        assertEquals(listOf("katak", "katalog", "kategori", "katun", "katup"), controller.suggestions)
        composeRule.onNodeWithTag("paged_suggestions").assertIsDisplayed()
        composeRule.onNodeWithTag("suggestion_pager_hint_next").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("suggestion_pager_hint_prev").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("suggestion_divider_1").assertIsDisplayed()
        composeRule.onNodeWithTag("suggestion_divider_2").assertIsDisplayed()
        composeRule.onNodeWithText("katak").assertIsDisplayed()
        composeRule.onNodeWithText("katalog").assertIsDisplayed()
        composeRule.onNodeWithText("kategori").assertIsDisplayed()

        // Geser kiri ke halaman berikutnya untuk melihat saran ke-4 dan ke-5
        composeRule.onNodeWithTag("paged_suggestions").performTouchInput { swipeLeft(durationMillis = 80) }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("katun").assertIsDisplayed()
        composeRule.onNodeWithText("katup").assertIsDisplayed()
        composeRule.onNodeWithTag("suggestion_pager_hint_prev").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("suggestion_pager_hint_next").fetchSemanticsNodes().isEmpty())

        // Ketuk saran dari halaman kedua tetap menyisipkan kata yang benar
        composeRule.onNodeWithText("katup").performClick()
        assertEquals("katup", tf.text)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun qwertyAndSymbolsRow3_leftAndRightKeysAreSymmetrical() {
        var tf by mutableStateOf(TextFieldValue(""))
        val settings = KeyboardSettings()
        val controller = KeyboardController(
            target = TextFieldImeTarget(getValue = { tf }, setValue = { tf = it })
        )

        composeRule.setContent {
            KeyboardTheme(darkTheme = false) {
                KeyboardView(
                    controller = controller,
                    settings = settings,
                    personalEntries = emptyList(),
                    clipboardItems = emptyList(),
                    onPasteClipboard = {},
                    onCopySelectionToClipboard = {}
                )
            }
        }
        composeRule.waitForIdle()

        val shiftBounds = composeRule.onNodeWithTag("key_shift").fetchSemanticsNode().boundsInRoot
        val backspaceBounds = composeRule.onNodeWithTag("key_backspace").fetchSemanticsNode().boundsInRoot
        val qBounds = composeRule.onNodeWithTag("key_q").fetchSemanticsNode().boundsInRoot
        val zBounds = composeRule.onNodeWithTag("key_z").fetchSemanticsNode().boundsInRoot
        // Toleransi <= 1px: pada mdpi w411dp, Row Compose membagi sisa pembulatan piksel mulai dari indeks 0
        // (Shift 55px vs Backspace 54px, selisih 1px walau bobot keduanya sama-sama 1.45f).
        assertTrue(
            "Expected Shift width (${shiftBounds.width}px) to match Backspace width (${backspaceBounds.width}px) within 1px",
            kotlin.math.abs(shiftBounds.width - backspaceBounds.width) <= 1f
        )
        assertTrue(kotlin.math.abs(shiftBounds.height - qBounds.height) <= 1f)
        assertTrue(shiftBounds.right <= zBounds.left + 1f)

        // Panel simbol baris 3 tetap sejajar 1:1 dan simetris kiri–kanan terhadap QWERTY.
        composeRule.onNodeWithTag("key_symbols").performClick()
        composeRule.waitForIdle()
        val switchBounds = composeRule.onNodeWithTag("symbol_page_switch").fetchSemanticsNode().boundsInRoot
        val symBackspaceBounds = composeRule.onNodeWithTag("key_backspace").fetchSemanticsNode().boundsInRoot
        assertTrue(kotlin.math.abs(switchBounds.left - shiftBounds.left) <= 1f)
        assertTrue(kotlin.math.abs(switchBounds.right - shiftBounds.right) <= 1f)
        assertTrue(kotlin.math.abs(symBackspaceBounds.left - backspaceBounds.left) <= 1f)
        assertTrue(kotlin.math.abs(symBackspaceBounds.right - backspaceBounds.right) <= 1f)
        assertTrue(
            "Expected symbol switch width (${switchBounds.width}px) to match Backspace width (${symBackspaceBounds.width}px) within 1px",
            kotlin.math.abs(switchBounds.width - symBackspaceBounds.width) <= 1f
        )
    }

    @Test
    fun dictionaryScreen_oneClickGeneratorRunsWithoutDialog_andOrdersSubfolders8_12_24() {
        var generateClicks = 0
        composeRule.setContent {
            KeyboardTheme(darkTheme = false) {
                DictionaryScreen(
                    settings = KeyboardSettings(),
                    dictionary = emptyList(),
                    folders = SettingsRepository.PRIMARY_FOLDERS + listOf("pwd/24", "pwd/kerja", "pwd/12"),
                    onUpsertEntry = { _, _, _, _, _, _, _, _, _, _ -> },
                    onGeneratePasswords = { generateClicks++ }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("folder_item_pwd").performClick()
        composeRule.waitForIdle()

        val bounds12 = composeRule.onNodeWithTag("folder_item_pwd_12").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val bounds24 = composeRule.onNodeWithTag("folder_item_pwd_24").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        // Grid ubin folder: urutan baca baris-mayor, 12 sebelum 24
        // (sebaris di kiri, atau baris di atasnya).
        val sameRow = kotlin.math.abs(bounds12.top - bounds24.top) <= 1f
        assertTrue(
            "Expected pwd/12 before pwd/24 in grid reading order, 12=$bounds12 24=$bounds24",
            if (sameRow) bounds12.left < bounds24.left else bounds12.top < bounds24.top
        )

        composeRule.onNodeWithTag("add_generator_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(1, generateClicks)
        assertEquals(0, composeRule.onAllNodesWithTag("generator_save_button").fetchSemanticsNodes().size)
    }

    @Test
    fun dictionaryScreen_tappingPwdEntryDoesNotOpenPopup() {
        val pwdEntry = PersonalDictionaryEntry(
            id = "pwd_manual_1",
            word = "Rahasia!99",
            shortcut = "pwdr",
            folder = SettingsRepository.FOLDER_KATA_SANDI,
            subfolder = "",
            updatedAtMillis = 100L
        )
        composeRule.setContent {
            KeyboardTheme(darkTheme = false) {
                DictionaryScreen(
                    settings = KeyboardSettings(),
                    dictionary = listOf(pwdEntry),
                    folders = SettingsRepository.PRIMARY_FOLDERS,
                    onUpsertEntry = { _, _, _, _, _, _, _, _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("folder_item_pwd").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dictionary_item_pwd_manual_1").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        assertEquals(0, composeRule.onAllNodesWithTag("dictionary_entry_dialog").fetchSemanticsNodes().size)
    }

    @Test
    fun dictionaryScreen_pwdEntryShowsCopyBoxInRightCornerAndCopiesPassword() {
        val pwdEntry = PersonalDictionaryEntry(
            id = "pwd_copy_1",
            word = "Akrt728194!",
            shortcut = "pwda",
            folder = SettingsRepository.FOLDER_KATA_SANDI,
            subfolder = "8",
            updatedAtMillis = 100L
        )
        val snipEntry = PersonalDictionaryEntry(
            id = "snip_nocopy_1",
            word = "Teks cepat biasa",
            shortcut = "",
            folder = SettingsRepository.FOLDER_BALASAN_CEPAT,
            updatedAtMillis = 90L
        )
        composeRule.setContent {
            KeyboardTheme(darkTheme = false) {
                DictionaryScreen(
                    settings = KeyboardSettings(),
                    dictionary = listOf(pwdEntry, snipEntry),
                    folders = SettingsRepository.PRIMARY_FOLDERS + "pwd/8",
                    onUpsertEntry = { _, _, _, _, _, _, _, _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        // Entri snip tidak punya ikon salin pwd
        composeRule.onNodeWithTag("folder_item_snip").performClick()
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodesWithTag("pwd_copy_button_snip_nocopy_1").fetchSemanticsNodes().size)

        // Kembali ke Utama -> masuk pwd -> pwd/8
        composeRule.onNodeWithTag("breadcrumb_root").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("folder_item_pwd").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("folder_item_pwd_8").performClick()
        composeRule.waitForIdle()

        val cardBounds = composeRule.onNodeWithTag("dictionary_item_pwd_copy_1").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val copyNode = composeRule.onNodeWithTag("pwd_copy_button_pwd_copy_1").assertIsDisplayed()
        val copyBounds = copyNode.fetchSemanticsNode().boundsInRoot
        assertTrue(copyBounds.left > (cardBounds.left + cardBounds.right) / 2f)

        copyNode.performClick()
        composeRule.waitForIdle()

        val cm = ApplicationProvider.getApplicationContext<Context>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = cm.primaryClip
        assertEquals("Akrt728194!", clip?.getItemAt(0)?.text?.toString())
        assertTrue(clip?.description?.extras?.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE) == true)
        assertEquals(0, composeRule.onAllNodesWithTag("dictionary_entry_dialog").fetchSemanticsNodes().size)
    }

    @Test
    fun dictionaryScreen_hidesGeneratorWhenAllLengthFoldersComplete_andAllowsManualAddInsidePermanentSubfolder() {
        val fullEntries = PasswordGenerator.LENGTH_OPTIONS.flatMap { len ->
            PasswordGenerator.generateBulk(len).mapIndexed { index, word ->
                PersonalDictionaryEntry(
                    id = "gen_${len}_$index",
                    word = word,
                    shortcut = "pwd${word.first().lowercaseChar()}",
                    folder = SettingsRepository.FOLDER_KATA_SANDI,
                    subfolder = len.toString(),
                    updatedAtMillis = 100L + index
                )
            }
        }
        val foldersState = mutableStateOf(SettingsRepository.PRIMARY_FOLDERS + listOf("pwd/12", "pwd/24"))
        val dictState = mutableStateOf(fullEntries.filter { it.subfolder != "24" })

        composeRule.setContent {
            KeyboardTheme(darkTheme = false) {
                DictionaryScreen(
                    settings = KeyboardSettings(),
                    dictionary = dictState.value,
                    folders = foldersState.value,
                    onUpsertEntry = { _, _, _, _, _, _, _, _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("folder_item_pwd").performClick()
        composeRule.waitForIdle()
        // Saat 24 belum lengkap, tombol generator tampil di kiri + dan tombol tambah subfolder tidak ada di pwd.
        val generatorBounds = composeRule.onNodeWithTag("add_generator_button").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val addBounds = composeRule.onNodeWithTag("add_dictionary_button").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(generatorBounds.right <= addBounds.left + 1f)
        assertEquals(0, composeRule.onAllNodesWithTag("add_subfolder_button").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("folder_rename_pwd_12").fetchSemanticsNodes().size)

        // Setelah 12 dan 24 lengkap, tombol generator disembunyikan; masuk ke pwd/12 masih ada tombol +
        dictState.value = fullEntries
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodesWithTag("add_generator_button").fetchSemanticsNodes().size)

        composeRule.onNodeWithTag("folder_item_pwd_12").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("add_dictionary_button").assertIsDisplayed()
    }

    @Test
    fun dictionaryScreen_twoColumnGridRowsKeepEqualColumnWidthAndHeightAndShowLongTextInPopup() {
        val longNumber = "081234567890123456789012345678901234567890"
        val entries = listOf(
            PersonalDictionaryEntry(
                id = "phrs_short",
                word = "alpha\n",
                shortcut = "frasa",
                folder = SettingsRepository.FOLDER_PHRS,
                updatedAtMillis = 100L
            ),
            PersonalDictionaryEntry(
                id = "phrs_labeled",
                word = "bravo\nLabel sangat panjang sekali untuk memastikan tinggi kartu tetap sejajar",
                shortcut = "frasb",
                folder = SettingsRepository.FOLDER_PHRS,
                updatedAtMillis = 90L
            ),
            PersonalDictionaryEntry(
                id = "num_long",
                word = longNumber,
                shortcut = "",
                folder = "Kerja",
                updatedAtMillis = 70L
            )
        )
        composeRule.setContent {
            KeyboardTheme(darkTheme = false) {
                DictionaryScreen(
                    settings = KeyboardSettings(),
                    dictionary = entries,
                    folders = SettingsRepository.PRIMARY_FOLDERS,
                    onUpsertEntry = { _, _, _, _, _, _, _, _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("folder_item_phrs").performClick()
        composeRule.waitForIdle()
        val phrsA = composeRule.onNodeWithTag("dictionary_item_phrs_short").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val phrsB = composeRule.onNodeWithTag("dictionary_item_phrs_labeled").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue("Lebar kolom phrs harus sama", abs(phrsA.width - phrsB.width) < 1f)
        assertTrue("Tinggi kolom phrs dalam baris yang sama harus sama", abs(phrsA.height - phrsB.height) < 1f)

        composeRule.onNodeWithTag("breadcrumb_root").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("folder_item_Kerja").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dictionary_item_num_long").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dictionary_entry_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("dictionary_word_input")
            .assertIsDisplayed()
            .assertTextContains(longNumber)
    }

    @Test
    @LooperMode(LooperMode.Mode.PAUSED)
    fun snipEntryDialogShowsEditableShortcutFieldAndCardDisplaysShortcutBadge() {
        var savedWord = ""
        var savedShortcut = ""
        composeRule.setContent {
            KeyboardTheme(darkTheme = false) {
                DictionaryEntryDialog(
                    initialEntry = null,
                    defaultFolderPath = SettingsRepository.FOLDER_BALASAN_CEPAT,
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
        composeRule.onNodeWithTag("dictionary_word_input")
            .performScrollTo()
            .assertIsEnabled()
            .performTextInput("Salam hangat selalu")
        composeRule.onNodeWithTag("dictionary_shortcut_input")
            .performScrollTo()
            .assertIsDisplayed()
            .assertIsEnabled()
            .performTextInput("salam")
        composeRule.onNodeWithTag("save_dictionary_button").performClick()
        composeRule.waitForIdle()
        assertEquals("Salam hangat selalu", savedWord)
        assertEquals("salam", savedShortcut)
    }

    @Test
    fun dictionaryScreen_snipCardDisplaysManualShortcutBadge() {
        val snipEntry = PersonalDictionaryEntry(
            id = "snip_sc_1",
            word = "Salam hangat selalu",
            shortcut = "slm",
            folder = SettingsRepository.FOLDER_BALASAN_CEPAT,
            updatedAtMillis = 100L
        )
        composeRule.setContent {
            KeyboardTheme(darkTheme = false) {
                DictionaryScreen(
                    settings = KeyboardSettings(),
                    dictionary = listOf(snipEntry),
                    folders = SettingsRepository.PRIMARY_FOLDERS,
                    onUpsertEntry = { _, _, _, _, _, _, _, _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("folder_item_snip").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dictionary_item_snip_sc_1").assertIsDisplayed()
        composeRule.onNodeWithText("slm").assertIsDisplayed()
    }

    @Test
    fun dictionaryScreen_totpWithPasskeyShowsCompactBadgeOnCard() {
        val withPasskey = PersonalDictionaryEntry(
            id = "totp_pk_1",
            word = "budi@example.com\ngithub.com",
            shortcut = "mfagithubb",
            folder = SettingsRepository.FOLDER_A2F,
            passkeyId = "Y3JlZGVudGlhbC1pZC10ZXN0",
            updatedAtMillis = 200L
        )
        val withoutPasskey = PersonalDictionaryEntry(
            id = "totp_no_pk",
            word = "ani@example.com\ngitlab.com",
            shortcut = "mfagitlaba",
            folder = SettingsRepository.FOLDER_A2F,
            passkeyId = "",
            updatedAtMillis = 100L
        )
        composeRule.setContent {
            KeyboardTheme(darkTheme = false) {
                DictionaryScreen(
                    settings = KeyboardSettings(),
                    dictionary = listOf(withPasskey, withoutPasskey),
                    folders = SettingsRepository.PRIMARY_FOLDERS,
                    onUpsertEntry = { _, _, _, _, _, _, _, _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("folder_item_mfa").performClick()
        composeRule.waitForIdle()

        // Lencana kecil hanya muncul pada entri totp yang menyimpan passkey dengan format ringkas yang sama.
        composeRule.onNodeWithTag("totp_passkey_badge_totp_pk_1", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextContains("Y3JlZGVu")
        assertTrue(
            composeRule.onAllNodesWithTag("totp_passkey_badge_totp_no_pk", useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty()
        )
    }

    @Test
    @LooperMode(LooperMode.Mode.PAUSED)
    fun dictionaryEntryDialog_totpWithPasskeyAllowsFillingMissingSeedAndLocksWebsiteAndPasskeyId() {
        val withPasskey = PersonalDictionaryEntry(
            id = "totp_pk_1",
            word = "budi@example.com\ngithub.com",
            shortcut = "mfagithubb",
            folder = SettingsRepository.FOLDER_A2F,
            passkeyId = "Y3JlZGVudGlhbC1pZC10ZXN0",
            updatedAtMillis = 200L
        )
        var savedSecret: String? = null
        composeRule.setContent {
            KeyboardTheme(darkTheme = false) {
                DictionaryEntryDialog(
                    initialEntry = withPasskey,
                    defaultFolderPath = SettingsRepository.FOLDER_A2F,
                    isA2f = true,
                    onDismiss = {},
                    onSave = { _, _, _, _, secretPlain, _, _, _, _ ->
                        savedSecret = secretPlain
                    }
                )
            }
        }
        composeRule.waitForIdle()

        // Entri totp ber-passkey tanpa seed: website dan Passkey ID terkunci, kolom totp tetap bisa diisi kapan pun.
        composeRule.onNodeWithTag("dictionary_entry_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("a2f_email_input").performScrollTo().assertIsEnabled()
        composeRule.onNodeWithTag("a2f_website_input").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithTag("a2f_secret_input").performScrollTo().assertIsDisplayed().assertIsEnabled()
        composeRule.onNodeWithTag("a2f_passkey_id_input")
            .performScrollTo()
            .assertIsDisplayed()
            .assertIsEnabled()
            .assertTextContains("Y3JlZGVu")
        composeRule.onNodeWithTag("a2f_username_input").performScrollTo().assertIsDisplayed().assertIsEnabled()
        assertTrue(composeRule.onAllNodesWithTag("a2f_identity_input").fetchSemanticsNodes().isEmpty())

        composeRule.onNodeWithTag("a2f_secret_input").performScrollTo().performTextInput("JBSWY3DPEHPK3PXP")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("save_dictionary_button").assertIsEnabled().performClick()
        composeRule.waitForIdle()
        assertEquals("JBSWY3DPEHPK3PXP", savedSecret)
    }

    @Test
    @LooperMode(LooperMode.Mode.PAUSED)
    fun dictionaryEntryDialog_totpIncompleteNewEntryCanBeSavedWithFiveFixedColumns() {
        var savedEmail = ""
        var savedSite = ""
        var savedSecret: String? = "unset"
        composeRule.setContent {
            KeyboardTheme(darkTheme = false) {
                DictionaryEntryDialog(
                    initialEntry = null,
                    defaultFolderPath = SettingsRepository.FOLDER_A2F,
                    isA2f = true,
                    onDismiss = {},
                    onSave = { _, _, _, _, secretPlain, email, website, _, _ ->
                        savedEmail = email
                        savedSite = website
                        savedSecret = secretPlain
                    }
                )
            }
        }
        composeRule.waitForIdle()
        // Sebelum ada isi, Simpan nonaktif; semua 5 kolom tetap tampil.
        composeRule.onNodeWithTag("save_dictionary_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("a2f_passkey_id_input").performScrollTo().assertIsDisplayed().assertIsEnabled()
        // Mengisi email + website saja (tanpa seed TOTP) sudah boleh disimpan untuk dilengkapi nanti.
        composeRule.onNodeWithTag("a2f_email_input").performScrollTo().performTextInput("ani@example.com")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("a2f_website_input").performScrollTo().performTextInput("gitlab.com")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("save_dictionary_button").assertIsEnabled().performClick()
        composeRule.waitForIdle()
        assertEquals("ani@example.com", savedEmail)
        assertEquals("gitlab.com", savedSite)
        assertEquals(null, savedSecret)
    }
}
