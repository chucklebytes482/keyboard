package runee.`fun`.keyboard.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import runee.`fun`.keyboard.KeyboardApp
import runee.`fun`.keyboard.R
import runee.`fun`.keyboard.model.ClipboardItem
import runee.`fun`.keyboard.model.KeyboardHeightPreset
import runee.`fun`.keyboard.model.KeyboardLanguage
import runee.`fun`.keyboard.model.KeyboardSettings
import runee.`fun`.keyboard.model.PasskeyHistoryItem
import runee.`fun`.keyboard.model.PasskeyRecord
import runee.`fun`.keyboard.model.PersonalDictionaryEntry
import runee.`fun`.keyboard.model.EnvHistoryItem
import runee.`fun`.keyboard.model.TotpHistoryItem
import runee.`fun`.keyboard.model.WebsiteHistoryItem
import runee.`fun`.keyboard.model.SyncLocalState
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.Dispatchers
import java.util.Locale
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.withContext
import java.util.Collections
import java.util.UUID
import java.util.WeakHashMap
import java.util.concurrent.atomic.AtomicLong

val Context.keyboardDataStore: DataStore<Preferences> by preferencesDataStore(name = "keyboard_prefs")

class SettingsRepository(
    private val dataStore: DataStore<Preferences>,
    private val clipboardStore: ClipboardBackingStore = ClipboardMemory.store
) {

    constructor(context: Context) : this(
        dataStore = context.applicationContext.keyboardDataStore
    )

    private val moshi: Moshi = Moshi.Builder().build()

    private val dictListType = Types.newParameterizedType(List::class.java, PersonalDictionaryEntry::class.java)
    private val dictListAdapter = moshi.adapter<List<PersonalDictionaryEntry>>(dictListType)

    private object Keys {
        val HEIGHT_PRESET = stringPreferencesKey("height_preset")
        val FLOATING_MODE_ENABLED = booleanPreferencesKey("floating_mode_enabled")
        val FLOATING_POS_X = floatPreferencesKey("floating_pos_x")
        val FLOATING_POS_Y = floatPreferencesKey("floating_pos_y")
        val CLIPBOARD_HISTORY = booleanPreferencesKey("clipboard_history")
        val SETTINGS_UPDATED_AT = longPreferencesKey("settings_updated_at")

        val DICTIONARY_JSON = stringPreferencesKey("dictionary_json")
        val FOLDERS_JSON = stringPreferencesKey("dictionary_folders_json")
        val CLIPBOARD_REVISION = longPreferencesKey("clipboard_revision")

        val LAST_SYNCED_AT = longPreferencesKey("pgp_last_synced_at")
        val LAST_TOMBSTONE_CLEANUP_AT = longPreferencesKey("last_tombstone_cleanup_at")
        val LAST_SYNC_MESSAGE = stringPreferencesKey("pgp_last_sync_message")
        val LAST_SNIP_BACKUP_HASH = stringPreferencesKey("snip_last_backup_hash")
        val DEVICE_BACKUP_TREE_URI = stringPreferencesKey("device_backup_tree_uri")
        val DEVICE_BACKUP_PASSWORD_CIPHER = stringPreferencesKey("device_backup_password_cipher")
        val PENDING_CHANGES = booleanPreferencesKey("pending_changes")
        val SUGGESTION_LAST_USED_JSON = stringPreferencesKey("suggestion_last_used_json")
        val PASSKEYS_JSON = stringPreferencesKey("passkeys_json")
        val PASSKEY_ALLOWLIST_CUSTOM_JSON = stringPreferencesKey("passkey_allowlist_custom_json")
        val PASSKEY_ALLOWLIST_REMOVED_JSON = stringPreferencesKey("passkey_allowlist_removed_json")
        val GEMINI_API_KEY_CIPHER = stringPreferencesKey("gemini_api_key_cipher")
    }

    private val passkeyListType = Types.newParameterizedType(List::class.java, PasskeyRecord::class.java)
    private val passkeyListAdapter = moshi.adapter<List<PasskeyRecord>>(passkeyListType)

    private val passkeyAllowlistListType = Types.newParameterizedType(List::class.java, PasskeyAllowlistEntry::class.java)
    private val passkeyAllowlistListAdapter = moshi.adapter<List<PasskeyAllowlistEntry>>(passkeyAllowlistListType)

    private val stringListType = Types.newParameterizedType(List::class.java, String::class.java)
    private val stringListAdapter = moshi.adapter<List<String>>(stringListType)
    private val longMapType = Types.newParameterizedType(Map::class.java, String::class.java, java.lang.Long::class.javaObjectType)
    private val longMapAdapter = moshi.adapter<Map<String, Long>>(longMapType)

    val settingsFlow: Flow<KeyboardSettings> = dataStore.data
        .map { prefs ->
            KeyboardSettings(
                heightPreset = KeyboardHeightPreset.fromName(prefs[Keys.HEIGHT_PRESET]).name,
                floatingModeEnabled = prefs[Keys.FLOATING_MODE_ENABLED] ?: false,
                floatingPosX = (prefs[Keys.FLOATING_POS_X] ?: 0.5f).coerceIn(0f, 1f),
                floatingPosY = (prefs[Keys.FLOATING_POS_Y] ?: 0.85f).coerceIn(0f, 1f),
                clipboardHistoryEnabled = prefs[Keys.CLIPBOARD_HISTORY] ?: true,
                updatedAtMillis = prefs[Keys.SETTINGS_UPDATED_AT] ?: 0L,
                hasGeminiApiKey = !prefs[Keys.GEMINI_API_KEY_CIPHER].isNullOrBlank()
            )
        }
        .distinctUntilChanged()

    val suggestionLastUsedFlow: Flow<Map<String, Long>> = dataStore.data
        .map { prefs -> parseUsageMap(prefs[Keys.SUGGESTION_LAST_USED_JSON]) }
        .distinctUntilChanged()

    val dictionaryFlow: Flow<List<PersonalDictionaryEntry>> = dataStore.data
        .map { prefs -> prefs[Keys.DICTIONARY_JSON] }
        .distinctUntilChanged()
        // Pembersihan Sampah dijalankan di IO dan dibatasi agar kolektor ganda (app & IME)
        // tidak menulis ulang DataStore bersamaan saat mulai mengetik.
        .onStart { runStartupMaintenanceIfDue() }
        .map { raw ->
            val list = if (raw.isNullOrBlank()) {
                emptyList<PersonalDictionaryEntry>()
            } else {
                runCatching { dictListAdapter.fromJson(raw) }.getOrNull() ?: emptyList<PersonalDictionaryEntry>()
            }.map { entry -> migrateLegacyEnvEntry(normalizeEntryFolder(entry)) }
            java.util.Collections.unmodifiableList(list)
        }
        .flowOn(Dispatchers.IO)

    val foldersFlow: Flow<List<String>> = dataStore.data
        .map { prefs -> prefs[Keys.FOLDERS_JSON] to prefs[Keys.DICTIONARY_JSON] }
        .distinctUntilChanged()
        .map { (rawFolders, rawDict) ->
            val explicit = parseFolderList(rawFolders)
            val entries = parseDictionaryList(rawDict)
            val normalized = normalizeOrderedFolders(explicit, entries)
            java.util.Collections.unmodifiableList(normalized)
        }

    val clipboardFlow: Flow<List<ClipboardItem>> = dataStore.data
        .map { prefs -> prefs[Keys.CLIPBOARD_REVISION] ?: 0L }
        .distinctUntilChanged()
        .map {
            withContext(Dispatchers.IO) {
                runCatching { clipboardStore.getPreviews(ClipboardMemory.HISTORY_LIMIT) }
                    .getOrDefault(emptyList())
            }
        }

    val syncLocalStateFlow: Flow<SyncLocalState> = dataStore.data
        .map { prefs ->
            SyncLocalState(
                lastSyncedAtMillis = prefs[Keys.LAST_SYNCED_AT] ?: 0L,
                lastSyncMessage = prefs[Keys.LAST_SYNC_MESSAGE] ?: KeyboardApp.getString(R.string.sync_never),
                deviceBackupTreeUri = prefs[Keys.DEVICE_BACKUP_TREE_URI] ?: "",
                pendingChanges = prefs[Keys.PENDING_CHANGES] ?: false,
                hasSavedBackupPassword = !prefs[Keys.DEVICE_BACKUP_PASSWORD_CIPHER].isNullOrEmpty()
            )
        }
        .distinctUntilChanged()

    /**
     * Entri allowlist passkey kustom pemilik (di luar bawaan). Ikut cadangan
     * terenkripsi `passkey.pgp`; penghapusan dicatat sebagai tombstone agar
     * tidak hidup lagi saat sinkron.
     */
    val customPasskeyAllowlistFlow: Flow<List<PasskeyAllowlistEntry>> = dataStore.data
        .map { prefs -> parseCustomPasskeyAllowlist(prefs[Keys.PASSKEY_ALLOWLIST_CUSTOM_JSON]) }
        .distinctUntilChanged()

    private fun parseCustomPasskeyAllowlist(raw: String?): List<PasskeyAllowlistEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        val parsed = runCatching { passkeyAllowlistListAdapter.fromJson(raw) }
            .getOrNull().orEmpty()
        return PasskeyAllowlist.sanitizeCustom(parsed)
    }

    suspend fun getCustomPasskeyAllowlist(): List<PasskeyAllowlistEntry> =
        customPasskeyAllowlistFlow.first()

    suspend fun addCustomPasskeyAllowlistEntry(
        rawPackageName: String,
        rawFingerprint: String
    ): PasskeyAllowlistAddResult {
        var result = PasskeyAllowlistAddResult.INVALID_PACKAGE
        dataStore.edit { prefs ->
            val current = parseCustomPasskeyAllowlist(prefs[Keys.PASSKEY_ALLOWLIST_CUSTOM_JSON])
            val (validation, entry) = PasskeyAllowlist.validateNewEntry(
                current, rawPackageName, rawFingerprint
            )
            result = validation
            if (entry != null) {
                prefs[Keys.PASSKEY_ALLOWLIST_CUSTOM_JSON] =
                    passkeyAllowlistListAdapter.toJson(current + entry)
                val removed = parseCustomPasskeyAllowlist(prefs[Keys.PASSKEY_ALLOWLIST_REMOVED_JSON])
                prefs[Keys.PASSKEY_ALLOWLIST_REMOVED_JSON] =
                    passkeyAllowlistListAdapter.toJson(removed.filterNot { it == entry })
                prefs[Keys.PENDING_CHANGES] = true
            }
        }
        return result
    }

    /** Hanya entri kustom yang bisa dihapus; bawaan tidak tersimpan di sini. */
    suspend fun removeCustomPasskeyAllowlistEntry(packageName: String) {
        val clean = PasskeyAllowlist.normalizePackageName(packageName) ?: return
        dataStore.edit { prefs ->
            val current = parseCustomPasskeyAllowlist(prefs[Keys.PASSKEY_ALLOWLIST_CUSTOM_JSON])
            val updated = current.filterNot { it.packageName == clean }
            if (updated.size != current.size) {
                prefs[Keys.PASSKEY_ALLOWLIST_CUSTOM_JSON] =
                    passkeyAllowlistListAdapter.toJson(updated)
                val removed = parseCustomPasskeyAllowlist(prefs[Keys.PASSKEY_ALLOWLIST_REMOVED_JSON])
                prefs[Keys.PASSKEY_ALLOWLIST_REMOVED_JSON] = passkeyAllowlistListAdapter.toJson(
                    PasskeyAllowlist.sanitizeCustom(removed + current.filter { it.packageName == clean })
                )
                prefs[Keys.PENDING_CHANGES] = true
            }
        }
    }

    /** Gabung allowlist cadangan; tombstone penghapusan menang atas entri aktif. */
    suspend fun mergeCustomPasskeyAllowlistFromBackup(
        remote: List<PasskeyAllowlistEntry>,
        remoteRemoved: List<PasskeyAllowlistEntry> = emptyList()
    ): Pair<List<PasskeyAllowlistEntry>, List<PasskeyAllowlistEntry>> {
        var mergedResult: Pair<List<PasskeyAllowlistEntry>, List<PasskeyAllowlistEntry>> =
            emptyList<PasskeyAllowlistEntry>() to emptyList()
        dataStore.edit { prefs ->
            val current = parseCustomPasskeyAllowlist(prefs[Keys.PASSKEY_ALLOWLIST_CUSTOM_JSON])
            val localRemoved = parseCustomPasskeyAllowlist(prefs[Keys.PASSKEY_ALLOWLIST_REMOVED_JSON])
            val removed = PasskeyAllowlist.sanitizeCustom(localRemoved + remoteRemoved)
                .sortedWith(compareBy({ it.packageName }, { it.certFingerprintSha256 }))
            val merged = PasskeyAllowlist.sanitizeCustom(current + remote)
                .filterNot { it in removed }
                .sortedWith(compareBy({ it.packageName }, { it.certFingerprintSha256 }))
            mergedResult = merged to removed
            if (merged != current) {
                prefs[Keys.PASSKEY_ALLOWLIST_CUSTOM_JSON] =
                    passkeyAllowlistListAdapter.toJson(merged)
            }
            if (removed != localRemoved) {
                prefs[Keys.PASSKEY_ALLOWLIST_REMOVED_JSON] =
                    passkeyAllowlistListAdapter.toJson(removed)
            }
        }
        return mergedResult
    }

    suspend fun getRemovedCustomPasskeyAllowlist(): List<PasskeyAllowlistEntry> =
        dataStore.data.map { prefs ->
            parseCustomPasskeyAllowlist(prefs[Keys.PASSKEY_ALLOWLIST_REMOVED_JSON])
        }.first()

    suspend fun getCurrentSettings(): KeyboardSettings = settingsFlow.first()

    suspend fun getCurrentDictionary(): List<PersonalDictionaryEntry> = dictionaryFlow.first()

    suspend fun getCurrentSyncLocalState(): SyncLocalState = syncLocalStateFlow.first()

    private val lastMaintenanceAtMs = AtomicLong(0L)

    private suspend fun runStartupMaintenanceIfDue() = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val prev = lastMaintenanceAtMs.get()
        if (prev > 0L && now - prev < MAINTENANCE_MIN_INTERVAL_MILLIS) return@withContext
        if (!lastMaintenanceAtMs.compareAndSet(prev, now)) return@withContext
        runCatching { migrateLegacyEnvEntries() }
        runCatching { purgeExpiredTrash(now) }
    }

    private fun parseDictionaryList(raw: String?): List<PersonalDictionaryEntry> {
        val list = if (raw.isNullOrBlank()) {
            emptyList<PersonalDictionaryEntry>()
        } else {
            runCatching { dictListAdapter.fromJson(raw) }.getOrNull() ?: emptyList<PersonalDictionaryEntry>()
        }
        return dedupeById(list).map { entry -> migrateLegacyEnvEntry(normalizeEntryFolder(entry)) }
    }

    /**
     * ID entri harus unik: LazyColumn memakai ID sebagai kunci dan crash jika ada dua kunci sama.
     * Data yang rusak (duplikat ID) dirapikan di sini: dipertahankan versi yang paling baru.
     */
    private fun dedupeById(list: List<PersonalDictionaryEntry>): List<PersonalDictionaryEntry> {
        if (list.map { it.id }.toSet().size == list.size) return list
        val byId = LinkedHashMap<String, PersonalDictionaryEntry>(list.size)
        for (item in list) {
            val existing = byId[item.id]
            if (existing == null || shouldUseBackupEntry(existing, item)) byId[item.id] = item
        }
        return byId.values.toList()
    }

    private fun parseUsageMap(raw: String?): Map<String, Long> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching { longMapAdapter.fromJson(raw).orEmpty() }.getOrDefault(emptyMap())
    }

    suspend fun recordSuggestionUsage(key: String, usedAtMillis: Long = System.currentTimeMillis()) {
        val clean = key.trim()
        if (clean.isEmpty()) return
        dataStore.edit { prefs ->
            val current = parseUsageMap(prefs[Keys.SUGGESTION_LAST_USED_JSON]).toMutableMap()
            val prev = current[clean] ?: 0L
            if (usedAtMillis > prev) {
                current[clean] = usedAtMillis
                prefs[Keys.SUGGESTION_LAST_USED_JSON] = longMapAdapter.toJson(current)
            }
        }
    }

    private fun parseFolderList(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { stringListAdapter.fromJson(raw) }.getOrNull().orEmpty()
    }

    suspend fun updateSettings(
        markPendingSync: Boolean = true,
        transform: (KeyboardSettings) -> KeyboardSettings
    ): KeyboardSettings {
        val now = System.currentTimeMillis()
        var result = getCurrentSettings()
        dataStore.edit { prefs ->
            val current = KeyboardSettings(
                heightPreset = KeyboardHeightPreset.fromName(prefs[Keys.HEIGHT_PRESET]).name,
                floatingModeEnabled = prefs[Keys.FLOATING_MODE_ENABLED] ?: false,
                floatingPosX = (prefs[Keys.FLOATING_POS_X] ?: 0.5f).coerceIn(0f, 1f),
                floatingPosY = (prefs[Keys.FLOATING_POS_Y] ?: 0.85f).coerceIn(0f, 1f),
                clipboardHistoryEnabled = prefs[Keys.CLIPBOARD_HISTORY] ?: true,
                updatedAtMillis = prefs[Keys.SETTINGS_UPDATED_AT] ?: 0L,
                hasGeminiApiKey = !prefs[Keys.GEMINI_API_KEY_CIPHER].isNullOrBlank()
            )
            val updated = transform(current).copy(
                updatedAtMillis = if (markPendingSync) now else current.updatedAtMillis
            )
            result = updated
            writeSettingsToPrefs(prefs, updated)
        }
        return result
    }

    suspend fun upsertDictionaryEntry(
        word: String,
        shortcut: String,
        language: String,
        existingId: String? = null,
        folder: String = "",
        secretCipher: String? = null,
        email: String = "",
        website: String = "",
        frasaPhrase: String? = null,
        note: String = "",
        username: String = "",
        identity: String = "",
        clearWebsite: Boolean = false,
        clearSecret: Boolean = false,
        restoredSecretCipher: String? = null,
        clearPasskey: Boolean = false,
        restoredPasskeyId: String? = null
    ): Int {
        // Jumlah entri mfa lain yang digabung otomatis ke entri ini (email+domain sama).
        var mergedA2fCount = 0
        val now = System.currentTimeMillis()
        val trimmedWord = word.trim()
        val trimmedShortcut = shortcut.trim().lowercase(Locale.ROOT)
        // Folder bisa berupa jalur subfolder "pwd/Nama" saat entri baru dibuat di dalam subfolder.
        val requestedSubfolder = splitSubfolderPath(folder)
        val normalizedFolder = requestedSubfolder?.first ?: normalizeFolderPath(folder)
        val cleanEmail = email.trim()
        val cleanSite = normalizeWebsiteDomain(website)
        dataStore.edit { prefs ->
            val current = parseDictionaryList(prefs[Keys.DICTIONARY_JSON])
            val existing = existingId?.let { id -> current.firstOrNull { it.id == id && !it.deleted } }
            val id = existingId ?: UUID.randomUUID().toString().take(12)
            // Folder entri yang sudah ada tetap sama saat diedit.
            val targetFolder = existing?.let { normalizeFolderPath(it.folder) } ?: normalizedFolder
            require(targetFolder != FOLDER_SAMPAH) { KeyboardApp.getString(R.string.err_trashed_restore_first) }
            val isA2f = targetFolder == FOLDER_A2F
            val isFrasa = targetFolder == FOLDER_PHRS
            // Subfolder hanya ditentukan saat entri baru dibuat; entri yang sudah ada tetap di subfolder-nya.
            val requestedTargetSubfolder = if (existing != null) existing.subfolder
                else if (targetFolder in SUBFOLDER_PARENTS) requestedSubfolder?.second.orEmpty() else ""

            val wordStored: String
            var cipher = ""
            if (isFrasa) {
                // Judul = kata pertama frasa (tetap) + label opsional. Frasa hanya disimpan terenkripsi.
                val label = trimmedWord.replace('\n', ' ').trim()
                if (existing == null) {
                    val phrase = Bip39.normalizePhrase(frasaPhrase.orEmpty())
                    require(Bip39.isValidPhrase(phrase)) { KeyboardApp.getString(R.string.err_phrase_min, Bip39.MIN_PHRASE_WORDS) }
                    val first = Bip39.firstWord(phrase)
                    wordStored = if (label.isEmpty()) first else "$first\n$label"
                    cipher = SecretVault.encryptSecret(phrase)
                    val dupKey = frasaPhraseKey(phrase)
                    require(current.none { other ->
                        other.id != id && !other.deleted && normalizeFolderPath(other.folder) == FOLDER_PHRS &&
                            frasaPhraseOf(other)?.let { frasaPhraseKey(it) } == dupKey
                    }) { KeyboardApp.getString(R.string.err_phrase_exists) }
                } else {
                    // Frasa dan kata pertama terkunci; hanya label yang bisa diubah.
                    require(frasaPhrase == null) { KeyboardApp.getString(R.string.err_phrase_locked) }
                    require(existing.secretCipher.isNotBlank()) { KeyboardApp.getString(R.string.phrase_unreadable) }
                    wordStored = existing.word.substringBefore('\n').let { first ->
                        if (label.isEmpty()) first else "$first\n$label"
                    }
                    cipher = existing.secretCipher
                }
            } else if (isA2f) {
                val existingEmail = existing?.word?.split('\n')?.getOrElse(0) { "" }?.trim().orEmpty()
                val existingSite = existing?.word?.split('\n')?.getOrElse(1) { "" }?.let(::normalizeWebsiteDomain).orEmpty()
                val cleanUsername = username.trim()
                val cleanIdentity = identity.trim().ifEmpty { note.trim() }
                if (cleanEmail.isNotEmpty() && (existing == null || cleanEmail != existingEmail)) {
                    require(EMAIL_REGEX.matches(cleanEmail)) { KeyboardApp.getString(R.string.err_a2f_email_required) }
                }
                if (website.isNotBlank()) {
                    require(cleanSite.isNotBlank()) { KeyboardApp.getString(R.string.err_a2f_site_required) }
                }
                val finalSite = when {
                    clearWebsite && website.isBlank() -> ""
                    website.isNotBlank() -> cleanSite
                    else -> existingSite
                }
                cipher = when {
                    restoredSecretCipher != null -> {
                        require(restoredSecretCipher.isNotBlank() && SecretVault.decryptOrNull(restoredSecretCipher) != null) {
                            KeyboardApp.getString(R.string.err_a2f_seed_invalid)
                        }
                        restoredSecretCipher
                    }
                    secretCipher != null -> {
                        require(secretCipher.isNotBlank() && SecretVault.decryptOrNull(secretCipher) != null) {
                            KeyboardApp.getString(R.string.err_a2f_seed_invalid)
                        }
                        secretCipher
                    }
                    clearSecret -> ""
                    else -> existing?.secretCipher.orEmpty()
                }
                val nextPasskeyId = when {
                    restoredPasskeyId != null -> restoredPasskeyId.trim()
                    clearPasskey -> ""
                    else -> existing?.passkeyId.orEmpty()
                }
                val hasAnyContent = cleanEmail.isNotEmpty() || finalSite.isNotEmpty() ||
                    cipher.isNotEmpty() || nextPasskeyId.isNotEmpty() ||
                    cleanUsername.isNotEmpty() || cleanIdentity.isNotEmpty()
                require(hasAnyContent) { KeyboardApp.getString(R.string.err_word_required) }
                wordStored = if (finalSite.isNotEmpty()) "$cleanEmail\n$finalSite" else cleanEmail
            } else if (isEncryptedValueFolder(targetFolder) &&
                (existing == null || targetFolder in OPEN_FIELD_FOLDERS)
            ) {
                // Semua folder selain snip terenkripsi: nilai di secretCipher, word label samaran.
                if (targetFolder == FOLDER_ENV &&
                    (existing == null || secretValueOf(existing)?.trim() != trimmedWord)
                ) {
                    require(trimmedWord.codePointCount(0, trimmedWord.length) >= MIN_ENV_CHARS) {
                        KeyboardApp.getString(R.string.err_env_min, MIN_ENV_CHARS)
                    }
                }
                if (targetFolder == FOLDER_KATA_SANDI && existing == null) {
                    require(trimmedWord.codePointCount(0, trimmedWord.length) >= MIN_KATA_SANDI_CHARS) {
                        KeyboardApp.getString(R.string.err_password_min, MIN_KATA_SANDI_CHARS)
                    }
                }
                wordStored = envMaskedWord(trimmedWord)
                // Nilai tak berubah memakai cipher lama agar tidak ada churn enkripsi;
                // entri legacy plaintext (cipher kosong) tetap dienkripsi di sini.
                val existingCipher = existing?.secretCipher.orEmpty()
                cipher = if (existingCipher.isNotBlank() &&
                    SecretVault.decryptSecretOrNull(existingCipher)?.trim() == trimmedWord
                ) existingCipher else SecretVault.encryptSecret(trimmedWord)
            } else if (existing != null && isEncryptedValueFolder(targetFolder)) {
                wordStored = existing.word
                cipher = existing.secretCipher
            } else if (existing != null && normalizeFolderPath(existing.folder) !in OPEN_FIELD_FOLDERS) {
                // Entri tersimpan terkunci.
                wordStored = existing.word
            } else {
                // snip: awalan web (https://www., https://, www.) dibuang saat disimpan.
                wordStored = if (targetFolder == FOLDER_BALASAN_CEPAT) {
                    stripWebPrefix(trimmedWord)
                } else {
                    trimmedWord
                }
                require(wordStored.isNotEmpty()) { KeyboardApp.getString(R.string.err_word_required) }
                if (targetFolder == FOLDER_BALASAN_CEPAT &&
                    (existing == null || normalizeFolderPath(existing.folder) != FOLDER_BALASAN_CEPAT || wordStored != existing.word)
                ) {
                    require(wordStored.codePointCount(0, wordStored.length) >= MIN_BALASAN_CEPAT_CHARS) {
                        KeyboardApp.getString(R.string.err_snip_min, MIN_BALASAN_CEPAT_CHARS)
                    }
                }
                if (targetFolder == FOLDER_KATA_SANDI && existing == null) {
                    require(wordStored.codePointCount(0, wordStored.length) >= MIN_KATA_SANDI_CHARS) {
                        KeyboardApp.getString(R.string.err_password_min, MIN_KATA_SANDI_CHARS)
                    }
                }
                if (targetFolder == FOLDER_ENV && existing == null) {
                    require(wordStored.codePointCount(0, wordStored.length) >= MIN_ENV_CHARS) {
                        KeyboardApp.getString(R.string.err_env_min, MIN_ENV_CHARS)
                    }
                }
            }

            val targetSubfolder = requestedTargetSubfolder

            // Entri mfa lain dengan email + domain utama yang sama digabung otomatis
            // saat disimpan (kolom saling melengkapi, yang sudah terisi tidak ditimpa),
            // bukan ditolak sebagai duplikat. Email tanpa peduli huruf; website
            // disamakan ke domain utama (subdomain = domain utama).
            val a2fMergeTargets = if (isA2f) {
                val finalEmail = wordStored.substringBefore('\n').trim()
                val finalSite = normalizeWebsiteDomain(wordStored.split('\n').getOrElse(1) { "" })
                if (finalEmail.isEmpty() || finalSite.isEmpty()) {
                    emptyList()
                } else {
                    current.filter { other ->
                        other.id != id && !other.deleted &&
                            normalizeFolderPath(other.folder) == FOLDER_A2F &&
                            other.word.substringBefore('\n').trim()
                                .equals(finalEmail, ignoreCase = true) &&
                            normalizeWebsiteDomain(
                                other.word.split('\n').getOrElse(1) { "" }
                            ) == finalSite
                    }.sortedByDescending { it.updatedAtMillis }
                }
            } else {
                emptyList()
            }

            // Filter duplikat: entri baru (atau kata yang diubah) tidak boleh sama dengan entri aktif.
            // Frasa dicek lewat isi frasa di blok di atas, bukan judulnya; entri totp belum komplit tanpa email/website dilewati.
            val valueChanged = existing == null || if (isEncryptedValueFolder(targetFolder)) {
                secretValueOf(existing)?.trim() != trimmedWord
            } else wordStored != existing.word
            if (!isFrasa && a2fMergeTargets.isEmpty() &&
                (!isA2f || wordStored.isNotBlank()) && valueChanged
            ) {
                val dupKey = if (isEncryptedValueFolder(targetFolder)) {
                    duplicateKey(trimmedWord, targetFolder)
                } else duplicateKey(wordStored, targetFolder)
                require(current.none { other ->
                    other.id != id && !other.deleted &&
                        normalizeFolderPath(other.folder) == targetFolder &&
                        duplicateKey(
                            if (isEncryptedValueEntry(other)) {
                                secretValueOf(other).orEmpty()
                            } else other.word,
                            other.folder
                        ) == dupKey
                }) { KeyboardApp.getString(R.string.err_entry_exists) }
            }

            val automatic = isShortcutLockedFolder(targetFolder)
            val finalShortcut = if (automatic) autoShortcut(targetFolder, wordStored) else trimmedShortcut
            val hasA2fSite = isA2f && wordStored.split('\n').getOrElse(1) { "" }.isNotBlank()
            if (hasA2fSite) require(finalShortcut.isNotEmpty()) { KeyboardApp.getString(R.string.err_a2f_shortcut_from_site) }
            val existingSiteForHistory = if (isA2f) {
                existing?.word?.split('\n')?.getOrElse(1) { "" }?.let(::normalizeWebsiteDomain).orEmpty()
            } else ""
            val finalSiteForHistory = if (isA2f) {
                wordStored.split('\n').getOrElse(1) { "" }.let(::normalizeWebsiteDomain)
            } else ""
            val nextWebsiteHistory = if (isA2f) {
                val oldSiteToArchive = existingSiteForHistory.takeIf { it.isNotEmpty() && it != finalSiteForHistory }
                updateWebsiteHistory(
                    existing = existing?.websiteHistory.orEmpty(),
                    archivedWebsite = oldSiteToArchive,
                    activeWebsite = finalSiteForHistory,
                    savedAtMillis = now
                )
            } else emptyList()
            val nextTotpHistory = if (isA2f) {
                val existingCipher = existing?.secretCipher.orEmpty()
                val existingPlain = existingCipher.takeIf { it.isNotBlank() }?.let { SecretVault.decryptOrNull(it) }
                val nextPlain = cipher.takeIf { it.isNotBlank() }?.let { SecretVault.decryptOrNull(it) }
                val cipherChanged = existingCipher.isNotBlank() && (
                    if (existingPlain != null && nextPlain != null) existingPlain != nextPlain
                    else existingCipher != cipher
                )
                updateTotpHistory(
                    existing = existing?.totpHistory.orEmpty(),
                    archivedCipher = existingCipher.takeIf { cipherChanged },
                    activeCipher = cipher,
                    savedAtMillis = now
                )
            } else emptyList()
            val finalPasskeyId = if (isA2f) {
                when {
                    restoredPasskeyId != null -> restoredPasskeyId.trim()
                    clearPasskey -> ""
                    else -> existing?.passkeyId.orEmpty()
                }
            } else existing?.passkeyId.orEmpty()
            val passkeyRecords = if (isA2f) parsePasskeyList(prefs[Keys.PASSKEYS_JSON]).toMutableList() else mutableListOf()
            val nextPasskeyHistory = if (isA2f) {
                val existingPasskeyId = existing?.passkeyId.orEmpty()
                val archivedPasskey = existingPasskeyId.takeIf { it.isNotBlank() && it != finalPasskeyId }?.let { oldId ->
                    val rec = passkeyRecords.firstOrNull { it.credentialId == oldId }
                    PasskeyHistoryItem(
                        credentialId = oldId,
                        rpId = rec?.rpId?.ifBlank { existingSiteForHistory } ?: existingSiteForHistory,
                        userName = rec?.userName?.ifBlank { existing?.word?.split('\n')?.getOrElse(0) { "" }?.trim().orEmpty() }
                            ?: existing?.word?.split('\n')?.getOrElse(0) { "" }?.trim().orEmpty(),
                        savedAtMillis = now
                    )
                }
                updatePasskeyHistory(
                    existing = existing?.passkeyHistory.orEmpty(),
                    archivedItem = archivedPasskey,
                    activeCredentialId = finalPasskeyId
                )
            } else emptyList()
            val nextEnvHistory = if (targetFolder == FOLDER_ENV) {
                // Plain baru adalah trimmedWord; cipher lama diarsipkan hanya bila
                // nilainya berbeda (termasuk tidak terbaca, agar tidak hilang).
                val existingCipher = existing?.secretCipher.orEmpty()
                val existingPlain = existingCipher.takeIf { it.isNotBlank() }
                    ?.let { SecretVault.decryptSecretOrNull(it) }
                updateEnvHistory(
                    existing = existing?.envHistory.orEmpty(),
                    archivedCipher = existingCipher.takeIf {
                        it.isNotBlank() && existingPlain?.trim() != trimmedWord
                    },
                    activeCipher = cipher,
                    savedAtMillis = now
                )
            } else existing?.envHistory.orEmpty()
            val finalNote = if (isA2f) "" else note.trim()
            val finalUsername = if (isA2f) username.trim() else ""
            val finalIdentity = if (isA2f) identity.trim() else ""
            val entry = PersonalDictionaryEntry(
                id = id,
                word = wordStored,
                shortcut = finalShortcut,
                folder = targetFolder,
                language = language,
                updatedAtMillis = now,
                deleted = false,
                secretCipher = if (isA2f || isFrasa || isEncryptedValueFolder(targetFolder)) cipher else "",
                trashedFrom = "",
                subfolder = targetSubfolder,
                note = finalNote,
                passkeyId = finalPasskeyId,
                username = finalUsername,
                identity = finalIdentity,
                websiteHistory = nextWebsiteHistory,
                totpHistory = nextTotpHistory,
                passkeyHistory = nextPasskeyHistory,
                envHistory = nextEnvHistory
            )
            // Gabung entri mfa ber-email+domain sama ke entri yang disimpan ini;
            // entri yang digabung menjadi tombstone agar cadangan tidak mengembalikannya.
            val mergedEntry = if (a2fMergeTargets.isEmpty()) {
                entry
            } else {
                mergeA2fEntries(
                    survivor = entry,
                    targets = a2fMergeTargets,
                    passkeyRecords = passkeyRecords,
                    clearSecret = clearSecret && restoredSecretCipher == null && secretCipher == null,
                    clearPasskey = clearPasskey && restoredPasskeyId == null,
                    nowMillis = now
                )
            }
            mergedA2fCount = a2fMergeTargets.size
            val a2fMergeTargetIds = a2fMergeTargets.mapTo(HashSet()) { it.id }
            val updatedList = current.filterNot { it.id == id || it.id in a2fMergeTargetIds } +
                mergedEntry +
                a2fMergeTargets.map { target ->
                    PersonalDictionaryEntry(
                        id = target.id,
                        folder = FOLDER_SAMPAH,
                        updatedAtMillis = now,
                        deleted = true
                    )
                }
            prefs[Keys.DICTIONARY_JSON] = dictListAdapter.toJson(updatedList)
            if (isA2f && passkeyRecords.isNotEmpty()) {
                val mergedPasskeyId = mergedEntry.passkeyId
                var passkeysChanged = false
                for (index in passkeyRecords.indices) {
                    val record = passkeyRecords[index]
                    val isActivePasskey = mergedPasskeyId.isNotEmpty() && record.credentialId == mergedPasskeyId
                    val linkedByLegacyEntry = mergedPasskeyId.isNotEmpty() && existing != null &&
                        record.entryId == id && record.credentialId == existing.passkeyId
                    // Passkey riwayat dari entri yang digabung tetap tertaut ke entri hasil gabungan.
                    val isMergedHistoryPasskey = record.entryId in a2fMergeTargetIds &&
                        mergedEntry.passkeyHistory.any { it.credentialId == record.credentialId }
                    if (!isActivePasskey && !linkedByLegacyEntry && !isMergedHistoryPasskey) continue
                    if (isMergedHistoryPasskey && !isActivePasskey && !linkedByLegacyEntry) {
                        if (record.entryId != id) {
                            passkeyRecords[index] = record.copy(entryId = id, updatedAtMillis = now)
                            passkeysChanged = true
                        }
                        continue
                    }
                    // rpId, credentialId, dan userHandle wajib tetap utuh agar verifikasi WebAuthn tidak rusak.
                    val nextUserName = if (cleanEmail.isNotEmpty()) cleanEmail else record.userName
                    val nextDisplayName = if (
                        cleanEmail.isNotEmpty() && (
                            record.userDisplayName.isBlank() ||
                                record.userDisplayName.equals(record.userName, ignoreCase = true)
                            )
                    ) cleanEmail else record.userDisplayName
                    val usedNames = passkeyRecords.filterIndexed { i, _ -> i != index }
                        .mapTo(HashSet()) { it.fileName }
                    val nextFileName = if (nextUserName != record.userName && nextUserName.isNotEmpty()) {
                        uniquePasskeyFileName(PasskeyNaming.entryFileName(nextUserName, record.rpId), usedNames)
                    } else record.fileName
                    if (record.userName != nextUserName ||
                        record.userDisplayName != nextDisplayName ||
                        record.fileName != nextFileName ||
                        record.entryId != id
                    ) {
                        passkeyRecords[index] = record.copy(
                            userName = nextUserName,
                            userDisplayName = nextDisplayName,
                            fileName = nextFileName,
                            entryId = id,
                            updatedAtMillis = now
                        )
                        passkeysChanged = true
                    }
                }
                if (passkeysChanged) {
                    prefs[Keys.PASSKEYS_JSON] = passkeyListAdapter.toJson(passkeyRecords)
                }
            }
            val folderNames = buildList {
                if (targetFolder.isNotEmpty()) add(targetFolder)
                if (targetSubfolder.isNotEmpty()) add(subfolderPath(targetFolder, targetSubfolder))
            }
            prefs[Keys.FOLDERS_JSON] = stringListAdapter.toJson(
                prependFoldersToStorage(
                    existingFolders = parseFolderList(prefs[Keys.FOLDERS_JSON]),
                    newFolderPaths = folderNames,
                    entries = updatedList
                )
            )
            prefs[Keys.PENDING_CHANGES] = true
        }
        return mergedA2fCount
    }

    /**
     * Simpan kata sandi hasil generator dalam satu tulis. Kata dilewati jika sudah ada persis di pwd, atau jika
     * huruf awalnya (tanpa membedakan besar/kecil) sudah ada di subfolder tujuan. Kata yang dilewati tidak disimpan.
     * Mengembalikan pasangan (jumlah tersimpan, jumlah dilewati). Jika ada kesalahan, tidak ada yang tersimpan.
     */
    suspend fun upsertGeneratedPasswords(
        words: List<String>,
        folder: String,
        language: String
    ): Pair<Int, Int> {
        val now = System.currentTimeMillis()
        val requestedSubfolder = splitSubfolderPath(folder)
        val targetFolder = requestedSubfolder?.first ?: normalizeFolderPath(folder)
        val targetSubfolder = requestedSubfolder?.second.orEmpty()
        // Harus jalur subfolder pwd penuh: folder utama pwd tidak boleh lolos hanya karena induknya pwd.
        require(acceptsGeneratedPasswords(folder)) { KeyboardApp.getString(R.string.err_generator_folder) }
        var saved = 0
        var skipped = 0
        dataStore.edit { prefs ->
            val current = parseDictionaryList(prefs[Keys.DICTIONARY_JSON])
            val existingFolders = parseFolderList(prefs[Keys.FOLDERS_JSON])
            val requestedPath = subfolderPath(targetFolder, targetSubfolder)
            val canonicalSubfolder = normalizeOrderedFolders(existingFolders, current)
                .firstOrNull { it.equals(requestedPath, ignoreCase = true) }
                ?.let { splitSubfolderPath(it)?.second }
                ?: targetSubfolder
            // Kunci duplikat dihitung sama seperti upsertDictionaryEntry: entri aktif di luar tmp.
            val seen = current
                .filter { !it.deleted && normalizeFolderPath(it.folder) != FOLDER_SAMPAH }
                .mapTo(HashSet()) { duplicateKey(secretValueOf(it) ?: it.word, it.folder) }
            // Huruf awal yang sudah ada di subfolder tujuan. Satu huruf hanya boleh satu kata sandi per subfolder.
            val usedLetters = current
                .filter {
                    !it.deleted &&
                        normalizeFolderPath(it.folder) == targetFolder &&
                        it.subfolder.equals(canonicalSubfolder, ignoreCase = true)
                }
                .mapNotNullTo(HashSet()) { it.word.trim().firstOrNull()?.lowercaseChar() }
            val fresh = mutableListOf<PersonalDictionaryEntry>()
            for (raw in words) {
                val word = raw.trim()
                require(word.isNotEmpty()) { KeyboardApp.getString(R.string.err_word_required) }
                if (targetFolder == FOLDER_KATA_SANDI) {
                    require(word.codePointCount(0, word.length) >= MIN_KATA_SANDI_CHARS) {
                        KeyboardApp.getString(R.string.err_password_min, MIN_KATA_SANDI_CHARS)
                    }
                }
                val letter = word.first().lowercaseChar()
                if (letter in usedLetters || !seen.add(duplicateKey(word, targetFolder))) {
                    skipped++
                    continue
                }
                usedLetters += letter
                fresh += PersonalDictionaryEntry(
                    id = UUID.randomUUID().toString().take(12),
                    word = envMaskedWord(word),
                    // Pwd memakai pintasan otomatis (pwd + huruf awal); folder lain tidak punya pintasan wajib.
                    shortcut = if (isShortcutLockedFolder(targetFolder)) autoShortcut(targetFolder, word) else "",
                    folder = targetFolder,
                    language = language,
                    updatedAtMillis = now,
                    deleted = false,
                    secretCipher = SecretVault.encryptSecret(word),
                    trashedFrom = "",
                    subfolder = canonicalSubfolder
                )
            }
            if (fresh.isNotEmpty()) {
                val updatedList = current + fresh
                prefs[Keys.DICTIONARY_JSON] = dictListAdapter.toJson(updatedList)
                val folderNames = buildList {
                    add(targetFolder)
                    if (canonicalSubfolder.isNotEmpty()) add(subfolderPath(targetFolder, canonicalSubfolder))
                }
                prefs[Keys.FOLDERS_JSON] = stringListAdapter.toJson(
                    prependFoldersToStorage(
                        existingFolders = existingFolders,
                        newFolderPaths = folderNames,
                        entries = updatedList
                    )
                )
                prefs[Keys.PENDING_CHANGES] = true
                saved = fresh.size
            }
        }
        return saved to skipped
    }

    /**
     * Sekali klik tanpa dialog: membuat 26 kata sandi A-Z untuk setiap panjang belum lengkap
     * secara berurutan (12, 24) ke subfolder permanen pwd/12, pwd/24.
     */
    suspend fun generateAllLengthPasswordBatches(language: String = "id-ID"): Pair<Int, Int> {
        val now = System.currentTimeMillis()
        var saved = 0
        var skipped = 0
        dataStore.edit { prefs ->
            val current = parseDictionaryList(prefs[Keys.DICTIONARY_JSON])
            val existingFolders = parseFolderList(prefs[Keys.FOLDERS_JSON])
            val completed = completedGeneratorLengths(current)
            val seen = current
                .filter { !it.deleted && normalizeFolderPath(it.folder) != FOLDER_SAMPAH }
                .mapTo(HashSet()) { duplicateKey(secretValueOf(it) ?: it.word, it.folder) }
            val fresh = mutableListOf<PersonalDictionaryEntry>()
            val targetFolders = mutableListOf(FOLDER_KATA_SANDI)
            for (length in PasswordGenerator.LENGTH_OPTIONS) {
                val targetSubfolder = length.toString()
                val targetPath = generatorSubfolderPath(length)
                targetFolders += targetPath
                if (length in completed) continue
                val usedLetters = current
                    .filter {
                        !it.deleted &&
                            normalizeFolderPath(it.folder) == FOLDER_KATA_SANDI &&
                            it.subfolder.equals(targetSubfolder, ignoreCase = true)
                    }
                    .mapNotNullTo(HashSet()) { it.word.trim().firstOrNull()?.lowercaseChar() }
                for (raw in PasswordGenerator.generateBulk(length)) {
                    val word = raw.trim()
                    val letter = word.first().lowercaseChar()
                    if (letter in usedLetters || !seen.add(duplicateKey(word, FOLDER_KATA_SANDI))) {
                        skipped++
                        continue
                    }
                    usedLetters += letter
                    fresh += PersonalDictionaryEntry(
                        id = UUID.randomUUID().toString().take(12),
                        word = word,
                        shortcut = autoShortcut(FOLDER_KATA_SANDI, word),
                        folder = FOLDER_KATA_SANDI,
                        language = language,
                        updatedAtMillis = now,
                        deleted = false,
                        secretCipher = "",
                        trashedFrom = "",
                        subfolder = targetSubfolder
                    )
                }
            }
            val updatedList = current + fresh
            val updatedFolders = normalizeOrderedFolders(existingFolders + targetFolders, updatedList)
            if (fresh.isNotEmpty() || updatedFolders != existingFolders) {
                prefs[Keys.DICTIONARY_JSON] = dictListAdapter.toJson(updatedList)
                prefs[Keys.FOLDERS_JSON] = stringListAdapter.toJson(updatedFolders)
                prefs[Keys.PENDING_CHANGES] = true
                saved = fresh.size
            }
        }
        return saved to skipped
    }

    /**
     * Timpa scope berkas backup otomatis snip (teks polos) ke data lokal saat
     * sync berubah di luar aplikasi: hanya subfolder scope berkas yang
     * ditimpa, root/subfolder lain dan folder lain utuh. Berkas kosong
     * ber-scope eksplisit mengosongkan scope itu.
     */
    suspend fun mergeSnipBackup(rows: List<SnipTransfer.SnipRow>, language: String = "id-ID", scopeSubfolder: String = "") {
        if (rows.isEmpty() && scopeSubfolder.isBlank()) return
        val now = System.currentTimeMillis()
        dataStore.edit { prefs ->
            val current = parseDictionaryList(prefs[Keys.DICTIONARY_JSON])
            val merged = SnipTransfer.overwrite(current, rows, now, language, scopeSubfolder) {
                UUID.randomUUID().toString().take(12)
            }
            if (merged != current) {
                val existingFolders = parseFolderList(prefs[Keys.FOLDERS_JSON])
                val newFolders = buildList {
                    add(FOLDER_BALASAN_CEPAT)
                    merged.filter { isSnipEntry(it) && it.subfolder.isNotEmpty() }
                        .forEach { add(subfolderPath(FOLDER_BALASAN_CEPAT, it.subfolder)) }
                }
                prefs[Keys.DICTIONARY_JSON] = dictListAdapter.toJson(merged)
                prefs[Keys.FOLDERS_JSON] = stringListAdapter.toJson(
                    prependFoldersToStorage(existingFolders, newFolders, merged)
                )
                prefs[Keys.PENDING_CHANGES] = true
            }
        }
    }

    private fun uniquePasskeyFileName(baseName: String, usedNames: Set<String>): String {
        var fileName = baseName
        var suffix = 2
        while (fileName in usedNames) {
            fileName = baseName.removeSuffix(".passkey.pgp") + "-$suffix.passkey.pgp"
            suffix++
        }
        return fileName
    }

    private fun parsePasskeyList(raw: String?): List<PasskeyRecord> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { passkeyListAdapter.fromJson(raw) }.getOrNull().orEmpty()
            .filter { it.credentialId.isNotBlank() }
    }

    suspend fun getPasskeys(): List<PasskeyRecord> = withContext(Dispatchers.IO) {
        dataStore.data.map { parsePasskeyList(it[Keys.PASSKEYS_JSON]) }.first()
    }

    /**
     * Simpan passkey baru/hasil migrasi. Kunci privat PKCS#8 base64url dienkripsi
     * perangkat sebelum disimpan, tidak pernah polos. Otomatis ditautkan ke entri
     * totp dengan email+domain yang sama; entri baru dibuat bila belum ada.
     * Bersifat idempoten agar pemanggilan berulang tidak memicu tulis ulang DataStore.
     */
    suspend fun savePasskey(
        credentialId: String,
        rpId: String,
        userName: String,
        userDisplayName: String,
        userHandle: String,
        privateKeyPkcs8B64Url: String,
        signCount: Long = 0L,
        language: String = "id-ID",
        markPendingChanges: Boolean = true
    ): PasskeyRecord = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val email = userName.trim()
        val domain = normalizeWebsiteDomain(rpId).ifEmpty { rpId.trim().lowercase(Locale.ROOT) }
        val rpIdNorm = rpId.trim().lowercase(Locale.ROOT)
        val displayNorm = userDisplayName.ifBlank { email }
        var saved: PasskeyRecord? = null
        dataStore.edit { prefs ->
            val entries = parseDictionaryList(prefs[Keys.DICTIONARY_JSON]).toMutableList()
            val records = parsePasskeyList(prefs[Keys.PASSKEYS_JSON]).toMutableList()
            val existingRecord = records.firstOrNull { it.credentialId == credentialId }
            var entry = PasskeyNaming.findMatchingEntry(entries, email, domain)
                ?: entries.firstOrNull { it.passkeyId == credentialId && !it.deleted }
            var entriesChanged = false
            if (entry == null) {
                val word = "\n$domain"
                entry = PersonalDictionaryEntry(
                    id = UUID.randomUUID().toString().take(12),
                    word = word,
                    username = email,
                    shortcut = autoShortcut(FOLDER_A2F, word),
                    folder = FOLDER_A2F,
                    language = language,
                    updatedAtMillis = now
                )
                entries += entry
                entriesChanged = true
            }
            // Maksimal 3 passkey aktif bersamaan (mis. WhatsApp + Meta);
            // yang meluber paling lama masuk riwayat, bukan hilang.
            val (activeIds, overflowIds) = addActivePasskeys(activePasskeyIds(entry), listOf(credentialId))
            val linked = if (activePasskeyIds(entry) == activeIds && entry.passkeyId == credentialId) {
                entry
            } else {
                entriesChanged = true
                var history = entry.passkeyHistory
                for (oldId in overflowIds) {
                    val oldRec = records.firstOrNull { it.credentialId == oldId }
                    history = updatePasskeyHistory(
                        existing = history,
                        archivedItem = PasskeyHistoryItem(
                            credentialId = oldId,
                            rpId = oldRec?.rpId.orEmpty(),
                            userName = oldRec?.userName.orEmpty(),
                            savedAtMillis = now
                        ),
                        activeCredentialId = ""
                    )
                }
                entry.copy(
                    passkeyId = credentialId,
                    passkeyIds = activeIds,
                    passkeyHistory = history.filter { it.credentialId !in activeIds },
                    updatedAtMillis = now
                )
            }
            if (entriesChanged) {
                val entryIndex = entries.indexOfFirst { it.id == entry.id }
                if (entryIndex >= 0) entries[entryIndex] = linked else entries += linked
            }
            val existingKeyMatches = existingRecord != null &&
                SecretVault.decryptSecretOrNull(existingRecord.privateKeyCipher) == privateKeyPkcs8B64Url
            val cipher = if (existingKeyMatches) {
                existingRecord!!.privateKeyCipher
            } else {
                SecretVault.encryptSecret(privateKeyPkcs8B64Url)
            }
            val nextSignCount = maxOf(existingRecord?.signCount ?: 0L, signCount)
            val baseName = PasskeyNaming.entryFileName(email, domain)
            val usedNames = records
                .filter { it.credentialId != credentialId }
                .mapTo(HashSet()) { it.fileName }
            val fileName = existingRecord?.fileName?.takeIf { it.isNotBlank() && it !in usedNames }
                ?: uniquePasskeyFileName(baseName, usedNames)
            val unchangedRecord = existingRecord != null &&
                existingRecord.rpId == rpIdNorm &&
                existingRecord.userName == email &&
                existingRecord.userDisplayName == displayNorm &&
                existingRecord.userHandle == userHandle &&
                existingRecord.privateKeyCipher == cipher &&
                existingRecord.signCount == nextSignCount &&
                existingRecord.entryId == linked.id &&
                existingRecord.fileName == fileName
            val record = if (unchangedRecord) {
                existingRecord!!
            } else {
                PasskeyRecord(
                    credentialId = credentialId,
                    rpId = rpIdNorm,
                    userName = email,
                    userDisplayName = displayNorm,
                    userHandle = userHandle,
                    privateKeyCipher = cipher,
                    signCount = nextSignCount,
                    entryId = linked.id,
                    fileName = fileName,
                    updatedAtMillis = now
                )
            }
            saved = record
            if (entriesChanged) {
                prefs[Keys.DICTIONARY_JSON] = dictListAdapter.toJson(entries)
                prefs[Keys.FOLDERS_JSON] = stringListAdapter.toJson(
                    prependFoldersToStorage(parseFolderList(prefs[Keys.FOLDERS_JSON]), listOf(FOLDER_A2F), entries)
                )
            }
            if (!unchangedRecord) {
                records.removeAll { it.credentialId == credentialId }
                records += record
                prefs[Keys.PASSKEYS_JSON] = passkeyListAdapter.toJson(records)
            }
            if (markPendingChanges && (entriesChanged || !unchangedRecord)) {
                prefs[Keys.PENDING_CHANGES] = true
            }
        }
        requireNotNull(saved)
    }

    /**
     * Gabungkan passkey dari berkas cadangan dalam SATU tulis atomik.
     * Tidak memicu tulis ulang DataStore atau PENDING_CHANGES bila semua passkey sudah sama.
     */
    internal suspend fun mergePasskeysFromBackup(
        remotePasskeys: List<PortablePasskey>,
        language: String = "id-ID"
    ): Boolean = withContext(Dispatchers.IO) {
        if (remotePasskeys.isEmpty()) return@withContext false
        val now = System.currentTimeMillis()
        var changed = false
        dataStore.edit { prefs ->
            val entries = parseDictionaryList(prefs[Keys.DICTIONARY_JSON]).toMutableList()
            val records = parsePasskeyList(prefs[Keys.PASSKEYS_JSON]).toMutableList()
            var entriesChanged = false
            var recordsChanged = false
            for (passkey in remotePasskeys) {
                val credentialId = passkey.credentialId
                if (credentialId.isBlank()) continue
                val email = passkey.userName.trim()
                val rpIdNorm = passkey.rpId.trim().lowercase(Locale.ROOT)
                val domain = normalizeWebsiteDomain(passkey.rpId).ifEmpty { rpIdNorm }
                val displayNorm = passkey.userDisplayName.ifBlank { email }
                val existingRecord = records.firstOrNull { it.credentialId == credentialId }
                val historyOwner = entries.firstOrNull { candidate ->
                    !candidate.deleted &&
                        candidate.passkeyId != credentialId &&
                        candidate.passkeyHistory.any { it.credentialId == credentialId }
                }
                val linked: PersonalDictionaryEntry = if (historyOwner != null) {
                    // Passkey ini sengaja dilepas ke riwayat; pertahankan rekaman kriptografinya tanpa memasang ulang.
                    historyOwner
                } else {
                    var entry = PasskeyNaming.findMatchingEntry(entries, email, domain)
                        ?: entries.firstOrNull { it.passkeyId == credentialId && !it.deleted }
                    if (entry == null) {
                        val word = "\n$domain"
                        entry = PersonalDictionaryEntry(
                            id = UUID.randomUUID().toString().take(12),
                            word = word,
                            username = email,
                            shortcut = autoShortcut(FOLDER_A2F, word),
                            folder = FOLDER_A2F,
                            language = language,
                            updatedAtMillis = now
                        )
                        entries += entry
                        entriesChanged = true
                    }
                    val updatedEntry = when {
                        entry.passkeyId == credentialId -> entry
                        entry.passkeyId.isBlank() || passkey.updatedAtMillis > entry.updatedAtMillis -> {
                            entriesChanged = true
                            val archivedOld = entry.passkeyId.takeIf { it.isNotBlank() }?.let { oldId ->
                                val oldRec = records.firstOrNull { it.credentialId == oldId }
                                PasskeyHistoryItem(
                                    credentialId = oldId,
                                    rpId = oldRec?.rpId?.ifBlank { domain } ?: domain,
                                    userName = oldRec?.userName?.ifBlank { email } ?: email,
                                    savedAtMillis = now
                                )
                            }
                            entry.copy(
                                passkeyId = credentialId,
                                passkeyHistory = updatePasskeyHistory(
                                    existing = entry.passkeyHistory,
                                    archivedItem = archivedOld,
                                    activeCredentialId = credentialId
                                ),
                                updatedAtMillis = maxOf(entry.updatedAtMillis, passkey.updatedAtMillis.takeIf { it > 0L } ?: now)
                            )
                        }
                        else -> {
                            // Entri lokal lebih baru dan sudah punya passkey lain: simpan passkey cadangan ini di riwayat.
                            entriesChanged = true
                            entry.copy(
                                passkeyHistory = updatePasskeyHistory(
                                    existing = entry.passkeyHistory,
                                    archivedItem = PasskeyHistoryItem(
                                        credentialId = credentialId,
                                        rpId = rpIdNorm,
                                        userName = email,
                                        savedAtMillis = passkey.updatedAtMillis.takeIf { it > 0L } ?: now
                                    ),
                                    activeCredentialId = entry.passkeyId
                                )
                            )
                        }
                    }
                    if (updatedEntry !== entry) {
                        val idx = entries.indexOfFirst { it.id == entry.id }
                        if (idx >= 0) entries[idx] = updatedEntry else entries += updatedEntry
                    }
                    updatedEntry
                }
                val keepExisting = existingRecord?.takeIf { passkey.updatedAtMillis <= it.updatedAtMillis }
                val nextRpId = keepExisting?.rpId ?: rpIdNorm
                val nextUserName = keepExisting?.userName ?: email
                val nextDisplayName = keepExisting?.userDisplayName ?: displayNorm
                val nextSignCount = maxOf(existingRecord?.signCount ?: 0L, passkey.signCount)
                val nextUpdatedAt = keepExisting?.updatedAtMillis
                    ?: passkey.updatedAtMillis.takeIf { it > 0L } ?: now
                val usedNames = records.filter { it.credentialId != credentialId }.mapTo(HashSet()) { it.fileName }
                val nextFileName = keepExisting?.fileName?.takeIf { it.isNotBlank() && it !in usedNames }
                    ?: uniquePasskeyFileName(
                        if (keepExisting == null) {
                            passkey.fileName.ifBlank { PasskeyNaming.entryFileName(nextUserName, nextRpId) }
                        } else {
                            PasskeyNaming.entryFileName(nextUserName, nextRpId)
                        },
                        usedNames
                    )
                val validExistingCipher = existingRecord?.privateKeyCipher?.takeIf {
                    SecretVault.decryptSecretOrNull(it) == passkey.privateKeyPkcs8B64Url
                }
                if (existingRecord != null &&
                    validExistingCipher != null &&
                    existingRecord.rpId == nextRpId &&
                    existingRecord.userName == nextUserName &&
                    existingRecord.userDisplayName == nextDisplayName &&
                    existingRecord.userHandle == passkey.userHandle &&
                    existingRecord.signCount == nextSignCount &&
                    existingRecord.entryId == linked.id &&
                    existingRecord.fileName == nextFileName &&
                    existingRecord.updatedAtMillis == nextUpdatedAt
                ) {
                    continue
                }
                val cipher = validExistingCipher ?: SecretVault.encryptSecret(passkey.privateKeyPkcs8B64Url)
                val record = PasskeyRecord(
                    credentialId = credentialId,
                    rpId = nextRpId,
                    userName = nextUserName,
                    userDisplayName = nextDisplayName,
                    userHandle = passkey.userHandle,
                    privateKeyCipher = cipher,
                    signCount = nextSignCount,
                    entryId = linked.id,
                    fileName = nextFileName,
                    updatedAtMillis = nextUpdatedAt
                )
                records.removeAll { it.credentialId == credentialId }
                records += record
                recordsChanged = true
            }
            if (entriesChanged) {
                prefs[Keys.DICTIONARY_JSON] = dictListAdapter.toJson(entries)
                prefs[Keys.FOLDERS_JSON] = stringListAdapter.toJson(
                    prependFoldersToStorage(parseFolderList(prefs[Keys.FOLDERS_JSON]), listOf(FOLDER_A2F), entries)
                )
            }
            if (recordsChanged) {
                prefs[Keys.PASSKEYS_JSON] = passkeyListAdapter.toJson(records)
            }
            changed = entriesChanged || recordsChanged
        }
        changed
    }

    /** Naikkan signCount setelah assertion berhasil; mengembalikan nilai baru. */
    suspend fun bumpPasskeySignCount(credentialId: String): Long = withContext(Dispatchers.IO) {
        var next = 0L
        dataStore.edit { prefs ->
            val records = parsePasskeyList(prefs[Keys.PASSKEYS_JSON]).map { record ->
                if (record.credentialId == credentialId) {
                    next = record.signCount + 1
                    record.copy(signCount = next, updatedAtMillis = System.currentTimeMillis())
                } else record
            }
            prefs[Keys.PASSKEYS_JSON] = passkeyListAdapter.toJson(records)
            prefs[Keys.PENDING_CHANGES] = true
        }
        next
    }

    suspend fun createFolder(folderPath: String) {
        val normalized = normalizeFolderPath(folderPath)
        if (normalized.isEmpty()) return
        dataStore.edit { prefs ->
            val currentEntries = parseDictionaryList(prefs[Keys.DICTIONARY_JSON])
            val currentFolders = parseFolderList(prefs[Keys.FOLDERS_JSON])
            val updated = prependFoldersToStorage(
                existingFolders = currentFolders,
                newFolderPaths = listOf(normalized),
                entries = currentEntries
            )
            prefs[Keys.FOLDERS_JSON] = stringListAdapter.toJson(updated)
            prefs[Keys.PENDING_CHANGES] = true
        }
    }

    /** Buat subfolder manual (hanya di snip; folder pwd tidak menyediakan tambah subfolder). Nama yang sama (tanpa peduli huruf) tidak dibuat ulang. */
    suspend fun createSubfolder(parent: String, name: String) {
        val normParent = normalizeFolderPath(parent)
        if (normParent !in USER_SUBFOLDER_PARENTS) return
        val path = subfolderPath(normParent, name)
        if (path.isEmpty() || isPermanentGeneratorSubfolder(path)) return
        dataStore.edit { prefs ->
            val currentEntries = parseDictionaryList(prefs[Keys.DICTIONARY_JSON])
            val currentFolders = parseFolderList(prefs[Keys.FOLDERS_JSON])
            val exists = normalizeOrderedFolders(currentFolders, currentEntries).any { it.equals(path, ignoreCase = true) }
            if (exists) return@edit
            prefs[Keys.FOLDERS_JSON] = stringListAdapter.toJson(
                prependFoldersToStorage(
                    existingFolders = currentFolders,
                    newFolderPaths = listOf(path),
                    entries = currentEntries
                )
            )
            prefs[Keys.PENDING_CHANGES] = true
        }
    }

    /**
     * Pindahkan entri ke subfolder [targetPath] ("pwd/Nama"). Hanya entri aktif di folder utama yang sama yang pindah.
     * Mengembalikan jumlah entri yang pindah.
     */
    suspend fun moveEntriesToSubfolder(entryIds: Set<String>, targetPath: String): Int {
        // Target "pwd" atau "snip" (tanpa nama) = keluarkan entri dari subfolder ke folder utama.
        val (parent, name) = splitSubfolderPath(targetPath)
            ?: normalizeFolderPath(targetPath).takeIf { it in SUBFOLDER_PARENTS }?.let { it to "" }
            ?: return 0
        if (entryIds.isEmpty()) return 0
        val now = System.currentTimeMillis()
        var moved = 0
        dataStore.edit { prefs ->
            val current = parseDictionaryList(prefs[Keys.DICTIONARY_JSON])
            val updated = current.map { entry ->
                if (entry.id in entryIds && movableToSubfolder(entry, parent, name)) {
                    moved++
                    entry.copy(subfolder = name, updatedAtMillis = now)
                } else {
                    entry
                }
            }
            if (moved == 0) return@edit
            val folders = normalizeOrderedFolders(
                parseFolderList(prefs[Keys.FOLDERS_JSON]) + listOfNotNull(subfolderPath(parent, name).takeIf { it.isNotEmpty() }),
                updated
            )
            prefs[Keys.DICTIONARY_JSON] = dictListAdapter.toJson(updated)
            prefs[Keys.FOLDERS_JSON] = stringListAdapter.toJson(folders)
            prefs[Keys.PENDING_CHANGES] = true
        }
        return moved
    }

    /** Ganti nama subfolder "pwd/Lama" menjadi [newNameOrPath] (nama baru, atau "pwd/Nama baru"). Nama yang sama dengan folder lain di induk itu digabung. */
    private suspend fun renameSubfolder(parent: String, oldName: String, newNameOrPath: String) {
        val newName = subfolderNameFromInput(parent, newNameOrPath)
        if (newName.isEmpty() || newName == oldName) return
        val oldPath = subfolderPath(parent, oldName)
        val newPath = subfolderPath(parent, newName)
        if (isPermanentGeneratorSubfolder(oldPath) || isPermanentGeneratorSubfolder(newPath)) return
        val now = System.currentTimeMillis()
        dataStore.edit { prefs ->
            val currentEntries = parseDictionaryList(prefs[Keys.DICTIONARY_JSON])
            val currentFolders = normalizeOrderedFolders(
                explicitFolders = parseFolderList(prefs[Keys.FOLDERS_JSON]),
                entries = currentEntries
            )
            val updatedEntries = currentEntries.map { entry ->
                if (!entry.deleted && normalizeFolderPath(entry.folder) == parent &&
                    (entry.subfolder.equals(oldName, ignoreCase = true) ||
                        (entry.subfolder.equals(newName, ignoreCase = true) && entry.subfolder != newName))
                ) {
                    entry.copy(subfolder = newName, updatedAtMillis = now)
                } else {
                    entry
                }
            }
            val folderExists = currentFolders.any { it.equals(oldPath, ignoreCase = true) }
            if (!folderExists && updatedEntries == currentEntries) return@edit
            val renamedFolders = currentFolders.map { path ->
                if (path.equals(oldPath, ignoreCase = true) || path.equals(newPath, ignoreCase = true)) newPath else path
            }
            val finalFolders = normalizeOrderedFolders(renamedFolders, updatedEntries)
            prefs[Keys.DICTIONARY_JSON] = dictListAdapter.toJson(updatedEntries)
            prefs[Keys.FOLDERS_JSON] = stringListAdapter.toJson(finalFolders)
            prefs[Keys.PENDING_CHANGES] = true
        }
    }

    suspend fun renameFolder(oldPath: String, newNameOrPath: String) {
        splitSubfolderPath(oldPath)?.let { (parent, oldName) ->
            renameSubfolder(parent, oldName, newNameOrPath)
            return
        }
        val normOld = normalizeFolderPath(oldPath)
        if (normOld.isEmpty() || isPrimaryFolder(normOld)) return
        val normNew = normalizeFolderPath(newNameOrPath)
        if (normNew.isEmpty() || normNew == normOld || isPrimaryFolder(normNew)) return

        val now = System.currentTimeMillis()
        dataStore.edit { prefs ->
            val currentEntries = parseDictionaryList(prefs[Keys.DICTIONARY_JSON])
            val updatedEntries = currentEntries.map { entry ->
                val rewritten = rewriteFolderPrefix(entry.folder, normOld, normNew)
                if (rewritten != entry.folder) {
                    entry.copy(folder = rewritten, updatedAtMillis = now)
                } else {
                    entry
                }
            }
            val currentFolders = normalizeOrderedFolders(
                explicitFolders = parseFolderList(prefs[Keys.FOLDERS_JSON]),
                entries = currentEntries
            )
            val rewrittenFolders = currentFolders.map { path ->
                rewriteFolderPrefix(path, normOld, normNew)
            }
            val finalFolders = normalizeOrderedFolders(rewrittenFolders, updatedEntries)
            if (updatedEntries == currentEntries && finalFolders == currentFolders) return@edit
            prefs[Keys.DICTIONARY_JSON] = dictListAdapter.toJson(updatedEntries)
            prefs[Keys.FOLDERS_JSON] = stringListAdapter.toJson(finalFolders)
            prefs[Keys.PENDING_CHANGES] = true
        }
    }

    /**
     * Hapus otomatis semua entri di Sampah yang sudah [TRASH_AUTO_PURGE_MILLIS] sejak dipindah ke Sampah.
     * Waktu pindah = updatedAtMillis. Ditulis sebagai tombstone supaya cadangan tidak mengembalikannya.
     * Mengembalikan jumlah entri yang dihapus.
     */
    /** True jika pembersihan tombstone terakhir sudah lewat [TOMBSTONE_CLEANUP_INTERVAL_MILLIS] (atau belum pernah). */
    suspend fun isTombstoneCleanupDue(nowMillis: Long): Boolean =
        tombstoneCleanupDue(dataStore.data.first()[Keys.LAST_TOMBSTONE_CLEANUP_AT] ?: 0L, nowMillis)

    /**
     * Buang tombstone (deleted=true) yang sudah lebih dari 7 hari dari data lokal.
     * Hanya dipanggil oleh sync cadangan setelah berkas OpenPGP juga dibersihkan, supaya tidak ada yang kembali.
     * Mengembalikan jumlah tombstone yang dibuang.
     */
    suspend fun purgeExpiredTombstones(nowMillis: Long = System.currentTimeMillis()): Int {
        var removed = 0
        dataStore.edit { prefs ->
            val current = parseDictionaryList(prefs[Keys.DICTIONARY_JSON])
            val kept = current.filterNot { isTombstoneExpired(it, nowMillis) }
            removed = current.size - kept.size
            if (removed > 0) prefs[Keys.DICTIONARY_JSON] = dictListAdapter.toJson(kept)
            prefs[Keys.LAST_TOMBSTONE_CLEANUP_AT] = nowMillis
        }
        return removed
    }

    /** Tulis ulang entri env lama plaintext menjadi terenkripsi; dijalankan saat data dibaca/sync. */
    suspend fun migrateLegacyEnvEntries(): Int {
        var migrated = 0
        dataStore.edit { prefs ->
            val raw = prefs[Keys.DICTIONARY_JSON]
            val rawList = if (raw.isNullOrBlank()) emptyList() else {
                runCatching { dictListAdapter.fromJson(raw) }.getOrNull() ?: emptyList()
            }
            if (rawList.none { isLegacyPlaintextEnv(normalizeEntryFolder(it)) }) return@edit
            val updated = parseDictionaryList(raw)
            migrated = rawList.count { isLegacyPlaintextEnv(normalizeEntryFolder(it)) }
            prefs[Keys.DICTIONARY_JSON] = dictListAdapter.toJson(updated)
            prefs[Keys.PENDING_CHANGES] = true
        }
        return migrated
    }

    suspend fun purgeExpiredTrash(nowMillis: Long = System.currentTimeMillis()): Int {
        var removed = 0
        dataStore.edit { prefs ->
            val current = parseDictionaryList(prefs[Keys.DICTIONARY_JSON])
            val targets = current.filter { isTrashAutoPurgeDue(it, nowMillis) }.map { it.id }.toSet()
            if (targets.isEmpty()) return@edit
            removed = targets.size
            val updated = current.map { e ->
                if (e.id in targets) {
                    PersonalDictionaryEntry(
                        id = e.id,
                        folder = FOLDER_SAMPAH,
                        updatedAtMillis = nowMillis,
                        deleted = true
                    )
                } else {
                    e
                }
            }
            prefs[Keys.DICTIONARY_JSON] = dictListAdapter.toJson(updated)
            prefs[Keys.PENDING_CHANGES] = true
        }
        return removed
    }

    /** Hapus = pindah ke Sampah. Entri di Sampah dihapus otomatis setelah 7 hari. */
    suspend fun deleteEntriesAndFolders(
        entryIds: Set<String>,
        folderPaths: Set<String>
    ) {
        val normFolders = folderPaths
            .map(::normalizeFolderListItem)
            .filter {
                it.isNotEmpty() && !isPrimaryFolder(it) &&
                    !isPermanentGeneratorSubfolder(it)
            }
            .toSet()
        if (entryIds.isEmpty() && normFolders.isEmpty()) return
        val now = System.currentTimeMillis()
        dataStore.edit { prefs ->
            val currentEntries = parseDictionaryList(prefs[Keys.DICTIONARY_JSON])
            val updatedEntries = moveToTrash(currentEntries, entryIds, normFolders, now)
            val remainingFolders = parseFolderList(prefs[Keys.FOLDERS_JSON]).filterNot { existingFolder ->
                val normExisting = normalizeFolderListItem(existingFolder)
                normFolders.any { normExisting.equals(it, ignoreCase = true) }
            }
            val finalFolders = normalizeOrderedFolders(remainingFolders, updatedEntries)
            prefs[Keys.DICTIONARY_JSON] = dictListAdapter.toJson(updatedEntries)
            prefs[Keys.FOLDERS_JSON] = stringListAdapter.toJson(finalFolders)
            prefs[Keys.PENDING_CHANGES] = true
        }
    }

    /**
     * Generate ulang pintasan otomatis untuk semua entri aktif di folder pwd, phrs, dan totp.
     * Mengembalikan jumlah entri yang berubah.
     */
    suspend fun regenerateAutoShortcuts(): Int {
        val now = System.currentTimeMillis()
        var changed = 0
        dataStore.edit { prefs ->
            val list = parseDictionaryList(prefs[Keys.DICTIONARY_JSON]).toMutableList()
            changed = regenerateAutoShortcutsIn(list, now)
            if (changed > 0) {
                prefs[Keys.DICTIONARY_JSON] = dictListAdapter.toJson(list)
                prefs[Keys.PENDING_CHANGES] = true
            }
        }
        return changed
    }

    private fun regenerateAutoShortcutsIn(
        list: MutableList<PersonalDictionaryEntry>,
        now: Long,
        folders: Set<String> = AUTO_SHORTCUT_FOLDERS
    ): Int {
        var changed = 0
        for (i in list.indices) {
            val entry = list[i]
            if (entry.deleted || normalizeFolderPath(entry.folder) !in folders) continue
            val shortcut = autoShortcut(entry.folder, entry.word)
            if (shortcut != entry.shortcut) {
                list[i] = entry.copy(shortcut = shortcut, updatedAtMillis = now)
                changed++
            }
        }
        return changed
    }

    /** Pulihkan dari Sampah. Pintasan otomatis dibuat ulang; pintasan manual dipulihkan apa adanya. */
    suspend fun restoreFromTrash(entryIds: Set<String>) {
        if (entryIds.isEmpty()) return
        val now = System.currentTimeMillis()
        dataStore.edit { prefs ->
            val updated = parseDictionaryList(prefs[Keys.DICTIONARY_JSON]).toMutableList()
            val restoredTargets = mutableListOf<String>()
            val activeKeys by lazy { activeTrashMatchKeys(updated).toMutableSet() }
            var restoredCount = 0
            for (i in updated.indices) {
                val e = updated[i]
                if (e.id !in entryIds || e.deleted || normalizeFolderPath(e.folder) != FOLDER_SAMPAH) continue
                // Jalur asal bisa "pwd/Nama" (subfolder) atau folder utama; subfolder dipulihkan beserta namanya.
                val origin = normalizeFolderListItem(e.trashedFrom)
                val split = splitSubfolderPath(origin)
                val target = split?.first ?: origin
                if (target.isEmpty() || target == FOLDER_SAMPAH) continue
                val subfolder = split?.second.orEmpty()
                // Nilai yang sudah ada aktif di folder asal: tetap di Sampah,
                // agar pemulihan tidak menciptakan duplikat aktif.
                val matchKey = trashMatchKey(e, target)
                if (target == FOLDER_PHRS && matchKey == null) continue
                if (matchKey != null && !activeKeys.add(matchKey)) continue
                val shortcut = if (isShortcutLockedFolder(target)) autoShortcut(target, e.word)
                else e.shortcut.trim().lowercase(Locale.ROOT)
                updated[i] = e.copy(folder = target, trashedFrom = "", subfolder = subfolder, shortcut = shortcut, updatedAtMillis = now)
                val restoredPath = if (subfolder.isNotEmpty()) subfolderPath(target, subfolder) else target
                if (restoredPath.isNotEmpty()) restoredTargets.add(restoredPath)
                restoredCount++
            }
            if (restoredCount == 0) return@edit
            val finalFolders = normalizeOrderedFolders(
                parseFolderList(prefs[Keys.FOLDERS_JSON]) + restoredTargets,
                updated
            )
            prefs[Keys.DICTIONARY_JSON] = dictListAdapter.toJson(updated)
            prefs[Keys.FOLDERS_JSON] = stringListAdapter.toJson(finalFolders)
            prefs[Keys.PENDING_CHANGES] = true
        }
    }

    private fun moveToTrash(
        current: List<PersonalDictionaryEntry>,
        ids: Set<String>,
        folders: Set<String>,
        now: Long
    ): List<PersonalDictionaryEntry> = current.map { entry ->
        val norm = normalizeFolderPath(entry.folder)
        if (!entry.deleted && norm != FOLDER_SAMPAH && !isPermanentGeneratorEntry(entry) && (entry.id in ids || folders.any { entryFolderPath(entry).equals(it, ignoreCase = true) })) {
            // Subfolder ikut ke Sampah sebagai jalur "pwd/Nama" di trashedFrom, supaya pulihnya kembali ke subfolder yang sama.
            entry.copy(
                folder = FOLDER_SAMPAH,
                subfolder = "",
                trashedFrom = normalizeFolderListItem(entryFolderPath(entry)),
                updatedAtMillis = now
            )
        } else {
            entry
        }
    }

    internal suspend fun mergeDeviceBackup(remote: DeviceBackupPayload?): LocalBackupSnapshot {
        fun snapshot(prefs: androidx.datastore.preferences.core.Preferences): LocalBackupSnapshot {
            val entriesRaw = prefs[Keys.DICTIONARY_JSON]
            val foldersRaw = prefs[Keys.FOLDERS_JSON]
            val entries = parseDictionaryList(entriesRaw)
            return LocalBackupSnapshot(entries, normalizeOrderedFolders(parseFolderList(foldersRaw), entries),
                prefs[Keys.LAST_SYNCED_AT] ?: 0L, entriesRaw, foldersRaw)
        }
        migrateLegacyEnvEntries()
        if (remote == null) return snapshot(dataStore.data.first())
        return snapshot(dataStore.edit { prefs ->
            val local = snapshot(prefs)
            val entries = local.entries.associateByTo(linkedMapOf()) { it.id }
            val activeGeneratorWords = entries.values
                .filter { isPermanentGeneratorEntry(it) }
                .mapTo(HashSet()) { duplicateKey(secretValueOf(it) ?: it.word, entryFolderPath(it)) }
            for (record in remote.entries) {
                val incoming = normalizeEntryFolder(normalizeIncomingGeneratorEntry(record.entry))
                val existing = entries[incoming.id]
                if (existing != null && !existing.deleted && !incoming.deleted) {
                    // Entri totp khusus passkey (tanpa seed) boleh menerima seed dari cadangan, dan sebaliknya.
                    val existingKind = secretKindOf(existing)
                    val incomingKind = secretKindOf(incoming) ?: if (record.seed != null) SecretKind.SEED else null
                    require(existingKind == null || incomingKind == null || existingKind == incomingKind) {
                        KeyboardApp.getString(R.string.err_backup_id_conflict_a2f)
                    }
                }
                if (existing == null && !incoming.deleted && isPermanentGeneratorEntry(incoming)) {
                    val genKey = duplicateKey(record.seed ?: incoming.word, entryFolderPath(incoming))
                    if (!activeGeneratorWords.add(genKey)) continue
                }
                // Berkas cadangan tidak boleh mengubah entri folder lain menjadi snip
                // (mekanisme timpa hanya milik snip); entri seperti itu diabaikan.
                if (existing != null && !isSnipOriginEntry(existing) &&
                    normalizeFolderPath(incoming.folder) == FOLDER_BALASAN_CEPAT && !incoming.deleted
                ) continue
                if (shouldUseBackupEntry(existing, incoming)) {
                    val kind = secretKindOf(incoming) ?: if (record.seed != null) SecretKind.SEED else null
                    val seed = record.seed
                    val localCipher = existing?.secretCipher.orEmpty().takeIf {
                        kind != null && seed != null && kind.decryptOrNull(it) == seed && SecretVault.isDeviceCipher(it)
                    }
                    val cipher = if (kind == null || seed == null) "" else localCipher ?: kind.encrypt(seed)
                    val existingHistoryByPlain = existing?.totpHistory.orEmpty().mapNotNull { item ->
                        val plain = SecretKind.SEED.decryptOrNull(item.secretCipher)
                        if (plain != null && SecretVault.isDeviceCipher(item.secretCipher)) plain to item.secretCipher else null
                    }.toMap()
                    val reencryptedTotpHistory = record.totpHistory
                        .take(MAX_FIELD_HISTORY)
                        .map { item ->
                            val reused = existingHistoryByPlain[item.seed]
                            TotpHistoryItem(
                                secretCipher = reused ?: SecretKind.SEED.encrypt(item.seed),
                                savedAtMillis = item.savedAtMillis
                            )
                        }
                    val existingEnvHistoryByPlain = existing?.envHistory.orEmpty().mapNotNull { item ->
                        val plain = SecretKind.ENV.decryptOrNull(item.secretCipher)
                        if (plain != null && SecretVault.isDeviceCipher(item.secretCipher)) plain to item.secretCipher else null
                    }.toMap()
                    val reencryptedEnvHistory = record.envHistory
                        .take(MAX_FIELD_HISTORY)
                        .map { item ->
                            val reused = existingEnvHistoryByPlain[item.seed]
                            EnvHistoryItem(
                                secretCipher = reused ?: SecretKind.ENV.encrypt(item.seed),
                                savedAtMillis = item.savedAtMillis
                            )
                        }
                    entries[incoming.id] = incoming.copy(
                        // Cadangan yang tidak membawa rahasia/riwayat tidak menghapus
                        // rahasia/riwayat lokal entri folder sensitif.
                        secretCipher = cipher.ifEmpty { existing?.secretCipher.orEmpty() },
                        totpHistory = reencryptedTotpHistory.ifEmpty { existing?.totpHistory.orEmpty() },
                        envHistory = reencryptedEnvHistory.ifEmpty { existing?.envHistory.orEmpty() },
                        passkeyId = incoming.passkeyId.ifEmpty { existing?.passkeyId.orEmpty() },
                        passkeyIds = incoming.passkeyIds.ifEmpty { existing?.passkeyIds.orEmpty() },
                        passkeyHistory = incoming.passkeyHistory.ifEmpty { existing?.passkeyHistory.orEmpty() }
                    )
                }
            }
            val merged = entries.values.toList()
            // Passkey dari cadangan: kunci privat dienkripsi ulang dengan kunci perangkat ini.
            val remotePasskeys = remote.entries.mapNotNull { it.passkey }
            if (remotePasskeys.isNotEmpty()) {
                val localRecords = parsePasskeyList(prefs[Keys.PASSKEYS_JSON]).toMutableList()
                var passkeysChanged = false
                for (portable in remotePasskeys) {
                    val existingIndex = localRecords.indexOfFirst { it.credentialId == portable.credentialId }
                    val existingRecord = if (existingIndex >= 0) localRecords[existingIndex] else null
                    val entryId = merged.firstOrNull { it.passkeyId == portable.credentialId }?.id
                        ?: merged.firstOrNull { entry -> entry.passkeyHistory.any { it.credentialId == portable.credentialId } }?.id
                        ?: existingRecord?.entryId.orEmpty()
                    if (existingRecord == null) {
                        localRecords += PasskeyRecord(
                            credentialId = portable.credentialId,
                            rpId = portable.rpId,
                            userName = portable.userName,
                            userDisplayName = portable.userDisplayName,
                            userHandle = portable.userHandle,
                            privateKeyCipher = SecretVault.encryptSecret(portable.privateKeyPkcs8B64Url),
                            signCount = portable.signCount,
                            entryId = entryId,
                            fileName = portable.fileName.ifBlank {
                                PasskeyNaming.entryFileName(portable.userName, portable.rpId)
                            },
                            updatedAtMillis = portable.updatedAtMillis.takeIf { it > 0L }
                                ?: System.currentTimeMillis()
                        )
                        passkeysChanged = true
                    } else {
                        val remoteIsNewer = portable.updatedAtMillis > existingRecord.updatedAtMillis
                        val nextSignCount = maxOf(existingRecord.signCount, portable.signCount)
                        val nextEntryId = entryId.ifEmpty { existingRecord.entryId }
                        if (remoteIsNewer ||
                            nextSignCount != existingRecord.signCount ||
                            nextEntryId != existingRecord.entryId
                        ) {
                            val usedNames = localRecords.filterIndexed { i, _ -> i != existingIndex }
                                .mapTo(HashSet()) { it.fileName }
                            localRecords[existingIndex] = if (remoteIsNewer) {
                                val nextFileName = uniquePasskeyFileName(
                                    portable.fileName.ifBlank {
                                        PasskeyNaming.entryFileName(portable.userName, portable.rpId)
                                    },
                                    usedNames
                                )
                                existingRecord.copy(
                                    rpId = portable.rpId,
                                    userName = portable.userName,
                                    userDisplayName = portable.userDisplayName,
                                    fileName = nextFileName,
                                    signCount = nextSignCount,
                                    entryId = nextEntryId,
                                    updatedAtMillis = portable.updatedAtMillis
                                )
                            } else {
                                existingRecord.copy(
                                    signCount = nextSignCount,
                                    entryId = nextEntryId,
                                    updatedAtMillis = System.currentTimeMillis()
                                )
                            }
                            passkeysChanged = true
                        }
                    }
                }
                if (passkeysChanged) {
                    prefs[Keys.PASSKEYS_JSON] = passkeyListAdapter.toJson(localRecords)
                }
            }
            val permanentLocalFolders = local.folders.filter { isPermanentGeneratorSubfolder(it) }
            val baseFolders = when {
                prefs[Keys.PENDING_CHANGES] == true -> local.folders
                local.lastSyncedAt == 0L -> local.folders + remote.folders
                remote.updatedAtMillis > local.lastSyncedAt && remote.entries.isNotEmpty() -> remote.folders + permanentLocalFolders
                else -> local.folders
            }
            val folders = normalizeOrderedFolders(baseFolders, merged)
            if (merged != local.entries || folders != local.folders) {
                prefs[Keys.DICTIONARY_JSON] = dictListAdapter.toJson(merged)
                prefs[Keys.FOLDERS_JSON] = stringListAdapter.toJson(folders)
            }
        })
    }

    internal suspend fun markDeviceBackupSynced(snapshot: LocalBackupSnapshot, at: Long, message: String) {
        dataStore.edit { prefs ->
            prefs[Keys.LAST_SYNCED_AT] = at
            prefs[Keys.LAST_SYNC_MESSAGE] = message
            prefs[Keys.PENDING_CHANGES] = (prefs[Keys.DICTIONARY_JSON] != snapshot.entriesRevision ||
                prefs[Keys.FOLDERS_JSON] != snapshot.foldersRevision)
        }
    }

    /**
     * Terapkan isi berkas cadangan ke data lokal. Mekanisme timpa hanya milik
     * folder snip: entri asal snip diganti isi cadangan (bila cadangan membawa
     * entri snip), sedangkan folder lain (pwd/env/mfa/phrs/tmp) hanya
     * digabung per entri — entri lokal yang tidak ada di cadangan tidak pernah
     * terhapus, dan rahasia lokal tidak pernah ditimpa cadangan tanpa rahasia.
     */
    suspend fun replaceDictionaryAndFolders(
        entries: List<PersonalDictionaryEntry>,
        folders: List<String> = emptyList()
    ): Pair<List<PersonalDictionaryEntry>, List<String>> {
        val normalizedEntries = entries.map { entry -> normalizeEntryFolder(entry) }
        var resultEntries: List<PersonalDictionaryEntry> = emptyList()
        var resultFolders: List<String> = emptyList()
        dataStore.edit { prefs ->
            fun hasProtectedSecret(entry: PersonalDictionaryEntry): Boolean =
                secretKindOf(entry) != null ||
                    entry.passkeyId.isNotEmpty() ||
                    entry.totpHistory.isNotEmpty() ||
                    entry.passkeyHistory.isNotEmpty()
            val existing = parseDictionaryList(prefs[Keys.DICTIONARY_JSON])
            val existingFolders = parseFolderList(prefs[Keys.FOLDERS_JSON])
            val incomingSnip = normalizedEntries.filter { isSnipOriginEntry(it) }
            val incomingOther = normalizedEntries.filterNot { isSnipOriginEntry(it) }
            // Lokal non-snip selalu dipertahankan; lokal snip hanya diganti
            // bila cadangan memang membawa entri snip.
            val merged = linkedMapOf<String, PersonalDictionaryEntry>()
            for (entry in existing) {
                if (!isSnipOriginEntry(entry) || incomingSnip.isEmpty()) merged[entry.id] = entry
            }
            for (incoming in incomingOther) {
                val local = merged[incoming.id]
                // Cadangan tanpa rahasia tidak pernah menimpa entri rahasia lokal.
                if (local != null && hasProtectedSecret(local) && !hasProtectedSecret(incoming)) continue
                if (shouldUseBackupEntry(local, incoming)) {
                    merged[incoming.id] = if (local == null) incoming else incoming.copy(
                        secretCipher = incoming.secretCipher.ifEmpty { local.secretCipher },
                        totpHistory = incoming.totpHistory.ifEmpty { local.totpHistory },
                        envHistory = incoming.envHistory.ifEmpty { local.envHistory },
                        passkeyId = incoming.passkeyId.ifEmpty { local.passkeyId },
                        passkeyIds = incoming.passkeyIds.ifEmpty { local.passkeyIds },
                        passkeyHistory = incoming.passkeyHistory.ifEmpty { local.passkeyHistory }
                    )
                }
            }
            for (incoming in incomingSnip) {
                // Id snip cadangan yang bertabrakan dengan entri folder lain
                // diberi id baru; entri folder lain itu tidak disentuh.
                val entry = if (incoming.id in merged) {
                    incoming.copy(id = UUID.randomUUID().toString().take(12))
                } else incoming
                merged[entry.id] = entry
            }
            resultEntries = merged.values.toList()
            resultFolders = normalizeOrderedFolders(existingFolders + folders, resultEntries)
            prefs[Keys.DICTIONARY_JSON] = dictListAdapter.toJson(resultEntries)
            prefs[Keys.FOLDERS_JSON] = stringListAdapter.toJson(resultFolders)
            prefs[Keys.PENDING_CHANGES] = false
        }
        return resultEntries to resultFolders
    }

    suspend fun addClipboardText(text: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val (start, end) = TextChunker.trimmedBounds(text)
            if (start >= end) return@runCatching
            if (clipboardStore.isLatestSame(text)) return@runCatching
            val now = System.currentTimeMillis()
            if (clipboardStore.saveClipboardText(text, now) == null) return@runCatching
            dataStore.edit { prefs ->
                prefs[Keys.CLIPBOARD_REVISION] = (prefs[Keys.CLIPBOARD_REVISION] ?: 0L) + 1L
            }
            Unit
        }
    }

    suspend fun getClipboardFullText(clipboardId: String): Result<String?> = withContext(Dispatchers.IO) {
        runCatching {
            clipboardStore.getFullText(clipboardId)
        }
    }

    suspend fun getLatestClipboardFullText(): Result<String?> = withContext(Dispatchers.IO) {
        runCatching {
            clipboardStore.getLatestFullText()
        }
    }

    /**
     * Pindahkan entri papan klip langsung ke root folder snip (subfolder kosong),
     * lalu hapus dari riwayat papan klip bila berhasil disimpan.
     */
    suspend fun moveClipboardItemToSnip(
        clipboardId: String,
        fallbackText: String = "",
        language: String = KeyboardLanguage.INDONESIAN.code
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val fullText = clipboardStore.getFullText(clipboardId) ?: fallbackText
            val trimmed = fullText.trim()
            require(trimmed.isNotEmpty()) { KeyboardApp.getString(R.string.err_word_required) }
            upsertDictionaryEntry(
                word = trimmed,
                shortcut = "",
                language = language,
                folder = FOLDER_BALASAN_CEPAT
            )
            clipboardStore.removeItem(clipboardId)
            dataStore.edit { prefs ->
                prefs[Keys.CLIPBOARD_REVISION] = (prefs[Keys.CLIPBOARD_REVISION] ?: 0L) + 1L
            }
            Unit
        }
    }

    /** Kata sandi cadangan terenkripsi (lihat BackupPasswordVault). Null untuk menghapus. */
    suspend fun saveDeviceBackupPassword(cipher: String?) {
        dataStore.edit { prefs ->
            if (cipher == null) prefs.remove(Keys.DEVICE_BACKUP_PASSWORD_CIPHER)
            else prefs[Keys.DEVICE_BACKUP_PASSWORD_CIPHER] = cipher
        }
    }

    suspend fun getDeviceBackupPasswordCipher(): String? =
        dataStore.data.map { it[Keys.DEVICE_BACKUP_PASSWORD_CIPHER] }.first()

    /** Simpan API key Gemini terenkripsi lewat SecretVault (Android Keystore). Tidak pernah menyimpan polos. */
    suspend fun saveGeminiApiKey(rawKey: String) {
        val clean = rawKey.trim()
        dataStore.edit { prefs ->
            if (clean.isEmpty()) {
                prefs.remove(Keys.GEMINI_API_KEY_CIPHER)
            } else {
                prefs[Keys.GEMINI_API_KEY_CIPHER] = SecretVault.encryptSecret(clean)
            }
        }
        geminiKeyCache[dataStore] = CachedGeminiKey(clean.ifEmpty { null })
    }

    suspend fun clearGeminiApiKey() {
        dataStore.edit { prefs ->
            prefs.remove(Keys.GEMINI_API_KEY_CIPHER)
        }
        geminiKeyCache[dataStore] = CachedGeminiKey(null)
    }

    suspend fun getGeminiApiKeyOrNull(): String? {
        geminiKeyCache[dataStore]?.let { return it.plainKey }
        val cipher = dataStore.data.map { it[Keys.GEMINI_API_KEY_CIPHER] }.first()
        val plain = cipher?.let { SecretVault.decryptSecretOrNull(it)?.trim()?.takeIf { k -> k.isNotEmpty() } }
        geminiKeyCache[dataStore] = CachedGeminiKey(plain)
        return plain
    }

    suspend fun getLastSnipBackupHash(): String =
        dataStore.data.map { it[Keys.LAST_SNIP_BACKUP_HASH].orEmpty() }.first()

    suspend fun saveLastSnipBackupHash(hash: String) {
        dataStore.edit { prefs ->
            if (hash.isBlank()) prefs.remove(Keys.LAST_SNIP_BACKUP_HASH)
            else prefs[Keys.LAST_SNIP_BACKUP_HASH] = hash
        }
    }

    suspend fun saveDeviceBackupTreeUri(treeUri: String) {
        dataStore.edit { prefs ->
            if (prefs[Keys.DEVICE_BACKUP_TREE_URI] != treeUri) {
                prefs[Keys.DEVICE_BACKUP_TREE_URI] = treeUri
                prefs.remove(Keys.LAST_SYNCED_AT)
                prefs.remove(Keys.LAST_SYNC_MESSAGE)
                prefs.remove(Keys.LAST_SNIP_BACKUP_HASH)
            }
        }
    }

    private fun writeSettingsToPrefs(
        prefs: androidx.datastore.preferences.core.MutablePreferences,
        s: KeyboardSettings
    ) {
        prefs[Keys.HEIGHT_PRESET] = KeyboardHeightPreset.fromName(s.heightPreset).name
        prefs[Keys.FLOATING_MODE_ENABLED] = s.floatingModeEnabled
        prefs[Keys.FLOATING_POS_X] = s.floatingPosX.coerceIn(0f, 1f)
        prefs[Keys.FLOATING_POS_Y] = s.floatingPosY.coerceIn(0f, 1f)
        prefs[Keys.CLIPBOARD_HISTORY] = s.clipboardHistoryEnabled
        prefs[Keys.SETTINGS_UPDATED_AT] = s.updatedAtMillis
    }

    companion object {
        const val FOLDER_KATA_SANDI = "pwd"
        /** Minimal panjang (karakter) entri baru atau hasil ubah isi di folder snip. */
        const val MIN_BALASAN_CEPAT_CHARS = 7
        /** Minimal panjang (karakter) kata sandi baru di folder pwd. Entri lama yang lebih pendek tetap ada. */
        const val MIN_KATA_SANDI_CHARS = 7
        /** Minimal panjang (karakter) entri baru di folder env. */
        const val MIN_ENV_CHARS = 7
        /** Frasa pemulihan BIP39. Judul = kata pertama (tetap) + label opsional; frasa tersimpan terenkripsi. */
        const val FOLDER_PHRS = "phrs"
        const val FOLDER_A2F = "mfa"
        const val MAX_FIELD_HISTORY = 3
        /** Passkey aktif bersamaan per entri mfa; selebihnya masuk riwayat. */
        const val MAX_ACTIVE_PASSKEYS = 3

        /** Daftar passkey aktif entri (migrasi dari passkeyId tunggal lama). */
        fun activePasskeyIds(entry: PersonalDictionaryEntry): List<String> =
            (entry.passkeyIds + entry.passkeyId).map { it.trim() }.filter { it.isNotEmpty() }
                .distinct().takeLast(MAX_ACTIVE_PASSKEYS)

        /** Tambah passkey aktif; kembalikan (aktif maksimal 3, yang meluber ke riwayat). */
        fun addActivePasskeys(
            existing: List<String>,
            newIds: List<String>
        ): Pair<List<String>, List<String>> {
            val combined = (existing + newIds).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            return combined.takeLast(MAX_ACTIVE_PASSKEYS) to combined.dropLast(MAX_ACTIVE_PASSKEYS)
        }

        fun updateWebsiteHistory(
            existing: List<WebsiteHistoryItem>,
            archivedWebsite: String?,
            activeWebsite: String,
            savedAtMillis: Long
        ): List<WebsiteHistoryItem> {
            val activeNorm = normalizeWebsiteDomain(activeWebsite)
            val combined = buildList {
                archivedWebsite?.let(::normalizeWebsiteDomain)?.takeIf { it.isNotEmpty() }?.let { site ->
                    add(WebsiteHistoryItem(website = site, savedAtMillis = savedAtMillis))
                }
                existing.forEach { item ->
                    val norm = normalizeWebsiteDomain(item.website)
                    if (norm.isNotEmpty()) {
                        add(item.copy(website = norm))
                    }
                }
            }
            val seen = HashSet<String>()
            val result = ArrayList<WebsiteHistoryItem>(MAX_FIELD_HISTORY)
            for (item in combined) {
                val key = item.website.lowercase(Locale.ROOT)
                if (activeNorm.isNotEmpty() && key == activeNorm.lowercase(Locale.ROOT)) continue
                if (!seen.add(key)) continue
                result += item
                if (result.size >= MAX_FIELD_HISTORY) break
            }
            return result
        }

        fun updateTotpHistory(
            existing: List<TotpHistoryItem>,
            archivedCipher: String?,
            activeCipher: String,
            savedAtMillis: Long
        ): List<TotpHistoryItem> = updateCipherHistory(
            existing = existing,
            archivedCipher = archivedCipher,
            activeCipher = activeCipher,
            savedAtMillis = savedAtMillis,
            decrypt = SecretVault::decryptOrNull,
            cipherOf = { it.secretCipher },
            create = { cipher, savedAt -> TotpHistoryItem(secretCipher = cipher, savedAtMillis = savedAt) }
        )

        fun updateEnvHistory(
            existing: List<EnvHistoryItem>,
            archivedCipher: String?,
            activeCipher: String,
            savedAtMillis: Long
        ): List<EnvHistoryItem> = updateCipherHistory(
            existing = existing,
            archivedCipher = archivedCipher,
            activeCipher = activeCipher,
            savedAtMillis = savedAtMillis,
            // Nilai env disimpan ter-trim; kunci dedupe ikut ter-trim agar konsisten
            // dengan perbandingan nilai aktif di dialog dan saat simpan.
            decrypt = { cipher -> SecretVault.decryptSecretOrNull(cipher)?.trim() },
            cipherOf = { it.secretCipher },
            create = { cipher, savedAt -> EnvHistoryItem(secretCipher = cipher, savedAtMillis = savedAt) }
        )

        /**
         * Riwayat yang ditawarkan dialog env untuk nilai aktif [currentWord] yang
         * belum tersimpan: nilai tersimpan yang sedang diganti/dikosongkan ikut
         * ditawarkan paling depan, nilai yang sama dengan aktif dan duplikat
         * dibuang, maksimal [MAX_FIELD_HISTORY]. Satu lintasan dekripsi.
         */
        fun availableEnvHistory(
            entry: PersonalDictionaryEntry?,
            currentWord: String
        ): List<EnvHistoryItem> {
            val active = currentWord.trim()
            val existingCipher = entry?.secretCipher.orEmpty()
            val existingPlain = existingCipher.takeIf { it.isNotBlank() }
                ?.let { SecretVault.decryptSecretOrNull(it) }
            return updateCipherHistoryByKey(
                existing = entry?.envHistory.orEmpty(),
                archivedCipher = existingCipher.takeIf {
                    it.isNotBlank() && existingPlain != null && existingPlain.trim() != active
                },
                activeKey = "p:$active",
                savedAtMillis = entry?.updatedAtMillis ?: 0L,
                decrypt = { cipher -> SecretVault.decryptSecretOrNull(cipher)?.trim() },
                cipherOf = { it.secretCipher },
                create = { cipher, savedAt -> EnvHistoryItem(secretCipher = cipher, savedAtMillis = savedAt) }
            )
        }

        private fun <T> updateCipherHistory(
            existing: List<T>,
            archivedCipher: String?,
            activeCipher: String,
            savedAtMillis: Long,
            decrypt: (String) -> String?,
            cipherOf: (T) -> String,
            create: (String, Long) -> T
        ): List<T> = updateCipherHistoryByKey(
            existing = existing,
            archivedCipher = archivedCipher,
            activeKey = activeCipher.takeIf { it.isNotBlank() }
                ?.let { cipher -> decrypt(cipher)?.let { "p:$it" } ?: "c:$cipher" },
            savedAtMillis = savedAtMillis,
            decrypt = decrypt,
            cipherOf = cipherOf,
            create = create
        )

        private fun <T> updateCipherHistoryByKey(
            existing: List<T>,
            archivedCipher: String?,
            activeKey: String?,
            savedAtMillis: Long,
            decrypt: (String) -> String?,
            cipherOf: (T) -> String,
            create: (String, Long) -> T
        ): List<T> {
            fun dedupKey(cipher: String): String =
                decrypt(cipher)?.let { "p:$it" } ?: "c:$cipher"

            val combined = buildList {
                archivedCipher?.takeIf { it.isNotBlank() }?.let { c ->
                    add(create(c, savedAtMillis))
                }
                existing.filter { cipherOf(it).isNotBlank() }.forEach { add(it) }
            }
            val seen = HashSet<String>()
            val result = ArrayList<T>(MAX_FIELD_HISTORY)
            for (item in combined) {
                val key = dedupKey(cipherOf(item))
                if (activeKey != null && key == activeKey) continue
                if (!seen.add(key)) continue
                result += item
                if (result.size >= MAX_FIELD_HISTORY) break
            }
            return result
        }

        fun updatePasskeyHistory(
            existing: List<PasskeyHistoryItem>,
            archivedItem: PasskeyHistoryItem?,
            activeCredentialId: String
        ): List<PasskeyHistoryItem> {
            val activeId = activeCredentialId.trim()
            val combined = buildList {
                archivedItem?.takeIf { it.credentialId.isNotBlank() }?.let { add(it) }
                existing.filter { it.credentialId.isNotBlank() }.forEach { add(it) }
            }
            val seen = HashSet<String>()
            val result = ArrayList<PasskeyHistoryItem>(MAX_FIELD_HISTORY)
            for (item in combined) {
                val id = item.credentialId.trim()
                if (activeId.isNotEmpty() && id == activeId) continue
                if (!seen.add(id)) continue
                result += item.copy(credentialId = id)
                if (result.size >= MAX_FIELD_HISTORY) break
            }
            return result
        }

        /**
         * Gabungkan entri mfa [targets] (email + domain utama sama) ke [survivor],
         * yaitu entri yang sedang disimpan. Kolom yang sudah terisi di survivor
         * tidak ditimpa; kolom kosong diisi dari target (terbaru dulu):
         * - totp/passkey target yang tidak menjadi aktif (bentrok, atau survivor
         *   sengaja mengosongkannya lewat tombol X) masuk riwayat masing-masing.
         * - identitas digabung per baris tanpa duplikat; username target yang
         *   bentrok dipertahankan sebagai baris identitas agar tidak hilang.
         * - riwayat website/totp/passkey digabung, deduplikasi, maksimal 3.
         */
        fun mergeA2fEntries(
            survivor: PersonalDictionaryEntry,
            targets: List<PersonalDictionaryEntry>,
            passkeyRecords: List<PasskeyRecord>,
            clearSecret: Boolean,
            clearPasskey: Boolean,
            nowMillis: Long
        ): PersonalDictionaryEntry {
            var merged = survivor
            for (target in targets) {
                val identityLines = LinkedHashSet<String>()
                merged.identity.lines().map { it.trim() }.filter { it.isNotEmpty() }
                    .forEach { identityLines += it }
                target.identity.lines().map { it.trim() }.filter { it.isNotEmpty() }
                    .forEach { identityLines += it }
                var username = merged.username.trim()
                val targetUsername = target.username.trim()
                if (targetUsername.isNotEmpty()) {
                    if (username.isEmpty()) {
                        username = targetUsername
                    } else if (!username.equals(targetUsername, ignoreCase = true)) {
                        identityLines += targetUsername
                    }
                }

                var secretCipher = merged.secretCipher
                var archivedTotpCipher: String? = null
                if (target.secretCipher.isNotBlank()) {
                    if (secretCipher.isBlank()) {
                        if (clearSecret) {
                            archivedTotpCipher = target.secretCipher
                        } else {
                            secretCipher = target.secretCipher
                        }
                    } else {
                        val mergedPlain = SecretVault.decryptOrNull(secretCipher)
                        val targetPlain = SecretVault.decryptOrNull(target.secretCipher)
                        val sameSeed = if (mergedPlain != null && targetPlain != null) {
                            mergedPlain == targetPlain
                        } else {
                            secretCipher == target.secretCipher
                        }
                        if (!sameSeed) archivedTotpCipher = target.secretCipher
                    }
                }

                var passkeyId = merged.passkeyId.trim()
                var archivedPasskey: PasskeyHistoryItem? = null
                val targetPasskeyId = target.passkeyId.trim()
                if (targetPasskeyId.isNotEmpty()) {
                    if (passkeyId.isEmpty() && !clearPasskey) {
                        passkeyId = targetPasskeyId
                    } else if (passkeyId != targetPasskeyId) {
                        val record = passkeyRecords.firstOrNull { it.credentialId == targetPasskeyId }
                        archivedPasskey = PasskeyHistoryItem(
                            credentialId = targetPasskeyId,
                            rpId = record?.rpId?.ifBlank {
                                normalizeWebsiteDomain(target.word.split('\n').getOrElse(1) { "" })
                            } ?: normalizeWebsiteDomain(target.word.split('\n').getOrElse(1) { "" }),
                            userName = record?.userName?.ifBlank {
                                target.word.substringBefore('\n').trim()
                            } ?: target.word.substringBefore('\n').trim(),
                            savedAtMillis = nowMillis
                        )
                    }
                }

                merged = merged.copy(
                    secretCipher = secretCipher,
                    passkeyId = passkeyId,
                    username = username,
                    identity = identityLines.joinToString("\n"),
                    note = merged.note.ifBlank { target.note },
                    websiteHistory = updateWebsiteHistory(
                        existing = merged.websiteHistory + target.websiteHistory,
                        archivedWebsite = null,
                        activeWebsite = merged.word.split('\n').getOrElse(1) { "" },
                        savedAtMillis = nowMillis
                    ),
                    totpHistory = updateTotpHistory(
                        existing = merged.totpHistory + target.totpHistory,
                        archivedCipher = archivedTotpCipher,
                        activeCipher = secretCipher,
                        savedAtMillis = nowMillis
                    ),
                    passkeyHistory = updatePasskeyHistory(
                        existing = merged.passkeyHistory + target.passkeyHistory,
                        archivedItem = archivedPasskey,
                        activeCredentialId = passkeyId
                    ),
                    updatedAtMillis = nowMillis
                )
            }
            return merged
        }

        const val FOLDER_ENV = "env"
        const val FOLDER_SAMPAH = "tmp"

        /**
         * Entri di Sampah dihapus otomatis setelah 3 hari sejak dipindah ke Sampah.
         * Dijalankan saat [dictionaryFlow] mulai dibaca (app dibuka atau IME dimulai), jadi entri
         * dihapus tepat 3 hari setelah dipindah, paling cepat saat app atau keyboard dibuka lagi.
         */
        const val TRASH_AUTO_PURGE_MILLIS = 3L * 24 * 60 * 60 * 1000
        private const val MAINTENANCE_MIN_INTERVAL_MILLIS = 60_000L

        /** Entri di Sampah yang sudah [TRASH_AUTO_PURGE_MILLIS] sejak dipindah dan belum dihapus. */
        fun isTrashAutoPurgeDue(entry: PersonalDictionaryEntry, nowMillis: Long): Boolean =
            !entry.deleted &&
                normalizeFolderPath(entry.folder) == FOLDER_SAMPAH &&
                nowMillis - entry.updatedAtMillis >= TRASH_AUTO_PURGE_MILLIS

        /** Pembersihan tombstone dijalankan paling sering tiap 7 hari, saat sync cadangan. */
        const val TOMBSTONE_CLEANUP_INTERVAL_MILLIS = 7L * 24 * 60 * 60 * 1000

        /** Tombstone (deleted=true) yang sudah lebih dari 7 hari sejak ditandai. Dibuang dari data dan berkas. */
        fun isTombstoneExpired(entry: PersonalDictionaryEntry, nowMillis: Long): Boolean =
            entry.deleted && nowMillis - entry.updatedAtMillis >= TOMBSTONE_CLEANUP_INTERVAL_MILLIS

        fun tombstoneCleanupDue(lastCleanupMillis: Long, nowMillis: Long): Boolean =
            nowMillis - lastCleanupMillis >= TOMBSTONE_CLEANUP_INTERVAL_MILLIS
        const val FOLDER_BALASAN_CEPAT = "snip"


        fun isSnipEntry(entry: PersonalDictionaryEntry): Boolean =
            !entry.deleted && normalizeFolderPath(entry.folder) == FOLDER_BALASAN_CEPAT

        /**
         * Entri asal snip: aktif/tombstone di folder snip, atau di Sampah dengan
         * trashedFrom snip. Hanya entri ini yang boleh ditimpa berkas cadangan;
         * folder lain (pwd/env/mfa/phrs/tmp) hanya digabung per entri.
         */
        fun isSnipOriginEntry(entry: PersonalDictionaryEntry): Boolean {
            val folder = normalizeFolderPath(entry.folder)
            if (folder == FOLDER_BALASAN_CEPAT) return true
            if (folder != FOLDER_SAMPAH) return false
            val originPath = normalizeFolderListItem(entry.trashedFrom)
            val originMain = splitSubfolderPath(originPath)?.first ?: normalizeFolderPath(originPath)
            return originMain == FOLDER_BALASAN_CEPAT
        }


        fun isEnvEntry(entry: PersonalDictionaryEntry): Boolean =
            !entry.deleted && normalizeFolderPath(entry.folder) == FOLDER_ENV

        /** Label samaran env: hanya 5 code point awal baris pertama; nilai penuh hanya di secretCipher. */
        fun envMaskedWord(value: String): String {
            val firstLine = value.trim().substringBefore('\n').trim().ifEmpty { value.trim() }
            var count = 0
            var index = 0
            while (index < firstLine.length && count < 5) {
                index += Character.charCount(firstLine.codePointAt(index))
                count++
            }
            return firstLine.substring(0, index)
        }

        /** Folder yang nilainya wajib terenkripsi: semua selain snip (totp/phrs punya jalur rahasia sendiri). */
        fun isEncryptedValueFolder(folder: String): Boolean {
            val norm = normalizeFolderPath(folder)
            return norm.isNotEmpty() && norm != FOLDER_BALASAN_CEPAT &&
                norm != FOLDER_A2F && norm != FOLDER_PHRS && norm != FOLDER_SAMPAH
        }

        fun isEncryptedValueEntry(entry: PersonalDictionaryEntry): Boolean {
            val folder = normalizeFolderPath(entry.folder)
            val origin = normalizeFolderPath(entry.trashedFrom)
            return isEncryptedValueFolder(folder) ||
                (folder == FOLDER_SAMPAH && isEncryptedValueFolder(origin))
        }

        /** Nilai terdekripsi folder terenkripsi; entri lama plaintext dibaca apa adanya untuk migrasi. */
        fun secretValueOf(entry: PersonalDictionaryEntry): String? =
            if (entry.secretCipher.isNotBlank()) {
                SecretVault.decryptSecretOrNull(entry.secretCipher)?.takeIf { it.isNotBlank() }
            } else {
                entry.word.trim().takeIf { it.isNotEmpty() }
            }

        fun envValueOf(entry: PersonalDictionaryEntry): String? = secretValueOf(entry)

        /** Benar bila entri non-snip masih menyimpan nilai plaintext di word. */
        fun isLegacyPlaintextEnv(entry: PersonalDictionaryEntry): Boolean =
            !entry.deleted && entry.secretCipher.isBlank() && entry.word.isNotBlank() &&
                isEncryptedValueEntry(entry)

        /** Migrasi entri lama: nilai dienkripsi ke secretCipher, word jadi label samaran. */
        fun migrateLegacyEnvEntry(entry: PersonalDictionaryEntry): PersonalDictionaryEntry =
            if (isLegacyPlaintextEnv(entry)) {
                val value = entry.word.trim()
                entry.copy(
                    word = envMaskedWord(value),
                    secretCipher = SecretVault.encryptSecret(value)
                )
            } else entry

        /** Folder utama yang mendukung subfolder (termasuk subfolder generator pwd/12, pwd/24). */
        val SUBFOLDER_PARENTS: Set<String> = setOf(FOLDER_KATA_SANDI, FOLDER_BALASAN_CEPAT)

        /** Folder utama yang mengizinkan pengguna menambah subfolder baru secara manual. */
        val USER_SUBFOLDER_PARENTS: Set<String> = setOf(FOLDER_BALASAN_CEPAT)

        /** Folder umum yang semua fieldnya (termasuk kata) boleh diubah setelah disimpan. */
        val OPEN_FIELD_FOLDERS = setOf(FOLDER_BALASAN_CEPAT, FOLDER_ENV)
        private val EMAIL_REGEX = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")
        private val WHITESPACE_REGEX = Regex("\\s+")
        private val WEB_PREFIX_REGEX = Regex("^(https://www\\.|https://|www\\.)", RegexOption.IGNORE_CASE)

        /**
         * Buang awalan web di awal entri: "https://www.", "https://", atau "www." (tanpa membedakan huruf).
         * "https://www.northwind.test/a" -> "northwind.test/a". Teks lain tidak diubah.
         */
        internal fun stripWebPrefix(word: String): String {
            val stripped = WEB_PREFIX_REGEX.replaceFirst(word, "")
            return if (stripped == word) word else stripped.trim()
        }

        val PRIMARY_FOLDERS: List<String> = listOf(
            FOLDER_BALASAN_CEPAT,
            FOLDER_A2F,
            FOLDER_KATA_SANDI,
            FOLDER_ENV,
            FOLDER_PHRS,
            FOLDER_SAMPAH
        )
        private val PRIMARY_FOLDER_SET: Set<String> = PRIMARY_FOLDERS.toHashSet()

        /**
         * Dasar pintasan otomatis (prefix folder + huruf).
         * pwd + huruf/angka pertama kata (Github -> pwdg)
         * mfa + nama domain utama tanpa TLD + huruf pertama email (word = "email\nwebsite"; budi@x.com + github.com -> mfagithubb; myaccount.google.com + anisa@x.com -> mfagooglea). Huruf pertama yang dipakai adalah huruf atau angka pertama email, kecil. Kosong jika website kosong.
         * phrs + huruf pertama kata pertama frasa (judul = "kata pertama\nlabel"; abandon -> phrsa).
         */
        fun autoShortcut(folder: String, word: String): String {
            val w = word.trim()
            return when (normalizeFolderPath(folder)) {
                FOLDER_KATA_SANDI -> w.firstOrNull { it.isLetterOrDigit() }
                    ?.lowercaseChar()?.let { "$FOLDER_KATA_SANDI$it" }.orEmpty()
                FOLDER_PHRS -> Bip39.firstWord(w.substringBefore('\n')).firstOrNull()
                    ?.let { "$FOLDER_PHRS$it" }.orEmpty()
                FOLDER_A2F -> {
                    val label = accountDomainLabelOf(w)
                    val letter = accountLetterOf(accountEmailOf(folder, w))
                    if (label.isEmpty()) "" else "$FOLDER_A2F$label${letter ?: ""}"
                }
                else -> ""
            }
        }

        /** Alamat email yang ditampilkan di bilah saran A2F: dipotong supaya tetap satu baris. */
        fun shortA2fEmail(email: String, maxChars: Int = 16): String {
            val clean = email.trim()
            return if (clean.length <= maxChars) clean else clean.take(maxChars - 1) + "\u2026"
        }

        /**
         * Email akun totp (baris pertama, "email\nwebsite"). Kosong jika tidak ada.
         */
        fun accountEmailOf(folder: String, word: String): String {
            val parts = word.split('\n')
            val raw = when (normalizeFolderPath(folder)) {
                FOLDER_A2F -> parts.getOrElse(0) { "" }
                else -> ""
            }
            return raw.trim()
        }

        /** Label domain utama akun totp (baris kedua). Kosong jika tanpa website. "google.com" -> "google". */
        fun accountDomainLabelOf(word: String): String {
            val domain = normalizeWebsiteDomain(word.split('\n').getOrElse(1) { "" })
            return if (domain.isEmpty()) "" else mainDomainLabel(domain)
        }

        /** Huruf atau angka pertama email, kecil. Null jika email kosong atau tidak punya huruf/angka. */
        fun accountLetterOf(email: String): Char? =
            email.trim().firstOrNull { it.isLetterOrDigit() }?.lowercaseChar()

        /** Label kedua-tingkat yang diikuti TLD 2 huruf negara (co.uk, com.au). */
        private val SECOND_LEVEL_LABELS = setOf("co", "com", "net", "org", "gov", "ac", "edu", "or", "ne", "go")

        /**
         * Kunci urut untuk entri A2F yang punya website: nama domain utama tanpa TLD.
         * "google.com" -> "google"; "bbc.co.uk" -> "bbc". Entri lain, atau tanpa website, -> "".
         */
        fun mainDomainSortKey(entry: PersonalDictionaryEntry): String {
            val norm = normalizeFolderPath(entry.folder)
            if (norm != FOLDER_A2F) return ""
            val domain = normalizeWebsiteDomain(entry.word.split('\n').getOrElse(1) { "" })
            if (domain.isEmpty()) return ""
            return mainDomainLabel(domain)
        }

        /** Nama domain utama tanpa TLD dari domain yang sudah dinormalisasi: "google.com" -> "google", "bbc.co.uk" -> "bbc". */
        fun mainDomainLabel(domain: String): String {
            val labels = domain.split('.')
            val index = when {
                labels.size >= 3 && labels[labels.size - 2] in SECOND_LEVEL_LABELS -> labels.size - 3
                labels.size >= 2 -> labels.size - 2
                else -> 0
            }
            return labels[index]
        }

        /**
         * Simpan website hanya sebagai domain utama. Scheme, user info, path, port, dan subdomain dibuang.
         * "https://myaccount.google.com/" -> "google.com"; "www.bbc.co.uk/news" -> "bbc.co.uk".
         */
        fun normalizeWebsiteDomain(site: String): String {
            val labels = websiteHostOf(site).split('.').filter { it.isNotEmpty() }
            if (labels.size <= 2) return labels.joinToString(".")
            val sld = labels[labels.size - 2]
            val tld = labels.last()
            return if (sld in SECOND_LEVEL_LABELS && tld.length == 2 && labels.size >= 3) {
                labels.takeLast(3).joinToString(".")
            } else {
                labels.takeLast(2).joinToString(".")
            }
        }

        /** Bagian host dari website: scheme, user info, path, query, port dibuang. Huruf kecil. */
        private fun websiteHostOf(site: String): String =
            site.trim().lowercase(Locale.ROOT)
                .substringAfter("://", site.trim().lowercase(Locale.ROOT))
                .substringBefore('/')
                .substringBefore('?')
                .substringBefore('#')
                .substringAfterLast('@')
                .substringBefore(':')
                .trim('.')

        fun isPrimaryFolder(name: String?): Boolean {
            val norm = normalizeFolderPath(name)
            return norm in PRIMARY_FOLDERS
        }

        /** Folder auto-pintasan: pintasan dibuat ulang saat entri ditambah atau diubah di sini. */
        private val AUTO_SHORTCUT_FOLDERS = setOf(FOLDER_KATA_SANDI, FOLDER_PHRS, FOLDER_A2F)

        /** Folder dengan pintasan otomatis yang tidak bisa diedit langsung. */
        fun isShortcutLockedFolder(folder: String): Boolean = normalizeFolderPath(folder) in AUTO_SHORTCUT_FOLDERS

        /** Benar bila kolom pintasan tidak ditampilkan untuk folder ini (pintasan otomatis). */
        fun hidesShortcutField(folder: String): Boolean =
            isShortcutLockedFolder(folder)

        /** Nama subfolder permanen milik generator kata sandi ("12", "24"). */
        val GENERATOR_SUBFOLDER_NAMES: Set<String> =
            PasswordGenerator.LENGTH_OPTIONS.map { it.toString() }.toSet()

        fun generatorSubfolderPath(length: Int): String =
            subfolderPath(FOLDER_KATA_SANDI, length.toString())

        fun isPermanentGeneratorSubfolder(path: String?): Boolean {
            val norm = normalizeFolderListItem(path)
            val (parent, name) = splitSubfolderPath(norm) ?: return false
            return parent == FOLDER_KATA_SANDI && name in GENERATOR_SUBFOLDER_NAMES
        }

        fun isPermanentGeneratorEntry(entry: PersonalDictionaryEntry): Boolean =
            !entry.deleted && isPermanentGeneratorSubfolder(entryFolderPath(entry))

        fun completedGeneratorLengths(entries: List<PersonalDictionaryEntry>): Set<Int> =
            PasswordGenerator.LENGTH_OPTIONS.filterTo(LinkedHashSet()) { len ->
                val targetName = len.toString()
                val letters = entries
                    .asSequence()
                    .filter {
                        !it.deleted &&
                            normalizeFolderPath(it.folder) == FOLDER_KATA_SANDI &&
                            it.subfolder.equals(targetName, ignoreCase = true)
                    }
                    .mapNotNull { it.word.trim().firstOrNull()?.lowercaseChar() }
                    .filter { it in 'a'..'z' }
                    .toSet()
                letters.size == 26
            }

        fun allGeneratorLengthsCompleted(entries: List<PersonalDictionaryEntry>): Boolean =
            completedGeneratorLengths(entries).containsAll(PasswordGenerator.LENGTH_OPTIONS)

        /**
         * Entri pwd aktif dari berkas lain yang cocok dengan pola kata sandi generator
         * diarahkan ke subfolder panjangnya ("8", "12", atau "24") saat digabung.
         */
        internal fun normalizeIncomingGeneratorEntry(entry: PersonalDictionaryEntry): PersonalDictionaryEntry {
            if (entry.deleted || normalizeFolderPath(entry.folder) != FOLDER_KATA_SANDI) return entry
            val matchedLen = PasswordGenerator.matchedLengthOption(entry.word) ?: return entry
            val targetSub = matchedLen.toString()
            val expectedShortcut = autoShortcut(FOLDER_KATA_SANDI, entry.word)
            return if (entry.subfolder == targetSub && entry.shortcut == expectedShortcut) {
                entry
            } else {
                entry.copy(folder = FOLDER_KATA_SANDI, subfolder = targetSub, shortcut = expectedShortcut)
            }
        }

        /**
         * Hanya subfolder panjang permanen generator ("pwd/12", "pwd/24") yang boleh
         * menerima kata sandi dari generator.
         */
        fun acceptsGeneratedPasswords(folder: String): Boolean =
            isPermanentGeneratorSubfolder(folder)

        /** Kunci pembanding duplikat. A2F pakai email + website; entri lain pakai kata. */
        private fun duplicateKey(word: String, folder: String): String {
            val norm = normalizeFolderPath(folder)
            if (norm == FOLDER_A2F) {
                val parts = word.split('\n')
                return "$norm:" + parts.getOrElse(0) { "" }.trim().lowercase(Locale.ROOT) + "\n" +
                    parts.getOrElse(1) { "" }.trim().lowercase(Locale.ROOT)
            }
            // Nilai terenkripsi peka huruf: beda kapitalisasi = nilai berbeda.
            return if (isEncryptedValueFolder(norm)) "$norm:" + word.trim()
            else "$norm:" + word.trim().lowercase(Locale.ROOT)
        }

        /**
         * Kunci pencocokan untuk Sampah: totp tidak dicek duplikatnya, phrs memakai isi frasa terdekripsi, pwd memakai kata.
         * Kunci per folder dipisah awalannya.
         */
        private fun trashMatchKey(entry: PersonalDictionaryEntry, folder: String): String? {
            // Awalan folder: kata yang sama di folder berbeda bukan duplikat (cek per folder).
            val norm = normalizeFolderPath(folder)
            return when (norm) {
                // A2F tidak pernah dicek duplikatnya (seed hanya bisa dibuka lewat Keystore), jadi tidak punya kunci.
                FOLDER_A2F -> null
                // Frasa dicek lewat isinya (terdekripsi), bukan judulnya.
                FOLDER_PHRS -> frasaPhraseOf(entry)?.let { frasaPhraseKey(it) }
                FOLDER_ENV, FOLDER_KATA_SANDI -> secretValueOf(entry)?.trim()
                    ?.takeIf { it.isNotEmpty() }
                    ?.let { "$norm:kata:$it" }
                else -> (if (isEncryptedValueFolder(norm)) secretValueOf(entry).orEmpty() else entry.word)
                    .trim().lowercase(Locale.ROOT)
                    .takeIf { it.isNotEmpty() }
                    ?.let { "$norm:kata:$it" }
            }
        }

        /**
         * Kunci pencocokan semua entri aktif (bukan Sampah). Dihitung sekali per aksi:
         * dekripsi seed A2F memakai Keystore, jadi jangan diulang untuk setiap entri Sampah.
         */
        fun activeTrashMatchKeys(all: List<PersonalDictionaryEntry>): Set<String> {
            val keys = HashSet<String>()
            for (other in all) {
                if (other.deleted || normalizeFolderPath(other.folder) == FOLDER_SAMPAH) continue
                trashMatchKey(other, other.folder)?.let { keys.add(it) }
            }
            return keys
        }

        /** Frasa BIP39 yang sudah dibuka dari secretCipher, dalam bentuk normal. Null jika tidak bisa dibaca atau tidak valid. */
        internal fun frasaPhraseOf(entry: PersonalDictionaryEntry): String? {
            if (entry.secretCipher.isBlank()) return null
            val phrase = SecretVault.decryptSecretOrNull(entry.secretCipher)
                ?.let { Bip39.normalizePhrase(it) } ?: return null
            return phrase.takeIf { Bip39.isValidPhrase(it) }
        }

        /** Kunci duplikat frasa: frasa yang sama (tanpa peduli huruf dan spasi ganda) dianggap satu. */
        internal fun frasaPhraseKey(phrase: String): String = "$FOLDER_PHRS:kata:" + Bip39.normalizePhrase(phrase)

        /** Nama subfolder: "/" dan "\\" jadi spasi, spasi berlebih dibuang. "." dan ".." ditolak (kosong). */
        fun normalizeSubfolderName(raw: String?): String {
            if (raw.isNullOrBlank()) return ""
            val cleaned = raw.replace('\\', ' ')
                .replace('/', ' ')
                .trim()
                .replace(WHITESPACE_REGEX, " ")
            if (cleaned.isEmpty() || cleaned == "." || cleaned == "..") return ""
            return cleaned
        }

        /** Jalur subfolder "pwd/Nama" atau "snip/Nama". Kosong jika induk bukan folder yang boleh punya subfolder, atau nama kosong. */
        fun subfolderPath(parent: String, name: String): String {
            val normParent = normalizeFolderPath(parent)
            if (normParent !in SUBFOLDER_PARENTS) return ""
            val normName = normalizeSubfolderName(name)
            return if (normName.isEmpty()) "" else "$normParent/$normName"
        }

        /** Pecah jalur "pwd/Nama" menjadi induk dan nama. Null jika bukan jalur subfolder yang sah. */
        fun splitSubfolderPath(path: String): Pair<String, String>? {
            val slash = path.indexOf('/')
            if (slash < 0) return null
            val parent = normalizeFolderPath(path.substring(0, slash))
            if (parent !in SUBFOLDER_PARENTS) return null
            val name = normalizeSubfolderName(path.substring(slash + 1))
            return if (name.isEmpty()) null else parent to name
        }

        /** Folder induk untuk jalur subfolder, atau kosong jika jalur itu folder utama. */
        fun parentFolderOf(path: String): String = splitSubfolderPath(path)?.first.orEmpty()

        /** Satu item daftar folder: jalur subfolder dipertahankan, selain itu sama seperti [normalizeFolderPath]. */
        fun normalizeFolderListItem(raw: String?): String {
            if (raw != null) {
                splitSubfolderPath(raw.trim())?.let { (parent, name) -> return "$parent/$name" }
            }
            return normalizeFolderPath(raw)
        }

        /** Jalur tempat entri berada: "pwd/Nama" jika ada subfolder, selain itu folder utama. */
        fun entryFolderPath(entry: PersonalDictionaryEntry): String {
            val folder = normalizeFolderPath(entry.folder)
            if (folder in SUBFOLDER_PARENTS && entry.subfolder.isNotBlank()) {
                return subfolderPath(folder, entry.subfolder).ifEmpty { folder }
            }
            return folder
        }

        /**
         * Entri dengan folder dan subfolder yang sudah dinormalisasi. Subfolder hanya dipakai di pwd dan snip.
         * Tombstone (deleted) tidak diubah subfolder-nya agar format cadangan tetap sah.
         */
        fun normalizeEntryFolder(entry: PersonalDictionaryEntry): PersonalDictionaryEntry {
            val folder = normalizeFolderPath(entry.folder)
            val subfolder = when {
                folder in SUBFOLDER_PARENTS -> normalizeSubfolderName(entry.subfolder)
                else -> ""
            }
            return if (folder == entry.folder && subfolder == entry.subfolder) entry
            else entry.copy(folder = folder, subfolder = subfolder)
        }

        /**
         * Entri aktif di folder [parent] yang boleh pindah ke subfolder [name]. Nama kosong = folder utama [parent].
         * Entri di subfolder permanen generator (pwd/12, pwd/24) tidak boleh dipindah keluar,
         * dan entri dari luar tidak boleh dipindah masuk ke subfolder permanen generator.
         */
        fun movableToSubfolder(entry: PersonalDictionaryEntry, parent: String, name: String): Boolean {
            val normParent = normalizeFolderPath(parent)
            val normName = normalizeSubfolderName(name)
            val targetPath = if (normName.isEmpty()) normParent else subfolderPath(normParent, normName)
            if (isPermanentGeneratorEntry(entry) || isPermanentGeneratorSubfolder(targetPath)) return false
            return !entry.deleted &&
                normParent in SUBFOLDER_PARENTS &&
                normalizeFolderPath(entry.folder) == normParent &&
                !entry.subfolder.equals(normName, ignoreCase = true)
        }

        /** Nama subfolder baru dari input: boleh berupa nama saja atau jalur "induk/Nama" dengan induk yang sama. */
        fun subfolderNameFromInput(parent: String, input: String): String {
            val fromPath = splitSubfolderPath(input)?.takeIf { it.first == normalizeFolderPath(parent) }?.second
            return normalizeSubfolderName(fromPath ?: input)
        }

        fun normalizeFolderPath(raw: String?): String {
            if (raw.isNullOrBlank()) return ""
            val cleaned = raw.replace('\\', ' ')
                .replace('/', ' ')
                .trim()
                .replace(WHITESPACE_REGEX, " ")
            if (cleaned.isEmpty() || cleaned == "." || cleaned == "..") return ""
            val lower = cleaned.lowercase(Locale.ROOT)
            // Hanya kode folder utama yang dikenali (tanpa memperhatikan huruf besar/kecil); nama lain tetap folder kustom.
            if (lower in PRIMARY_FOLDER_SET) return lower
            return cleaned
        }

        /** True jika [path] sama dengan [parent] atau berada di dalamnya (subfolder "parent/Nama"). Perbandingan jalur utuh. */
        fun isSameOrDescendantFolder(path: String, parent: String): Boolean {
            val normPath = normalizeFolderListItem(path)
            val normParent = normalizeFolderListItem(parent)
            if (normParent.isEmpty() || normPath.isEmpty()) return false
            return normPath == normParent || normPath.startsWith("$normParent/")
        }

        fun rewriteFolderPrefix(path: String, oldPrefix: String, newPrefix: String): String {
            val normPath = normalizeFolderListItem(path)
            val normOld = normalizeFolderPath(oldPrefix)
            val normNew = normalizeFolderPath(newPrefix)
            if (normOld.isEmpty() || normNew.isEmpty()) return normPath
            return if (normPath == normOld) normNew else normPath
        }

        /**
         * Preserves ordered single-level folder list (no subfolders):
         * - 6 permanent primary folders pinned at top in exact order (kode folder):
         *   snip, mfa, pwd, env, phrs, tmp.
         * - Subfolder permanen generator pwd/12, pwd/24 mengikuti folder utama bila ada.
         * - All other custom folders preserve existing order (newest-first on creation).
         */
        fun normalizeOrderedFolders(
            explicitFolders: List<String>,
            entries: List<PersonalDictionaryEntry>
        ): List<String> {
            val orderedAll = linkedSetOf<String>()
            val seenSubfolderLower = HashSet<String>()
            orderedAll.addAll(PRIMARY_FOLDERS)

            fun addFolderPath(norm: String) {
                if (norm.isEmpty()) return
                if (splitSubfolderPath(norm) != null) {
                    if (seenSubfolderLower.add(norm.lowercase(Locale.ROOT))) orderedAll.add(norm)
                } else {
                    orderedAll.add(norm)
                }
            }

            explicitFolders.forEach { raw ->
                addFolderPath(normalizeFolderListItem(raw))
            }
            entries.forEach { entry ->
                if (!entry.deleted && entry.folder.isNotBlank()) {
                    addFolderPath(entryFolderPath(normalizeEntryFolder(entry)))
                }
            }

            val permanentOrder = PasswordGenerator.LENGTH_OPTIONS.map { generatorSubfolderPath(it) }
            val result = ArrayList<String>(orderedAll.size)
            PRIMARY_FOLDERS.forEach { p ->
                if (orderedAll.contains(p)) result.add(p)
            }
            permanentOrder.forEach { p ->
                if (orderedAll.contains(p)) result.add(p)
            }
            orderedAll.forEach { path ->
                if (path !in PRIMARY_FOLDERS && path !in permanentOrder) {
                    result.add(path)
                }
            }
            return result
        }

        fun prependFoldersToStorage(
            existingFolders: List<String>,
            newFolderPaths: List<String>,
            entries: List<PersonalDictionaryEntry>
        ): List<String> {
            val existingNorm = existingFolders.map(::normalizeFolderListItem).filter { it.isNotEmpty() }
            val existingSet = existingNorm.toHashSet()
            val addedInOrder = linkedSetOf<String>()
            newFolderPaths.asReversed().forEach { raw ->
                val norm = normalizeFolderListItem(raw)
                if (norm.isNotEmpty() && !existingSet.contains(norm)) {
                    addedInOrder.add(norm)
                }
            }
            // Newly created custom folders go before existing custom folders (folder utama tetap di atas lewat normalizeOrderedFolders)
            val combined = addedInOrder.toList() + existingNorm
            return normalizeOrderedFolders(combined, entries)
        }

        fun mergeDictionaryLists(
            local: List<PersonalDictionaryEntry>,
            remote: List<PersonalDictionaryEntry>
        ): List<PersonalDictionaryEntry> {
            val byId = linkedMapOf<String, PersonalDictionaryEntry>()
            for (item in local) {
                byId[item.id] = item
            }
            for (remoteItem in remote) {
                val existing = byId[remoteItem.id]
                // Entri snip dari cadangan tidak boleh menimpa entri folder lain ber-id sama.
                if (existing != null && !isSnipOriginEntry(existing) &&
                    normalizeFolderPath(remoteItem.folder) == FOLDER_BALASAN_CEPAT && !remoteItem.deleted
                ) continue
                if (shouldUseBackupEntry(existing, remoteItem)) {
                    byId[remoteItem.id] = if (existing == null) remoteItem else remoteItem.copy(
                        secretCipher = remoteItem.secretCipher.ifEmpty { existing.secretCipher },
                        totpHistory = remoteItem.totpHistory.ifEmpty { existing.totpHistory },
                        envHistory = remoteItem.envHistory.ifEmpty { existing.envHistory },
                        passkeyId = remoteItem.passkeyId.ifEmpty { existing.passkeyId },
                        passkeyIds = remoteItem.passkeyIds.ifEmpty { existing.passkeyIds },
                        passkeyHistory = remoteItem.passkeyHistory.ifEmpty { existing.passkeyHistory }
                    )
                }
            }
            return byId.values.map { normalizeEntryFolder(it) }
        }

        private fun shouldUseBackupEntry(local: PersonalDictionaryEntry?, incoming: PersonalDictionaryEntry): Boolean {
            if (local != null && isPermanentGeneratorEntry(local) && incoming.deleted) return false
            return local == null || incoming.updatedAtMillis > local.updatedAtMillis ||
                (incoming.updatedAtMillis == local.updatedAtMillis && incoming.deleted && !local.deleted)
        }

        private class CachedGeminiKey(val plainKey: String?)

        private val geminiKeyCache = Collections.synchronizedMap(
            WeakHashMap<DataStore<Preferences>, CachedGeminiKey>()
        )
    }
}
