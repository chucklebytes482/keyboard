package runee.`fun`.keyboard

import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import runee.`fun`.keyboard.data.DictionaryEngine
import runee.`fun`.keyboard.data.SettingsRepository
import runee.`fun`.keyboard.ime.KeyboardController
import runee.`fun`.keyboard.ime.TextFieldImeTarget
import runee.`fun`.keyboard.model.KeyboardSettings
import runee.`fun`.keyboard.model.PersonalDictionaryEntry

class ManualShortcutPrefixTest {

    @Test
    fun manualShortcutTriggersFromFirstThreeCharsAndNotTwoChars() {
        val entries = listOf(
            PersonalDictionaryEntry(
                id = "m1",
                word = "Jalan Merdeka No. 10",
                shortcut = "alamatrumah",
                folder = "",
                updatedAtMillis = 100L
            )
        )
        // 2 karakter belum memicu pintasan panjang.
        assertTrue(DictionaryEngine.getSuggestions("al", "", entries).suggestions.isEmpty())

        // 3 karakter pertama langsung memicu kolom saran (case-insensitive).
        val three = DictionaryEngine.getSuggestions("ala", "", entries)
        assertEquals(listOf("Jalan Merdeka No. 10"), three.suggestions)
        assertNull(three.primaryAutoCorrect)

        val upper = DictionaryEngine.getSuggestions("Ala", "", entries)
        assertEquals(listOf("Jalan Merdeka No. 10"), upper.suggestions)

        // Kecocokan persis tetap menyorot sebagai primaryAutoCorrect.
        val exact = DictionaryEngine.getSuggestions("alamatrumah", "", entries)
        assertEquals(listOf("Jalan Merdeka No. 10"), exact.suggestions)
        assertEquals("Jalan Merdeka No. 10", exact.primaryAutoCorrect)
    }

    @Test
    fun multilineNonSnipManualShortcutPrefixInsertsFirstLineViaController() {
        val entry = PersonalDictionaryEntry(
            id = "s1",
            word = "Salam hangat\nHormat kami,\nBudi",
            shortcut = "tandatangan",
            folder = "",
            updatedAtMillis = 200L
        )
        val res = DictionaryEngine.getSuggestions("tan", "", listOf(entry))
        assertEquals(listOf("Salam hangat"), res.suggestions)
        assertTrue(res.insertTexts.isEmpty())

        var tf = TextFieldValue("")
        val settings = KeyboardSettings()
        val controller = KeyboardController(TextFieldImeTarget(getValue = { tf }, setValue = { tf = it }))
        "tan".forEach { controller.onCharacterTap(it.toString(), settings, listOf(entry)) }
        assertEquals(listOf("Salam hangat"), controller.suggestions)

        controller.onSuggestionTap("Salam hangat", settings, listOf(entry))
        assertEquals("Salam hangat", tf.text)
    }

    @Test
    fun shorterManualShortcutRanksBeforeLongerAndExactMatchesFirst() {
        val entries = listOf(
            PersonalDictionaryEntry(id = "a", word = "Alamat Rumah", shortcut = "alamatrumah", folder = "", updatedAtMillis = 300L),
            PersonalDictionaryEntry(id = "b", word = "Alamat Kantor", shortcut = "alamat", folder = "", updatedAtMillis = 100L)
        )
        val byThree = DictionaryEngine.getSuggestions("ala", "", entries)
        assertEquals(listOf("Alamat Kantor", "Alamat Rumah"), byThree.suggestions)

        val byExact = DictionaryEngine.getSuggestions("alamat", "", entries)
        assertEquals(listOf("Alamat Kantor", "Alamat Rumah"), byExact.suggestions)
        assertEquals("Alamat Kantor", byExact.primaryAutoCorrect)
    }

    @Test
    fun shortTwoCharManualShortcutStillWorksOnExactMatch() {
        val entries = listOf(
            PersonalDictionaryEntry(id = "s", word = "Halo semuanya", shortcut = "hs", folder = "", updatedAtMillis = 100L)
        )
        assertTrue(DictionaryEngine.getSuggestions("h", "", entries).suggestions.isEmpty())
        val exact = DictionaryEngine.getSuggestions("hs", "", entries)
        assertEquals(listOf("Halo semuanya"), exact.suggestions)
        assertEquals("Halo semuanya", exact.primaryAutoCorrect)
    }

    @Test
    fun autoShortcutSensitiveFoldersProtectSecretsWhileTotpSurfacesDomainShortcut() {
        val entries = listOf(
            PersonalDictionaryEntry(id = "p1", word = "RahasiaSandi!2026", shortcut = "pwdr", folder = SettingsRepository.FOLDER_KATA_SANDI, updatedAtMillis = 100L),
            PersonalDictionaryEntry(id = "f1", word = "abandon", shortcut = "phrsa", folder = SettingsRepository.FOLDER_PHRS, updatedAtMillis = 200L),
            PersonalDictionaryEntry(id = "t1", word = "user@mail.com\nexample.com", shortcut = "mfaexampleu", folder = SettingsRepository.FOLDER_A2F, secretCipher = "cipher", updatedAtMillis = 300L)
        )
        assertFalse(DictionaryEngine.getSuggestions("pwd", "", entries).suggestions.contains("RahasiaSandi!2026"))
        assertTrue(DictionaryEngine.getSuggestions("phr", "", entries).suggestions.isEmpty())
        assertTrue(DictionaryEngine.getSuggestions("mf", "", entries).suggestions.isEmpty())
        assertTrue(DictionaryEngine.getSuggestions("mfa", "", entries).suggestions.isEmpty())
        assertEquals(listOf("mfaexample"), DictionaryEngine.getSuggestions("mfae", "", entries).suggestions)
    }
}
