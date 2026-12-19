package runee.`fun`.keyboard.data

/**
 * Alamat web dari entri snip. Hanya entri yang diawali "https://" (tanpa membedakan huruf) yang dianggap alamat.
 * Tidak ada pengaturan: entri di subfolder snip yang berbentuk "https://..." punya ikon buka browser.
 */
object SnipUrl {
    private const val HTTPS_PREFIX = "https://"
    private val HOST_REGEX = Regex("^([a-zA-Z0-9-]+\\.)+[a-zA-Z]{2,}$")

    /**
     * Alamat yang dibuka dari kata [word], dikembalikan apa adanya:
     * "https://contoh.com/a" -> "https://contoh.com/a". Null jika bukan alamat https:
     * kata tanpa "https://" (termasuk "http://" dan "contoh.com"), mengandung spasi,
     * atau host tidak berbentuk "nama.domain".
     */
    fun toUrl(word: String): String? {
        val text = word.trim()
        if (text.isEmpty() || text.any { it.isWhitespace() }) return null
        if (!text.startsWith(HTTPS_PREFIX, ignoreCase = true)) return null
        val host = text.substring(HTTPS_PREFIX.length)
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
            .substringBefore(':')
        if (!HOST_REGEX.matches(host)) return null
        return text
    }

    /** Alamat [url] (hasil [toUrl]) tanpa awalan "https://", untuk ditampilkan di kartu. */
    fun withoutScheme(url: String): String = url.substring(HTTPS_PREFIX.length)

    /**
     * Ikon buka browser hanya untuk entri di subfolder snip ([folderPath] = "snip/Nama").
     * Folder utama snip dan folder lain tidak pernah dapat ikon.
     */
    fun urlFor(folderPath: String, word: String): String? =
        if (SettingsRepository.parentFolderOf(folderPath) == SettingsRepository.FOLDER_BALASAN_CEPAT) {
            toUrl(word)
        } else {
            null
        }
}
