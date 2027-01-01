package runee.`fun`.keyboard

import androidx.compose.ui.text.input.TextFieldValue
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import runee.`fun`.keyboard.data.DictionaryEngine
import runee.`fun`.keyboard.data.SettingsRepository
import runee.`fun`.keyboard.ime.KeyboardController
import runee.`fun`.keyboard.ime.TextFieldImeTarget
import runee.`fun`.keyboard.model.KeyboardLanguage
import runee.`fun`.keyboard.model.KeyboardSettings
import runee.`fun`.keyboard.model.PersonalDictionaryEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/**
 * Regresi penyisipan snip dari kolom saran (entri multi-baris, subfolder,
 * pemicu 3 karakter awal, dan normalisasi pintasan). Data sintetis saja.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SnipInsertTest {

    @get:Rule val temporaryFolder = TemporaryFolder()

    @After
    fun drainMainLooper() {
        // Kuras notifikasi GlobalSnapshotManager pada AndroidUiDispatcher.Main sebelum looper direset (robolectric#7055).
        ShadowLooper.idleMainLooper()
    }

    private val snipEntry = PersonalDictionaryEntry(
        id = "s1",
        word = "Salam hangat\nHormat kami,\nBudi",
        shortcut = "",
        folder = SettingsRepository.FOLDER_BALASAN_CEPAT,
        updatedAtMillis = 200L
    )

    @Test
    fun snipMultilineFirstThreeChars_suggestionCarriesWholeEntry() {
        val result = DictionaryEngine.getSuggestions("sal", "", listOf(snipEntry))
        assertEquals(listOf("Salam hangat"), result.suggestions)
        assertEquals(snipEntry.word, result.insertTexts["Salam hangat"])
    }

    @Test
    fun snipMultilinePrefix_suggestionCarriesWholeEntry() {
        val entry = snipEntry.copy(id = "s2", shortcut = "")
        val result = DictionaryEngine.getSuggestions(
            currentWord = "sala",
            previousWord = "",
            personalEntries = listOf(entry)
        )
        assertTrue(result.suggestions.contains("Salam hangat"))
        assertEquals(entry.word, result.insertTexts["Salam hangat"])
    }

    @Test
    fun snipMultilineManualShortcut_suggestionCarriesWholeEntry() {
        val withShortcut = snipEntry.copy(id = "s1_sc", shortcut = "ttd")
        val result = DictionaryEngine.getSuggestions("ttd", "", listOf(withShortcut))
        assertEquals("Salam hangat", result.primaryAutoCorrect)
        assertEquals(withShortcut.word, result.insertTexts["Salam hangat"])
    }

    @Test
    fun snipSingleLine_triggersByFirstThreeCharsAndManualShortcut() {
        val single = PersonalDictionaryEntry(
            id = "s3",
            word = "Halo semuanya",
            shortcut = "hs",
            folder = SettingsRepository.FOLDER_BALASAN_CEPAT,
            updatedAtMillis = 300L
        )
        val byShortcut = DictionaryEngine.getSuggestions("hs", "", listOf(single))
        assertEquals("Halo semuanya", byShortcut.primaryAutoCorrect)
        assertTrue(byShortcut.insertTexts.isEmpty())
        // Gabungan folder+isi tetap tidak aktif; 3 karakter awal isi tetap bekerja.
        val result = DictionaryEngine.getSuggestions("hal", "", listOf(single))
        assertEquals(listOf("Halo semuanya"), result.suggestions)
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

        "sal".forEach { controller.onCharacterTap(it.toString(), settings, entries) }
        assertEquals("sal", tf.text)
        assertEquals(listOf("Salam hangat"), controller.suggestions)

        controller.onSuggestionTap("Salam hangat", settings, entries)
        assertEquals(snipEntry.word, tf.text)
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
    fun sharedThreeCharPrefixBetweenTotpEmailAndSnip_showsBothSuggestions() {
        val entries = listOf(
            PersonalDictionaryEntry(
                id = "totp_1",
                word = "runakun01@example.test\ngoogle.com",
                shortcut = "mfagoogler",
                folder = SettingsRepository.FOLDER_A2F,
                secretCipher = "synthetic",
                updatedAtMillis = 1000L
            ),
            PersonalDictionaryEntry(
                id = "snip_1",
                word = "runee.fun",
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

        // Mengetik "run" harus menampilkan keduanya: entri snip dan email totp (tidak tertutup folderSuggestions)
        "run".forEach { controller.onCharacterTap(it.toString(), settings, entries) }
        assertTrue(controller.folderSuggestions.isEmpty())
        assertTrue(controller.suggestions.contains("runee.fun"))
        assertTrue(controller.suggestions.contains("runakun01@example.test"))

        controller.onSuggestionTap("runee.fun", settings, entries)
        assertEquals("runee.fun", tf.text)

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

    private fun snipItem(id: String, word: String, subfolder: String = "") = PersonalDictionaryEntry(
        id = id,
        word = word,
        folder = SettingsRepository.FOLDER_BALASAN_CEPAT,
        subfolder = subfolder,
        updatedAtMillis = 100L
    )

    private suspend fun TestScope.newRepository(): SettingsRepository {
        val dir = temporaryFolder.newFolder()
        val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            dir.resolve("dictionary.preferences_pb")
        }
        return SettingsRepository(dataStore)
    }

    @Test
    fun userSubfolderAndRootSnipTriggerByFirstThreeEntryCharsOnly() {
        val entries = listOf(
            snipItem("1", "Alpha prompt satu", "Prompt"),
            snipItem("2", "alpin\nbaris kedua", "prompt"),
            snipItem("3", "Beta prompt", "prompt"),
            snipItem("4", "/usr/local/bin", "prompt"),
            snipItem("5", "3d print sekali", "prompt"),
            snipItem("6", "Halo dunia", "")
        )
        val alp = DictionaryEngine.getSuggestions("alp", "", entries)
        assertEquals(listOf("Alpha prompt satu", "alpin"), alp.suggestions)
        assertEquals("alpin\nbaris kedua", alp.insertTexts["alpin"])
        assertEquals(listOf("/usr/local/bin"), DictionaryEngine.getSuggestions("/us", "", entries).suggestions)
        assertEquals(listOf("3d print sekali"), DictionaryEngine.getSuggestions("3d ", "", entries).suggestions)
        assertEquals(listOf("Halo dunia"), DictionaryEngine.getSuggestions("hal", "", entries).suggestions)
        // Gabungan folder+isi tidak dipakai.
        assertTrue(DictionaryEngine.getSuggestions("proalp", "", entries).suggestions.isEmpty())
    }

    @Test
    fun controllerSpacedEntryPrefixKeepsBufferAcrossSpace() {
        val entries = listOf(snipItem("1", "3d print sekali", "prompt"))
        var tf = TextFieldValue("")
        val settings = KeyboardSettings()
        val controller = KeyboardController(
            TextFieldImeTarget(getValue = { tf }, setValue = { tf = it })
        )
        "3d".forEach { controller.onCharacterTap(it.toString(), settings, entries) }
        controller.onSpaceTap(settings, entries)
        assertEquals(listOf("3d print sekali"), controller.suggestions)
        controller.onSuggestionTap("3d print sekali", settings, entries)
        assertEquals("3d print sekali", tf.text)
    }

    @Test
    fun savingAndRestoringSnipPreservesNormalizedShortcut() = runTest {
        val repo = newRepository()
        val snip = SettingsRepository.FOLDER_BALASAN_CEPAT
        repo.upsertDictionaryEntry(
            word = "Salam hangat",
            shortcut = " SH ",
            language = KeyboardLanguage.INDONESIAN.code,
            folder = snip
        )
        val saved = repo.dictionaryFlow.first().single()
        assertEquals("sh", saved.shortcut)

        repo.deleteEntriesAndFolders(entryIds = setOf(saved.id), folderPaths = emptySet())
        repo.restoreFromTrash(entryIds = setOf(saved.id))
        val restored = repo.dictionaryFlow.first().single()
        assertEquals(snip, restored.folder)
        assertEquals("sh", restored.shortcut)
    }
}
