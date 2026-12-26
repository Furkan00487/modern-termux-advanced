package com.termux.app.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.termux.ui.theme.ModernTermuxTheme
import com.termux.x11.R
import com.termux.x11.input.InputStub
import com.termux.x11.ui.X11OverlayControls
import com.termux.x11.ui.X11OverlayStateHolder
import com.termux.x11.ui.X11StylusButtonMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], qualifiers = "w412dp-h915dp-mdpi", application = Application::class)
class X11OverlayControlsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun stylusOverlayRightClickSurvivesCollapseAndExpand() {
        val stateHolder = X11OverlayStateHolder().apply {
            stylusVisible = true
            stylusExpanded = true
            updateVisibleBounds(0f, 0f, 360f, 640f, 0)
        }
        val modes = mutableListOf<Int>()

        composeRule.setContent {
            ModernTermuxTheme {
                Box(modifier = Modifier.size(360.dp, 640.dp)) {
                    X11OverlayControls(
                        stateHolder = stateHolder,
                        onStylusModeChanged = { modes.add(it) },
                        onMouseButtonEvent = { _, _ -> },
                        onToggleKeyboardVisibility = {},
                        onSaveFloatingKeyboardRatio = { _, _ -> },
                    )
                }
            }
        }

        composeRule.onNodeWithTag("x11_stylus_right_button").performClick()
        composeRule.waitForIdle()
        assertEquals(X11StylusButtonMode.RIGHT, stateHolder.stylusMode)
        assertEquals(listOf(4), modes)

