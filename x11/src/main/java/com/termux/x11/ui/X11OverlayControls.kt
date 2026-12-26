package com.termux.x11.ui

import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewConfiguration
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.termux.ui.theme.ModernTermuxTheme
import com.termux.x11.MainActivity
import com.termux.x11.R
import com.termux.x11.input.InputStub
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val STYLUS_UNSELECTED_ALPHA = 0.66f
private const val STYLUS_SELECTED_ALPHA = 1.0f
private const val MOUSE_OVERLAY_ALPHA = 0.88f
private const val FLOATING_KEYBOARD_ALPHA = 0.96f
private const val MIN_PRESS_HOLD_MS = 80L
private const val FALLBACK_LONG_PRESS_MS = 400L

private val STYLUS_BUTTON_SIZE = 34.dp
private val MOUSE_LONG_SIDE = 96.dp
private val MOUSE_SHORT_SIDE = 48.dp
private val MOUSE_HANDLE_SIZE = 40.dp
private val FLOATING_KBD_SIZE = 48.dp
private val FLOATING_KBD_MARGIN = 16.dp
private val OVERLAY_CONNECTED_GAP = ButtonGroupDefaults.ConnectedSpaceBetween
private val OVERLAY_OUTER_CORNER = 14.dp
private val OVERLAY_INNER_CORNER = 5.dp
private val OVERLAY_PRESSED_CORNER = 8.dp
private val FLOATING_KBD_REST_CORNER = 24.dp
private val FLOATING_KBD_PRESSED_CORNER = 12.dp

/**
 * Simulated mouse button mask sent by stylus clicks.
 * Matches [com.termux.x11.input.TouchInputHandler.mStylusInputHelperMode].
 */
enum class X11StylusButtonMode(
    @JvmField val mask: Int,
    @JvmField val shortLabel: String,
) {
    LEFT(1, "L"),
    MIDDLE(2, "M"),
    RIGHT(4, "R"),
    ;

    companion object {
        @JvmStatic
        fun fromMask(mask: Int): X11StylusButtonMode = entries.firstOrNull { it.mask == mask } ?: LEFT
    }
}

/**
 * Snapshot-backed state holder for the Compose X11 overlay controls.
 */
class X11OverlayStateHolder {
    var stylusVisible by mutableStateOf(false)
    var stylusExpanded by mutableStateOf(true)
    var stylusMode by mutableStateOf(X11StylusButtonMode.LEFT)
    var stylusOffset by mutableStateOf(Offset.Zero)
    internal var stylusSize by mutableStateOf(IntSize.Zero)

    var mouseVisible by mutableStateOf(false)
    var mouseVertical by mutableStateOf(false)
    var mouseOffset by mutableStateOf(Offset.Zero)
    internal var mouseSize by mutableStateOf(IntSize.Zero)
    private var mousePositioned by mutableStateOf(false)

    var floatingKeyboardVisible by mutableStateOf(false)
    var floatingKeyboardOffset by mutableStateOf(Offset.Zero)
    var floatingKeyboardDragging by mutableStateOf(false)
    var floatingKeyboardRatioX by mutableFloatStateOf(-1f)
    var floatingKeyboardRatioY by mutableFloatStateOf(-1f)
    internal var floatingKeyboardSize by mutableStateOf(IntSize.Zero)
    private var floatingKeyboardDefaultMarginPx by mutableFloatStateOf(0f)

    var inPictureInPictureMode by mutableStateOf(false)
    var visibleBounds by mutableStateOf(Rect.Zero)
        private set
    private var restingBottomPx by mutableFloatStateOf(0f)
    private var imeHeightPx by mutableIntStateOf(0)

    fun setFloatingKeyboardRatios(ratioX: Float, ratioY: Float) {
        floatingKeyboardRatioX = ratioX
        floatingKeyboardRatioY = ratioY
    }

    fun resetRestingBottom() {
        restingBottomPx = 0f
    }

    fun resetStylusState() {
        stylusMode = X11StylusButtonMode.LEFT
        stylusExpanded = true
    }

    fun toggleStylusExpanded() {
        stylusExpanded = !stylusExpanded
        if (stylusExpanded) {
            clampStylusOffset()
        }
    }

    fun toggleMouseOrientation() {
        mouseVertical = !mouseVertical
        clampMouseOffset()
    }

    fun updateVisibleBounds(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        imeHeight: Int,
    ) {
        val bounds = Rect(left, top, right, bottom)
        visibleBounds = bounds
        imeHeightPx = imeHeight
        if (imeHeight == 0) {
            restingBottomPx = bottom
        }
        clampStylusOffset()
        applyMousePosition()
        applyFloatingKeyboardPosition()
    }

    fun setStylusSizeAndClamp(size: IntSize) {
        if (stylusSize == size) return
        stylusSize = size
        clampStylusOffset()
    }

