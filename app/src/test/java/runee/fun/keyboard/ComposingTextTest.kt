package runee.`fun`.keyboard

import android.content.Context
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.InputConnection
import androidx.compose.ui.text.input.TextFieldValue
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import runee.`fun`.keyboard.ime.EnterActionType
import runee.`fun`.keyboard.ime.KeyboardController
import runee.`fun`.keyboard.ime.KeyboardImeService
import runee.`fun`.keyboard.ime.TextFieldImeTarget
import runee.`fun`.keyboard.model.KeyboardSettings

/**
 * Pengetikan langsung tanpa composing text (tanpa garis bawah pada kata yang sedang diketik).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ComposingTextTest {

    @After
    fun drainMainLooper() {
        // Kuras notifikasi GlobalSnapshotManager pada AndroidUiDispatcher.Main sebelum looper direset (robolectric#7055).
        ShadowLooper.idleMainLooper()
    }

    /** Editor tiruan. Mencatat panggilan composing, commit, hapus, dan tombol. */
    private class ComposingEditorIc(view: View, initial: String = "") : BaseInputConnection(view, false) {
        val buffer = StringBuilder(initial)
        val log = mutableListOf<String>()

        override fun getTextBeforeCursor(n: Int, flags: Int): CharSequence =
            buffer.substring(maxOf(0, buffer.length - n))

        override fun getSelectedText(flags: Int): CharSequence = ""

        override fun setComposingText(text: CharSequence?, newCursorPosition: Int): Boolean {
            log += "set:${text ?: ""}"
            buffer.append(text?.toString().orEmpty())
            return true
        }

        override fun finishComposingText(): Boolean {
            log += "finish"
            return true
        }

        override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
            val t = text?.toString().orEmpty()
            log += "commit:$t"
            buffer.append(t)
            return true
        }

        override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
            log += "delete:$beforeLength"
            buffer.delete(maxOf(0, buffer.length - beforeLength), buffer.length)
            return true
        }

        override fun deleteSurroundingTextInCodePoints(beforeLength: Int, afterLength: Int): Boolean =
            deleteSurroundingText(beforeLength, afterLength)

        override fun sendKeyEvent(event: KeyEvent?): Boolean {
            if (event?.action == KeyEvent.ACTION_DOWN) {
                log += "key"
                if (event.keyCode == KeyEvent.KEYCODE_DEL && buffer.isNotEmpty()) {
                    buffer.deleteCharAt(buffer.length - 1)
                }
            }
            return true
        }
    }

    private fun view(): View = View(ApplicationProvider.getApplicationContext<Context>())

    private fun targetFor(icProvider: () -> InputConnection?) =
        KeyboardImeService.InputConnectionImeTarget(icProvider = icProvider, onOpenSettings = {})

    @Test
    fun typedWordThenSpace_commitsDirectlyWithoutComposingUnderline() {
        val ic = ComposingEditorIc(view(), initial = "ab ")
        val target = targetFor { ic }
        val settings = KeyboardSettings()
        val controller = KeyboardController(target)
        controller.configureForEditor(
            isPassword = false,
            actionType = EnterActionType.ENTER,
            settings = settings,
            personalEntries = emptyList()
        )

        controller.onCharacterTap("h", settings, emptyList())
        controller.onCharacterTap("i", settings, emptyList())
        controller.onSpaceTap(settings, emptyList())

        assertEquals("ab hi ", ic.buffer.toString())
        assertEquals(listOf("commit:h", "commit:i", "commit: "), ic.log)
    }

    @Test
    fun backspaceAfterTyping_deletesOneCodePointWithoutComposingCalls() {
        val ic = ComposingEditorIc(view())
        val target = targetFor { ic }
        val settings = KeyboardSettings()
        val controller = KeyboardController(target)
        controller.configureForEditor(
            isPassword = false,
            actionType = EnterActionType.ENTER,
            settings = settings,
            personalEntries = emptyList()
        )

        controller.onCharacterTap("h", settings, emptyList())
        controller.onCharacterTap("i", settings, emptyList())
        controller.onBackspaceTap(settings, emptyList())

        assertEquals("h", ic.buffer.toString())
        assertEquals(listOf("commit:h", "commit:i", "delete:1"), ic.log)
    }

    @Test
    fun editorStarted_resetsSelfEditTrackingFromPreviousEditor() {
        val ic = ComposingEditorIc(view())
        val target = targetFor { ic }

        target.onEditorStarted(isRawOrWebCodeEditor = false)
        target.onSelectionUpdated(5, 5)
        target.commitText("ab")
        target.onEditorStarted(isRawOrWebCodeEditor = false)

        assertTrue(
            "selection awal editor baru bukan efek edit dari editor sebelumnya",
            target.onSelectionUpdated(0, 0)
        )
    }

    @Test
    fun keyboardController_passwordAndNormalFieldsNeverCompose() {
        val tf = object {
            var value = TextFieldValue("")
        }
        val target = TextFieldImeTarget(
            getValue = { tf.value },
            setValue = { tf.value = it }
        )
        val settings = KeyboardSettings()
        val controller = KeyboardController(target)

        controller.configureForEditor(
            isPassword = false,
            actionType = EnterActionType.ENTER,
            settings = settings,
            personalEntries = emptyList()
        )
        controller.onCharacterTap("h", settings, emptyList())
        controller.onCharacterTap("i", settings, emptyList())
        assertEquals("hi", tf.value.text)

        controller.configureForEditor(
            isPassword = true,
            actionType = EnterActionType.ENTER,
            settings = settings,
            personalEntries = emptyList()
        )
        controller.onCharacterTap("x", settings, emptyList())
        assertEquals("hix", tf.value.text)
    }
}
