package runee.`fun`.keyboard

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import runee.`fun`.keyboard.ui.DeviceSyncUiState
import runee.`fun`.keyboard.ui.theme.KeyboardTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

// Dipindah dari ExampleRobolectricTest dengan isi yang sama. Di LEGACY, kolom kata sandi
// (OutlinedTextField fillMaxWidth) gagal di performTextInput dengan
// IllegalArgumentException di MultiParagraph (robolectric/robolectric#8460). Di sini
// memakai LooperMode PAUSED dan tanpa qualifier.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@LooperMode(LooperMode.Mode.PAUSED)
class DeviceBackupPasswordInputTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun deviceBackupSheetBody_requiresFolderAndSubmitsPasswordAsTyped() {
        var folder by mutableStateOf<String?>(null)
        var submitted: String? = null
        composeRule.setContent {
            KeyboardTheme(darkTheme = false) {
                runee.`fun`.keyboard.ui.screens.DeviceBackupSheetBody(
                    folder = folder,
                    state = DeviceSyncUiState.Locked,
                    onRequestFolderAccess = { folder = "Documents/Catatan" },
                    onUnlock = { submitted = it },
                    onSync = {},
                    onLock = {}
                )
            }
        }
        composeRule.onNodeWithTag("device_sync_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("device_grant_folder_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("device_backup_path_text").assertTextEquals("Documents/Catatan/keyboard_backup_pgp/keyboard.pgp")
        composeRule.onNodeWithTag("device_backup_password").performScrollTo().performTextInput(" sa ndi ")
        composeRule.onNodeWithTag("device_sync_button").performScrollTo().performClick()
        // Sheet meneruskan teks apa adanya; pemangkasan tepi dilakukan DeviceDictionaryBackupManager.
        composeRule.runOnIdle { assertEquals(" sa ndi ", submitted) }
    }
}
