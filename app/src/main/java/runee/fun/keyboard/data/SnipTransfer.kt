package runee.`fun`.keyboard.data

import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import java.util.Locale
import runee.`fun`.keyboard.model.PersonalDictionaryEntry

/**
 * Berkas backup otomatis folder snip: teks polos tanpa enkripsi dan tanpa
 * larangan domain apa pun, ditulis ke folder keyboard_backup_pgp yang sama
 * dengan backup utama. Snip isinya data biasa (mis. kata perintah), jadi
 * berkasnya mudah diedit manual; perubahan di berkas otomatis dibaca dan
 * digabungkan saat sync, tanpa ekspor/impor manual.
 */
object SnipTransfer {
    const val FILE_NAME = "snip.json"
    const val LEGACY_FILE_NAME = "keyboard-snip.json"
    private const val FORMAT = "keyboard-snip"

    @JsonClass(generateAdapter = true)
    data class SnipRow(
        val id: String = "",
        val word: String = "",
        val shortcut: String = "",
        val subfolder: String = "",
        val note: String = "",
        val updatedAtMillis: Long = 0L
    )

    @JsonClass(generateAdapter = true)
    data class SnipFile(
        val format: String = FORMAT,
        /** Subfolder yang ditimpa berkas ini (mis. "cmd"); "*" = semua snip; kosong = disimpulkan dari isi berkas lama. */
        val scopeSubfolder: String = "",
        val entries: List<SnipRow> = emptyList()
    )


    private val adapter = Moshi.Builder().build().adapter(SnipFile::class.java)

    /**
     * Hanya entri snip aktif yang ditulis ke berkas backup; folder lain tidak pernah ikut.
     * Subfolder dan isi teks ditulis apa adanya setelah normalisasi nama subfolder.
     */
    fun encode(entries: List<PersonalDictionaryEntry>): String {
        val rows = entries
            .filter { SettingsRepository.isSnipEntry(it) }
            .map { it to SettingsRepository.normalizeSubfolderName(it.subfolder) }
            .sortedWith(compareBy({ it.second.lowercase() }, { it.first.word.lowercase() }, { it.first.id }))
            .map { (entry, subfolder) ->
                SnipRow(
                    id = entry.id,
                    word = entry.word,
                    shortcut = entry.shortcut,
                    subfolder = subfolder,
                    note = entry.note,
                    updatedAtMillis = entry.updatedAtMillis
                )
            }
        return adapter.indent("  ").toJson(SnipFile(scopeSubfolder = "*", entries = rows))
    }

    /** Baris tidak valid dilewati; format asing ditolak. */
    fun parse(text: String): List<SnipRow> = parseFile(text).entries

    /** Baca berkas utuh: impor menimpa scopeSubfolder berkas ("*" = semua snip, kosong = disimpulkan dari isi berkas lama). */
    fun parseFile(text: String): SnipFile {
        val file = runCatching { adapter.fromJson(text) }.getOrNull()
            ?: throw IllegalArgumentException("Berkas snip tidak valid.")
        require(file.format == FORMAT) { "Berkas snip tidak valid." }
        return file.copy(entries = file.entries.filter { it.word.isNotBlank() })
    }


