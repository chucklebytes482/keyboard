package runee.`fun`.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import runee.`fun`.keyboard.data.SnipTransfer
import runee.`fun`.keyboard.model.PersonalDictionaryEntry

class SnipTransferTest {

    @Test
    fun `berkas backup otomatis hanya snip tanpa larangan domain`() {
        val entries = listOf(
            PersonalDictionaryEntry(id = "1", word = "gate:run", shortcut = "gr", folder = "snip"),
            PersonalDictionaryEntry(id = "2", word = "https://google.com perintah", folder = "snip", subfolder = "perintah"),
            PersonalDictionaryEntry(id = "3", word = "rahasia-pwd-123", folder = "pwd"),
            PersonalDictionaryEntry(id = "4", word = "seed-totp", folder = "mfa"),
            PersonalDictionaryEntry(id = "5", word = "snip terhapus", folder = "snip", deleted = true)
        )
        val json = SnipTransfer.encode(entries)
        assertTrue(json.contains("gate:run"))
        assertTrue(json.contains("\"shortcut\": \"gr\""))
        assertTrue(json.contains("google.com"))
        assertTrue(!json.contains("rahasia-pwd-123"))
        assertTrue(!json.contains("seed-totp"))
        assertTrue(!json.contains("snip terhapus"))
    }

    @Test
    fun `merge menambah entri baru dan dedupe kata subfolder`() {
        val local = listOf(
            PersonalDictionaryEntry(
                id = "1", word = "awal sesi", folder = "snip",
                subfolder = "perintah", updatedAtMillis = 100L
            )
        )
        val rows = listOf(
            SnipTransfer.SnipRow(word = "awal sesi", subfolder = "perintah", updatedAtMillis = 100L),
            SnipTransfer.SnipRow(word = "gate:run", shortcut = "gate", subfolder = "perintah", note = "catatan", updatedAtMillis = 200L)
        )
        var nextId = 0
        val merged = SnipTransfer.merge(local, rows, nowMillis = 300L) { "new-${++nextId}" }
        assertEquals(2, merged.size)
        val added = merged.first { it.word == "gate:run" }
        assertEquals("snip", added.folder)
        assertEquals("gate", added.shortcut)
        assertEquals("perintah", added.subfolder)
        assertEquals("catatan", added.note)
        assertEquals(200L, added.updatedAtMillis)
    }

    @Test
    fun `merge baris lebih baru menang baris lama tidak menimpa lokal`() {
        val local = listOf(
            PersonalDictionaryEntry(
                id = "1", word = "awal sesi", shortcut = "lokal", folder = "snip",
                updatedAtMillis = 500L
            )
        )
        val older = SnipTransfer.merge(
            local,
            listOf(SnipTransfer.SnipRow(word = "awal sesi", shortcut = "lama", updatedAtMillis = 100L)),
            nowMillis = 600L
        ) { "x" }
        assertEquals("lokal", older[0].shortcut)

        val newer = SnipTransfer.merge(
            local,
            listOf(SnipTransfer.SnipRow(word = "awal sesi", shortcut = "baru", note = "n", updatedAtMillis = 900L)),
            nowMillis = 1000L
        ) { "x" }
        assertEquals(1, newer.size)
        assertEquals("baru", newer[0].shortcut)
        assertEquals("n", newer[0].note)
        assertEquals(900L, newer[0].updatedAtMillis)
    }

    @Test
    fun `merge tidak menghidupkan entri yang dihapus lokal oleh baris lama`() {
        val local = listOf(
            PersonalDictionaryEntry(
                id = "1", word = "awal sesi", folder = "snip",
                updatedAtMillis = 500L, deleted = true
            )
        )
        val merged = SnipTransfer.merge(
            local,
            listOf(SnipTransfer.SnipRow(word = "awal sesi", updatedAtMillis = 100L)),
            nowMillis = 600L
        ) { "x" }
        assertEquals(1, merged.size)
        assertTrue(merged[0].deleted)
    }

