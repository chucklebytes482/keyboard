package runee.`fun`.keyboard

import android.content.Context
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.BaseInputConnection
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import runee.`fun`.keyboard.ime.KeyboardImeService

/**
 * Regresi penyisipan saran tanpa composing text:
 * Hapus dan tulis berada dalam satu beginBatchEdit/endBatchEdit tanpa membaca getTextBeforeCursor
 * di tengah batch, agar editor batching (Compose, Chrome) tidak memicu KEYCODE_DEL asinkron yang
 * memotong ujung teks saran.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ReplaceWordBatchEditTest {

    /** Editor tiruan dengan buffer sungguhan. Mencatat urutan panggilan batch, composing, hapus, tulis, dan tombol. */
    private class LoggingEditorIc(
        view: View,
        initial: String,
        private val deleteReturns: Boolean = true,
    ) : BaseInputConnection(view, false) {
        val buffer = StringBuilder(initial)
        val log = mutableListOf<String>()
        private var batchDepth = 0

        override fun beginBatchEdit(): Boolean {
            batchDepth++
            log += "begin"
            return true
        }

        override fun endBatchEdit(): Boolean {
            batchDepth--
            log += "end"
            return batchDepth > 0
        }

        override fun getTextBeforeCursor(n: Int, flags: Int): CharSequence =
            buffer.substring(maxOf(0, buffer.length - n))

        override fun getSelectedText(flags: Int): CharSequence = ""

        override fun setComposingText(text: CharSequence?, newCursorPosition: Int): Boolean {
            log += "set:${text ?: ""}"
            buffer.append(text?.toString().orEmpty())
            return true
        }

        override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
            log += "delete"
            if (!deleteReturns) return false
            buffer.delete(maxOf(0, buffer.length - beforeLength), buffer.length)
            return true
        }

        override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
            val t = text?.toString().orEmpty()
            log += "commit:$t"
            buffer.append(t)
            return true
        }

        override fun sendKeyEvent(event: KeyEvent?): Boolean {
            if (event?.action == KeyEvent.ACTION_DOWN) {
                log += "key"
                if (event.keyCode == KeyEvent.KEYCODE_DEL && buffer.isNotEmpty()) buffer.deleteCharAt(buffer.length - 1)
            }
            return true
        }
    }

    /**
     * Editor batching seperti Jetpack Compose RecordingInputConnection / Chrome ThreadedInputConnection:
     * deleteSurroundingText dan commitText ditunda sampai endBatchEdit(), getTextBeforeCursor di tengah
     * batch mengembalikan teks lama, dan sendKeyEvent(KEYCODE_DEL) berjalan asinkron sesudah endBatchEdit().
     */
    private class DeferredBatchEditorIc(
        view: View,
        initial: String,
    ) : BaseInputConnection(view, false) {
        val buffer = StringBuilder(initial)
        private val pendingBatchOps = mutableListOf<() -> Unit>()
        private val asyncKeyOps = mutableListOf<() -> Unit>()
        private var batchDepth = 0
        var keyDownCount = 0

        override fun beginBatchEdit(): Boolean {
            batchDepth++
            return true
        }

        override fun endBatchEdit(): Boolean {
            batchDepth--
            if (batchDepth == 0) {
                val ops = pendingBatchOps.toList()
                pendingBatchOps.clear()
                ops.forEach { it() }
                // Simulasi ViewRootImpl yang baru memproses KEYCODE_DEL sesudah batch InputConnection selesai.
                val keys = asyncKeyOps.toList()
                asyncKeyOps.clear()
                keys.forEach { it() }
            }
            return batchDepth > 0
        }

        override fun getTextBeforeCursor(n: Int, flags: Int): CharSequence =
            buffer.substring(maxOf(0, buffer.length - n))

        override fun getSelectedText(flags: Int): CharSequence = ""

        override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
            val op = {
                buffer.delete(maxOf(0, buffer.length - beforeLength), buffer.length)
                Unit
            }
            if (batchDepth > 0) pendingBatchOps += op else op()
            return true
        }

        override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
            val t = text?.toString().orEmpty()
            val op = {
                buffer.append(t)
                Unit
            }
            if (batchDepth > 0) pendingBatchOps += op else op()
            return true
        }

        override fun sendKeyEvent(event: KeyEvent?): Boolean {
            if (event?.action == KeyEvent.ACTION_DOWN && event.keyCode == KeyEvent.KEYCODE_DEL) {
                keyDownCount++
                val op = {
                    if (buffer.isNotEmpty()) buffer.deleteCharAt(buffer.length - 1)
                    Unit
                }
                if (batchDepth > 0) asyncKeyOps += op else op()
            }
            return true
        }
    }

    /**
     * Editor .txt file manager: multi-baris tanpa saran (tergolong editor mentah), teks sebelum
     * kursor terlihat dan deleteSurroundingText bekerja, tetapi KEYCODE_DEL diproses asinkron
     * lewat antrean tombol sesudah panggilan InputConnection selesai.
     */
    private class AsyncKeyEditorIc(
        view: View,
        initial: String,
    ) : BaseInputConnection(view, false) {
        val buffer = StringBuilder(initial)
        private val asyncKeyOps = mutableListOf<() -> Unit>()
        var keyDownCount = 0
        var surroundingDeleteCalls = 0

        override fun getTextBeforeCursor(n: Int, flags: Int): CharSequence =
            buffer.substring(maxOf(0, buffer.length - n))

        override fun getSelectedText(flags: Int): CharSequence = ""

        override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
            surroundingDeleteCalls++
            buffer.delete(maxOf(0, buffer.length - beforeLength), buffer.length)
            return true
        }

        override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
            buffer.append(text?.toString().orEmpty())
            return true
        }

        override fun sendKeyEvent(event: KeyEvent?): Boolean {
            if (event?.action == KeyEvent.ACTION_DOWN && event.keyCode == KeyEvent.KEYCODE_DEL) {
                keyDownCount++
                asyncKeyOps += {
                    if (buffer.isNotEmpty()) buffer.deleteCharAt(buffer.length - 1)
                    Unit
                }
            }
            return true
        }

        fun flushAsyncKeys() {
            val ops = asyncKeyOps.toList()
            asyncKeyOps.clear()
            ops.forEach { it() }
        }
    }

    private fun targetFor(ic: android.view.inputmethod.InputConnection) =
        KeyboardImeService.InputConnectionImeTarget(icProvider = { ic }, onOpenSettings = {})

    @Test
    fun normalEditor_deleteAndCommitRunInsideOneBatch() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val ic = LoggingEditorIc(View(context), initial = "xx pwd")
        targetFor(ic).replaceWordBeforeCursor(3, "S3cret!")
        assertEquals("xx S3cret!", ic.buffer.toString())
        assertEquals(listOf("begin", "delete", "commit:S3cret!", "end"), ic.log)
    }

    @Test
    fun deleteReportsFailure_hardwareDelFallbackStaysInsideBatch() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val ic = LoggingEditorIc(View(context), initial = "xx pwd", deleteReturns = false)
        targetFor(ic).replaceWordBeforeCursor(3, "S3cret!")
        val begin = ic.log.indexOf("begin")
        val end = ic.log.indexOf("end")
        val commit = ic.log.indexOf("commit:S3cret!")
        assertTrue("batch harus dibuka dulu", begin == 0)
        assertTrue("commit harus di dalam batch", commit in (begin + 1) until end)
        assertEquals("3 DEL (masing-masing DOWN+UP) di dalam batch", 3, ic.log.count { it == "key" })
        assertEquals("batch harus ditutup tepat sekali di akhir", listOf("end"), ic.log.filter { it == "end" })
        assertEquals(end, ic.log.size - 1)
    }

    @Test
    fun deferredBatchEditor_doesNotSendSpuriousDelOrTruncateInsertedSuggestion() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val ic = DeferredBatchEditorIc(View(context), initial = "halo terim")
        targetFor(ic).replaceWordBeforeCursor(5, "terima kasih ")
        assertEquals("teks saran tidak boleh terpotong oleh DEL palsu", "halo terima kasih ", ic.buffer.toString())
        assertEquals("tidak boleh mengirim KEYCODE_DEL saat deleteSurroundingText sukses", 0, ic.keyDownCount)
    }

    @Test
    fun rawMultilineEditorWithVisibleText_replacesPrefixWithoutTruncatingEntry() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        // Editor .txt file manager: prefix "terim" diketik di tengah isi berkas, lalu chip saran
        // entri panjang (~40 karakter, tampil 3 baris) diketuk.
        val ic = AsyncKeyEditorIc(View(context), initial = "catatan: terim")
        val target = targetFor(ic)
        target.onEditorStarted(isRawOrWebCodeEditor = true)

        target.replaceWordBeforeCursor(5, "terima kasih banyak atas bantuannya ya")
        ic.flushAsyncKeys()

        assertEquals(
            "awalan prefix harus terganti dan entri tersisip utuh tanpa terpotong DEL asinkron",
            "catatan: terima kasih banyak atas bantuannya ya",
            ic.buffer.toString()
        )
        assertEquals("teks terlihat: hapus lewat deleteSurroundingText", 1, ic.surroundingDeleteCalls)
        assertEquals("tidak boleh mengirim KEYCODE_DEL di editor mentah berteks terlihat", 0, ic.keyDownCount)
    }

    @Test
    fun typedWordWithoutComposing_replacesInSingleBatchWithoutUnderline() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val ic = LoggingEditorIc(View(context), initial = "halo ")
        val target = targetFor(ic)

        target.commitText("t")
        target.commitText("e")
        target.commitText("r")
        assertTrue("tidak boleh memanggil setComposingText", ic.log.none { it.startsWith("set:") })
        ic.log.clear()

        target.replaceWordBeforeCursor(3, "terima kasih ")
        assertEquals("halo terima kasih ", ic.buffer.toString())
        assertEquals(listOf("begin", "delete", "commit:terima kasih ", "end"), ic.log)
    }
}