    fun setMouseSizeAndClamp(size: IntSize) {
        if (mouseSize == size) return
        mouseSize = size
        applyMousePosition()
    }

    fun setFloatingKeyboardSizeAndClamp(size: IntSize, marginPx: Float) {
        val changed = floatingKeyboardSize != size || floatingKeyboardDefaultMarginPx != marginPx
        if (!changed) return
        floatingKeyboardSize = size
        floatingKeyboardDefaultMarginPx = marginPx
        applyFloatingKeyboardPosition()
    }

    internal fun moveStylusBy(delta: Offset) {
        stylusOffset = clampOffset(stylusOffset + delta, stylusSize)
    }

    fun moveMouseBy(delta: Offset) {
        mousePositioned = true
        mouseOffset = clampOffset(mouseOffset + delta, mouseSize)
    }

    internal fun moveFloatingKeyboardBy(delta: Offset) {
        floatingKeyboardOffset = clampOffset(floatingKeyboardOffset + delta, floatingKeyboardSize)
    }

    internal fun computeFloatingKeyboardRatios(): Pair<Float, Float>? {
        if (visibleBounds.isEmpty || floatingKeyboardSize.width <= 0 || floatingKeyboardSize.height <= 0) {
            return null
        }
        val restingBottom = resolveRestingBottom()
        val maxX = (visibleBounds.right - floatingKeyboardSize.width).coerceAtLeast(visibleBounds.left)
        val maxY = (restingBottom - floatingKeyboardSize.height).coerceAtLeast(visibleBounds.top)
        val ratioX = MainActivity.computeNormalizedRatio(floatingKeyboardOffset.x, visibleBounds.left, maxX)
        val ratioY = MainActivity.computeNormalizedRatio(floatingKeyboardOffset.y, visibleBounds.top, maxY)
        floatingKeyboardRatioX = ratioX
        floatingKeyboardRatioY = ratioY
        return ratioX to ratioY
    }

    fun clampStylusOffset() {
        stylusOffset = clampOffset(stylusOffset, stylusSize)
    }

    fun clampMouseOffset() {
        mouseOffset = clampOffset(mouseOffset, mouseSize)
    }

    fun isPointInsideOverlay(x: Float, y: Float): Boolean {
        if (inPictureInPictureMode) return false
        return (stylusVisible && containsPoint(stylusOffset, stylusSize, x, y)) ||
            (mouseVisible && containsPoint(mouseOffset, mouseSize, x, y)) ||
            (floatingKeyboardVisible && containsPoint(floatingKeyboardOffset, floatingKeyboardSize, x, y))
    }

    private fun containsPoint(offset: Offset, size: IntSize, x: Float, y: Float): Boolean = size.width > 0 &&
        size.height > 0 &&
        x >= offset.x &&
        x <= offset.x + size.width &&
        y >= offset.y &&
        y <= offset.y + size.height

    private fun applyMousePosition() {
        if (visibleBounds.isEmpty || mouseSize.width <= 0 || mouseSize.height <= 0) return
        if (!mousePositioned) {
            val defaultX = (visibleBounds.left + visibleBounds.right - mouseSize.width) / 2f
            val defaultY = visibleBounds.bottom - mouseSize.height
            mouseOffset = clampOffset(Offset(defaultX, defaultY), mouseSize)
        } else {
            clampMouseOffset()
        }
    }

    private fun applyFloatingKeyboardPosition() {
        if (visibleBounds.isEmpty || floatingKeyboardSize.width <= 0 || floatingKeyboardSize.height <= 0) return
        val clampMaxX = (visibleBounds.right - floatingKeyboardSize.width).coerceAtLeast(visibleBounds.left)
        val clampMaxY = (visibleBounds.bottom - floatingKeyboardSize.height).coerceAtLeast(visibleBounds.top)
        val restingBottom = resolveRestingBottom()
        val restMaxY = (restingBottom - floatingKeyboardSize.height).coerceAtLeast(visibleBounds.top)

        val hasSavedRatio = floatingKeyboardRatioX >= 0f && floatingKeyboardRatioY >= 0f
        val baseX = if (!floatingKeyboardDragging && !hasSavedRatio) {
            visibleBounds.right - floatingKeyboardSize.width - floatingKeyboardDefaultMarginPx
        } else {
            floatingKeyboardOffset.x
        }
        val baseY = if (!floatingKeyboardDragging && !hasSavedRatio) {
            restingBottom - floatingKeyboardSize.height - floatingKeyboardDefaultMarginPx
        } else {
            floatingKeyboardOffset.y
        }

        val resolved = MainActivity.resolveFloatingKeyboardPosition(
            floatingKeyboardDragging,
            baseX,
            baseY,
            floatingKeyboardRatioX,
            floatingKeyboardRatioY,
            visibleBounds.left,
            clampMaxX,
            visibleBounds.top,
            restMaxY,
            clampMaxY,
        )
        floatingKeyboardOffset = Offset(resolved.x, resolved.y)
    }

