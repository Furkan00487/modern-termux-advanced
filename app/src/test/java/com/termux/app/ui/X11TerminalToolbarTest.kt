package com.termux.app.ui

import android.app.Application
import android.graphics.Rect as AndroidRect
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.termux.ui.theme.ModernTermuxTheme
import com.termux.x11.extrakeys.ExtraKeyButton
import com.termux.x11.extrakeys.ExtraKeysConstants
import com.termux.x11.extrakeys.ExtraKeysInfo
import com.termux.x11.extrakeys.SpecialButton
import com.termux.x11.ui.X11ExtraKeysPage
import com.termux.x11.ui.X11SpecialKeyVisualState
import com.termux.x11.ui.X11TerminalToolbar
import com.termux.x11.ui.X11ToolbarDockPosition
import com.termux.x11.ui.X11ToolbarStateHolder
import com.termux.x11.ui.X11_TOOLBAR_PAGE_EXTRA_KEYS
import com.termux.x11.ui.X11_TOOLBAR_PAGE_TEXT_INPUT
import com.termux.x11.ui.resolveBackedPictureRect
import com.termux.x11.ui.resolveX11ExtraKeyColors
import com.termux.x11.utils.TermuxX11ExtraKeys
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
class X11TerminalToolbarTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun createDefaultInfo(): ExtraKeysInfo = ExtraKeysInfo(
        TermuxX11ExtraKeys.DEFAULT_IVALUE_EXTRA_KEYS,
        "default",
        ExtraKeysConstants.CONTROL_CHARS_ALIASES,
    )

    private fun hasStateDescription(expected: String): SemanticsMatcher = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, expected)

    @Test
    fun specialButtonsSupportCtrlAltShiftMetaAndSyncCallbacks() {
        val info = ExtraKeysInfo(
            """[['CTRL','ALT','SHIFT','META']]""",
            "default",
            ExtraKeysConstants.CONTROL_CHARS_ALIASES,
        )
        val stateHolder = X11ToolbarStateHolder()
        stateHolder.updateMatrix(info)
        val events = mutableListOf<Pair<SpecialButton, Boolean>>()

        composeRule.setContent {
            ModernTermuxTheme {
                Box(modifier = Modifier.width(412.dp).height(44.dp)) {
                    X11TerminalToolbar(
                        stateHolder = stateHolder,
                        onExtraKeyClick = {},
                        onSpecialButtonStateChanged = { btn, active -> events.add(btn to active) },
                        onSendText = { true },
                        onPageChanged = {},
                        onTextInputFocusChanged = {},
                    )
                }
            }
        }

        val ctrlNode = composeRule.onNodeWithTag("x11_extra_key_CTRL")
        ctrlNode.assertIsNotSelected()
        ctrlNode.assert(hasStateDescription(X11SpecialKeyVisualState.INACTIVE.name))

        ctrlNode.performClick()
        composeRule.waitForIdle()
        ctrlNode.assertIsSelected()
        ctrlNode.assert(hasStateDescription(X11SpecialKeyVisualState.ACTIVE.name))
        assertEquals(listOf(SpecialButton.CTRL to true), events)

        assertEquals(true, stateHolder.readSpecialButton(SpecialButton.CTRL, autoSetInactive = true))
        composeRule.waitForIdle()
        assertEquals(X11SpecialKeyVisualState.INACTIVE, stateHolder.getSpecialButtonState(SpecialButton.CTRL))
        ctrlNode.assertIsNotSelected()

        composeRule.runOnIdle {
            stateHolder.longPressSpecialButton(SpecialButton.META) { btn, active ->
                events.add(btn to active)
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("x11_extra_key_META")
            .assertIsSelected()
            .assert(hasStateDescription(X11SpecialKeyVisualState.LOCKED.name))
        assertEquals(true, stateHolder.readSpecialButton(SpecialButton.META, autoSetInactive = true))
        assertEquals(X11SpecialKeyVisualState.LOCKED, stateHolder.getSpecialButtonState(SpecialButton.META))

        composeRule.onNodeWithTag("x11_extra_key_META").performClick()
        composeRule.waitForIdle()
        assertEquals(X11SpecialKeyVisualState.INACTIVE, stateHolder.getSpecialButtonState(SpecialButton.META))
        assertFalse(stateHolder.readSpecialButton(SpecialButton.META, autoSetInactive = true) == true)
        assertNull(stateHolder.readSpecialButton(SpecialButton.FN, autoSetInactive = true))
        assertEquals(
            listOf(
                SpecialButton.CTRL to true,
                SpecialButton.META to true,
                SpecialButton.META to false,
            ),
            events,
        )
    }

    @Test
    fun lockedAndActiveColorsMatchDesignAndPressFlashOverrides() {
        lateinit var scheme: ColorScheme
        composeRule.setContent {
            ModernTermuxTheme {
                scheme = MaterialTheme.colorScheme
            }
        }
        composeRule.waitForIdle()

        val inactive = resolveX11ExtraKeyColors(false, X11SpecialKeyVisualState.INACTIVE, scheme)
        val active = resolveX11ExtraKeyColors(false, X11SpecialKeyVisualState.ACTIVE, scheme)
        val locked = resolveX11ExtraKeyColors(false, X11SpecialKeyVisualState.LOCKED, scheme)

        assertEquals(Color.Transparent, inactive.containerColor)
        assertEquals(scheme.onSurface, inactive.contentColor)
        assertEquals(scheme.primaryContainer, active.containerColor)
        assertEquals(scheme.primary, active.contentColor)
        assertEquals(active, locked)

        for (state in X11SpecialKeyVisualState.entries) {
            val flashed = resolveX11ExtraKeyColors(true, state, scheme)
            assertEquals(scheme.surfaceContainerHighest, flashed.containerColor)
        }
    }

    @Test
    fun shortTapDispatchesImmediatelyAndReleasesPressFlashCleanly() {
        val stateHolder = X11ToolbarStateHolder()
        stateHolder.updateMatrix(createDefaultInfo())
        val clickedKeys = mutableListOf<String>()

        composeRule.mainClock.autoAdvance = false
        try {
            composeRule.setContent {
                ModernTermuxTheme {
                    Box(modifier = Modifier.width(412.dp).height(75.dp)) {
                        X11TerminalToolbar(
                            stateHolder = stateHolder,
                            onExtraKeyClick = { clickedKeys.add(it.key) },
                            onSpecialButtonStateChanged = { _, _ -> },
                            onSendText = { true },
                            onPageChanged = {},
                            onTextInputFocusChanged = {},
                        )
                    }
                }
            }
            composeRule.mainClock.advanceTimeByFrame()

            val escNode = composeRule.onNodeWithTag("x11_extra_key_ESC")
            escNode.performTouchInput { down(center) }
            composeRule.mainClock.advanceTimeBy(16L)
            escNode.performTouchInput { up() }
            composeRule.mainClock.advanceTimeByFrame()

            assertEquals(listOf("ESC"), clickedKeys)

            composeRule.mainClock.advanceTimeBy(120L)
            composeRule.mainClock.advanceTimeByFrame()
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
    }

    @Test
    fun bottomDockInwardSwipeUpTriggersPopup() {
        verifyInwardPopup(X11ToolbarDockPosition.BOTTOM, Offset(0f, -80f))
    }

    @Test
    fun topDockInwardSwipeDownTriggersPopup() {
        verifyInwardPopup(X11ToolbarDockPosition.TOP, Offset(0f, 80f))
    }

    @Test
    fun leftDockInwardSwipeRightTriggersPopup() {
        verifyInwardPopup(X11ToolbarDockPosition.LEFT, Offset(80f, 0f))
    }

    @Test
    fun rightDockInwardSwipeLeftTriggersPopup() {
        verifyInwardPopup(X11ToolbarDockPosition.RIGHT, Offset(-80f, 0f))
    }

    private fun verifyInwardPopup(
        dockPosition: X11ToolbarDockPosition,
        swipeDelta: Offset,
    ) {
        val popupInfo = ExtraKeysInfo(
            """[[{key: '-', popup: '|'}]]""",
            "default",
            ExtraKeysConstants.CONTROL_CHARS_ALIASES,
        )
        val clicked = mutableListOf<ExtraKeyButton>()
        val isVertical = dockPosition == X11ToolbarDockPosition.LEFT || dockPosition == X11ToolbarDockPosition.RIGHT

        composeRule.setContent {
            ModernTermuxTheme {
                Box(
                    modifier = Modifier
                        .width(if (isVertical) 44.dp else 200.dp)
                        .height(if (isVertical) 200.dp else 60.dp),
                ) {
                    X11ExtraKeysPage(
                        extraKeysInfo = popupInfo,
                        dockPosition = dockPosition,
                        specialButtonStates = emptyMap(),
                        onToggleSpecial = {},
                        onLongPressSpecial = {},
                        onExtraKeyClick = { clicked.add(it) },
                    )
                }
            }
        }

        composeRule.onNodeWithTag("x11_extra_key_hint_-").assertIsDisplayed()
        composeRule.onNodeWithTag("x11_extra_key_-").performTouchInput {
            down(center)
            moveBy(swipeDelta)
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("x11_extra_key_popup_|").assertIsDisplayed()
        composeRule.onNodeWithTag("x11_extra_key_-").performTouchInput { up() }
        composeRule.waitForIdle()
        assertEquals(listOf("|"), clicked.map { it.key })
    }

    @Test
    fun iconKeysExposeAccessibilityDescriptions() {
        val info = ExtraKeysInfo(
            """[['LEFT','RIGHT','UP','DOWN','KEYBOARD','PREFERENCES','ZOOM_IN','ZOOM_OUT','ZOOM_RESET']]""",
            "default",
            ExtraKeysConstants.CONTROL_CHARS_ALIASES,
        )
        composeRule.setContent {
            ModernTermuxTheme {
                Box(modifier = Modifier.width(450.dp).height(44.dp)) {
                    X11ExtraKeysPage(
                        extraKeysInfo = info,
                        dockPosition = X11ToolbarDockPosition.BOTTOM,
                        specialButtonStates = emptyMap(),
                        onToggleSpecial = {},
                        onLongPressSpecial = {},
                        onExtraKeyClick = {},
                    )
                }
            }
        }

        listOf(
            "LEFT",
            "RIGHT",
            "UP",
            "DOWN",
            "KEYBOARD",
            "PREFERENCES",
            "ZOOM_IN",
            "ZOOM_OUT",
            "ZOOM_RESET",
        ).forEach { key ->
            composeRule.onNodeWithTag("x11_extra_key_$key")
                .assertIsDisplayed()
                .assertContentDescriptionEquals(key)
        }
    }

    @Test
    fun textInputPageSendsTextClearsOnSuccessAndHandlesEmptySubmit() {
        val stateHolder = X11ToolbarStateHolder()
        stateHolder.updateMatrix(createDefaultInfo())
        stateHolder.restorePage(X11_TOOLBAR_PAGE_TEXT_INPUT)
        val sentMessages = mutableListOf<String>()
        val pageChanges = mutableListOf<Int>()
        var acceptSend = true

        composeRule.setContent {
            ModernTermuxTheme {
                Box(modifier = Modifier.width(412.dp).height(44.dp)) {
                    X11TerminalToolbar(
                        stateHolder = stateHolder,
                        onExtraKeyClick = {},
                        onSpecialButtonStateChanged = { _, _ -> },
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
        assertTrue(pageChanges.isEmpty())

        val inputNode = composeRule.onNodeWithTag("x11_terminal_toolbar_text_input")
        inputNode.assertIsDisplayed()
        inputNode.performTextInput("xrandr")

        acceptSend = false
        composeRule.onNodeWithTag("x11_terminal_toolbar_send_button").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("xrandr"), sentMessages)
        assertEquals("xrandr", stateHolder.textFieldState.text.toString())

        acceptSend = true
        composeRule.onNodeWithTag("x11_terminal_toolbar_send_button").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("xrandr", "xrandr"), sentMessages)
        assertEquals("", stateHolder.textFieldState.text.toString())

        composeRule.onNodeWithTag("x11_terminal_toolbar_send_button").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("xrandr", "xrandr", ""), sentMessages)
    }

    @Test
    fun verticalDockShowsExtraKeysAndExpandsToHorizontalTextInput() {
        val stateHolder = X11ToolbarStateHolder()
        stateHolder.updateMatrix(createDefaultInfo())
        stateHolder.dockPosition = X11ToolbarDockPosition.LEFT
        stateHolder.currentPage = X11_TOOLBAR_PAGE_EXTRA_KEYS

        composeRule.setContent {
            ModernTermuxTheme {
                val width = if (stateHolder.isExpandedTextInput) 412.dp else 88.dp
                val height = if (stateHolder.isExpandedTextInput) 44.dp else 412.dp
                Box(modifier = Modifier.width(width).height(height)) {
                    X11TerminalToolbar(
                        stateHolder = stateHolder,
                        onExtraKeyClick = {},
                        onSpecialButtonStateChanged = { _, _ -> },
                        onSendText = { true },
                        onPageChanged = {},
                        onTextInputFocusChanged = {},
                    )
                }
            }
        }

        assertTrue(stateHolder.isVerticalDock)
        assertFalse(stateHolder.isExpandedTextInput)
        composeRule.onNodeWithTag("x11_extra_key_ESC").assertIsDisplayed()
        composeRule.onNodeWithTag("x11_extra_key_PREFERENCES").assertIsDisplayed()

        composeRule.runOnIdle {
            stateHolder.restorePage(X11_TOOLBAR_PAGE_TEXT_INPUT)
        }
        composeRule.waitForIdle()

        assertTrue(stateHolder.isExpandedTextInput)
        composeRule.onNodeWithTag("x11_terminal_toolbar_text_input").assertIsDisplayed()
        composeRule.onNodeWithTag("x11_terminal_toolbar_send_button").assertIsDisplayed()
    }

    @Test
    fun releaseAllSpecialButtonsClearsActiveLockedAndFnOnly() {
        val info = ExtraKeysInfo(
            """[['CTRL','ALT','SHIFT','META','FN']]""",
            "default",
            ExtraKeysConstants.CONTROL_CHARS_ALIASES,
        )
        val stateHolder = X11ToolbarStateHolder()
        stateHolder.updateMatrix(info)

        stateHolder.toggleSpecialButton(SpecialButton.CTRL)
        stateHolder.longPressSpecialButton(SpecialButton.ALT)
        stateHolder.longPressSpecialButton(SpecialButton.FN)

        val released = stateHolder.releaseAllSpecialButtons().toSet()
        assertEquals(
            setOf(SpecialButton.CTRL, SpecialButton.ALT, SpecialButton.FN),
            released,
        )
        for (button in listOf(
            SpecialButton.CTRL,
            SpecialButton.ALT,
            SpecialButton.SHIFT,
            SpecialButton.META,
            SpecialButton.FN,
        )) {
            assertEquals(X11SpecialKeyVisualState.INACTIVE, stateHolder.getSpecialButtonState(button))
        }
        assertTrue(stateHolder.releaseAllSpecialButtons().isEmpty())
    }

    @Test
    fun longLabelsRenderInNarrowVerticalDockWithAutoSize() {
        val info = ExtraKeysInfo(
            """[['CTRL','HOME','SHIFT','PGUP','LONGKEY']]""",
            "default",
            ExtraKeysConstants.CONTROL_CHARS_ALIASES,
        )
        composeRule.setContent {
            ModernTermuxTheme {
                Box(modifier = Modifier.width(44.dp).height(240.dp)) {
                    X11ExtraKeysPage(
                        extraKeysInfo = info,
                        dockPosition = X11ToolbarDockPosition.LEFT,
                        specialButtonStates = emptyMap(),
                        onToggleSpecial = {},
                        onLongPressSpecial = {},
                        onExtraKeyClick = {},
                    )
                }
            }
        }

        listOf("CTRL", "HOME", "SHIFT", "PGUP", "LONGKEY").forEach { key ->
            composeRule.onNodeWithTag("x11_extra_key_$key").assertIsDisplayed()
        }
    }

    @Test
    fun resolveBackedPictureRectIntersectsWithToolbarBounds() {
        assertNull(resolveBackedPictureRect(null, 400f, 80f))
        assertNull(resolveBackedPictureRect(AndroidRect(), 400f, 80f))
        assertNull(resolveBackedPictureRect(AndroidRect(0, 0, 100, 50), 0f, 80f))
        assertNull(resolveBackedPictureRect(AndroidRect(0, -100, 400, -10), 400f, 80f))

        assertEquals(
            Rect(40f, 0f, 360f, 80f),
            resolveBackedPictureRect(AndroidRect(40, -50, 360, 120), 400f, 80f),
        )
        assertEquals(
            Rect(0f, 0f, 400f, 80f),
            resolveBackedPictureRect(AndroidRect(-20, -20, 420, 100), 400f, 80f),
        )
    }

    @Test
    fun stateHolderCopiesPictureRectAndClearsWhenEmpty() {
        val stateHolder = X11ToolbarStateHolder()
        assertNull(stateHolder.pictureRect)

        val mutable = AndroidRect(10, 0, 200, 60)
        stateHolder.updatePictureRect(mutable)
        assertEquals(AndroidRect(10, 0, 200, 60), stateHolder.pictureRect)

        mutable.set(0, 0, 500, 500)
        assertEquals(AndroidRect(10, 0, 200, 60), stateHolder.pictureRect)

        stateHolder.updatePictureRect(AndroidRect())
        assertNull(stateHolder.pictureRect)

        stateHolder.updatePictureRect(AndroidRect(0, 0, 120, 40))
        stateHolder.updatePictureRect(null)
        assertNull(stateHolder.pictureRect)
    }

    @Test
    fun translucentToolbarWithPartialAndZeroOpacityRendersCleanly() {
        val stateHolder = X11ToolbarStateHolder()
        stateHolder.updateMatrix(createDefaultInfo())
        stateHolder.toolbarOpacity = 0.5f
        stateHolder.updatePictureRect(AndroidRect(60, 0, 340, 75))

        composeRule.setContent {
            ModernTermuxTheme {
                Box(modifier = Modifier.width(412.dp).height(75.dp)) {
                    X11TerminalToolbar(
                        stateHolder = stateHolder,
                        onExtraKeyClick = {},
                        onSpecialButtonStateChanged = { _, _ -> },
                        onSendText = { true },
                        onPageChanged = {},
                        onTextInputFocusChanged = {},
                    )
                }
            }
        }

        composeRule.onNodeWithTag("x11_terminal_toolbar_root").assertIsDisplayed()
        composeRule.onNodeWithTag("x11_extra_key_ESC").assertIsDisplayed()

        composeRule.runOnIdle {
            stateHolder.toolbarOpacity = 0f
            stateHolder.updatePictureRect(AndroidRect(0, 0, 200, 75))
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("x11_extra_key_ESC").assertIsDisplayed()
    }
}
