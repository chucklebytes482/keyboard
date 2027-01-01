package runee.`fun`.keyboard.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import runee.`fun`.keyboard.KeyboardApp
import runee.`fun`.keyboard.R
import runee.`fun`.keyboard.data.backup.BackupAuthException
import runee.`fun`.keyboard.data.backup.BackupCipher
import runee.`fun`.keyboard.data.backup.BackupFormatException
import runee.`fun`.keyboard.data.backup.BackupPasswordRules
import org.json.JSONException
import runee.`fun`.keyboard.data.backup.OpenPgpBackupCipher
import runee.`fun`.keyboard.model.PersonalDictionaryEntry

class BackupFolderException(message: String) : RuntimeException(message)

interface DeviceBackupStorage {
    fun read(folderUri: String): ByteArray?
    fun replace(folderUri: String, bytes: ByteArray, expected: ByteArray?)
    fun release(folderUri: String) = Unit
    /** Tulis satu berkas bernama di folder keyboard_backup_pgp yang sama (backup passkey gabungan). */
    fun writeNamed(folderUri: String, name: String, bytes: ByteArray) = Unit
    /** Baca satu berkas bernama di folder keyboard_backup_pgp. */
    fun readNamed(folderUri: String, name: String): ByteArray? = null
    /** Baca berkas teks polos bernama (backup otomatis snip) di folder yang sama. */
    fun readPlain(folderUri: String, name: String): ByteArray? = null
    /** Tulis berkas teks polos bernama (backup otomatis snip) di folder yang sama. */
    fun writePlain(folderUri: String, name: String, bytes: ByteArray) = Unit
}

class AndroidDeviceBackupStorage(context: Context) : DeviceBackupStorage {
    private val resolver = context.applicationContext.contentResolver

    override fun release(folderUri: String) {
        resolver.releasePersistableUriPermission(
            Uri.parse(folderUri),
            android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        )
    }

    private fun read(uri: Uri): ByteArray = resolver.openInputStream(uri)?.use { it.readBounded() }
        ?: error(KeyboardApp.getString(R.string.err_backup_unreadable))

    override fun read(folderUri: String): ByteArray? = inFolder(folderUri, createIfMissing = false) { tree, parent ->
        val files = lookup(tree, parent)
        (files[DeviceDictionaryBackupManager.FILE_NAME] ?: files[PREVIOUS])?.let(::read)
    }

    override fun replace(folderUri: String, bytes: ByteArray, expected: ByteArray?) {
        inFolder(folderUri, createIfMissing = true) { tree, parent ->
            val files = lookup(tree, parent)
            val old = files[DeviceDictionaryBackupManager.FILE_NAME]
            var previous = files[PREVIOUS]
            val actual = (old ?: previous)?.let(::read)
            check(if (expected == null) actual == null else actual?.contentEquals(expected) == true) {
                KeyboardApp.getString(R.string.err_changed_outside)
            }
            // Only ciphertext is staged. Never truncate the existing backup to write a new one.
            files[STAGED]?.let { check(DocumentsContract.deleteDocument(resolver, it)) }
            val staged = DocumentsContract.createDocument(resolver, parent, "application/octet-stream", STAGED)
                ?: error(KeyboardApp.getString(R.string.err_temp_create))
            var committed = false
            try {
                resolver.openOutputStream(staged, "wt")?.use { it.write(bytes) }
                    ?: error(KeyboardApp.getString(R.string.err_temp_write))
                check(read(staged).contentEquals(bytes)) { KeyboardApp.getString(R.string.err_temp_incomplete) }
                if (old != null) {
                    previous?.let { check(DocumentsContract.deleteDocument(resolver, it)) }
                    previous = null
                    previous = rename(old, PREVIOUS)
                }
                rename(staged, DeviceDictionaryBackupManager.FILE_NAME)
                committed = true
            } finally {
                if (!committed) {
                    // If rollback is unavailable, a subsequent read still uses the previous OpenPGP file.
                    previous?.let { runCatching { rename(it, DeviceDictionaryBackupManager.FILE_NAME) } }
                    runCatching { DocumentsContract.deleteDocument(resolver, staged) }
                }
            }
            previous?.let { runCatching { DocumentsContract.deleteDocument(resolver, it) } }
            Unit
        }
    }

    override fun writeNamed(folderUri: String, name: String, bytes: ByteArray) =
        writeNamedStaged(folderUri, name, bytes, "application/octet-stream")