    private fun resolveRestingBottom(): Float = if (imeHeightPx == 0 || restingBottomPx <= visibleBounds.top) {
        visibleBounds.bottom
    } else {
        restingBottomPx
    }

    private fun clampOffset(offset: Offset, size: IntSize): Offset {
        if (visibleBounds.isEmpty) return offset
        val maxX = (visibleBounds.right - size.width).coerceAtLeast(visibleBounds.left)
        val maxY = (visibleBounds.bottom - size.height).coerceAtLeast(visibleBounds.top)
        return Offset(
            x = offset.x.coerceIn(visibleBounds.left, maxX),
            y = offset.y.coerceIn(visibleBounds.top, maxY),
        )
    }
}

interface X11OverlayCallbacks {
    fun onStylusModeChanged(mask: Int)
    fun onMouseButtonEvent(button: Int, pressed: Boolean)
    fun onToggleKeyboardVisibility()
    fun onSaveFloatingKeyboardRatio(ratioX: Float, ratioY: Float)
}

object X11OverlayHost {
    @JvmStatic
    fun bind(
        composeView: ComposeView,
        stateHolder: X11OverlayStateHolder,
        callbacks: X11OverlayCallbacks,
    ) {
        composeView.setViewCompositionStrategy(
            ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed,
        )
        composeView.setContent {
            ModernTermuxTheme {
                X11OverlayControls(
                    stateHolder = stateHolder,
                    onStylusModeChanged = callbacks::onStylusModeChanged,
                    onMouseButtonEvent = callbacks::onMouseButtonEvent,
                    onToggleKeyboardVisibility = callbacks::onToggleKeyboardVisibility,
                    onSaveFloatingKeyboardRatio = callbacks::onSaveFloatingKeyboardRatio,
                )
            }
        }
    }
}