    /**
     * Timpa entri snip lokal dengan isi berkas:
     * entri snip aktif, Sampah asal snip, dan tombstone asal snip dibuang,
     * lalu baris berkas masuk apa adanya. Folder lain tidak disentuh.
     */
    fun overwrite(
        local: List<PersonalDictionaryEntry>,
        rows: List<SnipRow>,
        nowMillis: Long,
        language: String = "id-ID",
        scopeSubfolder: String = "",
        newId: () -> String
    ): List<PersonalDictionaryEntry> {
        // Berkas hanya berisi satu subfolder tertentu hanya menimpa subfolder itu,
        // meski scopeSubfolder kosong: scope disimpulkan dari isi berkas.
        val explicitScope = scopeSubfolder.trim().lowercase(Locale.ROOT)
            .removePrefix("snip/").trim()
        val scope = when {
            explicitScope == "*" -> ""
            explicitScope.isNotEmpty() -> SettingsRepository.normalizeSubfolderName(explicitScope)
                .lowercase(Locale.ROOT)
            else -> rows.map {
                SettingsRepository.normalizeSubfolderName(it.subfolder)
                    .trim().lowercase(Locale.ROOT)
            }.distinct().singleOrNull().orEmpty()
        }
        val kept = local.filter { entry ->
            val origin = snipOriginSubfolderOrNull(entry)
            origin == null || (scope.isNotEmpty() && origin.lowercase(Locale.ROOT) != scope)
        }
        val usedIds = kept.map { it.id }.toMutableSet()
        // Baris duplikat kata+subfolder: yang terakhir menang, tidak diduplikasi.
        val dedupedRows = rows.asReversed().distinctBy { row ->
            keyOf(
                row.word.trim(),
                SettingsRepository.normalizeSubfolderName(scope.ifEmpty { row.subfolder })
            )
        }.asReversed()
        val fresh = dedupedRows.mapNotNull { row ->
            val word = row.word.trim()
            if (word.isEmpty()) return@mapNotNull null
            val rowId = row.id.trim()
            val assignedId = rowId.takeIf { it.isNotEmpty() && usedIds.add(it) } ?: newId().also { usedIds.add(it) }
            PersonalDictionaryEntry(
                id = assignedId,
                word = word,
                shortcut = row.shortcut.trim().lowercase(Locale.ROOT),
                folder = SettingsRepository.FOLDER_BALASAN_CEPAT,
                language = language,
                updatedAtMillis = if (row.updatedAtMillis > 0) row.updatedAtMillis else nowMillis,
                subfolder = SettingsRepository.normalizeSubfolderName(scope.ifEmpty { row.subfolder }),
                note = row.note.trim()
            )
        }
        return kept + fresh
    }

    private fun keyOf(word: String, subfolder: String): String =
        word.trim().lowercase(Locale.ROOT) + "\n" + subfolder.trim().lowercase(Locale.ROOT)

    /**
     * Asal subfolder snip suatu entri lokal untuk indeks dedupe, mencakup entri aktif,
     * entri di Sampah (`tmp` dengan `trashedFrom = "snip"` atau `"snip/Nama"`), serta
     * tombstone yang masih membawa kata aslinya. Null jika bukan entri asal snip.
     */
    private fun snipOriginSubfolderOrNull(entry: PersonalDictionaryEntry): String? {
        val folder = SettingsRepository.normalizeFolderPath(entry.folder)
        if (folder == SettingsRepository.FOLDER_BALASAN_CEPAT) {
            return SettingsRepository.normalizeSubfolderName(entry.subfolder)
        }
        if (folder == SettingsRepository.FOLDER_SAMPAH) {
            val originPath = SettingsRepository.normalizeFolderListItem(entry.trashedFrom)
            val split = SettingsRepository.splitSubfolderPath(originPath)
            val originMain = split?.first ?: SettingsRepository.normalizeFolderPath(originPath)
            if (originMain == SettingsRepository.FOLDER_BALASAN_CEPAT) {
                return SettingsRepository.normalizeSubfolderName(split?.second.orEmpty())
            }
        }
        return null
    }

    private fun isMoreAuthoritative(
        candidate: PersonalDictionaryEntry,
        current: PersonalDictionaryEntry
    ): Boolean {
        if (candidate.updatedAtMillis != current.updatedAtMillis) {
            return candidate.updatedAtMillis > current.updatedAtMillis
        }
        val candidateRemoved = candidate.deleted ||
            SettingsRepository.normalizeFolderPath(candidate.folder) == SettingsRepository.FOLDER_SAMPAH
        val currentRemoved = current.deleted ||
            SettingsRepository.normalizeFolderPath(current.folder) == SettingsRepository.FOLDER_SAMPAH
        return candidateRemoved && !currentRemoved
    }

