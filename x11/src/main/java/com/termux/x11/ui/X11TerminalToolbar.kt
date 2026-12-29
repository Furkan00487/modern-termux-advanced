package com.termux.x11.ui

import android.graphics.Rect as AndroidRect
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewConfiguration
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.termux.ui.theme.ModernTermuxTheme
import com.termux.ui.theme.MonospaceValueTextStyle
import com.termux.x11.R
import com.termux.x11.extrakeys.ExtraKeyButton
import com.termux.x11.extrakeys.ExtraKeysConstants
import com.termux.x11.extrakeys.ExtraKeysInfo
import com.termux.x11.extrakeys.SpecialButton
import com.termux.x11.utils.TermuxX11ExtraKeys
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs

private const val MIN_LONG_PRESS_DURATION_MS = 200L
private const val MAX_LONG_PRESS_DURATION_MS = 3000L
private const val FALLBACK_LONG_PRESS_DURATION_MS = 400L
private const val DEFAULT_REPEAT_DELAY_MS = 80L
private const val MIN_PRESS_FLASH_MS = 80L
private const val TOOLBAR_PAGE_COUNT = 2
const val X11_TOOLBAR_PAGE_EXTRA_KEYS = 0
const val X11_TOOLBAR_PAGE_TEXT_INPUT = 1

const val X11_TOOLBAR_HORIZONTAL_ROW_HEIGHT_DP = 37.5f
const val X11_TOOLBAR_VERTICAL_COL_WIDTH_DP = 44f
const val X11_TOOLBAR_TEXT_INPUT_MIN_HEIGHT_DP = 44f

private val RepetitiveKeysSet: Set<String> = ExtraKeysConstants.PRIMARY_REPETITIVE_KEYS.toSet()

enum class X11ToolbarDockPosition {
    TOP,
    LEFT,
    BOTTOM,
    RIGHT,
}

enum class X11SpecialKeyVisualState {
    INACTIVE,
    ACTIVE,
    LOCKED,
}

data class X11ExtraKeyColors(
    val containerColor: Color,
    val contentColor: Color,
)

fun resolveX11ExtraKeyColors(
    showPressFlash: Boolean,
    specialState: X11SpecialKeyVisualState,
    colorScheme: ColorScheme,
): X11ExtraKeyColors {
    val isHighlighted = specialState != X11SpecialKeyVisualState.INACTIVE
    val containerColor = when {
        showPressFlash -> colorScheme.surfaceContainerHighest
        isHighlighted -> colorScheme.primaryContainer
        else -> Color.Transparent
    }
    val contentColor = if (isHighlighted) {
        colorScheme.primary
    } else {
        colorScheme.onSurface
    }
    return X11ExtraKeyColors(
        containerColor = containerColor,
        contentColor = contentColor,
    )
}

fun x11ExtraKeyIcon(key: String): ImageVector? = when (key) {
    "LEFT" -> Icons.AutoMirrored.Rounded.KeyboardArrowLeft
    "RIGHT" -> Icons.AutoMirrored.Rounded.KeyboardArrowRight
    "UP" -> Icons.Rounded.KeyboardArrowUp
    "DOWN" -> Icons.Rounded.KeyboardArrowDown
    "PREFERENCES" -> Icons.Rounded.Settings
    "KEYBOARD" -> Icons.Rounded.Keyboard
    "ZOOM_IN" -> Icons.Rounded.ZoomIn
    "ZOOM_OUT" -> Icons.Rounded.ZoomOut
    "ZOOM_RESET" -> Icons.Rounded.FitScreen
    else -> null
}

fun resolveBackedPictureRect(
    picture: AndroidRect?,
    toolbarWidth: Float,
    toolbarHeight: Float,
): Rect? {
    if (picture == null || picture.isEmpty || toolbarWidth <= 0f || toolbarHeight <= 0f) {
        return null
    }
    val left = picture.left.toFloat().coerceAtLeast(0f)
    val top = picture.top.toFloat().coerceAtLeast(0f)
    val right = picture.right.toFloat().coerceAtMost(toolbarWidth)
    val bottom = picture.bottom.toFloat().coerceAtMost(toolbarHeight)
    return if (right > left && bottom > top) Rect(left, top, right, bottom) else null
}

/**
 * Snapshot-backed state holder for the Compose X11 extra keys toolbar.
 */
class X11ToolbarStateHolder {
    var extraKeysInfo by mutableStateOf<ExtraKeysInfo?>(null)
        private set

    var dockPosition by mutableStateOf(X11ToolbarDockPosition.BOTTOM)

    var toolbarAlpha by mutableFloatStateOf(1f)

    var toolbarOpacity by mutableFloatStateOf(1f)

    var pictureRect by mutableStateOf<AndroidRect?>(null)
        private set

