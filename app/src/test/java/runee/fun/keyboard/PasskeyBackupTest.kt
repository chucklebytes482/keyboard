package runee.`fun`.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import runee.`fun`.keyboard.data.PasskeyAllowlistEntry
import runee.`fun`.keyboard.data.PasskeyBackup
import runee.`fun`.keyboard.data.PortablePasskey

@RunWith(RobolectricTestRunner::class)
class PasskeyBackupTest {

    private fun passkey(id: String, domain: String) = PortablePasskey(
        credentialId = id,
        rpId = domain,
        userName = "pengguna@contoh.id",
        userDisplayName = "Pengguna Contoh",
        userHandle = "handle-$id",
        privateKeyPkcs8B64Url = "private-$id",
        signCount = 3L,
        fileName = "pengg-$domain.passkey.pgp"
    )

    @Test
    fun `semua passkey digabung dalam satu berkas khusus`() {
        assertEquals("passkey.pgp", PasskeyBackup.FILE_NAME)
        val passkeys = listOf(passkey("b", "bitunix.com"), passkey("a", "x.com"))
        val customAllowlist = listOf(
            PasskeyAllowlistEntry(
                packageName = "com.brave.browser",
                certFingerprintSha256 = "50:04:77:90:88:E7:F9:88:D5:BC:5C:C5:F8:79:8F:EB:F4:F8:CD:08:4A:1B:2A:46:EF:D4:C8:EE:4A:EA:F2:11"
            )
        )
        val decoded = PasskeyBackup.decodeWithAllowlist(PasskeyBackup.encode(passkeys, customAllowlist))
        assertEquals(passkeys.sortedBy { it.credentialId }, decoded.passkeys)
        assertEquals(customAllowlist, decoded.customAllowlist)
        // Tombstone penghapusan ikut round-trip dan menang atas entri aktif.
        val decodedRemoved = PasskeyBackup.decodeWithAllowlist(
            PasskeyBackup.encode(passkeys, customAllowlist, customAllowlist)
        )
        assertEquals(emptyList<PasskeyAllowlistEntry>(), decodedRemoved.customAllowlist)
        assertEquals(customAllowlist, decodedRemoved.removedAllowlist)
        assertEquals(emptyList<PortablePasskey>(), PasskeyBackup.decode(PasskeyBackup.encode(emptyList())))
    }

    @Test
    fun `nama rekaman lengkap email domain di payload dan round trip`() {
        val record = passkey("a", "x.com")
        assertEquals("pengguna@contoh.id-x.com", record.name)
        val json = PasskeyBackup.encode(listOf(record))
        assertEquals(true, json.contains("\"name\":\"pengguna@contoh.id-x.com\""))
        assertEquals(listOf(record), PasskeyBackup.decode(json))
        // Nama yang tidak cocok email+domain ditolak.
        assertThrows(Exception::class.java) {
            PasskeyBackup.decode(json.replace("pengguna@contoh.id-x.com", "lain-x.com"))
        }
    }

    @Test
    fun `format asing dan credential duplikat ditolak`() {
        assertThrows(Exception::class.java) {
            PasskeyBackup.decode("""{"format":"lain","passkeys":[]}""")
        }
        val duplicate = passkey("a", "x.com")
        assertThrows(Exception::class.java) {
            PasskeyBackup.decode(PasskeyBackup.encode(listOf(duplicate, duplicate)))
        }
    }

    @Test
    fun `updatedAtMillis ikut round trip dan json lama tetap terbaca`() {
        val updated = passkey("a", "x.com").copy(updatedAtMillis = 123456L)
        val encoded = PasskeyBackup.encode(listOf(updated))
        assertEquals(listOf(updated), PasskeyBackup.decode(encoded))
        val legacy = encoded.replace(",\"updatedAtMillis\":123456", "")
        assertEquals(0L, PasskeyBackup.decode(legacy).single().updatedAtMillis)
    }
}
