package runee.`fun`.keyboard.model

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import runee.`fun`.keyboard.KeyboardApp
import runee.`fun`.keyboard.R
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

enum class KeyboardLanguage(val code: String) {
    INDONESIAN("id-ID"),
    ENGLISH("en-US")
}

enum class KeyboardHeightPreset(@param:StringRes private val labelRes: Int, val keyHeightDp: Float) {
    NORMAL(R.string.height_normal, 48f);

    val label: String get() = KeyboardApp.getString(labelRes)

    companion object {
        fun fromName(raw: String?): KeyboardHeightPreset = NORMAL
    }
}

@Immutable
@JsonClass(generateAdapter = true)
data class KeyboardSettings(
    val heightPreset: String = KeyboardHeightPreset.NORMAL.name,
    val floatingModeEnabled: Boolean = false,
    val floatingPosX: Float = 0.5f,
    val floatingPosY: Float = 0.85f,
    val clipboardHistoryEnabled: Boolean = true,
    val updatedAtMillis: Long = 0L,
    val hasGeminiApiKey: Boolean = false
) {
    val heightEnum: KeyboardHeightPreset get() = KeyboardHeightPreset.fromName(heightPreset)
}

@Immutable
@JsonClass(generateAdapter = true)
data class PersonalDictionaryEntry(
    val id: String = "",
    val word: String = "",
    val shortcut: String = "",
    val folder: String = "",
    @param:Json(ignore = true) val language: String = KeyboardLanguage.INDONESIAN.code,
    val updatedAtMillis: Long = 0L,
    val deleted: Boolean = false,
    // Seed TOTP terenkripsi per perangkat (AES-GCM, Android Keystore). Format: k2:base64(iv):base64(ciphertext); cadangan portabel memakai OpenPGP.
    val secretCipher: String = "",
    // Folder asal saat entri dipindah ke Sampah; kosong jika tidak di Sampah.
    val trashedFrom: String = "",
    // Nama subfolder di dalam folder utama pwd atau snip; kosong jika entri ada langsung di folder utama.
    val subfolder: String = "",
    // Catatan opsional untuk entri non-mfa (mis. snip).
    val note: String = "",
    // ID kredensial passkey (base64url) yang tertaut ke entri ini; kosong jika tidak ada.
    @param:Json(name = "passkey_id") val passkeyId: String = "",
    // Passkey aktif bersamaan (maksimal 3, terbaru di akhir); passkeyId = yang terbaru.
    @param:Json(name = "passkey_ids") val passkeyIds: List<String> = emptyList(),
    // Username opsional akun pada folder mfa.
    val username: String = "",
    // Identitas opsional multi-baris akun pada folder mfa.
    val identity: String = "",
    // Riwayat website terbaru pada folder mfa (maksimal 3 entri).
    @param:Json(name = "website_history") val websiteHistory: List<WebsiteHistoryItem> = emptyList(),
    // Riwayat seed TOTP terenkripsi terbaru pada folder mfa (maksimal 3 entri).
    @param:Json(name = "totp_history") val totpHistory: List<TotpHistoryItem> = emptyList(),
    // Riwayat tautan passkey terbaru pada folder mfa (maksimal 3 entri).
    @param:Json(name = "passkey_history") val passkeyHistory: List<PasskeyHistoryItem> = emptyList(),
    // Riwayat nilai terenkripsi terbaru pada folder env (maksimal 3 entri).
    @param:Json(name = "env_history") val envHistory: List<EnvHistoryItem> = emptyList()
)

@Immutable
@JsonClass(generateAdapter = true)
data class WebsiteHistoryItem(
    val website: String = "",
    val savedAtMillis: Long = 0L
)

@Immutable
@JsonClass(generateAdapter = true)
data class TotpHistoryItem(
    val secretCipher: String = "",
    val savedAtMillis: Long = 0L
)

@Immutable
@JsonClass(generateAdapter = true)
data class EnvHistoryItem(
    val secretCipher: String = "",
    val savedAtMillis: Long = 0L
)

@Immutable
@JsonClass(generateAdapter = true)
data class PasskeyHistoryItem(
    @param:Json(name = "credential_id") val credentialId: String = "",
    @param:Json(name = "rp_id") val rpId: String = "",
    @param:Json(name = "user_name") val userName: String = "",
    val savedAtMillis: Long = 0L
)

/**
 * Rekaman passkey lokal. Kunci privat hanya dalam bentuk terenkripsi perangkat
 * ([privateKeyCipher], AES-GCM Android Keystore lewat SecretVault), tidak pernah polos.
 */
@Immutable
@JsonClass(generateAdapter = true)
data class PasskeyRecord(
    val credentialId: String = "",
    val rpId: String = "",
    val userName: String = "",
    val userDisplayName: String = "",
    val userHandle: String = "",
    val privateKeyCipher: String = "",
    val signCount: Long = 0L,
    val entryId: String = "",
    // Nama berkas otomatis: 5 karakter pertama email + domain, mis. pengg-x.com.passkey.pgp
    val fileName: String = "",
    val updatedAtMillis: Long = 0L
)

@Immutable
data class ClipboardItem(
    val id: String = "",
    val preview: String = "",
    val charCount: Int = 0,
    val timestampMillis: Long = 0L
)

@Immutable
data class SyncLocalState(
    val lastSyncedAtMillis: Long = 0L,
    val lastSyncMessage: String = "",
    val deviceBackupTreeUri: String = "",
    val pendingChanges: Boolean = false,
    val hasSavedBackupPassword: Boolean = false
)
