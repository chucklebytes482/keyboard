package runee.`fun`.keyboard.data

import androidx.compose.runtime.Immutable
import com.squareup.moshi.JsonClass
import java.util.Locale

/**
 * Satu aplikasi browser istimewa yang boleh meminta origin passkey.
 * [certFingerprintSha256] selalu ternormalisasi: 32 pasang hex huruf besar
 * dipisah titik dua.
 */
@Immutable
@JsonClass(generateAdapter = true)
data class PasskeyAllowlistEntry(
    val packageName: String = "",
    val certFingerprintSha256: String = ""
)

enum class PasskeyAllowlistAddResult {
    ADDED,
    INVALID_PACKAGE,
    INVALID_FINGERPRINT,
    DUPLICATE_BUILT_IN,
    DUPLICATE_CUSTOM
}

/**
 * Allowlist passkey: entri bawaan tetap di kode (tidak bisa dihapus pemilik),
 * entri kustom ditambah pemilik lewat Setelan dan disimpan di DataStore yang
 * sama dengan setelan lain. Entri kustom ikut dicadangkan & dipulihkan lewat
 * berkas terenkripsi `passkey.pgp` (dengan kata sandi cadangan pemilik).
 */
object PasskeyAllowlist {

    // Browser istimewa bawaan: Chrome, Chrome Dev, Firefox, Firefox Nightly
    // (fingerprint dari daftar publik Google gpm-passkeys-privileged-apps).
    val BUILT_IN: List<PasskeyAllowlistEntry> = listOf(
        PasskeyAllowlistEntry(
            "com.android.chrome",
            "F0:FD:6C:5B:41:0F:25:CB:25:C3:B5:33:46:C8:97:2F:AE:30:F8:EE:74:11:DF:91:04:80:AD:6B:2D:60:DB:83"
        ),
        PasskeyAllowlistEntry(
            "com.chrome.dev",
            "90:44:EE:5F:EE:4B:BC:5E:21:DD:44:66:54:31:C4:EB:1F:1F:71:A3:27:16:A0:BC:92:7B:CB:B3:92:33:CA:BF"
        ),
        // Chrome Dev punya dua signature release valid di daftar Google.
        PasskeyAllowlistEntry(
            "com.chrome.dev",
            "3D:7A:12:23:01:9A:A3:9D:9E:A0:E3:43:6A:B7:C0:89:6B:FB:4F:B6:79:F4:DE:5F:E7:C2:3F:32:6C:8F:99:4A"
        ),
        PasskeyAllowlistEntry(
            "org.mozilla.firefox",
            "A7:8B:62:A5:16:5B:44:94:B2:FE:AD:9E:76:A2:80:D2:2D:93:7F:EE:62:51:AE:CE:59:94:46:B2:EA:31:9B:04"
        ),
        PasskeyAllowlistEntry(
            "org.mozilla.fenix",
            "50:04:77:90:88:E7:F9:88:D5:BC:5C:C5:F8:79:8F:EB:F4:F8:CD:08:4A:1B:2A:46:EF:D4:C8:EE:4A:EA:F2:11"
        )
    )

    private val PACKAGE_REGEX =
        Regex("""^[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z][a-zA-Z0-9_]*)+$""")
    private val FINGERPRINT_REGEX =
        Regex("""^([0-9A-F]{2}:){31}[0-9A-F]{2}$""")

    /** Nama paket ternormalisasi (huruf dipertahankan: nama paket peka huruf), atau null bila tidak sah. */
    fun normalizePackageName(raw: String): String? {
        val clean = raw.trim()
        return clean.takeIf { PACKAGE_REGEX.matches(it) }
    }

    /**
     * Sidik jari SHA-256 ternormalisasi huruf besar, atau null bila formatnya
     * bukan tepat 32 pasang hex dipisah titik dua. Tanpa titik dua ditolak
     * agar kesalahan salin tidak lolos diam-diam.
     */
    fun normalizeFingerprint(raw: String): String? {
        val clean = raw.filterNot { it.isWhitespace() }.uppercase(Locale.ROOT)
        return clean.takeIf { FINGERPRINT_REGEX.matches(it) }
    }

