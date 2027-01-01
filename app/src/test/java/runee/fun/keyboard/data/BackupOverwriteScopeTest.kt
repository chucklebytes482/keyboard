package runee.`fun`.keyboard.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import runee.`fun`.keyboard.model.PersonalDictionaryEntry

/**
 * Mekanisme timpa hanya milik folder snip. Berkas cadangan yang diedit
 * (snip.json polos, env.pgp, gabungan cadangan utama) tidak boleh menimpa
 * atau menghapus entri folder lain: pwd, env, num, mfa, phrs, tmp.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BackupOverwriteScopeTest {

    private fun sensitiveLocal() = listOf(
        PersonalDictionaryEntry(id = "p1", word = "kata-sandi-rahasia", folder = "pwd", updatedAtMillis = 100L),
        PersonalDictionaryEntry(id = "e1", word = "ghp_****", folder = "env", secretCipher = "cipher-env", updatedAtMillis = 100L),
        PersonalDictionaryEntry(id = "n1", word = "081234567890", folder = "num", updatedAtMillis = 100L),
        PersonalDictionaryEntry(id = "m1", word = "akun@contoh.id", folder = "mfa", secretCipher = "cipher-seed", updatedAtMillis = 100L),
        PersonalDictionaryEntry(id = "f1", word = "frasa", folder = "phrs", secretCipher = "cipher-frasa", updatedAtMillis = 100L),
        PersonalDictionaryEntry(id = "t1", word = "di sampah", folder = "tmp", trashedFrom = "pwd", updatedAtMillis = 100L),
        PersonalDictionaryEntry(id = "s1", word = "snip lama", folder = "snip", updatedAtMillis = 100L)
    )

    @Test
    fun snipOverwrite_neverTouchesOtherFolders_evenWithCollidingIdsAndScope() {
        val rows = listOf(
            // Id bertabrakan dengan entri pwd: tidak boleh menimpanya.
            SnipTransfer.SnipRow(id = "p1", word = "snip baru", updatedAtMillis = 999L),
            SnipTransfer.SnipRow(id = "m1", word = "snip lain", updatedAtMillis = 999L)
        )
        // Scope bernama folder sensitif pun hanya menimpa subfolder snip itu.
        var nextId = 0
        val result = SnipTransfer.overwrite(sensitiveLocal(), rows, nowMillis = 1000L, scopeSubfolder = "pwd") { "baru-${++nextId}" }
        val byId = result.associateBy { it.id }
        assertEquals("kata-sandi-rahasia", byId.getValue("p1").word)
        assertEquals("pwd", byId.getValue("p1").folder)
        assertEquals("cipher-seed", byId.getValue("m1").secretCipher)
        assertEquals("mfa", byId.getValue("m1").folder)
        for (id in listOf("e1", "n1", "f1", "t1", "s1")) {
            assertTrue("entri $id harus utuh", byId.containsKey(id))
        }
        assertEquals(2, result.count { it.folder == "snip" && it.word.startsWith("snip ") && it.id != "s1" })
    }

    @Test
    fun snipMerge_rowIdCollidingWithSensitiveEntry_doesNotConvertIt() {
        val rows = listOf(
            SnipTransfer.SnipRow(id = "p1", word = "hasil edit berkas", updatedAtMillis = 999L)
        )
        val result = SnipTransfer.merge(sensitiveLocal(), rows, nowMillis = 1000L) { "id-baru" }
        val pwd = result.single { it.id == "p1" }
        assertEquals("pwd", pwd.folder)
        assertEquals("kata-sandi-rahasia", pwd.word)
        assertTrue(result.any { it.id == "id-baru" && it.folder == "snip" })
    }

    @Test
    fun mergeDictionaryLists_snipRemoteCannotOverwriteSensitiveLocal() {
        val remote = listOf(
            PersonalDictionaryEntry(id = "p1", word = "timpa", folder = "snip", updatedAtMillis = 999L),
            PersonalDictionaryEntry(id = "e1", word = "ghp_****", folder = "env", updatedAtMillis = 999L)
        )
        val merged = SettingsRepository.mergeDictionaryLists(sensitiveLocal(), remote).associateBy { it.id }
        assertEquals("pwd", merged.getValue("p1").folder)
        assertEquals("kata-sandi-rahasia", merged.getValue("p1").word)
        // Cadangan tanpa cipher tidak menghapus cipher lokal.
        assertEquals("cipher-env", merged.getValue("e1").secretCipher)
        // Entri lokal yang tidak ada di cadangan tidak terhapus.
        for (id in listOf("n1", "m1", "f1", "t1", "s1")) {
            assertTrue("entri $id harus utuh", merged.containsKey(id))
        }
    }

    @Test
    fun envBackupDecode_ignoresEntriesOutsideEnvFolder() {
        val json = """
            {"format":"keyboard-env-backup","updatedAtMillis":999,"folders":["env","pwd"],
             "entries":[
               {"id":"e1","word":"ghp_****","shortcut":"token","folder":"env","updatedAtMillis":999,"deleted":false,"seed":"nilai-env-baru"},
               {"id":"p1","word":"","shortcut":"","folder":"tmp","trashedFrom":"pwd","updatedAtMillis":999,"deleted":true},
               {"id":"m1","word":"timpa","shortcut":"x","folder":"snip","updatedAtMillis":999,"deleted":false}
             ]}
        """.trimIndent()
        val decoded = EnvBackup.decode(json)
        assertEquals(listOf("e1"), decoded.entries.map { it.entry.id })
        assertEquals(listOf("env"), decoded.folders)
    }
}
