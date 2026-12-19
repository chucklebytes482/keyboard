package runee.`fun`.keyboard

import androidx.compose.ui.text.input.TextFieldValue
import runee.`fun`.keyboard.data.DictionaryEngine
import runee.`fun`.keyboard.data.SettingsRepository
import runee.`fun`.keyboard.ime.KeyboardController
import runee.`fun`.keyboard.ime.TextFieldImeTarget
import runee.`fun`.keyboard.model.KeyboardSettings
import runee.`fun`.keyboard.model.PersonalDictionaryEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/**
 * Regresi penyisipan snip dari kolom saran (entri multi-baris dan pemicu 3 karakter
 * pertama setelah https:// atau https://www.). Data sintetis saja.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SnipInsertTest {

    @After
    fun drainMainLooper() {
        // Kuras notifikasi GlobalSnapshotManager pada AndroidUiDispatcher.Main sebelum looper direset (robolectric#7055).
        ShadowLooper.idleMainLooper()
    }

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

    @Test
    fun snipHttpsWwwUrl_triggeredByFirstThreeCharsAfterPrefixAndInsertsFullUrl() {
        val url = "https://www.dc.console.alibabacloud.com"
        val urlEntry = PersonalDictionaryEntry(
            id = "u1",
            word = url,
            shortcut = "",
            folder = SettingsRepository.FOLDER_BALASAN_CEPAT,
            updatedAtMillis = 500L
        )
        var tf = TextFieldValue("")
        val settings = KeyboardSettings()
        val entries = listOf(urlEntry)
        val controller = KeyboardController(
            TextFieldImeTarget(
                getValue = { tf },
                setValue = { tf = it }
            )
        )

        // 2 karakter ("dc") belum memicu saran
        controller.onCharacterTap("d", settings, entries)
        controller.onCharacterTap("c", settings, entries)
        assertFalse(controller.suggestions.contains("dc.console.alibabacloud.com"))

        // Karakter ke-3 (".") -> "dc." memicu saran dan tetap menyisipkan URL penuh
        controller.onCharacterTap(".", settings, entries)
        assertTrue(controller.suggestions.contains("dc.console.alibabacloud.com"))

        controller.onSuggestionTap("dc.console.alibabacloud.com", settings, entries)
        assertEquals(url, tf.text)

        // Mengetik "htt" tidak memicu tautan snip
        val httResult = DictionaryEngine.getSuggestions("htt", "", entries)
        assertFalse(httResult.suggestions.contains("dc.console.alibabacloud.com"))
        assertFalse(httResult.suggestions.contains(url))
    }

    @Test
    fun snipSubfolderHttpsUrl_triggeredByFirstThreeCharsAfterHttpsAndPreservesCase() {
        val url = "https://runee.fun/keyboard/"
        val urlEntry = PersonalDictionaryEntry(
            id = "u2",
            word = url,
            shortcut = "",
            folder = SettingsRepository.FOLDER_BALASAN_CEPAT,
            subfolder = "Tautan",
            updatedAtMillis = 600L
        )
        var tf = TextFieldValue("")
        val settings = KeyboardSettings()
        val entries = listOf(urlEntry)
        val controller = KeyboardController(
            TextFieldImeTarget(
                getValue = { tf },
                setValue = { tf = it }
            )
        )

        // Huruf besar di awal ("Run") tetap menyisipkan "https://..." persis tanpa mengubah huruf
        controller.onShiftTap()
        controller.onCharacterTap("r", settings, entries)
        controller.onCharacterTap("u", settings, entries)
        controller.onCharacterTap("n", settings, entries)
        assertTrue(controller.suggestions.contains("runee.fun/keyboard/"))

        controller.onSuggestionTap("runee.fun/keyboard/", settings, entries)
        assertEquals(url, tf.text)
    }

    @Test
    fun nonSnipHttpsEntry_doesNotUseSnipPrefixTrigger() {
        val nonSnip = PersonalDictionaryEntry(
            id = "u3",
            word = "https://www.contoh.com",
            shortcut = "",
            folder = "",
            updatedAtMillis = 700L
        )
        val res = DictionaryEngine.getSuggestions("con", "", listOf(nonSnip))
        assertTrue(res.suggestions.isEmpty())
    }

    @Test
    fun snipNonHttpsWithPunctuationOrLeadingSymbol_triggeredByFirstThreeChars() {
        val entries = listOf(
            PersonalDictionaryEntry(
                id = "p1",
                word = "Jl. Sudirman No. 1",
                shortcut = "",
                folder = SettingsRepository.FOLDER_BALASAN_CEPAT,
                updatedAtMillis = 800L
            ),
            PersonalDictionaryEntry(
                id = "p2",
                word = "/usr/local/bin",
                shortcut = "",
                folder = SettingsRepository.FOLDER_BALASAN_CEPAT,
                subfolder = "Kerja",
                updatedAtMillis = 810L
            ),
            PersonalDictionaryEntry(
                id = "p3",
                word = "id: 98765\nNama: Budi",
                shortcut = "",
                folder = SettingsRepository.FOLDER_BALASAN_CEPAT,
                subfolder = "Kerja",
                updatedAtMillis = 820L
            )
        )
        var tf = TextFieldValue("")
        val settings = KeyboardSettings()
        val controller = KeyboardController(
            TextFieldImeTarget(getValue = { tf }, setValue = { tf = it })
        )

        // 2 karakter ("jl") belum memicu; karakter ke-3 (".") memicu "Jl. Sudirman No. 1"
        controller.onCharacterTap("j", settings, entries)
        controller.onCharacterTap("l", settings, entries)
        assertFalse(controller.suggestions.contains("Jl. Sudirman No. 1"))
        controller.onCharacterTap(".", settings, entries)
        assertTrue(controller.suggestions.contains("Jl. Sudirman No. 1"))
        controller.onSuggestionTap("Jl. Sudirman No. 1", settings, entries)
        assertEquals("Jl. Sudirman No. 1", tf.text)

        // Simbol di karakter pertama ("/us") -> "/usr/local/bin"
        tf = TextFieldValue("")
        controller.invalidateLocalWordCache()
        controller.onCharacterTap("/", settings, entries)
        controller.onCharacterTap("u", settings, entries)
        assertFalse(controller.suggestions.contains("/usr/local/bin"))
        controller.onCharacterTap("s", settings, entries)
        assertTrue(controller.suggestions.contains("/usr/local/bin"))
        controller.onSuggestionTap("/usr/local/bin", settings, entries)
        assertEquals("/usr/local/bin", tf.text)

        // Subfolder snip multi-baris dengan titik dua di karakter ke-3 ("id:")
        tf = TextFieldValue("")
        controller.invalidateLocalWordCache()
        controller.onCharacterTap("i", settings, entries)
        controller.onCharacterTap("d", settings, entries)
        controller.onCharacterTap(":", settings, entries)
        assertTrue(controller.suggestions.contains("id: 98765"))
        controller.onSuggestionTap("id: 98765", settings, entries)
        assertEquals("id: 98765\nNama: Budi", tf.text)
    }

    @Test
    fun snipExactThreeCharEntry_preservesCaseAndTriggersOnThreeChars() {
        val bca = PersonalDictionaryEntry(
            id = "b1",
            word = "BCA",
            shortcut = "",
            folder = SettingsRepository.FOLDER_BALASAN_CEPAT,
            subfolder = "Bank",
            updatedAtMillis = 900L
        )
        var tf = TextFieldValue("")
        val settings = KeyboardSettings()
        val entries = listOf(bca)
        val controller = KeyboardController(
            TextFieldImeTarget(getValue = { tf }, setValue = { tf = it })
        )

        "bca".forEach { controller.onCharacterTap(it.toString(), settings, entries) }
        assertTrue(controller.suggestions.contains("BCA"))
        controller.onSuggestionTap("BCA", settings, entries)
        assertEquals("BCA", tf.text)
    }

    @Test
    fun snipWithSpaceInFirstThreeChars_triggersAndFallsBackCleanlyToNextWord() {
        val entries = listOf(
            PersonalDictionaryEntry(
                id = "sp1",
                word = "Di rumah sakit",
                shortcut = "",
                folder = SettingsRepository.FOLDER_BALASAN_CEPAT,
                updatedAtMillis = 950L
            ),
            PersonalDictionaryEntry(
                id = "w1",
                word = "sekolah",
                shortcut = "",
                folder = "",
                updatedAtMillis = 960L
            )
        )
        var tf = TextFieldValue("")
        val settings = KeyboardSettings()
        val controller = KeyboardController(
            TextFieldImeTarget(getValue = { tf }, setValue = { tf = it })
        )

        // Mengetik "di " (3 karakter) memunculkan "Di rumah sakit"
        controller.onCharacterTap("d", settings, entries)
        controller.onCharacterTap("i", settings, entries)
        assertFalse(controller.suggestions.contains("Di rumah sakit"))
        controller.onSpaceTap(settings, entries)
        assertTrue(controller.suggestions.contains("Di rumah sakit"))
        controller.onSuggestionTap("Di rumah sakit", settings, entries)
        assertEquals("Di rumah sakit", tf.text)

        // Jika tidak dipilih lalu lanjut mengetik "sek" ("di sek"), saran kata biasa "sekolah" tetap muncul
        tf = TextFieldValue("")
        controller.invalidateLocalWordCache()
        controller.onCharacterTap("d", settings, entries)
        controller.onCharacterTap("i", settings, entries)
        controller.onSpaceTap(settings, entries)
        "sek".forEach { controller.onCharacterTap(it.toString(), settings, entries) }
        assertTrue(controller.suggestions.contains("sekolah"))
        controller.onSuggestionTap("sekolah", settings, entries)
        assertEquals("di sekolah", tf.text)
    }

    @Test
    fun snipLeadingSymbol_doesNotBlockNormalWordInParentheses() {
        val entries = listOf(
            PersonalDictionaryEntry(
                id = "sym1",
                word = "(021) 555-1234",
                shortcut = "",
                folder = SettingsRepository.FOLDER_BALASAN_CEPAT,
                updatedAtMillis = 970L
            ),
            PersonalDictionaryEntry(
                id = "w2",
                word = "katanya",
                shortcut = "",
                folder = "",
                updatedAtMillis = 980L
            )
        )
        var tf = TextFieldValue("")
        val settings = KeyboardSettings()
        val controller = KeyboardController(
            TextFieldImeTarget(getValue = { tf }, setValue = { tf = it })
        )

        controller.onCharacterTap("(", settings, entries)
        "kat".forEach { controller.onCharacterTap(it.toString(), settings, entries) }
        assertTrue(controller.suggestions.contains("katanya"))
        controller.onSuggestionTap("katanya", settings, entries)
        assertEquals("(katanya", tf.text)
    }

    @Test
    fun sharedThreeCharPrefixBetweenTotpEmailAndSnipUrl_showsBothSuggestions() {
        val entries = listOf(
            PersonalDictionaryEntry(
                id = "totp_1",
                word = "runakun01@example.test\ngoogle.com",
                shortcut = "totpgoogler",
                folder = SettingsRepository.FOLDER_A2F,
                secretCipher = "synthetic",
                updatedAtMillis = 1000L
            ),
            PersonalDictionaryEntry(
                id = "snip_1",
                word = "https://runee.fun",
                shortcut = "",
                folder = SettingsRepository.FOLDER_BALASAN_CEPAT,
                updatedAtMillis = 1010L
            )
        )
        var tf = TextFieldValue("")
        val settings = KeyboardSettings()
        val controller = KeyboardController(
            TextFieldImeTarget(getValue = { tf }, setValue = { tf = it })
        )

        // Mengetik "run" harus menampilkan keduanya: tautan snip dan email totp (tidak tertutup folderSuggestions)
        "run".forEach { controller.onCharacterTap(it.toString(), settings, entries) }
        assertTrue(controller.folderSuggestions.isEmpty())
        assertTrue(controller.suggestions.contains("runee.fun"))
        assertTrue(controller.suggestions.contains("runakun01@example.test"))

        controller.onSuggestionTap("runee.fun", settings, entries)
        assertEquals("https://runee.fun", tf.text)

        // Huruf besar di awal ("Run") tetap mempertahankan huruf asli email dan menyisipkan tanpa spasi tambahan
        tf = TextFieldValue("")
        controller.invalidateLocalWordCache()
        controller.onShiftTap()
        "run".forEach { controller.onCharacterTap(it.toString(), settings, entries) }
        assertTrue(controller.suggestions.contains("runee.fun"))
        assertTrue(controller.suggestions.contains("runakun01@example.test"))
        controller.onSuggestionTap("runakun01@example.test", settings, entries)
        assertEquals("runakun01@example.test", tf.text)
        assertTrue(controller.suggestions.isEmpty())
    }
}