    fun updatePictureRect(rect: AndroidRect?) {
        if (rect == null || rect.isEmpty) {
            if (pictureRect != null) {
                pictureRect = null
            }
            return
        }
        if (pictureRect == rect) return
        pictureRect = AndroidRect(rect)
    }

    var currentPage by mutableIntStateOf(X11_TOOLBAR_PAGE_EXTRA_KEYS)

    var isTextInputFocused by mutableStateOf(false)

    internal var textInputFocusTrigger by mutableIntStateOf(0)
        private set

    var externalKeyboardConnected by mutableStateOf(false)

    var showImeWhileExternalConnected by mutableStateOf(true)

    var specialButtonStates by mutableStateOf<Map<SpecialButton, X11SpecialKeyVisualState>>(
        defaultSpecialButtonMap(),
    )
        private set

    private var registeredSpecialButtons: Set<SpecialButton> = emptySet()

    val textFieldState: TextFieldState = TextFieldState()

    val isVerticalDock: Boolean
        get() = dockPosition == X11ToolbarDockPosition.LEFT || dockPosition == X11ToolbarDockPosition.RIGHT

    val isExpandedTextInput: Boolean
        get() = isVerticalDock && currentPage == X11_TOOLBAR_PAGE_TEXT_INPUT

    fun updateMatrix(info: ExtraKeysInfo?) {
        this.extraKeysInfo = info

        val created = HashSet<SpecialButton>()
        val matrix = info?.matrix
        if (matrix != null) {
            for (row in matrix) {
                for (button in row) {
                    val special = SpecialButton.valueOf(button.key)
                    if (special != null) {
                        created.add(special)
                    }
                    val popupSpecial = button.popup?.let { SpecialButton.valueOf(it.key) }
                    if (popupSpecial != null) {
                        created.add(popupSpecial)
                    }
                }
            }
        }
        registeredSpecialButtons = created
    }

    fun requestTextInputFocus() {
        textInputFocusTrigger++
    }

    fun restorePage(page: Int) {
        currentPage = page.coerceIn(0, TOOLBAR_PAGE_COUNT - 1)
    }

    fun toggleSpecialButton(
        button: SpecialButton,
        onStateChanged: ((SpecialButton, Boolean) -> Unit)? = null,
    ) {
        val current = specialButtonStates[button] ?: X11SpecialKeyVisualState.INACTIVE
        val next = if (current == X11SpecialKeyVisualState.INACTIVE) {
            X11SpecialKeyVisualState.ACTIVE
        } else {
            X11SpecialKeyVisualState.INACTIVE
        }
        updateSpecialButtonState(button, next)
        onStateChanged?.invoke(button, next != X11SpecialKeyVisualState.INACTIVE)
    }

    fun longPressSpecialButton(
        button: SpecialButton,
        onStateChanged: ((SpecialButton, Boolean) -> Unit)? = null,
    ) {
        val current = specialButtonStates[button] ?: X11SpecialKeyVisualState.INACTIVE
        val next = if (current == X11SpecialKeyVisualState.LOCKED) {
            X11SpecialKeyVisualState.INACTIVE
        } else {
            X11SpecialKeyVisualState.LOCKED
        }
        updateSpecialButtonState(button, next)
        onStateChanged?.invoke(button, next != X11SpecialKeyVisualState.INACTIVE)
    }

    /**
     * Read whether [button] is currently active or locked.
     *
     * Returns `null` if [button] is not present in the current matrix.
     * When [autoSetInactive] is `true`, a one-shot [X11SpecialKeyVisualState.ACTIVE] key is reset
     * to [X11SpecialKeyVisualState.INACTIVE], while a [X11SpecialKeyVisualState.LOCKED] key remains locked.
     */
    @JvmOverloads
    fun readSpecialButton(
        button: SpecialButton,
        autoSetInactive: Boolean,
        onStateChanged: ((SpecialButton, Boolean) -> Unit)? = null,
    ): Boolean? {
        if (button !in registeredSpecialButtons) return null
        val current = specialButtonStates[button] ?: X11SpecialKeyVisualState.INACTIVE
        if (current == X11SpecialKeyVisualState.INACTIVE) return false
        if (autoSetInactive && current == X11SpecialKeyVisualState.ACTIVE) {
            updateSpecialButtonState(button, X11SpecialKeyVisualState.INACTIVE)
            onStateChanged?.invoke(button, false)
        }
        return true
    }

    fun releaseAllSpecialButtons(): List<SpecialButton> {
        val released = ArrayList<SpecialButton>()
        val updated = HashMap(specialButtonStates)
        for ((button, state) in specialButtonStates) {
            if (state != X11SpecialKeyVisualState.INACTIVE) {
                updated[button] = X11SpecialKeyVisualState.INACTIVE
                released.add(button)
            }
        }
        if (released.isNotEmpty()) {
            specialButtonStates = updated
        }
        return released
    }