@Composable
fun X11OverlayControls(
    stateHolder: X11OverlayStateHolder,
    onStylusModeChanged: (Int) -> Unit,
    onMouseButtonEvent: (Int, Boolean) -> Unit,
    onToggleKeyboardVisibility: () -> Unit,
    onSaveFloatingKeyboardRatio: (Float, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val hostView = LocalView.current
    val density = LocalDensity.current
    val floatingKbdMarginPx = remember(density) { with(density) { FLOATING_KBD_MARGIN.toPx() } }

    // Keep physical L/M/R button order strictly LTR regardless of system locale.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .testTag("x11_overlay_root"),
        ) {
            if (stateHolder.stylusVisible) {
                X11StylusAuxOverlay(
                    expanded = stateHolder.stylusExpanded,
                    selectedMode = stateHolder.stylusMode,
                    inPipMode = stateHolder.inPictureInPictureMode,
                    hostView = hostView,
                    onToggleExpanded = {
                        stateHolder.toggleStylusExpanded()
                        if (stateHolder.stylusExpanded) {
                            onStylusModeChanged(stateHolder.stylusMode.mask)
                        }
                    },
                    onSelectMode = { mode ->
                        stateHolder.stylusMode = mode
                        onStylusModeChanged(mode.mask)
                    },
                    onDragDelta = stateHolder::moveStylusBy,
                    onSizeMeasured = stateHolder::setStylusSizeAndClamp,
                    modifier = Modifier.offset {
                        IntOffset(
                            stateHolder.stylusOffset.x.roundToInt(),
                            stateHolder.stylusOffset.y.roundToInt(),
                        )
                    },
                )
            }

            if (stateHolder.mouseVisible) {
                X11MouseAuxOverlay(
                    vertical = stateHolder.mouseVertical,
                    inPipMode = stateHolder.inPictureInPictureMode,
                    hostView = hostView,
                    onMouseButtonEvent = onMouseButtonEvent,
                    onToggleOrientation = stateHolder::toggleMouseOrientation,
                    onDragDelta = stateHolder::moveMouseBy,
                    onSizeMeasured = stateHolder::setMouseSizeAndClamp,
                    modifier = Modifier.offset {
                        IntOffset(
                            stateHolder.mouseOffset.x.roundToInt(),
                            stateHolder.mouseOffset.y.roundToInt(),
                        )
                    },
                )
            }

            if (stateHolder.floatingKeyboardVisible) {
                X11FloatingKeyboardOverlay(
                    inPipMode = stateHolder.inPictureInPictureMode,
                    hostView = hostView,
                    onToggleKeyboard = onToggleKeyboardVisibility,
                    onDragStart = { stateHolder.floatingKeyboardDragging = true },
                    onDragDelta = stateHolder::moveFloatingKeyboardBy,
                    onDragEnd = {
                        stateHolder.computeFloatingKeyboardRatios()?.let { (rx, ry) ->
                            onSaveFloatingKeyboardRatio(rx, ry)
                        }
                        stateHolder.floatingKeyboardDragging = false
                    },
                    onSizeMeasured = { size ->
                        stateHolder.setFloatingKeyboardSizeAndClamp(size, floatingKbdMarginPx)
                    },
                    modifier = Modifier.offset {
                        IntOffset(
                            stateHolder.floatingKeyboardOffset.x.roundToInt(),
                            stateHolder.floatingKeyboardOffset.y.roundToInt(),
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun X11StylusAuxOverlay(
    expanded: Boolean,
    selectedMode: X11StylusButtonMode,
    inPipMode: Boolean,
    hostView: View,
    onToggleExpanded: () -> Unit,
    onSelectMode: (X11StylusButtonMode) -> Unit,
    onDragDelta: (Offset) -> Unit,
    onSizeMeasured: (IntSize) -> Unit,
    modifier: Modifier = Modifier,
) {
    val toggleDescription = stringResource(R.string.lorie_stylus_toggle_description)
    val leftDescription = stringResource(R.string.lorie_mouse_left_click)
    val middleDescription = stringResource(R.string.lorie_mouse_middle_click)
    val rightDescription = stringResource(R.string.lorie_mouse_right_click)
    val longPressTimeoutMs = remember {
        val timeout = ViewConfiguration.getLongPressTimeout().toLong()
        if (timeout in 200L..3000L) timeout else FALLBACK_LONG_PRESS_MS
    }

    val latestOnToggle by rememberUpdatedState(onToggleExpanded)
    val latestOnSelectMode by rememberUpdatedState(onSelectMode)
    val latestOnDragDelta by rememberUpdatedState(onDragDelta)

    Row(
        horizontalArrangement = Arrangement.spacedBy(OVERLAY_CONNECTED_GAP),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .onSizeChanged(onSizeMeasured)
            .graphicsLayer { alpha = if (inPipMode) 0f else 1f }
            .testTag("x11_stylus_overlay"),
    ) {
        val toggleShape = if (expanded) {
            connectedHorizontalShape(index = 0, lastIndex = 3)
        } else {
            RoundedCornerShape(OVERLAY_OUTER_CORNER)
        }

        X11OverlayCompactButton(
            label = if (expanded) "X" else selectedMode.shortLabel,
            contentDescription = toggleDescription,
            selected = null,
            accentText = true,
            shape = toggleShape,
            alpha = STYLUS_UNSELECTED_ALPHA,
            testTag = "x11_stylus_toggle_button",
            onClickSemantics = {
                performOverlayHaptic(hostView)
                latestOnToggle()
            },
            pointerModifier = Modifier.pointerInput(longPressTimeoutMs) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = true, pass = PointerEventPass.Main)
                    val pointerId = down.id
                    var cancelled = false
                    val completedUp = withTimeoutOrNull(longPressTimeoutMs) {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == pointerId }
                            if (change == null) {
                                cancelled = true
                                return@withTimeoutOrNull false
                            }
                            if (!change.pressed) {
                                if (change.changedToUp()) {
                                    change.consume()
                                    return@withTimeoutOrNull true
                                }
                                cancelled = true
                                return@withTimeoutOrNull false
                            }
                            if (change.isConsumed) {
                                cancelled = true
                                return@withTimeoutOrNull false
                            }
                            change.consume()
                        }
                    }
                    if (completedUp == true) {
                        performOverlayHaptic(hostView)
                        latestOnToggle()
                    } else if (!cancelled) {
                        performOverlayHaptic(hostView)
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                            if (!change.pressed) break
                            val delta = change.positionChange()
                            if (delta != Offset.Zero) {
                                latestOnDragDelta(delta)
                            }
                            change.consume()
                        }
                    }
                }
            },
        )

        if (expanded) {
            val modes = X11StylusButtonMode.entries
            modes.forEachIndexed { index, mode ->
                val isSelected = mode == selectedMode
                val description = when (mode) {
                    X11StylusButtonMode.LEFT -> leftDescription
                    X11StylusButtonMode.MIDDLE -> middleDescription
                    X11StylusButtonMode.RIGHT -> rightDescription
                }
                val tag = when (mode) {
                    X11StylusButtonMode.LEFT -> "x11_stylus_left_button"
                    X11StylusButtonMode.MIDDLE -> "x11_stylus_middle_button"
                    X11StylusButtonMode.RIGHT -> "x11_stylus_right_button"
                }
                X11OverlayCompactButton(
                    label = mode.shortLabel,
                    contentDescription = description,
                    selected = isSelected,
                    accentText = false,
                    shape = connectedHorizontalShape(index = index + 1, lastIndex = 3),
                    alpha = if (isSelected) STYLUS_SELECTED_ALPHA else STYLUS_UNSELECTED_ALPHA,
                    testTag = tag,
                    onClickSemantics = {
                        performOverlayHaptic(hostView)
                        latestOnSelectMode(mode)
                    },
                    pointerModifier = Modifier.pointerInput(mode) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Main)
                            val pointerId = down.id
                            down.consume()
                            var released = false
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                if (!change.pressed) {
                                    if (change.changedToUp()) {
                                        change.consume()
                                        released = true
                                    }
                                    break
                                }
                                if (change.isConsumed) break
                                change.consume()
                            }
                            if (released) {
                                performOverlayHaptic(hostView)
                                latestOnSelectMode(mode)
                            }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun X11OverlayCompactButton(
    label: String,
    contentDescription: String,
    selected: Boolean?,
    accentText: Boolean,
    shape: Shape,
    alpha: Float,
    testTag: String,
    onClickSemantics: () -> Unit,
    pointerModifier: Modifier,
) {
    val isSelected = selected == true
    val colorScheme = MaterialTheme.colorScheme
    val motionScheme = MaterialTheme.motionScheme
    val targetContainer = if (isSelected) {
        colorScheme.primaryContainer.copy(alpha = 0.94f)
    } else {
        colorScheme.surfaceContainer.copy(alpha = 0.84f)
    }
    val targetContent = when {
        isSelected -> colorScheme.primary
        accentText -> colorScheme.primary
        else -> colorScheme.onSurface
    }
    val targetBorder = if (isSelected) {
        colorScheme.primary
    } else {
        colorScheme.outline.copy(alpha = 0.8f)
    }

    val containerColor by animateColorAsState(
        targetValue = targetContainer,
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "x11_stylus_bg",
    )
    val contentColor by animateColorAsState(
        targetValue = targetContent,
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "x11_stylus_fg",
    )
    val borderColor by animateColorAsState(
        targetValue = targetBorder,
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "x11_stylus_border",
    )
    val animatedAlpha by animateFloatAsState(
        targetValue = alpha,
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "x11_stylus_alpha",
    )

    Surface(
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor),
        modifier = Modifier
            .size(STYLUS_BUTTON_SIZE)
            .graphicsLayer { this.alpha = animatedAlpha }
            .then(pointerModifier)
            .semantics(mergeDescendants = true) {
                role = if (selected != null) Role.RadioButton else Role.Button
                if (selected != null) {
                    this.selected = selected
                }
                this.contentDescription = contentDescription
                onClick {
                    onClickSemantics()
                    true
                }
            }
            .testTag(testTag),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun X11MouseAuxOverlay(
    vertical: Boolean,
    inPipMode: Boolean,
    hostView: View,
    onMouseButtonEvent: (Int, Boolean) -> Unit,
    onToggleOrientation: () -> Unit,
    onDragDelta: (Offset) -> Unit,
    onSizeMeasured: (IntSize) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val motionScheme = MaterialTheme.motionScheme
    val scope = rememberCoroutineScope()
    val moveRotateDescription = stringResource(R.string.lorie_mouse_buttons_move_rotate_description)
    val leftDescription = stringResource(R.string.lorie_mouse_left_click)
    val middleDescription = stringResource(R.string.lorie_mouse_middle_click)
    val rightDescription = stringResource(R.string.lorie_mouse_right_click)
    val latestOnToggleOrientation by rememberUpdatedState(onToggleOrientation)
    val latestOnDragDelta by rememberUpdatedState(onDragDelta)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .onSizeChanged(onSizeMeasured)
            .graphicsLayer { alpha = if (inPipMode) 0f else MOUSE_OVERLAY_ALPHA }
            .testTag("x11_mouse_overlay"),
    ) {
        if (vertical) {
            Column(
                verticalArrangement = Arrangement.spacedBy(OVERLAY_CONNECTED_GAP),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                X11MouseClickButton(
                    label = "L",
                    contentDescription = leftDescription,
                    button = InputStub.BUTTON_LEFT,
                    width = MOUSE_SHORT_SIDE,
                    height = MOUSE_LONG_SIDE,
                    shape = connectedVerticalShape(0, 2),
                    hostView = hostView,
                    testTag = "x11_mouse_left_button",
                    onMouseButtonEvent = onMouseButtonEvent,
                )
                X11MouseClickButton(
                    label = "M",
                    contentDescription = middleDescription,
                    button = InputStub.BUTTON_MIDDLE,
                    width = MOUSE_SHORT_SIDE,
                    height = MOUSE_SHORT_SIDE,
                    shape = connectedVerticalShape(1, 2),
                    hostView = hostView,
                    testTag = "x11_mouse_middle_button",
                    onMouseButtonEvent = onMouseButtonEvent,
                )
                X11MouseClickButton(
                    label = "R",
                    contentDescription = rightDescription,
                    button = InputStub.BUTTON_RIGHT,
                    width = MOUSE_SHORT_SIDE,
                    height = MOUSE_LONG_SIDE,
                    shape = connectedVerticalShape(2, 2),
                    hostView = hostView,
                    testTag = "x11_mouse_right_button",
                    onMouseButtonEvent = onMouseButtonEvent,
                )
            }
        } else {
            Row(
                horizontalArrangement = Arrangement.spacedBy(OVERLAY_CONNECTED_GAP),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                X11MouseClickButton(
                    label = "L",
                    contentDescription = leftDescription,
                    button = InputStub.BUTTON_LEFT,
                    width = MOUSE_LONG_SIDE,
                    height = MOUSE_SHORT_SIDE,
                    shape = connectedHorizontalShape(0, 2),
                    hostView = hostView,
                    testTag = "x11_mouse_left_button",
                    onMouseButtonEvent = onMouseButtonEvent,
                )
                X11MouseClickButton(
                    label = "M",
                    contentDescription = middleDescription,
                    button = InputStub.BUTTON_MIDDLE,
                    width = MOUSE_SHORT_SIDE,
                    height = MOUSE_SHORT_SIDE,
                    shape = connectedHorizontalShape(1, 2),
                    hostView = hostView,
                    testTag = "x11_mouse_middle_button",
                    onMouseButtonEvent = onMouseButtonEvent,
                )
                X11MouseClickButton(
                    label = "R",
                    contentDescription = rightDescription,
                    button = InputStub.BUTTON_RIGHT,
                    width = MOUSE_LONG_SIDE,
                    height = MOUSE_SHORT_SIDE,
                    shape = connectedHorizontalShape(2, 2),
                    hostView = hostView,
                    testTag = "x11_mouse_right_button",
                    onMouseButtonEvent = onMouseButtonEvent,
                )
            }
        }

        var handlePressed by remember { mutableStateOf(false) }
        val handleCorner by animateDpAsState(
            targetValue = if (handlePressed) OVERLAY_PRESSED_CORNER else (MOUSE_HANDLE_SIZE / 2),
            animationSpec = if (handlePressed) snap() else motionScheme.fastSpatialSpec(),
            label = "x11_mouse_handle_corner",
        )
        val handleContainer by animateColorAsState(
            targetValue = if (handlePressed) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
            animationSpec = if (handlePressed) snap() else motionScheme.fastEffectsSpec(),
            label = "x11_mouse_handle_bg",
        )
        val handleBorder by animateColorAsState(
            targetValue = if (handlePressed) colorScheme.primary else colorScheme.outline,
            animationSpec = if (handlePressed) snap() else motionScheme.fastEffectsSpec(),
            label = "x11_mouse_handle_border",
        )

        Surface(
            shape = RoundedCornerShape(handleCorner),
            color = handleContainer,
            contentColor = colorScheme.primary,
            border = BorderStroke(if (handlePressed) 1.5.dp else 1.dp, handleBorder),
            modifier = Modifier
                .size(MOUSE_HANDLE_SIZE)
                .pointerInput(Unit) {
                    val touchSlopSq = viewConfiguration.touchSlop * viewConfiguration.touchSlop
                    var releaseJob: Job? = null
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Main)
                        val pointerId = down.id
                        var totalDelta = Offset.Zero
                        var dragging = false
                        releaseJob?.cancel()
                        val downTime = SystemClock.uptimeMillis()
                        handlePressed = true
                        down.consume()

                        var cancelled = false
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == pointerId }
                            if (change == null) {
                                cancelled = true
                                break
                            }
                            if (!change.pressed) {
                                if (change.changedToUp()) {
                                    change.consume()
                                } else {
                                    cancelled = true
                                }
                                break
                            }
                            if (change.isConsumed) {
                                cancelled = true
                                break
                            }
                            val delta = change.positionChange()
                            totalDelta += delta
                            val distanceSq = totalDelta.x * totalDelta.x + totalDelta.y * totalDelta.y
                            if (!dragging && distanceSq >= touchSlopSq) {
                                dragging = true
                                if (totalDelta != Offset.Zero) {
                                    latestOnDragDelta(totalDelta)
                                }
                            } else if (dragging && delta != Offset.Zero) {
                                latestOnDragDelta(delta)
                            }
                            change.consume()
                        }

                        if (!cancelled && !dragging) {
                            performOverlayHaptic(hostView)
                            latestOnToggleOrientation()
                        }
                        releaseJob = scope.launch {
                            val elapsed = SystemClock.uptimeMillis() - downTime
                            val remaining = (MIN_PRESS_HOLD_MS - elapsed).coerceAtLeast(0L)
                            if (remaining > 0L) delay(remaining)
                            handlePressed = false
                        }
                    }
                }
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    contentDescription = moveRotateDescription
                    onClick {
                        performOverlayHaptic(hostView)
                        latestOnToggleOrientation()
                        true
                    }
                }
                .testTag("x11_mouse_position_button"),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.OpenWith,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun X11MouseClickButton(
    label: String,
    contentDescription: String,
    button: Int,
    width: Dp,
    height: Dp,
    shape: Shape,
    hostView: View,
    testTag: String,
    onMouseButtonEvent: (Int, Boolean) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val motionScheme = MaterialTheme.motionScheme
    val latestOnMouseEvent by rememberUpdatedState(onMouseButtonEvent)
    var pressed by remember { mutableStateOf(false) }

    val containerColor by animateColorAsState(
        targetValue = if (pressed) colorScheme.primaryContainer else colorScheme.surfaceContainer,
        animationSpec = if (pressed) snap() else motionScheme.fastEffectsSpec(),
        label = "x11_mouse_btn_bg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (pressed) colorScheme.primary else colorScheme.onSurface,
        animationSpec = if (pressed) snap() else motionScheme.fastEffectsSpec(),
        label = "x11_mouse_btn_fg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (pressed) colorScheme.primary else colorScheme.outline,
        animationSpec = if (pressed) snap() else motionScheme.fastEffectsSpec(),
        label = "x11_mouse_btn_border",
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "x11_mouse_btn_scale",
    )

    Surface(
        shape = if (pressed) RoundedCornerShape(OVERLAY_PRESSED_CORNER) else shape,
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(if (pressed) 1.5.dp else 1.2.dp, borderColor),
        modifier = Modifier
            .size(width = width, height = height)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .pointerInput(button) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = true, pass = PointerEventPass.Main)
                    val pointerId = down.id
                    down.consume()
                    pressed = true
                    performOverlayHaptic(hostView)
                    latestOnMouseEvent(button, true)
                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                            change.consume()
                            if (!change.pressed) break
                        }
                    } finally {
                        pressed = false
                        latestOnMouseEvent(button, false)
                    }
                }
            }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                this.contentDescription = contentDescription
                onClick {
                    performOverlayHaptic(hostView)
                    latestOnMouseEvent(button, true)
                    latestOnMouseEvent(button, false)
                    true
                }
            }
            .testTag(testTag),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun X11FloatingKeyboardOverlay(
    inPipMode: Boolean,
    hostView: View,
    onToggleKeyboard: () -> Unit,
    onDragStart: () -> Unit,
    onDragDelta: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onSizeMeasured: (IntSize) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val motionScheme = MaterialTheme.motionScheme
    val scope = rememberCoroutineScope()
    val description = stringResource(R.string.lorie_floating_keyboard_content_description)
    val latestOnToggle by rememberUpdatedState(onToggleKeyboard)
    val latestOnDragStart by rememberUpdatedState(onDragStart)
    val latestOnDragDelta by rememberUpdatedState(onDragDelta)
    val latestOnDragEnd by rememberUpdatedState(onDragEnd)

    var visuallyPressed by remember { mutableStateOf(false) }
    val cornerRadius by animateDpAsState(
        targetValue = if (visuallyPressed) FLOATING_KBD_PRESSED_CORNER else FLOATING_KBD_REST_CORNER,
        animationSpec = if (visuallyPressed) snap() else motionScheme.fastSpatialSpec(),
        label = "x11_floating_kbd_corner",
    )
    val containerColor by animateColorAsState(
        targetValue = if (visuallyPressed) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
        animationSpec = if (visuallyPressed) snap() else motionScheme.fastEffectsSpec(),
        label = "x11_floating_kbd_bg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (visuallyPressed) colorScheme.primary else colorScheme.outline,
        animationSpec = if (visuallyPressed) snap() else motionScheme.fastEffectsSpec(),
        label = "x11_floating_kbd_border",
    )

    Surface(
        shape = RoundedCornerShape(cornerRadius),
        color = containerColor,
        contentColor = colorScheme.primary,
        border = BorderStroke(if (visuallyPressed) 1.75.dp else 1.5.dp, borderColor),
        modifier = modifier
            .size(FLOATING_KBD_SIZE)
            .onSizeChanged(onSizeMeasured)
            .shadow(elevation = 6.dp, shape = RoundedCornerShape(cornerRadius), clip = false)
            .graphicsLayer { alpha = if (inPipMode) 0f else FLOATING_KEYBOARD_ALPHA }
            .pointerInput(Unit) {
                val touchSlopSq = viewConfiguration.touchSlop * viewConfiguration.touchSlop
                var releaseJob: Job? = null
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Main)
                    val pointerId = down.id
                    var totalDelta = Offset.Zero
                    var dragging = false
                    var cancelled = false
                    var completedUp = false
                    releaseJob?.cancel()
                    val downTime = SystemClock.uptimeMillis()
                    visuallyPressed = true
                    down.consume()

                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == pointerId }
                            if (change == null) {
                                cancelled = true
                                break
                            }
                            if (!change.pressed) {
                                if (change.changedToUp()) {
                                    change.consume()
                                    completedUp = true
                                } else {
                                    cancelled = true
                                }
                                break
                            }
                            if (change.isConsumed) {
                                cancelled = true
                                break
                            }
                            val delta = change.positionChange()
                            totalDelta += delta
                            val distanceSq = totalDelta.x * totalDelta.x + totalDelta.y * totalDelta.y
                            if (!dragging && distanceSq >= touchSlopSq) {
                                dragging = true
                                latestOnDragStart()
                                if (totalDelta != Offset.Zero) {
                                    latestOnDragDelta(totalDelta)
                                }
                            } else if (dragging && delta != Offset.Zero) {
                                latestOnDragDelta(delta)
                            }
                            change.consume()
                        }
                    } finally {
                        if (dragging) {
                            latestOnDragEnd()
                        }
                        releaseJob = scope.launch {
                            val elapsed = SystemClock.uptimeMillis() - downTime
                            val remaining = (MIN_PRESS_HOLD_MS - elapsed).coerceAtLeast(0L)
                            if (remaining > 0L) delay(remaining)
                            visuallyPressed = false
                        }
                    }
                    if (!dragging && completedUp && !cancelled) {
                        performOverlayHaptic(hostView)
                        latestOnToggle()
                    }
                }
            }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = description
                onClick {
                    performOverlayHaptic(hostView)
                    latestOnToggle()
                    true
                }
            }
            .testTag("x11_floating_keyboard_button"),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Rounded.Keyboard,
                contentDescription = null,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

