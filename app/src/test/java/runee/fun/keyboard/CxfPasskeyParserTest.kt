package runee.`fun`.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import runee.`fun`.keyboard.data.CxfPasskeyParser

@RunWith(RobolectricTestRunner::class)
class CxfPasskeyParserTest {

    @Test
    fun `hanya passkey yang diambil dari payload CXF`() {
        val payload = """
            {"version":1,"exporter":"contoh","timestamp":1,"accounts":[
              {"id":"a","userName":"pengguna","email":"pengguna@contoh.id",
               "collections":[{"id":"c","title":"utama","items":[
                 {"id":"i1","title":"X","credentials":[
                   {"type":"passkey","credentialId":"abc123","rpId":"x.com",
                    "username":"pengguna@contoh.id","userDisplayName":"Pengguna",
                    "userHandle":"dXNlcg","key":"a2V5"},
                   {"type":"basic-auth","username":"x","password":"y"}
                 ]}
               ]}],
               "items":[
                 {"id":"i2","title":"Google","credentials":[
                   {"type":"passkey","credentialId":"def456","rpId":"google.com",
                    "userName":"pengguna@contoh.id","userDisplayName":"Pengguna",
                    "userHandle":"dXNlcg","key":"a2V5Mg"}
                 ]}
               ]}
            ]}
        """.trimIndent()
        val result = CxfPasskeyParser.parse(payload)
        assertEquals(2, result.passkeys.size)
        assertEquals(0, result.skipped)
        assertEquals("x.com", result.passkeys[0].rpId)
        assertEquals("pengguna@contoh.id", result.passkeys[0].userName)
        assertEquals("google.com", result.passkeys[1].rpId)
    }

    @Test
    fun `versi CXF tidak didukung ditolak`() {
        assertThrows(IllegalArgumentException::class.java) {
            CxfPasskeyParser.parse(
                """{"version":{"major":2,"minor":0},"accounts":[]}"""
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            CxfPasskeyParser.parse(
                """{"version":{"major":1,"minor":1},"accounts":[]}"""
            )
        }
    }

    @Test
    fun `item di akar dan JSON rusak ditolak`() {
        assertThrows(IllegalArgumentException::class.java) {
            CxfPasskeyParser.parse("""{"version":1,"items":[]}""")
        }
        assertThrows(IllegalArgumentException::class.java) {
            CxfPasskeyParser.parse("bukan json")
        }
    }

    @Test
    fun `passkey rusak dan duplikat dihitung dilewati`() {
        val payload = """
            {"version":{"major":1,"minor":0},"accounts":[
              {"id":"a","email":"pengguna@contoh.id","items":[
                {"id":"i1","credentials":[
                  {"type":"passkey","credentialId":"abc","rpId":"x.com","key":"a2V5"},
                  {"type":"passkey","credentialId":"abc","rpId":"x.com","key":"a2V5"},
                  {"type":"passkey","credentialId":"","rpId":"x.com","key":"a2V5"}
                ]}
              ]}
            ]}
        """.trimIndent()
        val result = CxfPasskeyParser.parse(payload)
        assertEquals(1, result.passkeys.size)
        assertEquals(2, result.skipped)
    }
}