    fun getSpecialButtonState(button: SpecialButton): X11SpecialKeyVisualState = specialButtonStates[button] ?: X11SpecialKeyVisualState.INACTIVE

    private fun updateSpecialButtonState(
        button: SpecialButton,
        state: X11SpecialKeyVisualState,
    ) {
        val updated = HashMap(specialButtonStates)
        updated[button] = state
        specialButtonStates = updated
    }

    private companion object {
        fun defaultSpecialButtonMap(): Map<SpecialButton, X11SpecialKeyVisualState> = mapOf(
            SpecialButton.CTRL to X11SpecialKeyVisualState.INACTIVE,
            SpecialButton.ALT to X11SpecialKeyVisualState.INACTIVE,
            SpecialButton.SHIFT to X11SpecialKeyVisualState.INACTIVE,
            SpecialButton.META to X11SpecialKeyVisualState.INACTIVE,
            SpecialButton.FN to X11SpecialKeyVisualState.INACTIVE,
        )
    }
}

interface X11ToolbarCallbacks {
    fun onExtraKeyClick(buttonInfo: ExtraKeyButton)
    fun onSpecialButtonStateChanged(button: SpecialButton, active: Boolean)
    fun onSendText(text: String): Boolean
    fun onPageChanged(page: Int)
    fun onTextInputFocusChanged(focused: Boolean)
}

object X11ToolbarHost {
    @JvmStatic
    fun bind(
        composeView: ComposeView,
        stateHolder: X11ToolbarStateHolder,
        callbacks: X11ToolbarCallbacks,
    ) {
        composeView.setViewCompositionStrategy(
            ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed,
        )
        composeView.setContent {
            ModernTermuxTheme {
                X11TerminalToolbar(
                    stateHolder = stateHolder,
                    onExtraKeyClick = callbacks::onExtraKeyClick,
                    onSpecialButtonStateChanged = callbacks::onSpecialButtonStateChanged,
                    onSendText = callbacks::onSendText,
                    onPageChanged = callbacks::onPageChanged,
                    onTextInputFocusChanged = callbacks::onTextInputFocusChanged,
                )
            }
        }
    }
}

