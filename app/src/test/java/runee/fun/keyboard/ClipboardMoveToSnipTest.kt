package runee.`fun`.keyboard

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import runee.`fun`.keyboard.data.InMemoryClipboardBackingStore
import runee.`fun`.keyboard.data.SettingsRepository

/**
 * Regresi: ikon pojok kanan bawah pada entri papan klip memindahkan entri langsung ke root folder snip
 * (subfolder kosong) lalu menghapusnya dari riwayat papan klip. Data sintetis saja.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ClipboardMoveToSnipTest {
    @get:Rule val temporaryFolder = TemporaryFolder()

    private fun newRepository(
        scope: kotlinx.coroutines.CoroutineScope,
        store: InMemoryClipboardBackingStore = InMemoryClipboardBackingStore()
    ): Pair<SettingsRepository, InMemoryClipboardBackingStore> {
        val dir = temporaryFolder.newFolder()
        val dataStore = PreferenceDataStoreFactory.create(scope = scope) {
            dir.resolve("clipboard_move_snip.preferences_pb")
        }
        return SettingsRepository(dataStore, store) to store
    }

    @Test
    fun moveClipboardItemSavesToRootSnipAndRemovesFromClipboard() = runTest {
        val (repo, store) = newRepository(backgroundScope)
        repo.addClipboardText("halo satu").getOrThrow()
        repo.addClipboardText("halo dua").getOrThrow()

        val before = repo.clipboardFlow.first()
        assertEquals(2, before.size)
        val target = before.first { it.preview == "halo dua" }

        val res = repo.moveClipboardItemToSnip(target.id, target.preview)
        assertTrue(res.isSuccess)

        val dict = repo.dictionaryFlow.first()
        val moved = dict.single()
        assertEquals("halo dua", moved.word)
        assertEquals(SettingsRepository.FOLDER_BALASAN_CEPAT, moved.folder)
        assertEquals("", moved.subfolder)
        assertEquals("", moved.shortcut)

        val after = repo.clipboardFlow.first()
        assertEquals(1, after.size)
        assertEquals("halo satu", after.single().preview)
        assertNull(store.getFullText(target.id))
    }

    @Test
    fun moveLongClipboardItemSavesFullUntruncatedTextToRootSnip() = runTest {
        val (repo, store) = newRepository(backgroundScope)
        val longText = "baris-" + "x".repeat(260) + "-akhir"
        repo.addClipboardText(longText).getOrThrow()

        val clip = repo.clipboardFlow.first().single()
        assertTrue(clip.preview.length < longText.length)

        val res = repo.moveClipboardItemToSnip(clip.id, clip.preview)
        assertTrue(res.isSuccess)

        val moved = repo.dictionaryFlow.first().single()
        assertEquals(longText, moved.word)
        assertEquals(SettingsRepository.FOLDER_BALASAN_CEPAT, moved.folder)
        assertEquals("", moved.subfolder)
        assertTrue(repo.clipboardFlow.first().isEmpty())
        assertNull(store.getFullText(clip.id))
    }

    @Test
    fun moveHttpsClipboardItemSavesToRootSnipWithoutWebPrefix() = runTest {
        val (repo, _) = newRepository(backgroundScope)
        val url = "https://contoh.example/jalur/satu"
        repo.addClipboardText(url).getOrThrow()
        val clip = repo.clipboardFlow.first().single()

        assertTrue(repo.moveClipboardItemToSnip(clip.id, clip.preview).isSuccess)

        val moved = repo.dictionaryFlow.first().single()
        assertEquals("contoh.example/jalur/satu", moved.word)
        assertEquals(SettingsRepository.FOLDER_BALASAN_CEPAT, moved.folder)
        assertEquals("", moved.subfolder)
        assertTrue(repo.clipboardFlow.first().isEmpty())
    }

    @Test
    fun moveDuplicateEntryFailsAndKeepsClipboardItemIntact() = runTest {
        val (repo, store) = newRepository(backgroundScope)
        repo.upsertDictionaryEntry(
            word = "teks duplikat",
            shortcut = "",
            language = "id-ID",
            folder = SettingsRepository.FOLDER_BALASAN_CEPAT
        )
        repo.addClipboardText("teks duplikat").getOrThrow()
        val clip = repo.clipboardFlow.first().single()

        val res = repo.moveClipboardItemToSnip(clip.id, clip.preview)
        assertTrue(res.isFailure)
        assertEquals(1, repo.clipboardFlow.first().size)
        assertEquals("teks duplikat", store.getFullText(clip.id))
    }

    @Test
    fun moveShortClipboardItemUnderSevenCharsFailsAndKeepsClipboardItemIntact() = runTest {
        val (repo, store) = newRepository(backgroundScope)
        repo.addClipboardText("pendek").getOrThrow()
        val clip = repo.clipboardFlow.first().single()

        val res = repo.moveClipboardItemToSnip(clip.id, clip.preview)
        assertTrue(res.isFailure)
        assertTrue(repo.dictionaryFlow.first().isEmpty())
        assertEquals(1, repo.clipboardFlow.first().size)
        assertEquals("pendek", store.getFullText(clip.id))
    }

    @Test
    fun removeItemRemovesOnlyRequestedClipboardId() {
        val store = InMemoryClipboardBackingStore()
        val now = System.currentTimeMillis()
        val first = store.saveClipboardText("satu", now)!!
        val second = store.saveClipboardText("dua", now + 1)!!

        assertTrue(store.removeItem(first.id))
        assertFalse(store.removeItem("tidak-ada"))
        assertNull(store.getFullText(first.id))
        assertEquals("dua", store.getFullText(second.id))
        assertEquals(listOf(second.id), store.getPreviews().map { it.id })
    }
}
