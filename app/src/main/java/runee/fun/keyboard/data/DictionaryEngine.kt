package runee.`fun`.keyboard.data

import runee.`fun`.keyboard.model.PersonalDictionaryEntry
import java.util.Locale

data class SuggestionResult(
    val primaryAutoCorrect: String? = null,
    val suggestions: List<String> = emptyList(),
    /** Label chip -> teks yang disisipkan, hanya untuk chip yang isi sisipannya berbeda dari labelnya (entri multi-baris / env). */
    val insertTexts: Map<String, String> = emptyMap(),
    /** Label chip email/website dari folder totp yang tidak memicu seed kata aktif setelah disisipkan. */
    val noTrailingSpaceLabels: Set<String> = emptySet(),
    /** Label chip entri snip -> ID entri, untuk mencatat penggunaan terakhir saat chip diketuk. */
    val snipEntryIdsByLabel: Map<String, String> = emptyMap()
)

/**
 * Satu kata folder (pwd, phrs, em, env, subfolder snip) beserta ID entri asalnya.
 * [word] adalah teks yang tampil di bilah; [insertText] adalah teks yang disisipkan
 * (frasa: seluruh frasa; env dan snip: seluruh teks).
 */
data class FolderChoice(
    val entryId: String,
    val word: String,
    val insertText: String = word
)

/** Akun totp dengan label domain dan huruf pertama email yang sudah dihitung. */
private class AccountRef(val entry: PersonalDictionaryEntry, val domain: String, val letter: Char?)

object DictionaryEngine {

    private val UNMODIFIABLE_LIST_MARKER: Class<*> =
        java.util.Collections.unmodifiableList(emptyList<PersonalDictionaryEntry>()).javaClass

    private const val MAX_INDEX_PREFIX_LEN = 16
    /** Saran kata dari kamus pribadi, totp, dan email baru muncul setelah sekian karakter diketik. */
    const val MIN_PREFIX_SUGGEST_LEN = 3
    /** Jumlah karakter akhir kata sandi pwd yang ditampilkan di bilah saran; sisanya disensor dengan "…" di depan. */
    const val PWD_VISIBLE_TAIL_CHARS = 3
    /** Jumlah code point awal entri folder env yang tampil di bilah saran. */
    const val ENV_VISIBLE_CHARS = 5

    /** "em" + huruf a-z menyaring email dari folder totp yang diawali huruf itu. "em" saja tidak menampilkan email. */
    const val EMAIL_TRIGGER = "em"
    private val EMAIL_PREFIX_KEY_REGEX = Regex("^em[a-z]+$")
    private val TOTP_DOMAIN_PREFIX_KEY_REGEX = Regex("^mfa[a-z].*$")
    private val EMAIL_LINE_REGEX = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")

    private class WordIndexItem(
        val entryId: String,
        val lowerTrigger: String,
        val displayLabel: String,
        val insertText: String,
        val exactCase: Boolean,
        val isContact: Boolean,
        val isSnip: Boolean = false
    )

    /** Entri ber-pintasan manual di indeks: label tampil, teks sisipan, dan asal entrinya. */
    private class IndexedShortcut(
        val entryId: String,
        val label: String,
        val insert: String,
        val isSnip: Boolean
    )

    private class IndexedDictionary(
        val sourceIdentity: List<PersonalDictionaryEntry>,
        val isUnmodifiableSnapshot: Boolean,
        val sourceSnapshot: List<PersonalDictionaryEntry>,
        val shortcutMap: Map<String, List<IndexedShortcut>>,
        /** Awalan (minimal MIN_PREFIX_SUGGEST_LEN karakter) -> daftar (kunci pintasan manual, entri). */
        val manualShortcutsByPrefix: Map<String, List<Pair<String, IndexedShortcut>>>,
        /** Pintasan domain mfa ("mfagoogle", ...) terurut A-Z untuk pelengkapan otomatis saat mengetik mfa + huruf a-z. */
        val totpDomainShortcuts: List<String>,
        val wordsByPrefix: Map<String, List<WordIndexItem>>,
        val exactItemsByLowerTrigger: Map<String, List<WordIndexItem>>,
        /** Label huruf kecil khusus entri snip dan env (untuk hasSnipTriggerPrefix pada awalan panjang). */
        val snipLowerWords: Set<String>,
        /** Label huruf kecil kontak (email/website) dari folder totp. */
        val contactLowerWords: Set<String>,
        /** Awalan pemicu untuk semua entri di folder snip (termasuk subfolder) dan env. */
        val snipTriggerPrefixes: Set<String>,
        /** Panjang maksimum pintasan manual aktif (untuk spasi/pintasan >30 karakter). */
        val maxManualShortcutLen: Int
    )

    private class AlphaCandidate(
        val label: String,
        val insert: String,
        val isContact: Boolean,
        val lastUsedAtMillis: Long = 0L,
        /** ID entri snip asal chip ini, bila ada; dipakai mencatat penggunaan terakhir. */
        val snipEntryId: String? = null,
        /** 0 = pintasan persis, 1 = pelengkapan awalan. Tingkat relevansi tidak dicampur urutan pakai. */
        val tier: Int = 1
    )

