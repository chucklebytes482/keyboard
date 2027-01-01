package runee.`fun`.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import runee.`fun`.keyboard.data.PasskeyNaming
import runee.`fun`.keyboard.model.PersonalDictionaryEntry

class PasskeyNamingTest {

    @Test
    fun `nama berkas dari 5 karakter pertama email dan domain`() {
        assertEquals(
            "pengg-x.com.passkey.pgp",
            PasskeyNaming.entryFileName("pengguna@contoh.id", "x.com")
        )
        assertEquals("keyboard_backup_pgp", PasskeyNaming.BACKUP_FOLDER_NAME)
    }

    @Test
    fun `nama rekaman backup lengkap email dan domain`() {
        assertEquals(
            "pengguna@contoh.id-x.com",
            PasskeyNaming.recordName("Pengguna@contoh.id", "x.com")
        )
        assertEquals(
            "pengguna@contoh.id-google.com",
            PasskeyNaming.recordName("pengguna@contoh.id", "myaccount.google.com")
        )
    }

    @Test
    fun `subdomain disamakan ke domain utama`() {
        assertEquals(
            "pengg-google.com.passkey.pgp",
            PasskeyNaming.entryFileName("pengguna@contoh.id", "myaccount.google.com")
        )
    }

    @Test
    fun `pencocokan entri email dan domain sama`() {
        val entries = listOf(
            PersonalDictionaryEntry(
                id = "1", word = "pengguna@contoh.id\ngoogle.com", folder = "mfa"
            ),
            PersonalDictionaryEntry(
                id = "2", word = "lain@contoh.id\nx.com", folder = "mfa"
            ),
            PersonalDictionaryEntry(
                id = "3", word = "pengguna@contoh.id\nx.com", folder = "pwd"
            )
        )
        assertEquals(
            "1",
            PasskeyNaming.findMatchingEntry(
                entries, "Pengguna@contoh.id", "myaccount.google.com"
            )?.id
        )
        assertNull(
            PasskeyNaming.findMatchingEntry(entries, "pengguna@contoh.id", "x.com")
        )
    }


    @Test
    fun `ringkasan id passkey 8 karakter awalan tanpa titik-titik`() {
        assertEquals("", PasskeyNaming.shortId("   "))
        assertEquals("pk-12345", PasskeyNaming.shortId("pk-123456789"))
        assertEquals("Y3JlZGVu", PasskeyNaming.shortId("Y3JlZGVudGlhbC1pZC10ZXN0"))
    }
}
