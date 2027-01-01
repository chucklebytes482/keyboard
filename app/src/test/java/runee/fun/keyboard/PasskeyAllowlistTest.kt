package runee.`fun`.keyboard

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import runee.`fun`.keyboard.data.InMemoryClipboardBackingStore
import runee.`fun`.keyboard.data.PasskeyAllowlist
import runee.`fun`.keyboard.data.PasskeyAllowlistAddResult
import runee.`fun`.keyboard.data.PasskeyAllowlistEntry
import runee.`fun`.keyboard.data.SettingsRepository

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PasskeyAllowlistTest {
    @get:Rule val temporaryFolder = TemporaryFolder()

    private val validFingerprint =
        (1..32).joinToString(":") { "%02X".format(it) }

    private fun newRepository(scope: kotlinx.coroutines.CoroutineScope): SettingsRepository {
        val dir = temporaryFolder.newFolder()
        val dataStore = PreferenceDataStoreFactory.create(scope = scope) {
            dir.resolve("passkey_allowlist.preferences_pb")
        }
        return SettingsRepository(dataStore, InMemoryClipboardBackingStore())
    }

    @Test
    fun fingerprintNormalizationUppercasesAndRequiresColonPairs() {
        assertEquals(
            validFingerprint,
            PasskeyAllowlist.normalizeFingerprint("  ${validFingerprint.lowercase()}  ")
        )
        // Spasi/baris baru hasil salin-tempel di tengah dibersihkan.
        assertEquals(
            validFingerprint,
            PasskeyAllowlist.normalizeFingerprint(validFingerprint.replace(":", ":\n"))
        )
        // Tanpa titik dua, kurang pasang, dan karakter non-hex ditolak.
        assertNull(PasskeyAllowlist.normalizeFingerprint(validFingerprint.replace(":", "")))
        assertNull(PasskeyAllowlist.normalizeFingerprint(validFingerprint.dropLast(3)))
        assertNull(PasskeyAllowlist.normalizeFingerprint("GG" + validFingerprint.drop(2)))
        assertNull(PasskeyAllowlist.normalizeFingerprint(""))
    }

    @Test
    fun packageNormalizationPreservesCaseAndValidates() {
        assertEquals(
            "Com.Example.Browser",
            PasskeyAllowlist.normalizePackageName("  Com.Example.Browser ")
        )
        assertNull(PasskeyAllowlist.normalizePackageName("browser"))
        assertNull(PasskeyAllowlist.normalizePackageName("com.example browser"))
        assertNull(PasskeyAllowlist.normalizePackageName("1com.example"))
        assertNull(PasskeyAllowlist.normalizePackageName(""))
    }

    @Test
    fun mergedKeepsBuiltInAndDropsInvalidOrDuplicateCustom() {
        val custom = listOf(
            PasskeyAllowlistEntry("com.example.browser", validFingerprint.lowercase()),
            // Duplikat persis kustom: dibuang. Fingerprint kedua yang berbeda
            // untuk paket yang sama sah, seperti Chrome Dev bawaan.
            PasskeyAllowlistEntry("com.example.browser", validFingerprint),
            PasskeyAllowlistEntry(
                "com.example.browser",
                (33..64).joinToString(":") { "%02X".format(it) }
            ),
            // Menabrak bawaan: dibuang, bawaan tidak ditimpa.
            PasskeyAllowlistEntry("com.android.chrome", validFingerprint),
            // Tidak sah: dibuang.
            PasskeyAllowlistEntry("bukan paket", validFingerprint),
            PasskeyAllowlistEntry("org.example.app", "bukan-sidik-jari")
        )
        val merged = PasskeyAllowlist.merged(custom)
        assertEquals(PasskeyAllowlist.BUILT_IN.size + 2, merged.size)
        assertEquals(PasskeyAllowlist.BUILT_IN, merged.take(PasskeyAllowlist.BUILT_IN.size))
        assertEquals(
            PasskeyAllowlistEntry("com.example.browser", validFingerprint),
            merged[PasskeyAllowlist.BUILT_IN.size]
        )
    }

    @Test
    fun validateRejectsDuplicatesWithClearResult() {
        val custom = listOf(PasskeyAllowlistEntry("com.example.browser", validFingerprint))
        assertEquals(
            PasskeyAllowlistAddResult.DUPLICATE_BUILT_IN,
            PasskeyAllowlist.validateNewEntry(custom, "com.android.chrome", validFingerprint).first
        )
        assertEquals(
            PasskeyAllowlistAddResult.DUPLICATE_CUSTOM,
            PasskeyAllowlist.validateNewEntry(custom, "com.example.browser", validFingerprint).first
        )
        assertEquals(
            PasskeyAllowlistAddResult.INVALID_PACKAGE,
            PasskeyAllowlist.validateNewEntry(custom, "browser", validFingerprint).first
        )
        assertEquals(
            PasskeyAllowlistAddResult.INVALID_FINGERPRINT,
            PasskeyAllowlist.validateNewEntry(custom, "org.example.app", "AA:BB").first
        )
        val (result, entry) = PasskeyAllowlist.validateNewEntry(
            custom, "org.example.app", validFingerprint.lowercase()
        )
        assertEquals(PasskeyAllowlistAddResult.ADDED, result)
        assertEquals(PasskeyAllowlistEntry("org.example.app", validFingerprint), entry)
    }

    @Test
    fun privilegedJsonContainsBuiltInAndCustom() {
        val json = PasskeyAllowlist.toPrivilegedAllowlistJson(
            PasskeyAllowlist.merged(
                listOf(PasskeyAllowlistEntry("com.example.browser", validFingerprint))
            )
        )
        assertTrue(json.startsWith("{\"apps\":["))
        assertTrue(json.contains("\"package_name\":\"com.android.chrome\""))
        assertTrue(json.contains("\"package_name\":\"org.mozilla.fenix\""))
        assertTrue(json.contains("\"package_name\":\"com.example.browser\""))
        assertTrue(json.contains("\"cert_fingerprint_sha256\":\"$validFingerprint\""))
        // Chrome Dev: dua signature release valid, satu entri paket di JSON.
        val chromeDev = PasskeyAllowlist.BUILT_IN.filter { it.packageName == "com.chrome.dev" }
        assertEquals(
            setOf(
                "90:44:EE:5F:EE:4B:BC:5E:21:DD:44:66:54:31:C4:EB:1F:1F:71:A3:27:16:A0:BC:92:7B:CB:B3:92:33:CA:BF",
                "3D:7A:12:23:01:9A:A3:9D:9E:A0:E3:43:6A:B7:C0:89:6B:FB:4F:B6:79:F4:DE:5F:E7:C2:3F:32:6C:8F:99:4A"
            ),
            chromeDev.map { it.certFingerprintSha256 }.toSet()
        )
        assertEquals(1, json.split("\"package_name\":\"com.chrome.dev\"").size - 1)
        chromeDev.forEach { entry ->
            assertTrue(
                json.contains(
                    "\"cert_fingerprint_sha256\":\"${entry.certFingerprintSha256}\""
                )
            )
        }
    }

    @Test
    fun repositoryPersistsCustomAndRemovesOnlyCustom() = runTest {
        val repository = newRepository(this)
        assertEquals(emptyList<PasskeyAllowlistEntry>(), repository.getCustomPasskeyAllowlist())

        assertEquals(
            PasskeyAllowlistAddResult.ADDED,
            repository.addCustomPasskeyAllowlistEntry(
                "Com.Example.Browser", validFingerprint.lowercase()
            )
        )
        assertEquals(
            listOf(PasskeyAllowlistEntry("Com.Example.Browser", validFingerprint)),
            repository.getCustomPasskeyAllowlist()
        )

        // Duplikat bawaan/kustom ditolak dan tidak mengubah isi.
        assertEquals(
            PasskeyAllowlistAddResult.DUPLICATE_BUILT_IN,
            repository.addCustomPasskeyAllowlistEntry("com.android.chrome", validFingerprint)
        )
        assertEquals(
            PasskeyAllowlistAddResult.DUPLICATE_CUSTOM,
            repository.addCustomPasskeyAllowlistEntry("Com.Example.Browser", validFingerprint)
        )
        assertEquals(1, repository.getCustomPasskeyAllowlist().size)

        // Menghapus paket bawaan tidak berpengaruh; kustom terhapus.
        repository.removeCustomPasskeyAllowlistEntry("com.android.chrome")
        assertEquals(1, repository.getCustomPasskeyAllowlist().size)
        repository.removeCustomPasskeyAllowlistEntry("Com.Example.Browser")
        assertEquals(emptyList<PasskeyAllowlistEntry>(), repository.getCustomPasskeyAllowlist())
        // Tombstone: gabung cadangan lama tidak menghidupkan entri terhapus.
        val (merged, removed) = repository.mergeCustomPasskeyAllowlistFromBackup(
            listOf(PasskeyAllowlistEntry("Com.Example.Browser", validFingerprint))
        )
        assertEquals(emptyList<PasskeyAllowlistEntry>(), merged)
        assertEquals(
            listOf(PasskeyAllowlistEntry("Com.Example.Browser", validFingerprint)),
            removed
        )
    }
}