    @Volatile
    private var cachedIndex: IndexedDictionary? = null

    fun prewarmIndex(personalEntries: List<PersonalDictionaryEntry>) {
        getOrBuildIndex(personalEntries)
    }

    /** Kata yang ditampilkan untuk entri: baris pertama. */
    fun displayWord(entry: PersonalDictionaryEntry): String = entry.word.substringBefore('\n').trim()

    private fun firstCodePoints(text: String, maxCodePoints: Int): String {
        if (text.isEmpty() || maxCodePoints <= 0) return ""
        var count = 0
        var index = 0
        while (index < text.length && count < maxCodePoints) {
            index += Character.charCount(text.codePointAt(index))
            count++
        }
        return text.substring(0, index)
    }

    /** Hanya [ENV_VISIBLE_CHARS] code point awal dari entri env untuk tampilan di bilah saran. */
    internal fun maskedEnvWord(word: String): String {
        val trimmed = word.trim()
        if (trimmed.isEmpty()) return ""
        val firstLine = trimmed.substringBefore('\n').trim().ifEmpty { trimmed }
        return firstCodePoints(firstLine, ENV_VISIBLE_CHARS)
    }

    /**
     * Benar jika [prefix] merupakan awalan dari pemicu entri di folder snip
     * (termasuk subfolder) atau env.
     */
    fun hasSnipTriggerPrefix(
        prefix: String,
        personalEntries: List<PersonalDictionaryEntry>
    ): Boolean {
        if (prefix.isEmpty() || personalEntries.isEmpty()) return false
        val lower = prefix.lowercase(Locale.ROOT)
        val index = getOrBuildIndex(personalEntries)
        if (lower.length <= MAX_INDEX_PREFIX_LEN) {
            return index.snipTriggerPrefixes.contains(lower)
        }
        val head = lower.substring(0, MAX_INDEX_PREFIX_LEN)
        if (!index.snipTriggerPrefixes.contains(head)) return false
        val bucket = index.wordsByPrefix[head] ?: return false
        return bucket.any { item ->
            index.snipLowerWords.contains(item.lowerTrigger) && item.lowerTrigger.startsWith(lower)
        }
    }

    /**
     * Benar jika [prefix] merupakan awalan (atau sama dengan) pintasan manual aktif.
     * Dipakai agar spasi dan simbol di dalam pintasan tetap dipertahankan saat mengetik.
     */
    fun hasManualShortcutPrefix(
        prefix: String,
        personalEntries: List<PersonalDictionaryEntry>
    ): Boolean {
        if (prefix.isEmpty() || personalEntries.isEmpty()) return false
        val index = getOrBuildIndex(personalEntries)
        if (index.maxManualShortcutLen == 0 || prefix.length > index.maxManualShortcutLen) return false
        val lower = prefix.lowercase(Locale.ROOT)
        return index.shortcutMap.keys.any { it.startsWith(lower) }
    }

    /** Panjang maksimum pintasan manual aktif di kamus pribadi (0 bila tidak ada). */
    fun maxManualShortcutLength(personalEntries: List<PersonalDictionaryEntry>): Int {
        if (personalEntries.isEmpty()) return 0
        return getOrBuildIndex(personalEntries).maxManualShortcutLen
    }

    /**
     * Teks yang disisipkan saat chip [label] disentuh: isi utuh untuk folder
     * snip dan env, selain itu label.
     */
    private fun insertTextOf(
        entry: PersonalDictionaryEntry,
        label: String,
        preDecryptedValue: String? = null
    ): String {
        if (SettingsRepository.isEncryptedValueEntry(entry)) {
            val value = preDecryptedValue ?: SettingsRepository.secretValueOf(entry).orEmpty()
            // pwd multi-baris: hanya baris pertama yang disisipkan (labelnya).
            return if (SettingsRepository.normalizeFolderPath(entry.folder) ==
                SettingsRepository.FOLDER_KATA_SANDI
            ) value.substringBefore('\n').trim() else value
        }
        if (!SettingsRepository.isSnipEntry(entry)) return label
        return entry.word.trim()
    }

    private fun isShortcutOnlyFolder(folder: String): Boolean {
        val norm = SettingsRepository.normalizeFolderPath(folder)
        return norm == SettingsRepository.FOLDER_KATA_SANDI ||
            norm == SettingsRepository.FOLDER_PHRS ||
            norm == SettingsRepository.FOLDER_A2F
    }

    /**
     * Entri A2F (kode 2FA) dipisah dari indeks kata biasa:
     * kode A2F hanya dibaca lewat [findA2fEntries], sementara pintasan domain ("totp...") ikut muncul otomatis di bilah saran.
     */
    fun isA2fEntry(entry: PersonalDictionaryEntry): Boolean =
        SettingsRepository.normalizeFolderPath(entry.folder) == SettingsRepository.FOLDER_A2F

