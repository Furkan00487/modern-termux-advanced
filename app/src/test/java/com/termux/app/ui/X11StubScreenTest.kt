package com.termux.app.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.termux.ui.theme.ModernTermuxTheme
import com.termux.x11.R
import com.termux.x11.ui.X11StubScreen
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
class X11StubScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun stubScreenDisplaysStatusBadgeAndAllActions() {
        val context = RuntimeEnvironment.getApplication()

        composeRule.setContent {
            ModernTermuxTheme {
                X11StubScreen(
                    onOpenPreferences = {},
                    onOpenDisplays = {},
                    onOpenHelp = {},
                    onExit = {},
                )
            }
        }

        composeRule.onNodeWithTag("x11_stub_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("x11_stub_logo").assertIsDisplayed()
        composeRule.onNodeWithTag("x11_stub_status_badge").assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.not_connected)).assertIsDisplayed()

        composeRule.onNodeWithTag("x11_stub_preferences_button").assertIsDisplayed()
        composeRule.onNodeWithTag("x11_stub_displays_button").assertIsDisplayed()
        composeRule.onNodeWithTag("x11_stub_help_button").assertIsDisplayed()
        composeRule.onNodeWithTag("x11_stub_exit_button").assertIsDisplayed()

        composeRule.onNodeWithText(context.getString(R.string.preferences_button_text)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.displays_button_text)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.help_button_text)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.exit_button_text)).assertIsDisplayed()
    }

    @Test
    fun stubScreenInvokesEachActionCallbackOnce() {
        var preferencesClicks = 0
        var displaysClicks = 0
        var helpClicks = 0
        var exitClicks = 0

        composeRule.setContent {
            ModernTermuxTheme {
                X11StubScreen(
                    onOpenPreferences = { preferencesClicks++ },
                    onOpenDisplays = { displaysClicks++ },
                    onOpenHelp = { helpClicks++ },
                    onExit = { exitClicks++ },
                )
            }
        }

        composeRule.onNodeWithTag("x11_stub_preferences_button").performClick()
        composeRule.onNodeWithTag("x11_stub_displays_button").performClick()
        composeRule.onNodeWithTag("x11_stub_help_button").performClick()
        composeRule.onNodeWithTag("x11_stub_exit_button").performClick()
        composeRule.waitForIdle()

        assertEquals(1, preferencesClicks)
        assertEquals(1, displaysClicks)
        assertEquals(1, helpClicks)
        assertEquals(1, exitClicks)
    }

    @Test
    fun stubScreenHelpButtonIdentifiesUpstreamTermuxX11() {
        val context = RuntimeEnvironment.getApplication()
        val expectedDescription = context.getString(R.string.help_button_upstream_content_description)
        assertTrue(expectedDescription.contains("Upstream Termux:X11"))

        composeRule.setContent {
            ModernTermuxTheme {
                X11StubScreen(
                    onOpenPreferences = {},
                    onOpenDisplays = {},
                    onOpenHelp = {},
                    onExit = {},
                )
            }
        }

        composeRule.onNodeWithTag("x11_stub_help_button")
            .assertContentDescriptionEquals(expectedDescription)
    }

    @Test
    fun stubScreenHidesDuplicateActionLabelsFromAccessibility() {
        val context = RuntimeEnvironment.getApplication()
        val hiddenMatcher = SemanticsMatcher.keyIsDefined(SemanticsProperties.HideFromAccessibility)

        composeRule.setContent {
            ModernTermuxTheme {
                X11StubScreen(
                    onOpenPreferences = {},
                    onOpenDisplays = {},
                    onOpenHelp = {},
                    onExit = {},
                )
            }
        }

        listOf(
            R.string.preferences_button_text,
            R.string.displays_button_text,
            R.string.help_button_text,
            R.string.exit_button_text,
        ).forEach { labelRes ->
            composeRule.onNodeWithText(context.getString(labelRes)).assert(hiddenMatcher)
        }
    }

    @Test
    fun stubScreenRemainsUsableInCompactViewport() {
        var exitClicked = false

        composeRule.setContent {
            ModernTermuxTheme {
                Box(modifier = Modifier.size(width = 360.dp, height = 320.dp)) {
                    X11StubScreen(
                        onOpenPreferences = {},
                        onOpenDisplays = {},
                        onOpenHelp = {},
                        onExit = { exitClicked = true },
                    )
                }
            }
        }

        composeRule.onNodeWithTag("x11_stub_exit_button")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()

        assertTrue(exitClicked)
    }
}
