package runee.`fun`.keyboard.data

import androidx.annotation.StringRes
import runee.`fun`.keyboard.KeyboardApp
import runee.`fun`.keyboard.R
import runee.`fun`.keyboard.model.PasskeyHistoryItem
import runee.`fun`.keyboard.model.PersonalDictionaryEntry
import runee.`fun`.keyboard.model.WebsiteHistoryItem
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

/** The UTF-8 JSON carried by a Keyboard OpenPGP container, never written as plaintext. */
internal data class DeviceBackupPayload(
    val updatedAtMillis: Long,
    val folders: List<String>,
    val entries: List<PortableBackupEntry>
) {
    fun encode(): String = JSONObject()
        .put("format", FORMAT).put("updatedAtMillis", updatedAtMillis)
        .put("folders", JSONArray(folders.map { SettingsRepository.normalizeFolderListItem(it) }.filter { it.isNotEmpty() }.distinct()))
        .put("entries", JSONArray(entries.sortedBy { it.entry.id }.map { it.toJson() }))
        .toString()

    companion object {
        private const val FORMAT = "keyboard-device-backup"

        fun decode(json: String): DeviceBackupPayload {
            try {
                val parser = JSONTokener(json)
                val root = parser.nextValue() as JSONObject
                require(parser.nextClean() == '\u0000')
                require(root.get("format") == FORMAT)
                val folders = root.getJSONArray("folders").let { array ->
                    (0 until array.length())
                        .map { SettingsRepository.normalizeFolderListItem(array.get(it) as String) }
                        .filter { it.isNotEmpty() }
                        .distinct()
                }
                val seen = HashSet<String>()
                val entries = root.getJSONArray("entries").let { array ->
                    (0 until array.length()).map { index ->
                        PortableBackupEntry.fromJson(array.getJSONObject(index)).also {
                            require(seen.add(it.entry.id))
                        }
                    }
                }
                return DeviceBackupPayload(root.timestamp(), folders, entries)
            } catch (_: Exception) {
                throw IllegalArgumentException(KeyboardApp.getString(R.string.err_pgp_unsupported))
            }
        }
    }
}

/**
 * Rahasia yang dibawa cadangan OpenPGP: seed A2F (base32) atau frasa BIP39 (folder frasa).
 * Setiap jenis punya validasi dan kunci enkripsinya sendiri; isinya tidak pernah ditulis polos.
 */
internal enum class SecretKind(@param:StringRes val unreadableRes: Int) {
    SEED(R.string.err_seed_unreadable),
    PHRASE(R.string.err_phrase_unreadable_backup),
    ENV(R.string.err_env_unreadable),
    GENERIC(R.string.err_env_unreadable);

    fun isValid(secret: String): Boolean = when (this) {
        SEED -> TotpGenerator.isValidBase32Secret(secret)
        PHRASE -> Bip39.isValidPhrase(secret)
        ENV, GENERIC -> secret.isNotBlank()
    }

    fun normalize(secret: String): String = when (this) {
        SEED -> TotpGenerator.normalizeBase32(secret)
        PHRASE -> Bip39.normalizePhrase(secret)
        ENV, GENERIC -> secret.trim()
    }

    fun encrypt(secret: String): String = when (this) {
        SEED -> SecretVault.encrypt(secret)
        PHRASE -> SecretVault.encryptSecret(Bip39.normalizePhrase(secret))
        ENV, GENERIC -> SecretVault.encryptSecret(secret.trim())
    }

    /** Null jika ciphertext tidak bisa dibuka atau isinya bukan rahasia jenis ini. */
    fun decryptOrNull(cipher: String): String? = when (this) {
        SEED -> SecretVault.decryptOrNull(cipher)
        PHRASE -> SecretVault.decryptSecretOrNull(cipher)
            ?.let { Bip39.normalizePhrase(it) }
            ?.takeIf { Bip39.isValidPhrase(it) }
        ENV, GENERIC -> SecretVault.decryptSecretOrNull(cipher)?.takeIf { it.isNotBlank() }
    }
}

