package runee.`fun`.keyboard.data

import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

internal data class PasskeyBackupData(
    val passkeys: List<PortablePasskey>,
    val customAllowlist: List<PasskeyAllowlistEntry> = emptyList(),
    val removedAllowlist: List<PasskeyAllowlistEntry> = emptyList()
)

/**
 * Payload satu berkas khusus backup passkey (`passkey.pgp`).
 * JSON ini hanya hidup di dalam enkripsi OpenPGP kata sandi cadangan;
 * kunci privat tidak pernah ditulis polos. Menyimpan rekaman passkey
 * sekaligus entri allowlist kustom milik pemilik agar ikut dipulihkan.
 */
internal object PasskeyBackup {
    const val FILE_NAME = "passkey.pgp"
    const val LEGACY_FILE_NAME = "keyboard-passkey.pgp"
    private const val FORMAT = "keyboard-passkey-backup"

    fun encode(
        passkeys: List<PortablePasskey>,
        customAllowlist: List<PasskeyAllowlistEntry> = emptyList(),
        removedAllowlist: List<PasskeyAllowlistEntry> = emptyList()
    ): String {
        val sortedRemoved = PasskeyAllowlist.sanitizeCustom(removedAllowlist)
            .sortedWith(compareBy({ it.packageName }, { it.certFingerprintSha256 }))
        val sortedAllowlist = PasskeyAllowlist.sanitizeCustom(customAllowlist)
            .filterNot { it in sortedRemoved }
            .sortedWith(compareBy({ it.packageName }, { it.certFingerprintSha256 }))
        return JSONObject()
            .put("format", FORMAT)
            .put(
                "passkeys",
                JSONArray(passkeys.sortedBy { it.credentialId }.map { it.toJson() })
            )
            .put(
                "allowlist",
                JSONArray(
                    sortedAllowlist.map {
                        JSONObject()
                            .put("packageName", it.packageName)
                            .put("certFingerprintSha256", it.certFingerprintSha256)
                    }
                )
            )
            .put(
                "allowlist_removed",
                JSONArray(
                    sortedRemoved.map {
                        JSONObject()
                            .put("packageName", it.packageName)
                            .put("certFingerprintSha256", it.certFingerprintSha256)
                    }
                )
            )
            .toString()
    }

    fun decodeWithAllowlist(json: String): PasskeyBackupData {
        val parser = JSONTokener(json)
        val root = parser.nextValue() as JSONObject
        require(parser.nextClean() == '\u0000')
        require(root.get("format") == FORMAT)
        val array = root.getJSONArray("passkeys")
        val seen = HashSet<String>()
        val passkeys = (0 until array.length()).map { index ->
            PortablePasskey.fromJson(array.getJSONObject(index)).also {
                require(seen.add(it.credentialId))
            }
        }.sortedBy { it.credentialId }
        fun parseEntries(key: String): List<PasskeyAllowlistEntry> {
            val arr = root.optJSONArray(key) ?: JSONArray()
            return PasskeyAllowlist.sanitizeCustom(
                (0 until arr.length()).mapNotNull { index ->
                    val obj = arr.optJSONObject(index) ?: return@mapNotNull null
                    PasskeyAllowlistEntry(
                        packageName = obj.optString("packageName", ""),
                        certFingerprintSha256 = obj.optString("certFingerprintSha256", "")
                    )
                }
            ).sortedWith(compareBy({ it.packageName }, { it.certFingerprintSha256 }))
        }
        val removed = parseEntries("allowlist_removed")
        val allowlist = parseEntries("allowlist").filterNot { it in removed }
        return PasskeyBackupData(passkeys = passkeys, customAllowlist = allowlist, removedAllowlist = removed)
    }

    fun decode(json: String): List<PortablePasskey> = decodeWithAllowlist(json).passkeys
}