    override fun writePlain(folderUri: String, name: String, bytes: ByteArray) =
        writeNamedStaged(folderUri, name, bytes, "application/json")

    // Tulis lewat berkas stage + verifikasi baca-balik + rename, seperti cadangan
    // utama: kegagalan di tengah tidak menghapus berkas lama.
    private fun writeNamedStaged(folderUri: String, name: String, bytes: ByteArray, mime: String) {
        inFolder(folderUri, createIfMissing = true) { tree, parent ->
            fun uriOf(childName: String): Uri? = findChildId(tree, parent, childName)
                ?.let { DocumentsContract.buildDocumentUriUsingTree(tree, it) }
            val stagedName = ".$name.stage"
            val previousName = ".$name.prev"
            uriOf(stagedName)?.let { check(DocumentsContract.deleteDocument(resolver, it)) }
            val staged = DocumentsContract.createDocument(resolver, parent, mime, stagedName)
                ?: error(KeyboardApp.getString(R.string.err_temp_create))
            var previous: Uri? = null
            var committed = false
            try {
                resolver.openOutputStream(staged, "wt")?.use { it.write(bytes) }
                    ?: error(KeyboardApp.getString(R.string.err_temp_write))
                check(read(staged).contentEquals(bytes)) {
                    KeyboardApp.getString(R.string.err_temp_incomplete)
                }
                uriOf(name)?.let { old ->
                    uriOf(previousName)?.let { check(DocumentsContract.deleteDocument(resolver, it)) }
                    previous = rename(old, previousName)
                }
                rename(staged, name)
                committed = true
            } finally {
                if (!committed) {
                    previous?.let { runCatching { rename(it, name) } }
                    runCatching { DocumentsContract.deleteDocument(resolver, staged) }
                }
            }
            previous?.let { runCatching { DocumentsContract.deleteDocument(resolver, it) } }
            Unit
        }
    }

    override fun readNamed(folderUri: String, name: String): ByteArray? =
        inFolder(folderUri, createIfMissing = false) { tree, parent ->
            findChildId(tree, parent, name)?.let {
                read(DocumentsContract.buildDocumentUriUsingTree(tree, it))
            }
        }

    override fun readPlain(folderUri: String, name: String): ByteArray? =
        inFolder(folderUri, createIfMissing = false) { tree, parent ->
            findChildId(tree, parent, name)?.let {
                read(DocumentsContract.buildDocumentUriUsingTree(tree, it))
            }
        }

    private fun rename(uri: Uri, name: String): Uri = DocumentsContract.renameDocument(resolver, uri, name)
        ?: error(KeyboardApp.getString(R.string.err_replace_unsafe))

    private fun lookup(tree: Uri, parent: Uri): Map<String, Uri> = buildMap {
        for ((name, id) in listChildren(tree, parent)) {
            if (name == DeviceDictionaryBackupManager.FILE_NAME || name == STAGED || name == PREVIOUS) {
                put(name, DocumentsContract.buildDocumentUriUsingTree(tree, id))
            }
        }
    }