/** Jenis rahasia entri ini, atau null jika entri tidak punya rahasia (termasuk entri Sampah yang asalnya bukan A2F/frasa). */
internal fun secretKindOf(entry: PersonalDictionaryEntry): SecretKind? {
    val folder = SettingsRepository.normalizeFolderPath(entry.folder)
    val origin = SettingsRepository.normalizeFolderPath(entry.trashedFrom)
    val inTrash = folder == SettingsRepository.FOLDER_SAMPAH
    return when {
        // Entri totp khusus passkey tidak punya seed; seed hanya bila cipher ada.
        (DictionaryEngine.isA2fEntry(entry) || (inTrash && origin == SettingsRepository.FOLDER_A2F)) &&
            entry.secretCipher.isNotBlank() -> SecretKind.SEED
        folder == SettingsRepository.FOLDER_PHRS || (inTrash && origin == SettingsRepository.FOLDER_PHRS) -> SecretKind.PHRASE
        folder == SettingsRepository.FOLDER_ENV || (inTrash && origin == SettingsRepository.FOLDER_ENV) -> SecretKind.ENV
        SettingsRepository.isEncryptedValueEntry(entry) -> SecretKind.GENERIC
        else -> null
    }
}

/**
 * Passkey yang dibawa cadangan OpenPGP; kunci privat Base64 hanya di dalam
 * JSON yang terenkripsi OpenPGP (encode hanya agar biner masuk JSON teks,
 * perlindungannya dari PGP). Nama rekaman lengkap email+domain karena berkas
 * passkey terpisah dari totp; label UI cukup "passkey".
 */
internal data class PortablePasskey(
    val credentialId: String,
    val rpId: String,
    val userName: String,
    val userDisplayName: String,
    val userHandle: String,
    val privateKeyPkcs8B64Url: String,
    val signCount: Long,
    val fileName: String,
    val updatedAtMillis: Long = 0L
) {
    /** Identitas rekaman di payload: email utuh + domain. */
    val name: String get() = PasskeyNaming.recordName(userName, rpId)

    fun toJson(): JSONObject = JSONObject()
        .put("name", name)
        .put("credentialId", credentialId).put("rpId", rpId).put("userName", userName)
        .put("userDisplayName", userDisplayName).put("userHandle", userHandle)
        .put("privateKey", privateKeyPkcs8B64Url).put("signCount", signCount)
        .put("fileName", fileName)
        .put("updatedAtMillis", updatedAtMillis)

    companion object {
        fun fromJson(row: JSONObject): PortablePasskey = PortablePasskey(
            credentialId = row.get("credentialId") as String,
            rpId = row.get("rpId") as String,
            userName = row.optString("userName"),
            userDisplayName = row.optString("userDisplayName"),
            userHandle = row.optString("userHandle"),
            privateKeyPkcs8B64Url = row.get("privateKey") as String,
            signCount = row.optLong("signCount", 0L),
            fileName = row.optString("fileName"),
            updatedAtMillis = row.optLong("updatedAtMillis", 0L)
        ).also {
            require(it.credentialId.isNotBlank() && it.rpId.isNotBlank() && it.privateKeyPkcs8B64Url.isNotBlank())
            // Payload lama tanpa name diterima; bila ada harus cocok email+domain.
            val storedName = row.optString("name")
            require(storedName.isEmpty() || storedName == it.name)
        }
    }
}

internal data class PortableTotpHistoryItem(
    val seed: String,
    val savedAtMillis: Long = 0L
) {
    fun toJson(): JSONObject = JSONObject()
        .put("seed", seed)
        .put("savedAtMillis", savedAtMillis)

    companion object {
        fun fromJson(obj: JSONObject): PortableTotpHistoryItem {
            require(!obj.has("secretCipher"))
            val rawSeed = obj.get("seed") as String
            require(SecretKind.SEED.isValid(rawSeed))
            val savedAt = obj.optTimestamp("savedAtMillis")
            return PortableTotpHistoryItem(SecretKind.SEED.normalize(rawSeed), savedAt)
        }
    }
}