    fun isBuiltInPackage(packageName: String): Boolean =
        BUILT_IN.any { it.packageName.equals(packageName.trim(), ignoreCase = true) }

    /**
     * Validasi entri kustom baru terhadap bawaan + kustom yang ada.
     * Paket yang sama dengan bawaan/kustom ditolak (bukan ditimpa) agar
     * kepercayaan tidak berubah diam-diam.
     */
    fun validateNewEntry(
        custom: List<PasskeyAllowlistEntry>,
        rawPackageName: String,
        rawFingerprint: String
    ): Pair<PasskeyAllowlistAddResult, PasskeyAllowlistEntry?> {
        val packageName = normalizePackageName(rawPackageName)
            ?: return PasskeyAllowlistAddResult.INVALID_PACKAGE to null
        val fingerprint = normalizeFingerprint(rawFingerprint)
            ?: return PasskeyAllowlistAddResult.INVALID_FINGERPRINT to null
        if (isBuiltInPackage(packageName)) {
            return PasskeyAllowlistAddResult.DUPLICATE_BUILT_IN to null
        }
        if (sanitizeCustom(custom).any { it.packageName == packageName && it.certFingerprintSha256 == fingerprint }) {
            return PasskeyAllowlistAddResult.DUPLICATE_CUSTOM to null
        }
        return PasskeyAllowlistAddResult.ADDED to
            PasskeyAllowlistEntry(packageName, fingerprint)
    }

    /**
     * Rapikan entri kustom dari penyimpanan: buang yang tidak sah, yang
     * menabrak paket bawaan, dan duplikat persis. Satu paket boleh punya
     * beberapa fingerprint valid, seperti Chrome Dev bawaan.
     */
    fun sanitizeCustom(custom: List<PasskeyAllowlistEntry>): List<PasskeyAllowlistEntry> {
        val seen = mutableSetOf<String>()
        return custom.mapNotNull { entry ->
            val packageName = normalizePackageName(entry.packageName) ?: return@mapNotNull null
            val fingerprint = normalizeFingerprint(entry.certFingerprintSha256)
                ?: return@mapNotNull null
            if (isBuiltInPackage(packageName) || !seen.add("$packageName\n$fingerprint")) {
                return@mapNotNull null
            }
            PasskeyAllowlistEntry(packageName, fingerprint)
        }
    }

    /** Bawaan + kustom bersih, siap dipakai resolveOrigin. */
    fun merged(custom: List<PasskeyAllowlistEntry>): List<PasskeyAllowlistEntry> =
        BUILT_IN + sanitizeCustom(custom)

    /**
     * JSON allowlist istimewa untuk CallingAppInfo.getOrigin. Nilai sudah
     * tervalidasi ketat; tetap di-escape agar aman bila ada jalur lain.
     */
    fun toPrivilegedAllowlistJson(entries: List<PasskeyAllowlistEntry>): String {
        // Satu paket boleh punya beberapa fingerprint valid (mis. Chrome Dev):
        // kelompokkan per paket, signatures berisi semuanya tanpa duplikat.
        val grouped = entries.groupBy { it.packageName }
        val sb = StringBuilder("{\"apps\":[")
        grouped.entries.forEachIndexed { index, (packageName, packageEntries) ->
            if (index > 0) sb.append(',')
            sb.append("{\"type\":\"android\",\"info\":{\"package_name\":\"")
                .append(escapeJson(packageName))
                .append("\",\"signatures\":[")
            packageEntries.map { it.certFingerprintSha256 }.distinct()
                .forEachIndexed { sigIndex, fingerprint ->
                    if (sigIndex > 0) sb.append(',')
                    sb.append("{\"build\":\"release\",\"cert_fingerprint_sha256\":\"")
                        .append(escapeJson(fingerprint))
                        .append("\"}")
                }
            sb.append("]}}")
        }
        return sb.append("]}").toString()
    }

    private fun escapeJson(value: String): String = buildString(value.length) {
        for (ch in value) {
            when (ch) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                else -> if (ch.code < 0x20) append("\\u%04x".format(ch.code)) else append(ch)
            }
        }
    }
}
