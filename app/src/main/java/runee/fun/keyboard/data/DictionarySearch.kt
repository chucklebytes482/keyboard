package runee.`fun`.keyboard.data

import runee.`fun`.keyboard.model.PersonalDictionaryEntry
import java.util.Locale

/**
 * Pencarian kamus pribadi dengan pintasan sintaks, misalnya
 * `folder:mfa domain:google has:totp gmail`.
 *
 * - Beberapa pintasan sekaligus berarti AND; teks bebas tetap mencari
 *   semua field seperti pencarian lama.
 * - Nilai boleh dikutip untuk spasi: `folder:"kerja saya"`.
 * - Pintasan tidak dikenal diperlakukan sebagai teks bebas, bukan error.
 * - Alias Indonesia dan Inggris didukung untuk kunci dan nilai `has:`/`jenis:`.
 *
 * Semua fungsi di sini murni (tanpa Android) agar mudah diuji; jalur folder
 * entri diserahkan pemanggil lewat [folderPathOf] supaya normalisasi folder
 * tetap satu sumber di SettingsRepository.
 */
object DictionarySearch {

    enum class HasKind { TOTP, PASSKEY, PASSWORD, EMAIL, NOTE, SHORTCUT }

    sealed interface Term {
        data class FreeText(val value: String) : Term
        data class Folder(val value: String) : Term
        data class Email(val value: String) : Term
        data class Domain(val value: String) : Term
        data class User(val value: String) : Term
        data class Shortcut(val value: String) : Term
        data class Note(val value: String) : Term
        data class Has(val kind: HasKind) : Term

        /** Jenis entri = kode folder utama hasil normalisasi alias. */
        data class Type(val folderCode: String) : Term
    }

    data class ParsedQuery(val terms: List<Term>) {
        val isEmpty: Boolean get() = terms.isEmpty()
        val hasShortcut: Boolean get() = terms.any { it !is Term.FreeText }
        val freeText: String
            get() = terms.filterIsInstance<Term.FreeText>().joinToString(" ") { it.value }

        /** True bila kueri secara eksplisit menargetkan Sampah (folder:tmp / jenis:tmp). */
        val targetsTrash: Boolean
            get() = terms.any {
                (it is Term.Folder && it.value.equals("tmp", ignoreCase = true)) ||
                    (it is Term.Type && it.folderCode == "tmp")
            }
    }

    private val KEY_ALIASES: Map<String, String> = mapOf(
        "folder" to "folder",
        "email" to "email", "surel" to "email",
        "domain" to "domain", "situs" to "domain", "site" to "domain",
        "website" to "domain", "web" to "domain",
        "user" to "user", "pengguna" to "user", "username" to "user", "akun" to "user",
        "has" to "has", "punya" to "has", "ada" to "has",
        "type" to "type", "jenis" to "type", "tipe" to "type",
        "shortcut" to "shortcut", "pintasan" to "shortcut",
        "note" to "note", "catatan" to "note"
    )

    private val HAS_ALIASES: Map<String, HasKind> = mapOf(
        "totp" to HasKind.TOTP, "otp" to HasKind.TOTP, "a2f" to HasKind.TOTP,
        "2fa" to HasKind.TOTP, "mfa" to HasKind.TOTP,
        "passkey" to HasKind.PASSKEY, "kunci-sandi" to HasKind.PASSKEY,
        "kuncisandi" to HasKind.PASSKEY,
        "password" to HasKind.PASSWORD, "kata-sandi" to HasKind.PASSWORD,
        "katasandi" to HasKind.PASSWORD, "sandi" to HasKind.PASSWORD,
        "pwd" to HasKind.PASSWORD,
        "email" to HasKind.EMAIL, "surel" to HasKind.EMAIL,
        "note" to HasKind.NOTE, "catatan" to HasKind.NOTE,
        "shortcut" to HasKind.SHORTCUT, "pintasan" to HasKind.SHORTCUT
    )

