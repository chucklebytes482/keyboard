package runee.`fun`.keyboard

import android.content.Context
import runee.`fun`.keyboard.ime.KeyBoundsEntry
import runee.`fun`.keyboard.ime.KeyboardVisualDefaults
import runee.`fun`.keyboard.ime.SYMBOLS_PAGES
import runee.`fun`.keyboard.ime.findNearestKeySlotId
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import runee.`fun`.keyboard.ime.ThreeColumnSuggestionPager
import runee.`fun`.keyboard.ui.screens.DictionaryEntryDialog
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import kotlin.math.abs
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import runee.`fun`.keyboard.data.backup.OpenPgpBackupCipher
import runee.`fun`.keyboard.data.DeviceBackupStorage
import runee.`fun`.keyboard.data.DeviceDictionaryBackupManager
import runee.`fun`.keyboard.data.DeviceSyncResult
import runee.`fun`.keyboard.data.PortableBackupEntry
import runee.`fun`.keyboard.data.DeviceBackupPayload
import runee.`fun`.keyboard.data.SettingsRepository
import runee.`fun`.keyboard.ime.ImeSystemBarInsets
import runee.`fun`.keyboard.ime.KeyboardView
import runee.`fun`.keyboard.ime.mergeSystemBarInsets
import runee.`fun`.keyboard.ime.CtrlState
import runee.`fun`.keyboard.ime.KeyboardController
import runee.`fun`.keyboard.ime.ShiftState
import runee.`fun`.keyboard.ime.TextFieldImeTarget
import runee.`fun`.keyboard.model.ClipboardItem
import runee.`fun`.keyboard.model.KeyboardHeightPreset
import runee.`fun`.keyboard.model.KeyboardLanguage
import runee.`fun`.keyboard.model.KeyboardSettings
import runee.`fun`.keyboard.model.PersonalDictionaryEntry
import runee.`fun`.keyboard.ui.ImeActivationStatus
import runee.`fun`.keyboard.ui.MainViewModel
import runee.`fun`.keyboard.ui.screens.DictionaryScreen
import runee.`fun`.keyboard.ui.screens.SettingsScreen
import runee.`fun`.keyboard.ui.theme.KeyboardTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@LooperMode(LooperMode.Mode.LEGACY)
class ExampleRobolectricTest {

    // Expected UI text comes from the app's own resources, so the test follows the
    // runner's locale (values/ or values-id/) instead of a hardcoded language.
    private fun resString(id: Int, vararg args: Any): String =
        ApplicationProvider.getApplicationContext<Context>().getString(id, *args)

