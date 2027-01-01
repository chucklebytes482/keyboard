package runee.`fun`.keyboard

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import runee.`fun`.keyboard.data.SecretVault
import runee.`fun`.keyboard.data.SettingsRepository

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MfaAutoMergeTest {
    @get:Rule val temporaryFolder = TemporaryFolder()

    private fun newRepository(scope: kotlinx.coroutines.CoroutineScope): SettingsRepository {
        val dir = temporaryFolder.newFolder()
        val dataStore = PreferenceDataStoreFactory.create(scope = scope) {
            dir.resolve("dictionary.preferences_pb")
        }
        return SettingsRepository(dataStore)
    }

    @Test
    fun editingEmailAndWebsiteToMatchAnotherEntryMergesComplementaryColumns() = runTest {
        val repo = newRepository(backgroundScope)
        val seedA = "JBSWY3DPEHPK3PXP"
        // Entri A: punya TOTP, belum punya passkey/username/identitas.
        repo.upsertDictionaryEntry(
            word = "", shortcut = "", language = "id-ID",
            existingId = "mfa-a", folder = "mfa",
            secretCipher = SecretVault.encrypt(seedA),
            email = "lama@contoh.test", website = "satu.example"
        )
        // Entri B: punya passkey/username/identitas, belum punya TOTP.
        repo.upsertDictionaryEntry(
            word = "", shortcut = "", language = "id-ID",
            existingId = "mfa-b", folder = "mfa",
            email = "tujuan@contoh.test", website = "dua.example",
            username = "pengguna-dua", identity = "Identitas dua"
        )
        repo.savePasskey(
            credentialId = "credB1234567890",
            rpId = "dua.example",
            userName = "tujuan@contoh.test",
            userDisplayName = "Tujuan",
            userHandle = "uh-b",
            privateKeyPkcs8B64Url = "privKeyB"
        )

        // Edit email + website A menjadi sama dengan B (huruf email dan subdomain
        // disamakan) -> saat disimpan langsung digabung, bukan ditolak duplikat.
        repo.upsertDictionaryEntry(
            word = "", shortcut = "", language = "id-ID",
            existingId = "mfa-a", folder = "mfa",
            email = "Tujuan@contoh.test", website = "login.dua.example"
        )

        val entries = repo.dictionaryFlow.first()
        val active = entries.filter { !it.deleted && it.folder == "mfa" }
        assertEquals(1, active.size)
        val merged = active.single()
        assertEquals("mfa-a", merged.id)
        assertEquals("Tujuan@contoh.test\ndua.example", merged.word)
        assertEquals(seedA, SecretVault.decryptOrNull(merged.secretCipher))
        assertEquals("credB1234567890", merged.passkeyId)
        assertEquals("pengguna-dua", merged.username)
        assertEquals("Identitas dua", merged.identity)
        // Entri B menjadi tombstone agar cadangan tidak mengembalikannya.
        val tombstone = entries.single { it.id == "mfa-b" }
        assertTrue(tombstone.deleted)
        // Rekaman passkey B kini tertaut ke entri hasil gabungan.
        assertEquals("mfa-a", repo.getPasskeys().single().entryId)
    }

    @Test
    fun conflictingColumnsAreNotOverwrittenAndLosersGoToHistoryOrIdentity() = runTest {
        val repo = newRepository(backgroundScope)
        val seedA = "JBSWY3DPEHPK3PXP"
        val seedB = "GEZDGNBVGY3TQOJQ"
        repo.upsertDictionaryEntry(
            word = "", shortcut = "", language = "id-ID",
            existingId = "mfa-a", folder = "mfa",
            secretCipher = SecretVault.encrypt(seedA),
            email = "lama@contoh.test", website = "satu.example",
            username = "alice", identity = "Baris A"
        )
        repo.upsertDictionaryEntry(
            word = "", shortcut = "", language = "id-ID",
            existingId = "mfa-b", folder = "mfa",
            secretCipher = SecretVault.encrypt(seedB),
            email = "tujuan@contoh.test", website = "dua.example",
            username = "bob", identity = "Baris B"
        )

        repo.upsertDictionaryEntry(
            word = "", shortcut = "", language = "id-ID",
            existingId = "mfa-a", folder = "mfa",
            email = "tujuan@contoh.test", website = "dua.example",
            username = "alice", identity = "Baris A"
        )

        val merged = repo.dictionaryFlow.first()
            .single { !it.deleted && it.folder == "mfa" }
        // Kolom terisi di entri yang diedit tidak ditimpa.
        assertEquals(seedA, SecretVault.decryptOrNull(merged.secretCipher))
        assertEquals("alice", merged.username)
        // Seed B yang bentrok masuk riwayat TOTP, identitas digabung per baris,
        // username B dipertahankan sebagai baris identitas.
        assertEquals(
            listOf(seedB),
            merged.totpHistory.map { SecretVault.decryptOrNull(it.secretCipher) }
        )
        assertEquals(listOf("Baris A", "Baris B", "bob"), merged.identity.lines())
    }

    @Test
    fun explicitClearIsRespectedAndTargetSeedGoesToHistory() = runTest {
        val repo = newRepository(backgroundScope)
        val seedA = "JBSWY3DPEHPK3PXP"
        val seedB = "GEZDGNBVGY3TQOJQ"
        repo.upsertDictionaryEntry(
            word = "", shortcut = "", language = "id-ID",
            existingId = "mfa-a", folder = "mfa",
            secretCipher = SecretVault.encrypt(seedA),
            email = "lama@contoh.test", website = "satu.example"
        )
        repo.upsertDictionaryEntry(
            word = "", shortcut = "", language = "id-ID",
            existingId = "mfa-b", folder = "mfa",
            secretCipher = SecretVault.encrypt(seedB),
            email = "tujuan@contoh.test", website = "dua.example"
        )

        // Pengguna sengaja mengosongkan TOTP A sambil menyamakan email+website
        // dengan B: kolom aktif tetap kosong, seed B masuk riwayat.
        repo.upsertDictionaryEntry(
            word = "", shortcut = "", language = "id-ID",
            existingId = "mfa-a", folder = "mfa",
            email = "tujuan@contoh.test", website = "dua.example",
            clearSecret = true
        )

        val merged = repo.dictionaryFlow.first()
            .single { !it.deleted && it.folder == "mfa" }
        assertEquals("", merged.secretCipher)
        assertEquals(
            setOf(seedA, seedB),
            merged.totpHistory.map { SecretVault.decryptOrNull(it.secretCipher) }.toSet()
        )
    }
}
