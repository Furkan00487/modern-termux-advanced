package com.termux.app.ui

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.termux.ui.theme.ModernTermuxTheme
import com.termux.x11.R
import com.termux.x11.ui.X11DisplayEntry
import com.termux.x11.ui.X11DisplaysDialog
import com.termux.x11.ui.X11DisplaysDialogHost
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
class X11DisplaysDialogTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun collectEntriesSortsDeduplicatesAndPrefersActiveOverPending() {
        val entries = X11DisplaysDialogHost.collectEntries(
            activeTags = listOf("zeta", "shared", "", "current"),
            pendingTags = listOf("beta", "shared", "", "current"),
            currentTag = "current",
        )

        assertEquals(
            listOf(
                X11DisplayEntry(tag = "beta", isPending = true),
                X11DisplayEntry(tag = "shared", isPending = false),
                X11DisplayEntry(tag = "zeta", isPending = false),
            ),
            entries,
        )
    }

    @Test
    fun displaysDialogShowsActiveAndPendingBadgesAndSelectsTag() {
        val context = RuntimeEnvironment.getApplication()
        var selectedTag: String? = null
        val entries = listOf(
            X11DisplayEntry(tag = "desktop-main", isPending = false),
            X11DisplayEntry(tag = "secondary-1", isPending = true),
        )

        composeRule.setContent {
            ModernTermuxTheme {
                X11DisplaysDialog(
                    entries = entries,
                    onSelectDisplay = { selectedTag = it },
                    onDismiss = {},
                )
            }
        }

        composeRule.onNodeWithTag("x11_displays_dialog").assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.displays_dialog_title)).assertIsDisplayed()
        composeRule.onNodeWithText("desktop-main").assertIsDisplayed()
        composeRule.onNodeWithText("secondary-1").assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.displays_dialog_status_open)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.displays_dialog_status_pending)).assertIsDisplayed()

        composeRule.onNodeWithTag("x11_display_item_1").performClick()
        composeRule.waitForIdle()

        assertEquals("secondary-1", selectedTag)
    }

    @Test
    fun displaysDialogShowsEmptyStateCardWhenNoOtherDisplays() {
        val context = RuntimeEnvironment.getApplication()

        composeRule.setContent {
            ModernTermuxTheme {
                X11DisplaysDialog(
                    entries = emptyList(),
                    onSelectDisplay = {},
                    onDismiss = {},
                )
            }
        }

        composeRule.onNodeWithTag("x11_displays_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("x11_displays_empty_state").assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.displays_dialog_empty)).assertIsDisplayed()
    }

    @Test
    fun displaysDialogCancelButtonInvokesDismiss() {
        var dismissed = false

        composeRule.setContent {
            ModernTermuxTheme {
                X11DisplaysDialog(
                    entries = emptyList(),
                    onSelectDisplay = {},
                    onDismiss = { dismissed = true },
                )
            }
        }

        composeRule.onNodeWithTag("x11_displays_cancel_button").performClick()
        composeRule.waitForIdle()

        assertTrue(dismissed)
    }
}
