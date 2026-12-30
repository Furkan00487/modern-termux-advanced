package com.termux.app.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.termux.shared.termux.extrakeys.ExtraKeyButton
import com.termux.shared.termux.extrakeys.ExtraKeysConstants
import com.termux.shared.termux.extrakeys.ExtraKeysInfo
import com.termux.shared.termux.extrakeys.SpecialButton
import com.termux.shared.termux.settings.properties.TermuxPropertyConstants
import com.termux.ui.theme.ModernTermuxTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class TermuxTerminalToolbarTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun createDefaultInfo(): ExtraKeysInfo = ExtraKeysInfo(
        TermuxPropertyConstants.DEFAULT_IVALUE_EXTRA_KEYS,
        TermuxPropertyConstants.DEFAULT_IVALUE_EXTRA_KEYS_STYLE,
        ExtraKeysConstants.CONTROL_CHARS_ALIASES,
    )

    private fun hasStateDescription(expected: String): SemanticsMatcher = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, expected)

    @Test
    fun scrollLockStatePersistsAcrossMatrixReloadAndResetsOnUnlock() {
        val stateHolder = TermuxToolbarStateHolder()
        val info = createDefaultInfo()
        stateHolder.updateMatrix(info, allCaps = true)

        composeRule.setContent {
            ModernTermuxTheme {
                Box(modifier = Modifier.width(412.dp).height(75.dp)) {
                    TermuxTerminalToolbar(
                        stateHolder = stateHolder,
                        onExtraKeyClick = {},
                        onSendText = { true },
                        onPageChanged = {},
                        onTextInputFocusChanged = {},
                    )
                }
            }
        }

        val scrollNode = composeRule.onNodeWithTag("extra_key_SCROLL")
        scrollNode.assertIsDisplayed()
        scrollNode.assertIsNotSelected()

        composeRule.runOnIdle {
            stateHolder.scrollLockActive = true
        }
        composeRule.waitForIdle()
        scrollNode.assertIsSelected()

        // Reloading the extra keys matrix must keep SCROLL locked.
        composeRule.runOnIdle {
            stateHolder.updateMatrix(info, allCaps = true)
        }
        composeRule.waitForIdle()
        scrollNode.assertIsSelected()

        composeRule.runOnIdle {
            stateHolder.scrollLockActive = false
        }
        composeRule.waitForIdle()
        scrollNode.assertIsNotSelected()
    }

    @Test
    fun specialButtonSingleTapActivatesAndAutoResetsWhileLongPressStaysLocked() {
        val stateHolder = TermuxToolbarStateHolder()
        stateHolder.updateMatrix(createDefaultInfo(), allCaps = true)

        composeRule.setContent {
            ModernTermuxTheme {
                Box(modifier = Modifier.width(412.dp).height(75.dp)) {
                    TermuxTerminalToolbar(
                        stateHolder = stateHolder,
                        onExtraKeyClick = {},
                        onSendText = { true },
                        onPageChanged = {},
                        onTextInputFocusChanged = {},
                    )
                }
            }
        }

        val ctrlNode = composeRule.onNodeWithTag("extra_key_CTRL")
        ctrlNode.assertIsNotSelected()
        ctrlNode.assert(hasStateDescription(SpecialKeyVisualState.INACTIVE.name))

        // Single tap activates CTRL in one-shot mode.
        ctrlNode.performClick()
        composeRule.waitForIdle()
        ctrlNode.assertIsSelected()
        ctrlNode.assert(hasStateDescription(SpecialKeyVisualState.ACTIVE.name))
        assertEquals(SpecialKeyVisualState.ACTIVE, stateHolder.getSpecialButtonState(SpecialButton.CTRL))

        // Reading with autoSetInactive clears a one-shot active key.
        assertEquals(true, stateHolder.readSpecialButton(SpecialButton.CTRL, autoSetInactive = true))
        composeRule.waitForIdle()
        assertEquals(SpecialKeyVisualState.INACTIVE, stateHolder.getSpecialButtonState(SpecialButton.CTRL))
        ctrlNode.assertIsNotSelected()

        // Long press locks CTRL so autoSetInactive does not clear it.
        composeRule.runOnIdle {
            stateHolder.longPressSpecialButton(SpecialButton.CTRL)
        }
        composeRule.waitForIdle()
        ctrlNode.assertIsSelected()
        ctrlNode.assert(hasStateDescription(SpecialKeyVisualState.LOCKED.name))
        assertEquals(true, stateHolder.readSpecialButton(SpecialButton.CTRL, autoSetInactive = true))
        assertEquals(SpecialKeyVisualState.LOCKED, stateHolder.getSpecialButtonState(SpecialButton.CTRL))

        // Tapping a locked key unlocks it.
        ctrlNode.performClick()
        composeRule.waitForIdle()
        assertEquals(SpecialKeyVisualState.INACTIVE, stateHolder.getSpecialButtonState(SpecialButton.CTRL))
        assertFalse(stateHolder.readSpecialButton(SpecialButton.CTRL, autoSetInactive = true) == true)

        // Known default special buttons absent from the matrix return false (no logError spam).
        assertEquals(false, stateHolder.readSpecialButton(SpecialButton.FN, autoSetInactive = true))
        assertEquals(false, stateHolder.readSpecialButton(SpecialButton.SHIFT, autoSetInactive = true))

        // Truly unregistered special button returns null.
        assertNull(stateHolder.readSpecialButton(SpecialButton("UNKNOWN_TEST_KEY"), autoSetInactive = true))
    }

    @Test
    fun tappingRegularKeyDispatchesCallback() {
        val stateHolder = TermuxToolbarStateHolder()
        stateHolder.updateMatrix(createDefaultInfo(), allCaps = true)
        val clickedKeys = mutableListOf<String>()

        composeRule.setContent {
            ModernTermuxTheme {
                Box(modifier = Modifier.width(412.dp).height(75.dp)) {
                    TermuxTerminalToolbar(
                        stateHolder = stateHolder,
                        onExtraKeyClick = { clickedKeys.add(it.key) },
                        onSendText = { true },
                        onPageChanged = {},
                        onTextInputFocusChanged = {},
                    )
                }
            }
        }

        composeRule.onNodeWithTag("extra_key_ESC").performClick()
        composeRule.waitForIdle()

        assertEquals(listOf("ESC"), clickedKeys)
    }

    @Test
    fun lockedAndActiveSpecialKeysShareColorsAndPressFlashOverridesAllKeys() {
        lateinit var scheme: ColorScheme
        composeRule.setContent {
            ModernTermuxTheme {
                scheme = MaterialTheme.colorScheme
            }
        }
        composeRule.waitForIdle()

        val inactive = resolveExtraKeyColors(
            showPressFlash = false,
            specialState = SpecialKeyVisualState.INACTIVE,
            isScrollLocked = false,
            colorScheme = scheme,
        )
        val active = resolveExtraKeyColors(
            showPressFlash = false,
            specialState = SpecialKeyVisualState.ACTIVE,
            isScrollLocked = false,
            colorScheme = scheme,
        )
        val locked = resolveExtraKeyColors(
            showPressFlash = false,
            specialState = SpecialKeyVisualState.LOCKED,
            isScrollLocked = false,
            colorScheme = scheme,
        )
        val scrollLocked = resolveExtraKeyColors(
            showPressFlash = false,
            specialState = SpecialKeyVisualState.INACTIVE,
            isScrollLocked = true,
            colorScheme = scheme,
        )

        assertEquals(Color.Transparent, inactive.containerColor)
        assertEquals(scheme.onSurface, inactive.contentColor)
        assertEquals(scheme.primaryContainer, active.containerColor)
        assertEquals(scheme.primary, active.contentColor)
        assertEquals(active, locked)
        assertEquals(active, scrollLocked)

        val pressedStates = listOf(
            resolveExtraKeyColors(true, SpecialKeyVisualState.INACTIVE, false, scheme),
            resolveExtraKeyColors(true, SpecialKeyVisualState.ACTIVE, false, scheme),
            resolveExtraKeyColors(true, SpecialKeyVisualState.LOCKED, false, scheme),
            resolveExtraKeyColors(true, SpecialKeyVisualState.INACTIVE, true, scheme),
        )
        for (colors in pressedStates) {
            assertEquals(scheme.surfaceContainerHighest, colors.containerColor)
        }
    }

    @Test
    fun shortTapDispatchesImmediatelyAndReleasesPressFlashCleanly() {
        val stateHolder = TermuxToolbarStateHolder()
        stateHolder.updateMatrix(createDefaultInfo(), allCaps = true)
        val clickedKeys = mutableListOf<String>()

        composeRule.mainClock.autoAdvance = false
        try {
            composeRule.setContent {
                ModernTermuxTheme {
                    Box(modifier = Modifier.width(412.dp).height(75.dp)) {
                        TermuxTerminalToolbar(
                            stateHolder = stateHolder,
                            onExtraKeyClick = { clickedKeys.add(it.key) },
                            onSendText = { true },
                            onPageChanged = {},
                            onTextInputFocusChanged = {},
                        )
                    }
                }
            }
            composeRule.mainClock.advanceTimeByFrame()

            val escNode = composeRule.onNodeWithTag("extra_key_ESC")
            escNode.performTouchInput {
                down(center)
            }
            composeRule.mainClock.advanceTimeBy(16L)
            escNode.performTouchInput {
                up()
            }
            composeRule.mainClock.advanceTimeByFrame()

            // Callback fires immediately on release without waiting for the 80 ms flash minimum.
            assertEquals(listOf("ESC"), clickedKeys)

            composeRule.mainClock.advanceTimeBy(40L)
            composeRule.mainClock.advanceTimeBy(100L)
            composeRule.mainClock.advanceTimeByFrame()
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
    }

    @Test
    fun swipeUpOnPopupKeyShowsPopupAndSendsPopupKeyOnRelease() {
        val popupInfo = ExtraKeysInfo(
            """[[{key: '-', popup: '|'}]]""",
            TermuxPropertyConstants.DEFAULT_IVALUE_EXTRA_KEYS_STYLE,
            ExtraKeysConstants.CONTROL_CHARS_ALIASES,
        )
        val stateHolder = TermuxToolbarStateHolder()
        stateHolder.updateMatrix(popupInfo, allCaps = true)
        val clicked = mutableListOf<ExtraKeyButton>()

        composeRule.setContent {
            ModernTermuxTheme {
                Box(modifier = Modifier.width(200.dp).height(60.dp)) {
                    ExtraKeysPage(
                        extraKeysInfo = stateHolder.extraKeysInfo,
                        allCaps = true,
                        scrollLockActive = false,
                        specialButtonStates = stateHolder.specialButtonStates,
                        onToggleSpecial = stateHolder::toggleSpecialButton,
                        onLongPressSpecial = stateHolder::longPressSpecialButton,
                        onExtraKeyClick = { clicked.add(it) },
                    )
                }
            }
        }

        val dashKey = composeRule.onNodeWithTag("extra_key_-")
        dashKey.performTouchInput {
            down(center)
            moveBy(Offset(0f, -80f))
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("extra_key_popup_|").assertIsDisplayed()

        dashKey.performTouchInput {
            up()
        }
        composeRule.waitForIdle()

        assertEquals(listOf("|"), clicked.map { it.key })
    }

    @Test
    fun textInputPageSendsEnteredTextClearsFieldAndHandlesEmptySubmit() {
        val stateHolder = TermuxToolbarStateHolder()
        stateHolder.updateMatrix(createDefaultInfo(), allCaps = true)
        stateHolder.restorePage(1)
        stateHolder.restoreTextInput("echo ")
        val sentMessages = mutableListOf<String>()
        val pageChanges = mutableListOf<Int>()
        var acceptSend = true

        composeRule.setContent {
            ModernTermuxTheme {
                Box(modifier = Modifier.width(412.dp).height(44.dp)) {
                    TermuxTerminalToolbar(
                        stateHolder = stateHolder,
                        onExtraKeyClick = {},
                        onSendText = { text ->
                            sentMessages.add(text)
                            acceptSend
                        },
                        onPageChanged = { pageChanges.add(it) },
                        onTextInputFocusChanged = {},
                    )
                }
            }
        }

        composeRule.waitForIdle()
        // Initial composition must not emit onPageChanged.
        assertTrue(pageChanges.isEmpty())

        val inputNode = composeRule.onNodeWithTag("terminal_toolbar_text_input")
        inputNode.assertIsDisplayed()
        inputNode.performTextInput("hi")

        // When onSendText returns false (e.g. session is null), input must remain intact.
        acceptSend = false
        composeRule.onNodeWithTag("terminal_toolbar_send_button").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("echo hi"), sentMessages)
        assertEquals("echo hi", stateHolder.getSavedTextInput())

        // When onSendText returns true, input is cleared.
        acceptSend = true
        composeRule.onNodeWithTag("terminal_toolbar_send_button").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("echo hi", "echo hi"), sentMessages)
        assertEquals("", stateHolder.getSavedTextInput())

        // Empty submit dispatches "" (Activity translates empty text to "\r").
        composeRule.onNodeWithTag("terminal_toolbar_send_button").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("echo hi", "echo hi", ""), sentMessages)
        assertTrue(stateHolder.getSavedTextInput().isEmpty())

        // restorePage clamps out-of-range values to valid page indices.
        stateHolder.restorePage(99)
        assertEquals(1, stateHolder.currentPage)
        stateHolder.restorePage(-5)
        assertEquals(0, stateHolder.currentPage)
    }
}