    /**
     * Kata kontak yang boleh jadi saran: website, email, username, dan tiap baris identitas pada MFA (mfa).
     * Kata sandi pwd tidak pernah jadi saran.
     */
    fun contactWords(entry: PersonalDictionaryEntry): List<String> {
        val parts = entry.word.split('\n')
        val words = when (SettingsRepository.normalizeFolderPath(entry.folder)) {
            SettingsRepository.FOLDER_A2F -> buildList {
                add(parts.getOrElse(0) { "" }.trim())
                add(SettingsRepository.normalizeWebsiteDomain(parts.getOrElse(1) { "" }))
                add(entry.username.trim())
                entry.identity.lineSequence()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .forEach { add(it) }
            }
            else -> emptyList()
        }
        return words.filter { it.isNotEmpty() }.distinct()
    }

    /** Entri di Sampah tidak pernah muncul di saran. */
    fun isTrashEntry(entry: PersonalDictionaryEntry): Boolean =
        SettingsRepository.normalizeFolderPath(entry.folder) == SettingsRepository.FOLDER_SAMPAH

    /** Kunci pencatatan waktu pakai terakhir per entri (pwd dan snip). */
    fun usageEntryKey(entryId: String): String = "entry:$entryId"

    /** Kunci pencatatan waktu pakai terakhir untuk pelengkapan domain mfa ("mfagoogle"). */
    fun usageDomainKey(totpShortcut: String): String = "domain:${totpShortcut.trim().lowercase(Locale.ROOT)}"

    /** Benar jika [candidate] merupakan pintasan domain mfa aktif ("mfagoogle", ...). */
    fun isTotpDomainShortcut(
        candidate: String,
        personalEntries: List<PersonalDictionaryEntry>
    ): Boolean {
        val lower = candidate.trim().lowercase(Locale.ROOT)
        if (lower.isEmpty() || personalEntries.isEmpty()) return false
        return getOrBuildIndex(personalEntries).totpDomainShortcuts.contains(lower)
    }

    /** Urutan folder: yang paling baru diubah dulu. */
    private fun rankByRecency(entries: List<PersonalDictionaryEntry>): List<PersonalDictionaryEntry> =
        entries.sortedByDescending { it.updatedAtMillis }

    /** Urutan entri pwd di bilah saran: yang paling terakhir digunakan dulu, lalu waktu ubah terbaru. */
    private fun rankByUsageRecency(
        entries: List<PersonalDictionaryEntry>,
        usageTimestamps: Map<String, Long>
    ): List<PersonalDictionaryEntry> = entries.sortedWith(
        compareByDescending<PersonalDictionaryEntry> { usageTimestamps[usageEntryKey(it.id)] ?: 0L }
            .thenByDescending { it.updatedAtMillis }
            .thenBy { it.id }
    )

    /**
     * Akun A2F aktif yang cocok dengan [currentWord]. Bentuk kunci dan aturannya: lihat [accountMatches].
     * "mfagoogle" -> semua akun google; "mfagooglea" -> akun google yang emailnya diawali a.
     * Pintasan dihitung ulang dari isi entri, jadi kolom pintasan yang tersimpan tidak dipakai untuk mencocokkan.
     * Urutan: sesuai abjad email (tanpa membedakan huruf besar/kecil).
     */
    fun findA2fEntries(
        currentWord: String,
        personalEntries: List<PersonalDictionaryEntry>
    ): List<PersonalDictionaryEntry> {
        val matches = accountMatches(
            currentWord.trim().lowercase(Locale.ROOT),
            SettingsRepository.FOLDER_A2F,
            personalEntries
        ) { entry -> entry.secretCipher.isNotBlank() }
        return matches.sortedWith(
            compareBy<PersonalDictionaryEntry> {
                SettingsRepository.accountEmailOf(SettingsRepository.FOLDER_A2F, it.word)
                    .trim()
                    .lowercase(Locale.ROOT)
            }
                .thenBy { SettingsRepository.accountEmailOf(SettingsRepository.FOLDER_A2F, it.word).trim() }
                .thenBy { it.word.trim().lowercase(Locale.ROOT) }
                .thenBy { it.id }
        )
    }

    /**
     * Akun di [folder] (totp) yang cocok dengan [key] yang sudah huruf kecil. Kode folder = awalan pintasan.
     * - Awalan saja ("mfa") tidak cocok dengan apa pun.
     * - Awalan + label domain ("mfagoogle") cocok dengan semua akun domain itu.
     * - Awalan + label domain + satu huruf ("mfagooglea") cocok dengan akun domain itu yang huruf pertama emailnya a.
     *   Huruf ini hanya dicari kalau tidak ada domain yang labelnya persis sama dengan sisa kunci.
     * Label domain dicocokkan utuh: "mfagoogle" tidak cocok dengan domain googleplay. Akun tanpa website tidak pernah cocok.
     * Akun tanpa email tidak punya huruf, jadi tidak pernah cocok dengan kunci totp yang diakhiri huruf.
     * Entri yang dihapus atau di Sampah tidak ikut. [extraFilter] untuk syarat tambahan per entri.
     */
    private fun accountMatches(
        key: String,
        folder: String,
        personalEntries: List<PersonalDictionaryEntry>,
        extraFilter: (PersonalDictionaryEntry) -> Boolean = { true }
    ): List<PersonalDictionaryEntry> {
        if (!key.startsWith(folder)) return emptyList()
        val rest = key.substring(folder.length)
        if (rest.isEmpty()) return emptyList()
        val accounts = ArrayList<AccountRef>()
        for (entry in personalEntries) {
            if (entry.deleted || SettingsRepository.normalizeFolderPath(entry.folder) != folder || !extraFilter(entry)) continue
            val domain = SettingsRepository.accountDomainLabelOf(entry.word)
            if (domain.isEmpty()) continue
            val letter = SettingsRepository.accountLetterOf(SettingsRepository.accountEmailOf(folder, entry.word))
            accounts.add(AccountRef(entry, domain, letter))
        }
        // Awalan + domain utuh menampilkan semua akun domain itu.
        val byDomain = accounts.filter { it.domain == rest }
        if (byDomain.isNotEmpty()) return byDomain.map { it.entry }
        val domainPart = rest.dropLast(1)
        val letterPart = rest.last()
        return accounts.filter { it.domain == domainPart && it.letter == letterPart }.map { it.entry }
    }

