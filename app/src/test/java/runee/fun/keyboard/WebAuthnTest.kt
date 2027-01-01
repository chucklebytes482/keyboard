package runee.`fun`.keyboard

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import runee.`fun`.keyboard.data.WebAuthn
import java.security.MessageDigest
import java.security.Signature

@RunWith(RobolectricTestRunner::class)
class WebAuthnTest {

    private fun clientDataOf(responseJson: String): String =
        String(
            WebAuthn.b64UrlDecode(
                JSONObject(responseJson).getJSONObject("response").getString("clientDataJSON")
            ),
            Charsets.UTF_8
        )

    @Test
    fun `hash istimewa memakai placeholder dan ditandatangani apa adanya`() {
        val keyPair = WebAuthn.newKeyPair()
        val credentialId = WebAuthn.newCredentialId()
        val foreignHash = MessageDigest.getInstance("SHA-256")
            .digest("clientDataJSON milik browser".toByteArray(Charsets.UTF_8))

        val create = WebAuthn.attestationResponseJson(
            options = WebAuthn.CreationOptions(
                challenge = "Y2hhbGxlbmdl",
                rpId = "x.com",
                rpName = "X",
                userId = "user".toByteArray(),
                userName = "pengguna@contoh.id",
                userDisplayName = "Pengguna",
                excludeCredentialIds = emptyList(),
                supportsEs256 = true
            ),
            credentialId = credentialId,
            keyPair = keyPair,
            origin = "https://x.com",
            clientDataHash = foreignHash
        )
        assertEquals("<placeholder>", clientDataOf(create))

        val get = WebAuthn.assertionResponseJson(
            options = WebAuthn.GetOptions("Y2hhbGxlbmdl", "x.com", listOf(credentialId)),
            credentialId = credentialId,
            privateKey = keyPair.private,
            userHandle = "user".toByteArray(),
            origin = "https://x.com",
            clientDataHash = foreignHash,
            signCount = 1L
        )
        assertEquals("<placeholder>", clientDataOf(get))
        val response = JSONObject(get).getJSONObject("response")
        val verified = Signature.getInstance("SHA256withECDSA").apply {
            initVerify(keyPair.public)
            update(WebAuthn.b64UrlDecode(response.getString("authenticatorData")))
            update(foreignHash)
        }.verify(WebAuthn.b64UrlDecode(response.getString("signature")))
        assertTrue(verified)
    }

    @Test
    fun `tanpa hash istimewa clientDataJSON dibangun sendiri`() {
        val keyPair = WebAuthn.newKeyPair()
        val get = WebAuthn.assertionResponseJson(
            options = WebAuthn.GetOptions("Y2hhbGxlbmdl", "x.com", emptyList()),
            credentialId = WebAuthn.newCredentialId(),
            privateKey = keyPair.private,
            userHandle = "user".toByteArray(),
            origin = "android:apk-key-hash:contoh",
            clientDataHash = null,
            signCount = 1L
        )
        val clientData = JSONObject(clientDataOf(get))
        assertEquals("webauthn.get", clientData.getString("type"))
        assertEquals("android:apk-key-hash:contoh", clientData.getString("origin"))
    }

    @Test
    fun `opsi get tanpa rpId tidak throw dan cocok lewat host origin`() {
        // Regresi: rpId opsional di PublicKeyCredentialRequestOptions.
        // Mewajibkannya membuat fase query throw sehingga provider tidak
        // pernah muncul saat login (mis. Google lewat Cromite).
        val credentialId = WebAuthn.newCredentialId()
        val parsed = WebAuthn.parseGetOptions(
            """{"challenge":"Y2hhbGxlbmdl","allowCredentials":[]}"""
        )
        assertEquals("", parsed.rpId)
        assertTrue(
            WebAuthn.matchesGetRequest(
                recordRpId = "google.com",
                recordCredentialId = WebAuthn.b64Url(credentialId),
                options = parsed,
                originHost = "accounts.google.com"
            )
        )
        assertFalse(
            WebAuthn.matchesGetRequest(
                recordRpId = "google.com",
                recordCredentialId = WebAuthn.b64Url(credentialId),
                options = parsed,
                originHost = "evil.example"
            )
        )
        assertFalse(
            WebAuthn.matchesGetRequest(
                recordRpId = "google.com",
                recordCredentialId = WebAuthn.b64Url(credentialId),
                options = parsed,
                originHost = null
            )
        )
    }

    @Test
    fun `opsi get dengan rpId dan allowCredentials dicocokkan persis`() {
        val credentialId = WebAuthn.newCredentialId()
        val otherId = WebAuthn.newCredentialId()
        val parsed = WebAuthn.parseGetOptions(
            """{"challenge":"Y2hhbGxlbmdl","rpId":"Google.com",""" +
                """"allowCredentials":[{"type":"public-key","id":"${WebAuthn.b64Url(credentialId)}"}]}"""
        )
        assertEquals("google.com", parsed.rpId)
        assertTrue(
            WebAuthn.matchesGetRequest(
                "google.com", WebAuthn.b64Url(credentialId), parsed, "accounts.google.com"
            )
        )
        assertFalse(
            WebAuthn.matchesGetRequest(
                "google.com", WebAuthn.b64Url(otherId), parsed, "accounts.google.com"
            )
        )
        assertFalse(
            WebAuthn.matchesGetRequest(
                "example.com", WebAuthn.b64Url(credentialId), parsed, "accounts.google.com"
            )
        )
    }

    @Test
    fun `opsi begin-get tanpa challenge dan credentialId berpadding tetap cocok untuk login`() {
        val credentialId = WebAuthn.newCredentialId()
        val parsed = WebAuthn.parseGetOptions(
            """{"rpId":"google.com","allowCredentials":[]}"""
        )
        assertEquals("", parsed.challenge)
        assertEquals("google.com", parsed.rpId)
        assertTrue(
            WebAuthn.matchesGetRequest(
                recordRpId = "https://Google.com/",
                recordCredentialId = "${WebAuthn.b64Url(credentialId)}==",
                options = parsed,
                originHost = null
            )
        )

        val withAllow = WebAuthn.parseGetOptions(
            """{"publicKey":{"rpId":"google.com","allowCredentials":[{"type":"public-key","id":"${WebAuthn.b64Url(credentialId)}"}]}}"""
        )
        assertTrue(
            WebAuthn.matchesGetRequest(
                recordRpId = "google.com",
                recordCredentialId = "${WebAuthn.b64Url(credentialId)}==",
                options = withAllow,
                originHost = null
            )
        )
    }
}
