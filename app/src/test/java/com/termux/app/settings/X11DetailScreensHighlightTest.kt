package com.termux.app.settings

import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import com.termux.app.settings.components.ExpressiveSwitchRow
import com.termux.app.settings.data.ResolutionUpdateResult
import com.termux.app.settings.data.X11SettingsUiState
import com.termux.app.settings.screens.PreferenceHighlightRequest
import com.termux.app.settings.screens.X11ExtraKeysBarScreen
import com.termux.app.settings.screens.X11KeyboardScreen
import com.termux.app.settings.screens.X11OutputScreen
import com.termux.app.settings.screens.X11PointerScreen
import com.termux.ui.theme.ModernTermuxTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import com.termux.x11.R as X11R

@RunWith(RobolectricTestRunner::class)
class X11DetailScreensHighlightTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun expressiveSwitchRowCallsOnDisabledClickWithoutToggling() {
        var toggled = false
        var explained = 0

        composeRule.setContent {
            ModernTermuxTheme {
                ExpressiveSwitchRow(
                    title = "Dependent switch",
                    checked = false,
                    enabled = false,
                    index = 0,
                    count = 1,
                    onCheckedChange = { toggled = true },
                    onDisabledClick = { explained += 1 },
                )
            }
        }

        composeRule.onNodeWithText("Dependent switch").performClick()

        assertFalse(toggled)
        assertEquals(1, explained)
    }

    @Test
    fun disabledScaleTouchpadExplainsDisplayResolutionModeWhenUsingTrackpad() {
        val context = RuntimeEnvironment.getApplication()
        var toggled = false
        var explainedOutput = 0

        composeRule.setContent {
            ModernTermuxTheme {
                X11PointerScreen(
                    state = X11SettingsUiState(
                        touchMode = "1",
                        displayResolutionMode = "native",
                    ),
                    showBackButton = true,
                    onBack = {},
                    onSetBoolean = { _, _ -> toggled = true },
                    onSetList = { _, _ -> },
                    onSetInt = { _, _ -> },
                    onExplainDisplayResolutionMode = { explainedOutput += 1 },
                )
            }
        }

        composeRule.onNodeWithText(context.getString(X11R.string.lorie_pref_scaleTouchpad))
            .performClick()

        assertFalse(toggled)
        assertEquals(1, explainedOutput)
    }

    @Test
    fun disabledScaleTouchpadStaysOnPointerScreenWhenTouchModeIsNotTrackpad() {
        val context = RuntimeEnvironment.getApplication()
        var toggled = false
        var explainedOutput = 0

        composeRule.setContent {
            ModernTermuxTheme {
                X11PointerScreen(
                    state = X11SettingsUiState(
                        touchMode = "2",
                        displayResolutionMode = "native",
                    ),
                    showBackButton = true,
                    onBack = {},
                    onSetBoolean = { _, _ -> toggled = true },
                    onSetList = { _, _ -> },
                    onSetInt = { _, _ -> },
                    onExplainDisplayResolutionMode = { explainedOutput += 1 },
                )
            }
        }

        composeRule.onNodeWithText(context.getString(X11R.string.lorie_pref_scaleTouchpad))
            .performClick()

        assertFalse(toggled)
        assertEquals(0, explainedOutput)
    }

    @Test
    fun disabledAdjustResolutionDoesNotToggle() {
        val context = RuntimeEnvironment.getApplication()
        var outputToggled = false

        composeRule.setContent {
            ModernTermuxTheme {
                X11OutputScreen(
                    state = X11SettingsUiState(displayResolutionMode = "native"),
                    showBackButton = true,
                    onBack = {},
                    onSetBoolean = { _, _ -> outputToggled = true },
                    onSetList = { _, _ -> },
                    onSetDisplayScale = { it },
                    onSetCustomResolution = { ResolutionUpdateResult.Saved },
                )
            }
        }

        composeRule.onNodeWithText(context.getString(X11R.string.lorie_pref_adjustResolution))
            .performClick()

        assertFalse(outputToggled)
    }

    @Test
    fun disabledPauseEscDoesNotToggle() {
        val context = RuntimeEnvironment.getApplication()
        var keyboardToggled = false

        composeRule.setContent {
            ModernTermuxTheme {
                X11KeyboardScreen(
                    state = X11SettingsUiState(
                        dexAvailable = true,
                        dexMetaKeyCapture = false,
                    ),
                    showBackButton = true,
                    onBack = {},
                    onOpenEkBar = {},
                    onSetBoolean = { _, _ -> keyboardToggled = true },
                    onSetList = { _, _ -> },
                )
            }
        }

        composeRule.onNode(hasScrollToIndexAction()).performScrollToIndex(1)
        composeRule.onNodeWithText(context.getString(X11R.string.lorie_pref_pauseKeyInterceptingWithEsc))
            .performScrollTo()
            .performClick()

        assertFalse(keyboardToggled)
    }

    @Test
    fun disabledAdjustHeightForEkDoesNotToggle() {
        val context = RuntimeEnvironment.getApplication()
        var ekBarToggled = false

        composeRule.setContent {
            ModernTermuxTheme {
                X11ExtraKeysBarScreen(
                    state = X11SettingsUiState(
                        hideEKBarWithoutImeAvailable = true,
                        hideEKBarWithoutIme = true,
                    ),
                    showBackButton = true,
                    onBack = {},
                    onSetBoolean = { _, _ -> ekBarToggled = true },
                    onSetList = { _, _ -> },
                    onSetInt = { _, _ -> },
                    onSaveExtraKeysConfig = {},
                    onResetExtraKeysConfig = {},
                )
            }
        }

        composeRule.onNodeWithText(context.getString(X11R.string.lorie_pref_adjustHeightForEK))
            .performClick()

        assertFalse(ekBarToggled)
    }

    @Test
    fun outputScreenConsumesExternalHighlightRequest() {
        var consumed = false

        composeRule.setContent {
            ModernTermuxTheme {
                X11OutputScreen(
                    state = X11SettingsUiState(displayResolutionMode = "native"),
                    showBackButton = true,
                    onBack = {},
                    onSetBoolean = { _, _ -> },
                    onSetList = { _, _ -> },
                    onSetDisplayScale = { it },
                    onSetCustomResolution = { ResolutionUpdateResult.Saved },
                    highlightRequest = PreferenceHighlightRequest(
                        key = "displayResolutionMode",
                        id = 1,
                    ),
                    onHighlightConsumed = { consumed = true },
                )
            }
        }

        composeRule.mainClock.advanceTimeBy(2_500L)
        composeRule.waitForIdle()
        assertTrue(consumed)
    }
}