    /**
     * Gabungkan baris berkas backup ke entri lokal.
     * - Mencocokkan berdasarkan [SnipRow.id] lebih dulu (menangkap entri yang sudah
     *   diedit katanya, dipindah subfolder, masuk Sampah, atau jadi tombstone permanen),
     *   lalu fallback ke kunci kata + subfolder (termasuk entri Sampah dari snip).
     * - Hanya baris yang lebih baru yang memperbarui entri lokal; entri lokal yang
     *   sudah dihapus ke Sampah, dijadikan tombstone, atau diubah lebih baru tidak
     *   dihidupkan/diduplikasi lagi.
     */
    fun merge(
        local: List<PersonalDictionaryEntry>,
        rows: List<SnipRow>,
        nowMillis: Long,
        language: String = "id-ID",
        newId: () -> String
    ): List<PersonalDictionaryEntry> {
        val result = local.toMutableList()

        val indexById = HashMap<String, Int>(result.size * 2)
        val indexByKey = HashMap<String, Int>(result.size * 2)
        result.forEachIndexed { index, entry ->
            // Hanya entri asal snip yang boleh dicocokkan/ditimpa berkas snip;
            // id yang sama dengan entri folder lain (pwd/env/dll) tidak pernah
            // mengubah entri itu menjadi snip.
            if (entry.id.isNotBlank() && snipOriginSubfolderOrNull(entry) != null) {
                val prevIdIdx = indexById[entry.id]
                if (prevIdIdx == null || isMoreAuthoritative(entry, result[prevIdIdx])) {
                    indexById[entry.id] = index
                }
            }
            val originSubfolder = snipOriginSubfolderOrNull(entry)
            if (originSubfolder != null && entry.word.isNotBlank()) {
                val key = keyOf(entry.word, originSubfolder)
                val prevKeyIdx = indexByKey[key]
                if (prevKeyIdx == null || isMoreAuthoritative(entry, result[prevKeyIdx])) {
                    indexByKey[key] = index
                }
            }
        }

        for (row in rows) {
            val word = row.word.trim()
            if (word.isEmpty()) continue
            val subfolder = SettingsRepository.normalizeSubfolderName(row.subfolder)
            val key = keyOf(word, subfolder)
            val rowId = row.id.trim()
            val rowUpdatedAt = if (row.updatedAtMillis > 0) row.updatedAtMillis else nowMillis
            val existingIndex = (if (rowId.isNotEmpty()) indexById[rowId] else null) ?: indexByKey[key]
            if (existingIndex == null) {
                val assignedId = rowId.takeIf { it.isNotEmpty() && result.none { e -> e.id == it } } ?: newId()
                val newIndex = result.size
                indexById[assignedId] = newIndex
                indexByKey[key] = newIndex
                result += PersonalDictionaryEntry(
                    id = assignedId,
                    word = word,
                    shortcut = row.shortcut.trim().lowercase(Locale.ROOT),
                    folder = SettingsRepository.FOLDER_BALASAN_CEPAT,
                    language = language,
                    updatedAtMillis = rowUpdatedAt,
                    subfolder = subfolder,
                    note = row.note.trim()
                )
            } else {
                val existing = result[existingIndex]
                // Hanya baris yang lebih baru yang menang; entri lokal di Sampah,
                // tombstone, hasil edit, atau pindah subfolder tidak ditimpa/dihidupkan.
                if (rowUpdatedAt > existing.updatedAtMillis) {
                    val updated = existing.copy(
                        word = word,
                        shortcut = row.shortcut.trim().lowercase(Locale.ROOT),
                        folder = SettingsRepository.FOLDER_BALASAN_CEPAT,
                        trashedFrom = "",
                        subfolder = subfolder,
                        note = row.note.trim(),
                        updatedAtMillis = rowUpdatedAt,
                        deleted = false
                    )
                    result[existingIndex] = updated
                    if (updated.id.isNotBlank()) indexById[updated.id] = existingIndex
                    indexByKey[key] = existingIndex
                }
            }
        }
        return if (result == local) local else result
    }
}