        composeRule.onNodeWithTag("x11_stylus_toggle_button")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Selected))
            .performClick()
        composeRule.waitForIdle()
        assertFalse(stateHolder.stylusExpanded)
        composeRule.onNodeWithTag("x11_stylus_toggle_button").assertTextEquals("R")

        composeRule.onNodeWithTag("x11_stylus_toggle_button").performClick()
        composeRule.waitForIdle()
        assertTrue(stateHolder.stylusExpanded)
        composeRule.onNodeWithTag("x11_stylus_right_button").assertIsSelected()
        assertEquals(listOf(4, 4), modes)
    }

    @Test
    fun stylusOverlayEmitsExpectedBitmaskForEachButton() {
        val stateHolder = X11OverlayStateHolder().apply {
            stylusVisible = true
            stylusExpanded = true
            updateVisibleBounds(0f, 0f, 360f, 640f, 0)
        }
        val received = mutableListOf<Int>()

        composeRule.setContent {
            ModernTermuxTheme {
                Box(modifier = Modifier.size(360.dp, 640.dp)) {
                    X11OverlayControls(
                        stateHolder = stateHolder,
                        onStylusModeChanged = { received.add(it) },
                        onMouseButtonEvent = { _, _ -> },
                        onToggleKeyboardVisibility = {},
                        onSaveFloatingKeyboardRatio = { _, _ -> },
                    )
                }
            }
        }

        composeRule.onNodeWithTag("x11_stylus_left_button").performClick()
        composeRule.onNodeWithTag("x11_stylus_middle_button").performClick()
        composeRule.onNodeWithTag("x11_stylus_right_button").performClick()
        composeRule.waitForIdle()

        assertEquals(listOf(1, 2, 4), received)
    }

    @Test
    fun mouseOverlaySendsDownAndUpEventsForEachButton() {
        val stateHolder = X11OverlayStateHolder().apply {
            mouseVisible = true
            updateVisibleBounds(0f, 0f, 360f, 640f, 0)
        }
        val events = mutableListOf<Pair<Int, Boolean>>()

        composeRule.setContent {
            ModernTermuxTheme {
                Box(modifier = Modifier.size(360.dp, 640.dp)) {
                    X11OverlayControls(
                        stateHolder = stateHolder,
                        onStylusModeChanged = {},
                        onMouseButtonEvent = { button, pressed -> events.add(button to pressed) },
                        onToggleKeyboardVisibility = {},
                        onSaveFloatingKeyboardRatio = { _, _ -> },
                    )
                }
            }
        }

        composeRule.onNodeWithTag("x11_mouse_left_button").performTouchInput {
            down(center)
            up()
        }
        composeRule.onNodeWithTag("x11_mouse_middle_button").performTouchInput {
            down(center)
            up()
        }
        composeRule.onNodeWithTag("x11_mouse_right_button").performTouchInput {
            down(center)
            up()
        }
        composeRule.waitForIdle()

        assertEquals(
            listOf(
                InputStub.BUTTON_LEFT to true,
                InputStub.BUTTON_LEFT to false,
                InputStub.BUTTON_MIDDLE to true,
                InputStub.BUTTON_MIDDLE to false,
                InputStub.BUTTON_RIGHT to true,
                InputStub.BUTTON_RIGHT to false,
            ),
            events,
        )
    }

    @Test
    fun mouseOverlayPositionButtonRotatesOrientationOnTap() {
        val context = RuntimeEnvironment.getApplication()
        val stateHolder = X11OverlayStateHolder().apply {
            mouseVisible = true
            updateVisibleBounds(0f, 0f, 360f, 640f, 0)
        }

        composeRule.setContent {
            ModernTermuxTheme {
                Box(modifier = Modifier.size(360.dp, 640.dp)) {
                    X11OverlayControls(
                        stateHolder = stateHolder,
                        onStylusModeChanged = {},
                        onMouseButtonEvent = { _, _ -> },
                        onToggleKeyboardVisibility = {},
                        onSaveFloatingKeyboardRatio = { _, _ -> },
                    )
                }
            }
        }

        composeRule.onNodeWithTag("x11_mouse_position_button")
            .assertIsDisplayed()
            .assertContentDescriptionEquals(context.getString(R.string.lorie_mouse_buttons_move_rotate_description))
            .performClick()
        composeRule.waitForIdle()
        assertTrue(stateHolder.mouseVertical)

        composeRule.onNodeWithTag("x11_mouse_position_button").performClick()
        composeRule.waitForIdle()
        assertFalse(stateHolder.mouseVertical)
    }

    @Test
    fun floatingKeyboardTogglesOnTapAndSavesRatioAfterDrag() {
        val context = RuntimeEnvironment.getApplication()
        val stateHolder = X11OverlayStateHolder().apply {
            floatingKeyboardVisible = true
            updateVisibleBounds(0f, 0f, 360f, 640f, 0)
        }
        var toggleCount = 0
        var savedRatio: Pair<Float, Float>? = null

        composeRule.setContent {
            ModernTermuxTheme {
                Box(modifier = Modifier.size(360.dp, 640.dp)) {
                    X11OverlayControls(
                        stateHolder = stateHolder,
                        onStylusModeChanged = {},
                        onMouseButtonEvent = { _, _ -> },
                        onToggleKeyboardVisibility = { toggleCount++ },
                        onSaveFloatingKeyboardRatio = { rx, ry -> savedRatio = rx to ry },
                    )
                }
            }
        }

        composeRule.onNodeWithTag("x11_floating_keyboard_button")
            .assertIsDisplayed()
            .assertContentDescriptionEquals(context.getString(R.string.lorie_floating_keyboard_content_description))
            .performClick()
        composeRule.waitForIdle()
        assertEquals(1, toggleCount)

        composeRule.onNodeWithTag("x11_floating_keyboard_button").performTouchInput {
            swipe(start = center, end = center + Offset(-120f, -180f), durationMillis = 150L)
        }
        composeRule.waitForIdle()

        assertFalse(stateHolder.floatingKeyboardDragging)
        assertNotNull(savedRatio)
        val (rx, ry) = savedRatio!!
        assertTrue(rx in 0f..1f)
        assertTrue(ry in 0f..1f)
    }

    @Test
    fun stateHolderClampsOffsetsAndRestoresFloatingKeyboardRatio() {
        val stateHolder = X11OverlayStateHolder()
        stateHolder.setFloatingKeyboardRatios(0.5f, 0.25f)
        stateHolder.setFloatingKeyboardSizeAndClamp(IntSize(100, 100), 16f)
        stateHolder.setMouseSizeAndClamp(IntSize(200, 100))
        stateHolder.setStylusSizeAndClamp(IntSize(140, 40))

        stateHolder.updateVisibleBounds(0f, 0f, 1000f, 1000f, 0)
        assertEquals(450f, stateHolder.floatingKeyboardOffset.x, 0.5f)
        assertEquals(225f, stateHolder.floatingKeyboardOffset.y, 0.5f)

        stateHolder.stylusOffset = Offset(2000f, 2000f)
        stateHolder.moveMouseBy(Offset(2000f, 2000f))
        stateHolder.updateVisibleBounds(10f, 20f, 500f, 600f, 0)

        assertEquals(360f, stateHolder.stylusOffset.x, 0.5f)
        assertEquals(560f, stateHolder.stylusOffset.y, 0.5f)
        assertEquals(300f, stateHolder.mouseOffset.x, 0.5f)
        assertEquals(500f, stateHolder.mouseOffset.y, 0.5f)
    }

    @Test
    fun mouseOverlayRecentersUntilUserDrags() {
        val stateHolder = X11OverlayStateHolder().apply {
            mouseVisible = true
            setMouseSizeAndClamp(IntSize(200, 100))
            updateVisibleBounds(0f, 0f, 1000f, 800f, 0)
        }
        assertEquals(Offset(400f, 700f), stateHolder.mouseOffset)

        // Rotation before any drag keeps the overlay bottom-centered.
        stateHolder.updateVisibleBounds(0f, 0f, 1600f, 900f, 0)
        assertEquals(Offset(700f, 800f), stateHolder.mouseOffset)

        // Once moved by the user, bounds updates clamp instead of recentering.
        stateHolder.moveMouseBy(Offset(-300f, -200f))
        assertEquals(Offset(400f, 600f), stateHolder.mouseOffset)

        stateHolder.updateVisibleBounds(0f, 0f, 1000f, 800f, 0)
        assertEquals(Offset(400f, 600f), stateHolder.mouseOffset)
    }

    @Test
    fun floatingKeyboardDoesNotToggleWhenCancelledOrRemovedWhilePressed() {
        val stateHolder = X11OverlayStateHolder().apply {
            floatingKeyboardVisible = true
            updateVisibleBounds(0f, 0f, 360f, 640f, 0)
        }
        var toggleCount = 0

        composeRule.setContent {
            ModernTermuxTheme {
                Box(modifier = Modifier.size(360.dp, 640.dp)) {
                    X11OverlayControls(
                        stateHolder = stateHolder,
                        onStylusModeChanged = {},
                        onMouseButtonEvent = { _, _ -> },
                        onToggleKeyboardVisibility = { toggleCount++ },
                        onSaveFloatingKeyboardRatio = { _, _ -> },
                    )
                }
            }
        }

        // System gesture / ACTION_CANCEL must not toggle.
        composeRule.onNodeWithTag("x11_floating_keyboard_button").performTouchInput {
            down(center)
            cancel()
        }
        composeRule.waitForIdle()
        assertEquals(0, toggleCount)

        // Removing the button from composition while pressed must not toggle.
        composeRule.onNodeWithTag("x11_floating_keyboard_button").performTouchInput {
            down(center)
        }
        composeRule.runOnIdle {
            stateHolder.floatingKeyboardVisible = false
        }
        composeRule.waitForIdle()
        assertEquals(0, toggleCount)
    }

    @Test
    fun overlayControlsOmitChildrenWhenHidden() {
        val stateHolder = X11OverlayStateHolder()

        composeRule.setContent {
            ModernTermuxTheme {
                X11OverlayControls(
                    stateHolder = stateHolder,
                    onStylusModeChanged = {},
                    onMouseButtonEvent = { _, _ -> },
                    onToggleKeyboardVisibility = {},
                    onSaveFloatingKeyboardRatio = { _, _ -> },
                )
            }
        }

        composeRule.onNodeWithTag("x11_overlay_root").assertExists()
        composeRule.onNodeWithTag("x11_stylus_overlay").assertDoesNotExist()
        composeRule.onNodeWithTag("x11_mouse_overlay").assertDoesNotExist()
        composeRule.onNodeWithTag("x11_floating_keyboard_button").assertDoesNotExist()
    }

    @Test
    fun stateHolderHitTestsOnlyVisibleOverlayBounds() {
        val stateHolder = X11OverlayStateHolder().apply {
            updateVisibleBounds(0f, 0f, 1000f, 1000f, 0)
            stylusVisible = true
            stylusOffset = Offset(20f, 30f)
            setStylusSizeAndClamp(IntSize(140, 40))
            mouseVisible = false
            setMouseSizeAndClamp(IntSize(200, 100))
            floatingKeyboardVisible = true
            setFloatingKeyboardSizeAndClamp(IntSize(48, 48), 16f)
        }

        assertTrue(stateHolder.isPointInsideOverlay(50f, 50f))
        assertFalse(stateHolder.isPointInsideOverlay(500f, 500f))

        val kbd = stateHolder.floatingKeyboardOffset
        assertTrue(stateHolder.isPointInsideOverlay(kbd.x + 24f, kbd.y + 24f))

        val mouse = stateHolder.mouseOffset
        assertFalse(stateHolder.isPointInsideOverlay(mouse.x + 50f, mouse.y + 50f))

        stateHolder.inPictureInPictureMode = true
        assertFalse(stateHolder.isPointInsideOverlay(50f, 50f))
        assertFalse(stateHolder.isPointInsideOverlay(kbd.x + 24f, kbd.y + 24f))
    }
}
