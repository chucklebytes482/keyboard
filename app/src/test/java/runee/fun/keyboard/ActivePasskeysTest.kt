package runee.`fun`.keyboard

import org.junit.Assert.assertEquals
import org.junit.Test
import runee.`fun`.keyboard.data.SettingsRepository
import runee.`fun`.keyboard.model.PersonalDictionaryEntry

class ActivePasskeysTest {
    @Test
    fun maxThreeActiveOverflowToHistory() {
        val (active, overflow) = SettingsRepository.addActivePasskeys(
            listOf("wa", "meta", "ig"), listOf("baru")
        )
        assertEquals(listOf("meta", "ig", "baru"), active)
        assertEquals(listOf("wa"), overflow)
    }

    @Test
    fun legacySinglePasskeyMigrates() {
        val entry = PersonalDictionaryEntry(passkeyId = "lama")
        assertEquals(listOf("lama"), SettingsRepository.activePasskeyIds(entry))
    }
}