    /** Pasangan (ID entri, kata) untuk pintasan pwd, phrs, dan em. */
    fun findPagedShortcutChoices(
        currentWord: String,
        personalEntries: List<PersonalDictionaryEntry>,
        usageTimestamps: Map<String, Long> = emptyMap()
    ): List<FolderChoice> {
        val key = currentWord.trim().lowercase(Locale.ROOT)
        // "em" + huruf (mis. "ema") menyaring email; pintasan pribadi yang persis cocok tetap didahulukan.
        if (EMAIL_PREFIX_KEY_REGEX.matches(key) && personalEntries.none { entry ->
                !entry.deleted && !isTrashEntry(entry) && (entry.shortcut.trim().equals(key, ignoreCase = true) ||
                    SettingsRepository.autoShortcut(entry.folder, entry.word).equals(key, ignoreCase = true))
            }
        ) {
            return emailChoices(personalEntries, key.removePrefix(EMAIL_TRIGGER))
        }
        // Frasa: pintasan phrs + huruf pertama kata pertama (mis. phrsa). Tampil sebagai kata pertama, sisipan seluruh frasa.
        if (key.startsWith(SettingsRepository.FOLDER_PHRS) && key.length > SettingsRepository.FOLDER_PHRS.length) {
            return frasaChoices(key, personalEntries)
        }
        // "pwd" sendiri: pintasan pribadi yang persis "pwd" (folder apa pun) juga disensor, agar sandi tidak tampil utuh di bilah.
        if (key == SettingsRepository.FOLDER_KATA_SANDI) {
            val exact = personalEntries.filter { entry ->
                !entry.deleted && !isA2fEntry(entry) && !isTrashEntry(entry) &&
                    entry.shortcut.trim().equals(key, ignoreCase = true)
            }
            return rankByUsageRecency(exact, usageTimestamps)
                .mapNotNull { entry ->
                    val value = if (SettingsRepository.isEncryptedValueEntry(entry)) {
                        SettingsRepository.secretValueOf(entry).orEmpty()
                    } else displayWord(entry)
                    value.takeIf { it.isNotEmpty() }?.let { FolderChoice(entry.id, maskedPwdWord(it), it) }
                }
        }
        if (!(key.startsWith(SettingsRepository.FOLDER_KATA_SANDI) && key.length > 2)) return emptyList()
        val matches = personalEntries.filter { entry ->
            !entry.deleted && SettingsRepository.normalizeFolderPath(entry.folder) == SettingsRepository.FOLDER_KATA_SANDI &&
                (SettingsRepository.autoShortcut(SettingsRepository.FOLDER_KATA_SANDI, entry.word) == key ||
                    entry.shortcut.trim().equals(key, ignoreCase = true))
        }
        // Tampilan pwd hanya 3 karakter akhir (urutan penggunaan terakhir); sisipan tetap kata sandi utuh.
        return rankByUsageRecency(matches, usageTimestamps)
            .mapNotNull { entry ->
                SettingsRepository.secretValueOf(entry)?.takeIf { it.isNotEmpty() }
                    ?.let { FolderChoice(entry.id, maskedPwdWord(it), it) }
            }
            .filter { it.insertText.isNotEmpty() }
    }

    /** Frasa BIP39 yang pintasannya cocok. Frasa yang tidak bisa dibuka dilewati. */
    private fun frasaChoices(
        key: String,
        personalEntries: List<PersonalDictionaryEntry>
    ): List<FolderChoice> {
        val matches = personalEntries.filter { entry ->
            !entry.deleted && SettingsRepository.normalizeFolderPath(entry.folder) == SettingsRepository.FOLDER_PHRS &&
                (SettingsRepository.autoShortcut(SettingsRepository.FOLDER_PHRS, entry.word) == key ||
                    entry.shortcut.trim().equals(key, ignoreCase = true))
        }
        return rankByRecency(matches).mapNotNull { entry ->
            val phrase = SettingsRepository.frasaPhraseOf(entry) ?: return@mapNotNull null
            FolderChoice(entry.id, displayWord(entry), phrase)
        }.filter { it.word.isNotEmpty() }
    }