    /** Alias jenis -> kode folder utama. Kode folder itu sendiri juga diterima. */
    private val TYPE_ALIASES: Map<String, String> = mapOf(
        "snip" to "snip", "snippet" to "snip", "balasan" to "snip",
        "pwd" to "pwd", "password" to "pwd", "kata-sandi" to "pwd", "sandi" to "pwd",
        "phrs" to "phrs", "frasa" to "phrs", "phrase" to "phrs",
        "mfa" to "mfa", "a2f" to "mfa", "totp" to "mfa", "otp" to "mfa",
        "env" to "env",
        "tmp" to "tmp", "sampah" to "tmp", "trash" to "tmp"
    )

    private val TOKEN_REGEX = Regex("""([^\s:"]+):"([^"]*)"|([^\s:"]+):(\S*)|"([^"]*)"|(\S+)""")

    fun parse(rawQuery: String): ParsedQuery {
        val terms = mutableListOf<Term>()
        for (match in TOKEN_REGEX.findAll(rawQuery.trim())) {
            val quotedKey = match.groupValues[1]
            val quotedValue = match.groupValues[2]
            val plainKey = match.groupValues[3]
            val plainValue = match.groupValues[4]
            val quotedPhrase = match.groupValues[5]
            val bare = match.groupValues[6]
            when {
                quotedKey.isNotEmpty() || plainKey.isNotEmpty() -> {
                    val key = (quotedKey.ifEmpty { plainKey }).lowercase(Locale.ROOT)
                    val value = (if (quotedKey.isNotEmpty()) quotedValue else plainValue).trim()
                    val term = termFor(key, value)
                    when {
                        term != null -> terms += term
                        // Kunci dikenal tetapi nilai kosong/belum lengkap: abaikan,
                        // supaya mengetik "folder:" tidak mengosongkan hasil.
                        // Nilai tidak kosong yang tidak valid (mis. "has:tidakada")
                        // tetap jatuh ke teks bebas.
                        key in KEY_ALIASES && value.isEmpty() -> Unit
                        else -> terms += Term.FreeText(match.value)
                    }
                }
                quotedPhrase.isNotEmpty() -> terms += Term.FreeText(quotedPhrase)
                bare.isNotEmpty() -> terms += Term.FreeText(bare)
            }
        }
        return ParsedQuery(terms)
    }

    private fun termFor(key: String, value: String): Term? {
        if (value.isEmpty()) return null
        return when (KEY_ALIASES[key]) {
            "folder" -> Term.Folder(value)
            "email" -> Term.Email(value)
            "domain" -> Term.Domain(value)
            "user" -> Term.User(value)
            "shortcut" -> Term.Shortcut(value)
            "note" -> Term.Note(value)
            "has" -> HAS_ALIASES[value.lowercase(Locale.ROOT)]?.let { Term.Has(it) }
            "type" -> TYPE_ALIASES[value.lowercase(Locale.ROOT)]?.let { Term.Type(it) }
            else -> null
        }
    }

    /**
     * Normalisasi domain/host: buang skema, userinfo, port, path, query,
     * awalan `www.`, dan titik di ujung. Huruf kecil.
     * "https://www.Accounts.Google.com/login?x=1" -> "accounts.google.com".
     */
    fun normalizeDomain(raw: String): String {
        var host = raw.trim().lowercase(Locale.ROOT)
        if (host.isEmpty()) return ""
        host = host.substringAfter("://", host)
        host = host.substringAfter('@', host)
        host = host.substringBefore('/').substringBefore('?').substringBefore('#')
        host = host.substringBefore(':')
        host = host.removePrefix("www.").trim('.')
        return host
    }

    /** Domain terdaftar kasar dari host: "accounts.google.com" -> "google.com", "bbc.co.uk" tetap. */
    fun registrableDomain(host: String): String {
        val labels = normalizeDomain(host).split('.').filter { it.isNotEmpty() }
        if (labels.size <= 2) return labels.joinToString(".")
        val secondLevel = setOf("co", "com", "org", "net", "ac", "go", "sch", "or", "my", "web")
        return if (labels[labels.size - 2] in secondLevel && labels.last().length == 2) {
            labels.takeLast(3).joinToString(".")
        } else {
            labels.takeLast(2).joinToString(".")
        }
    }

