package runee.`fun`.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import runee.`fun`.keyboard.data.SnipUrl

/** Data sintetis saja. Alamat hanya yang diawali "https://": "https://console.cloud.google.com". */
class SnipUrlTest {
    @Test
    fun httpsAddressIsKeptAsIs() =
        assertEquals("https://console.cloud.google.com", SnipUrl.toUrl("https://console.cloud.google.com"))

    @Test
    fun httpsAddressWithPathKeepsPath() =
        assertEquals("https://contoh.com/a/b?c=1", SnipUrl.toUrl("https://contoh.com/a/b?c=1"))

    @Test
    fun httpsWithPortIsKept() =
        assertEquals("https://contoh.com:8443/x", SnipUrl.toUrl("https://contoh.com:8443/x"))

    @Test
    fun httpsSchemeIgnoresCase() =
        assertEquals("HTTPS://contoh.com", SnipUrl.toUrl("HTTPS://contoh.com"))

    @Test
    fun surroundingSpacesAreTrimmed() =
        assertEquals("https://contoh.com", SnipUrl.toUrl("  https://contoh.com  "))

    @Test
    fun addressWithoutHttpsIsNotAnAddress() {
        assertNull(SnipUrl.toUrl("console.cloud.google.com"))
        assertNull(SnipUrl.toUrl("contoh.com/a/b"))
        assertNull(SnipUrl.toUrl("www.contoh.com"))
        assertNull(SnipUrl.toUrl("http://contoh.com"))
    }

    @Test
    fun ordinarySnipTextIsNotAnAddress() {
        assertNull(SnipUrl.toUrl(""))
        assertNull(SnipUrl.toUrl("   "))
        assertNull(SnipUrl.toUrl("bukan alamat"))
        assertNull(SnipUrl.toUrl("Terima kasih."))
        assertNull(SnipUrl.toUrl("halo"))
        assertNull(SnipUrl.toUrl("1.5"))
        assertNull(SnipUrl.toUrl("https://contoh.com dan lainnya"))
        assertNull(SnipUrl.toUrl("https://"))
        assertNull(SnipUrl.toUrl("https://www."))
    }

    @Test
    fun onlyWebSchemesAreOpened() {
        assertNull(SnipUrl.toUrl("intent://contoh.com#Intent;end"))
        assertNull(SnipUrl.toUrl("file:///sdcard/a.txt"))
    }

    @Test
    fun withoutSchemeDropsOnlyTheHttpsPrefix() {
        assertEquals("contoh.com/a", SnipUrl.withoutScheme("https://contoh.com/a"))
        assertEquals("CONTOH.com", SnipUrl.withoutScheme("HTTPS://CONTOH.com"))
    }

    @Test
    fun iconOnlyForHttpsEntriesInSnipSubfolders() {
        assertEquals("https://contoh.com", SnipUrl.urlFor("snip/Akun", "https://contoh.com"))
        assertNull(SnipUrl.urlFor("snip/Akun", "contoh.com"))
        assertNull(SnipUrl.urlFor("snip", "https://contoh.com"))
        assertNull(SnipUrl.urlFor("pwd/Bank", "https://contoh.com"))
        assertNull(SnipUrl.urlFor("tmp", "https://contoh.com"))
    }
}
