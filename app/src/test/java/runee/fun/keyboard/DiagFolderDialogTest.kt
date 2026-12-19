package runee.`fun`.keyboard

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import runee.`fun`.keyboard.model.KeyboardSettings
import runee.`fun`.keyboard.model.PersonalDictionaryEntry
import runee.`fun`.keyboard.ui.screens.DictionaryScreen
import runee.`fun`.keyboard.ui.screens.FolderNameDialog
import runee.`fun`.keyboard.ui.theme.KeyboardTheme

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@LooperMode(LooperMode.Mode.LEGACY)
class DiagFolderDialogTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun d1_folderNameDialogStandalone() {
        composeRule.setContent {
            KeyboardTheme(darkTheme = false) {
                FolderNameDialog("Rename Folder", "Abc", "Save", "Hint", {}, {})
            }
        }
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithText("Rename Folder").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun d2_plainAlertDialogControl() {
        composeRule.setContent {
            KeyboardTheme(darkTheme = false) {
                AlertDialog(onDismissRequest = {}, title = { Text("Plain") }, text = { Text("x") },
                    confirmButton = { TextButton(onClick = {}) { Text("ok") } })
            }
        }
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithText("Plain").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    @Config(qualifiers = "w411dp-h1150dp")
    fun d3_screenRenameClickEmptyEntries() {
        composeRule.setContent {
            KeyboardTheme(darkTheme = false) {
                DictionaryScreen(
                    settings = KeyboardSettings(),
                    dictionary = emptyList(),
                    folders = listOf("FolderKosong"),
                    onUpsertEntry = { _, _, _, _, _, _, _, _, _, _ -> },
                    onDeleteItems = { _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("folder_rename_FolderKosong").performClick()
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithText("Rename Folder").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    @Config(qualifiers = "w411dp-h1150dp")
    fun d4_screenRenameClickWithEntry() {
        composeRule.setContent {
            KeyboardTheme(darkTheme = false) {
                DictionaryScreen(
                    settings = KeyboardSettings(),
                    dictionary = listOf(PersonalDictionaryEntry(id = "e1", word = "Halo dunia", shortcut = "hd", folder = "", updatedAtMillis = 10L)),
                    folders = listOf("FolderKosong"),
                    onUpsertEntry = { _, _, _, _, _, _, _, _, _, _ -> },
                    onDeleteItems = { _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("folder_rename_FolderKosong").performClick()
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithText("Rename Folder").fetchSemanticsNodes().isNotEmpty())
    }
}