    /** Baris-baris kata entri (mfa: baris 0 email, baris 1 website). */
    private fun wordLines(entry: PersonalDictionaryEntry): List<String> =
        entry.word.split('\n').map { it.trim() }.filter { it.isNotEmpty() }

    /** Kandidat email entri: baris kata berbentuk email + username berbentuk email. */
    fun emailsOf(entry: PersonalDictionaryEntry): List<String> {
        val fromWord = wordLines(entry).filter { it.contains('@') }
        val fromUsername = entry.username.trim().takeIf { it.contains('@') }?.let { listOf(it) }
            ?: emptyList()
        return (fromWord + fromUsername).distinctBy { it.lowercase(Locale.ROOT) }
    }

    /** Kandidat host/domain entri: website mfa + riwayat website. */
    fun domainsOf(entry: PersonalDictionaryEntry): List<String> {
        val candidates = mutableListOf<String>()
        val lines = wordLines(entry)
        // Baris website mfa adalah baris kedua; baris lain yang berbentuk URL/host juga diterima.
        lines.forEachIndexed { index, line ->
            if (index == 1 || line.contains("://") || line.startsWith("www.", ignoreCase = true)) {
                candidates += line
            }
        }
        candidates += entry.websiteHistory.map { it.website }
        return candidates
            .map { normalizeDomain(it) }
            .filter { it.contains('.') }
            .distinct()
    }

    fun hasKind(entry: PersonalDictionaryEntry, folderPath: String, kind: HasKind): Boolean =
        when (kind) {
            HasKind.TOTP -> entry.secretCipher.isNotBlank() ||
                entry.totpHistory.any { it.secretCipher.isNotBlank() }
            HasKind.PASSKEY -> entry.passkeyId.isNotBlank() ||
                entry.passkeyHistory.any { it.credentialId.isNotBlank() }
            HasKind.PASSWORD -> mainFolder(folderPath) == "pwd" && entry.word.isNotBlank()
            HasKind.EMAIL -> emailsOf(entry).isNotEmpty()
            HasKind.NOTE -> entry.note.isNotBlank()
            HasKind.SHORTCUT -> entry.shortcut.isNotBlank()
        }

    private fun mainFolder(folderPath: String): String =
        folderPath.substringBefore('/').lowercase(Locale.ROOT)

    private fun contains(haystack: String, needle: String): Boolean =
        haystack.lowercase(Locale.ROOT).contains(needle.lowercase(Locale.ROOT))

    private fun matchesDomain(entry: PersonalDictionaryEntry, rawValue: String): Boolean {
        val query = normalizeDomain(rawValue)
        if (query.isEmpty()) return false
        return domainsOf(entry).any { host ->
            when {
                // domain:google -> label utama domain terdaftar sama persis.
                !query.contains('.') ->
                    registrableDomain(host).substringBefore('.') == query ||
                        host.split('.').contains(query)
                else -> host == query || host.endsWith(".$query") ||
                    registrableDomain(host) == registrableDomain(query)
            }
        }
    }

    private fun matchesFolder(folderPath: String, rawValue: String): Boolean {
        val value = rawValue.trim().trim('/').lowercase(Locale.ROOT)
        if (value.isEmpty()) return false
        val path = folderPath.lowercase(Locale.ROOT)
        return path == value ||
            path.startsWith("$value/") ||
            path.substringAfterLast('/') == value
    }

    /**
     * Indeks pencarian per-entri yang dihitung sekali saat daftar entri berubah
     * agar ketikan di kolom pencarian kamus tetap mulus tanpa alokasi ulang.
     */
    class IndexedEntry(
        val entry: PersonalDictionaryEntry,
        val folderPath: String,
        val folderLower: String,
        val mainFolder: String,
        val shortcutVisible: Boolean,
        val wordLower: String,
        val shortcutLower: String,
        val userLower: String,
        val identityLower: String,
        val noteLower: String,
        val emailsLower: List<String>,
        val emailUsersLower: List<String>,
        val domainPairs: List<Pair<String, String>>,
        val autoShortcuts: List<String>,
        val hasTotp: Boolean,
        val hasPasskey: Boolean,
        val hasPassword: Boolean,
        val hasEmail: Boolean,
        val hasNote: Boolean,
        val hasShortcut: Boolean
    )