private fun connectedHorizontalShape(index: Int, lastIndex: Int): Shape = when (index) {
    0 -> RoundedCornerShape(
        topStart = OVERLAY_OUTER_CORNER,
        bottomStart = OVERLAY_OUTER_CORNER,
        topEnd = OVERLAY_INNER_CORNER,
        bottomEnd = OVERLAY_INNER_CORNER,
    )

    lastIndex -> RoundedCornerShape(
        topStart = OVERLAY_INNER_CORNER,
        bottomStart = OVERLAY_INNER_CORNER,
        topEnd = OVERLAY_OUTER_CORNER,
        bottomEnd = OVERLAY_OUTER_CORNER,
    )

    else -> RoundedCornerShape(OVERLAY_INNER_CORNER)
}

private fun connectedVerticalShape(index: Int, lastIndex: Int): Shape = when (index) {
    0 -> RoundedCornerShape(
        topStart = OVERLAY_OUTER_CORNER,
        topEnd = OVERLAY_OUTER_CORNER,
        bottomStart = OVERLAY_INNER_CORNER,
        bottomEnd = OVERLAY_INNER_CORNER,
    )

    lastIndex -> RoundedCornerShape(
        topStart = OVERLAY_INNER_CORNER,
        topEnd = OVERLAY_INNER_CORNER,
        bottomStart = OVERLAY_OUTER_CORNER,
        bottomEnd = OVERLAY_OUTER_CORNER,
    )

    else -> RoundedCornerShape(OVERLAY_INNER_CORNER)
}