    /** Kata sandi pwd untuk tampilan saran: "…" lalu [PWD_VISIBLE_TAIL_CHARS] karakter terakhir, mis. "…12!". */
    internal fun maskedPwdWord(password: String): String =
        "…" + password.takeLast(PWD_VISIBLE_TAIL_CHARS)

    /** Email dari folder totp, unik (tanpa huruf besar/kecil), diurutkan abjad. */
    private fun emailChoices(
        personalEntries: List<PersonalDictionaryEntry>,
        emailPrefix: String = ""
    ): List<FolderChoice> {
        val prefix = emailPrefix.lowercase(Locale.ROOT)
        return personalEntries
            .asSequence()
            .filter { entry ->
                val norm = SettingsRepository.normalizeFolderPath(entry.folder)
                !entry.deleted && norm == SettingsRepository.FOLDER_A2F
            }
            .map { entry -> entry.id to SettingsRepository.accountEmailOf(entry.folder, entry.word) }
            .filter { (_, email) -> EMAIL_LINE_REGEX.matches(email) }
            .filter { (_, email) -> email.lowercase(Locale.ROOT).startsWith(prefix) }
            .distinctBy { (_, email) -> email.lowercase(Locale.ROOT) }
            .sortedBy { (_, email) -> email.lowercase(Locale.ROOT) }
            .map { (id, email) -> FolderChoice(id, email) }
            .toList()
    }

    /** Hasil lengkap untuk pintasan pwd, phrs, dan em, terpisah dari tiga saran kata biasa. */
    fun findPagedShortcutWords(
        currentWord: String,
        personalEntries: List<PersonalDictionaryEntry>,
        usageTimestamps: Map<String, Long> = emptyMap()
    ): List<String> = findPagedShortcutChoices(currentWord, personalEntries, usageTimestamps).map { it.word }

