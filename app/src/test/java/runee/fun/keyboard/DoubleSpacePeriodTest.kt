package runee.`fun`.keyboard

import org.junit.Assert.assertEquals
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import runee.`fun`.keyboard.ime.EnterActionType
import runee.`fun`.keyboard.ime.ImeTarget
import runee.`fun`.keyboard.ime.KeyboardController
import runee.`fun`.keyboard.model.KeyboardSettings

/** Editor yang tidak pernah mengembalikan teks sebelum kursor, seperti banyak kolom web/Chrome. */
private class BlindTarget : ImeTarget {
    val text = StringBuilder()
    override fun getTextBeforeCursor(n: Int): String = ""
    override fun getSelectedText(): String = ""
    override fun commitText(text: String) { this.text.append(text) }
    override fun deleteBeforeCursor(count: Int) {
        repeat(count.coerceAtMost(text.length)) { text.deleteCharAt(text.length - 1) }
    }
    override fun replaceWordBeforeCursor(oldWordLength: Int, newText: String) {
        text.setLength((text.length - oldWordLength).coerceAtLeast(0))
        text.append(newText)
    }
    override fun moveCursor(delta: Int, extendSelection: Boolean) {}
    override fun selectAll() {}
    override fun performEnterAction(actionType: EnterActionType) {}
}

/** Editor yang membaca teks sebelum kursor dengan benar. */
private class ReadingTarget : ImeTarget {
    val text = StringBuilder()
    override fun getTextBeforeCursor(n: Int): String = text.takeLast(n).toString()
    override fun getSelectedText(): String = ""
    override fun commitText(text: String) { this.text.append(text) }
    override fun deleteBeforeCursor(count: Int) {
        repeat(count.coerceAtMost(text.length)) { text.deleteCharAt(text.length - 1) }
    }
    override fun replaceWordBeforeCursor(oldWordLength: Int, newText: String) {
        text.setLength((text.length - oldWordLength).coerceAtLeast(0))
        text.append(newText)
    }
    override fun moveCursor(delta: Int, extendSelection: Boolean) {}
    override fun selectAll() {}
    override fun performEnterAction(actionType: EnterActionType) {}
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DoubleSpacePeriodTest {

    @After
    fun drainMainLooper() {
        // Kuras notifikasi GlobalSnapshotManager pada AndroidUiDispatcher.Main sebelum looper direset (robolectric#7055).
        ShadowLooper.idleMainLooper()
    }
    private val settings = KeyboardSettings()

    private fun KeyboardController.type(s: String) {
        for (c in s) {
            if (c == ' ') onSpaceTap(settings, emptyList())
            else onCharacterTap(c.toString(), settings, emptyList())
        }
    }

    @Test
    fun blindField_doubleSpaceAfterWordStaysTwoSpaces() {
        val target = BlindTarget()
        val controller = KeyboardController(target)
        controller.configureForEditor(false, EnterActionType.ENTER, settings, emptyList())
        controller.type("kata  ")
        assertEquals("kata  ", target.text.toString())
    }

    @Test
    fun blindField_repeatedDoubleSpacesNeverInsertPeriod() {
        val target = BlindTarget()
        val controller = KeyboardController(target)
        controller.configureForEditor(false, EnterActionType.ENTER, settings, emptyList())
        controller.type("kata  halo  ")
        assertEquals("kata  halo  ", target.text.toString())
    }

    @Test
    fun readingField_doubleSpaceAfterWordStaysTwoSpaces() {
        val target = ReadingTarget()
        val controller = KeyboardController(target)
        controller.configureForEditor(false, EnterActionType.ENTER, settings, emptyList())
        controller.type("kata  ")
        assertEquals("kata  ", target.text.toString())
    }

    @Test
    fun passwordField_doubleSpaceStaysTwoSpaces() {
        val target = BlindTarget()
        val controller = KeyboardController(target)
        controller.configureForEditor(true, EnterActionType.ENTER, settings, emptyList())
        controller.type("kata  ")
        assertEquals("kata  ", target.text.toString())
    }
}