private fun performOverlayHaptic(view: View) {
    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
}

@Preview(
    name = "Overlay Horizontal",
    widthDp = 412,
    heightDp = 320,
    showBackground = true,
    backgroundColor = 0xFF000000,
)
@Composable
private fun X11OverlayControlsPreview() {
    val stateHolder = remember {
        X11OverlayStateHolder().apply {
            stylusVisible = true
            stylusExpanded = true
            stylusMode = X11StylusButtonMode.RIGHT
            stylusOffset = Offset(24f, 24f)
            mouseVisible = true
            mouseVertical = false
            floatingKeyboardVisible = true
            updateVisibleBounds(0f, 0f, 1080f, 840f, 0)
        }
    }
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

@Preview(name = "Overlay Vertical", widthDp = 412, heightDp = 360, showBackground = true, backgroundColor = 0xFF000000)
@Composable
private fun X11OverlayControlsVerticalPreview() {
    val stateHolder = remember {
        X11OverlayStateHolder().apply {
            stylusVisible = true
            stylusExpanded = false
            stylusMode = X11StylusButtonMode.RIGHT
            stylusOffset = Offset(24f, 24f)
            mouseVisible = true
            mouseVertical = true
            floatingKeyboardVisible = true
            updateVisibleBounds(0f, 0f, 1080f, 920f, 0)
        }
    }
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
