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
import runee.`fun`.keyboard.model.PersonalDictionaryEntry
import runee.`fun`.keyboard.model.SyncLocalState
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.Dispatchers
import java.util.Locale
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.withContext
import java.util.UUID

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
        val DEVICE_BACKUP_TREE_URI = stringPreferencesKey("device_backup_tree_uri")
        val DEVICE_BACKUP_PASSWORD_CIPHER = stringPreferencesKey("device_backup_password_cipher")
        val PENDING_CHANGES = booleanPreferencesKey("pending_changes")
        val SUGGESTION_LAST_USED_JSON = stringPreferencesKey("suggestion_last_used_json")
    }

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
                updatedAtMillis = prefs[Keys.SETTINGS_UPDATED_AT] ?: 0L
            )
        }
        .distinctUntilChanged()

    val suggestionLastUsedFlow: Flow<Map<String, Long>> = dataStore.data
        .map { prefs -> parseUsageMap(prefs[Keys.SUGGESTION_LAST_USED_JSON]) }
        .distinctUntilChanged()

    val dictionaryFlow: Flow<List<PersonalDictionaryEntry>> = dataStore.data
        .map { prefs -> prefs[Keys.DICTIONARY_JSON] }
        .distinctUntilChanged()
        // Pembersihan Sampah dijalankan tiap dictionary mulai dibaca (app dibuka atau IME dimulai),
        // jadi entri yang sudah lewat 3 hari tidak pernah ikut terbaca.
        .onStart { runCatching { purgeExpiredTrash() } }
        .map { raw ->
            val list = if (raw.isNullOrBlank()) {
                emptyList<PersonalDictionaryEntry>()
            } else {
                runCatching { dictListAdapter.fromJson(raw) }.getOrNull() ?: emptyList<PersonalDictionaryEntry>()
            }.map { entry -> normalizeEntryFolder(entry) }
            java.util.Collections.unmodifiableList(list)
        }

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

    suspend fun getCurrentSettings(): KeyboardSettings = settingsFlow.first()

    suspend fun getCurrentDictionary(): List<PersonalDictionaryEntry> = dictionaryFlow.first()

    suspend fun getCurrentSyncLocalState(): SyncLocalState = syncLocalStateFlow.first()

    private fun parseDictionaryList(raw: String?): List<PersonalDictionaryEntry> {
        val list = if (raw.isNullOrBlank()) {
            emptyList<PersonalDictionaryEntry>()
        } else {
            runCatching { dictListAdapter.fromJson(raw) }.getOrNull() ?: emptyList<PersonalDictionaryEntry>()
        }
        return dedupeById(list).map { entry -> normalizeEntryFolder(entry) }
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
                updatedAtMillis = prefs[Keys.SETTINGS_UPDATED_AT] ?: 0L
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
        note: String = ""
    ) {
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
            if (existing != null && targetFolder == FOLDER_ENV && trimmedWord.isNotEmpty() && trimmedWord != existing.word) {
                throw IllegalArgumentException(KeyboardApp.getString(R.string.err_env_locked))
            }
            val isA2f = targetFolder == FOLDER_A2F
            val isFrasa = targetFolder == FOLDER_PHRS
            // Subfolder hanya ditentukan saat entri baru dibuat; entri yang sudah ada tetap di subfolder-nya.
            val targetSubfolder = if (existing != null) existing.subfolder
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
                require(cleanSite.isNotBlank()) { KeyboardApp.getString(R.string.err_a2f_site_required) }
                if (existing == null) {
                    require(EMAIL_REGEX.matches(cleanEmail)) { KeyboardApp.getString(R.string.err_a2f_email_required) }
                    require(!secretCipher.isNullOrBlank() && SecretVault.decryptOrNull(secretCipher) != null) { KeyboardApp.getString(R.string.err_a2f_seed_required) }
                    wordStored = "$cleanEmail\n$cleanSite"
                    cipher = secretCipher
                } else {
                    // Website hanya bisa diisi selama masih kosong; setelah itu terkunci.
                    // Email dan seed tetap dari entri asli.
                    require(secretCipher == null) { KeyboardApp.getString(R.string.err_a2f_seed_locked) }
                    val savedSite = normalizeWebsiteDomain(existing.word.split('\n').getOrElse(1) { "" })
                    require(savedSite.isBlank() || savedSite == cleanSite) { KeyboardApp.getString(R.string.err_a2f_site_locked) }
                    wordStored = "${existing.word.substringBefore('\n')}\n$cleanSite"
                    cipher = existing.secretCipher
                }
            } else if (existing != null && normalizeFolderPath(existing.folder) !in OPEN_FIELD_FOLDERS) {
                // Entri tersimpan terkunci.
                wordStored = existing.word
            } else {
                // snip: alamat https:// disimpan utuh (ikon buka browser). Awalan lain (www.) tetap dibuang.
                wordStored = if (targetFolder == FOLDER_BALASAN_CEPAT) {
                    if (SnipUrl.toUrl(trimmedWord) != null) trimmedWord else stripWebPrefix(trimmedWord)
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
                if (targetFolder == FOLDER_NOMOR &&
                    (existing == null || normalizeFolderPath(existing.folder) != FOLDER_NOMOR || wordStored != existing.word)
                ) {
                    require(wordStored.count { it.isDigit() } >= MIN_NOMOR_DIGITS) {
                        KeyboardApp.getString(R.string.err_number_min, MIN_NOMOR_DIGITS)
                    }
                }
            }

            // Filter duplikat: entri baru (atau kata yang diubah) tidak boleh sama dengan entri aktif.
            // Frasa dicek lewat isi frasa di blok di atas, bukan judulnya.
            if (!isFrasa && (existing == null || wordStored != existing.word)) {
                val dupKey = duplicateKey(wordStored, targetFolder)
                require(current.none { other ->
                    other.id != id && !other.deleted && normalizeFolderPath(other.folder) != FOLDER_SAMPAH &&
                        duplicateKey(other.word, other.folder) == dupKey
                }) { KeyboardApp.getString(R.string.err_entry_exists) }
            }

            val automatic = isShortcutLockedFolder(targetFolder)
            val finalShortcut = if (automatic) autoShortcut(targetFolder, wordStored) else trimmedShortcut
            if (isA2f) require(finalShortcut.isNotEmpty()) { KeyboardApp.getString(R.string.err_a2f_shortcut_from_site) }
            val entry = PersonalDictionaryEntry(
                id = id,
                word = wordStored,
                shortcut = finalShortcut,
                folder = targetFolder,
                language = language,
                updatedAtMillis = now,
                deleted = false,
                secretCipher = if (isA2f || isFrasa) cipher else "",
                trashedFrom = "",
                subfolder = targetSubfolder,
                note = note.trim()
            )
            val updatedList = current.filterNot { it.id == id } + entry
            prefs[Keys.DICTIONARY_JSON] = dictListAdapter.toJson(updatedList)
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
                .mapTo(HashSet()) { duplicateKey(it.word, it.folder) }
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
                    word = word,
                    // Pwd memakai pintasan otomatis (pwd + huruf awal); folder lain tidak punya pintasan wajib.
                    shortcut = if (isShortcutLockedFolder(targetFolder)) autoShortcut(targetFolder, word) else "",
                    folder = targetFolder,
                    language = language,
                    updatedAtMillis = now,
                    deleted = false,
                    secretCipher = "",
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
     * secara berurutan (8, 12, 24) ke subfolder permanen pwd/8, pwd/12, pwd/24.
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
                .mapTo(HashSet()) { duplicateKey(it.word, it.folder) }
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

    /** Buat subfolder di dalam folder utama pwd atau snip. Nama yang sama (tanpa peduli huruf) tidak dibuat ulang. */
    suspend fun createSubfolder(parent: String, name: String) {
        val path = subfolderPath(parent, name)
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
            .filter { it.isNotEmpty() && !isPrimaryFolder(it) && !isPermanentGeneratorSubfolder(it) }
            .toSet()
        if (entryIds.isEmpty() && normFolders.isEmpty()) return
        val now = System.currentTimeMillis()
        dataStore.edit { prefs ->
            val currentEntries = parseDictionaryList(prefs[Keys.DICTIONARY_JSON])
            val updatedEntries = moveToTrash(currentEntries, entryIds, normFolders, now)
            val remainingFolders = parseFolderList(prefs[Keys.FOLDERS_JSON]).filterNot {
                normalizeFolderListItem(it) in normFolders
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
                // Frasa tidak bisa dibaca atau sudah ada aktif di folder frasa: tetap di Sampah.
                if (target == FOLDER_PHRS) {
                    val key = frasaPhraseOf(e)?.let { frasaPhraseKey(it) } ?: continue
                    if (!activeKeys.add(key)) continue
                }
                val shortcut = if (isShortcutLockedFolder(target)) autoShortcut(target, e.word)
                else e.shortcut.trim().lowercase(Locale.ROOT)
                updated[i] = e.copy(folder = target, trashedFrom = "", subfolder = subfolder, shortcut = shortcut, updatedAtMillis = now)
                if (origin.isNotEmpty()) restoredTargets.add(origin)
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
        if (!entry.deleted && norm != FOLDER_SAMPAH && !isPermanentGeneratorEntry(entry) && (entry.id in ids || entryFolderPath(entry) in folders)) {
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
        if (remote == null) return snapshot(dataStore.data.first())
        return snapshot(dataStore.edit { prefs ->
            val local = snapshot(prefs)
            val entries = local.entries.associateByTo(linkedMapOf()) { it.id }
            val activeGeneratorWords = entries.values
                .filter { isPermanentGeneratorEntry(it) }
                .mapTo(HashSet()) { duplicateKey(it.word, entryFolderPath(it)) }
            for (record in remote.entries) {
                val incoming = normalizeIncomingGeneratorEntry(record.entry)
                val existing = entries[incoming.id]
                if (existing != null && !existing.deleted && !incoming.deleted) {
                    require(secretKindOf(existing) == secretKindOf(incoming)) {
                        KeyboardApp.getString(R.string.err_backup_id_conflict_a2f)
                    }
                }
                if (existing == null && !incoming.deleted && isPermanentGeneratorEntry(incoming)) {
                    val genKey = duplicateKey(incoming.word, entryFolderPath(incoming))
                    if (!activeGeneratorWords.add(genKey)) continue
                }
                if (shouldUseBackupEntry(existing, incoming)) {
                    val kind = secretKindOf(incoming)
                    val seed = record.seed
                    val localCipher = existing?.secretCipher.orEmpty().takeIf {
                        kind != null && seed != null && kind.decryptOrNull(it) == seed && SecretVault.isDeviceCipher(it)
                    }
                    val cipher = if (kind == null || seed == null) "" else localCipher ?: kind.encrypt(seed)
                    entries[incoming.id] = incoming.copy(secretCipher = cipher)
                }
            }
            val merged = entries.values.toList()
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

    suspend fun replaceDictionaryAndFolders(
        entries: List<PersonalDictionaryEntry>,
        folders: List<String> = emptyList()
    ): Pair<List<PersonalDictionaryEntry>, List<String>> {
        var normalizedEntries = entries.map { entry -> normalizeEntryFolder(entry) }
        var normalizedFolders = normalizeOrderedFolders(folders, normalizedEntries)
        dataStore.edit { prefs ->
            // Generic automatic backups must not remove local secret entries (A2F seed, frasa BIP39).
            val existingSecret = parseDictionaryList(prefs[Keys.DICTIONARY_JSON]).filter { secretKindOf(it) != null }
            val protectedIds = existingSecret.map { it.id }.toSet()
            require(normalizedEntries.none { it.id in protectedIds && secretKindOf(it) == null }) { KeyboardApp.getString(R.string.err_backup_id_conflict_secret) }
            // Automatic backup is never an authority for secrets, even when IDs match.
            normalizedEntries = normalizedEntries.filter { secretKindOf(it) == null } + existingSecret
            normalizedFolders = normalizeOrderedFolders(folders, normalizedEntries)
            prefs[Keys.DICTIONARY_JSON] = dictListAdapter.toJson(normalizedEntries)
            prefs[Keys.FOLDERS_JSON] = stringListAdapter.toJson(normalizedFolders)
            prefs[Keys.PENDING_CHANGES] = false
        }
        return normalizedEntries to normalizedFolders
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

    suspend fun saveDeviceBackupTreeUri(treeUri: String) {
        dataStore.edit { prefs ->
            if (prefs[Keys.DEVICE_BACKUP_TREE_URI] != treeUri) {
                prefs[Keys.DEVICE_BACKUP_TREE_URI] = treeUri
                prefs.remove(Keys.LAST_SYNCED_AT)
                prefs.remove(Keys.LAST_SYNC_MESSAGE)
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
        const val FOLDER_NOMOR = "num"
        const val FOLDER_KATA_SANDI = "pwd"
        /** Minimal panjang (karakter) entri baru atau hasil ubah isi di folder snip. */
        const val MIN_BALASAN_CEPAT_CHARS = 8
        /** Minimal panjang (karakter) kata sandi baru di folder pwd. Entri lama yang lebih pendek tetap ada. */
        const val MIN_KATA_SANDI_CHARS = 8
        /** Minimal panjang (karakter) entri baru di folder env. */
        const val MIN_ENV_CHARS = 8
        /** Entri baru di folder num (atau yang dipindah ke num) wajib punya minimal 8 digit. */
        const val MIN_NOMOR_DIGITS = 8
        /** Frasa pemulihan BIP39. Judul = kata pertama (tetap) + label opsional; frasa tersimpan terenkripsi. */
        const val FOLDER_PHRS = "phrs"
        const val FOLDER_A2F = "totp"
        const val FOLDER_ENV = "env"
        const val FOLDER_SAMPAH = "tmp"

        /**
         * Entri di Sampah dihapus otomatis setelah 3 hari sejak dipindah ke Sampah.
         * Dijalankan saat [dictionaryFlow] mulai dibaca (app dibuka atau IME dimulai), jadi entri
         * dihapus tepat 3 hari setelah dipindah, paling cepat saat app atau keyboard dibuka lagi.
         */
        const val TRASH_AUTO_PURGE_MILLIS = 3L * 24 * 60 * 60 * 1000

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

        fun isEnvEntry(entry: PersonalDictionaryEntry): Boolean =
            !entry.deleted && normalizeFolderPath(entry.folder) == FOLDER_ENV

        /** Folder utama yang boleh punya subfolder. */
        val SUBFOLDER_PARENTS: Set<String> = setOf(FOLDER_KATA_SANDI, FOLDER_BALASAN_CEPAT)

        /** Folder umum yang semua fieldnya (termasuk kata) boleh diubah setelah disimpan. */
        val OPEN_FIELD_FOLDERS = setOf(FOLDER_NOMOR, FOLDER_BALASAN_CEPAT)
        private val EMAIL_REGEX = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")
        private val WEB_PREFIX_REGEX = Regex("^(https://www\\.|https://|www\\.)", RegexOption.IGNORE_CASE)

        /**
         * Buang awalan web di awal entri: "https://www.", "https://", atau "www." (tanpa membedakan huruf).
         * "https://www.contoh.com/a" -> "contoh.com/a". Teks lain tidak diubah.
         */
        internal fun stripWebPrefix(word: String): String {
            val stripped = WEB_PREFIX_REGEX.replaceFirst(word, "")
            return if (stripped == word) word else stripped.trim()
        }

        val PRIMARY_FOLDERS: List<String> = listOf(
            FOLDER_BALASAN_CEPAT,
            FOLDER_KATA_SANDI,
            FOLDER_PHRS,
            FOLDER_NOMOR,
            FOLDER_A2F,
            FOLDER_ENV,
            FOLDER_SAMPAH
        )

        /**
         * Dasar pintasan otomatis (prefix folder + huruf).
         * pwd + huruf/angka pertama kata (Github -> pwdg)
         * totp + nama domain utama tanpa TLD + huruf pertama email (word = "email\nwebsite"; budi@x.com + github.com -> totpgithubb; myaccount.google.com + anisa@x.com -> totpgooglea). Huruf pertama yang dipakai adalah huruf atau angka pertama email, kecil. Kosong jika website kosong.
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

        /** Label kedua-tingkat yang diikuti TLD 2 huruf negara (bbc.co.uk, example.com.au). */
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

        /** Nama subfolder permanen milik generator kata sandi ("8", "12", "24"). */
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
         * Hanya subfolder panjang permanen generator ("pwd/8", "pwd/12", "pwd/24") yang boleh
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
            return "$norm:" + word.trim().lowercase(Locale.ROOT)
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
                FOLDER_KATA_SANDI -> entry.word.split('\n').firstOrNull()
                    ?.trim()?.lowercase(Locale.ROOT)
                    ?.takeIf { it.isNotEmpty() }
                    ?.let { "$norm:kata:$it" }
                else -> entry.word.trim().lowercase(Locale.ROOT)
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
                .replace(Regex("\\s+"), " ")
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

        /** Entri dengan folder dan subfolder yang sudah dinormalisasi. Subfolder hanya dipakai di pwd dan snip. */
        fun normalizeEntryFolder(entry: PersonalDictionaryEntry): PersonalDictionaryEntry {
            val folder = normalizeFolderPath(entry.folder)
            val subfolder = if (folder in SUBFOLDER_PARENTS) normalizeSubfolderName(entry.subfolder) else ""
            return if (folder == entry.folder && subfolder == entry.subfolder) entry
            else entry.copy(folder = folder, subfolder = subfolder)
        }

        /**
         * Entri aktif di folder [parent] yang boleh pindah ke subfolder [name]. Nama kosong = folder utama [parent].
         * Entri di subfolder permanen generator (pwd/8, pwd/12, pwd/24) tidak boleh dipindah keluar,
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
                .replace(Regex("\\s+"), " ")
            if (cleaned.isEmpty() || cleaned == "." || cleaned == "..") return ""
            val lower = cleaned.lowercase(Locale.ROOT)
            // Hanya kode folder utama yang dikenali (tanpa memperhatikan huruf besar/kecil); nama lain tetap folder kustom.
            PRIMARY_FOLDERS.firstOrNull { it == lower }?.let { return it }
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
         * - 7 permanent primary folders pinned at top in exact order (kode folder):
         *   snip, pwd, phrs, num, totp, env, tmp.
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
                    addFolderPath(entryFolderPath(entry))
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
                if (shouldUseBackupEntry(existing, remoteItem)) {
                    byId[remoteItem.id] = remoteItem
                }
            }
            return byId.values.toList()
        }

        private fun shouldUseBackupEntry(local: PersonalDictionaryEntry?, incoming: PersonalDictionaryEntry): Boolean {
            if (local != null && isPermanentGeneratorEntry(local) && incoming.deleted) return false
            return local == null || incoming.updatedAtMillis > local.updatedAtMillis ||
                (incoming.updatedAtMillis == local.updatedAtMillis && incoming.deleted && !local.deleted)
        }
    }
}
