package runee.`fun`.keyboard

import android.content.Context
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.ExtractedText
import android.view.inputmethod.ExtractedTextRequest
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import runee.`fun`.keyboard.ime.KeyboardImeService

/**
 * Regresi: moveCursor harus memakai startOffset dari ExtractedText. Editor yang mengembalikan potongan
 * teks (partial) memberi selectionStart/End relatif terhadap potongan itu. Tanpa startOffset kursor melompat.
 */
@RunWith(RobolectricTestRunner::class)
class MoveCursorPartialTextTest {

    /** Editor tiruan: mengembalikan ExtractedText yang ditentukan, mencatat setSelection dan tombol DPAD. */
    private class CursorIc(
        view: View,
        private val extracted: ExtractedText?,
    ) : BaseInputConnection(view, false) {
        val selections = mutableListOf<Pair<Int, Int>>()
        val keyCodes = mutableListOf<Int>()

        override fun getExtractedText(request: ExtractedTextRequest?, flags: Int): ExtractedText? = extracted

        override fun setSelection(start: Int, end: Int): Boolean {
            selections += start to end
            return true
        }

        override fun sendKeyEvent(event: KeyEvent?): Boolean {
            if (event?.action == KeyEvent.ACTION_DOWN) keyCodes += event.keyCode
            return true
        }
    }

    private fun extracted(text: String, startOffset: Int, selStart: Int, selEnd: Int) =
        ExtractedText().apply {
            this.text = text
            this.startOffset = startOffset
            this.selectionStart = selStart
            this.selectionEnd = selEnd
        }

    private fun targetFor(ic: android.view.inputmethod.InputConnection) =
        KeyboardImeService.InputConnectionImeTarget(icProvider = { ic }, onOpenSettings = {})

    private fun view(): View = View(ApplicationProvider.getApplicationContext<Context>())

    @Test
    fun partialWindow_collapsedCursorUsesAbsoluteOffset() {
        // Dokumen: 100 karakter, window mulai di 100. Kursor di window index 5 = absolut 105.
        val ic = CursorIc(view(), extracted("hello world", startOffset = 100, selStart = 5, selEnd = 5))

        targetFor(ic).moveCursor(-1, extendSelection = false)

        assertEquals(listOf(104 to 104), ic.selections)
        assertEquals(emptyList<Int>(), ic.keyCodes)
    }

    @Test
    fun partialWindow_extendSelectionKeepsAbsoluteAnchor() {
        // Anchor window index 2 = absolut 102, caret window index 5 = absolut 105. Geser +2 -> caret 107.
        val ic = CursorIc(view(), extracted("hello world", startOffset = 100, selStart = 2, selEnd = 5))

        targetFor(ic).moveCursor(2, extendSelection = true)

        assertEquals(listOf(102 to 107), ic.selections)
        assertEquals(emptyList<Int>(), ic.keyCodes)
    }

    @Test
    fun partialWindow_moveBeyondWindowStopsAtEdgeThenUsesArrowKeys() {
        // Window "abc" mulai di 50, kursor di awal window (absolut 50). Geser kiri 2 keluar window.
        val ic = CursorIc(view(), extracted("abc", startOffset = 50, selStart = 0, selEnd = 0))

        targetFor(ic).moveCursor(-2, extendSelection = false)

        assertEquals(listOf(50 to 50), ic.selections)
        assertEquals(listOf(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_LEFT), ic.keyCodes)
    }

    @Test
    fun fullText_surrogatePairCountsAsOneStep() {
        // "a😀b": 😀 memakan dua char UTF-16. Dari index 0, dua langkah kanan = index 3 (setelah 😀).
        val ic = CursorIc(view(), extracted("a\uD83D\uDE00b", startOffset = 0, selStart = 0, selEnd = 0))

        targetFor(ic).moveCursor(2, extendSelection = false)

        assertEquals(listOf(3 to 3), ic.selections)
        assertEquals(emptyList<Int>(), ic.keyCodes)
    }

    @Test
    fun noExtractedText_fallsBackToArrowKeys() {
        val ic = CursorIc(view(), extracted = null)

        targetFor(ic).moveCursor(-3, extendSelection = false)

        assertEquals(emptyList<Pair<Int, Int>>(), ic.selections)
        assertEquals(List(3) { KeyEvent.KEYCODE_DPAD_LEFT }, ic.keyCodes)
    }
}
