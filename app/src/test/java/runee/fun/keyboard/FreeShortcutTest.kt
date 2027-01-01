package runee.`fun`.keyboard

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
import runee.`fun`.keyboard.ime.TextFieldImeTarget
import runee.`fun`.keyboard.model.KeyboardSettings
import runee.`fun`.keyboard.model.PersonalDictionaryEntry
import runee.`fun`.keyboard.ui.screens.DictionaryEntryDialog
import runee.`fun`.keyboard.ui.theme.KeyboardTheme

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@LooperMode(LooperMode.Mode.LEGACY)
class FreeShortcutTest {

    @get:Rule
    val composeRule = createComposeRule()

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun repository_acceptsSpacesSymbolsEmojiAndOver30CharsShortcut() = runTest {
        val dir = temporaryFolder.newFolder()
        val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            dir.resolve("free_shortcut.preferences_pb")
        }
        val repo = SettingsRepository(dataStore)
        val longShortcut = "kode akses server produksi utama v2: #1 🔑"

        repo.upsertDictionaryEntry(
            word = "Catatan panjang untuk pintasan bebas",
            shortcut = "  $longShortcut  ",
            language = "id-ID",
            folder = SettingsRepository.FOLDER_BALASAN_CEPAT
        )

        val saved = repo.dictionaryFlow.first().single()
        assertEquals(longShortcut, saved.shortcut)
    }

    @Test
    fun engineAndController_matchSpacedSymbolsEmojiAndLongShortcuts() {
        val spaced = PersonalDictionaryEntry(
            id = "s1",
            word = "Halo tim produksi",
            shortcut = "api key",
            folder = SettingsRepository.FOLDER_BALASAN_CEPAT,
            updatedAtMillis = 100L
        )
        val symbol = PersonalDictionaryEntry(
            id = "s2",
            word = "Perintah cek status",
            shortcut = "cmd: #1",
            folder = SettingsRepository.FOLDER_BALASAN_CEPAT,
            updatedAtMillis = 200L
        )
        val emoji = PersonalDictionaryEntry(
            id = "s3",
            word = "Kunci sesi lokal",
            shortcut = "🔑 go",
            folder = SettingsRepository.FOLDER_BALASAN_CEPAT,
            updatedAtMillis = 300L
        )
        val longKey = "kode akses server produksi utama versi dua"
        val longEntry = PersonalDictionaryEntry(
            id = "s4",
            word = "Dokumen server utama",
            shortcut = longKey,
            folder = SettingsRepository.FOLDER_BALASAN_CEPAT,
            updatedAtMillis = 400L
        )
        val entries = listOf(spaced, symbol, emoji, longEntry)

        assertTrue(DictionaryEngine.hasManualShortcutPrefix("api ", entries))
        assertEquals(listOf("Halo tim produksi"), DictionaryEngine.getSuggestions("api key", "", entries).suggestions)
        assertEquals(listOf("Perintah cek status"), DictionaryEngine.getSuggestions("cmd: #1", "", entries).suggestions)
        assertEquals(listOf("Kunci sesi lokal"), DictionaryEngine.getSuggestions("🔑 go", "", entries).suggestions)
        assertEquals(listOf("Dokumen server utama"), DictionaryEngine.getSuggestions(longKey, "", entries).suggestions)

        // Ketik lewat KeyboardController termasuk spasi di tengah pintasan.
        var tf = TextFieldValue("")
        val settings = KeyboardSettings()
        val controller = KeyboardController(
            target = TextFieldImeTarget(getValue = { tf }, setValue = { tf = it })
        )
        "api".forEach { controller.onCharacterTap(it.toString(), settings, entries) }
        controller.onSpaceTap(settings, entries)
        "key".forEach { controller.onCharacterTap(it.toString(), settings, entries) }
        assertEquals(listOf("Halo tim produksi"), controller.suggestions)

        // Simbol + spasi + karakter bebas
        tf = TextFieldValue("")
        controller.invalidateLocalWordCache()
        "cmd:".forEach { controller.onCharacterTap(it.toString(), settings, entries) }
        controller.onSpaceTap(settings, entries)
        "#1".forEach { controller.onCharacterTap(it.toString(), settings, entries) }
        assertEquals(listOf("Perintah cek status"), controller.suggestions)

        // Emoji (pasangan UTF-16) + spasi
        tf = TextFieldValue("")
        controller.invalidateLocalWordCache()
        controller.onCharacterTap("🔑", settings, entries)
        controller.onSpaceTap(settings, entries)
        "go".forEach { controller.onCharacterTap(it.toString(), settings, entries) }
        assertEquals(listOf("Kunci sesi lokal"), controller.suggestions)

        // Pintasan > 30 karakter tetap cocok penuh
        tf = TextFieldValue("")
        controller.invalidateLocalWordCache()
        longKey.forEach { ch ->
            if (ch == ' ') controller.onSpaceTap(settings, entries)
            else controller.onCharacterTap(ch.toString(), settings, entries)
        }
        assertEquals(listOf("Dokumen server utama"), controller.suggestions)

        // Re-seed konteks dari editor setelah jeda/spasi di tengah pintasan multi-kata
        tf = TextFieldValue("catatan api k", selection = TextRange("catatan api k".length))
        controller.invalidateLocalWordCache()
        "ey".forEach { controller.onCharacterTap(it.toString(), settings, entries) }
        assertEquals(listOf("Halo tim produksi"), controller.suggestions)
    }

    @Test
    @LooperMode(LooperMode.Mode.PAUSED)
    fun dictionaryEntryDialog_allowsSpacesSymbolsAndLongShortcutAndSaves() {
        var savedShortcut: String? = null
        val freeShortcut = "api key: #1 — kode akses server produksi utama"
        composeRule.setContent {
            KeyboardTheme {
                DictionaryEntryDialog(
                    initialEntry = null,
                    defaultFolderPath = SettingsRepository.FOLDER_BALASAN_CEPAT,
                    isA2f = false,
                    onDismiss = {},
                    onSave = { _, shortcut, _, _, _, _, _, _, _ ->
                        savedShortcut = shortcut
                    }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dictionary_word_input").performScrollTo().performTextInput("Halo semua teman")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dictionary_shortcut_input").performScrollTo().performTextInput(freeShortcut)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("save_dictionary_button").assertIsEnabled().performClick()
        composeRule.waitForIdle()
        assertEquals(freeShortcut, savedShortcut)
    }
}