    @Test
    fun `merge tidak menghidupkan entri snip yang sudah dipindah ke tmp baik dengan id maupun berkas lama tanpa id`() {
        val trashedRoot = PersonalDictionaryEntry(
            id = "s-root",
            word = "halo semua",
            folder = "tmp",
            trashedFrom = "snip",
            updatedAtMillis = 500L,
            deleted = false
        )
        val trashedSub = PersonalDictionaryEntry(
            id = "s-sub",
            word = "perintah kerja",
            folder = "tmp",
            trashedFrom = "snip/kerja",
            updatedAtMillis = 500L,
            deleted = false
        )
        val legacyRowsWithoutId = listOf(
            SnipTransfer.SnipRow(word = "halo semua", subfolder = "", updatedAtMillis = 100L),
            SnipTransfer.SnipRow(word = "perintah kerja", subfolder = "kerja", updatedAtMillis = 100L)
        )
        val mergedLegacy = SnipTransfer.merge(
            listOf(trashedRoot, trashedSub),
            legacyRowsWithoutId,
            nowMillis = 600L
        ) { "new-id" }
        assertEquals(2, mergedLegacy.size)
        assertTrue(mergedLegacy.all { it.folder == "tmp" })

        val rowsWithId = listOf(
            SnipTransfer.SnipRow(id = "s-root", word = "halo semua", subfolder = "", updatedAtMillis = 100L),
            SnipTransfer.SnipRow(id = "s-sub", word = "perintah kerja", subfolder = "kerja", updatedAtMillis = 100L)
        )
        val mergedWithId = SnipTransfer.merge(
            listOf(trashedRoot, trashedSub),
            rowsWithId,
            nowMillis = 600L
        ) { "new-id" }
        assertEquals(2, mergedWithId.size)
        assertTrue(mergedWithId.all { it.folder == "tmp" })
    }

    @Test
    fun `merge tidak menduplikasi entri snip yang diedit katanya dipindah subfolder atau sudah jadi tombstone permanen`() {
        val edited = PersonalDictionaryEntry(
            id = "s-edit",
            word = "teks sesudah diedit",
            folder = "snip",
            subfolder = "",
            updatedAtMillis = 500L
        )
        val moved = PersonalDictionaryEntry(
            id = "s-move",
            word = "teks dipindah",
            folder = "snip",
            subfolder = "kantor",
            updatedAtMillis = 500L
        )
        val purgedTombstone = PersonalDictionaryEntry(
            id = "s-purge",
            word = "",
            folder = "tmp",
            trashedFrom = "snip",
            updatedAtMillis = 800L,
            deleted = true
        )
        val staleRows = listOf(
            SnipTransfer.SnipRow(id = "s-edit", word = "teks sebelum diedit", subfolder = "", updatedAtMillis = 100L),
            SnipTransfer.SnipRow(id = "s-move", word = "teks dipindah", subfolder = "lama", updatedAtMillis = 100L),
            SnipTransfer.SnipRow(id = "s-purge", word = "teks terhapus permanen", subfolder = "", updatedAtMillis = 100L)
        )
        val merged = SnipTransfer.merge(
            listOf(edited, moved, purgedTombstone),
            staleRows,
            nowMillis = 900L
        ) { "dup-id" }
        assertEquals(3, merged.size)
        assertEquals("teks sesudah diedit", merged.single { it.id == "s-edit" }.word)
        assertEquals("kantor", merged.single { it.id == "s-move" }.subfolder)
        assertTrue(merged.single { it.id == "s-purge" }.deleted)
    }