    private fun getOrBuildIndex(personalEntries: List<PersonalDictionaryEntry>): IndexedDictionary {
        val current = cachedIndex
        val isUnmodifiable = UNMODIFIABLE_LIST_MARKER.isInstance(personalEntries)
        if (current != null) {
            if (isUnmodifiable && current.isUnmodifiableSnapshot && current.sourceIdentity === personalEntries) {
                return current
            }
            if (current.sourceSnapshot == personalEntries) {
                return current
            }
        }

        val snapshot = personalEntries.toList()
        val active = ArrayList<PersonalDictionaryEntry>(snapshot.size)
        val totpDomains = LinkedHashSet<String>()
        for (entry in snapshot) {
            if (entry.deleted || isTrashEntry(entry)) continue
            if (isA2fEntry(entry)) {
                if (entry.secretCipher.isNotBlank()) {
                    val domain = SettingsRepository.accountDomainLabelOf(entry.word)
                    if (domain.isNotEmpty()) {
                        totpDomains.add("${SettingsRepository.FOLDER_A2F}$domain")
                    }
                }
            } else {
                active.add(entry)
            }
        }

        val shortcutMap = HashMap<String, MutableList<IndexedShortcut>>(active.size)
        val manualShortcutsByPrefix = HashMap<String, MutableList<Pair<String, IndexedShortcut>>>(active.size * 2)
        val shortcutWordsSeen = HashMap<String, MutableSet<String>>(active.size)
        val seenTriggerInserts = HashSet<String>(active.size)
        val wordsByPrefix = HashMap<String, MutableList<WordIndexItem>>(active.size * 4)
        val exactItemsByLowerTrigger = HashMap<String, MutableList<WordIndexItem>>(active.size)
        val snipLowerWords = HashSet<String>()
        val contactLowerWords = HashSet<String>()
        val snipTriggerPrefixes = HashSet<String>()
        var maxManualShortcutLen = 0

        for (entry in active) {
            val isEnv = SettingsRepository.isEnvEntry(entry)
            val isEncrypted = SettingsRepository.isEncryptedValueEntry(entry)
            val decryptedValue = if (isEncrypted) SettingsRepository.secretValueOf(entry).orEmpty() else null
            val trimmedWord = decryptedValue ?: displayWord(entry)
            if (trimmedWord.isBlank()) continue
            val isSnip = SettingsRepository.isSnipEntry(entry)
            val isSnipOrEnv = isSnip || isEnv
            val indexTrigger = trimmedWord
            val lowerTrigger = indexTrigger.lowercase(Locale.ROOT)
            val shortcutOnly = isShortcutOnlyFolder(entry.folder)
            val displayLabel = if (isEnv) maskedEnvWord(trimmedWord) else indexTrigger
            val insertText = insertTextOf(entry, displayLabel, decryptedValue)
            // Frasa tidak pernah masuk peta pintasan biasa; hanya lewat findPagedShortcutChoices.
            val isFrasa = SettingsRepository.normalizeFolderPath(entry.folder) == SettingsRepository.FOLDER_PHRS
            val insertKey = if (isSnipOrEnv) insertText.lowercase(Locale.ROOT) else ""

            if (entry.shortcut.isNotBlank() && !isFrasa) {
                val key = entry.shortcut.trim().lowercase(Locale.ROOT)
                if (!shortcutOnly && key.length > maxManualShortcutLen) {
                    maxManualShortcutLen = key.length
                }
                val storedEntry = IndexedShortcut(
                    entryId = entry.id,
                    label = if (isEnv) displayLabel else displayWord(entry),
                    insert = insertText,
                    isSnip = isSnip
                )
                val seenForKey = shortcutWordsSeen.getOrPut(key) { HashSet(4) }
                if (seenForKey.add("$lowerTrigger\u0000$insertKey")) {
                    shortcutMap.getOrPut(key) { ArrayList(2) }.add(storedEntry)
                    // Pintasan manual (di luar pwd/phrs/totp) ikut memicu saran sejak 3 karakter pertama.
                    if (!shortcutOnly && key.codePointCount(0, key.length) >= MIN_PREFIX_SUGGEST_LEN) {
                        val maxShortcutPrefix = minOf(key.length, MAX_INDEX_PREFIX_LEN)
                        for (length in MIN_PREFIX_SUGGEST_LEN..maxShortcutPrefix) {
                            manualShortcutsByPrefix
                                .getOrPut(key.substring(0, length)) { ArrayList(2) }
                                .add(key to storedEntry)
                        }
                    }
                }
            }

            // Sensitive folders (pwd, phrs) must NEVER leak into exact or prefix suggestions.
            // Env juga hanya lewat pintasan manual: isi nilainya tidak jadi pemicu saran.
            if (shortcutOnly || isEnv) continue
            val maxLen = minOf(lowerTrigger.length, MAX_INDEX_PREFIX_LEN)
            if (isSnipOrEnv) {
                snipLowerWords.add(lowerTrigger)
                for (length in 1..maxLen) {
                    snipTriggerPrefixes.add(lowerTrigger.substring(0, length))
                }
            }
            if (seenTriggerInserts.add("$lowerTrigger\u0000$insertKey")) {
                val item = WordIndexItem(
                    entryId = entry.id,
                    lowerTrigger = lowerTrigger,
                    displayLabel = displayLabel,
                    insertText = insertText,
                    exactCase = isSnipOrEnv,
                    isContact = false,
                    isSnip = isSnip
                )
                exactItemsByLowerTrigger.getOrPut(lowerTrigger) { ArrayList(1) }.add(item)
                for (length in 1..maxLen) {
                    wordsByPrefix.getOrPut(lowerTrigger.substring(0, length)) { ArrayList(4) }.add(item)
                }
            }
        }

        // Email & website (A2F) ikut jadi saran setelah MIN_PREFIX_SUGGEST_LEN karakter.
        for (entry in snapshot) {
            if (entry.deleted || isTrashEntry(entry)) continue
            val contactsInEntry = contactWords(entry)
            if (contactsInEntry.isEmpty()) continue
            for (contact in contactsInEntry) {
                val lowerContact = contact.lowercase(Locale.ROOT)
                contactLowerWords.add(lowerContact)
                if (!seenTriggerInserts.add("$lowerContact\u0000")) continue
                val item = WordIndexItem(
                    entryId = entry.id,
                    lowerTrigger = lowerContact,
                    displayLabel = contact,
                    insertText = contact,
                    exactCase = true,
                    isContact = true
                )
                exactItemsByLowerTrigger.getOrPut(lowerContact) { ArrayList(1) }.add(item)
                val maxLen = minOf(lowerContact.length, MAX_INDEX_PREFIX_LEN)
                for (length in 1..maxLen) {
                    wordsByPrefix.getOrPut(lowerContact.substring(0, length)) { ArrayList(4) }.add(item)
                }
            }
        }

        val built = IndexedDictionary(
            sourceIdentity = personalEntries,
            isUnmodifiableSnapshot = isUnmodifiable,
            sourceSnapshot = snapshot,
            shortcutMap = shortcutMap,
            manualShortcutsByPrefix = manualShortcutsByPrefix,
            totpDomainShortcuts = totpDomains.sorted(),
            wordsByPrefix = wordsByPrefix,
            exactItemsByLowerTrigger = exactItemsByLowerTrigger,
            snipLowerWords = snipLowerWords,
            contactLowerWords = contactLowerWords,
            snipTriggerPrefixes = snipTriggerPrefixes,
            maxManualShortcutLen = maxManualShortcutLen
        )
        cachedIndex = built
        return built
    }

    /**
     * Entri untuk pintasan biasa yang persis cocok. Entri snip terurut penggunaan
     * terakhir menurun, selebihnya alfabetis (A-Z) yang stabil.
     */
    private fun shortcutCandidates(
        currentWord: String,
        personalEntries: List<PersonalDictionaryEntry>,
        usageTimestamps: Map<String, Long> = emptyMap()
    ): List<IndexedShortcut> {
        if (currentWord.isEmpty() || personalEntries.isEmpty()) return emptyList()
        val key = currentWord.lowercase(Locale.ROOT)
        val index = getOrBuildIndex(personalEntries)
        val rawMatches = index.shortcutMap[key] ?: return emptyList()
        return if (rawMatches.size <= 1) rawMatches else rawMatches.sortedWith(
            compareByDescending<IndexedShortcut> {
                if (it.isSnip) usageTimestamps[usageEntryKey(it.entryId)] ?: 0L else 0L
            }
                .thenBy { it.label.lowercase(Locale.ROOT) }
                .thenBy { it.label }
                .thenBy { it.insert.lowercase(Locale.ROOT) }
                .thenBy { it.entryId }
        )
    }

