package runee.`fun`.keyboard

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Test
import runee.`fun`.keyboard.ui.theme.DarkBackground
import runee.`fun`.keyboard.ui.theme.DarkError
import runee.`fun`.keyboard.ui.theme.DarkKeyboardKey
import runee.`fun`.keyboard.ui.theme.DarkPrimary
import runee.`fun`.keyboard.ui.theme.GeistFamily
import runee.`fun`.keyboard.ui.theme.GeistMonoFamily
import runee.`fun`.keyboard.ui.theme.KeyboardShapes
import runee.`fun`.keyboard.ui.theme.KeyboardTypography
import runee.`fun`.keyboard.ui.theme.LightBackground
import runee.`fun`.keyboard.ui.theme.LightKeyboardBoard
import runee.`fun`.keyboard.ui.theme.LightKeyboardChip
import runee.`fun`.keyboard.ui.theme.LightKeyboardKeyPressed
import runee.`fun`.keyboard.ui.theme.LightKeyboardOutline
import runee.`fun`.keyboard.ui.theme.LightPrimary
import runee.`fun`.keyboard.ui.theme.LightSuccess
import runee.`fun`.keyboard.ui.theme.LightWarning

/**
 * Pagar regresi token UI netral monokrom (plan/stddev/06-ui.md §2-4):
 * warna dari brand/tokens.json, tipografi Geist, bentuk tombol 10dp/dialog 24dp.
 */
class ThemeTokenTest {

    @Test
    fun lightTokensMatchBrand() {
        assertEquals(Color(0xFF111827), LightPrimary)
        assertEquals(Color(0xFFFFFFFF), LightBackground)
        assertEquals(Color(0xFF15803D), LightSuccess)
        assertEquals(Color(0xFFB45309), LightWarning)
        assertEquals(Color(0xFFF2F2F7), LightKeyboardBoard)
        assertEquals(Color(0xFFE4E4E9), LightKeyboardChip)
        assertEquals(Color(0xFFD1D1D6), LightKeyboardKeyPressed)
        assertEquals(Color(0xFFE5E5EA), LightKeyboardOutline)
    }

    @Test
    fun darkTokensMatchBrand() {
        assertEquals(Color(0xFFF3F4F6), DarkPrimary)
        assertEquals(Color(0xFF121417), DarkBackground)
        assertEquals(Color(0xFFF87171), DarkError)
        assertEquals(Color(0xFF1E2228), DarkKeyboardKey)
    }

    @Test
    fun typographyUsesGeistScale() {
        assertEquals(GeistFamily, KeyboardTypography.titleLarge.fontFamily)
        assertEquals(FontWeight.Medium, KeyboardTypography.titleLarge.fontWeight)
        assertEquals(22.sp, KeyboardTypography.titleLarge.fontSize)
        assertEquals(GeistFamily, KeyboardTypography.bodyMedium.fontFamily)
        assertEquals(14.sp, KeyboardTypography.bodyMedium.fontSize)
        assertEquals(GeistMonoFamily, KeyboardTypography.labelSmall.fontFamily)
        assertEquals(11.sp, KeyboardTypography.labelSmall.fontSize)
    }

    @Test
    fun shapesUseButtonAndDialogRadius() {
        assertEquals(
            androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
            KeyboardShapes.medium
        )
        assertEquals(
            androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
            KeyboardShapes.large
        )
    }
}
