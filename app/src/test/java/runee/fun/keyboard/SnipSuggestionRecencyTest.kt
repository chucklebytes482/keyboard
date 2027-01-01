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
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/**
 * Urutan kolom saran entri snip berdasarkan penggunaan terakhir:
 * yang terakhir disisipkan di depan, yang belum pernah dipakai sesudahnya
 * dengan urutan alfabetis yang stabil. Data sintetis saja.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SnipSuggestionRecencyTest {

    @After
    fun drainMainLooper() {
        ShadowLooper.idleMainLooper()
    }

    private fun snip(id: String, word: String, shortcut: String = "") = PersonalDictionaryEntry(
        id = id,
        word = word,
        shortcut = shortcut,
        folder = SettingsRepository.FOLDER_BALASAN_CEPAT,
        updatedAtMillis = 100L
    )

    private val pagi = snip("s_pagi", "Salam pagi, semoga sehat selalu")
    private val siang = snip("s_siang", "Salam siang, semoga sehat selalu")
    private val malam = snip("s_malam", "Salam malam, semoga sehat selalu")
    private val entries = listOf(pagi, siang, malam)

    @Test
    fun prefixSuggestions_lastUsedFirst_neverUsedAlphabeticalBehind() {
        val noUsage = DictionaryEngine.getSuggestions("sal", "", entries)
        assertEquals(
            listOf("Salam malam, semoga sehat selalu", "Salam pagi, semoga sehat selalu", "Salam siang, semoga sehat selalu"),
            noUsage.suggestions
        )

        val usage = mapOf(
            DictionaryEngine.usageEntryKey("s_pagi") to 500L,
            DictionaryEngine.usageEntryKey("s_siang") to 900L
        )
        val ordered = DictionaryEngine.getSuggestions("sal", "", entries, usage)
        assertEquals(
            listOf("Salam siang, semoga sehat selalu", "Salam pagi, semoga sehat selalu", "Salam malam, semoga sehat selalu"),
            ordered.suggestions
        )
        // Label chip membawa ID entri snip agar ketukan berikutnya bisa dicatat.
        assertEquals("s_siang", ordered.snipEntryIdsByLabel["Salam siang, semoga sehat selalu"])
    }

    @Test
    fun prefixSuggestions_tiedUsageAndNewEntry_stableAlphabetical() {
        val baru = snip("s_baru", "Salam baru, semoga sehat selalu")
        val usage = mapOf(
            DictionaryEngine.usageEntryKey("s_siang") to 700L,
            DictionaryEngine.usageEntryKey("s_pagi") to 700L
        )
        val ordered = DictionaryEngine.getSuggestions("sal", "", entries + baru, usage)
        assertEquals(
            listOf(
                "Salam pagi, semoga sehat selalu",
                "Salam siang, semoga sehat selalu",
                "Salam baru, semoga sehat selalu",
                "Salam malam, semoga sehat selalu"
            ),
            ordered.suggestions
        )
    }

    @Test
    fun exactSharedShortcut_lastUsedFirst() {
        val hormat = snip("s_hormat", "Hormat kami, tim dukungan", shortcut = "hs")
        val hangat = snip("s_hangat", "Hangat selalu untukmu", shortcut = "hs")
        val usage = mapOf(DictionaryEngine.usageEntryKey("s_hormat") to 800L)
        val ordered = DictionaryEngine.getSuggestions("hs", "", listOf(hormat, hangat), usage)
        assertEquals(listOf("Hormat kami, tim dukungan", "Hangat selalu untukmu"), ordered.suggestions)
    }

    @Test
    fun manualShortcutPrefix_lastUsedFirst() {
        val rumah = snip("s_rumah", "Jalan Melati nomor satu", shortcut = "alamatrumah")
        val kantor = snip("s_kantor", "Jalan Kenanga nomor dua", shortcut = "alamatkantor")
        val usage = mapOf(DictionaryEngine.usageEntryKey("s_kantor") to 800L)
        val ordered = DictionaryEngine.getSuggestions("ala", "", listOf(rumah, kantor), usage)
        assertEquals(listOf("Jalan Kenanga nomor dua", "Jalan Melati nomor satu"), ordered.suggestions)
    }

    @Test
    fun exactShortcutTier_staysAheadOfRecentlyUsedPrefixMatch() {
        val exact = snip("s_exact", "Tanda tangan digital saya", shortcut = "sal")
        val usage = mapOf(DictionaryEngine.usageEntryKey("s_siang") to 900L)
        val ordered = DictionaryEngine.getSuggestions("sal", "", entries + exact, usage)
        assertEquals("Tanda tangan digital saya", ordered.suggestions.first())
        assertEquals("Salam siang, semoga sehat selalu", ordered.suggestions[1])
    }

    @Test
    fun deletedEntryUsage_ignored_renamedEntryKeepsUsage() {
        val usage = mapOf(
            DictionaryEngine.usageEntryKey("s_malam") to 900L,
            DictionaryEngine.usageEntryKey("s_pagi") to 500L
        )
        val withDeleted = listOf(pagi, siang, malam.copy(deleted = true))
        val ordered = DictionaryEngine.getSuggestions("sal", "", withDeleted, usage)
        assertEquals(
            listOf("Salam pagi, semoga sehat selalu", "Salam siang, semoga sehat selalu"),
            ordered.suggestions
        )

        // Ganti nama mempertahankan ID, jadi urutan pakainya ikut terbawa.
        val renamed = listOf(pagi.copy(word = "Salam pagi, kabar baik untukmu"), siang, malam)
        val afterRename = DictionaryEngine.getSuggestions("sal", "", renamed, usage)
        assertEquals("Salam malam, semoga sehat selalu", afterRename.suggestions.first())
        assertEquals("Salam pagi, kabar baik untukmu", afterRename.suggestions[1])
    }

    @Test
    fun nonSnipEntryUsage_doesNotReorder() {
        val biasa = PersonalDictionaryEntry(
            id = "b_zebra",
            word = "Salam zebra untuk semua",
            folder = "",
            updatedAtMillis = 100L
        )
        val usage = mapOf(DictionaryEngine.usageEntryKey("b_zebra") to 999_999L)
        val ordered = DictionaryEngine.getSuggestions("sal", "", listOf(biasa, pagi), usage)
        assertEquals(
            listOf("Salam pagi, semoga sehat selalu", "Salam zebra untuk semua"),
            ordered.suggestions
        )
        assertTrue(ordered.snipEntryIdsByLabel.values.none { it == "b_zebra" })
    }

    @Test
    fun suggestionTap_recordsUsageAndReorders_nextTime() {
        var tf = TextFieldValue("")
        val settings = KeyboardSettings()
        val recorded = mutableListOf<Pair<String, Long>>()
        var fakeClock = 1_000L
        val controller = KeyboardController(
            target = TextFieldImeTarget(getValue = { tf }, setValue = { tf = it }),
            decryptSecret = { null },
            nowMillis = { fakeClock },
            onRecordSuggestionUsage = { k, ts -> recorded += k to ts }
        )

        "sal".forEach { controller.onCharacterTap(it.toString(), settings, entries) }
        assertEquals(
            listOf("Salam malam, semoga sehat selalu", "Salam pagi, semoga sehat selalu", "Salam siang, semoga sehat selalu"),
            controller.suggestions
        )
        // Sekadar tampil di kolom saran tidak mencatat penggunaan.
        assertTrue(recorded.isEmpty())

        controller.onSuggestionTap("Salam siang, semoga sehat selalu", settings, entries)
        assertEquals("Salam siang, semoga sehat selalu", tf.text)
        assertTrue(recorded.any { it.first == DictionaryEngine.usageEntryKey("s_siang") })

        // Ketik lagi: entri yang terakhir dipakai sekarang paling depan.
        tf = TextFieldValue("")
        controller.invalidateLocalWordCache()
        fakeClock += 100L
        "sal".forEach { controller.onCharacterTap(it.toString(), settings, entries) }
        assertEquals("Salam siang, semoga sehat selalu", controller.suggestions.first())
    }
}