    /**
     * Pasangan (label, teks sisipan) untuk entri ber-pintasan manual yang pintasannya diawali [currentWord]
     * (minimal [MIN_PREFIX_SUGGEST_LEN] karakter). Kecocokan persis sudah ditangani [shortcutCandidates].
     */
    private fun manualShortcutPrefixCandidates(
        currentWord: String,
        index: IndexedDictionary
    ): List<IndexedShortcut> {
        if (currentWord.isEmpty()) return emptyList()
        if (currentWord.codePointCount(0, currentWord.length) < MIN_PREFIX_SUGGEST_LEN) return emptyList()
        val lower = currentWord.lowercase(Locale.ROOT)
        // Mengetik persis nama folder env tidak menampilkan saran apa pun dari
        // pintasan manual berawalan "env"; entri env hanya muncul setelah
        // pintasannya diketik lebih lanjut/persis.
        if (lower == SettingsRepository.FOLDER_ENV) return emptyList()
        val lookupPrefix = if (lower.length > MAX_INDEX_PREFIX_LEN) {
            lower.substring(0, MAX_INDEX_PREFIX_LEN)
        } else {
            lower
        }
        val bucket = index.manualShortcutsByPrefix[lookupPrefix] ?: return emptyList()
        val matched = bucket.filter { (shortcutKey, _) ->
            shortcutKey != lower && shortcutKey.startsWith(lower)
        }
        if (matched.isEmpty()) return emptyList()
        val ordered = matched.sortedWith(
            compareBy<Pair<String, IndexedShortcut>> { it.second.label.lowercase(Locale.ROOT) }
                .thenBy { it.second.label }
                .thenBy { it.first }
                .thenBy { it.second.entryId }
        )
        return ordered.map { it.second }
    }

    fun findShortcutMatches(
        currentWord: String,
        personalEntries: List<PersonalDictionaryEntry>
    ): List<String> = shortcutCandidates(currentWord, personalEntries).map { it.label }

    fun findShortcutMatch(
        currentWord: String,
        personalEntries: List<PersonalDictionaryEntry>
    ): String? {
        val matches = findShortcutMatches(currentWord, personalEntries)
        return if (matches.size == 1) matches.first() else null
    }