    // Daftar (nama, id) anak folder. Query yang melempar error atau mengembalikan null diulang
    // beberapa kali sebelum dianggap tidak bisa dibaca.
    private fun listChildren(tree: Uri, parent: Uri): List<Pair<String, String>> {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getDocumentId(parent))
        val columns = arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_DOCUMENT_ID)
        for (attempt in 0 until LIST_ATTEMPTS) {
            val rows = try {
                resolver.query(children, columns, null, null, null)
            } catch (e: SecurityException) {
                throw e
            } catch (e: RuntimeException) {
                android.util.Log.w(TAG, "query isi folder gagal, percobaan ${attempt + 1}: ${e.javaClass.simpleName}", e)
                null
            }
            if (rows != null) {
                return rows.use { cursor ->
                    buildList {
                        while (cursor.moveToNext()) add(cursor.getString(0) to cursor.getString(1))
                    }
                }
            }
            android.util.Log.w(TAG, "query isi folder null, percobaan ${attempt + 1}")
            if (attempt + 1 < LIST_ATTEMPTS) {
                if (Thread.currentThread().isInterrupted) break
                try {
                    Thread.sleep(LIST_RETRY_MS)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    break
                }
            }
        }
        throw BackupFolderException(KeyboardApp.getString(R.string.err_folder_unreadable))
    }

    private fun findChildId(tree: Uri, parent: Uri, name: String): String? =
        listChildren(tree, parent).firstOrNull { it.first == name }?.second

    private inline fun <T> inFolder(folderUri: String, createIfMissing: Boolean, action: (Uri, Uri) -> T): T? {
        if (!DeviceDictionaryBackupManager.isValidFolderTreeUri(folderUri)) {
            throw BackupFolderException(KeyboardApp.getString(R.string.err_folder_not_device))
        }
        val tree = Uri.parse(folderUri)
        if (resolver.persistedUriPermissions.none { it.uri == tree && it.isReadPermission && it.isWritePermission }) {
            throw BackupFolderException(KeyboardApp.getString(R.string.err_folder_permission_lost))
        }
        return try {
            val root = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            val folder = if (createIfMissing) {
                backupFolder(tree, root)
            } else {
                findChildId(tree, root, DeviceDictionaryBackupManager.BACKUP_FOLDER_NAME)?.let {
                    DocumentsContract.buildDocumentUriUsingTree(tree, it)
                } ?: return null
            }
            action(tree, folder)
        } catch (_: SecurityException) {
            throw BackupFolderException(KeyboardApp.getString(R.string.err_folder_access_denied))
        }
    }

    // Folder cadangan otomatis: <folder pilihan>/keyboard_backup_pgp. Dibuat jika belum ada, tanpa penomoran.
    private fun backupFolder(tree: Uri, root: Uri): Uri {
        findChildId(tree, root, DeviceDictionaryBackupManager.BACKUP_FOLDER_NAME)?.let {
            return DocumentsContract.buildDocumentUriUsingTree(tree, it)
        }
        DocumentsContract.createDocument(
            resolver, root, DocumentsContract.Document.MIME_TYPE_DIR, DeviceDictionaryBackupManager.BACKUP_FOLDER_NAME
        )?.let { return it }
        // Pembuatan gagal: cek lagi, mungkin folder sudah ada sehingga tidak perlu dibuat ulang.
        findChildId(tree, root, DeviceDictionaryBackupManager.BACKUP_FOLDER_NAME)?.let {
            return DocumentsContract.buildDocumentUriUsingTree(tree, it)
        }
        throw BackupFolderException(KeyboardApp.getString(R.string.err_folder_create))
    }

    private fun InputStream.readBounded(): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        var size = 0
        while (true) {
            val read = read(buffer)
            if (read < 0) return output.toByteArray()
            size += read
            require(size <= OpenPgpBackupCipher.MAX_FILE) { KeyboardApp.getString(R.string.err_file_too_large_pgp) }
            output.write(buffer, 0, read)
        }
    }

    private companion object {
        const val PREVIOUS = ".keyboard-prev.pgp"
        const val STAGED = ".keyboard-stage.pgp"
        const val TAG = "DeviceBackup"
        const val LIST_ATTEMPTS = 3
        const val LIST_RETRY_MS = 300L
    }
}

internal data class LocalBackupSnapshot(
    val entries: List<PersonalDictionaryEntry>,
    val folders: List<String>,
    val lastSyncedAt: Long,
    val entriesRevision: String?,
    val foldersRevision: String?
)

sealed interface DeviceSyncResult {
    data object Locked : DeviceSyncResult
    data class Synced(val message: String) : DeviceSyncResult
    data class Error(val message: String) : DeviceSyncResult
}

