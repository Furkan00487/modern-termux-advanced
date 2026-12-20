package com.termux.app.ui

import android.app.Application
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.termux.R
import com.termux.app.settings.theme.ModernTermuxTheme
import com.termux.shared.termux.TermuxConstants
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
class TermuxStylingDialogTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun stylingNotInstalledDialogShowsDetailsAndInvokesInstallAndDismiss() {
        val context = RuntimeEnvironment.getApplication()
        var installed = false
        var dismissed = false

        composeRule.setContent {
            ModernTermuxTheme {
                StylingNotInstalledDialog(
                    onInstall = { installed = true },
                    onDismiss = { dismissed = true },
                )
            }
        }

        composeRule.onNodeWithTag("styling_not_installed_dialog").assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.action_style_terminal)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.error_styling_not_installed)).assertIsDisplayed()
        composeRule.onNodeWithText("f-droid.org • ${TermuxConstants.TERMUX_STYLING_PACKAGE_NAME}").assertIsDisplayed()

        composeRule.onNodeWithTag("styling_install_button").performClick()
        composeRule.waitForIdle()
        assertTrue(installed)

        composeRule.onNodeWithTag("styling_cancel_button").performClick()
        composeRule.waitForIdle()
        assertTrue(dismissed)
    }

    @Test
    fun killSessionConfirmationDialogShowsPidAndInvokesConfirmAndDismiss() {
        val context = RuntimeEnvironment.getApplication()
        var confirmed = false
        var dismissed = false

        composeRule.setContent {
            ModernTermuxTheme {
                KillSessionConfirmationDialog(
                    pid = 4242,
                    onConfirm = { confirmed = true },
                    onDismiss = { dismissed = true },
                )
            }
        }

        composeRule.onNodeWithTag("kill_session_dialog").assertIsDisplayed()
        composeRule.onAllNodesWithText(context.getString(R.string.title_kill_process_dialog))
            .assertCountEquals(2)
            .onFirst()
            .assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.title_confirm_kill_process)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.msg_kill_process_pid_badge, 4242)).assertIsDisplayed()

        composeRule.onNodeWithTag("kill_session_confirm_button").performClick()
        composeRule.waitForIdle()
        assertTrue(confirmed)

        composeRule.onNodeWithTag("kill_session_cancel_button").performClick()
        composeRule.waitForIdle()
        assertTrue(dismissed)
    }

    @Test
    fun terminalMoreMenuDialogTogglesKeepScreenOnWithoutDismissingAndInvokesActions() {
        val context = RuntimeEnvironment.getApplication()
        var keepScreenOn = false
        var selectedAction: TerminalMenuAction? = null
        var dismissed = false

        composeRule.setContent {
            ModernTermuxTheme {
                TerminalMoreMenuDialog(
                    config = TerminalMenuConfig(
                        pid = 4242,
                        isSessionRunning = true,
                        hasSelectedText = false,
                        autoFillEnabled = false,
                        keepScreenOn = false,
                    ),
                    onAction = { selectedAction = it },
                    onToggleKeepScreenOn = {
                        keepScreenOn = !keepScreenOn
                        keepScreenOn
                    },
                    onDismiss = { dismissed = true },
                )
            }
        }

        composeRule.onNodeWithTag("more_menu_dialog").assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.title_more_menu_dialog)).assertIsDisplayed()
        composeRule.onNodeWithTag("terminal_menu_item_share_selected").assertDoesNotExist()
        composeRule.onNodeWithTag("terminal_menu_item_autofill_username").assertDoesNotExist()

        composeRule.onNodeWithTag("terminal_menu_item_keep_screen_on")
            .performScrollTo()
            .assertIsOff()
            .performClick()
        composeRule.waitForIdle()
        assertTrue(keepScreenOn)
        composeRule.onNodeWithTag("more_menu_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("terminal_menu_item_keep_screen_on").assertIsOn()

        composeRule.onNodeWithTag("terminal_menu_item_kill_process")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        assertEquals(TerminalMenuAction.KILL_PROCESS, selectedAction)

        composeRule.onNodeWithTag("more_menu_close_button").performClick()
        composeRule.waitForIdle()
        assertTrue(dismissed)
    }

    @Test
    fun urlSelectionDialogShowsEmptyStateAndDismisses() {
        val context = RuntimeEnvironment.getApplication()
        var dismissed = false

        composeRule.setContent {
            ModernTermuxTheme {
                UrlSelectionDialog(
                    urls = emptyList(),
                    onCopyUrl = {},
                    onOpenUrl = {},
                    onDismiss = { dismissed = true },
                )
            }
        }

        composeRule.onNodeWithTag("url_selection_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("url_selection_empty_state").assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.title_select_url_none_found)).assertIsDisplayed()

        composeRule.onNodeWithTag("url_selection_close_button").performClick()
        composeRule.waitForIdle()
        assertTrue(dismissed)
    }

    @Test
    fun urlSelectionDialogCopiesWithoutDismissingAndInvokesOpenAndDismiss() {
        val copied = mutableListOf<String>()
        val opened = mutableListOf<String>()
        var dismissed = false
        val urls = listOf("https://termux.dev", "https://example.org/docs")

        composeRule.setContent {
            ModernTermuxTheme {
                UrlSelectionDialog(
                    urls = urls,
                    onCopyUrl = { copied.add(it) },
                    onOpenUrl = { opened.add(it) },
                    onDismiss = { dismissed = true },
                )
            }
        }

        composeRule.onNodeWithTag("url_selection_dialog").assertIsDisplayed()

        composeRule.onNodeWithTag("url_selection_item_0").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("https://termux.dev"), copied)
        composeRule.onNodeWithTag("url_selection_dialog").assertIsDisplayed()

        composeRule.onNodeWithTag("url_selection_open_1").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("https://example.org/docs"), opened)

        composeRule.onNodeWithTag("url_selection_close_button").performClick()
        composeRule.waitForIdle()
        assertTrue(dismissed)
    }

    @Test
    fun maxTerminalsReachedDialogDisplaysMessageAndInvokesDismiss() {
        val context = RuntimeEnvironment.getApplication()
        var dismissed = false

        composeRule.setContent {
            ModernTermuxTheme {
                MaxTerminalsReachedDialog(
                    onDismiss = { dismissed = true },
                )
            }
        }

        composeRule.onNodeWithTag("max_terminals_dialog").assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.title_max_terminals_reached)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.msg_max_terminals_reached)).assertIsDisplayed()

        composeRule.onNodeWithTag("max_terminals_ok_button").performClick()
        composeRule.waitForIdle()
        assertTrue(dismissed)
    }

    @Test
    fun multiLinePasteDialogShowsPreviewAndInvokesActions() {
        val context = RuntimeEnvironment.getApplication()
        var pastedNormal = false
        var pastedSingleLine = false
        var dismissed = false
        val preview = "echo \"hello\"\nls -la\npwd"

        composeRule.setContent {
            ModernTermuxTheme {
                MultiLinePasteDialog(
                    lineCount = 3,
                    preview = preview,
                    hasUnclosedQuote = false,
                    onPasteNormal = { pastedNormal = true },
                    onPasteAsSpaces = { pastedSingleLine = true },
                    onDismiss = { dismissed = true },
                )
            }
        }

        composeRule.onNodeWithTag("multiline_paste_dialog").assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.title_multiline_paste)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.msg_multiline_paste, 3)).assertIsDisplayed()
        composeRule.onNodeWithTag("multiline_paste_preview_box").assertIsDisplayed()
        composeRule.onNodeWithText(preview).assertIsDisplayed()
        composeRule.onNodeWithTag("multiline_paste_quote_warning").assertDoesNotExist()

        composeRule.onNodeWithTag("multiline_paste_normal_button").performClick()
        composeRule.waitForIdle()
        assertTrue(pastedNormal)

        composeRule.onNodeWithTag("multiline_paste_single_line_button").performClick()
        composeRule.waitForIdle()
        assertTrue(pastedSingleLine)

        composeRule.onNodeWithTag("multiline_paste_cancel_button").performClick()
        composeRule.waitForIdle()
        assertTrue(dismissed)
    }

    @Test
    fun multiLinePasteDialogShowsUnclosedQuoteWarningAndInvokesSingleLineAction() {
        val context = RuntimeEnvironment.getApplication()
        var pastedSingleLine = false

        composeRule.setContent {
            ModernTermuxTheme {
                MultiLinePasteDialog(
                    lineCount = 2,
                    preview = "echo \"hello\nworld\"",
                    hasUnclosedQuote = true,
                    onPasteNormal = {},
                    onPasteAsSpaces = { pastedSingleLine = true },
                    onDismiss = {},
                )
            }
        }

        composeRule.onNodeWithTag("multiline_paste_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("multiline_paste_quote_warning").assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.msg_multiline_paste_unclosed_quote_warning))
            .assertIsDisplayed()

        composeRule.onNodeWithTag("multiline_paste_single_line_button").performClick()
        composeRule.waitForIdle()
        assertTrue(pastedSingleLine)
    }
}
