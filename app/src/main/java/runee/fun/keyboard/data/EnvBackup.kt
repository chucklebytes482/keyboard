package runee.`fun`.keyboard.data

import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

/**
 * Payload satu berkas khusus backup folder `env` (`keyboard-env.pgp`).
 * Terenkripsi OpenPGP dengan kata sandi cadangan yang sama; entri `env` tidak
 * diduplikasi ke `keyboard.pgp` agar tiap cadangan bebas redundansi.
 */
internal object EnvBackup {
    const val FILE_NAME = "env.pgp"
    const val LEGACY_FILE_NAME = "keyboard-env.pgp"
    private const val FORMAT = "keyboard-env-backup"

    fun isEnvFolderPath(path: String): Boolean =
        SettingsRepository.isSameOrDescendantFolder(path, SettingsRepository.FOLDER_ENV)

    fun isEnvEntry(entry: PortableBackupEntry): Boolean {
        val folder = SettingsRepository.normalizeFolderPath(entry.entry.folder)
        val origin = SettingsRepository.normalizeFolderPath(entry.entry.trashedFrom)
        return isEnvFolderPath(folder) ||
            (folder == SettingsRepository.FOLDER_SAMPAH && isEnvFolderPath(origin))
    }

    fun isActiveSnipEntry(entry: PortableBackupEntry): Boolean =
        !entry.entry.deleted &&
            SettingsRepository.normalizeFolderPath(entry.entry.folder) == SettingsRepository.FOLDER_BALASAN_CEPAT

    fun encode(payload: DeviceBackupPayload): String = JSONObject()
        .put("format", FORMAT)
        .put("updatedAtMillis", payload.updatedAtMillis)
        .put("folders", JSONArray(payload.folders.filter(::isEnvFolderPath).sorted()))
        .put("entries", JSONArray(payload.entries.sortedBy { it.entry.id }.map { it.toJson() }))
        .toString()

    fun decode(json: String): DeviceBackupPayload {
        val parser = JSONTokener(json)
        val root = parser.nextValue() as JSONObject
        require(parser.nextClean() == '\u0000')
        require(root.get("format") == FORMAT)
        val updatedAt = root.optLong("updatedAtMillis", 0L)
        val foldersArr = root.optJSONArray("folders") ?: JSONArray()
        val folders = (0 until foldersArr.length()).map { foldersArr.getString(it) }
            .filter(::isEnvFolderPath)
            .distinct()
            .sorted()
        val entriesArr = root.getJSONArray("entries")
        val seen = HashSet<String>()
        val entries = (0 until entriesArr.length()).map { idx ->
            PortableBackupEntry.fromJson(entriesArr.getJSONObject(idx)).also {
                require(seen.add(it.entry.id))
            }
        }
            // Berkas env hanya berwenang atas folder env: entri folder lain
            // (pwd/mfa/phrs/tmp/snip) di dalamnya diabaikan, tidak digabung.
            .filter(::isEnvEntry)
            .sortedBy { it.entry.id }
        return DeviceBackupPayload(updatedAt, folders, entries)
    }

    /** Gabungkan isi `keyboard.pgp` dan `keyboard-env.pgp` untuk proses merge lokal (migrasi mulus). */
    fun combineForMerge(main: DeviceBackupPayload?, env: DeviceBackupPayload?): DeviceBackupPayload? {
        if (main == null && env == null) return null
        if (env == null) return main
        if (main == null) return env
        val mergedFolders = (main.folders + env.folders).distinct()
        val mergedEntries = (main.entries + env.entries)
            .groupBy { it.entry.id }
            .values
            .map { group -> group.maxBy { it.entry.updatedAtMillis } }
            .sortedBy { it.entry.id }
        return DeviceBackupPayload(
            updatedAtMillis = maxOf(main.updatedAtMillis, env.updatedAtMillis),
            folders = mergedFolders,
            entries = mergedEntries
        )
    }
}
