package runee.`fun`.keyboard

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import runee.`fun`.keyboard.ime.KeyboardController
import runee.`fun`.keyboard.ime.KeyboardImeService
import runee.`fun`.keyboard.ime.KeyboardPage
import runee.`fun`.keyboard.ime.KeyboardView
import runee.`fun`.keyboard.ime.TextFieldImeTarget
import runee.`fun`.keyboard.model.KeyboardSettings
import runee.`fun`.keyboard.ui.theme.KeyboardTheme

/**
 * Regresi stabilitas kursor saat beralih panel simbol (?123) pada editor web (Chrome / AI Studio):
 * - Tinggi badan keyboard dan posisi baris bawah harus identik 0 px antara QWERTY dan simbol
 *   pada kepadatan pecahan (440 dpi / 2.75x) agar tidak memicu resize visualViewport.
 * - Tombol simbol tidak boleh memiliki node fokus (Modifier.clickable / FocusableNode).
 * - Anak View internal ComposeView (AndroidComposeView) dinonaktifkan fokusnya secara rekursif.
 * - Sentuhan di celah panel simbol tidak boleh bocor ke tombol baris navigasi bawah.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@LooperMode(LooperMode.Mode.LEGACY)
class SymbolPanelCursorStabilityTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(sdk = [36], qualifiers = "w411dp-h891dp-440dpi")
    fun switchingBetweenQwertyAndSymbols_keepsExactBodyHeightAndBottomRowBoundsAt440Dpi() {
        var value = TextFieldValue("halo dunia", selection = TextRange(4))
        val controller = KeyboardController(
            TextFieldImeTarget(
                getValue = { value },
                setValue = { value = it }
            )
        )

        composeRule.setContent {
            KeyboardTheme {
                KeyboardView(
                    controller = controller,
                    settings = KeyboardSettings(),
                    personalEntries = emptyList(),
                    clipboardItems = emptyList(),
                    onPasteClipboard = {},
                    onCopySelectionToClipboard = {}
                )
            }
        }

        composeRule.waitForIdle()
        val qwertyBody = composeRule.onNodeWithTag("keyboard_body_container").fetchSemanticsNode().boundsInRoot
        val qwertySym = composeRule.onNodeWithTag("key_symbols").fetchSemanticsNode().boundsInRoot
        val qwertySpace = composeRule.onNodeWithTag("key_spacebar").fetchSemanticsNode().boundsInRoot

        // Masuk panel simbol lewat tombol ?123
        composeRule.onNodeWithTag("key_symbols").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("symbols_panel").assertIsDisplayed()

        val symbolsBody = composeRule.onNodeWithTag("keyboard_body_container").fetchSemanticsNode().boundsInRoot
        val symbolsSym = composeRule.onNodeWithTag("key_symbols").fetchSemanticsNode().boundsInRoot
        val symbolsSpace = composeRule.onNodeWithTag("key_spacebar").fetchSemanticsNode().boundsInRoot

        assertEquals(qwertyBody.height, symbolsBody.height, 0f)
        assertEquals(qwertySym.top, symbolsSym.top, 0f)
        assertEquals(qwertySym.bottom, symbolsSym.bottom, 0f)
        assertEquals(qwertySpace.top, symbolsSpace.top, 0f)
        assertEquals(qwertySpace.bottom, symbolsSpace.bottom, 0f)
        assertEquals(TextRange(4), value.selection)

        // Ketuk simbol tanda seru di tengah teks -> tersisip di indeks 4, tetap di panel simbol, tinggi tetap identik
        composeRule.onNodeWithTag("key_!").performClick()
        composeRule.waitForIdle()
        assertEquals("halo! dunia", value.text)
        assertEquals(TextRange(5), value.selection)
        assertEquals(KeyboardPage.SYMBOLS_1, controller.currentPage)

        // Ketuk ABC kembali ke QWERTY dengan tinggi wadah dan kursor tetap identik
        composeRule.onNodeWithTag("key_symbols").performClick()
        composeRule.waitForIdle()
        assertEquals(KeyboardPage.QWERTY, controller.currentPage)
        assertEquals(TextRange(5), value.selection)
        val afterBody = composeRule.onNodeWithTag("keyboard_body_container").fetchSemanticsNode().boundsInRoot
        assertEquals(qwertyBody.height, afterBody.height, 0f)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w411dp-h891dp")
    fun symbolKeys_areNotFocusableInSemanticsAndPreserveMiddleCursor() {
        var value = TextFieldValue("kirim pesan", selection = TextRange(5))
        val controller = KeyboardController(
            TextFieldImeTarget(
                getValue = { value },
                setValue = { value = it }
            )
        )

        composeRule.setContent {
            KeyboardTheme {
                KeyboardView(
                    controller = controller,
                    settings = KeyboardSettings(),
                    personalEntries = emptyList(),
                    clipboardItems = emptyList(),
                    onPasteClipboard = {},
                    onCopySelectionToClipboard = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("key_symbols").performClick()
        composeRule.waitForIdle()

        listOf("key_1", "key_!", "key_?").forEach { tag ->
            val node = composeRule.onNodeWithTag(tag).fetchSemanticsNode()
            assertFalse(
                "Tombol simbol $tag tidak boleh menyisipkan FocusableNode",
                SemanticsProperties.Focused in node.config
            )
        }

        composeRule.onNodeWithTag("key_?").performClick()
        composeRule.waitForIdle()
        assertEquals("kirim? pesan", value.text)
        assertEquals(TextRange(6), value.selection)
    }

    @Test
    fun disableFocusRecursively_clearsFocusOnNestedChildViews() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val root = FrameLayout(context).apply {
            isFocusable = true
            isFocusableInTouchMode = true
        }
        val innerHost = FrameLayout(context).apply {
            isFocusable = true
            isFocusableInTouchMode = true
        }
        val leaf = View(context).apply {
            isFocusable = true
            isFocusableInTouchMode = true
        }
        innerHost.addView(leaf)
        root.addView(innerHost)

        KeyboardImeService.disableFocusRecursively(root)

        assertFalse(root.isFocusable)
        assertFalse(root.isFocusableInTouchMode)
        assertEquals(ViewGroup.FOCUS_BLOCK_DESCENDANTS, root.descendantFocusability)
        assertFalse(innerHost.isFocusable)
        assertFalse(innerHost.isFocusableInTouchMode)
        assertEquals(ViewGroup.FOCUS_BLOCK_DESCENDANTS, innerHost.descendantFocusability)
        assertFalse(leaf.isFocusable)
        assertFalse(leaf.isFocusableInTouchMode)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w411dp-h891dp")
    fun symbolsPanelGapTouch_doesNotLeakToBottomNavigationRow() {
        var value = TextFieldValue("abc", selection = TextRange(1))
        val controller = KeyboardController(
            TextFieldImeTarget(
                getValue = { value },
                setValue = { value = it }
            )
        )

        composeRule.setContent {
            KeyboardTheme {
                KeyboardView(
                    controller = controller,
                    settings = KeyboardSettings(),
                    personalEntries = emptyList(),
                    clipboardItems = emptyList(),
                    onPasteClipboard = {},
                    onCopySelectionToClipboard = {}
                )
            }
        }

        composeRule.waitForIdle()
        // Masuk panel simbol
        composeRule.onNodeWithTag("key_symbols").performClick()
        composeRule.waitForIdle()
        assertEquals(KeyboardPage.SYMBOLS_1, controller.currentPage)

        val panelBounds = composeRule.onNodeWithTag("symbols_panel").fetchSemanticsNode().boundsInRoot
        val key1Bounds = composeRule.onNodeWithTag("key_1").fetchSemanticsNode().boundsInRoot
        val keyAtBounds = composeRule.onNodeWithTag("key_@").fetchSemanticsNode().boundsInRoot
        val gapY = ((key1Bounds.bottom + keyAtBounds.top) / 2f) - panelBounds.top

        composeRule.onNodeWithTag("symbols_panel").performTouchInput {
            down(pointerId = 0, position = Offset(x = 4f, y = gapY))
            up(pointerId = 0)
        }
        composeRule.waitForIdle()

        // Sentuhan di celah panel simbol tidak memicu baris bawah (?123/spasi/titik)
        assertEquals("abc", value.text)
        assertEquals(TextRange(1), value.selection)
        assertEquals(KeyboardPage.SYMBOLS_1, controller.currentPage)
    }
}
