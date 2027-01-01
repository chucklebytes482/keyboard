package runee.`fun`.keyboard.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.ECPrivateKeySpec
import java.security.spec.PKCS8EncodedKeySpec

/**
 * Inti WebAuthn ES256 (secp256r1) untuk penyedia passkey Keyboard:
 * pembuatan kredensial (attestation format "none") dan assertion.
 * Kunci privat hanya keluar sebagai PKCS#8 base64url untuk dienkripsi pemanggil.
 */
object WebAuthn {
    private val random = SecureRandom()

    // Base64url murni: java.util.Base64 baru ada di API 26, minSdk aplikasi 24.
    private const val B64_ALPHABET =
        "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    fun b64Url(bytes: ByteArray): String {
        val out = StringBuilder((bytes.size + 2) / 3 * 4)
        var i = 0
        while (i < bytes.size) {
            val b0 = bytes[i].toInt() and 0xFF
            val b1 = if (i + 1 < bytes.size) bytes[i + 1].toInt() and 0xFF else 0
            val b2 = if (i + 2 < bytes.size) bytes[i + 2].toInt() and 0xFF else 0
            out.append(B64_ALPHABET[b0 shr 2])
            out.append(B64_ALPHABET[((b0 and 0x03) shl 4) or (b1 shr 4)])
            if (i + 1 < bytes.size) {
                out.append(B64_ALPHABET[((b1 and 0x0F) shl 2) or (b2 shr 6)])
            }
            if (i + 2 < bytes.size) {
                out.append(B64_ALPHABET[b2 and 0x3F])
            }
            i += 3
        }
        return out.toString()
    }

    fun b64UrlDecode(text: String): ByteArray {
        val clean = text.trim().trimEnd('=').replace('+', '-').replace('/', '_')
        require(clean.length % 4 != 1) { "base64url tidak valid" }
        val out = ByteArrayOutputStream(clean.length * 3 / 4 + 3)
        var buffer = 0
        var bits = 0
        for (c in clean) {
            val value = B64_ALPHABET.indexOf(c)
            require(value >= 0) { "base64url tidak valid" }
            buffer = (buffer shl 6) or value
            bits += 6
            if (bits >= 8) {
                bits -= 8
                out.write((buffer shr bits) and 0xFF)
            }
        }
        return out.toByteArray()
    }

    data class CreationOptions(
        val challenge: String,
        val rpId: String,
        val rpName: String,
        val userId: ByteArray,
        val userName: String,
        val userDisplayName: String,
        val excludeCredentialIds: List<ByteArray>,
        val supportsEs256: Boolean
    )

    data class GetOptions(
        val challenge: String,
        val rpId: String,
        val allowCredentialIds: List<ByteArray>
    )

    fun parseCreationOptions(requestJson: String): CreationOptions {
        val root = JSONObject(requestJson)
        val rp = root.getJSONObject("rp")
        val user = root.getJSONObject("user")
        val params = root.optJSONArray("pubKeyCredParams") ?: JSONArray()
        var es256 = params.length() == 0
        for (i in 0 until params.length()) {
            if (params.getJSONObject(i).optInt("alg", 0) == -7) es256 = true
        }
        val exclude = mutableListOf<ByteArray>()
        val excludeArray = root.optJSONArray("excludeCredentials") ?: JSONArray()
        for (i in 0 until excludeArray.length()) {
            runCatching { exclude += b64UrlDecode(excludeArray.getJSONObject(i).getString("id")) }
        }
        return CreationOptions(
            challenge = root.getString("challenge"),
            rpId = rp.getString("id"),
            rpName = rp.optString("name", rp.getString("id")),
            userId = b64UrlDecode(user.getString("id")),
            userName = user.optString("name"),
            userDisplayName = user.optString("displayName", user.optString("name")),
            excludeCredentialIds = exclude,
            supportsEs256 = es256
        )
    }

    private fun normalizeRpId(raw: String): String {
        val clean = raw.trim().lowercase()
        if (clean.isEmpty()) return ""
        return clean
            .substringAfter("://", clean)
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
            .substringBefore(':')
            .trim('.')
    }

    fun parseGetOptions(requestJson: String): GetOptions {
        val rawRoot = JSONObject(requestJson)
        val root = rawRoot.optJSONObject("publicKey") ?: rawRoot
        val allow = mutableListOf<ByteArray>()
        val allowArray = root.optJSONArray("allowCredentials") ?: JSONArray()
        for (i in 0 until allowArray.length()) {
            runCatching { allow += b64UrlDecode(allowArray.getJSONObject(i).getString("id")) }
        }
        return GetOptions(
            // Fase begin-get Android 14+ (Credential Manager) dapat mengosongkan atau
            // menghilangkan challenge demi privasi; tidak boleh melempar JSONException.
            challenge = root.optString("challenge", "").trim(),
            // rpId OPSIONAL pada PublicKeyCredentialRequestOptions: bila
            // situs tidak menyebutnya, rpId efektif adalah host origin.
            rpId = normalizeRpId(root.optString("rpId", "")),
            allowCredentialIds = allow
        )
    }

    /**
     * Apakah rekaman passkey cocok untuk permintaan GET.
     * - rpId permintaan terisi: harus sama persis (hash rpId di authData).
     * - rpId kosong: cocok bila host origin adalah rpId rekaman atau
     *   subdomainnya (mis. accounts.google.com untuk google.com), atau
     *   bila allowCredentials menyebut credential ini secara eksplisit.
     * - allowCredentials terisi: credential harus termasuk di dalamnya.
     */
    fun matchesGetRequest(
        recordRpId: String,
        recordCredentialId: String,
        options: GetOptions,
        originHost: String?
    ): Boolean {
        val allowed = options.allowCredentialIds.map { b64Url(it) }.toSet()
        val normRecordId = runCatching { b64Url(b64UrlDecode(recordCredentialId)) }
            .getOrDefault(recordCredentialId.trim())
        if (allowed.isNotEmpty() && normRecordId !in allowed) return false
        val recordRp = normalizeRpId(recordRpId)
        if (recordRp.isEmpty()) return false
        if (options.rpId.isNotEmpty()) return recordRp == options.rpId
        if (allowed.isNotEmpty()) return true
        val host = normalizeRpId(originHost.orEmpty())
        return host.isNotEmpty() && (host == recordRp || host.endsWith(".$recordRp"))
    }

    fun newCredentialId(): ByteArray = ByteArray(32).also { random.nextBytes(it) }

    fun newKeyPair(): KeyPair =
        KeyPairGenerator.getInstance("EC").apply {
            initialize(ECGenParameterSpec("secp256r1"), random)
        }.genKeyPair()

    /** PKCS#8 base64url dari kunci privat; pemanggil wajib mengenkripsinya sebelum disimpan. */
    fun privateKeyPkcs8(keyPair: KeyPair): String = b64Url(keyPair.private.encoded)

    /**
     * Pulihkan kunci privat dari PKCS#8 base64url, atau skalar EC mentah 32 byte
     * (format `key` pada Credential Exchange Format bisa berupa salah satunya).
     */
    fun privateKeyFromStored(storedB64Url: String): PrivateKey {
        val bytes = b64UrlDecode(storedB64Url)
        runCatching {
            return KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(bytes))
        }
        require(bytes.size == 32) { "Kunci privat passkey tidak valid." }
        val params = ecParameterSpec()
        return KeyFactory.getInstance("EC").generatePrivate(
            ECPrivateKeySpec(BigInteger(1, bytes), params)
        )
    }

    /** Normalisasi kunci hasil migrasi menjadi PKCS#8 base64url. */
    fun normalizePrivateKey(storedB64Url: String): String =
        b64Url(privateKeyFromStored(storedB64Url).encoded)

    private fun ecParameterSpec(): ECParameterSpec {
        val generator = java.security.AlgorithmParameters.getInstance("EC")
        generator.init(ECGenParameterSpec("secp256r1"))
        return generator.getParameterSpec(ECParameterSpec::class.java)
    }

    fun clientDataJson(type: String, challenge: String, origin: String): ByteArray =
        JSONObject()
            .put("type", type)
            .put("challenge", challenge)
            .put("origin", origin)
            .put("crossOrigin", false)
            .toString()
            .toByteArray(Charsets.UTF_8)

    private fun sha256(bytes: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(bytes)

    private fun fixed32(value: BigInteger): ByteArray {
        val raw = value.toByteArray()
        return when {
            raw.size == 32 -> raw
            raw.size > 32 -> raw.copyOfRange(raw.size - 32, raw.size)
            else -> ByteArray(32 - raw.size) + raw
        }
    }

    // CBOR minimal untuk COSE_Key dan attestationObject format "none".
    private fun cborHead(out: ByteArrayOutputStream, major: Int, value: Long) {
        when {
            value < 24 -> out.write((major shl 5) or value.toInt())
            value < 256 -> { out.write((major shl 5) or 24); out.write(value.toInt()) }
            value < 65536 -> {
                out.write((major shl 5) or 25)
                out.write((value shr 8).toInt()); out.write(value.toInt())
            }
            else -> {
                out.write((major shl 5) or 26)
                for (shift in 24 downTo 0 step 8) out.write((value shr shift).toInt())
            }
        }
    }

    private fun cborInt(out: ByteArrayOutputStream, value: Long) {
        if (value >= 0) cborHead(out, 0, value) else cborHead(out, 1, -1 - value)
    }

    private fun cborBytes(out: ByteArrayOutputStream, bytes: ByteArray) {
        cborHead(out, 2, bytes.size.toLong()); out.write(bytes)
    }

    private fun cborText(out: ByteArrayOutputStream, text: String) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        cborHead(out, 3, bytes.size.toLong()); out.write(bytes)
    }

    private fun cosePublicKey(publicKey: ECPublicKey): ByteArray {
        val out = ByteArrayOutputStream()
        cborHead(out, 5, 5)
        cborInt(out, 1); cborInt(out, 2)      // kty: EC2
        cborInt(out, 3); cborInt(out, -7)     // alg: ES256
        cborInt(out, -1); cborInt(out, 1)     // crv: P-256
        cborInt(out, -2); cborBytes(out, fixed32(publicKey.w.affineX))
        cborInt(out, -3); cborBytes(out, fixed32(publicKey.w.affineY))
        return out.toByteArray()
    }

    private fun authenticatorData(
        rpId: String,
        flags: Int,
        signCount: Long,
        credentialId: ByteArray? = null,
        publicKey: ECPublicKey? = null
    ): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(sha256(rpId.toByteArray(Charsets.UTF_8)))
        out.write(flags)
        for (shift in 24 downTo 0 step 8) out.write((signCount shr shift).toInt())
        if (credentialId != null && publicKey != null) {
            out.write(ByteArray(16)) // AAGUID nol untuk attestation "none"
            out.write((credentialId.size shr 8) and 0xFF)
            out.write(credentialId.size and 0xFF)
            out.write(credentialId)
            out.write(cosePublicKey(publicKey))
        }
        return out.toByteArray()
    }

    // UP | UV | BE | BS | AT
    private const val FLAGS_CREATE = 0x01 or 0x04 or 0x08 or 0x10 or 0x40
    // UP | UV | BE | BS
    private const val FLAGS_GET = 0x01 or 0x04 or 0x08 or 0x10

    private val PLACEHOLDER_CLIENT_DATA = "<placeholder>".toByteArray(Charsets.UTF_8)

    fun attestationResponseJson(
        options: CreationOptions,
        credentialId: ByteArray,
        keyPair: KeyPair,
        origin: String,
        clientDataHash: ByteArray?
    ): String {
        val publicKey = keyPair.public as ECPublicKey
        val authData = authenticatorData(options.rpId, FLAGS_CREATE, 0L, credentialId, publicKey)
        val attestation = ByteArrayOutputStream().apply {
            cborHead(this, 5, 3)
            cborText(this, "fmt"); cborText(this, "none")
            cborText(this, "attStmt"); cborHead(this, 5, 0)
            cborText(this, "authData"); cborBytes(this, authData)
        }.toByteArray()
        // Pemanggil istimewa (browser) memiliki clientDataJSON asli dan hanya
        // memberi hash-nya; pola KeePassDX: kembalikan placeholder, jangan
        // membangun clientDataJSON sendiri lalu menuntut hash-nya sama.
        val clientData = if (clientDataHash != null) {
            PLACEHOLDER_CLIENT_DATA
        } else {
            clientDataJson("webauthn.create", options.challenge, origin)
        }
        return JSONObject()
            .put("id", b64Url(credentialId))
            .put("rawId", b64Url(credentialId))
            .put("type", "public-key")
            .put("authenticatorAttachment", "platform")
            .put("clientExtensionResults", JSONObject())
            .put(
                "response", JSONObject()
                    .put("clientDataJSON", b64Url(clientData))
                    .put("attestationObject", b64Url(attestation))
                    .put("authenticatorData", b64Url(authData))
                    .put("transports", JSONArray().put("internal"))
                    .put("publicKeyAlgorithm", -7)
                    .put("publicKey", b64Url(publicKey.encoded))
            )
            .toString()
    }

    fun assertionResponseJson(
        options: GetOptions,
        credentialId: ByteArray,
        privateKey: PrivateKey,
        userHandle: ByteArray,
        origin: String,
        clientDataHash: ByteArray?,
        signCount: Long
    ): String {
        val authData = authenticatorData(options.rpId, FLAGS_GET, signCount)
        // Browser istimewa: tanda tangani clientDataHash dari sistem apa
        // adanya dan kembalikan placeholder sebagai clientDataJSON.
        val clientData = if (clientDataHash != null) {
            PLACEHOLDER_CLIENT_DATA
        } else {
            clientDataJson("webauthn.get", options.challenge, origin)
        }
        val hash = clientDataHash ?: sha256(clientData)
        val signature = Signature.getInstance("SHA256withECDSA").apply {
            initSign(privateKey)
            update(authData)
            update(hash)
        }.sign()
        return JSONObject()
            .put("id", b64Url(credentialId))
            .put("rawId", b64Url(credentialId))
            .put("type", "public-key")
            .put("authenticatorAttachment", "platform")
            .put("clientExtensionResults", JSONObject())
            .put(
                "response", JSONObject()
                    .put("clientDataJSON", b64Url(clientData))
                    .put("authenticatorData", b64Url(authData))
                    .put("signature", b64Url(signature))
                    .put("userHandle", b64Url(userHandle))
            )
            .toString()
    }

}
