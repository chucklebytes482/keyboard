package runee.`fun`.keyboard

import android.content.Context
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.BaseInputConnection
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import runee.`fun`.keyboard.ime.KeyboardImeService

/**
 * Regresi: pintasan pwd di kolom password Google tidak tersisip. Editor itu menyembunyikan teks,
 * jadi getTextBeforeCursor kosong, dan deleteSurroundingText bisa "berhasil" tanpa menghapus apa pun.
 * replaceWordBeforeCursor harus menghapus pakai DEL keras, lalu baru commit sandi.
 */
@RunWith(RobolectricTestRunner::class)
class PasswordShortcutReplaceTest {

    /** Editor tiruan: teks sebelum kursor = [visibleText], deleteSurroundingText hanya mengembalikan [deleteReturns]. */
    private class FakeEditorIc(
        view: View,
        private val visibleText: String,
        private val deleteReturns: Boolean,
    ) : BaseInputConnection(view, false) {
        val committed = mutableListOf<String>()
        val keyEvents = mutableListOf<KeyEvent>()
        var surroundingDeleteCalls = 0

        override fun getTextBeforeCursor(n: Int, flags: Int): CharSequence = visibleText
        override fun getSelectedText(flags: Int): CharSequence = ""
        override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
            surroundingDeleteCalls++
            return deleteReturns
        }
        override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
            committed += text?.toString().orEmpty()
            return true
        }
        override fun sendKeyEvent(event: KeyEvent?): Boolean {
            if (event != null) keyEvents += event
            return true
        }
    }

    private fun targetFor(ic: android.view.inputmethod.InputConnection) =
        KeyboardImeService.InputConnectionImeTarget(icProvider = { ic }, onOpenSettings = {})

    @Test
    fun hiddenPasswordEditor_replacesWithHardwareDelThenCommitsFullPassword() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        // Editor sandi: teks tidak terlihat, deleteSurroundingText pura-pura berhasil.
        val ic = FakeEditorIc(View(context), visibleText = "", deleteReturns = true)

        targetFor(ic).replaceWordBeforeCursor(3, "S3cret!")

        assertEquals("deleteSurroundingText tidak boleh dipakai saat teks tersembunyi", 0, ic.surroundingDeleteCalls)
        assertEquals(listOf("S3cret!"), ic.committed)
        assertEquals("3 DEL (masing-masing DOWN+UP)", 6, ic.keyEvents.size)
        assertEquals(List(6) { KeyEvent.KEYCODE_DEL }, ic.keyEvents.map { it.keyCode })
    }

    @Test
    fun editorWhereDeleteReturnsFalse_fallsBackToHardwareDel() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        // Teks terlihat, tapi deleteSurroundingText gagal (false): jatuh ke DEL keras.
        val ic = FakeEditorIc(View(context), visibleText = "xx pwd", deleteReturns = false)

        targetFor(ic).replaceWordBeforeCursor(3, "S3cret!")

        assertEquals(1, ic.surroundingDeleteCalls)
        assertEquals(listOf("S3cret!"), ic.committed)
        assertEquals(6, ic.keyEvents.size)
        assertEquals(List(6) { KeyEvent.KEYCODE_DEL }, ic.keyEvents.map { it.keyCode })
    }

    /**
     * Editor normal dengan buffer sungguhan: deleteSurroundingText benar-benar menghapus, commitText menambah.
     * Dipakai alih-alih EditText Robolectric, yang di CI tidak menerima commit (hasil "xx pwd").
     */
    private class BufferEditorIc(view: View, initial: String) : BaseInputConnection(view, false) {
        val buffer = StringBuilder(initial)
        var surroundingDeleteCalls = 0
        var keyDownCount = 0

        override fun getTextBeforeCursor(n: Int, flags: Int): CharSequence =
            buffer.substring(maxOf(0, buffer.length - n))
        override fun getSelectedText(flags: Int): CharSequence = ""
        override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
            surroundingDeleteCalls++
            buffer.delete(maxOf(0, buffer.length - beforeLength), buffer.length)
            return true
        }
        override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
            buffer.append(text ?: "")
            return true
        }
        override fun sendKeyEvent(event: KeyEvent?): Boolean {
            if (event?.action == KeyEvent.ACTION_DOWN) keyDownCount++
            return true
        }
    }

    @Test
    fun normalEditor_deletesWordAndCommitsWithoutHardwareDel() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val ic = BufferEditorIc(View(context), initial = "xx pwd")

        targetFor(ic).replaceWordBeforeCursor(3, "S3cret!")

        assertEquals("xx S3cret!", ic.buffer.toString())
        assertEquals(1, ic.surroundingDeleteCalls)
        assertEquals("tidak perlu DEL keras di editor normal", 0, ic.keyDownCount)
    }
}