    fun indexEntry(
        entry: PersonalDictionaryEntry,
        folderPath: String,
        shortcutVisible: Boolean = true
    ): IndexedEntry {
        val main = mainFolder(folderPath)
        val emails = emailsOf(entry).map { it.lowercase(Locale.ROOT) }
        val domains = domainsOf(entry)
        return IndexedEntry(
            entry = entry,
            folderPath = folderPath,
            folderLower = folderPath.lowercase(Locale.ROOT),
            mainFolder = main,
            shortcutVisible = shortcutVisible,
            wordLower = entry.word.lowercase(Locale.ROOT),
            shortcutLower = entry.shortcut.lowercase(Locale.ROOT),
            userLower = entry.username.lowercase(Locale.ROOT),
            identityLower = entry.identity.lowercase(Locale.ROOT),
            noteLower = entry.note.lowercase(Locale.ROOT),
            emailsLower = emails,
            emailUsersLower = emails.map { it.substringBefore('@') },
            domainPairs = domains.map { it to registrableDomain(it) },
            autoShortcuts = autoShortcutsOf(entry, folderPath),
            hasTotp = hasKind(entry, folderPath, HasKind.TOTP),
            hasPasskey = hasKind(entry, folderPath, HasKind.PASSKEY),
            hasPassword = hasKind(entry, folderPath, HasKind.PASSWORD),
            hasEmail = emails.isNotEmpty(),
            hasNote = entry.note.isNotBlank(),
            hasShortcut = entry.shortcut.isNotBlank()
        )
    }

    fun matchesIndexed(indexed: IndexedEntry, parsed: ParsedQuery): Boolean =
        parsed.terms.all { term ->
            when (term) {
                is Term.FreeText -> {
                    val v = term.value.trim().lowercase(Locale.ROOT)
                    if (v.isEmpty()) {
                        true
                    } else {
                        val minPrefixLen = if (indexed.mainFolder == "mfa" || indexed.mainFolder == "totp") 4 else indexed.mainFolder.length
                        val autoOk = v.length >= 3 && indexed.autoShortcuts.any { key ->
                            key == v || (v.length > minPrefixLen && key.startsWith(v))
                        }
                        matchesFolder(indexed.folderLower, v) ||
                            autoOk ||
                            indexed.wordLower.contains(v) ||
                            (indexed.shortcutVisible && indexed.shortcutLower.contains(v)) ||
                            indexed.userLower.contains(v) ||
                            indexed.identityLower.contains(v) ||
                            indexed.noteLower.contains(v) ||
                            indexed.folderLower.contains(v)
                    }
                }
                is Term.Folder -> matchesFolder(indexed.folderLower, term.value)
                is Term.Email -> {
                    val v = term.value.lowercase(Locale.ROOT)
                    indexed.emailsLower.any { it.contains(v) }
                }
                is Term.Domain -> {
                    val query = normalizeDomain(term.value)
                    if (query.isEmpty()) {
                        false
                    } else {
                        val regQuery = if (query.contains('.')) registrableDomain(query) else ""
                        indexed.domainPairs.any { (host, regHost) ->
                            if (!query.contains('.')) {
                                regHost.substringBefore('.') == query || host.split('.').contains(query)
                            } else {
                                host == query || host.endsWith(".$query") || regHost == regQuery
                            }
                        }
                    }
                }
                is Term.User -> {
                    val v = term.value.lowercase(Locale.ROOT)
                    indexed.userLower.contains(v) ||
                        indexed.identityLower.contains(v) ||
                        indexed.emailUsersLower.any { it.contains(v) }
                }
                is Term.Shortcut -> indexed.shortcutVisible &&
                    indexed.shortcutLower.contains(term.value.lowercase(Locale.ROOT))
                is Term.Note -> indexed.noteLower.contains(term.value.lowercase(Locale.ROOT))
                is Term.Has -> when (term.kind) {
                    HasKind.TOTP -> indexed.hasTotp
                    HasKind.PASSKEY -> indexed.hasPasskey
                    HasKind.PASSWORD -> indexed.hasPassword
                    HasKind.EMAIL -> indexed.hasEmail
                    HasKind.NOTE -> indexed.hasNote
                    HasKind.SHORTCUT -> indexed.hasShortcut
                }
                is Term.Type -> indexed.mainFolder == term.folderCode
            }
        }

