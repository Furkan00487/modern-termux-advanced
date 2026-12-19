package com.termux.app.ui

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.termux.R
import com.termux.app.settings.theme.ModernTermuxTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class FileReceiverDialogsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun saveDialogShowsInitialNameAndInvokesEditAction() {
        val context = RuntimeEnvironment.getApplication()
        var editedName: String? = null

        composeRule.setContent {
            ModernTermuxTheme {
                FileReceiverSaveDialog(
                    initialFileName = "notes.txt",
                    onEdit = { editedName = it },
                    onOpenDirectory = {},
                    onDismiss = {},
                )
            }
        }

        composeRule.onNodeWithTag("file_receiver_save_dialog").assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.title_file_received)).assertIsDisplayed()
        composeRule.onNodeWithText("notes.txt").assertIsDisplayed()

        composeRule.onNodeWithTag("file_receiver_filename_input").performTextClearance()
        composeRule.onNodeWithTag("file_receiver_filename_input").performTextInput("updated.md")
        composeRule.onNodeWithTag("file_receiver_edit_button").performClick()
        composeRule.waitForIdle()

        assertEquals("updated.md", editedName)
    }

    @Test
    fun saveDialogImeDoneTriggersEditAction() {
        var editedName: String? = null

        composeRule.setContent {
            ModernTermuxTheme {
                FileReceiverSaveDialog(
                    initialFileName = "script.sh",
                    onEdit = { editedName = it },
                    onOpenDirectory = {},
                    onDismiss = {},
                )
            }
        }

        composeRule.onNodeWithTag("file_receiver_filename_input").performImeAction()
        composeRule.waitForIdle()

        assertEquals("script.sh", editedName)
    }

    @Test
    fun saveDialogInvokesOpenDirectoryAndCancel() {
        var openedDirName: String? = null
        var dismissed = false

        composeRule.setContent {
            ModernTermuxTheme {
                FileReceiverSaveDialog(
                    initialFileName = "archive.tar",
                    onEdit = {},
                    onOpenDirectory = { openedDirName = it },
                    onDismiss = { dismissed = true },
                )
            }
        }

        composeRule.onNodeWithTag("file_receiver_open_dir_button").performClick()
        composeRule.waitForIdle()
        assertEquals("archive.tar", openedDirName)

        composeRule.onNodeWithTag("file_receiver_cancel_button").performClick()
        composeRule.waitForIdle()
        assertTrue(dismissed)
    }

    @Test
    fun errorDialogDisplaysMessageAndInvokesDismiss() {
        val context = RuntimeEnvironment.getApplication()
        var dismissed = false

        composeRule.setContent {
            ModernTermuxTheme {
                FileReceiverErrorDialog(
                    message = "Cannot open file: missing.txt.",
                    onDismiss = { dismissed = true },
                )
            }
        }

        composeRule.onNodeWithTag("file_receiver_error_dialog").assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.title_file_receiver_error)).assertIsDisplayed()
        composeRule.onNodeWithText("Cannot open file: missing.txt.").assertIsDisplayed()

        composeRule.onNodeWithTag("file_receiver_error_ok_button").performClick()
        composeRule.waitForIdle()
        assertTrue(dismissed)
    }
}
