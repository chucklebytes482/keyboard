package runee.`fun`.keyboard

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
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
import runee.`fun`.keyboard.ui.screens.A2fCodeDisplay
import runee.`fun`.keyboard.ui.theme.KeyboardTheme

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@LooperMode(LooperMode.Mode.LEGACY)
class A2fCodeCopyTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun tapCopiesSixDigitsWithoutSpacesAndMarksSensitiveWithoutOpeningParent() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.clearPrimaryClip()
        var parentTapped = false

        composeRule.setContent {
            KeyboardTheme(darkTheme = false) {
                Box(modifier = Modifier.clickable { parentTapped = true }) {
                    A2fCodeDisplay(code = "492817", copyEnabled = true)
                }
            }
        }

        composeRule.onNodeWithTag("a2f_code_text")
            .assertTextEquals("492 817")
            .performClick()
        composeRule.waitForIdle()

        val clip = cm.primaryClip
        assertEquals("492817", clip?.getItemAt(0)?.text?.toString())
        assertTrue(clip?.description?.extras?.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE, false) == true)
        assertFalse("Tapping TOTP code must not trigger parent card tap", parentTapped)
    }

    @Test
    fun whenCopyDisabledDoesNotCopyAndAllowsParentSelectionTap() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.clearPrimaryClip()
        var parentTapped = false

        composeRule.setContent {
            KeyboardTheme(darkTheme = false) {
                Box(modifier = Modifier.clickable { parentTapped = true }) {
                    A2fCodeDisplay(code = "492817", copyEnabled = false)
                }
            }
        }

        composeRule.onNodeWithTag("a2f_code_text", useUnmergedTree = true).performClick()
        composeRule.waitForIdle()

        assertNull(cm.primaryClip)
        assertTrue("Selection mode tap should pass through to parent card", parentTapped)
    }

    @Test
    fun whenCodeNullShowsPlaceholderAndDoesNotCopy() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.clearPrimaryClip()

        composeRule.setContent {
            KeyboardTheme(darkTheme = false) {
                A2fCodeDisplay(code = null, copyEnabled = true)
            }
        }

        composeRule.onNodeWithTag("a2f_code_text")
            .assertTextEquals("--- ---")
            .performClick()
        composeRule.waitForIdle()

        assertNull(cm.primaryClip)
    }
}
