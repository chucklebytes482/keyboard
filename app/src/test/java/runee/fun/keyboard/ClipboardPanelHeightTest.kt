package runee.`fun`.keyboard

import org.junit.Assert.assertEquals
import org.junit.Test
import runee.`fun`.keyboard.ime.KeyboardLayoutMetrics

/**
 * Regresi: membuka panel clipboard mengubah tinggi keyboard sekitar 2dp.
 * Panel memakai total - 46dp, padahal bar atas 44dp, sehingga panel 2dp lebih pendek dari grid.
 * Tinggi panel harus sama dengan badan grid, dan total harus sama dengan bar + badan grid.
 */
class ClipboardPanelHeightTest {

    private val keyHeight = 48f

    @Test
    fun gridBodyHeightMatchesThreeLetterRowsPlusCompactBottomRowWithGapsAndPadding() {
        // 3 x 48 + 44 (baris spasi ringkas ala Gboard/HeliBoard) + 3 x 6 + 8 = 214
        assertEquals(44.0, KeyboardLayoutMetrics.bottomRowHeightDp(keyHeight).toDouble(), 0.0)
        assertEquals(214.0, KeyboardLayoutMetrics.gridBodyHeightDp(keyHeight).toDouble(), 0.0)
    }

    @Test
    fun totalHeightIsTopBarPlusGridBody() {
        // 44 + 214 = 258
        assertEquals(258.0, KeyboardLayoutMetrics.totalHeightDp(keyHeight).toDouble(), 0.0)
    }

    @Test
    fun clipboardPanelHeightEqualsGridBodyHeight() {
        val total = KeyboardLayoutMetrics.totalHeightDp(keyHeight)
        val panelHeight = total - KeyboardLayoutMetrics.TOP_BAR_HEIGHT_DP
        assertEquals(
            KeyboardLayoutMetrics.gridBodyHeightDp(keyHeight).toDouble(),
            panelHeight.toDouble(),
            0.0
        )
    }
}