@Composable
fun X11TerminalToolbar(
    stateHolder: X11ToolbarStateHolder,
    onExtraKeyClick: (ExtraKeyButton) -> Unit,
    onSpecialButtonStateChanged: (SpecialButton, Boolean) -> Unit,
    onSendText: (String) -> Boolean,
    onPageChanged: (Int) -> Unit,
    onTextInputFocusChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val latestOnPageChanged by rememberUpdatedState(onPageChanged)
    val latestOnSpecialChanged by rememberUpdatedState(onSpecialButtonStateChanged)
    val isVerticalExtraKeys = stateHolder.isVerticalDock && stateHolder.currentPage == X11_TOOLBAR_PAGE_EXTRA_KEYS

    val onToggleSpecial: (SpecialButton) -> Unit = remember(stateHolder) {
        { button -> stateHolder.toggleSpecialButton(button, latestOnSpecialChanged) }
    }
    val onLongPressSpecial: (SpecialButton) -> Unit = remember(stateHolder) {
        { button -> stateHolder.longPressSpecialButton(button, latestOnSpecialChanged) }
    }

    val layerPaint = remember { Paint() }

    // Keep physical arrow keys and swipe axes strictly LTR regardless of system locale.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .graphicsLayer { alpha = stateHolder.toolbarAlpha }
                .drawWithContent {
                    val opacity = stateHolder.toolbarOpacity.coerceIn(0f, 1f)
                    if (opacity >= 1f) {
                        drawContent()
                        return@drawWithContent
                    }
                    val backed = resolveBackedPictureRect(stateHolder.pictureRect, size.width, size.height)
                    if (backed == null) {
                        drawContent()
                        return@drawWithContent
                    }
                    val fullBounds = Rect(0f, 0f, size.width, size.height)
                    drawIntoCanvas { canvas ->
                        if (opacity > 0f) {
                            layerPaint.alpha = opacity
                            canvas.save()
                            canvas.clipRect(backed, ClipOp.Intersect)
                            canvas.saveLayer(backed, layerPaint)
                            drawContent()
                            canvas.restore()
                            canvas.restore()
                        }
                        if (backed != fullBounds) {
                            canvas.save()
                            canvas.clipRect(backed, ClipOp.Difference)
                            drawContent()
                            canvas.restore()
                        }
                    }
                }
                .background(MaterialTheme.colorScheme.background)
                .testTag("x11_terminal_toolbar_root"),
        ) {
            if (isVerticalExtraKeys) {
                val verticalPagerState = rememberPagerState(
                    initialPage = X11_TOOLBAR_PAGE_EXTRA_KEYS,
                    pageCount = { TOOLBAR_PAGE_COUNT },
                )
                LaunchedEffect(verticalPagerState) {
                    snapshotFlow { verticalPagerState.settledPage }
                        .distinctUntilChanged()
                        .drop(1)
                        .collect { page ->
                            stateHolder.currentPage = page
                            latestOnPageChanged(page)
                        }
                }
                VerticalPager(
                    state = verticalPagerState,
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    if (page == X11_TOOLBAR_PAGE_EXTRA_KEYS) {
                        X11ExtraKeysPage(
                            extraKeysInfo = stateHolder.extraKeysInfo,
                            dockPosition = stateHolder.dockPosition,
                            specialButtonStates = stateHolder.specialButtonStates,
                            onToggleSpecial = onToggleSpecial,
                            onLongPressSpecial = onLongPressSpecial,
                            onExtraKeyClick = onExtraKeyClick,
                        )
                    } else {
                        Spacer(modifier = Modifier.fillMaxSize())
                    }
                }
            } else {
                val horizontalPagerState = rememberPagerState(
                    initialPage = stateHolder.currentPage.coerceIn(0, TOOLBAR_PAGE_COUNT - 1),
                    pageCount = { TOOLBAR_PAGE_COUNT },
                )
                LaunchedEffect(horizontalPagerState) {
                    snapshotFlow { horizontalPagerState.settledPage }
                        .distinctUntilChanged()
                        .drop(1)
                        .collect { page ->
                            stateHolder.currentPage = page
                            latestOnPageChanged(page)
                        }
                }
                HorizontalPager(
                    state = horizontalPagerState,
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    if (page == X11_TOOLBAR_PAGE_EXTRA_KEYS) {
                        if (stateHolder.isVerticalDock) {
                            Spacer(modifier = Modifier.fillMaxSize())
                        } else {
                            X11ExtraKeysPage(
                                extraKeysInfo = stateHolder.extraKeysInfo,
                                dockPosition = stateHolder.dockPosition,
                                specialButtonStates = stateHolder.specialButtonStates,
                                onToggleSpecial = onToggleSpecial,
                                onLongPressSpecial = onLongPressSpecial,
                                onExtraKeyClick = onExtraKeyClick,
                            )
                        }
                    } else {
                        X11TextInputPage(
                            textFieldState = stateHolder.textFieldState,
                            isPageActive = horizontalPagerState.settledPage == X11_TOOLBAR_PAGE_TEXT_INPUT,
                            focusTrigger = stateHolder.textInputFocusTrigger,
                            showKeyboardOnFocus = !stateHolder.externalKeyboardConnected ||
                                stateHolder.showImeWhileExternalConnected,
                            onSendText = onSendText,
                            onFocusChanged = { focused ->
                                stateHolder.isTextInputFocused = focused
                                onTextInputFocusChanged(focused)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun X11ExtraKeysPage(
    extraKeysInfo: ExtraKeysInfo?,
    dockPosition: X11ToolbarDockPosition,
    specialButtonStates: Map<SpecialButton, X11SpecialKeyVisualState>,
    onToggleSpecial: (SpecialButton) -> Unit,
    onLongPressSpecial: (SpecialButton) -> Unit,
    onExtraKeyClick: (ExtraKeyButton) -> Unit,
    modifier: Modifier = Modifier,
) {
    val matrix = extraKeysInfo?.matrix ?: return
    if (matrix.isEmpty()) return

    val hostView = LocalView.current
    val longPressTimeoutMs = remember {
        val systemTimeout = ViewConfiguration.getLongPressTimeout().toLong()
        if (systemTimeout in MIN_LONG_PRESS_DURATION_MS..MAX_LONG_PRESS_DURATION_MS) {
            systemTimeout
        } else {
            FALLBACK_LONG_PRESS_DURATION_MS
        }
    }
    val isVertical = dockPosition == X11ToolbarDockPosition.LEFT || dockPosition == X11ToolbarDockPosition.RIGHT
    val reverseRows = dockPosition == X11ToolbarDockPosition.TOP

    if (isVertical) {
        Row(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .testTag("x11_terminal_toolbar_extra_keys"),
        ) {
            for (rowIndex in matrix.indices) {
                val columnKeys = matrix[rowIndex]
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                ) {
                    for (colIndex in columnKeys.indices) {
                        val buttonInfo = columnKeys[colIndex]
                        val specialButton = remember(buttonInfo.key) {
                            SpecialButton.valueOf(buttonInfo.key)
                        }
                        val specialState = if (specialButton != null) {
                            specialButtonStates[specialButton] ?: X11SpecialKeyVisualState.INACTIVE
                        } else {
                            X11SpecialKeyVisualState.INACTIVE
                        }
                        X11ExtraKeyCell(
                            buttonInfo = buttonInfo,
                            dockPosition = dockPosition,
                            specialButton = specialButton,
                            specialState = specialState,
                            longPressTimeoutMs = longPressTimeoutMs,
                            repeatDelayMs = DEFAULT_REPEAT_DELAY_MS,
                            hostView = hostView,
                            onToggleSpecial = onToggleSpecial,
                            onLongPressSpecial = onLongPressSpecial,
                            onExtraKeyClick = onExtraKeyClick,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                        )
                    }
                }
            }
        }
    } else {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .testTag("x11_terminal_toolbar_extra_keys"),
        ) {
            for (rowIndex in matrix.indices) {
                val actualRowIndex = if (reverseRows) matrix.size - 1 - rowIndex else rowIndex
                val row = matrix[actualRowIndex]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    for (colIndex in row.indices) {
                        val buttonInfo = row[colIndex]
                        val specialButton = remember(buttonInfo.key) {
                            SpecialButton.valueOf(buttonInfo.key)
                        }
                        val specialState = if (specialButton != null) {
                            specialButtonStates[specialButton] ?: X11SpecialKeyVisualState.INACTIVE
                        } else {
                            X11SpecialKeyVisualState.INACTIVE
                        }
                        X11ExtraKeyCell(
                            buttonInfo = buttonInfo,
                            dockPosition = dockPosition,
                            specialButton = specialButton,
                            specialState = specialState,
                            longPressTimeoutMs = longPressTimeoutMs,
                            repeatDelayMs = DEFAULT_REPEAT_DELAY_MS,
                            hostView = hostView,
                            onToggleSpecial = onToggleSpecial,
                            onLongPressSpecial = onLongPressSpecial,
                            onExtraKeyClick = onExtraKeyClick,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun X11ExtraKeyCell(
    buttonInfo: ExtraKeyButton,
    dockPosition: X11ToolbarDockPosition,
    specialButton: SpecialButton?,
    specialState: X11SpecialKeyVisualState,
    longPressTimeoutMs: Long,
    repeatDelayMs: Long,
    hostView: View,
    onToggleSpecial: (SpecialButton) -> Unit,
    onLongPressSpecial: (SpecialButton) -> Unit,
    onExtraKeyClick: (ExtraKeyButton) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val motionScheme = MaterialTheme.motionScheme
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    var isPressed by remember { mutableStateOf(false) }
    var showPressFlash by remember { mutableStateOf(false) }
    var pressFlashJob by remember { mutableStateOf<Job?>(null) }
    var isPopupVisible by remember { mutableStateOf(false) }

    val latestOnExtraKeyClick by rememberUpdatedState(onExtraKeyClick)
    val latestOnToggleSpecial by rememberUpdatedState(onToggleSpecial)
    val latestOnLongPressSpecial by rememberUpdatedState(onLongPressSpecial)

    val label = remember(buttonInfo.display) {
        buttonInfo.display.uppercase(Locale.ROOT)
    }
    val iconVector = remember(buttonInfo.key) { x11ExtraKeyIcon(buttonInfo.key) }
    val accessibilityLabel = if (iconVector != null) buttonInfo.key else label

    val isHighlighted = specialState != X11SpecialKeyVisualState.INACTIVE
    val keyColors = resolveX11ExtraKeyColors(
        showPressFlash = showPressFlash,
        specialState = specialState,
        colorScheme = colorScheme,
    )

    val backgroundColor by animateColorAsState(
        targetValue = keyColors.containerColor,
        animationSpec = if (showPressFlash) snap() else motionScheme.fastEffectsSpec(),
        label = "x11_extra_key_bg",
    )
    val contentColor by animateColorAsState(
        targetValue = keyColors.contentColor,
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "x11_extra_key_fg",
    )
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.92f else 1f,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "x11_extra_key_scale",
    )
    val cornerMorphFraction by animateFloatAsState(
        targetValue = if (specialState == X11SpecialKeyVisualState.LOCKED) 1f else 0f,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "x11_extra_key_corner",
    )

    val popupButton = buttonInfo.popup
    val isRepetitive = buttonInfo.key in RepetitiveKeysSet
    val horizontalPopupOffsetPx = remember(density) { with(density) { 44.dp.roundToPx() } }
    val verticalPopupOffsetPx = remember(density) { with(density) { 52.dp.roundToPx() } }

    val (popupAlignment, popupOffset) = when (dockPosition) {
        X11ToolbarDockPosition.BOTTOM -> Alignment.TopCenter to IntOffset(0, -horizontalPopupOffsetPx)
        X11ToolbarDockPosition.TOP -> Alignment.BottomCenter to IntOffset(0, horizontalPopupOffsetPx)
        X11ToolbarDockPosition.LEFT -> Alignment.CenterEnd to IntOffset(verticalPopupOffsetPx, 0)
        X11ToolbarDockPosition.RIGHT -> Alignment.CenterStart to IntOffset(-verticalPopupOffsetPx, 0)
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .drawBehind {
                if (backgroundColor.alpha <= 0f) return@drawBehind
                val insetPx = 2.dp.toPx()
                val pillWidth = (size.width - insetPx * 2f).coerceAtLeast(0f)
                val pillHeight = (size.height - insetPx * 2f).coerceAtLeast(0f)
                val baseRadius = 10.dp.toPx()
                val capsuleRadius = (minOf(pillWidth, pillHeight) / 2f).coerceAtLeast(baseRadius)
                val radius = baseRadius + (capsuleRadius - baseRadius) * cornerMorphFraction.coerceIn(0f, 1f)
                drawRoundRect(
                    color = backgroundColor,
                    topLeft = Offset(insetPx, insetPx),
                    size = Size(pillWidth, pillHeight),
                    cornerRadius = CornerRadius(radius, radius),
                )
            }
            .semantics {
                role = Role.Button
                contentDescription = accessibilityLabel
                if (specialButton != null) {
                    selected = specialState != X11SpecialKeyVisualState.INACTIVE
                    stateDescription = specialState.name
                }
                onClick {
                    performX11ExtraKeyHapticFeedback(hostView)
                    if (specialButton != null) {
                        latestOnToggleSpecial(specialButton)
                    } else {
                        latestOnExtraKeyClick(buttonInfo)
                    }
                    true
                }
                if (specialButton != null) {
                    onLongClick {
                        performX11ExtraKeyHapticFeedback(hostView)
                        latestOnLongPressSpecial(specialButton)
                        true
                    }
                }
            }
            .pointerInput(buttonInfo, dockPosition, specialButton, isRepetitive, longPressTimeoutMs, repeatDelayMs) {
                val touchSlop = viewConfiguration.touchSlop
                val isVertical = dockPosition == X11ToolbarDockPosition.LEFT ||
                    dockPosition == X11ToolbarDockPosition.RIGHT
                awaitPointerEventScope {
                    while (true) {
                        val downEvent = awaitPointerEvent(PointerEventPass.Main)
                        val downChange = downEvent.changes.firstOrNull {
                            !it.previousPressed && it.pressed && !it.isConsumed
                        } ?: continue
                        val pointerId = downChange.id
                        val downPos = downChange.position
                        pressFlashJob?.cancel()
                        isPressed = true
                        showPressFlash = true
                        isPopupVisible = false
                        var minFlashElapsed = false
                        var longPressTriggered = false
                        var cancelled = false

                        pressFlashJob = scope.launch {
                            delay(MIN_PRESS_FLASH_MS)
                            minFlashElapsed = true
                            if (!isPressed) {
                                showPressFlash = false
                            }
                        }

                        val holdJob = when {
                            isRepetitive -> scope.launch {
                                try {
                                    delay(longPressTimeoutMs)
                                    while (true) {
                                        longPressTriggered = true
                                        latestOnExtraKeyClick(buttonInfo)
                                        delay(repeatDelayMs)
                                    }
                                } catch (_: CancellationException) {
                                    // Stopped on release, pager swipe, or inward popup drag
                                }
                            }

                            specialButton != null -> scope.launch {
                                try {
                                    delay(longPressTimeoutMs)
                                    longPressTriggered = true
                                    performX11ExtraKeyHapticFeedback(hostView)
                                    latestOnLongPressSpecial(specialButton)
                                } catch (_: CancellationException) {
                                    // Stopped on short tap release, pager swipe, or inward popup drag
                                }
                            }

                            else -> null
                        }

                        try {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val change = event.changes.firstOrNull { it.id == pointerId }
                                if (change == null || change.isConsumed) {
                                    cancelled = true
                                    break
                                }
                                if (!change.pressed) {
                                    break
                                }
                                val dx = abs(change.position.x - downPos.x)
                                val dy = abs(change.position.y - downPos.y)
                                val shouldYieldToPager = if (isVertical) {
                                    dy > touchSlop && dy > dx
                                } else {
                                    dx > touchSlop && dx > dy
                                }
                                if (!isPopupVisible && shouldYieldToPager) {
                                    cancelled = true
                                    break
                                }
                                if (popupButton != null) {
                                    val inwardTriggered = when (dockPosition) {
                                        X11ToolbarDockPosition.BOTTOM -> change.position.y < 0f
                                        X11ToolbarDockPosition.TOP -> change.position.y > size.height
                                        X11ToolbarDockPosition.LEFT -> change.position.x > size.width
                                        X11ToolbarDockPosition.RIGHT -> change.position.x < 0f
                                    }
                                    if (!isPopupVisible && inwardTriggered) {
                                        holdJob?.cancel()
                                        isPopupVisible = true
                                        change.consume()
                                    } else if (isPopupVisible && !inwardTriggered) {
                                        isPopupVisible = false
                                        change.consume()
                                    }
                                }
                            }
                        } finally {
                            holdJob?.cancel()
                            val releasedWithPopup = isPopupVisible
                            isPopupVisible = false
                            isPressed = false
                            if (minFlashElapsed || cancelled) {
                                pressFlashJob?.cancel()
                                showPressFlash = false
                            }
                            if (!cancelled) {
                                if (releasedWithPopup && popupButton != null) {
                                    performX11ExtraKeyHapticFeedback(hostView)
                                    val popupSpecial = SpecialButton.valueOf(popupButton.key)
                                    if (popupSpecial != null) {
                                        latestOnToggleSpecial(popupSpecial)
                                    } else {
                                        latestOnExtraKeyClick(popupButton)
                                    }
                                } else if (!longPressTriggered) {
                                    performX11ExtraKeyHapticFeedback(hostView)
                                    if (specialButton != null) {
                                        latestOnToggleSpecial(specialButton)
                                    } else {
                                        latestOnExtraKeyClick(buttonInfo)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            .testTag("x11_extra_key_${buttonInfo.key}"),
    ) {
        if (iconVector != null) {
            Icon(
                imageVector = iconVector,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier
                    .size(20.dp)
                    .graphicsLayer {
                        scaleX = pressScale
                        scaleY = pressScale
                    },
            )
        } else {
            Text(
                text = label,
                color = contentColor,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 12.sp,
                    lineHeight = 14.sp,
                    fontWeight = if (isHighlighted) FontWeight.Bold else FontWeight.Medium,
                    letterSpacing = 0.2.sp,
                ),
                autoSize = TextAutoSize.StepBased(
                    minFontSize = 8.sp,
                    maxFontSize = 12.sp,
                    stepSize = 0.5.sp,
                ),
                maxLines = 1,
                overflow = TextOverflow.Clip,
                modifier = Modifier
                    .padding(horizontal = 2.dp)
                    .graphicsLayer {
                        scaleX = pressScale
                        scaleY = pressScale
                    },
            )
        }

        if (popupButton != null) {
            val hintIcon = remember(popupButton.key) { x11ExtraKeyIcon(popupButton.key) }
            val hintColor = contentColor.copy(alpha = 0.66f)
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 2.dp, end = 3.dp)
                    .testTag("x11_extra_key_hint_${buttonInfo.key}"),
            ) {
                if (hintIcon != null) {
                    Icon(
                        imageVector = hintIcon,
                        contentDescription = null,
                        tint = hintColor,
                        modifier = Modifier.size(10.dp),
                    )
                } else {
                    val hintLabel = remember(popupButton.display) {
                        popupButton.display.uppercase(Locale.ROOT)
                    }
                    Text(
                        text = hintLabel,
                        color = hintColor,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 7.sp,
                            lineHeight = 8.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 0.sp,
                        ),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip,
                    )
                }
            }
        }

        if (isPopupVisible && popupButton != null) {
            val popupIcon = remember(popupButton.key) { x11ExtraKeyIcon(popupButton.key) }
            val popupLabel = remember(popupButton.display) {
                popupButton.display.uppercase(Locale.ROOT)
            }
            Popup(
                alignment = popupAlignment,
                offset = popupOffset,
                properties = PopupProperties(
                    focusable = false,
                    clippingEnabled = false,
                ),
            ) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = colorScheme.surfaceContainerHigh,
                    contentColor = colorScheme.onPrimaryContainer,
                    border = BorderStroke(1.dp, colorScheme.primary),
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .widthIn(min = 44.dp)
                        .testTag("x11_extra_key_popup_${popupButton.key}"),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        if (popupIcon != null) {
                            Icon(
                                imageVector = popupIcon,
                                contentDescription = popupButton.key,
                                tint = colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(20.dp),
                            )
                        } else {
                            Text(
                                text = popupLabel,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                ),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun X11TextInputPage(
    textFieldState: TextFieldState,
    isPageActive: Boolean,
    focusTrigger: Int,
    showKeyboardOnFocus: Boolean,
    onSendText: (String) -> Boolean,
    onFocusChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val focusRequester = remember { FocusRequester() }
    var isFocused by remember { mutableStateOf(false) }
    val latestOnSendText by rememberUpdatedState(onSendText)
    val latestOnFocusChanged by rememberUpdatedState(onFocusChanged)

    LaunchedEffect(isPageActive, focusTrigger) {
        if (isPageActive) {
            focusRequester.requestFocus()
        }
    }

    val submit: () -> Unit = {
        val text = textFieldState.text.toString()
        if (latestOnSendText(text)) {
            textFieldState.clearText()
        }
    }

    val indicatorColor = if (isFocused) colorScheme.primary else colorScheme.outlineVariant
    val indicatorThicknessDp = if (isFocused) 2.dp else 1.dp

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .fillMaxSize()
            .background(colorScheme.background)
            .padding(start = 10.dp, end = 4.dp),
    ) {
        InterceptPlatformTextInput(
            interceptor = { request, nextHandler ->
                val noFullscreenRequest = object : PlatformTextInputMethodRequest {
                    override fun createInputConnection(outAttributes: EditorInfo): InputConnection {
                        val inputConnection = request.createInputConnection(outAttributes)
                        outAttributes.imeOptions = outAttributes.imeOptions or EditorInfo.IME_FLAG_NO_FULLSCREEN
                        return inputConnection
                    }
                }
                nextHandler.startInputMethod(noFullscreenRequest)
            },
        ) {
            BasicTextField(
                state = textFieldState,
                lineLimits = TextFieldLineLimits.SingleLine,
                textStyle = MonospaceValueTextStyle.copy(color = colorScheme.onSurface),
                cursorBrush = SolidColor(colorScheme.primary),
                keyboardOptions = KeyboardOptions(
                    imeAction = ImeAction.Send,
                    showKeyboardOnFocus = showKeyboardOnFocus,
                ),
                onKeyboardAction = { submit() },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .focusRequester(focusRequester)
                    .onFocusChanged { focusState ->
                        isFocused = focusState.isFocused
                        latestOnFocusChanged(focusState.isFocused)
                    }
                    .drawBehind {
                        val strokePx = indicatorThicknessDp.toPx()
                        val y = size.height - strokePx / 2f
                        drawLine(
                            color = indicatorColor,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = strokePx,
                        )
                    }
                    .testTag("x11_terminal_toolbar_text_input"),
                decorator = { innerTextField ->
                    Box(
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        innerTextField()
                    }
                },
            )
        }

        IconButton(
            onClick = submit,
            modifier = Modifier
                .size(36.dp)
                .testTag("x11_terminal_toolbar_send_button"),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Send,
                contentDescription = stringResource(R.string.lorie_action_send_text_input),
                tint = colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

private fun performX11ExtraKeyHapticFeedback(view: View) {
    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
}

@Preview(showBackground = true, backgroundColor = 0xFF000000, widthDp = 412, heightDp = 75)
@Composable
private fun X11ExtraKeysBottomPreview() {
    val info = remember {
        ExtraKeysInfo(
            TermuxX11ExtraKeys.DEFAULT_IVALUE_EXTRA_KEYS,
            "default",
            ExtraKeysConstants.CONTROL_CHARS_ALIASES,
        )
    }
    ModernTermuxTheme {
        X11ExtraKeysPage(
            extraKeysInfo = info,
            dockPosition = X11ToolbarDockPosition.BOTTOM,
            specialButtonStates = mapOf(
                SpecialButton.CTRL to X11SpecialKeyVisualState.ACTIVE,
                SpecialButton.ALT to X11SpecialKeyVisualState.LOCKED,
            ),
            onToggleSpecial = {},
            onLongPressSpecial = {},
            onExtraKeyClick = {},
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF000000, widthDp = 88, heightDp = 412)
@Composable
private fun X11ExtraKeysLeftPreview() {
    val info = remember {
        ExtraKeysInfo(
            TermuxX11ExtraKeys.DEFAULT_IVALUE_EXTRA_KEYS,
            "default",
            ExtraKeysConstants.CONTROL_CHARS_ALIASES,
        )
    }
    ModernTermuxTheme {
        X11ExtraKeysPage(
            extraKeysInfo = info,
            dockPosition = X11ToolbarDockPosition.LEFT,
            specialButtonStates = mapOf(
                SpecialButton.META to X11SpecialKeyVisualState.ACTIVE,
            ),
            onToggleSpecial = {},
            onLongPressSpecial = {},
            onExtraKeyClick = {},
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF000000, widthDp = 412, heightDp = 44)
@Composable
private fun X11TextInputPagePreview() {
    val state = remember { TextFieldState(initialText = "xrandr --listmonitors") }
    ModernTermuxTheme {
        X11TextInputPage(
            textFieldState = state,
            isPageActive = false,
            focusTrigger = 0,
            showKeyboardOnFocus = true,
            onSendText = { true },
            onFocusChanged = {},
        )
    }
}
