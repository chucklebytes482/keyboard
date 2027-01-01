package runee.`fun`.keyboard

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import runee.`fun`.keyboard.data.SettingsRepository

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TrashPurgeOnReadTest {
    @get:Rule val temporaryFolder = TemporaryFolder()

    @Test
    fun trashEntryOlderThanThreeDaysIsTombstonedWhenDictionaryIsRead() = runTest {
        val day = 24L * 60 * 60 * 1000
        val now = System.currentTimeMillis()
        val dir = temporaryFolder.newFolder()
        val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            dir.resolve("dictionary.preferences_pb")
        }
        dataStore.edit {
            it[stringPreferencesKey("dictionary_json")] = """
                [
                    {"id":"old","word":"lama","folder":"tmp","trashedFrom":"snip","updatedAtMillis":${now - 4 * day}},
                    {"id":"new","word":"baru","folder":"tmp","trashedFrom":"snip","updatedAtMillis":${now - 1 * day}},
                    {"id":"live","word":"aktif","folder":"snip","updatedAtMillis":${now - 30 * day}}
                ]
            """.trimIndent()
        }

        val entries = SettingsRepository(dataStore).dictionaryFlow.first()

        val old = entries.single { it.id == "old" }
        assertTrue(old.deleted)
        assertEquals(SettingsRepository.FOLDER_SAMPAH, old.folder)

        val recent = entries.single { it.id == "new" }
        assertFalse(recent.deleted)
        assertEquals(SettingsRepository.FOLDER_SAMPAH, recent.folder)

        val live = entries.single { it.id == "live" }
        assertFalse(live.deleted)
        assertEquals("snip", live.folder)
    }

    @Test
    fun purgeIsPersistedSoSecondReadDoesNotChangeEntry() = runTest {
        val day = 24L * 60 * 60 * 1000
        val now = System.currentTimeMillis()
        val dir = temporaryFolder.newFolder()
        val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            dir.resolve("dictionary.preferences_pb")
        }
        dataStore.edit {
            it[stringPreferencesKey("dictionary_json")] = """
                [{"id":"old","word":"lama","folder":"tmp","trashedFrom":"pwd","updatedAtMillis":${now - 5 * day}}]
            """.trimIndent()
        }
        val repo = SettingsRepository(dataStore)

        val first = repo.dictionaryFlow.first().single { it.id == "old" }
        val second = repo.dictionaryFlow.first().single { it.id == "old" }

        assertTrue(first.deleted)
        assertEquals(first.updatedAtMillis, second.updatedAtMillis)
    }
}
