package runee.`fun`.keyboard.ui.vxenc

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import runee.`fun`.keyboard.R
import runee.`fun`.keyboard.data.BackupCodec
import java.io.IOException

/** Keadaan layar Berkas VXENC. [error] dan [notice] sudah berupa teks, dan [saveName] memicu CreateDocument. */
data class VxencUi(
    val busy: Boolean = false,
    val fileName: String? = null,
    val error: String? = null,
    val notice: String? = null,
    val saveName: String? = null,
)

/**
 * Enkripsi, dekripsi, dan ganti sandi berkas dengan VXENC v1 (AES-256-GCM).
 * Sandi tidak disimpan. Berkas dibaca penuh ke memori, dibatasi [BackupCodec.MAX_CLEAR] / [BackupCodec.MAX_FILE].
 * Hasil disimpan di memori sampai pengguna memilih lokasi simpan, lalu dikosongkan.
 * Satu ViewModel untuk satu layar, sesuai 02-proyek.md.
 */
class VxencViewModel(app: Application) : AndroidViewModel(app) {

    private val resolver = app.contentResolver

    private val _ui = MutableStateFlow(VxencUi())
    val ui: StateFlow<VxencUi> = _ui.asStateFlow()

    private var pendingInput: Uri? = null
    private var pendingResult: ByteArray? = null

    fun clearError() = _ui.update { it.copy(error = null) }
    fun clearNotice() = _ui.update { it.copy(notice = null) }

    /** Simpan lokasi berkas yang dipilih. Nama ditampilkan, isinya dibaca saat operasi dijalankan. */
    fun pickFile(uri: Uri) = viewModelScope.launch(Dispatchers.IO) {
        discardResult()
        pendingInput = uri
        val name = nameOf(uri).ifBlank { text(R.string.vxenc_default_name) }
        _ui.value = VxencUi(fileName = name)
    }

    fun runEncrypt(password: String, confirm: String) = viewModelScope.launch(Dispatchers.IO) {
        val input = pendingInput ?: return@launch fail(text(R.string.vxenc_err_no_file))
        newPasswordProblem(password, confirm)?.let { return@launch fail(text(it)) }
        startBusy()
        val key = BackupCodec.trimPassword(password).toByteArray(Charsets.UTF_8)
        var plain: ByteArray? = null
        try {
            val name = nameOf(input).ifBlank { text(R.string.vxenc_default_name) }
            plain = readLimited(input, BackupCodec.MAX_CLEAR.toLong())
                ?: return@launch fail(text(R.string.vxenc_err_too_large))
            val out = BackupCodec.encodeBytes(plain, key)
            if (!roundTripMatches(out, key, plain)) {
                out.fill(0)
                return@launch fail(text(R.string.vxenc_err_verify))
            }
            complete(out, cipherNameOf(name))
        } catch (e: IOException) {
            fail(text(R.string.vxenc_err_io))
        } finally {
            plain?.fill(0)
            key.fill(0)
        }
    }

    fun runDecrypt(password: String) = viewModelScope.launch(Dispatchers.IO) {
        val input = pendingInput ?: return@launch fail(text(R.string.vxenc_err_no_file))
        val clean = BackupCodec.trimPassword(password)
        if (clean.isEmpty()) return@launch fail(text(R.string.vxenc_err_password_empty))
        // Sandi untuk membuka tidak punya minimum. Sandi yang melebihi 128 byte pasti salah.
        if (!BackupCodec.isValidPassword(clean)) return@launch fail(text(R.string.err_auth_failed))
        startBusy()
        val key = clean.toByteArray(Charsets.UTF_8)
        try {
            val name = nameOf(input)
            val encrypted = readLimited(input, BackupCodec.MAX_FILE.toLong())
                ?: return@launch fail(text(R.string.vxenc_err_too_large))
            val plain = BackupCodec.decodeBytes(encrypted, key)
            complete(plain, plainNameOf(name))
        } catch (e: BackupCodec.AuthenticationException) {
            fail(e.message ?: text(R.string.err_auth_failed))
        } catch (e: IllegalArgumentException) {
            fail(e.message ?: text(R.string.err_not_vxenc_v1))
        } catch (e: IOException) {
            fail(text(R.string.vxenc_err_io))
        } finally {
            key.fill(0)
        }
    }