    fun getSuggestions(
        currentWord: String,
        previousWord: String,
        personalEntries: List<PersonalDictionaryEntry>,
        usageTimestamps: Map<String, Long> = emptyMap()
    ): SuggestionResult {
        val index = getOrBuildIndex(personalEntries)
        val maxLookupLen = maxOf(30, index.maxManualShortcutLen)
        val boundedWord = if (currentWord.length > maxLookupLen) currentWord.takeLast(maxLookupLen) else currentWord
        // Tidak sedang mengetik (kosong, atau baru selesai spasi): bilah saran dikosongkan.
        if (boundedWord.isEmpty() || boundedWord.isBlank()) {
            return SuggestionResult(primaryAutoCorrect = null, suggestions = emptyList())
        }

        val lowerWord = boundedWord.lowercase(Locale.ROOT)
        val shortcutMatches = shortcutCandidates(boundedWord, personalEntries, usageTimestamps)
        val primaryShortcut = if (shortcutMatches.size == 1) shortcutMatches.first().label else null
        // Kamus pribadi baru menyarankan kata setelah MIN_PREFIX_SUGGEST_LEN karakter (pintasan persis tetap berlaku dari huruf pertama).
        val prefixSuggestAllowed = boundedWord.codePointCount(0, boundedWord.length) >= MIN_PREFIX_SUGGEST_LEN

        val preserveCaps = boundedWord[0].isUpperCase()
        fun applyCase(w: String): String =
            if (preserveCaps && w.isNotEmpty()) w.replaceFirstChar { it.uppercaseChar() } else w

        val chosen = ArrayList<AlphaCandidate>(8)
        val seenLowerCandidates = HashSet<String>(16)
        val seenLowerInserts = HashSet<String>(16)

        fun addCandidate(
            rawLabel: String,
            insert: String,
            isContact: Boolean,
            lastUsedAtMillis: Long = 0L,
            snipEntryId: String? = null,
            tier: Int = 1
        ): Boolean {
            val baseLabel = rawLabel.trim()
            val lowerInsert = insert.trim().lowercase(Locale.ROOT)
            if (baseLabel.isEmpty() || lowerInsert.isEmpty() || !seenLowerInserts.add(lowerInsert)) return false
            var finalLabel = baseLabel
            var n = 2
            while (!seenLowerCandidates.add(finalLabel.lowercase(Locale.ROOT))) {
                finalLabel = "$baseLabel ($n)"
                n++
            }
            chosen.add(AlphaCandidate(finalLabel, insert, isContact, lastUsedAtMillis, snipEntryId, tier))
            return true
        }

        // Prioritas 1: pintasan persis. Entri snip di antaranya terurut penggunaan terakhir.
        for (match in shortcutMatches) {
            addCandidate(
                match.label,
                match.insert,
                isContact = index.contactLowerWords.contains(match.label.lowercase(Locale.ROOT)),
                lastUsedAtMillis = if (match.isSnip) usageTimestamps[usageEntryKey(match.entryId)] ?: 0L else 0L,
                snipEntryId = match.entryId.takeIf { match.isSnip },
                tier = 0
            )
        }

        if (prefixSuggestAllowed) {
            val alphaPool = ArrayList<AlphaCandidate>(16)

            for (match in manualShortcutPrefixCandidates(boundedWord, index)) {
                alphaPool.add(
                    AlphaCandidate(
                        label = match.label,
                        insert = match.insert,
                        isContact = index.contactLowerWords.contains(match.label.lowercase(Locale.ROOT)),
                        lastUsedAtMillis = if (match.isSnip) usageTimestamps[usageEntryKey(match.entryId)] ?: 0L else 0L,
                        snipEntryId = match.entryId.takeIf { match.isSnip }
                    )
                )
            }

            // Pintasan otomatis domain TOTP ("mfagoogle", "mfafacebook", ...):
            // hanya muncul setelah mengetik mfa + huruf awal domain (a-z), misalnya "mfaa".
            if (TOTP_DOMAIN_PREFIX_KEY_REGEX.matches(lowerWord)) {
                for (totpShortcut in index.totpDomainShortcuts) {
                    if (totpShortcut.startsWith(lowerWord)) {
                        alphaPool.add(
                            AlphaCandidate(
                                label = totpShortcut,
                                insert = totpShortcut,
                                isContact = false,
                                lastUsedAtMillis = usageTimestamps[usageDomainKey(totpShortcut)] ?: 0L
                            )
                        )
                    }
                }
            }

            index.exactItemsByLowerTrigger[lowerWord]?.forEach { item ->
                val styled = if (item.exactCase) item.displayLabel else applyCase(item.displayLabel)
                val insert = if (item.insertText == item.displayLabel) styled else item.insertText
                alphaPool.add(
                    AlphaCandidate(
                        label = styled,
                        insert = insert,
                        isContact = item.isContact || index.contactLowerWords.contains(lowerWord),
                        lastUsedAtMillis = if (item.isSnip) usageTimestamps[usageEntryKey(item.entryId)] ?: 0L else 0L,
                        snipEntryId = item.entryId.takeIf { item.isSnip }
                    )
                )
            }

            val lookupPrefix = if (lowerWord.length > MAX_INDEX_PREFIX_LEN) {
                lowerWord.substring(0, MAX_INDEX_PREFIX_LEN)
            } else {
                lowerWord
            }
            val personalBucket = index.wordsByPrefix[lookupPrefix]
            if (personalBucket != null) {
                for (item in personalBucket) {
                    if (item.lowerTrigger != lowerWord && item.lowerTrigger.startsWith(lowerWord)) {
                        val styled = if (item.exactCase) item.displayLabel else applyCase(item.displayLabel)
                        val insert = if (item.insertText == item.displayLabel) styled else item.insertText
                        alphaPool.add(
                            AlphaCandidate(
                                label = styled,
                                insert = insert,
                                isContact = item.isContact || index.contactLowerWords.contains(item.lowerTrigger),
                                lastUsedAtMillis = if (item.isSnip) usageTimestamps[usageEntryKey(item.entryId)] ?: 0L else 0L,
                                snipEntryId = item.entryId.takeIf { item.isSnip }
                            )
                        )
                    }
                }
            }

            alphaPool.sortWith(
                compareByDescending<AlphaCandidate> { it.lastUsedAtMillis }
                    .thenBy { it.label.lowercase(Locale.ROOT) }
                    .thenBy { it.label }
                    .thenBy { it.insert.lowercase(Locale.ROOT) }
            )
            for (item in alphaPool) {
                addCandidate(item.label, item.insert, item.isContact, item.lastUsedAtMillis, item.snipEntryId, item.tier)
            }
        }

        // Di dalam tingkat relevansi yang sama: penggunaan terakhir (snip dan
        // pelengkapan domain mfa) yang lebih baru di depan, selebihnya alfabetis
        // (A-Z) yang stabil untuk entri yang belum pernah dipakai.
        chosen.sortWith(
            compareBy<AlphaCandidate> { it.tier }
                .thenByDescending { it.lastUsedAtMillis }
                .thenBy { it.label.lowercase(Locale.ROOT) }
                .thenBy { it.label }
                .thenBy { it.insert.lowercase(Locale.ROOT) }
                .thenBy { it.snipEntryId ?: "" }
        )

        return SuggestionResult(
            primaryAutoCorrect = primaryShortcut,
            suggestions = chosen.map { it.label },
            insertTexts = chosen.filter { it.insert != it.label }.associate { it.label to it.insert },
            noTrailingSpaceLabels = chosen.filter { it.isContact }.map { it.label }.toSet(),
            snipEntryIdsByLabel = chosen.mapNotNull { candidate ->
                candidate.snipEntryId?.let { candidate.label to it }
            }.toMap()
        )
    }
}
