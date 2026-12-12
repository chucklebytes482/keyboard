package runee.`fun`.keyboard

import androidx.compose.ui.text.input.TextFieldValue
import runee.`fun`.keyboard.data.DictionaryEngine
import runee.`fun`.keyboard.data.SettingsRepository
import runee.`fun`.keyboard.ime.KeyboardController
import runee.`fun`.keyboard.ime.TextFieldImeTarget
import runee.`fun`.keyboard.model.KeyboardSettings
import runee.`fun`.keyboard.model.PersonalDictionaryEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Regresi: entri multi-baris di snip disisipkan dari chip saran hanya sampai baris pertama.
 * Data sintetis saja.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SnipInsertTest {

    private val snipEntry = PersonalDictionaryEntry(
        id = "s1",
        word = "Salam hangat\nHormat kami,\nBudi",
        shortcut = "ttd",
        folder = SettingsRepository.FOLDER_BALASAN_CEPAT,
        updatedAtMillis = 200L
    )

    @Test
    fun snipMultilineShortcut_suggestionCarriesWholeEntry() {
        val result = DictionaryEngine.getSuggestions(
            currentWord = "ttd",
            previousWord = "",
            personalEntries = listOf(snipEntry)
        )
        assertEquals("Salam hangat", result.primaryAutoCorrect)
        assertEquals(snipEntry.word, result.insertTexts["Salam hangat"])
    }

    @Test
    fun snipMultilinePrefix_suggestionCarriesWholeEntry() {
        val entry = snipEntry.copy(id = "s2", shortcut = "salamku")
        val result = DictionaryEngine.getSuggestions(
            currentWord = "sala",
            previousWord = "",
            personalEntries = listOf(entry)
        )
        assertTrue(result.suggestions.contains("Salam hangat"))
        assertEquals(entry.word, result.insertTexts["Salam hangat"])
    }

    @Test
    fun snipSingleLine_hasNoInsertOverride() {
        val single = PersonalDictionaryEntry(
            id = "s3",
            word = "Halo semuanya",
            shortcut = "hs",
            folder = SettingsRepository.FOLDER_BALASAN_CEPAT,
            updatedAtMillis = 300L
        )
        val result = DictionaryEngine.getSuggestions(
            currentWord = "hs",
            previousWord = "",
            personalEntries = listOf(single)
        )
        assertEquals("Halo semuanya", result.primaryAutoCorrect)
        assertTrue(result.insertTexts.isEmpty())
    }

    @Test
    fun pwdMultiline_keepsFirstLineLabelOnly() {
        val pwd = PersonalDictionaryEntry(
            id = "k1",
            word = "Rahasia!2026\nCatatan tambahan",
            shortcut = "sandi",
            folder = SettingsRepository.FOLDER_KATA_SANDI,
            updatedAtMillis = 400L
        )
        val result = DictionaryEngine.getSuggestions(
            currentWord = "sandi",
            previousWord = "",
            personalEntries = listOf(pwd)
        )
        assertEquals("Rahasia!2026", result.primaryAutoCorrect)
        assertTrue(result.insertTexts.isEmpty())
    }

    @Test
    fun controllerTapSnipChip_insertsWholeMultilineEntry() {
        var tf = TextFieldValue("")
        val settings = KeyboardSettings()
        val entries = listOf(snipEntry)
        val controller = KeyboardController(
            TextFieldImeTarget(
                getValue = { tf },
                setValue = { tf = it }
            )
        )

        "ttd".forEach { controller.onCharacterTap(it.toString(), settings, entries) }
        assertEquals("ttd", tf.text)
        assertTrue(controller.suggestions.contains("Salam hangat"))

        controller.onSuggestionTap("Salam hangat", settings, entries)
        assertEquals(snipEntry.word, tf.text)
    }
}