    /**
     * True bila entri cocok dengan SEMUA term (AND).
     * [shortcutVisible] mengikuti aturan folder yang menyembunyikan pintasan.
     */
    fun matches(
        entry: PersonalDictionaryEntry,
        folderPath: String,
        parsed: ParsedQuery,
        shortcutVisible: Boolean = true
    ): Boolean = parsed.terms.all { term ->
        when (term) {
            is Term.FreeText -> {
                val value = term.value
                // Nama folder persis (mis. "pwd") menampilkan semua entri folder itu,
                // perilaku lama yang dipertahankan.
                matchesFolder(folderPath, value) ||
                    matchesAutoShortcut(entry, folderPath, value) ||
                    contains(entry.word, value) ||
                    (shortcutVisible && contains(entry.shortcut, value)) ||
                    contains(entry.username, value) ||
                    contains(entry.identity, value) ||
                    contains(entry.note, value) ||
                    contains(folderPath, value)
            }
            is Term.Folder -> matchesFolder(folderPath, term.value)
            is Term.Email -> emailsOf(entry).any { contains(it, term.value) }
            is Term.Domain -> matchesDomain(entry, term.value)
            is Term.User ->
                contains(entry.username, term.value) ||
                    contains(entry.identity, term.value) ||
                    emailsOf(entry).any { contains(it.substringBefore('@'), term.value) }
            is Term.Shortcut -> shortcutVisible && contains(entry.shortcut, term.value)
            is Term.Note -> contains(entry.note, term.value)
            is Term.Has -> hasKind(entry, folderPath, term.kind)
            is Term.Type -> mainFolder(folderPath) == term.folderCode
        }
    }

    /**
     * Pintasan otomatis per folder untuk pencarian root maupun lokal:
     * - `totp` / `mfa`: `totp` + label domain (+ huruf pertama email) serta `em` + huruf pertama email
     * - `pwd`: `pwd` + karakter alfanumerik pertama
     * - `phrs`: `phrs` + huruf pertama kata pertama
     * - `env`: `env` + karakter non-spasi pertama
     */
    fun autoShortcutsOf(entry: PersonalDictionaryEntry, folderPath: String): List<String> {
        val main = mainFolder(folderPath)
        val w = entry.word.trim()
        val keys = ArrayList<String>(4)
        when (main) {
            "totp", "mfa" -> {
                val letter = emailsOf(entry).firstOrNull()
                    ?.firstOrNull { it.isLetterOrDigit() }
                    ?.lowercaseChar()
                if (letter != null) keys += "em$letter"
                val domainLabels = domainsOf(entry)
                    .map { registrableDomain(it).substringBefore('.') }
                    .filter { it.isNotEmpty() }
                    .distinct()
                for (label in domainLabels) {
                    keys += "totp$label"
                    if (letter != null) keys += "totp$label$letter"
                }
            }
            "pwd" -> w.firstOrNull { it.isLetterOrDigit() }?.lowercaseChar()?.let { keys += "pwd$it" }
            "phrs" -> w.firstOrNull { it.isLetter() }?.lowercaseChar()?.let { keys += "phrs$it" }
            "env" -> w.firstOrNull { !it.isWhitespace() }?.lowercaseChar()?.let { keys += "env$it" }
        }
        val storedShortcut = entry.shortcut.trim().lowercase(Locale.ROOT)
        if (storedShortcut.isNotEmpty()) keys += storedShortcut
        return keys.distinct()
    }

    private fun matchesAutoShortcut(
        entry: PersonalDictionaryEntry,
        folderPath: String,
        rawValue: String
    ): Boolean {
        val v = rawValue.trim().lowercase(Locale.ROOT)
        if (v.length < 3) return false
        val main = mainFolder(folderPath)
        val minPrefixLen = if (main == "mfa" || main == "totp") 4 else main.length
        return autoShortcutsOf(entry, folderPath).any { key ->
            key == v || (v.length > minPrefixLen && key.startsWith(v))
        }
    }
}