    /** Ganti sandi tanpa menyimpan hasil dekripsi ke lokasi lain. Nama usulannya sama dengan berkas asli. */
    fun runChangePassword(oldPassword: String, newPassword: String, confirm: String) = viewModelScope.launch(Dispatchers.IO) {
        val input = pendingInput ?: return@launch fail(text(R.string.vxenc_err_no_file))
        val oldClean = BackupCodec.trimPassword(oldPassword)
        if (oldClean.isEmpty()) return@launch fail(text(R.string.vxenc_err_password_empty))
        newPasswordProblem(newPassword, confirm)?.let { return@launch fail(text(it)) }
        startBusy()
        val oldKey = oldClean.toByteArray(Charsets.UTF_8)
        val newKey = BackupCodec.trimPassword(newPassword).toByteArray(Charsets.UTF_8)
        try {
            val name = nameOf(input).ifBlank { text(R.string.vxenc_default_name) }
            val encrypted = readLimited(input, BackupCodec.MAX_FILE.toLong())
                ?: return@launch fail(text(R.string.vxenc_err_too_large))
            val plain = BackupCodec.decodeBytes(encrypted, oldKey)
            val out = try {
                BackupCodec.encodeBytes(plain, newKey)
            } finally {
                plain.fill(0)
            }
            complete(out, name)
        } catch (e: BackupCodec.AuthenticationException) {
            fail(e.message ?: text(R.string.err_auth_failed))
        } catch (e: IllegalArgumentException) {
            fail(e.message ?: text(R.string.err_not_vxenc_v1))
        } catch (e: IOException) {
            fail(text(R.string.vxenc_err_io))
        } finally {
            oldKey.fill(0)
            newKey.fill(0)
        }
    }

    /**
     * Dipanggil setelah pengguna memilih lokasi simpan, atau membatalkan (uri null).
     * Setelah ditulis, berkas dibaca ulang dan harus identik dengan hasil di memori.
     */
    fun finishFileSave(uri: Uri?) = viewModelScope.launch(Dispatchers.IO) {
        val bytes = takeResult()
        _ui.update { it.copy(saveName = null) }
        if (uri == null || bytes == null) {
            bytes?.fill(0)
            return@launch
        }
        _ui.update { it.copy(busy = true, error = null) }
        var readBack: ByteArray? = null
        try {
            resolver.openOutputStream(uri, "wt")?.use { it.write(bytes) } ?: throw IOException()
            readBack = resolver.openInputStream(uri)?.use { it.readBytes() } ?: throw IOException()
            if (readBack.contentEquals(bytes)) {
                _ui.update { it.copy(busy = false, notice = text(R.string.vxenc_notice_saved)) }
            } else {
                fail(text(R.string.vxenc_err_save_mismatch))
            }
        } catch (e: IOException) {
            fail(text(R.string.vxenc_err_io))
        } finally {
            bytes.fill(0)
            readBack?.fill(0)
        }
    }

    /** Kosongkan semua keadaan: berkas, sandi di memori, dan hasil yang belum disimpan. */
    fun lock() {
        discardResult()
        pendingInput = null
        _ui.value = VxencUi()
    }

    override fun onCleared() {
        discardResult()
        super.onCleared()
    }

    /** Pemeriksaan sandi baru: minimal 8 karakter, maks 128 byte, dan konfirmasi harus sama. */
    private fun newPasswordProblem(password: String, confirm: String): Int? {
        val clean = BackupCodec.trimPassword(password)
        return when {
            clean.length < BackupCodec.MIN_NEW_PASSWORD -> R.string.vxenc_err_password_short
            !BackupCodec.isValidPassword(clean) -> R.string.vxenc_err_password_long
            BackupCodec.trimPassword(confirm) != clean -> R.string.vxenc_err_mismatch
            else -> null
        }
    }

    /** Baca ulang hasil enkripsi dengan kunci yang sama. Harus identik dengan plaintext asli. */
    private fun roundTripMatches(out: ByteArray, key: ByteArray, plain: ByteArray): Boolean {
        val back = try {
            BackupCodec.decodeBytes(out, key)
        } catch (_: BackupCodec.AuthenticationException) {
            return false
        } catch (_: IllegalArgumentException) {
            return false
        }
        try {
            return back.contentEquals(plain)
        } finally {
            back.fill(0)
        }
    }

    /** Baca berkas, tolak bila lebih besar dari [max] sebelum dibaca penuh. Null berarti terlalu besar. */
    private fun readLimited(uri: Uri, max: Long): ByteArray? {
        val size = sizeOf(uri)
        if (size > max) return null
        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: throw IOException()
        if (bytes.size > max) {
            bytes.fill(0)
            return null
        }
        return bytes
    }

    private fun nameOf(uri: Uri): String {
        val name: String? = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
        return name.orEmpty()
    }

    private fun sizeOf(uri: Uri): Long =
        resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null
        } ?: -1L

    private fun startBusy() = _ui.update { it.copy(busy = true, error = null, notice = null, saveName = null) }

    private fun complete(bytes: ByteArray, saveName: String) {
        discardResult()
        synchronized(this) { pendingResult = bytes }
        _ui.update { it.copy(busy = false, saveName = saveName) }
    }

    private fun fail(message: String) = _ui.update { it.copy(busy = false, error = message) }

    private fun text(id: Int): String = getApplication<Application>().getString(id)

    @Synchronized
    private fun takeResult(): ByteArray? {
        val bytes = pendingResult
        pendingResult = null
        return bytes
    }

    private fun discardResult() {
        takeResult()?.fill(0)
    }

    private fun cipherNameOf(name: String): String = "$name$SUFFIX"

    private fun plainNameOf(name: String): String {
        val base = if (name.endsWith(SUFFIX, ignoreCase = true)) name.dropLast(SUFFIX.length) else name
        return base.ifBlank { text(R.string.vxenc_default_name) }
    }

    private companion object {
        const val SUFFIX = ".vxenc"
    }
}