    @get:Rule
    val composeRule = createComposeRule()

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    // DataStore terisolasi per tes: DataStore aplikasi bersama menyimpan entri
    // rahasia antar-tes (replaceDictionaryAndFolders memang melindunginya),
    // jadi tes cadangan tidak boleh memakai konteks aplikasi bersama.
    private fun TestScope.newIsolatedRepo(): SettingsRepository {
        val dir = temporaryFolder.newFolder()
        val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            dir.resolve("settings.preferences_pb")
        }
        return SettingsRepository(dataStore)
    }

    @Test
    fun pagedSuggestionsMoveThreeColumnsPerSwipeAtDifferentSpeeds() {
        val labels = (1..11).map { "Kolom $it" }
        composeRule.setContent {
            KeyboardTheme {
                ThreeColumnSuggestionPager(labels.size, labels, Color.Gray, Modifier.size(270.dp, 36.dp)) {
                    Text(labels[it])
                }
            }
        }
        fun assertPage(vararg visible: Int) {
            for (index in visible) composeRule.onNodeWithText("Kolom $index").assertIsDisplayed()
        }
        val pager = composeRule.onNodeWithTag("paged_suggestions")
        assertPage(1, 2, 3)
        pager.performTouchInput { swipeLeft(durationMillis = 650) }
        assertPage(4, 5, 6)
        pager.performTouchInput { swipeLeft(durationMillis = 65) }
        assertPage(7, 8, 9)
        pager.performTouchInput { swipeLeft(durationMillis = 65) }
        assertPage(10, 11)
        pager.performTouchInput { swipeRight(durationMillis = 65) }
        assertPage(7, 8, 9)
        pager.performTouchInput { swipeRight(durationMillis = 65) }
        assertPage(4, 5, 6)
    }

    @Test
    @LooperMode(LooperMode.Mode.PAUSED)
    fun existingA2fLocksWebsiteAndSeedWhileAllowingEmailEdit() {
        val entry = PersonalDictionaryEntry(
            id = "edit-totp",
            word = "user@example.test\nold.example",
            shortcut = "mfaold",
            folder = "mfa",
            secretCipher = "opaque-test-value"
        )
        composeRule.setContent {
            KeyboardTheme {
                DictionaryEntryDialog(
                    initialEntry = entry,
                    defaultFolderPath = "mfa",
                    isA2f = true,
                    onDismiss = {},
                    onSave = { _, _, _, _, _, _, _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("a2f_email_input").performScrollTo().assertIsEnabled()
        composeRule.onNodeWithTag("a2f_website_input").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithTag("a2f_secret_input").performScrollTo().assertIsDisplayed().assertIsNotEnabled()
        composeRule.onNodeWithTag("a2f_passkey_id_input").performScrollTo().assertIsDisplayed().assertIsEnabled()
        composeRule.onNodeWithTag("a2f_username_input").performScrollTo().assertIsDisplayed().assertIsEnabled()
        assertTrue(composeRule.onAllNodesWithTag("a2f_identity_input").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun readAppNameAndSerializeDeviceBackupPayload() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Keyboard", context.getString(R.string.app_name))
        assertEquals(listOf("Normal"), KeyboardHeightPreset.entries.map { it.label })
        assertEquals(KeyboardHeightPreset.NORMAL, KeyboardHeightPreset.fromName("SHORT"))
        assertEquals(KeyboardHeightPreset.NORMAL, KeyboardHeightPreset.fromName("TALL"))
        val entry = PersonalDictionaryEntry(id = "local_1", word = "Keyboard Offline", shortcut = "kko",
            folder = "Kerja CS", updatedAtMillis = 999L)
        val payload = DeviceBackupPayload(999L, listOf("Kerja CS"), listOf(PortableBackupEntry(entry)))
        assertFalse(payload.encode().contains("\"language\""))
        // Folder buatan terenkripsi: nilai utuh pindah ke seed payload,
        // word tinggal label samaran 5 karakter.
        val decoded = DeviceBackupPayload.decode(payload.encode())
        assertEquals("Keyboard Offline", decoded.entries.single().seed)
        assertEquals("Keybo", decoded.entries.single().entry.word)
    }

    @Test
    fun keyboardView_rendersKeysWithoutEmojiOrGifAndTypesIntoTarget() {
        var value = TextFieldValue("")
        val settings = KeyboardSettings()
        val controller = KeyboardController(
            TextFieldImeTarget(
                getValue = { value },
                setValue = { value = it }
            )
        )

        composeRule.setContent {
            KeyboardTheme {
                KeyboardView(
                    controller = controller,
                    settings = settings,
                    personalEntries = emptyList(),
                    clipboardItems = emptyList(),
                    applySystemBarInsets = true,
                    onPasteClipboard = {},
                    onCopySelectionToClipboard = {},
                )
            }
        }

        composeRule.waitForIdle()
        // Number row 1..0 removed on QWERTY; bottom punctuation is '.' (comma moved to symbols)
        assertTrue(composeRule.onAllNodesWithTag("key_1").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("key_0").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("key_,").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("key_q").assertIsDisplayed()
        composeRule.onNodeWithTag("key_ctrl").assertIsDisplayed()
        composeRule.onNodeWithTag("key_spacebar").assertIsDisplayed()
        composeRule.onNodeWithTag("key_.").assertIsDisplayed()
        composeRule.onNodeWithTag("key_symbols").assertIsDisplayed()
        composeRule.onNodeWithTag("ime_fixed_toolbar").assertIsDisplayed()
        val settingsToolbarBounds = composeRule.onNodeWithTag("ime_settings_button").fetchSemanticsNode().boundsInRoot
        val clipToolbarBounds = composeRule.onNodeWithTag("ime_clipboard_button").fetchSemanticsNode().boundsInRoot
        val floatToolbarBounds = composeRule.onNodeWithTag("ime_floating_mode_toggle").fetchSemanticsNode().boundsInRoot
        assertTrue(clipToolbarBounds.right <= settingsToolbarBounds.left + 1f)
        assertTrue(settingsToolbarBounds.right <= floatToolbarBounds.left + 1f)
        // Mini snip sudah dihapus dan digantikan tombol pengaturan
        assertTrue(composeRule.onAllNodesWithTag("ime_snip_button").fetchSemanticsNodes().isEmpty())

        val personalSample = listOf(
            PersonalDictionaryEntry(id = "s1", word = "Halo pagi", shortcut = "hp", updatedAtMillis = 1L),
            PersonalDictionaryEntry(id = "s2", word = "Terima kasih", shortcut = "tk", updatedAtMillis = 2L),
            PersonalDictionaryEntry(id = "s3", word = "Mohon tunggu", shortcut = "mt", updatedAtMillis = 3L)
        )
        // Without personal entries, top suggestion chips remain empty while both thin | dividers stay stably visible
        assertEquals(0, composeRule.onAllNodesWithTag("suggestion_chip").fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("suggestion_divider_1").assertIsDisplayed()
        composeRule.onNodeWithTag("suggestion_divider_2").assertIsDisplayed()

        // When personal entries exist, refreshing populates up to 3 equal-width borderless suggestion boxes separated by | dividers
        controller.refreshState(settings, personalSample)
        composeRule.waitForIdle()
        val chipNodes = composeRule.onAllNodesWithTag("suggestion_chip").fetchSemanticsNodes()
        assertEquals(controller.suggestions.size.coerceAtMost(3), chipNodes.size)
        val divider1Bounds = composeRule.onNodeWithTag("suggestion_divider_1").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val divider2Bounds = composeRule.onNodeWithTag("suggestion_divider_2").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val chipWidths = chipNodes.map { it.boundsInRoot.width }
        assertTrue(
            "Suggestion boxes must have equal width: $chipWidths",
            chipWidths.all { abs(it - chipWidths.first()) < 2f }
        )
        assertTrue(
            "Dividers must sit between suggestion boxes and directly left of toolbar",
            (chipNodes.getOrNull(0)?.boundsInRoot?.right ?: 0f) <= divider1Bounds.left + 1f &&
                divider1Bounds.right <= (chipNodes.getOrNull(1)?.boundsInRoot?.left ?: Float.MAX_VALUE) + 1f &&
                divider2Bounds.right <= clipToolbarBounds.left + 1f
        )

        // Verify no Emoji, GIF, One-Handed, Theme, Language Switch, or top-bar chevron toggle controls exist
        assertTrue(composeRule.onAllNodesWithTag("ime_toolbar_toggle").fetchSemanticsNodes().isEmpty())
        assertTrue(
            composeRule.onAllNodesWithContentDescription("Emoji", substring = true, ignoreCase = true)
                .fetchSemanticsNodes().isEmpty()
        )
        assertTrue(
            composeRule.onAllNodesWithContentDescription("GIF", substring = true, ignoreCase = true)
                .fetchSemanticsNodes().isEmpty()
        )
        assertTrue(
            composeRule.onAllNodesWithContentDescription("Mode Satu Tangan", substring = true, ignoreCase = true)
                .fetchSemanticsNodes().isEmpty()
        )
        assertTrue(
            composeRule.onAllNodesWithContentDescription("Ganti Tema", substring = true, ignoreCase = true)
                .fetchSemanticsNodes().isEmpty()
        )
        assertTrue(
            composeRule.onAllNodesWithContentDescription("Ganti Bahasa", substring = true, ignoreCase = true)
                .fetchSemanticsNodes().isEmpty()
        )
        assertTrue(composeRule.onAllNodesWithText("?!").fetchSemanticsNodes().isEmpty())

        // Tap '.' outputs '.', Shift+Q outputs 'Q'
        composeRule.onNodeWithTag("key_.").performClick()
        composeRule.waitForIdle()
        assertEquals(".", value.text)

        composeRule.onNodeWithTag("key_q").performClick()
        composeRule.waitForIdle()
        assertEquals(".q", value.text)

        composeRule.onNodeWithContentDescription("Shift").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("key_Q").performClick()
        composeRule.waitForIdle()
        assertEquals(".qQ", value.text)
    }

    @Test
    fun keyboardView_longPressOnLettersAndCommaShowsNoPopup() {
        var value = TextFieldValue("")
        val settings = KeyboardSettings()
        val controller = KeyboardController(
            TextFieldImeTarget(
                getValue = { value },
                setValue = { value = it }
            )
        )

        composeRule.setContent {
            KeyboardTheme {
                KeyboardView(
                    controller = controller,
                    settings = settings,
                    personalEntries = emptyList(),
                    clipboardItems = emptyList(),
                    onPasteClipboard = {},
                    onCopySelectionToClipboard = {},
                )
            }
        }

        composeRule.waitForIdle()
        // Tekan lama huruf tetap tidak memunculkan popup; lepas jari tetap mengetik huruf biasa
        composeRule.onNodeWithTag("key_e").performTouchInput { down(center) }
        composeRule.mainClock.advanceTimeBy(600L)
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithTag("key_longpress_popup").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("key_e").performTouchInput { up() }
        composeRule.waitForIdle()
        assertEquals("e", value.text)

        // Tekan lama '.' memunculkan popup ringkas 2x6 dengan koma terpilih awal
        composeRule.onNodeWithTag("key_.").performTouchInput { down(center) }
        composeRule.mainClock.advanceTimeBy(600L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("period_longpress_popup").assertIsDisplayed()
        composeRule.onNodeWithTag("key_.").performTouchInput { up() }
        composeRule.waitForIdle()
        assertEquals("e,", value.text)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun keyboardView_doubleSpaceAfterWordStaysTwoSpaces() {
        var value = TextFieldValue("")
        val settings = KeyboardSettings()
        val controller = KeyboardController(
            TextFieldImeTarget(
                getValue = { value },
                setValue = { value = it }
            )
        )

        composeRule.setContent {
            KeyboardTheme {
                KeyboardView(
                    controller = controller,
                    settings = settings,
                    personalEntries = emptyList(),
                    clipboardItems = emptyList(),
                    onPasteClipboard = {},
                    onCopySelectionToClipboard = {},
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("key_h").performClick()
        composeRule.onNodeWithTag("key_i").performClick()
        composeRule.waitForIdle()
        // Ketuk spasi dua kali tetap menyisipkan dua spasi biasa tanpa titik otomatis
        composeRule.onNodeWithTag("key_spacebar").performClick()
        composeRule.waitForIdle()
        assertEquals("hi ", value.text)
        composeRule.onNodeWithTag("key_spacebar").performClick()
        composeRule.waitForIdle()
        assertEquals("hi  ", value.text)

        // Tombol titik di baris bawah tetap mengetik titik
        composeRule.onNodeWithTag("key_.").performClick()
        composeRule.waitForIdle()
        assertEquals("hi  .", value.text)
    }

    @Test
    fun keyboardView_monospaceToolIsRemovedAndSpacebarStaysBlank() {
        var value = TextFieldValue("")
        val controller = KeyboardController(
            TextFieldImeTarget(
                getValue = { value },
                setValue = { value = it }
            )
        )

        composeRule.setContent {
            KeyboardTheme {
                KeyboardView(
                    controller = controller,
                    settings = KeyboardSettings(),
                    personalEntries = emptyList(),
                    clipboardItems = emptyList(),
                    onPasteClipboard = {},
                    onCopySelectionToClipboard = {}
                )
            }
        }

        composeRule.waitForIdle()
        // Monospace shortcut button is completely removed & spacebar displays NO text
        assertTrue(composeRule.onAllNodesWithTag("ime_arial_italic_shortcut").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithContentDescription("Monospace", substring = true, ignoreCase = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Keyboard", substring = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Monospace", substring = true).fetchSemanticsNodes().isEmpty())

        composeRule.onNodeWithTag("key_q").performClick()
        composeRule.waitForIdle()
        assertEquals("q", value.text)
    }

    @Test
    fun keyboardView_longPressSpacebarTriggersInputMethodPicker() {
        var value = TextFieldValue("")
        var pickerShownCount = 0
        val controller = KeyboardController(
            TextFieldImeTarget(
                getValue = { value },
                setValue = { value = it }
            )
        )

        composeRule.setContent {
            KeyboardTheme {
                KeyboardView(
                    controller = controller,
                    settings = KeyboardSettings(),
                    personalEntries = emptyList(),
                    clipboardItems = emptyList(),
                    onPasteClipboard = {},
                    onCopySelectionToClipboard = {},
                    onShowInputMethodPicker = { pickerShownCount++ }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("key_spacebar").performTouchInput { longClick() }
        composeRule.waitForIdle()
        assertEquals(1, pickerShownCount)
        assertEquals("", value.text)
    }

    @Test
    fun keyboardView_clipboardUsesGridModeAndClearAllButton() {
        var value = TextFieldValue("")
        val controller = KeyboardController(
            TextFieldImeTarget(
                getValue = { value },
                setValue = { value = it }
            )
        )
        val items = listOf(
            ClipboardItem(id = "c1", preview = "Klip Pertama", charCount = 12, timestampMillis = 200L),
            ClipboardItem(id = "c2", preview = "Klip Kedua", charCount = 10, timestampMillis = 100L)
        )

        composeRule.setContent {
            KeyboardTheme {
                KeyboardView(
                    controller = controller,
                    settings = KeyboardSettings(),
                    personalEntries = emptyList(),
                    clipboardItems = items,
                    onPasteClipboard = { text -> controller.pasteText(text, KeyboardSettings(), emptyList()) },
                    onCopySelectionToClipboard = {},
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription(resString(R.string.cd_clipboard)).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("clipboard_grid").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("Klip Pertama").fetchSemanticsNodes().isNotEmpty())
        assertTrue(composeRule.onAllNodesWithText("Klip Kedua").fetchSemanticsNodes().isNotEmpty())
        assertTrue(composeRule.onAllNodesWithContentDescription("Sematkan").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithContentDescription("Hapus klip").fetchSemanticsNodes().isEmpty())

        assertTrue(composeRule.onAllNodesWithTag("clipboard_clear_all").fetchSemanticsNodes().isEmpty())
    }

    // Dialog berisi TextField + verticalScroll memicu traversal sinkron di LEGACY (robolectric#8460).
    @Test
    @LooperMode(LooperMode.Mode.PAUSED)
    fun dictionaryScreen_searchesAndEditsWordAndShortcut() {
        val entries = listOf(
            PersonalDictionaryEntry(
                id = "d1",
                word = "Terima kasih",
                shortcut = "ttd",
                language = KeyboardLanguage.INDONESIAN.code,
                updatedAtMillis = 10L
            ),
            PersonalDictionaryEntry(
                id = "d2",
                word = "Sedang di jalan",
                shortcut = "omw",
                language = KeyboardLanguage.INDONESIAN.code,
                updatedAtMillis = 20L
            )
        )
        var savedWord = ""
        var savedShortcut = ""
        var savedExistingId: String? = null

        composeRule.setContent {
            KeyboardTheme {
                DictionaryScreen(
                    settings = KeyboardSettings(),
                    dictionary = entries,
                    onUpsertEntry = { word, shortcut, _, existingId, _, _, _, _, _, _ ->
                        savedWord = word
                        savedShortcut = shortcut
                        savedExistingId = existingId
                    },
                )
            }
        }

        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithTag("dict_filter_all").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Bahasa Indonesia").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("delete_dictionary_d1").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("delete_dictionary_d2").fetchSemanticsNodes().isEmpty())

        composeRule.onNodeWithTag("dictionary_search_input").performTextInput("omw")
        composeRule.waitForIdle()

        assertTrue(composeRule.onAllNodesWithTag("dictionary_item_d1").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("dictionary_item_d2").assertIsDisplayed()

        // Tap item to open Edit Kata & Pintasan dialog (no folder field or language selector)
        composeRule.onNodeWithTag("dictionary_item_d2").performClick()
        composeRule.waitForIdle()

        assertTrue(composeRule.onAllNodesWithText("Bahasa Kamus").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("dictionary_folder_input").fetchSemanticsNodes().isEmpty())
        // Word is read-only for existing entries; only the shortcut is editable.
        composeRule.onNodeWithTag("dictionary_shortcut_input").performTextClearance()
        composeRule.onNodeWithTag("dictionary_shortcut_input").performTextInput("otw")
        composeRule.onNodeWithTag("save_dictionary_button").performClick()
        composeRule.waitForIdle()

        assertEquals("Sedang di jalan", savedWord)
        assertEquals("otw", savedShortcut)
        assertEquals("d2", savedExistingId)
    }

    @Test
    fun settingsScreen_showsOnlyImeStatusDictionaryAndDeviceBackupAndOmitsRemovedSections() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vm = MainViewModel(SettingsRepository(context))

        composeRule.setContent {
            KeyboardTheme {
                SettingsScreen(
                    viewModel = vm,
                    settings = KeyboardSettings(),
                    dictionary = emptyList(),
                    imeStatus = ImeActivationStatus.ACTIVE_DEFAULT,
                    onOpenDictionary = {},
                    onOpenDeviceBackupSheet = {}
                )
            }
        }

        composeRule.waitForIdle()
        val removedLabels = listOf(
            "Google Drive",
            "Tata Letak Keyboard",
            "Tinggi Keyboard",
            "Mode Mengambang",
            "Respons & Papan Klip",
            "Riwayat Papan Klip",
            "Getar Saat Ditekan",
            "Panduan Gestur Cepat",
            "Tema Keyboard",
            "Mode Satu Tangan",
            "Tombol Ganti Bahasa",
            "Font Serif Miring",
            "Bahasa Utama",
            "Pendek",
            "Agak Pendek",
            "Agak Tinggi",
            "Metode 2",
            "Spasi otomatis setelah saran",
            "Auto-space after suggestion"
        )
        removedLabels.forEach { label ->
            assertTrue(
                "Expected '$label' to be omitted from SettingsScreen",
                composeRule.onAllNodesWithText(label, substring = true).fetchSemanticsNodes().isEmpty()
            )
        }
        assertTrue(composeRule.onAllNodesWithTag("open_drive_sync_sheet_button").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("height_chip_normal").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("toggle_floating_mode").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("toggle_clipboard_history").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("toggle_haptic").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("settings_auto_space_card").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("toggle_auto_space_after_suggestion").fetchSemanticsNodes().isEmpty())

        assertTrue(composeRule.onAllNodesWithTag("open_playground_button").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("open_device_backup_sheet_button").assertIsDisplayed()
        composeRule.onNodeWithTag("home_guide_card").assertIsDisplayed()
        composeRule.onNodeWithTag("enable_ime_button").assertIsDisplayed()
        composeRule.onNodeWithTag("select_ime_button").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_typing_field"))
        composeRule.onNodeWithTag("settings_typing_field").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_typing_field").performTextInput("Uji pilih teks")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("open_dictionary_menu_button"))
        composeRule.onNodeWithTag("open_dictionary_menu_button").assertIsDisplayed()
    }

    @Test
    fun keyboardView_backspaceTapDeletesOneAndHoldRepeatsContinuously() {
        val initial = "Halo Keyboard!"
        var value = TextFieldValue(initial, androidx.compose.ui.text.TextRange(initial.length))
        val controller = KeyboardController(
            TextFieldImeTarget(
                getValue = { value },
                setValue = { value = it }
            )
        )

        composeRule.setContent {
            KeyboardTheme {
                KeyboardView(
                    controller = controller,
                    settings = KeyboardSettings(),
                    personalEntries = emptyList(),
                    clipboardItems = emptyList(),
                    onPasteClipboard = {},
                    onCopySelectionToClipboard = {},
                )
            }
        }

        composeRule.waitForIdle()
        // No swipe gesture pill anymore
        assertTrue(composeRule.onAllNodesWithTag("backspace_gesture_pill").fetchSemanticsNodes().isEmpty())

        // Single tap deletes 1 character
        composeRule.onNodeWithTag("key_backspace").performClick()
        composeRule.waitForIdle()
        assertEquals("Halo Keyboard", value.text)

        // Press and hold past initial delay deletes multiple characters at normal speed
        composeRule.onNodeWithTag("key_backspace").performTouchInput {
            down(center)
        }
        composeRule.mainClock.advanceTimeBy(650L)
        composeRule.onNodeWithTag("key_backspace").performTouchInput {
            up()
        }
        composeRule.waitForIdle()
        assertTrue(
            "Expected continuous hold-to-delete to remove multiple characters, remaining: '${value.text}'",
            value.text.length <= "Halo Ketik".length
        )
    }

    @Test
    fun keyboardView_directCtrlCombosAndDoubleTapLockWorkOnMainKeyboard() {
        var value = TextFieldValue("Halo", androidx.compose.ui.text.TextRange(4))
        var latestCopied = ""
        val controller = KeyboardController(
            TextFieldImeTarget(
                getValue = { value },
                setValue = { value = it }
            )
        )

        composeRule.setContent {
            KeyboardTheme {
                KeyboardView(
                    controller = controller,
                    settings = KeyboardSettings(),
                    personalEntries = emptyList(),
                    clipboardItems = listOf(
                        ClipboardItem(id = "c1", preview = "Keyboard", charCount = 7, timestampMillis = 100L)
                    ),
                    onPasteClipboard = {},
                    onRequestCtrlPaste = {
                        controller.onCtrlPaste("Keyboard", KeyboardSettings(), emptyList())
                    },
                    onCopySelectionToClipboard = { latestCopied = it },
                )
            }
        }

        composeRule.waitForIdle()
        // Separate Ctrl panel button & shortcut panel do NOT exist
        assertTrue(composeRule.onAllNodesWithTag("ime_ctrl_panel_button").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("ctrl_undo_button").fetchSemanticsNodes().isEmpty())

        composeRule.onNodeWithTag("key_spacebar").performClick()
        composeRule.onNodeWithTag("key_a").performClick()
        composeRule.waitForIdle()
        assertEquals("Halo a", value.text)

        // Ctrl+Z tidak didukung: Ctrl mati setelah 1 huruf, z diketik biasa (tanpa undo)
        composeRule.onNodeWithTag("key_ctrl").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription(resString(R.string.ctrl_armed)).assertIsDisplayed()
        composeRule.onNodeWithTag("key_z").performClick()
        composeRule.waitForIdle()
        assertEquals("Halo az", value.text)
        composeRule.onNodeWithContentDescription(resString(R.string.ctrl_off)).assertIsDisplayed()
        assertTrue(
            composeRule.onAllNodesWithTag("ctrl_armed_indicator", useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty()
        )

        // Hapus z dengan backspace untuk kembali ke "Halo a"
        composeRule.onNodeWithTag("key_backspace").performClick()
        composeRule.waitForIdle()
        assertEquals("Halo a", value.text)

        // Single tap Ctrl -> Ctrl+A (1/1, auto-OFF), then re-tap Ctrl for Ctrl+C
        composeRule.onNodeWithTag("key_ctrl").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("key_a").performClick()
        composeRule.waitForIdle()
        assertEquals(0, value.selection.min)
        assertEquals("Halo a".length, value.selection.max)
        composeRule.onNodeWithContentDescription(resString(R.string.ctrl_off)).assertIsDisplayed()

        composeRule.onNodeWithTag("key_ctrl").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("key_c").performClick()
        composeRule.waitForIdle()
        assertEquals("Halo a", latestCopied)
        composeRule.onNodeWithContentDescription(resString(R.string.ctrl_off)).assertIsDisplayed()

        // Ctrl+X then Ctrl+V (each needs its own Ctrl tap)
        composeRule.onNodeWithTag("key_ctrl").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("key_x").performClick()
        composeRule.waitForIdle()
        assertEquals("", value.text)
        composeRule.onNodeWithTag("key_ctrl").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("key_v").performClick()
        composeRule.waitForIdle()
        assertEquals("Keyboard", value.text)
        composeRule.onNodeWithContentDescription(resString(R.string.ctrl_off)).assertIsDisplayed()

        // Tapping Ctrl again immediately cancels Ctrl (no lock mode), and Backspace also resets armed Ctrl
        composeRule.onNodeWithTag("key_ctrl").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription(resString(R.string.ctrl_armed)).assertIsDisplayed()
        composeRule.onNodeWithTag("key_ctrl").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription(resString(R.string.ctrl_off)).assertIsDisplayed()

        composeRule.onNodeWithTag("key_ctrl").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription(resString(R.string.ctrl_armed)).assertIsDisplayed()
        composeRule.onNodeWithTag("key_backspace").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription(resString(R.string.ctrl_off)).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun appRoot_displaysSingleSimpleSettingsScreenWithoutLogin() {
        composeRule.setContent {
            KeyboardTheme {
                KeyboardAppRoot()
            }
        }

        composeRule.waitForIdle()
        // No bottom navigation tabs, no Google Drive menu, and no login gate
        assertTrue(composeRule.onAllNodesWithTag("nav_playground").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("nav_settings").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("nav_backup").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("open_drive_sync_sheet_button").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("drive_connect_google_button").fetchSemanticsNodes().isEmpty())

        composeRule.onNodeWithTag("open_device_backup_sheet_button").assertIsDisplayed()
        composeRule.onNodeWithTag("enable_ime_button").assertIsDisplayed()
        composeRule.onNodeWithTag("select_ime_button").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("open_dictionary_menu_button"))
        composeRule.onNodeWithTag("open_dictionary_menu_button").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_list").performScrollToIndex(0)
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithTag("height_chip_normal").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("toggle_floating_mode").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("toggle_clipboard_history").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("toggle_haptic").fetchSemanticsNodes().isEmpty())
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun keyboardView_floatingModeHas70PercentWidthRemembersPositionAndTwoSuggestions() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val metrics = context.resources.displayMetrics
        val expectedWidthPx = minOf(metrics.widthPixels, metrics.heightPixels) * 0.70f

        var value = TextFieldValue("")
        var settingsState by androidx.compose.runtime.mutableStateOf(
            KeyboardSettings(
                floatingModeEnabled = true,
                floatingPosX = 0.20f,
                floatingPosY = 0.60f
            )
        )
        var savedPosX = -1f
        var savedPosY = -1f
        val controller = KeyboardController(
            TextFieldImeTarget(
                getValue = { value },
                setValue = { value = it }
            )
        )

        composeRule.setContent {
            KeyboardTheme {
                androidx.compose.foundation.layout.Box(
                    modifier = androidx.compose.ui.Modifier.fillMaxSize()
                ) {
                    KeyboardView(
                        controller = controller,
                        settings = settingsState,
                        personalEntries = emptyList(),
                        clipboardItems = emptyList(),
                        onPasteClipboard = {},
                        onCopySelectionToClipboard = {},
                        onSaveFloatingPosition = { x, y ->
                            savedPosX = x
                            savedPosY = y
                            settingsState = settingsState.copy(floatingPosX = x, floatingPosY = y)
                        }
                    )
                }
            }
        }

        composeRule.waitForIdle()
        val containerBoundsBefore = composeRule.onNodeWithTag("floating_keyboard_container")
            .assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Floating width ${containerBoundsBefore.width} should be 70% of vertical screen width ($expectedWidthPx)",
            abs(containerBoundsBefore.width - expectedWidthPx) < 4f
        )

        // With empty personalEntries, zero suggestion chips appear and NO resize handle exists
        assertEquals(0, composeRule.onAllNodesWithTag("suggestion_chip").fetchSemanticsNodes().size)
        assertTrue(
            composeRule.onAllNodesWithContentDescription("Ubah ukuran", substring = true, ignoreCase = true)
                .fetchSemanticsNodes().isEmpty()
        )

        // Drag position handle up and right; verify position updates, persists, and width stays fixed
        composeRule.onNodeWithTag("floating_drag_handle").assertIsDisplayed().performTouchInput {
            down(center)
            moveBy(Offset(45f, -120f))
            up()
        }
        composeRule.waitForIdle()

        assertTrue("Expected savedPosX >= 0f", savedPosX >= 0f)
        assertTrue("Expected savedPosY >= 0f", savedPosY >= 0f)
        assertTrue("Expected saved floatingPosX to increase", savedPosX > 0.20f)
        assertTrue("Expected saved floatingPosY to move upward", savedPosY < 0.60f)

        val containerBoundsAfter = composeRule.onNodeWithTag("floating_keyboard_container")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(containerBoundsAfter.left > containerBoundsBefore.left)
        assertTrue(containerBoundsAfter.top < containerBoundsBefore.top)
        assertTrue(
            "Floating width must remain unresizable",
            abs(containerBoundsAfter.width - expectedWidthPx) < 4f
        )
    }

    private class MemoryBackup : DeviceBackupStorage {
        var file: ByteArray? = null
        var reads = 0
        var writes = 0
        override fun read(folderUri: String): ByteArray? {
            reads++
            return file?.copyOf()
        }
        override fun replace(folderUri: String, bytes: ByteArray, expected: ByteArray?) {
            check(if (expected == null) file == null else file?.contentEquals(expected) == true)
            writes++
            file = bytes.copyOf()
        }
    }

    @Test
    fun deviceBackup_requiresUnlockAndNeverRewritesAnUnchangedFile() = runTest {
        val repo = newIsolatedRepo()
        repo.updateSettings { it.copy(floatingModeEnabled = true) }
        repo.addClipboardText("Klip uji")
        repo.createFolder("Kerja")
        repo.upsertDictionaryEntry("Kata uji", "ku", KeyboardLanguage.INDONESIAN.code, "local", "Kerja")
        val storage = MemoryBackup()
        val manager = DeviceDictionaryBackupManager(repo, storage, FakeCipher)
        val password = "sandi-uji"
        assertEquals(DeviceSyncResult.Locked, manager.syncNow())
        assertEquals(0, storage.reads)
        assertTrue(manager.unlockAndSync(password) is DeviceSyncResult.Synced)
        val bytes = requireNotNull(storage.file)
        assertTrue(bytes.isNotEmpty())
        val json = OpenPgpBackupCipher.decode(bytes, password.toByteArray())
        assertFalse(json.contains("Klip uji"))
        assertFalse(json.contains("floatingMode"))
        val payload = DeviceBackupPayload.decode(json)
        // Folder buatan ("Kerja") terenkripsi seperti folder non-snip lain:
        // word hanya label samaran 5 code point, nilai penuh ada di seed payload.
        assertEquals("Kata ", payload.entries.single().entry.word)
        assertEquals("Kata uji", payload.entries.single().seed)
        assertTrue("Kerja" in payload.folders)
        assertTrue(manager.syncNow() is DeviceSyncResult.Synced)
        assertEquals(1, storage.writes)
        manager.lock()
        assertEquals(DeviceSyncResult.Locked, manager.syncNow())
        assertTrue(manager.unlockAndSync("salah") is DeviceSyncResult.Error)
        assertEquals(1, storage.writes)
        assertEquals("Kata ", repo.getCurrentDictionary().single().word)
        assertEquals("Kata uji", SettingsRepository.secretValueOf(repo.getCurrentDictionary().single()))
        assertTrue(repo.settingsFlow.first().floatingModeEnabled)
    }

    @Test
    fun deviceBackup_mergesNewerEntriesAndTombstonesWithoutDroppingUnlistedEntries() = runTest {
        val repo = newIsolatedRepo()
        repo.upsertDictionaryEntry("Pertama", "a", KeyboardLanguage.INDONESIAN.code, "one")
        repo.upsertDictionaryEntry("Kedua", "b", KeyboardLanguage.INDONESIAN.code, "two")
        val rows = repo.getCurrentDictionary().associateBy { it.id }
        val deleted = rows.getValue("one").copy(deleted = true)
        val at = rows.values.maxOf { it.updatedAtMillis } + 1
        val added = PersonalDictionaryEntry(id = "three", word = "Ketiga", shortcut = "c", updatedAtMillis = at)
        val storage = MemoryBackup()
        val password = "sandi-uji"
        storage.file = OpenPgpBackupCipher.encode(DeviceBackupPayload(at, emptyList(), listOf(
            PortableBackupEntry(deleted), PortableBackupEntry(added)
        )).encode(), password.toByteArray())
        val manager = DeviceDictionaryBackupManager(repo, storage, FakeCipher)
        assertTrue(manager.unlockAndSync(password) is DeviceSyncResult.Synced)
        val merged = repo.getCurrentDictionary().associateBy { it.id }
        assertTrue(merged.getValue("one").deleted)
        assertEquals("Kedua", merged.getValue("two").word)
        assertEquals("Ketiga", merged.getValue("three").word)
        assertEquals(1, storage.writes)
        val restored = DeviceBackupPayload.decode(OpenPgpBackupCipher.decode(requireNotNull(storage.file), password.toByteArray()))
        assertEquals(3, restored.entries.size)
        // Payload rusak tidak digabung dan berkasnya ditulis ulang dari data lokal.
        storage.file = OpenPgpBackupCipher.encode("{}", password.toByteArray())
        assertTrue(manager.syncNow() is DeviceSyncResult.Synced)
        assertEquals(2, storage.writes)
        assertEquals(merged, repo.getCurrentDictionary().associateBy { it.id })
        val rewritten = DeviceBackupPayload.decode(OpenPgpBackupCipher.decode(requireNotNull(storage.file), password.toByteArray()))
        assertEquals(3, rewritten.entries.size)
        assertTrue(manager.syncNow() is DeviceSyncResult.Synced)
        assertEquals(2, storage.writes)
    }

    @Test
    fun settingsRepository_addClipboardText_neverAutoSavesNumbersOrGmail() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = SettingsRepository(context)

        repo.addClipboardText("penggunapanjang2026@gmail.com")
        repo.addClipboardText("081234567890")
        repo.addClipboardText("6281234567891")
        repo.addClipboardText("+6281234567892")

        // Nomor dan email dari clipboard tidak lagi disimpan otomatis ke kamus.
        val dictAfter = repo.getCurrentDictionary()
        assertTrue(dictAfter.none { !it.deleted && it.word.endsWith("@gmail.com") })
        assertTrue(dictAfter.none { !it.deleted && it.word == "081234567890" })
    }

    @Test
    fun keyboardView_copiedTextNeverAppearsInSuggestionBarAndRemainsInClipboardPanel() {
        var value = TextFieldValue("")
        val clipboardState = listOf(
            ClipboardItem(
                id = "clip_1",
                preview = "penggunapanjang2026@gmail.com",
                charCount = 29,
                timestampMillis = 500L
            ),
            ClipboardItem(
                id = "clip_2",
                preview = "081234567890",
                charCount = 12,
                timestampMillis = 400L
            )
        )
        val personal = listOf(
            PersonalDictionaryEntry(id = "p1", word = "Halo pagi", shortcut = "hp", updatedAtMillis = 10L)
        )
        val controller = KeyboardController(
            TextFieldImeTarget(
                getValue = { value },
                setValue = { value = it }
            )
        )
        controller.refreshState(KeyboardSettings(), personal)

        composeRule.setContent {
            KeyboardTheme {
                KeyboardView(
                    controller = controller,
                    settings = KeyboardSettings(),
                    personalEntries = personal,
                    clipboardItems = clipboardState,
                    onPasteClipboard = { text -> controller.pasteText(text, KeyboardSettings(), personal) },
                    onCopySelectionToClipboard = {},
                )
            }
        }

        composeRule.waitForIdle()
        // Copied text must NEVER appear inside the suggestion bar; personal dictionary suggestions stay undisturbed
        assertTrue(composeRule.onAllNodesWithTag("recent_clipboard_suggestion_chip").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("dismiss_recent_clipboard_button").fetchSemanticsNodes().isEmpty())
        // Tidak sedang mengetik: bilah saran kosong.
        assertEquals(0, composeRule.onAllNodesWithTag("suggestion_chip").fetchSemanticsNodes().size)

        // Copied items remain accessible and pasteable inside the Papan Klip panel (without X close button)
        composeRule.onNodeWithTag("ime_clipboard_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("clipboard_item_clip_1").assertIsDisplayed()
        composeRule.onNodeWithTag("clipboard_item_clip_2").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithContentDescription("Tutup Papan Klip").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithContentDescription("Tutup").fetchSemanticsNodes().isEmpty())

        composeRule.onNodeWithTag("clipboard_item_clip_2").performClick()
        composeRule.waitForIdle()
        assertEquals("081234567890", value.text)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun keyboardView_topBarSwappedAndFixedToolbarDoesNotShiftWhenSuggestionsChange() {
        var value = TextFieldValue("")
        val controller = KeyboardController(
            TextFieldImeTarget(
                getValue = { value },
                setValue = { value = it }
            )
        )

        composeRule.setContent {
            KeyboardTheme {
                KeyboardView(
                    controller = controller,
                    settings = KeyboardSettings(),
                    personalEntries = emptyList(),
                    clipboardItems = emptyList(),
                    onPasteClipboard = {},
                    onCopySelectionToClipboard = {},
                )
            }
        }

        composeRule.waitForIdle()
        val slotBoundsWithSuggestions = composeRule.onNodeWithTag("suggestion_strip_slot")
            .fetchSemanticsNode().boundsInRoot
        val toolbarBoundsWithSuggestions = composeRule.onNodeWithTag("ime_fixed_toolbar")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Suggestions must be on the left and toolbar on the right",
            slotBoundsWithSuggestions.right <= toolbarBoundsWithSuggestions.left + 1f
        )

        // Hide suggestions (e.g. password field) and verify right toolbar stays at exact same coordinates
        controller.configureForEditor(
            isPassword = true,
            actionType = runee.`fun`.keyboard.ime.EnterActionType.ENTER,
            settings = KeyboardSettings(),
            personalEntries = emptyList()
        )
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodesWithTag("suggestion_chip").fetchSemanticsNodes().size)

        val toolbarBoundsWithoutSuggestions = composeRule.onNodeWithTag("ime_fixed_toolbar")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(abs(toolbarBoundsWithSuggestions.left - toolbarBoundsWithoutSuggestions.left) < 1f)
        assertTrue(abs(toolbarBoundsWithSuggestions.right - toolbarBoundsWithoutSuggestions.right) < 1f)
        assertTrue(abs(toolbarBoundsWithSuggestions.width - toolbarBoundsWithoutSuggestions.width) < 1f)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun keyboardView_bottomRowOrderAndSpacebar80PercentTrimWithSymbolPanelGroups() {
        var value = TextFieldValue("")
        val controller = KeyboardController(
            TextFieldImeTarget(
                getValue = { value },
                setValue = { value = it }
            )
        )

        composeRule.setContent {
            KeyboardTheme {
                KeyboardView(
                    controller = controller,
                    settings = KeyboardSettings(),
                    personalEntries = emptyList(),
                    clipboardItems = emptyList(),
                    onPasteClipboard = {},
                    onCopySelectionToClipboard = {},
                )
            }
        }

        composeRule.waitForIdle()
        val ctrlBounds = composeRule.onNodeWithTag("key_ctrl").fetchSemanticsNode().boundsInRoot
        val symBounds = composeRule.onNodeWithTag("key_symbols").fetchSemanticsNode().boundsInRoot
        val spaceBounds = composeRule.onNodeWithTag("key_spacebar").fetchSemanticsNode().boundsInRoot
        val periodBounds = composeRule.onNodeWithTag("key_.").fetchSemanticsNode().boundsInRoot
        val enterBounds = composeRule.onNodeWithTag("key_enter").fetchSemanticsNode().boundsInRoot

        // Order: ?123 | Ctrl | Space | . | Enter (small newline arrow removed)
        assertTrue(composeRule.onAllNodesWithTag("key_newline").fetchSemanticsNodes().isEmpty())
        assertTrue(symBounds.right <= ctrlBounds.left + 1f)
        assertTrue(ctrlBounds.right <= spaceBounds.left + 1f)
        assertTrue(spaceBounds.right <= periodBounds.left + 1f)
        assertTrue(periodBounds.right <= enterBounds.left + 1f)
        assertTrue(composeRule.onAllNodesWithText("?123").fetchSemanticsNodes().isNotEmpty())
        // Ctrl and . share equal width (1.18665f each after 10% trim from 1.3185f)
        assertTrue(
            "Expected Ctrl and . widths to match, got Ctrl=${ctrlBounds.width}, .=${periodBounds.width}",
            kotlin.math.abs(ctrlBounds.width - periodBounds.width) <= 1f
        )
        // Spacebar 4.4725f (of 9.85f total => ~0.45) after trimming ~10% from all other bottom buttons
        val totalRowWidth = enterBounds.right - symBounds.left
        val spaceRatio = spaceBounds.width / totalRowWidth
        assertTrue("Expected enlarged spacebar ratio ~0.45, got $spaceRatio", spaceRatio in 0.42f..0.49f)

        // Open symbol panel via '?123': page 1 has 10 + 10 + 7 symbols flanked by fixed =\< (left) and Backspace (right)
        composeRule.onNodeWithTag("key_symbols").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("symbols_panel").assertIsDisplayed()
        val p1Row1 = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
        val p1Row2 = listOf("@", "#", "$", "_", "&", "-", "+", "(", ")", "/")
        val p1Row3 = listOf("*", "\"", "'", ":", ";", "!", "?")
        assertEquals(10, p1Row1.size)
        assertEquals(10, p1Row2.size)
        assertEquals(7, p1Row3.size)
        val panel1All = p1Row1 + p1Row2 + p1Row3
        assertEquals(27, panel1All.distinct().size)
        panel1All.forEach { sym ->
            composeRule.onNodeWithTag("key_$sym").assertIsDisplayed()
        }
        val switchBtn = composeRule.onNodeWithTag("symbol_page_switch").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val r3Backspace = composeRule.onNodeWithTag("key_backspace").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(composeRule.onAllNodesWithTag("key_symbols_lock").fetchSemanticsNodes().isEmpty())

        // Verify all 3 rows span flush left-to-right (switch button flush to key_1, backspace flush to key_0)
        val r1First = composeRule.onNodeWithTag("key_1").fetchSemanticsNode().boundsInRoot
        val r1Last = composeRule.onNodeWithTag("key_0").fetchSemanticsNode().boundsInRoot
        val r2First = composeRule.onNodeWithTag("key_@").fetchSemanticsNode().boundsInRoot
        val r2Last = composeRule.onNodeWithTag("key_/").fetchSemanticsNode().boundsInRoot
        val r3First = composeRule.onNodeWithTag("key_*").fetchSemanticsNode().boundsInRoot
        val r3Last = composeRule.onNodeWithTag("key_?").fetchSemanticsNode().boundsInRoot
        assertTrue(r1First.right < r1Last.left)
        assertTrue(abs(r2First.left - r1First.left) <= 2f)
        assertTrue(abs(r2Last.right - r1Last.right) <= 2f)
        assertTrue(abs(switchBtn.left - r1First.left) <= 2f)
        assertTrue(abs(r3Backspace.right - r1Last.right) <= 2f)
        assertTrue(switchBtn.right <= r3First.left + 1f)
        assertTrue(r3Last.right <= r3Backspace.left + 1f)
        assertTrue(r1First.bottom <= r2First.top + 1f)
        assertTrue(r2First.bottom <= r3First.top + 1f)
    }

    // Regresi: panel simbol tidak punya mode lock dan tidak otomatis kembali ke huruf setelah memilih simbol atau Spasi.
    @Test
    fun symbolPanel_staysOpenOnSymbolAndSpaceTap_untilAbcTapped() {
        var value = TextFieldValue("")
        val controller = KeyboardController(
            TextFieldImeTarget(
                getValue = { value },
                setValue = { value = it }
            )
        )

        composeRule.setContent {
            KeyboardTheme {
                KeyboardView(
                    controller = controller,
                    settings = KeyboardSettings(),
                    personalEntries = emptyList(),
                    clipboardItems = emptyList(),
                    onPasteClipboard = {},
                    onCopySelectionToClipboard = {},
                )
            }
        }

        composeRule.waitForIdle()
        // Klik 1 masuk panel simbol (tampil ABC tanpa mode lock)
        composeRule.onNodeWithTag("key_symbols").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("ABC").assertIsDisplayed()

        // Mengetuk simbol dan Spasi menjaga panel simbol tetap terbuka
        composeRule.onNodeWithTag("key_1").performClick()
        composeRule.onNodeWithTag("key_@").performClick()
        composeRule.onNodeWithTag("key_-").performClick()
        composeRule.onNodeWithTag("key_/").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("symbols_panel").assertIsDisplayed()
        assertEquals("1@-/", value.text)

        composeRule.onNodeWithTag("key_spacebar").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("symbols_panel").assertIsDisplayed()
        assertEquals("1@-/ ", value.text)

        // Ketuk ABC kembali ke huruf QWERTY
        composeRule.onNodeWithTag("key_symbols").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("key_q").assertIsDisplayed()
        composeRule.onNodeWithText("?123").assertIsDisplayed()
    }

    @Test
    fun symbolPages_haveThreePagesWithClickSwitchBottomLeftAndBackspaceBottomRight() {
        assertEquals(3, SYMBOLS_PAGES.size)
        val allSymbols = SYMBOLS_PAGES.flatten().flatten()
        SYMBOLS_PAGES.forEach { page ->
            assertEquals(3, page.size)
            assertEquals(10, page[0].size)
            assertEquals(10, page[1].size)
            assertEquals(7, page[2].size)
        }
        assertEquals(81, allSymbols.size)
        assertEquals(81, allSymbols.distinct().size)
        assertTrue(SYMBOLS_PAGES[1].flatten().contains("Tab"))
        assertTrue(SYMBOLS_PAGES[2].flatten().contains("≥"))
        assertTrue(SYMBOLS_PAGES[2].flatten().contains("Rp"))

        var value = TextFieldValue("ab", selection = TextRange(2))
        val target = TextFieldImeTarget(
            getValue = { value },
            setValue = { value = it }
        )
        val controller = KeyboardController(target)
        composeRule.setContent {
            KeyboardTheme {
                KeyboardView(
                    controller = controller,
                    settings = KeyboardSettings(),
                    personalEntries = emptyList(),
                    clipboardItems = emptyList(),
                    onPasteClipboard = {},
                    onCopySelectionToClipboard = {},
                )
            }
        }
        composeRule.waitForIdle()
        val qwertyBackspaceBounds = composeRule.onNodeWithTag("key_backspace").fetchSemanticsNode().boundsInRoot
        // Klik ?123 untuk masuk panel simbol
        composeRule.onNodeWithTag("key_symbols").performClick()
        composeRule.waitForIdle()

        // Halaman 1: tombol tetap =\< (kiri bawah) & ⌫ (kanan bawah sejajar QWERTY); tekan-lama 1 menyisipkan "1. ".
        composeRule.onNodeWithTag("key_1").assertIsDisplayed()
        composeRule.onNodeWithTag("symbol_page_switch").assertIsDisplayed()
        val sym1BackspaceBounds = composeRule.onNodeWithTag("key_backspace").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertEquals(qwertyBackspaceBounds.left, sym1BackspaceBounds.left, 1f)
        assertEquals(qwertyBackspaceBounds.right, sym1BackspaceBounds.right, 1f)
        assertEquals(qwertyBackspaceBounds.top, sym1BackspaceBounds.top, 1f)
        assertEquals(qwertyBackspaceBounds.bottom, sym1BackspaceBounds.bottom, 1f)
        composeRule.onNodeWithTag("key_backspace").performClick()
        composeRule.waitForIdle()
        assertEquals("a", value.text)
        composeRule.onNodeWithTag("key_1").performTouchInput { longClick() }
        composeRule.waitForIdle()
        assertEquals("a1. ", value.text)
        assertEquals(TextRange(4), value.selection)

        // Klik tombol =\< -> Halaman 2 (Dev/Cmd)
        composeRule.onNodeWithTag("symbol_page_switch").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("key_%").assertIsDisplayed()
        composeRule.onNodeWithTag("key_=").assertIsDisplayed()
        composeRule.onNodeWithTag("key_Tab").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(android.view.KeyEvent.KEYCODE_TAB, target.lastSentSpecialKeyCode)
        composeRule.onNodeWithTag("key_<").assertIsDisplayed().performTouchInput { longClick() }
        composeRule.waitForIdle()
        assertEquals("a1. <>", value.text)
        assertEquals(TextRange(5), value.selection)
        composeRule.onNodeWithTag("key_Del").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals("a1. <", value.text)

        // Klik tombol =\< -> Halaman 3 (Math & Currency), lalu klik lagi -> kembali ke Halaman 1
        composeRule.onNodeWithTag("symbol_page_switch").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("key_≥").assertIsDisplayed()
        composeRule.onNodeWithTag("key_Rp").assertIsDisplayed()
        composeRule.onNodeWithTag("symbol_page_switch").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("key_1").assertIsDisplayed()
        composeRule.onNodeWithTag("symbols_panel").assertIsDisplayed()
    }

    @Test
    fun keyboardView_aiBarShowsOnSelectionAndUndoRestoresOriginalText() {
        var value = TextFieldValue("halo kbr", selection = TextRange(0, 8))
        val controller = KeyboardController(
            TextFieldImeTarget(
                getValue = { value },
                setValue = { value = it }
            )
        )
        controller.syncSelectedPreviewFromTarget(hasSelectionHint = true)
        var capturedAction: runee.`fun`.keyboard.data.AiTextAction? = null

        composeRule.setContent {
            KeyboardTheme {
                KeyboardView(
                    controller = controller,
                    settings = KeyboardSettings(hasGeminiApiKey = true),
                    personalEntries = emptyList(),
                    clipboardItems = emptyList(),
                    onPasteClipboard = {},
                    onCopySelectionToClipboard = {},
                    onAiActionTap = { capturedAction = it },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ai_actions_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_action_fix").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("ai_action_translate").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_action_formal").assertIsDisplayed()
        assertEquals(runee.`fun`.keyboard.data.AiTextAction.FIX, capturedAction)

        // Simulasikan hasil AI dan Undo lokal 1-ketuk
        val reqGen = controller.beginAiRequest(runee.`fun`.keyboard.data.AiTextAction.FIX)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ai_loading_bar").assertIsDisplayed()
        assertTrue(controller.applyAiResult("Halo, apa kabar?", "halo kbr", reqGen))
        composeRule.waitForIdle()
        assertEquals("Halo, apa kabar?", value.text)
        composeRule.onNodeWithTag("ai_undo_chip").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals("halo kbr", value.text)
    }

    @Test
    fun keyboardView_longClipboardHidesFromSuggestionBarAndShowsPreviewPlusCountInGrid() {
        var value = TextFieldValue("")
        val longPreview = "Awal teks panjang " + "A".repeat(179) + "..."
        val items = listOf(
            ClipboardItem(id = "long_1", preview = longPreview, charCount = 25_000, timestampMillis = 999L)
        )
        val controller = KeyboardController(
            TextFieldImeTarget(
                getValue = { value },
                setValue = { value = it }
            )
        )

        composeRule.setContent {
            KeyboardTheme {
                KeyboardView(
                    controller = controller,
                    settings = KeyboardSettings(),
                    personalEntries = emptyList(),
                    clipboardItems = items,
                    onPasteClipboard = {},
                    onCopySelectionToClipboard = {},
                )
            }
        }

        composeRule.waitForIdle()
        // Long copied text must NEVER be shown inside top suggestion bar
        assertTrue(composeRule.onAllNodesWithTag("recent_clipboard_suggestion_chip").fetchSemanticsNodes().isEmpty())
        assertEquals(0, composeRule.onAllNodesWithTag("suggestion_chip").fetchSemanticsNodes().size)

        // Open clipboard grid -> shows preview + character count badge
        composeRule.onNodeWithTag("ime_clipboard_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("clipboard_item_long_1").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText(resString(R.string.clip_char_count, 25000)).fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun clipboardMemoryStore_storesAndLoadsMultiHundredThousandCharTextWithoutTruncation() {
        val db = runee.`fun`.keyboard.data.InMemoryClipboardBackingStore()
        db.clearAll()

        val hugeText = "Awal teks super panjang 😀 " + "B".repeat(349_950) + " Akhir"
        // Harus waktu sekarang: klip dengan timestamp lama sudah kedaluwarsa (TTL 1 jam).
        val saved = db.saveClipboardText(rawText = hugeText, nowMillis = System.currentTimeMillis())
        assertNotNull(saved)

        val previews = db.getPreviews(limit = 15)
        assertEquals(1, previews.size)
        assertEquals(hugeText.length, previews.first().charCount)
        assertTrue(previews.first().preview.length <= runee.`fun`.keyboard.data.TextChunker.PREVIEW_MAX_CHARS)
        assertTrue(previews.first().preview.endsWith("..."))

        val loadedFull = db.getFullText(previews.first().id)
        assertEquals(hugeText, loadedFull)
        db.clearAll()
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun keyboardView_fastMultiTouchRolloverAndDriftDoNotDropKeys() {
        var value = TextFieldValue("")
        val settings = KeyboardSettings()
        val controller = KeyboardController(
            TextFieldImeTarget(
                getValue = { value },
                setValue = { value = it }
            )
        )

        composeRule.setContent {
            KeyboardTheme {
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
        val hNode = composeRule.onNodeWithTag("key_h").fetchSemanticsNode()
        val origin = hNode.boundsInRoot.topLeft
        val hPos = hNode.boundsInRoot.center - origin
        val aPos = composeRule.onNodeWithTag("key_a").fetchSemanticsNode().boundsInRoot.center - origin
        val lPos = composeRule.onNodeWithTag("key_l").fetchSemanticsNode().boundsInRoot.center - origin
        val oPos = composeRule.onNodeWithTag("key_o").fetchSemanticsNode().boundsInRoot.center - origin
        val spacePos = composeRule.onNodeWithTag("key_spacebar").fetchSemanticsNode().boundsInRoot.center - origin

        // Interleaved multi-touch rollover: finger 2 presses next key BEFORE finger 1 lifts,
        // plus realistic fast-thumb drift while lifting. Zero keys should be dropped.
        composeRule.onNodeWithTag("key_h").performTouchInput {
            down(pointerId = 0, position = hPos)
            down(pointerId = 1, position = aPos)
            up(pointerId = 0)
            down(pointerId = 2, position = lPos)
            moveTo(pointerId = 1, position = aPos + Offset(42f, 18f))
            up(pointerId = 1)
            down(pointerId = 3, position = oPos)
            up(pointerId = 2)
            up(pointerId = 3)
            // Rollover across spacebar too
            down(pointerId = 4, position = spacePos)
            up(pointerId = 4)
        }
        composeRule.waitForIdle()
        assertEquals("halo ", value.text)
    }

    @Test
    fun inputConnectionImeTarget_burstTypingSelectionUpdatesKeepLocalCacheWarm() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val editable = android.text.Editable.Factory.getInstance().newEditable("")
        val dummyView = android.view.View(context)
        val ic = object : android.view.inputmethod.BaseInputConnection(dummyView, true) {
            override fun getEditable(): android.text.Editable = editable
        }
        val target = runee.`fun`.keyboard.ime.KeyboardImeService.InputConnectionImeTarget(
            icProvider = { ic },
            onOpenSettings = {}
        )
        target.onSelectionUpdated(0, 0)

        // Rapid burst of 4 commits before any onUpdateSelection arrives back from app thread
        target.commitText("h")
        target.commitText("a")
        target.commitText("l")
        target.commitText("o")

        assertEquals(false, target.onSelectionUpdated(1, 1))
        assertEquals(false, target.onSelectionUpdated(2, 2))
        assertEquals(false, target.onSelectionUpdated(3, 3))
        assertEquals(false, target.onSelectionUpdated(4, 4))

        // Setelah antrean edit sendiri kosong, lompatan kursor eksternal langsung terdeteksi tanpa jendela waktu.
        assertEquals(true, target.onSelectionUpdated(0, 0))
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun keyboardView_overlappingTwoFingerReversedUpCommitsInDownOrder() {
        var value = TextFieldValue("")
        val settings = KeyboardSettings()
        val controller = KeyboardController(
            TextFieldImeTarget(
                getValue = { value },
                setValue = { value = it }
            )
        )

        composeRule.setContent {
            KeyboardTheme {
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
        val dNode = composeRule.onNodeWithTag("key_d").fetchSemanticsNode()
        val origin = dNode.boundsInRoot.topLeft
        val dPos = dNode.boundsInRoot.center - origin
        val iPos = composeRule.onNodeWithTag("key_i").fetchSemanticsNode().boundsInRoot.center - origin

        // Two-finger overlap where finger 1 releases BEFORE finger 0:
        // DOWN(d) -> DOWN(i) -> UP(i) -> UP(d) MUST commit "di", not "id".
        composeRule.onNodeWithTag("key_d").performTouchInput {
            down(pointerId = 0, position = dPos)
            down(pointerId = 1, position = iPos)
            up(pointerId = 1)
            up(pointerId = 0)
        }
        composeRule.waitForIdle()
        assertEquals("di", value.text)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun settingsScreen_showsCompactHeaderLinksWithoutAiPrompt() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = SettingsRepository(context)
        val mainViewModel = runee.`fun`.keyboard.ui.MainViewModel(repo)

        composeRule.setContent {
            KeyboardTheme(darkTheme = false) {
                runee.`fun`.keyboard.ui.screens.SettingsScreen(
                    viewModel = mainViewModel,
                    settings = KeyboardSettings(),
                    dictionary = emptyList(),
                    imeStatus = runee.`fun`.keyboard.ui.ImeActivationStatus.ACTIVE_DEFAULT,
                    onOpenDictionary = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("open_device_backup_sheet_button").assertIsDisplayed()
        composeRule.onNodeWithTag("home_guide_card").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("Device Backup").fetchSemanticsNodes().isNotEmpty())
        assertTrue(composeRule.onAllNodesWithText("Google Drive").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Online Guide").fetchSemanticsNodes().isNotEmpty())
        assertTrue(composeRule.onAllNodesWithText("Prompt AI Umum").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("ai_dictionary_prompt_card").fetchSemanticsNodes().isEmpty())
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun settingsScreen_ordersDeviceBackupFirstWebsiteSecondAndOmitsPersonalizationSection() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = SettingsRepository(context)
        val vm = MainViewModel(repo)

        composeRule.setContent {
            KeyboardTheme(darkTheme = false) {
                val settingsState by vm.settings.collectAsState()
                SettingsScreen(
                    viewModel = vm,
                    settings = settingsState,
                    dictionary = emptyList(),
                    imeStatus = ImeActivationStatus.ACTIVE_DEFAULT,
                    onOpenDictionary = {},
                    onOpenDeviceBackupSheet = {}
                )
            }
        }

        composeRule.waitForIdle()
        val backupBounds = composeRule.onNodeWithTag("open_device_backup_sheet_button").fetchSemanticsNode().boundsInRoot
        val websiteBounds = composeRule.onNodeWithTag("home_guide_card").fetchSemanticsNode().boundsInRoot
        val enableBounds = composeRule.onNodeWithTag("enable_ime_button").fetchSemanticsNode().boundsInRoot
        assertTrue("Device Backup card must be #1 at top", backupBounds.bottom <= websiteBounds.top + 1f)
        assertTrue("Website must be #2 above IME status", websiteBounds.bottom <= enableBounds.top + 1f)

        // Personalization card and swap switches must NOT exist in Settings
        assertTrue(composeRule.onAllNodesWithTag("personalization_card").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("toggle_swap_period_comma").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("toggle_swap_symbol_panels").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Personalisasi Keyboard").fetchSemanticsNodes().isEmpty())
    }

    @Test
    @Config(qualifiers = "w411dp-h1300dp")
    fun dictionaryScreen_simpleFileManagerGridFoldersOnlySelectsMovesAndDeletes() {
        val entries = listOf(
            PersonalDictionaryEntry(id = "e_root", word = "Salam hangat", shortcut = "sh", folder = "", updatedAtMillis = 10L),
            PersonalDictionaryEntry(id = "e_kerja", word = "Mohon ditunggu sebentar", shortcut = "mds", folder = "Kerja", updatedAtMillis = 13L),
        )
        val folders = listOf("Kerja")
        composeRule.setContent {
            KeyboardTheme(darkTheme = false) {
                DictionaryScreen(
                    settings = KeyboardSettings(),
                    dictionary = entries,
                    folders = folders,
                    onUpsertEntry = { _, _, _, _, _, _, _, _, _, _ -> },
                )
            }
        }

        composeRule.waitForIdle()
        // All 6 primary folders + custom folder + root entry fit in a single frame for deterministic bounds checks
        val frasaBounds = composeRule.onNodeWithTag("folder_item_phrs").fetchSemanticsNode().boundsInRoot
        val sandiBounds = composeRule.onNodeWithTag("folder_item_pwd").fetchSemanticsNode().boundsInRoot
        val a2fBounds = composeRule.onNodeWithTag("folder_item_mfa").fetchSemanticsNode().boundsInRoot
        val envBounds = composeRule.onNodeWithTag("folder_item_env").fetchSemanticsNode().boundsInRoot
        val tmpBounds = composeRule.onNodeWithTag("folder_item_tmp").fetchSemanticsNode().boundsInRoot
        val balasanBounds = composeRule.onNodeWithTag("folder_item_snip").fetchSemanticsNode().boundsInRoot
        val kerjaBounds = composeRule.onNodeWithTag("folder_item_Kerja").fetchSemanticsNode().boundsInRoot
        val rootEntryBounds = composeRule.onNodeWithTag("dictionary_item_e_root").fetchSemanticsNode().boundsInRoot

        // Grid 2 kolom: urutan folder tetap, dibaca kiri-ke-kanan lalu turun.
        assertTrue("snip must be left of mfa in first grid row",
            balasanBounds.right <= a2fBounds.left + 1f &&
                kotlin.math.abs(balasanBounds.top - a2fBounds.top) <= 1f)
        assertTrue("pwd/env grid row must be below snip/mfa",
            a2fBounds.bottom <= sandiBounds.top + 1f &&
                sandiBounds.right <= envBounds.left + 1f)
        assertTrue("phrs/tmp grid row must be below pwd/env",
            envBounds.bottom <= frasaBounds.top + 1f &&
                frasaBounds.right <= tmpBounds.left + 1f)
        assertTrue("custom folders must be below primary grid rows",
            tmpBounds.bottom <= kerjaBounds.top + 1f)
        assertTrue("Custom folders must be above unfoldered entries", kerjaBounds.bottom <= rootEntryBounds.top + 1f)

        // None of the primary folders show a rename icon
        SettingsRepository.PRIMARY_FOLDERS.forEach { primary ->
            assertTrue(
                "Primary folder '$primary' must not show a rename icon",
                composeRule.onAllNodesWithTag("folder_rename_$primary").fetchSemanticsNodes().isEmpty()
            )
        }
        composeRule.onNodeWithTag("folder_rename_Kerja").assertIsDisplayed()
        // Root tidak punya toolbar lagi; tambah folder dilakukan dari dalam kamus
        assertTrue(composeRule.onAllNodesWithTag("add_folder_button").fetchSemanticsNodes().isEmpty())

        // Open Balasan Cepat -> breadcrumb tampil di dalam folder utama
        composeRule.onNodeWithTag("folder_item_snip").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("folder_breadcrumb_bar").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("add_folder_button").fetchSemanticsNodes().isEmpty())

        // Navigate back to Utama
        composeRule.onNodeWithTag("breadcrumb_root").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("folder_item_mfa").assertIsDisplayed()

        // Long-pressing a primary folder must NOT enter selection mode or open the folder
        composeRule.onNodeWithTag("folder_item_mfa").performTouchInput { longClick() }
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithTag("selection_action_bar").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("folder_breadcrumb_bar").fetchSemanticsNodes().isEmpty())

        // Multi-select mode (long press) -> Pilih Semua selects ONLY custom folder Kerja + e_root (2 dipilih, excluding 6 primary folders)
        composeRule.onNodeWithTag("folder_item_Kerja").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("selection_action_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("select_all_items_button").performClick()
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithText("2 selected").fetchSemanticsNodes().isNotEmpty())

        // Tapping a primary folder in selection mode does NOT select it
        composeRule.onNodeWithTag("folder_item_mfa").performClick()
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithText("2 selected").fetchSemanticsNodes().isNotEmpty())

    }

    @Test
    @Config(qualifiers = "w411dp-h1150dp")
    fun dictionaryScreen_rootHidesToolbarAndShowsShortcutOnlyChip() {
        val entries = listOf(
            PersonalDictionaryEntry(id = "r1", word = "Gunakan gh", shortcut = "gh", folder = "", updatedAtMillis = 10L),
            PersonalDictionaryEntry(id = "r2", word = "Tanpa kode", shortcut = "", folder = "Kerja", updatedAtMillis = 11L)
        )

        composeRule.setContent {
            KeyboardTheme(darkTheme = false) {
                DictionaryScreen(
                    settings = KeyboardSettings(),
                    dictionary = entries,
                    folders = listOf("Kerja"),
                    onUpsertEntry = { _, _, _, _, _, _, _, _, _, _ -> },
                )
            }
        }
        composeRule.waitForIdle()

        // Root: toolbar hilang, termasuk tombol checklist
        assertTrue(composeRule.onAllNodesWithTag("add_folder_button").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("add_dictionary_button").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("regenerate_shortcuts_button").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("toggle_selection_mode_button").fetchSemanticsNodes().isEmpty())

        // Chip preview hanya menampilkan pintasan
        assertTrue(composeRule.onAllNodesWithText("Pintasan: gh").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("gh").fetchSemanticsNodes().isNotEmpty())
        assertTrue(composeRule.onAllNodesWithText("Tanpa pintasan").fetchSemanticsNodes().isEmpty())
    }

    @Test
    @Config(qualifiers = "w411dp-h1150dp")
    fun dictionaryScreen_insideFolderShowsAddButton() {
        val entries = listOf(
            PersonalDictionaryEntry(id = "k1", word = "Rapat pagi", shortcut = "rp", folder = "Kerja", updatedAtMillis = 10L)
        )

        composeRule.setContent {
            KeyboardTheme(darkTheme = false) {
                DictionaryScreen(
                    settings = KeyboardSettings(),
                    dictionary = entries,
                    folders = listOf("Kerja"),
                    onUpsertEntry = { _, _, _, _, _, _, _, _, _, _ -> },
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("folder_item_Kerja").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("add_dictionary_button").assertIsDisplayed()

    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun keyboardView_showsPersonalShortcutInPasswordFieldAndCommitsWithoutTrailingSpace() {
        var buffer = ""
        // Simulated password field: getTextBeforeCursor always returns empty string (masked/hidden)
        val maskedPasswordTarget = object : runee.`fun`.keyboard.ime.ImeTarget {
            override fun getTextBeforeCursor(n: Int): String = ""
            override fun getSelectedText(): String = ""
            override fun commitText(text: String) {
                buffer += text
            }
            override fun deleteBeforeCursor(count: Int) {
                buffer = buffer.dropLast(count.coerceAtMost(buffer.length))
            }
            override fun replaceWordBeforeCursor(oldWordLength: Int, newText: String) {
                buffer = buffer.dropLast(oldWordLength.coerceAtMost(buffer.length)) + newText
            }
            override fun moveCursor(delta: Int, extendSelection: Boolean) {}
            override fun selectAll() {}
            override fun performEnterAction(actionType: runee.`fun`.keyboard.ime.EnterActionType) {}
        }
        val personal = listOf(
            PersonalDictionaryEntry(id = "pwd1", word = "Rahasia!2026", shortcut = "pwd", updatedAtMillis = 10L)
        )
        val controller = KeyboardController(maskedPasswordTarget)
        controller.configureForEditor(
            isPassword = true,
            actionType = runee.`fun`.keyboard.ime.EnterActionType.DONE,
            settings = KeyboardSettings(),
            personalEntries = personal
        )

        composeRule.setContent {
            KeyboardTheme {
                KeyboardView(
                    controller = controller,
                    settings = KeyboardSettings(),
                    personalEntries = personal,
                    clipboardItems = emptyList(),
                    onPasteClipboard = {},
                    onCopySelectionToClipboard = {}
                )
            }
        }

        composeRule.waitForIdle()
        // Empty password field shows no idle suggestions
        assertEquals(0, composeRule.onAllNodesWithTag("suggestion_chip").fetchSemanticsNodes().size)

        // Type shortcut "pwd" into password box -> personal dictionary suggestion chip appears!
        composeRule.onNodeWithTag("key_p").performClick()
        composeRule.onNodeWithTag("key_w").performClick()
        composeRule.onNodeWithTag("key_d").performClick()
        composeRule.waitForIdle()
        assertEquals("pwd", buffer)
        // Bilah pwd menampilkan "…" lalu 3 karakter akhir; sisipan tetap kata sandi utuh.
        composeRule.onNodeWithText("…026").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // Replaces "pwd" cleanly with NO trailing space
        assertEquals("Rahasia!2026", buffer)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun keyboardView_keepsStandardCommaBottomRowWithoutLongPressPopup() {
        var value = TextFieldValue("")
        val settings = KeyboardSettings()
        val controller = KeyboardController(
            TextFieldImeTarget(
                getValue = { value },
                setValue = { value = it }
            )
        )

        composeRule.setContent {
            KeyboardTheme {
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
        // Bottom punctuation is '.' on tap and opens compact 2x6 popup (default ',') on long-press
        assertTrue(composeRule.onAllNodesWithTag("key_,").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("key_.").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(".", value.text)

        composeRule.onNodeWithTag("key_.").performTouchInput { down(center) }
        composeRule.mainClock.advanceTimeBy(600L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("period_longpress_popup").assertIsDisplayed()
        composeRule.onNodeWithTag("key_.").performTouchInput { up() }
        composeRule.waitForIdle()
        assertEquals(".,", value.text)

        // ?123 opens the single symbol panel; '?' inserts a symbol
        composeRule.onNodeWithTag("key_symbols").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("symbols_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("key_?").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(".,?", value.text)
        assertTrue(composeRule.onAllNodesWithTag("key_✓").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun inputConnectionImeTarget_codeEditorBackspaceDispatchesKeycodeDelWithoutNoOp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dummyView = android.view.View(context)
        val sentKeyEvents = mutableListOf<android.view.KeyEvent>()
        var committedTexts = mutableListOf<String>()
        var fakeSelectedText: String? = null
        var fakeCommitSuccess = false

        val webCodeEditorIc = object : android.view.inputmethod.BaseInputConnection(dummyView, false) {
            override fun getTextBeforeCursor(n: Int, flags: Int): CharSequence = ""
            override fun getSelectedText(flags: Int): CharSequence? = fakeSelectedText
            override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean = false
            override fun deleteSurroundingTextInCodePoints(beforeLength: Int, afterLength: Int): Boolean = false
            override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
                committedTexts.add(text?.toString().orEmpty())
                return fakeCommitSuccess
            }
            override fun sendKeyEvent(event: android.view.KeyEvent?): Boolean {
                if (event != null) sentKeyEvents.add(event)
                return true
            }
        }

        val target = runee.`fun`.keyboard.ime.KeyboardImeService.InputConnectionImeTarget(
            icProvider = { webCodeEditorIc },
            onOpenSettings = {}
        )
        target.onEditorStarted(isRawOrWebCodeEditor = true)
        // Stale non-zero selection range from editor startup, while live getSelectedText is empty
        target.onSelectionUpdated(0, 5)

        target.deleteSingleCodePointBeforeCursor()
        assertTrue("Stale selection must not commitText(\"\", 1)", committedTexts.isEmpty())
        assertEquals(2, sentKeyEvents.size)
        assertEquals(android.view.KeyEvent.ACTION_DOWN, sentKeyEvents[0].action)
        assertEquals(android.view.KeyEvent.KEYCODE_DEL, sentKeyEvents[0].keyCode)
        assertEquals(android.view.KeyEvent.ACTION_UP, sentKeyEvents[1].action)
        assertEquals(android.view.KeyEvent.KEYCODE_DEL, sentKeyEvents[1].keyCode)

        // When actual selection exists and commitText("", 1) returns false, falls back to KEYCODE_DEL
        sentKeyEvents.clear()
        fakeSelectedText = "selectedCode"
        target.deleteBeforeCursor(1)
        assertEquals(listOf(""), committedTexts)
        assertEquals(2, sentKeyEvents.size)
        assertEquals(android.view.KeyEvent.KEYCODE_DEL, sentKeyEvents[0].keyCode)
    }

    // Jangan pakai lebar + tinggi sekaligus: kombinasi itu membuat dialog berisi TextField
    // (dialog ubah nama folder) macet di "infinite composition loop" di Robolectric (issue #8460).
    @Test
    @Config(qualifiers = "h1150dp")
    fun dictionaryScreen_deleteActionsAlwaysRequireConfirmation() {
        val entries = listOf(
            PersonalDictionaryEntry(id = "e1", word = "Halo dunia", shortcut = "hd", folder = "", updatedAtMillis = 10L)
        )
        val folders = listOf("FolderKosong")
        var deletedCalls = 0
        var lastDeletedEntries = emptySet<String>()
        var lastDeletedFolders = emptySet<String>()

        composeRule.setContent {
            KeyboardTheme(darkTheme = false) {
                DictionaryScreen(
                    settings = KeyboardSettings(),
                    dictionary = entries,
                    folders = folders,
                    onUpsertEntry = { _, _, _, _, _, _, _, _, _, _ -> },
                    onDeleteItems = { entryIds, folderPaths ->
                        deletedCalls++
                        lastDeletedEntries = entryIds
                        lastDeletedFolders = folderPaths
                    }
                )
            }
        }

        composeRule.waitForIdle()

        // 1. Delete custom folder via multi-select -> MUST show confirmation dialog, NOT delete immediately
        composeRule.onNodeWithTag("folder_item_FolderKosong").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("delete_selected_button").performClick()
        composeRule.waitForIdle()

        assertEquals(0, deletedCalls)
        assertTrue(composeRule.onAllNodesWithText("Move to trash?").fetchSemanticsNodes().isNotEmpty())
        composeRule.onNodeWithTag("confirm_delete_items_button").assertIsDisplayed()

        // Dismiss with Batal -> nothing deleted
        composeRule.onAllNodesWithText("Cancel")[0].performClick()
        composeRule.waitForIdle()
        assertEquals(0, deletedCalls)

        // Confirm delete folder -> deletes after confirmation
        composeRule.onNodeWithTag("delete_selected_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_delete_items_button").performClick()
        composeRule.waitForIdle()

        assertEquals(1, deletedCalls)
        assertEquals(setOf("FolderKosong"), lastDeletedFolders)
        assertTrue(lastDeletedEntries.isEmpty())

        // 2. Delete entry via SelectionActionBar -> MUST show confirmation dialog
        composeRule.onNodeWithTag("dictionary_item_e1").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("delete_selected_button").performClick()
        composeRule.waitForIdle()
        assertEquals(1, deletedCalls)
        composeRule.onNodeWithTag("confirm_delete_items_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        assertEquals(2, deletedCalls)
        assertEquals(setOf("e1"), lastDeletedEntries)

        // 3. Custom folder: ikon ubah nama langsung membuka dialog, tanpa "Move" dan "Delete Folder"
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithTag("folder_rename_FolderKosong").performClick()
        composeRule.mainClock.advanceTimeBy(500L)
        assertTrue(composeRule.onAllNodesWithText("Rename Folder").fetchSemanticsNodes().isNotEmpty())
        assertTrue(composeRule.onAllNodesWithText("Move").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("folder_delete_FolderKosong").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Delete Folder").fetchSemanticsNodes().isEmpty())
    }

    @Test
    @Config(qualifiers = "w411dp-h2200dp")
    fun dictionaryScreen_sortsShortcutBearingEntriesAbovePlainEntries() {
        val entries = listOf(
            PersonalDictionaryEntry(id = "plain_a", word = "Alamat biasa", shortcut = "", folder = "", updatedAtMillis = 100L),
            PersonalDictionaryEntry(id = "sc_z", word = "Zebra salam", shortcut = "zs", folder = "", updatedAtMillis = 10L),
            PersonalDictionaryEntry(id = "plain_b", word = "Berkas umum", shortcut = "", folder = "", updatedAtMillis = 90L),
            PersonalDictionaryEntry(id = "sc_a", word = "Atas perhatian", shortcut = "ap", folder = "", updatedAtMillis = 20L)
        )

        composeRule.setContent {
            KeyboardTheme(darkTheme = false) {
                DictionaryScreen(
                    settings = KeyboardSettings(),
                    dictionary = entries,
                    folders = emptyList(),
                    onUpsertEntry = { _, _, _, _, _, _, _, _, _, _ -> },
                )
            }
        }

        composeRule.waitForIdle()
        val scABounds = composeRule.onNodeWithTag("dictionary_item_sc_a").fetchSemanticsNode().boundsInRoot
        val scZBounds = composeRule.onNodeWithTag("dictionary_item_sc_z").fetchSemanticsNode().boundsInRoot
        val plainABounds = composeRule.onNodeWithTag("dictionary_item_plain_a").fetchSemanticsNode().boundsInRoot
        val plainBBounds = composeRule.onNodeWithTag("dictionary_item_plain_b").fetchSemanticsNode().boundsInRoot

        assertTrue("Shortcut 'Atas perhatian' must be above shortcut 'Zebra salam'", scABounds.bottom <= scZBounds.top + 1f)
        assertTrue("Shortcut 'Zebra salam' must be above plain 'Alamat biasa'", scZBounds.bottom <= plainABounds.top + 1f)
        assertTrue("Plain 'Alamat biasa' must be above plain 'Berkas umum'", plainABounds.bottom <= plainBBounds.top + 1f)
    }

    @Test
    fun inputConnectionImeTarget_reliableEnterAndNewlineFallbacks() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dummyView = android.view.View(context)
        val sentKeyEvents = mutableListOf<android.view.KeyEvent>()
        val committedTexts = mutableListOf<String>()
        val editorActions = mutableListOf<Int>()
        var performEditorActionResult = false
        var sendKeyEventResult = true
        var commitTextResult = true

        val testIc = object : android.view.inputmethod.BaseInputConnection(dummyView, true) {
            override fun performEditorAction(editorAction: Int): Boolean {
                editorActions.add(editorAction)
                return performEditorActionResult
            }
            override fun sendKeyEvent(event: android.view.KeyEvent?): Boolean {
                if (event != null) sentKeyEvents.add(event)
                return sendKeyEventResult
            }
            override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
                committedTexts.add(text?.toString().orEmpty())
                return commitTextResult
            }
        }

        val target = runee.`fun`.keyboard.ime.KeyboardImeService.InputConnectionImeTarget(
            icProvider = { testIc },
            onOpenSettings = {}
        )

        // 1. insertNewline on normal editor commits "\n"
        target.onEditorStarted(isRawOrWebCodeEditor = false)
        target.insertNewline()
        assertEquals(listOf("\n"), committedTexts)
        assertTrue(sentKeyEvents.isEmpty())

        // 2. performEnterAction(SEARCH) when performEditorAction returns false -> falls back to hardware ENTER with non-zero uptimeMillis
        committedTexts.clear()
        target.performEnterAction(runee.`fun`.keyboard.ime.EnterActionType.SEARCH)
        assertEquals(listOf(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH), editorActions)
        assertEquals(2, sentKeyEvents.size)
        assertEquals(android.view.KeyEvent.KEYCODE_ENTER, sentKeyEvents[0].keyCode)
        assertTrue("KeyEvent downTime must be non-zero uptimeMillis", sentKeyEvents[0].downTime > 0L)

        // 3. When both performEditorAction and sendKeyEvent return false -> falls back to commitText("\n")
        sentKeyEvents.clear()
        committedTexts.clear()
        sendKeyEventResult = false
        target.performEnterAction(runee.`fun`.keyboard.ime.EnterActionType.SEND)
        assertEquals(listOf("\n"), committedTexts)

        // 4. When performEditorAction succeeds -> does not send duplicate key events or "\n"
        sentKeyEvents.clear()
        committedTexts.clear()
        performEditorActionResult = true
        sendKeyEventResult = true
        target.performEnterAction(runee.`fun`.keyboard.ime.EnterActionType.GO)
        assertTrue(sentKeyEvents.isEmpty())
        assertTrue(committedTexts.isEmpty())
    }

    @Test
    fun inputConnectionImeTarget_jsonCodeEditorSilentNoOpFallsBackToKeycodeDel() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dummyView = android.view.View(context)
        val sentKeyEvents = mutableListOf<android.view.KeyEvent>()
        var jsonBuffer = "{\"key\":\"val\"}"

        // Simulate a JSON/code editor that falsely returns true from deleteSurroundingText* without editing text
        val lyingJsonEditorIc = object : android.view.inputmethod.BaseInputConnection(dummyView, true) {
            override fun getTextBeforeCursor(n: Int, flags: Int): CharSequence = jsonBuffer.takeLast(n)
            override fun getSelectedText(flags: Int): CharSequence? = null
            override fun deleteSurroundingTextInCodePoints(beforeLength: Int, afterLength: Int): Boolean = true
            override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean = true
            override fun sendKeyEvent(event: android.view.KeyEvent?): Boolean {
                if (event != null) {
                    sentKeyEvents.add(event)
                    if (event.action == android.view.KeyEvent.ACTION_DOWN &&
                        event.keyCode == android.view.KeyEvent.KEYCODE_DEL &&
                        jsonBuffer.isNotEmpty()
                    ) {
                        jsonBuffer = jsonBuffer.dropLast(1)
                    }
                }
                return true
            }
        }

        val target = runee.`fun`.keyboard.ime.KeyboardImeService.InputConnectionImeTarget(
            icProvider = { lyingJsonEditorIc },
            onOpenSettings = {}
        )
        target.onEditorStarted(isRawOrWebCodeEditor = false)
        target.deleteSingleCodePointBeforeCursor()

        assertEquals("{\"key\":\"val\"", jsonBuffer)
        assertEquals(2, sentKeyEvents.size)
        assertEquals(android.view.KeyEvent.KEYCODE_DEL, sentKeyEvents[0].keyCode)
    }

    @Test
    fun deviceDictionaryBackup_acceptsAnyDeviceFolderAndRejectsTraversal() {
        val rootUri = "content://com.android.externalstorage.documents/tree/primary%3A"
        val docsUri = "content://com.android.externalstorage.documents/tree/primary%3ADocuments"
        val customSubUri = "content://com.android.externalstorage.documents/tree/primary%3ADocuments%2FCatatan%2FKamus"
        val downloadUri = "content://com.android.externalstorage.documents/tree/primary%3ADownload"
        val sdUri = "content://com.android.externalstorage.documents/tree/1234-5678%3ABackup"
        val traversalUri = "content://com.android.externalstorage.documents/tree/primary%3ADocuments%2F..%2FDownload"
        val wrongProviderUri = "content://com.other.provider/tree/primary%3ADocuments"

        assertTrue(runee.`fun`.keyboard.data.DeviceDictionaryBackupManager.isValidFolderTreeUri(rootUri))
        assertTrue(runee.`fun`.keyboard.data.DeviceDictionaryBackupManager.isValidFolderTreeUri(docsUri))
        assertTrue(runee.`fun`.keyboard.data.DeviceDictionaryBackupManager.isValidFolderTreeUri(customSubUri))
        assertTrue(runee.`fun`.keyboard.data.DeviceDictionaryBackupManager.isValidFolderTreeUri(downloadUri))
        assertTrue(runee.`fun`.keyboard.data.DeviceDictionaryBackupManager.isValidFolderTreeUri(sdUri))
        assertFalse(runee.`fun`.keyboard.data.DeviceDictionaryBackupManager.isValidFolderTreeUri(traversalUri))
        assertFalse(runee.`fun`.keyboard.data.DeviceDictionaryBackupManager.isValidFolderTreeUri(wrongProviderUri))

        assertEquals(resString(R.string.storage_internal), DeviceDictionaryBackupManager.folderPath(rootUri))
        assertEquals("Documents", DeviceDictionaryBackupManager.folderPath(docsUri))
        assertEquals("Documents/Catatan/Kamus", DeviceDictionaryBackupManager.folderPath(customSubUri))
        assertEquals(resString(R.string.storage_sd_card, "1234-5678") + "/Backup", DeviceDictionaryBackupManager.folderPath(sdUri))
    }

    @Test
    fun keyboard_passwordFieldNeverLeaksSelectedTextIntoPreview() {
        var value by mutableStateOf(TextFieldValue("rahasia123", TextRange(0, 10)))
        val settings = KeyboardSettings()
        val controller = KeyboardController(
            target = TextFieldImeTarget(
                getValue = { value },
                setValue = { value = it }
            )
        )
        controller.configureForEditor(
            isPassword = true,
            actionType = runee.`fun`.keyboard.ime.EnterActionType.DONE,
            settings = settings,
            personalEntries = emptyList()
        )
        controller.onSelectionUpdatedFromIme(hasSelection = true, externalJump = true)
        assertEquals("", controller.selectedPreviewText)
        assertEquals("", controller.activePreviewText)
    }

    @Test
    fun mainActivity_launchesCleanlyWithoutCrashing() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        assertNotNull(activity)
        assertFalse(activity.isFinishing)
        controller.pause().stop().destroy()
    }

    @Test
    fun keyboardVisualDefaults_matchHeliboardSpec() {
        assertEquals(30f, KeyboardVisualDefaults.LETTER_FONT_SIZE_SP, 0.01f)
        assertEquals(23f, KeyboardVisualDefaults.LETTER_FONT_SIZE_FLOATING_SP, 0.01f)
        assertEquals(26f, KeyboardVisualDefaults.SYMBOL_FONT_SIZE_SP, 0.01f)
        assertEquals(20f, KeyboardVisualDefaults.SYMBOL_FONT_SIZE_FLOATING_SP, 0.01f)
        assertTrue(KeyboardVisualDefaults.KEY_CANCEL_MOVE_RADIUS_DP >= 110f)
    }

    @Test
    fun findNearestKeySlotId_eliminatesDeadGapsAndRowMargins() {
        val entries = listOf(
            KeyBoundsEntry(id = "qwerty_q", left = 10f, top = 0f, right = 90f, bottom = 100f),
            KeyBoundsEntry(id = "qwerty_w", left = 102f, top = 0f, right = 182f, bottom = 100f),
            KeyBoundsEntry(id = "qwerty_a", left = 48f, top = 118f, right = 128f, bottom = 218f),
        )
        // Inside hit
        assertEquals("qwerty_q", findNearestKeySlotId(50f, 50f, entries))
        // Horizontal gap between q and w -> snaps to nearest key instead of null
        assertEquals("qwerty_q", findNearestKeySlotId(94f, 50f, entries))
        assertEquals("qwerty_w", findNearestKeySlotId(99f, 50f, entries))
        // Wide outer margin to the left of 'a' (> 14dp) -> snaps to 'a' with no dead zone
        assertEquals("qwerty_a", findNearestKeySlotId(4f, 168f, entries))
        // Vertical gap between row 1 and row 2 -> snaps to closer row
        assertEquals("qwerty_q", findNearestKeySlotId(50f, 105f, entries))
        assertEquals("qwerty_a", findNearestKeySlotId(60f, 114f, entries))
    }

    @Test
    fun keyboardView_relaxedMoveToleranceAndGapTap_registersKeypress() {
        var value by mutableStateOf(TextFieldValue(""))
        val controller = KeyboardController(
            TextFieldImeTarget(
                getValue = { value },
                setValue = { value = it }
            )
        )

        composeRule.setContent {
            KeyboardTheme {
                KeyboardView(
                    controller = controller,
                    settings = KeyboardSettings(),
                    personalEntries = emptyList(),
                    clipboardItems = emptyList(),
                    onPasteClipboard = {},
                    onCopySelectionToClipboard = {},
                )
            }
        }

        composeRule.waitForIdle()
        // Tap inside the outer left margin beside 'a' (outside key_a box) -> still triggers 'a'
        composeRule.onNodeWithTag("key_a").performTouchInput {
            val tapMargin = Offset(-4f, height / 2f)
            down(tapMargin)
            up()
        }
        composeRule.waitForIdle()
        assertEquals("a", value.text)

        // Slight finger drift while pressing 'q' stays inside relaxed cancel radius -> still types 'q'
        composeRule.onNodeWithTag("key_q").performTouchInput {
            down(center)
            moveBy(Offset(20f, 16f))
            up()
        }
        composeRule.waitForIdle()
        assertEquals("aq", value.text)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun clipboardPanel_bottomRightMoveIconMovesToSnipWithoutPasting() {
        var value by mutableStateOf(TextFieldValue(""))
        val controller = KeyboardController(
            TextFieldImeTarget(
                getValue = { value },
                setValue = { value = it }
            )
        )
        var clipboardState by mutableStateOf(
            listOf(
                ClipboardItem(id = "clip_a", preview = "Catatan contoh", charCount = 14),
                ClipboardItem(id = "clip_b", preview = "081234567890", charCount = 12)
            )
        )
        val movedIds = mutableListOf<String>()
        val pastedTexts = mutableListOf<String>()

        composeRule.setContent {
            KeyboardTheme {
                KeyboardView(
                    controller = controller,
                    settings = KeyboardSettings(),
                    personalEntries = emptyList(),
                    clipboardItems = clipboardState,
                    onPasteClipboard = { text ->
                        pastedTexts += text
                        controller.pasteText(text, KeyboardSettings(), emptyList())
                    },
                    onMoveClipboardItemToSnip = { item ->
                        movedIds += item.id
                        clipboardState = clipboardState.filterNot { it.id == item.id }
                        controller.showClipboardStatus("Dipindahkan ke snip")
                    },
                    onCopySelectionToClipboard = {},
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ime_clipboard_button").performClick()
        composeRule.waitForIdle()

        val cardBounds = composeRule.onNodeWithTag("clipboard_item_clip_a").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val iconBounds = composeRule.onNodeWithTag("clipboard_move_to_snip_clip_a").assertIsDisplayed().fetchSemanticsNode().boundsInRoot

        // Ikon berada di pojok kanan bawah di dalam kartu entri papan klip
        assertTrue(iconBounds.left >= cardBounds.left + cardBounds.width * 0.5f)
        assertTrue(iconBounds.right <= cardBounds.right + 1f)
        assertTrue(iconBounds.top >= cardBounds.top + cardBounds.height * 0.35f)
        assertTrue(iconBounds.bottom <= cardBounds.bottom + 1f)

        // Mengetuk ikon memindahkan entri ke snip tanpa menempel teks dan panel papan klip tetap terbuka
        composeRule.onNodeWithTag("clipboard_move_to_snip_clip_a").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("clip_a"), movedIds)
        assertTrue(pastedTexts.isEmpty())
        assertEquals("", value.text)
        composeRule.onNodeWithTag("clipboard_grid").assertIsDisplayed()
        composeRule.onNodeWithTag("clipboard_status_banner").assertIsDisplayed()
        assertEquals(1, composeRule.onAllNodesWithText("Dipindahkan ke snip").fetchSemanticsNodes().size)
        assertTrue(composeRule.onAllNodesWithTag("clipboard_item_clip_a").fetchSemanticsNodes().isEmpty())

        // Mengetuk kartu lain tetap menempel teks seperti biasa
        composeRule.onNodeWithTag("clipboard_item_clip_b").performClick()
        composeRule.waitForIdle()
        assertEquals("081234567890", value.text)
    }

    // Dialog berisi OutlinedTextField multiline + verticalScroll gagal di LEGACY (robolectric#8460).
    @Test
    @LooperMode(LooperMode.Mode.PAUSED)
    fun dictionaryEntryDialog_totpShowsSixFixedEqualWidthColumnsInOrderAndSavesUsernameAndIdentity() {
        var savedUsername = ""
        var savedIdentity = ""
        composeRule.setContent {
            KeyboardTheme {
                DictionaryEntryDialog(
                    initialEntry = null,
                    defaultFolderPath = "mfa",
                    isA2f = true,
                    onDismiss = {},
                    onSave = { _, _, _, _, _, _, _, _, _ -> },
                    onSaveA2f = { _, _, _, _, _, _, _, _, updates ->
                        savedUsername = updates.username
                        savedIdentity = updates.identity
                    }
                )
            }
        }
        composeRule.waitForIdle()
        // Kolom catatan dan identitas dihapus; 5 kolom baku berurutan: email -> website -> totp -> ID -> passkey.
        assertTrue(composeRule.onAllNodesWithTag("add_note_button").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("dictionary_note_input").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("a2f_identity_input").fetchSemanticsNodes().isEmpty())
        val emailNode = composeRule.onNodeWithTag("a2f_email_input").fetchSemanticsNode()
        val siteNode = composeRule.onNodeWithTag("a2f_website_input").fetchSemanticsNode()
        val totpNode = composeRule.onNodeWithTag("a2f_secret_input").fetchSemanticsNode()
        val usernameNode = composeRule.onNodeWithTag("a2f_username_input").fetchSemanticsNode()
        val passkeyNode = composeRule.onNodeWithTag("a2f_passkey_id_input").fetchSemanticsNode()
        assertTrue(emailNode.positionInRoot.y < siteNode.positionInRoot.y)
        assertTrue(siteNode.positionInRoot.y < totpNode.positionInRoot.y)
        assertTrue(totpNode.positionInRoot.y < passkeyNode.positionInRoot.y)
        assertTrue(passkeyNode.positionInRoot.y < usernameNode.positionInRoot.y)
        assertTrue(siteNode.size.width > 0)
        assertEquals(siteNode.size.width, emailNode.size.width)
        assertEquals(siteNode.size.width, totpNode.size.width)
        assertEquals(siteNode.size.width, usernameNode.size.width)
        assertEquals(siteNode.size.width, passkeyNode.size.width)
        composeRule.onNodeWithTag("a2f_email_input").performScrollTo().performTextInput("user@example.com")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("a2f_website_input").performScrollTo().performTextInput("example.com")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("a2f_secret_input").performScrollTo().performTextInput("JBSWY3DPEHPK3PXP")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("a2f_username_input").performScrollTo().performTextInput("  karimdev  ")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("save_dictionary_button").performClick()
        composeRule.waitForIdle()
        assertEquals("karimdev", savedUsername)
        assertEquals("", savedIdentity)
    }

    @Test
    @LooperMode(LooperMode.Mode.PAUSED)
    fun dictionaryEntryDialog_existingMfaUsesIdentityAndRoundTripsBackupCleanly() {
        val entry = PersonalDictionaryEntry(
            id = "n1",
            word = "user@example.test\nexample.com",
            shortcut = "mfaexampleu",
            folder = "mfa",
            secretCipher = "opaque-test-value",
            identity = "Email pemulihan kantor",
            updatedAtMillis = 42L
        )
        val encoded = DeviceBackupPayload(42L, listOf("mfa"), listOf(PortableBackupEntry(entry, seed = "JBSWY3DPEHPK3PXP"))).encode()
        assertFalse(encoded.contains("\"version\""))
        assertFalse(encoded.contains("\"totp\""))
        val decoded = DeviceBackupPayload.decode(encoded)
        assertEquals("Email pemulihan kantor", decoded.entries.single().entry.identity)
        assertEquals("", decoded.entries.single().entry.note)
        var savedEmail = ""
        var savedWebsite = ""
        var savedIdentity = ""
        composeRule.setContent {
            KeyboardTheme {
                DictionaryEntryDialog(
                    initialEntry = entry,
                    defaultFolderPath = "mfa",
                    isA2f = true,
                    onDismiss = {},
                    onSave = { _, _, _, _, _, email, website, _, note ->
                        savedEmail = email
                        savedWebsite = website
                        savedIdentity = note
                    }
                )
            }
        }
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithTag("clone_a2f_button").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("a2f_secret_input").performScrollTo().assertIsDisplayed().assertIsNotEnabled()
        composeRule.onNodeWithTag("a2f_website_input").performScrollTo().assertIsNotEnabled()
        assertTrue(composeRule.onAllNodesWithTag("a2f_identity_input").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("a2f_email_input").performScrollTo().performTextClearance()
        composeRule.onNodeWithTag("a2f_email_input").performTextInput("baru@example.test")
        composeRule.onNodeWithTag("save_dictionary_button").performClick()
        composeRule.waitForIdle()
        assertEquals("baru@example.test", savedEmail)
        assertEquals("example.com", savedWebsite)
        assertEquals("Email pemulihan kantor", savedIdentity)
    }

    @Test
    fun mergeSystemBarInsets_takesPerSideMaxWithoutDoubling() {
        val merged = mergeSystemBarInsets(
            ImeSystemBarInsets(leftPx = 0, topPx = 0, rightPx = 0, bottomPx = 144),
            ImeSystemBarInsets(leftPx = 0, topPx = 0, rightPx = 24, bottomPx = 144)
        )
        assertEquals(ImeSystemBarInsets(leftPx = 0, topPx = 0, rightPx = 24, bottomPx = 144), merged)

        val landscape = mergeSystemBarInsets(
            ImeSystemBarInsets(),
            ImeSystemBarInsets(leftPx = 0, topPx = 0, rightPx = 144, bottomPx = 0)
        )
        assertEquals(0, landscape.bottomPx)
        assertEquals(144, landscape.rightPx)
    }

    // Regresi: tombol catatan hanya tampil di folder totp, bukan di folder lain seperti pwd/snip.
    @Test
    @LooperMode(LooperMode.Mode.PAUSED)
    fun dictionaryEntryDialog_noteControlsHiddenOutsideTotpFolder() {
        val pwdEntry = PersonalDictionaryEntry(
            id = "n2",
            word = "Akun bank",
            shortcut = "ab",
            folder = "pwd",
            note = "Catatan lama",
            updatedAtMillis = 42L
        )
        composeRule.setContent {
            KeyboardTheme {
                DictionaryEntryDialog(
                    initialEntry = pwdEntry,
                    defaultFolderPath = "pwd",
                    isA2f = false,
                    onDismiss = {},
                    onSave = { _, _, _, _, _, _, _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithTag("add_note_button").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("dictionary_note_input").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("remove_note_button").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("save_dictionary_button").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun keyboardView_minimumSystemBarInsetsLiftBottomRowAboveSystemNavBar() {
        var value by mutableStateOf(TextFieldValue(""))
        val controller = KeyboardController(
            TextFieldImeTarget(getValue = { value }, setValue = { value = it })
        )
        var extraBottomPx by mutableStateOf(0)

        composeRule.setContent {
            KeyboardTheme {
                KeyboardView(
                    controller = controller,
                    settings = KeyboardSettings(),
                    personalEntries = emptyList(),
                    clipboardItems = emptyList(),
                    applySystemBarInsets = true,
                    minimumSystemBarInsets = ImeSystemBarInsets(bottomPx = extraBottomPx),
                    onPasteClipboard = {},
                    onCopySelectionToClipboard = {}
                )
            }
        }

        composeRule.waitForIdle()
        val baselineSpaceBottom = composeRule.onNodeWithTag("key_spacebar").fetchSemanticsNode().boundsInRoot.bottom

        // Simulasikan host app yang mengosongkan WindowInsets.navigationBars saat bilah navigasi sistem tetap aktif 120px.
        composeRule.runOnIdle { extraBottomPx = 120 }
        composeRule.waitForIdle()
        val liftedSpaceBottom = composeRule.onNodeWithTag("key_spacebar").fetchSemanticsNode().boundsInRoot.bottom
        val rootBottom = composeRule.onRoot().fetchSemanticsNode().boundsInRoot.bottom
        assertTrue(
            "Spasi harus terangkat atau menyisakan ruang navigasi bawah >= 119px (rootBottom=$rootBottom, spaceBottom=$liftedSpaceBottom, baseline=$baselineSpaceBottom)",
            (rootBottom - liftedSpaceBottom) >= 119f
        )
    }

    @Test
    fun ctrlArmed_shiftTouchRedirectsToSelectAllAndDirectShiftTapIsIgnored() {
        var value by mutableStateOf(TextFieldValue("halo dunia", selection = TextRange(4)))
        val controller = KeyboardController(
            TextFieldImeTarget(getValue = { value }, setValue = { value = it })
        )

        composeRule.setContent {
            KeyboardTheme {
                KeyboardView(
                    controller = controller,
                    settings = KeyboardSettings(),
                    personalEntries = emptyList(),
                    clipboardItems = emptyList(),
                    onPasteClipboard = {},
                    onCopySelectionToClipboard = {}
                )
            }
        }

        composeRule.waitForIdle()
        // Saat Ctrl aktif, panggilan langsung onShiftTap() (mis. aksesibilitas) diabaikan.
        composeRule.onNodeWithTag("key_ctrl").performClick()
        composeRule.waitForIdle()
        assertEquals(CtrlState.ARMED, controller.ctrlState)
        composeRule.runOnIdle { controller.onShiftTap() }
        composeRule.waitForIdle()
        assertEquals(ShiftState.OFF, controller.shiftState)
        assertEquals(CtrlState.ARMED, controller.ctrlState)

        // Sentuhan fisik pada area tombol Shift saat Ctrl aktif diarahkan ke Ctrl+A (pilih semua).
        composeRule.onNodeWithTag("key_shift").performTouchInput {
            down(center)
            up()
        }
        composeRule.waitForIdle()
        assertEquals(ShiftState.OFF, controller.shiftState)
        assertEquals(CtrlState.OFF, controller.ctrlState)
        assertEquals("Ctrl+A", controller.lastCtrlComboLabel)
        assertEquals(0, value.selection.min)
        assertEquals("halo dunia".length, value.selection.max)

        // Setelah Ctrl mati, sentuhan pada Shift kembali bekerja normal.
        composeRule.onNodeWithTag("key_shift").performTouchInput {
            down(center)
            up()
        }
        composeRule.waitForIdle()
        assertEquals(ShiftState.SHIFTED, controller.shiftState)
    }
}