class DeviceDictionaryBackupManager(
    private val settingsRepository: SettingsRepository,
    private val storage: DeviceBackupStorage,
    private val passwordCipher: BackupPasswordCipher = BackupPasswordVault,
    private val cipher: BackupCipher = OpenPgpBackupCipher,
) {
    private val mutex = Mutex()
    private var key: ByteArray? = null

    suspend fun unlockAndSync(password: String): DeviceSyncResult = mutex.withLock {
        clearPassword()
        if (!BackupPasswordRules.isValidPassword(password)) {
            return@withLock DeviceSyncResult.Error(KeyboardApp.getString(R.string.err_password_empty))
        }
        unlockWith(BackupPasswordRules.trimPassword(password))
    }

    /** Dipakai saat aplikasi dibuka: memakai kata sandi tersimpan di perangkat. */
    suspend fun autoUnlock(): DeviceSyncResult = mutex.withLock {
        clearPassword()
        val stored = settingsRepository.getDeviceBackupPasswordCipher().orEmpty()
        if (stored.isEmpty()) return@withLock DeviceSyncResult.Locked
        val password = withContext(Dispatchers.IO) { passwordCipher.decryptOrNull(stored) }
        // Kunci Keystore hilang atau nilai rusak: kata sandi tersimpan tidak berguna lagi.
        if (password == null || !BackupPasswordRules.isValidPassword(password)) {
            settingsRepository.saveDeviceBackupPassword(null)
            return@withLock DeviceSyncResult.Locked
        }
        unlockWith(BackupPasswordRules.trimPassword(password))
    }

    suspend fun forgetPassword() = mutex.withLock {
        clearPassword()
        settingsRepository.saveDeviceBackupPassword(null)
    }

    private suspend fun unlockWith(password: String): DeviceSyncResult {
        val candidate = password.toByteArray(Charsets.UTF_8)
        try {
            return sync(candidate).also {
                if (it is DeviceSyncResult.Synced) {
                    key = candidate
                    settingsRepository.saveDeviceBackupPassword(
                        withContext(Dispatchers.IO) { passwordCipher.encrypt(password) }
                    )
                }
            }
        } finally {
            if (key !== candidate) candidate.fill(0)
        }
    }

    suspend fun syncNow(): DeviceSyncResult = mutex.withLock {
        val password = key ?: return@withLock DeviceSyncResult.Locked
        sync(password).also { if (it is DeviceSyncResult.Error) clearPassword() }
    }

    suspend fun lock() = mutex.withLock { clearPassword() }

    suspend fun selectFolder(treeUri: String) = mutex.withLock {
        clearPassword()
        val previous = settingsRepository.getCurrentSyncLocalState().deviceBackupTreeUri
        settingsRepository.saveDeviceBackupTreeUri(treeUri)
        if (previous.isNotEmpty() && previous != treeUri) runCatching { storage.release(previous) }
        Unit
    }

    private fun clearPassword() {
        key?.fill(0)
        key = null
    }

    private suspend fun sync(password: ByteArray): DeviceSyncResult = withContext(Dispatchers.IO) {
        try {
            val folder = settingsRepository.getCurrentSyncLocalState().deviceBackupTreeUri
            val existing = storage.read(folder)
            // Autentikasi dan validasi seluruh berkas sebelum mengubah data lokal atau menulis berkas.
            // Berkas rusak/metadata tidak cocok tidak digabung dan ditulis ulang dari data lokal
            // pada sync ini juga, tanpa salinan. Kata sandi salah menghentikan sync sebelum
            // data lokal atau berkas apa pun diubah.
            val mainDecoded = existing?.let { decodeRemote(it, password) }
            val remote = mainDecoded?.value
            val mainCorrupt = mainDecoded?.corrupt == true
            val now = System.currentTimeMillis()
            // Pembersihan tombstone tiap 7 hari. Berkas lama dibersihkan dulu supaya merge tidak mengembalikannya.
            val cleanup = settingsRepository.isTombstoneCleanupDue(now)
            val remoteForMerge = if (cleanup && remote != null) {
                remote.copy(entries = remote.entries.filterNot { SettingsRepository.isTombstoneExpired(it.entry, now) })
            } else remote
            // Pulihkan passkey + allowlist kustom dari berkas `passkey.pgp`
            // (fallback baca nama lama `keyboard-passkey.pgp` saat migrasi).
            // Berkas rusak tidak digabung dan ditulis ulang dari data lokal di bawah.
            currentCoroutineContext().ensureActive()
            val passkeyPrimaryBytes = storage.readNamed(folder, PasskeyBackup.FILE_NAME)
            val passkeyFromLegacy = passkeyPrimaryBytes == null
            val passkeyBytes = passkeyPrimaryBytes ?: storage.readNamed(folder, PasskeyBackup.LEGACY_FILE_NAME)
            currentCoroutineContext().ensureActive()
            val passkeyDecoded = passkeyBytes?.let { bytes ->
                decodeNamed(bytes, password) { PasskeyBackup.decodeWithAllowlist(it) }
            }
            val remotePasskeyData = passkeyDecoded?.value
            val passkeyCorrupt = passkeyDecoded?.corrupt == true
            val remotePasskeys = remotePasskeyData?.passkeys
            val remoteAllowlist = remotePasskeyData?.customAllowlist.orEmpty()
            val remoteRemovedAllowlist = remotePasskeyData?.removedAllowlist.orEmpty()
            // Baca cadangan khusus folder env (`env.pgp`, fallback `keyboard-env.pgp`).
            // Berkas rusak tidak digabung dan ditulis ulang dari data lokal di bawah.
            currentCoroutineContext().ensureActive()
            val envPrimaryBytes = storage.readNamed(folder, EnvBackup.FILE_NAME)
            val envFromLegacy = envPrimaryBytes == null
            val envBytes = envPrimaryBytes ?: storage.readNamed(folder, EnvBackup.LEGACY_FILE_NAME)
            currentCoroutineContext().ensureActive()
            val envDecoded = envBytes?.let { bytes ->
                decodeNamed(bytes, password) { EnvBackup.decode(it) }
            }
            val remoteEnv = envDecoded?.value
            val envCorrupt = envDecoded?.corrupt == true
            val remoteEnvForMerge = if (cleanup && remoteEnv != null) {
                remoteEnv.copy(entries = remoteEnv.entries.filterNot { SettingsRepository.isTombstoneExpired(it.entry, now) })
            } else remoteEnv
            // Backup otomatis snip (`snip.json`, fallback `keyboard-snip.json`) dibaca dan
            // divalidasi sebelum data lokal diubah. Berkas yang formatnya rusak tidak
            // digabung dan ditulis ulang dari data lokal di bawah.
            currentCoroutineContext().ensureActive()
            val snipPrimaryBytes = storage.readPlain(folder, SnipTransfer.FILE_NAME)
            val snipFromLegacy = snipPrimaryBytes == null
            val snipBytes = snipPrimaryBytes ?: storage.readPlain(folder, SnipTransfer.LEGACY_FILE_NAME)
            val snipDecoded = snipBytes?.let(::decodeSnip)
            val snipFile = snipDecoded?.value
            val snipCorrupt = snipDecoded?.corrupt == true
            val snipRows = snipFile?.entries
            val anyCorrupt = mainCorrupt || passkeyCorrupt || envCorrupt || snipCorrupt
            // Semua berkas sudah terautentikasi/tervalidasi; baru sekarang data lokal digabung.
            var passkeyImportOk = true
            if (!remotePasskeys.isNullOrEmpty()) {
                currentCoroutineContext().ensureActive()
                passkeyImportOk = runCatchingNonCancel {
                    settingsRepository.mergePasskeysFromBackup(remotePasskeys)
                }.isSuccess
            }
            val (mergedCustomAllowlist, mergedRemovedAllowlist) =
                if (remoteAllowlist.isNotEmpty() || remoteRemovedAllowlist.isNotEmpty()) {
                    currentCoroutineContext().ensureActive()
                    runCatchingNonCancel {
                        settingsRepository.mergeCustomPasskeyAllowlistFromBackup(
                            remoteAllowlist, remoteRemovedAllowlist
                        )
                    }.getOrElse {
                        settingsRepository.getCustomPasskeyAllowlist() to
                            settingsRepository.getRemovedCustomPasskeyAllowlist()
                    }
                } else {
                    settingsRepository.getCustomPasskeyAllowlist() to
                        settingsRepository.getRemovedCustomPasskeyAllowlist()
                }
            val combinedRemoteForMerge = EnvBackup.combineForMerge(remoteForMerge, remoteEnvForMerge)
            // Gabungkan cadangan OpenPGP utama + env dulu agar penghapusan, Sampah,
            // dan perubahan dari perangkat lain sudah masuk sebelum snip polos digabung.
            currentCoroutineContext().ensureActive()
            var local = settingsRepository.mergeDeviceBackup(combinedRemoteForMerge)
            // Berkas teks polos hanya digabungkan bila isinya berubah di luar aplikasi
            // sejak sync terakhir, agar entri yang dihapus/diedit/dipindah lokal tidak hidup lagi.
            val snipHash = snipBytes?.let(::sha256Hex)
            val lastSnipHash = settingsRepository.getLastSnipBackupHash()
            if (snipRows != null && (snipRows.isNotEmpty() || snipFile?.scopeSubfolder?.isNotBlank() == true) && snipHash != lastSnipHash) {
                settingsRepository.mergeSnipBackup(snipRows, scopeSubfolder = snipFile?.scopeSubfolder.orEmpty())
                currentCoroutineContext().ensureActive()
                local = settingsRepository.mergeDeviceBackup(null)
            }
            val localForFile = if (cleanup) {
                local.entries.filterNot { SettingsRepository.isTombstoneExpired(it, now) }
            } else local.entries
            val passkeyRecords = settingsRepository.getPasskeys()
            val recordByCredential = passkeyRecords.associateBy { it.credentialId }
            // Passkey disimpan eksklusif di passkey.pgp bila berkas itu valid & terimpor;
            // entri utama hanya membawa tautan `passkeyId` tanpa menduplikasi kunci privat.
            val allEntries = localForFile.map { entry ->
                val embeddedPasskey = if (passkeyImportOk) null else recordByCredential[entry.passkeyId]
                PortableBackupEntry.fromLocal(entry, embeddedPasskey)
            }.sortedBy { it.entry.id }

            // Anti-Timpa Data Kosong: cek gabungan seluruh berkas terhadap data lokal.
            val localEmpty = isBackupContentEmpty(allEntries, local.folders)
            val remoteCombinedRaw = EnvBackup.combineForMerge(remote, remoteEnv)
            val remoteHadData = remoteCombinedRaw != null && !isBackupContentEmpty(remoteCombinedRaw.entries, remoteCombinedRaw.folders)
            // Penjaga anti-timpa-kosong hanya melindungi berkas yang masih valid.
            // Berkas rusak tetap ditulis ulang dari lokal, sedangkan penulisan berkas
            // valid lain ditahan selama penjaga ini aktif.
            val emptyLocalGuard = (existing != null || envBytes != null) && localEmpty && remoteHadData
            if (emptyLocalGuard && !anyCorrupt) {
                throw IllegalStateException(KeyboardApp.getString(R.string.err_empty_local_overwrite))
            }

            // Partisi eksklusif 4 berkas (0% redundansi, nama mengikuti folder kamus pribadi):
            // - env.pgp: khusus folder env (beserta subfolder & tombstonenya)
            // - passkey.pgp: khusus rekaman PortablePasskey + allowlist kustom passkey
            // - snip.json: khusus entri snip aktif
            // - keyboard.pgp: sisanya (tanpa env, tanpa snip aktif, tanpa blob passkey)
            val envFolders = local.folders.filter(EnvBackup::isEnvFolderPath).sorted()
            val envEntries = allEntries.filter(EnvBackup::isEnvEntry).sortedBy { it.entry.id }
            val mainFolders = local.folders.filterNot(EnvBackup::isEnvFolderPath)
            val mainEntries = allEntries.filterNot { entry ->
                EnvBackup.isEnvEntry(entry) || EnvBackup.isActiveSnipEntry(entry)
            }.sortedBy { it.entry.id }

            // Dibandingkan dengan berkas asli, sehingga migrasi / tombstone kedaluwarsa memicu penulisan ulang.
            val rawChanged = remote == null ||
                mainFolders != remote.folders ||
                mainEntries != remote.entries.sortedBy { it.entry.id }
            val changed = mainCorrupt ||
                (!emptyLocalGuard &&
                    if (existing != null && localEmpty && local.entries.isEmpty()) false else rawChanged)
            val updatedAt = maxOf(System.currentTimeMillis(), local.lastSyncedAt, remoteCombinedRaw?.updatedAtMillis ?: 0)
            // Rekaman passkey lokal divalidasi sebelum berkas apa pun ditulis, agar
            // passkey lokal yang tidak terbaca tidak meninggalkan penulisan separuh jalan.
            val portablePasskeys = if (passkeyImportOk) {
                passkeyRecords.map { record ->
                    PortablePasskey(
                        credentialId = record.credentialId,
                        rpId = record.rpId,
                        userName = record.userName,
                        userDisplayName = record.userDisplayName,
                        userHandle = record.userHandle,
                        privateKeyPkcs8B64Url = SecretVault.decryptSecretOrNull(record.privateKeyCipher)
                            ?: error(KeyboardApp.getString(R.string.err_passkey_unreadable)),
                        signCount = record.signCount,
                        fileName = record.fileName,
                        updatedAtMillis = record.updatedAtMillis
                    )
                }.sortedBy { it.credentialId }
            } else emptyList()
            if (changed) {
                val payload = DeviceBackupPayload(updatedAt, mainFolders, mainEntries)
                storage.replace(folder, cipher.encode(payload.encode(), password), existing)
            }
            // Tulis berkas khusus env (`env.pgp`) bila berubah, migrasi nama lama, atau rusak.
            run {
                val envChanged = envCorrupt ||
                    remoteEnv == null ||
                    envFromLegacy ||
                    envFolders != remoteEnv.folders.sorted() ||
                    envEntries != remoteEnv.entries.sortedBy { it.entry.id }
                if ((envCorrupt || !emptyLocalGuard) && envChanged &&
                    !(envBytes == null && envEntries.isEmpty() && envFolders.isEmpty())
                ) {
                    currentCoroutineContext().ensureActive()
                    val envPayload = DeviceBackupPayload(updatedAt, envFolders, envEntries)
                    storage.writeNamed(
                        folder,
                        EnvBackup.FILE_NAME,
                        cipher.encode(EnvBackup.encode(envPayload), password)
                    )
                }
            }
            // Backup otomatis passkey + allowlist kustom dalam satu berkas `passkey.pgp`
            // terenkripsi OpenPGP dengan kata sandi cadangan. Berkas rusak ditulis ulang
            // dari data lokal; kegagalan impor berkas valid tetap menahan penulisan.
            if (passkeyImportOk) {
                val passkeyChanged = passkeyCorrupt ||
                    passkeyFromLegacy ||
                    portablePasskeys != remotePasskeys.orEmpty().sortedBy { it.credentialId } ||
                    mergedCustomAllowlist != remoteAllowlist || mergedRemovedAllowlist != remoteRemovedAllowlist
                if ((passkeyCorrupt || !emptyLocalGuard) && passkeyChanged &&
                    !(passkeyBytes == null && portablePasskeys.isEmpty() && mergedCustomAllowlist.isEmpty() && mergedRemovedAllowlist.isEmpty())
                ) {
                    currentCoroutineContext().ensureActive()
                    storage.writeNamed(
                        folder,
                        PasskeyBackup.FILE_NAME,
                        cipher.encode(PasskeyBackup.encode(portablePasskeys, mergedCustomAllowlist, mergedRemovedAllowlist), password)
                    )
                }
            }
            // Tulis ulang berkas backup otomatis snip (`snip.json`, teks polos) bila
            // berubah, migrasi nama lama, atau formatnya rusak. Kegagalan menulis ulang
            // berkas rusak menggagalkan sync, bukan diam-diam membiarkannya rusak.
            run {
                val snipJson = SnipTransfer.encode(local.entries).toByteArray(Charsets.UTF_8)
                val needsWrite = snipCorrupt ||
                    (!emptyLocalGuard &&
                        (snipFromLegacy || snipBytes == null || !snipBytes.contentEquals(snipJson)))
                val wroteOrSame = if (needsWrite) {
                    if (snipCorrupt) {
                        storage.writePlain(folder, SnipTransfer.FILE_NAME, snipJson)
                        true
                    } else {
                        runCatchingNonCancel { storage.writePlain(folder, SnipTransfer.FILE_NAME, snipJson) }.isSuccess
                    }
                } else {
                    true
                }
                if (wroteOrSame) {
                    settingsRepository.saveLastSnipBackupHash(sha256Hex(snipJson))
                }
            }
            // Hanya setelah berkas berhasil ditulis, tombstone kedaluwarsa dibuang dari data lokal.
            if (cleanup) settingsRepository.purgeExpiredTombstones(now)
            val message = when {
                existing == null -> KeyboardApp.getString(R.string.sync_created)
                changed || anyCorrupt -> KeyboardApp.getString(R.string.sync_updated)
                else -> KeyboardApp.getString(R.string.sync_up_to_date)
            }
            settingsRepository.markDeviceBackupSynced(
                local,
                if (changed || anyCorrupt) updatedAt else remote?.updatedAtMillis ?: updatedAt,
                message
            )
            DeviceSyncResult.Synced(message)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            val message = when (e) {
                is BackupFolderException, is BackupAuthException -> e.message
                is IllegalStateException, is IllegalArgumentException -> e.message?.takeIf { message ->
                    SAFE_ERRORS.any { KeyboardApp.getString(it) == message }
                }
                else -> null
            }
            // Kata sandi tersimpan salah: hapus agar tidak terus dicoba otomatis.
            // Berkas rusak ditulis ulang, bukan alasan menghapus kata sandi.
            if (e is BackupAuthException) {
                settingsRepository.saveDeviceBackupPassword(null)
            }
            DeviceSyncResult.Error(message ?: KeyboardApp.getString(R.string.err_sync_generic))
        }
    }

    private inline fun <T> runCatchingNonCancel(block: () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    /** Hasil baca satu berkas cadangan: isi valid, atau rusak dan wajib ditulis ulang dari lokal. */
    private data class DecodedBackup<T>(val value: T?, val corrupt: Boolean = false)

    private fun decodeRemote(file: ByteArray, password: ByteArray): DecodedBackup<DeviceBackupPayload> =
        decodeNamed(file, password) { DeviceBackupPayload.decode(it) }

    /**
     * Dekripsi + validasi metadata satu berkas OpenPGP.
     * Format rusak atau metadata tidak cocok berarti berkas rusak: isinya tidak
     * digabung dan pemanggil menulisnya ulang dari data lokal, tanpa salinan.
     * Kata sandi salah ([BackupAuthException]) diteruskan agar sync berhenti
     * sebelum data lokal atau berkas apa pun diubah.
     */
    private fun <T> decodeNamed(
        file: ByteArray,
        password: ByteArray,
        decode: (String) -> T
    ): DecodedBackup<T> = try {
        DecodedBackup(decode(cipher.decode(file, password)))
    } catch (e: BackupAuthException) {
        throw e
    } catch (_: BackupFormatException) {
        DecodedBackup(null, corrupt = true)
    } catch (e: IllegalArgumentException) {
        // Berkas/data terlalu besar bukan kerusakan format: berhenti, jangan ditimpa.
        if (e.message == KeyboardApp.getString(R.string.err_file_too_large_pgp) ||
            e.message == KeyboardApp.getString(R.string.err_data_too_large_pgp)
        ) throw e
        DecodedBackup(null, corrupt = true)
    } catch (_: JSONException) {
        DecodedBackup(null, corrupt = true)
    } catch (_: ClassCastException) {
        DecodedBackup(null, corrupt = true)
    } catch (_: NullPointerException) {
        DecodedBackup(null, corrupt = true)
    } catch (_: IllegalStateException) {
        DecodedBackup(null, corrupt = true)
    }

    /** Berkas snip teks polos: UTF-8 atau format JSON rusak berarti wajib ditulis ulang dari lokal. */
    private fun decodeSnip(bytes: ByteArray): DecodedBackup<SnipTransfer.SnipFile> = try {
        val text = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
            .toString()
        DecodedBackup(SnipTransfer.parseFile(text))
    } catch (_: Exception) {
        DecodedBackup(null, corrupt = true)
    }

    private fun isBackupContentEmpty(entries: List<PortableBackupEntry>, folders: List<String>): Boolean =
        entries.none { !it.entry.deleted } && folders.none {
            it !in SettingsRepository.PRIMARY_FOLDERS &&
                !SettingsRepository.isPermanentGeneratorSubfolder(it)
        }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    companion object {
        const val FILE_NAME = "keyboard.pgp"
        // Nama folder = nama apk + jenis file + format file.
        const val BACKUP_FOLDER_NAME = "keyboard_backup_pgp"
        // Lokasi awal pemilih folder: /storage/emulated/0/documents.
        const val DOCUMENTS_VOLUME_ID = "primary:Documents"
        private const val AUTHORITY = "com.android.externalstorage.documents"

        // Pesan dari kode sendiri yang boleh ditampilkan. Dibandingkan dengan teks resource bahasa aktif.
        private val SAFE_ERRORS = setOf(
            R.string.err_seed_unreadable,
            R.string.err_changed_outside,
            R.string.err_pgp_unsupported,
            R.string.err_file_too_large_pgp,
            R.string.err_data_too_large_pgp,
            R.string.err_empty_local_overwrite,
            R.string.err_backup_id_conflict_a2f
        )

        fun folderPath(treeUri: String): String? = runCatching {
            val uri = Uri.parse(treeUri)
            require(uri.scheme == "content" && uri.authority == AUTHORITY && DocumentsContract.isTreeUri(uri))
            val id = DocumentsContract.getTreeDocumentId(uri)
            val colon = id.indexOf(':')
            require(colon > 0)
            val volume = id.substring(0, colon)
            val segments = id.substring(colon + 1).split('/').filter { it.isNotEmpty() }
            require(segments.none { it == "." || it == ".." })
            val relative = segments.joinToString("/")
            if (volume == "primary") {
                relative.ifEmpty { KeyboardApp.getString(R.string.storage_internal) }
            } else {
                KeyboardApp.getString(R.string.storage_sd_card, volume) + if (relative.isEmpty()) "" else "/$relative"
            }
        }.getOrNull()

        fun isValidFolderTreeUri(treeUri: String): Boolean = folderPath(treeUri) != null
    }
}