internal data class PortableBackupEntry(
    val entry: PersonalDictionaryEntry,
    val seed: String? = null,
    val passkey: PortablePasskey? = null,
    val totpHistory: List<PortableTotpHistoryItem> = emptyList(),
    val envHistory: List<PortableTotpHistoryItem> = emptyList()
) {
    fun toJson(): JSONObject = JSONObject().put("id", entry.id).put("word", entry.word)
        .put("shortcut", entry.shortcut).put("folder", entry.folder).put("updatedAtMillis", entry.updatedAtMillis)
        .put("deleted", entry.deleted).apply {
            if (entry.trashedFrom.isNotEmpty()) put("trashedFrom", entry.trashedFrom)
            if (entry.subfolder.isNotEmpty()) put("subfolder", entry.subfolder)
            if (entry.note.isNotEmpty()) put("note", entry.note)
            if (entry.passkeyId.isNotEmpty()) put("passkey_id", entry.passkeyId)
            if (entry.passkeyIds.isNotEmpty()) put("passkey_ids", JSONArray(entry.passkeyIds))
            if (entry.username.isNotEmpty()) put("username", entry.username)
            if (entry.identity.isNotEmpty()) put("identity", entry.identity)
            if (entry.websiteHistory.isNotEmpty()) {
                put("website_history", JSONArray(entry.websiteHistory.take(SettingsRepository.MAX_FIELD_HISTORY).map {
                    JSONObject().put("website", it.website).put("savedAtMillis", it.savedAtMillis)
                }))
            }
            if (totpHistory.isNotEmpty()) {
                put("totp_history", JSONArray(totpHistory.take(SettingsRepository.MAX_FIELD_HISTORY).map { it.toJson() }))
            }
            if (envHistory.isNotEmpty()) {
                put("env_history", JSONArray(envHistory.take(SettingsRepository.MAX_FIELD_HISTORY).map { it.toJson() }))
            }
            if (entry.passkeyHistory.isNotEmpty()) {
                put("passkey_history", JSONArray(entry.passkeyHistory.take(SettingsRepository.MAX_FIELD_HISTORY).map {
                    JSONObject()
                        .put("credential_id", it.credentialId)
                        .put("rp_id", it.rpId)
                        .put("user_name", it.userName)
                        .put("savedAtMillis", it.savedAtMillis)
                }))
            }
            if (seed != null) put("seed", seed)
            if (passkey != null) put("passkey", passkey.toJson())
        }
    companion object {
        fun fromLocal(
            entry: PersonalDictionaryEntry,
            passkeyRecord: runee.`fun`.keyboard.model.PasskeyRecord? = null
        ): PortableBackupEntry {
            val kind = secretKindOf(entry)
            // Rahasia ikut disimpan untuk entri aktif dan yang ada di Sampah (A2F maupun frasa),
            // supaya bisa dipulihkan dari Sampah di perangkat lain. Entri aktif yang tidak terbaca tetap gagal.
            val seed = if (kind != null) {
                kind.decryptOrNull(entry.secretCipher)
                    ?: if ((kind == SecretKind.ENV || kind == SecretKind.GENERIC) && entry.secretCipher.isBlank() && entry.word.isNotBlank()) {
                        entry.word.trim()
                    } else if (entry.deleted) null else error(KeyboardApp.getString(kind.unreadableRes))
            } else null
            val portableTotpHistory = entry.totpHistory
                .take(SettingsRepository.MAX_FIELD_HISTORY)
                .mapNotNull { item ->
                    if (item.secretCipher.isBlank()) return@mapNotNull null
                    val decrypted = SecretKind.SEED.decryptOrNull(item.secretCipher)
                        ?: if (entry.deleted) null else error(KeyboardApp.getString(SecretKind.SEED.unreadableRes))
                    decrypted?.let { PortableTotpHistoryItem(it, item.savedAtMillis) }
                }
            val portableEnvHistory = if (kind != SecretKind.ENV) emptyList() else entry.envHistory
                .sortedByDescending { it.savedAtMillis }
                .distinctBy { it.secretCipher }
                .mapNotNull { item ->
                    if (item.secretCipher.isBlank()) return@mapNotNull null
                    val decrypted = SecretKind.ENV.decryptOrNull(item.secretCipher)
                        ?: if (entry.deleted) null else error(KeyboardApp.getString(SecretKind.ENV.unreadableRes))
                    decrypted?.let { PortableTotpHistoryItem(it, item.savedAtMillis) }
                }
            val passkey = passkeyRecord?.let { record ->
                val privateKey = SecretVault.decryptSecretOrNull(record.privateKeyCipher)
                    ?: if (entry.deleted) null else error(KeyboardApp.getString(R.string.err_passkey_unreadable))
                privateKey?.let {
                    PortablePasskey(
                        credentialId = record.credentialId,
                        rpId = record.rpId,
                        userName = record.userName,
                        userDisplayName = record.userDisplayName,
                        userHandle = record.userHandle,
                        privateKeyPkcs8B64Url = it,
                        signCount = record.signCount,
                        fileName = record.fileName,
                        updatedAtMillis = record.updatedAtMillis
                    )
                }
            }
            val portableWord = if ((kind == SecretKind.ENV || kind == SecretKind.GENERIC) && seed != null) {
                SettingsRepository.envMaskedWord(seed)
            } else entry.word
            return PortableBackupEntry(
                entry.copy(
                    word = portableWord,
                    secretCipher = "",
                    totpHistory = emptyList(),
                    envHistory = emptyList()
                ),
                seed,
                passkey,
                portableTotpHistory,
                portableEnvHistory
            )
        }
        fun fromJson(row: JSONObject): PortableBackupEntry {
            require(!row.has("secretCipher"))
            val id = row.get("id") as String
            val word = row.get("word") as String
            val folder = SettingsRepository.normalizeFolderPath(row.get("folder") as String)
            val trashedFrom = SettingsRepository.normalizeFolderListItem(if (row.has("trashedFrom")) row.get("trashedFrom") as String else "")
            val deleted = row.get("deleted") as Boolean
            // Subfolder hanya sah untuk entri aktif di folder utama pwd atau snip.
            val subfolder = if (row.has("subfolder")) SettingsRepository.normalizeSubfolderName(row.get("subfolder") as String) else ""
            require(subfolder.isEmpty() || (!deleted && folder in SettingsRepository.SUBFOLDER_PARENTS))
            val rawNote = if (row.has("note")) (row.get("note") as String).trim() else ""
            val username = if (row.has("username")) (row.get("username") as String).trim() else ""
            val identity = if (row.has("identity")) (row.get("identity") as String).trim() else ""
            val origin = SettingsRepository.normalizeFolderPath(trashedFrom)
            val isA2fOrigin = folder == SettingsRepository.FOLDER_A2F ||
                (folder == SettingsRepository.FOLDER_SAMPAH && origin == SettingsRepository.FOLDER_A2F)
            val note = if (isA2fOrigin) "" else rawNote
            val websiteHistory = if (row.has("website_history")) {
                val arr = row.getJSONArray("website_history")
                (0 until arr.length()).mapNotNull { i ->
                    val obj = arr.getJSONObject(i)
                    val site = SettingsRepository.normalizeWebsiteDomain(obj.get("website") as String)
                    if (site.isEmpty()) null else WebsiteHistoryItem(site, obj.optTimestamp("savedAtMillis"))
                }.take(SettingsRepository.MAX_FIELD_HISTORY)
            } else emptyList()
            val totpHistory = if (row.has("totp_history")) {
                val arr = row.getJSONArray("totp_history")
                (0 until arr.length()).map { i ->
                    PortableTotpHistoryItem.fromJson(arr.getJSONObject(i))
                }.take(SettingsRepository.MAX_FIELD_HISTORY)
            } else emptyList()
            val envHistory = if (row.has("env_history")) {
                val arr = row.getJSONArray("env_history")
                (0 until arr.length()).map { i ->
                    val obj = arr.getJSONObject(i)
                    require(!obj.has("secretCipher"))
                    val raw = obj.get("seed") as String
                    require(SecretKind.ENV.isValid(raw))
                    PortableTotpHistoryItem(SecretKind.ENV.normalize(raw), obj.optTimestamp("savedAtMillis"))
                }
            } else emptyList()
            val passkeyHistory = if (row.has("passkey_history")) {
                val arr = row.getJSONArray("passkey_history")
                (0 until arr.length()).mapNotNull { i ->
                    val obj = arr.getJSONObject(i)
                    val credId = (obj.get("credential_id") as String).trim()
                    if (credId.isEmpty()) null else PasskeyHistoryItem(
                        credentialId = credId,
                        rpId = if (obj.has("rp_id")) (obj.get("rp_id") as String).trim() else "",
                        userName = if (obj.has("user_name")) (obj.get("user_name") as String).trim() else "",
                        savedAtMillis = obj.optTimestamp("savedAtMillis")
                    )
                }.take(SettingsRepository.MAX_FIELD_HISTORY)
            } else emptyList()
            // Pintasan folder terkunci dihitung ulang dari isi entri, seperti saat disimpan di perangkat.
            // Nilai dari cadangan tidak dipercaya: website seperti my-bank.com punya "-" yang sah.
            val shortcut = if (!deleted && SettingsRepository.isShortcutLockedFolder(folder)) {
                SettingsRepository.autoShortcut(folder, word)
            } else {
                row.get("shortcut") as String
            }
            val entry = PersonalDictionaryEntry(
                id = id,
                word = word,
                shortcut = shortcut,
                folder = folder,
                trashedFrom = trashedFrom,
                subfolder = subfolder,
                note = note,
                passkeyId = if (row.has("passkey_id")) row.get("passkey_id") as String else "",
                passkeyIds = if (isA2fOrigin && row.has("passkey_ids")) {
                    val arr = row.getJSONArray("passkey_ids")
                    List(arr.length()) { arr.optString(it) }.filter { it.isNotBlank() }
                } else emptyList(),
                username = if (isA2fOrigin) username else "",
                identity = if (isA2fOrigin) identity else "",
                websiteHistory = if (isA2fOrigin) websiteHistory else emptyList(),
                passkeyHistory = if (isA2fOrigin) passkeyHistory else emptyList(),
                updatedAtMillis = row.timestamp(),
                deleted = deleted
            )
            val rawSeed = if (row.has("seed")) row.get("seed") as String else null
            val hasA2fContent = isA2fOrigin && (
                entry.word.isNotBlank() || rawSeed != null || entry.passkeyId.isNotBlank() ||
                    entry.username.isNotBlank() || entry.identity.isNotBlank() ||
                    entry.websiteHistory.isNotEmpty() || totpHistory.isNotEmpty() || entry.passkeyHistory.isNotEmpty()
                )
            require(entry.id.isNotBlank() && (entry.deleted || entry.word.isNotBlank() || hasA2fContent))
            // Di berkas cadangan cipher lokal kosong, jadi jenis rahasia ditentukan folder + ada/tidaknya seed.
            // Entri totp khusus passkey/belum komplit sah tanpa seed.
            val kind = when {
                folder == SettingsRepository.FOLDER_PHRS || (folder == SettingsRepository.FOLDER_SAMPAH && origin == SettingsRepository.FOLDER_PHRS) -> SecretKind.PHRASE
                folder == SettingsRepository.FOLDER_ENV || (folder == SettingsRepository.FOLDER_SAMPAH && origin == SettingsRepository.FOLDER_ENV) -> SecretKind.ENV
                SettingsRepository.isEncryptedValueFolder(folder) ||
                    (folder == SettingsRepository.FOLDER_SAMPAH && SettingsRepository.isEncryptedValueFolder(origin)) -> SecretKind.GENERIC
                rawSeed != null && isA2fOrigin -> SecretKind.SEED
                else -> null
            }
            // Cadangan lama env: nilai masih plaintext di word, migrasikan jadi seed terenkripsi PGP.
            val seed = rawSeed ?: if ((kind == SecretKind.ENV || kind == SecretKind.GENERIC) && word.isNotBlank()) word.trim() else null
            require(seed == null || kind != null)
            require(entry.deleted || (kind != SecretKind.PHRASE && kind != SecretKind.ENV && kind != SecretKind.GENERIC) || seed != null)
            val normalizedSeed = if (seed != null && kind != null) {
                require(kind.isValid(seed))
                kind.normalize(seed)
            } else null
            val passkey = if (row.has("passkey")) PortablePasskey.fromJson(row.getJSONObject("passkey")) else null
            require(passkey == null || passkey.credentialId == entry.passkeyId)
            val portableEntry = if ((kind == SecretKind.ENV || kind == SecretKind.GENERIC) && normalizedSeed != null) {
                entry.copy(word = SettingsRepository.envMaskedWord(normalizedSeed))
            } else entry
            return PortableBackupEntry(portableEntry, normalizedSeed, passkey, if (isA2fOrigin) totpHistory else emptyList(), if (kind == SecretKind.ENV) envHistory
                    .sortedByDescending { it.savedAtMillis }
                    .distinctBy { it.seed }
                    .filter { it.seed != normalizedSeed }
                    .take(SettingsRepository.MAX_FIELD_HISTORY)
                else emptyList())
        }
    }
}

private fun JSONObject.timestamp(): Long = when (val value = get("updatedAtMillis")) {
    is Int -> value.toLong()
    is Long -> value
    else -> error(KeyboardApp.getString(R.string.err_timestamp))
}.also { require(it >= 0) }


private fun JSONObject.optTimestamp(key: String): Long = when (val value = opt(key)) {
    is Int -> value.toLong()
    is Long -> value
    null -> 0L
    else -> error(KeyboardApp.getString(R.string.err_timestamp))
}.also { require(it >= 0L) }
