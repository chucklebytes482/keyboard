package runee.`fun`.keyboard

import android.content.Context
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.ExtractedText
import android.view.inputmethod.ExtractedTextRequest
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import runee.`fun`.keyboard.ime.KeyboardController
import runee.`fun`.keyboard.ime.KeyboardImeService
import runee.`fun`.keyboard.ime.KeyboardPage
import runee.`fun`.keyboard.ime.TextFieldImeTarget
import runee.`fun`.keyboard.model.KeyboardSettings

/**
 * Regresi logika kursor standar HeliBoard:
 * - Menekan tombol simbol (?123) tidak boleh menggeser kursor ke ujung teks.
 * - Perpindahan kursor eksternal di kolom teks panjang langsung terdeteksi tanpa jendela buta 300ms.
 * - moveCursor memakai teks sekitar (getTextBeforeCursor/getTextAfterCursor) dan menolak ExtractedText rusak.
 * - Pengetikan di tengah kata pada editor asinkron melakukan seed sebelum commitText.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CursorHeliBoardTest {

    @After
    fun drainMainLooper() {
        // Kuras notifikasi GlobalSnapshotManager pada AndroidUiDispatcher.Main sebelum looper direset (robolectric#7055).
        ShadowLooper.idleMainLooper()
    }

    private fun view(): View = View(ApplicationProvider.getApplicationContext<Context>())

    @Test
    fun symbolsButtonTap_keepsCursorInMiddleOfText() {
        var tf = TextFieldValue("hello world", selection = TextRange(5))
        val settings = KeyboardSettings()
        val controller = KeyboardController(
            TextFieldImeTarget(
                getValue = { tf },
                setValue = { tf = it }
            )
        )

        controller.onSymbolsButtonTap()
        assertEquals(KeyboardPage.SYMBOLS_1, controller.currentPage)
        assertEquals(TextRange(5), tf.selection)

        controller.onCharacterTap(".", settings, emptyList())
        assertEquals("hello. world", tf.text)
        assertEquals(TextRange(6), tf.selection)
        assertEquals(KeyboardPage.SYMBOLS_1, controller.currentPage)

        controller.onSymbolsButtonTap()
        assertEquals(KeyboardPage.QWERTY, controller.currentPage)
        assertEquals(TextRange(6), tf.selection)
    }

    @Test
    fun externalCursorTapImmediatelyAfterTyping_isDetectedWithout300msDelay() {
        val ic = object : BaseInputConnection(view(), false) {
            override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean = true
        }
        val target = KeyboardImeService.InputConnectionImeTarget(icProvider = { ic }, onOpenSettings = {})
        target.onEditorStarted(isRawOrWebCodeEditor = false)
        target.onSelectionUpdated(500, 500)

        target.commitText("a")
        // Callback konfirmasi untuk edit sendiri -> bukan lompatan eksternal
        assertFalse(target.onSelectionUpdated(501, 501))

        // Pengguna langsung mengetuk posisi 120 di kolom teks panjang (0ms setelah mengetik)
        assertTrue(target.onSelectionUpdated(120, 120))

        // Ketikan berikutnya di posisi 120 melacak 121, bukan 502
        target.commitText("x")
        assertFalse(target.onSelectionUpdated(121, 121))
    }

    @Test
    fun moveCursor_withTrackedSelection_usesSurroundingTextNotExtractedText() {
        var extractedCalls = 0
        val longText = "a".repeat(250) + "halo" + "b".repeat(250)
        var cursor = 254 // tepat sesudah "halo"
        val ic = object : BaseInputConnection(view(), false) {
            val selections = mutableListOf<Pair<Int, Int>>()

            override fun getTextBeforeCursor(n: Int, flags: Int): CharSequence =
                longText.substring((cursor - n).coerceAtLeast(0), cursor)

            override fun getTextAfterCursor(n: Int, flags: Int): CharSequence =
                longText.substring(cursor, (cursor + n).coerceAtMost(longText.length))

            override fun getExtractedText(request: ExtractedTextRequest?, flags: Int): ExtractedText {
                extractedCalls++
                // Simulasi kolom kecil yang mengembalikan ExtractedText rusak
                return ExtractedText().apply {
                    text = "broken"
                    startOffset = 0
                    selectionStart = 6
                    selectionEnd = 6
                }
            }

            override fun setSelection(start: Int, end: Int): Boolean {
                selections += start to end
                cursor = end
                return true
            }
        }

        val target = KeyboardImeService.InputConnectionImeTarget(icProvider = { ic }, onOpenSettings = {})
        target.onEditorStarted(isRawOrWebCodeEditor = false)
        target.onSelectionUpdated(cursor, cursor)

        target.moveCursor(-2, extendSelection = false)
        assertEquals(0, extractedCalls)
        assertEquals(252, cursor)

        target.moveCursor(1, extendSelection = false)
        assertEquals(0, extractedCalls)
        assertEquals(253, cursor)
    }

    @Test
    fun moveCursor_invalidExtractedText_fallsBackToArrowKeysNeverJumpsToZero() {
        val selections = mutableListOf<Pair<Int, Int>>()
        val keyCodes = mutableListOf<Int>()
        val ic = object : BaseInputConnection(view(), false) {
            override fun getExtractedText(request: ExtractedTextRequest?, flags: Int): ExtractedText =
                ExtractedText().apply {
                    text = "contoh teks"
                    startOffset = 0
                    selectionStart = -1
                    selectionEnd = -1
                }

            override fun setSelection(start: Int, end: Int): Boolean {
                selections += start to end
                return true
            }

            override fun sendKeyEvent(event: KeyEvent?): Boolean {
                if (event?.action == KeyEvent.ACTION_DOWN) keyCodes += event.keyCode
                return true
            }
        }

        val target = KeyboardImeService.InputConnectionImeTarget(icProvider = { ic }, onOpenSettings = {})
        target.moveCursor(-1, extendSelection = false)

        assertTrue("ExtractedText negatif tidak boleh memanggil setSelection(0, 0)", selections.isEmpty())
        assertEquals(listOf(KeyEvent.KEYCODE_DPAD_LEFT), keyCodes)
    }

    @Test
    fun typingInMiddleOfWord_onAsyncEditor_seedsBeforeCommitWithoutOffByOne() {
        // Editor asinkron: getTextBeforeCursor masih mengembalikan teks sebelum commit selesai
        var committed = ""
        val asyncTarget = object : runee.`fun`.keyboard.ime.ImeTarget {
            override fun getTextBeforeCursor(n: Int): String = "belajar"
            override fun getSelectedText(): String = ""
            override fun commitText(text: String) { committed += text }
            override fun deleteBeforeCursor(count: Int) {}
            override fun deleteSingleCodePointBeforeCursor() {}
            override fun replaceWordBeforeCursor(oldWordLength: Int, newText: String) {
                committed = "REPLACED($oldWordLength->$newText)"
            }
            override fun moveCursor(delta: Int, extendSelection: Boolean) {}
            override fun selectAll() {}
            override fun copy(): String = ""
            override fun cut(): String = ""
            override fun paste(fallbackText: String): Boolean = false
            override fun performEnterAction(actionType: runee.`fun`.keyboard.ime.EnterActionType) {}
        }

        val entry = runee.`fun`.keyboard.model.PersonalDictionaryEntry(
            id = "e1",
            word = "belajarrku",
            shortcut = "",
            updatedAtMillis = 10L
        )
        val controller = KeyboardController(asyncTarget)
        controller.onSelectionUpdatedFromIme(hasSelection = false, externalJump = true)
        controller.onCharacterTap("r", KeyboardSettings(), listOf(entry))

        assertTrue(controller.suggestions.contains("belajarrku"))
        controller.onSuggestionTap("belajarrku", KeyboardSettings(), listOf(entry))
        // Panjang kata yang diganti harus 8 ("belajar" + "r"), bukan 7
        assertEquals("REPLACED(8->belajarrku)", committed)
    }
}
