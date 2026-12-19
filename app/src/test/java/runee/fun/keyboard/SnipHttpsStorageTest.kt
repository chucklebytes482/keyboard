package runee.`fun`.keyboard

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import runee.`fun`.keyboard.data.SettingsRepository
import runee.`fun`.keyboard.data.SnipUrl
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Regresi: entri snip "https://..." disimpan utuh (dapat ikon buka browser),
 * sedangkan awalan "www." tetap dibuang. Data sintetis saja.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SnipHttpsStorageTest {
    @get:Rule val temporaryFolder = TemporaryFolder()

    @Test
    fun httpsEntryInSnipSubfolderIsSavedWhole() = runTest {
        val dir = temporaryFolder.newFolder()
        val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            dir.resolve("dictionary.preferences_pb")
        }
        val repository = SettingsRepository(dataStore)
        repository.createSubfolder(SettingsRepository.FOLDER_BALASAN_CEPAT, "Akun")
        repository.upsertDictionaryEntry("https://www.contoh.com/a", "", "id-ID", folder = "snip/Akun")
        repository.upsertDictionaryEntry("www.contoh.com/b", "", "id-ID", folder = "snip/Akun")

        val saved = repository.dictionaryFlow.first()
        val https = saved.single { it.word.endsWith("/a") }
        assertEquals("https://www.contoh.com/a", https.word)
        assertEquals("https://www.contoh.com/a", SnipUrl.urlFor(SettingsRepository.entryFolderPath(https), https.word))
        val bare = saved.single { it.word.endsWith("/b") }
        assertEquals("contoh.com/b", bare.word)
        assertNull(SnipUrl.urlFor(SettingsRepository.entryFolderPath(bare), bare.word))
    }
}
