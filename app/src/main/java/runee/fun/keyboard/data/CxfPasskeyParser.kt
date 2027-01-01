package runee.`fun`.keyboard.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * Parser payload FIDO Credential Exchange Format (CXF) hasil migrasi antar
 * penyedia kredensial, mengikuti validasi Bitwarden Android: versi CXF
 * mayor 0/1 minor 0, struktur accounts wajib, JSON tidak valid ditolak.
 * Hanya kredensial type "passkey" yang diambil; kunci privat diteruskan apa
 * adanya untuk segera dienkripsi penyimpan. Item/kredensial rusak dihitung
 * sebagai dilewati, tidak diam-diam hilang.
 */
object CxfPasskeyParser {

    data class ImportedPasskey(
        val credentialId: String,
        val rpId: String,
        val userName: String,
        val userDisplayName: String,
        val userHandle: String,
        /** Kunci privat base64url (PKCS#8 atau skalar EC) dari field `key`. */
        val privateKey: String
    )

    data class ParseResult(
        val passkeys: List<ImportedPasskey>,
        /** Item/kredensial passkey rusak atau duplikat yang dilewati. */
        val skipped: Int
    )

    fun parse(payloadJson: String): ParseResult {
        val root = runCatching { JSONObject(payloadJson) }
            .getOrElse { throw IllegalArgumentException("Payload CXF bukan JSON valid.", it) }
        validateVersion(root)
        require(!root.has("items")) {
            "Payload CXF tidak valid: item di akar tanpa struktur akun."
        }
        val accounts = root.optJSONArray("accounts")
            ?: throw IllegalArgumentException("Payload CXF tidak valid: accounts hilang.")
        val result = mutableListOf<ImportedPasskey>()
        var skipped = 0
        for (a in 0 until accounts.length()) {
            val account = accounts.optJSONObject(a)
            if (account == null) { skipped++; continue }
            val accountEmail = account.optString("email")
            val collections = account.optJSONArray("collections")
            if (collections != null) {
                for (c in 0 until collections.length()) {
                    val collection = collections.optJSONObject(c)
                    if (collection == null) { skipped++; continue }
                    skipped += collectFromItems(
                        collection.optJSONArray("items"), accountEmail, result
                    )
                }
            }
            skipped += collectFromItems(account.optJSONArray("items"), accountEmail, result)
        }
        val distinct = result.distinctBy { it.credentialId }
        skipped += result.size - distinct.size
        return ParseResult(distinct, skipped)
    }

    private fun validateVersion(root: JSONObject) {
        val version = root.opt("version")
            ?: throw IllegalArgumentException("Payload CXF tidak valid: version hilang.")
        val (major, minor) = when (version) {
            is JSONObject -> version.optInt("major", -1) to version.optInt("minor", -1)
            is Number -> version.toInt() to 0
            else -> throw IllegalArgumentException("Payload CXF tidak valid: version rusak.")
        }
        require(major == 0 || major == 1) {
            "Versi CXF mayor $major tidak didukung."
        }
        require(minor == 0) {
            "Versi CXF minor $minor tidak didukung."
        }
    }

    /** Mengembalikan jumlah item/kredensial passkey yang dilewati karena rusak. */
    private fun collectFromItems(
        items: JSONArray?,
        accountEmail: String,
        out: MutableList<ImportedPasskey>
    ): Int {
        if (items == null) return 0
        var skipped = 0
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i)
            if (item == null) { skipped++; continue }
            val credentials = item.optJSONArray("credentials")
            if (credentials == null) { skipped++; continue }
            for (j in 0 until credentials.length()) {
                val credential = credentials.optJSONObject(j)
                if (credential == null) { skipped++; continue }
                if (credential.optString("type") != "passkey") continue
                val credentialId = credential.optString("credentialId")
                val rpId = credential.optString("rpId")
                val key = credential.optString("key")
                if (credentialId.isBlank() || rpId.isBlank() || key.isBlank()) {
                    skipped++
                    continue
                }
                val userName = credential.optString("username")
                    .ifBlank { credential.optString("userName") }
                    .ifBlank { accountEmail }
                out += ImportedPasskey(
                    credentialId = credentialId,
                    rpId = rpId,
                    userName = userName,
                    userDisplayName = credential.optString("userDisplayName", userName),
                    userHandle = credential.optString("userHandle"),
                    privateKey = key
                )
            }
        }
        return skipped
    }
}
