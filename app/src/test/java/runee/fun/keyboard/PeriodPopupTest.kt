package runee.`fun`.keyboard

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import runee.`fun`.keyboard.ime.DEFAULT_PERIOD_POPUP_GRID
import runee.`fun`.keyboard.ime.KeyboardController
import runee.`fun`.keyboard.ime.KeyboardView
import runee.`fun`.keyboard.ime.PERIOD_POPUP_COLS
import runee.`fun`.keyboard.ime.PERIOD_POPUP_COMMA_COL
import runee.`fun`.keyboard.ime.PERIOD_POPUP_COMMA_ROW
import runee.`fun`.keyboard.ime.PERIOD_POPUP_ROWS
import runee.`fun`.keyboard.ime.TextFieldImeTarget
import runee.`fun`.keyboard.ime.resolvePeriodPopupCell
import runee.`fun`.keyboard.model.KeyboardSettings
import runee.`fun`.keyboard.ui.theme.KeyboardTheme

/**
 * Uji popup tekan lama tombol titik ringkas (grid statis 2x6):
 * - Baris 0: 6 emoji wajah & tangan (😀 😂 😊 😭 👍 👎).
 * - Baris 1: 3 pasangan kursor-tengah + 3 tanda baca inti (() "" <> ! , ?).
 * - Koma (`,`) tetap berada di baris 1 kolom 4.
 * - Overlay popup tidak mengubah tinggi badan keyboard (0 px) dan tidak menyisipkan FocusableNode.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@LooperMode(LooperMode.Mode.LEGACY)
class PeriodPopupTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun defaultGrid_isCompactTwoBySixWithEmojisPairsAndPinnedComma() {
        val grid = DEFAULT_PERIOD_POPUP_GRID
        assertEquals(PERIOD_POPUP_ROWS, grid.size)
        assertEquals(PERIOD_POPUP_COLS, grid[0].size)
        assertEquals(PERIOD_POPUP_COLS, grid[1].size)
        assertEquals(listOf("😀", "😂", "😊", "😭", "👍", "👎"), grid[0])
        assertEquals(listOf("()", "\"\"", "<>", "!", ",", "?"), grid[1])
        assertEquals(",", grid[PERIOD_POPUP_COMMA_ROW][PERIOD_POPUP_COMMA_COL])
    }

    @Test
    fun resolvePeriodPopupCell_mapsCompactTwoBySixAndCancelsFarOutside() {
        val bounds = Rect(left = 200f, top = 100f, right = 800f, bottom = 300f)
        assertEquals(0 to 0, resolvePeriodPopupCell(Offset(230f, 120f), bounds, slideAllowancePx = 120f))
        assertEquals(1 to 5, resolvePeriodPopupCell(Offset(780f, 280f), bounds, slideAllowancePx = 120f))
        assertEquals(1 to 4, resolvePeriodPopupCell(Offset(650f, 360f), bounds, slideAllowancePx = 120f))
        assertNull(resolvePeriodPopupCell(Offset(500f, 500f), bounds, slideAllowancePx = 120f))
        assertNull(resolvePeriodPopupCell(Offset(500f, -50f), bounds, slideAllowancePx = 120f))
        assertEquals(1 to 4, resolvePeriodPopupCell(Offset(0f, 0f), null, slideAllowancePx = 120f))
    }

    @Test
    @Config(sdk = [36], qualifiers = "w411dp-h891dp-440dpi")
    fun periodLongPress_showsCompactPopup_insertsPairCentered_keepsExactHeight_andCancels() {
        var value = TextFieldValue("halo dunia", selection = TextRange(4))
        val controller = KeyboardController(
            TextFieldImeTarget(getValue = { value }, setValue = { value = it })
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
        val beforeBody = composeRule.onNodeWithTag("keyboard_body_container").fetchSemanticsNode().boundsInRoot

        composeRule.onNodeWithTag("key_.").performTouchInput { down(center) }
        composeRule.mainClock.advanceTimeBy(600L)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("period_longpress_popup").assertIsDisplayed()
        composeRule.onNodeWithTag("period_popup_cell_1_4").assertContentDescriptionEquals(",")
        composeRule.onNodeWithTag("period_popup_cell_1_5").assertContentDescriptionEquals("?")
        composeRule.onNodeWithTag("period_popup_cell_1_0").assertContentDescriptionEquals("()")
        composeRule.onNodeWithTag("period_popup_cell_0_0").assertContentDescriptionEquals("😀")

        val duringBody = composeRule.onNodeWithTag("keyboard_body_container").fetchSemanticsNode().boundsInRoot
        assertEquals(beforeBody.height, duringBody.height, 0f)
        val popupBounds = composeRule.onNodeWithTag("period_longpress_popup").fetchSemanticsNode().boundsInRoot
        val spaceBounds = composeRule.onNodeWithTag("key_spacebar").fetchSemanticsNode().boundsInRoot
        val periodBoundsBefore = composeRule.onNodeWithTag("key_.").fetchSemanticsNode().boundsInRoot
        val qBounds = composeRule.onNodeWithTag("key_q").fetchSemanticsNode().boundsInRoot
        assertTrue(spaceBounds.height < qBounds.height)
        assertTrue(popupBounds.top >= qBounds.bottom - 1f)
        assertTrue(popupBounds.bottom < periodBoundsBefore.top)
        assertTrue(popupBounds.width < duringBody.width * 0.68f)
        val commaNode = composeRule.onNodeWithTag("period_popup_cell_1_4").fetchSemanticsNode()
        assertFalse(SemanticsProperties.Focused in commaNode.config)

        // Geser ke pasangan "()" -> menyisipkan "()" dengan kursor otomatis di tengah.
        val periodBounds = composeRule.onNodeWithTag("key_.").fetchSemanticsNode().boundsInRoot
        val pairBounds = composeRule.onNodeWithTag("period_popup_cell_1_0").fetchSemanticsNode().boundsInRoot
        composeRule.onNodeWithTag("key_.").performTouchInput {
            moveTo(Offset(pairBounds.center.x - periodBounds.left, pairBounds.center.y - periodBounds.top))
            up()
        }
        composeRule.waitForIdle()

        assertTrue(composeRule.onAllNodesWithTag("period_longpress_popup").fetchSemanticsNodes().isEmpty())
        assertEquals("halo() dunia", value.text)
        assertEquals(TextRange(5), value.selection)

        // Batalkan popup dengan menggeser jauh ke luar.
        composeRule.onNodeWithTag("key_.").performTouchInput { down(center) }
        composeRule.mainClock.advanceTimeBy(600L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("period_longpress_popup").assertIsDisplayed()

        composeRule.onNodeWithTag("key_.").performTouchInput {
            moveTo(Offset(0f, -1500f))
            up()
        }
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithTag("period_longpress_popup").fetchSemanticsNodes().isEmpty())
        assertEquals("halo() dunia", value.text)
    }
}