    @Test
    fun `impor menimpa semua snip tapi folder lain utuh`() {
        val local = listOf(
            PersonalDictionaryEntry(id = "1", word = "lama", folder = "snip", updatedAtMillis = 900L),
            PersonalDictionaryEntry(id = "2", word = "rahasia", folder = "pwd", updatedAtMillis = 900L)
        )
        val file = SnipTransfer.parseFile(
            """{"format":"keyboard-snip","scopeSubfolder":"cmd","entries":[{"word":"baru","shortcut":"br","subfolder":"cmd","updatedAtMillis":100}]}"""
        )
        val result = SnipTransfer.overwrite(local, file.entries, nowMillis = 1000L) { "new-id" }
        // Scope disimpulkan dari isi berkas (cmd): root snip dan folder lain utuh.
        assertEquals(listOf("lama", "rahasia", "baru"), result.map { it.word })
        assertEquals("cmd", result.last().subfolder)
        // Scope cmd: subfolder lain tetap utuh, hanya cmd yang ditimpa.
        val scoped = SnipTransfer.overwrite(
            listOf(
                PersonalDictionaryEntry(id = "3", word = "cmd lama", folder = "snip", subfolder = "cmd"),
                PersonalDictionaryEntry(id = "4", word = "tautan tetap", folder = "snip", subfolder = "tautan")
            ),
            file.entries, nowMillis = 1000L, scopeSubfolder = "cmd"
        ) { "new-id-2" }
        assertEquals(listOf("tautan tetap", "baru"), scoped.map { it.word })
    }

    @Test
    fun `berkas hanya satu subfolder tanpa scope hanya menimpa subfolder itu`() {
        val local = listOf(
            PersonalDictionaryEntry(id = "1", word = "cmd lama", folder = "snip", subfolder = "cmd"),
            PersonalDictionaryEntry(id = "2", word = "root tetap", folder = "snip"),
            PersonalDictionaryEntry(id = "3", word = "contoh.id", folder = "snip", subfolder = "tautan"),
            PersonalDictionaryEntry(id = "4", word = "lain tetap", folder = "snip", subfolder = "kantor")
        )
        val file = SnipTransfer.parseFile(
            """{"format":"keyboard-snip","scopeSubfolder":"","entries":[{"word":"gate:run","shortcut":"garun","subfolder":"cmd","updatedAtMillis":100}]}"""
        )
        val result = SnipTransfer.overwrite(local, file.entries, nowMillis = 1000L) { "new-id" }
        assertEquals(listOf("root tetap", "contoh.id", "lain tetap", "gate:run"), result.map { it.word })
    }

    @Test
    fun `encode scope bintang dan berkas kosong ber-scope mengosongkan scope itu`() {
        val local = listOf(
            PersonalDictionaryEntry(id = "1", word = "cmd lama", folder = "snip", subfolder = "cmd"),
            PersonalDictionaryEntry(id = "2", word = "root tetap", folder = "snip")
        )
        assertTrue(SnipTransfer.encode(local).contains("\"scopeSubfolder\": \"*\""))
        val cleared = SnipTransfer.overwrite(
            local, emptyList(), nowMillis = 1000L, scopeSubfolder = "snip/cmd"
        ) { "new-id" }
        assertEquals(listOf("root tetap"), cleared.map { it.word })
        val allCleared = SnipTransfer.overwrite(
            local, emptyList(), nowMillis = 1000L, scopeSubfolder = "*"
        ) { "new-id" }
        assertEquals(emptyList<String>(), allCleared.map { it.word })
    }

    @Test
    fun `overwrite dedupe baris dan pintasan berspasi dipertahankan`() {
        val rows = listOf(
            SnipTransfer.SnipRow(word = "gate:run", shortcut = "gr", subfolder = "cmd"),
            SnipTransfer.SnipRow(word = "gate:run", shortcut = "api key", subfolder = "cmd")
        )
        val result = SnipTransfer.overwrite(emptyList(), rows, nowMillis = 1000L) { "new-id" }
        assertEquals(1, result.size)
        assertEquals("api key", result.single().shortcut)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `format asing ditolak`() {
        SnipTransfer.parse("""{"format":"lain","entries":[]}""")
    }
}
