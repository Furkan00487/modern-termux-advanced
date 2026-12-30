package com.termux.app.ui

import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewConfiguration
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.termux.R
import com.termux.shared.termux.extrakeys.ExtraKeyButton
import com.termux.shared.termux.extrakeys.ExtraKeysConstants
import com.termux.shared.termux.extrakeys.ExtraKeysInfo
import com.termux.shared.termux.extrakeys.SpecialButton
import com.termux.shared.termux.settings.properties.TermuxPropertyConstants
import com.termux.ui.theme.ModernTermuxTheme
import com.termux.ui.theme.MonospaceValueTextStyle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs

private const val KEY_SCROLL = "SCROLL"
private const val MIN_LONG_PRESS_DURATION_MS = 200L
private const val MAX_LONG_PRESS_DURATION_MS = 3000L
private const val FALLBACK_LONG_PRESS_DURATION_MS = 400L
private const val DEFAULT_REPEAT_DELAY_MS = 80L
private const val MIN_PRESS_FLASH_MS = 80L
private const val TOOLBAR_PAGE_COUNT = 2
private const val PAGE_EXTRA_KEYS = 0
private const val PAGE_TEXT_INPUT = 1

private val RepetitiveKeysSet: Set<String> = ExtraKeysConstants.PRIMARY_REPETITIVE_KEYS.toSet()

enum class SpecialKeyVisualState {
    INACTIVE,
    ACTIVE,
    LOCKED,
}

internal data class ExtraKeyColors(
    val containerColor: Color,
    val contentColor: Color,
)

internal fun resolveExtraKeyColors(
    showPressFlash: Boolean,
    specialState: SpecialKeyVisualState,
    isScrollLocked: Boolean,
    colorScheme: ColorScheme,
): ExtraKeyColors {
    val isHighlighted = specialState != SpecialKeyVisualState.INACTIVE || isScrollLocked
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
    return ExtraKeyColors(
        containerColor = containerColor,
        contentColor = contentColor,
    )
}

/**
 * Snapshot-backed state holder for the Compose terminal extra keys toolbar.
 */
class TermuxToolbarStateHolder {
    var extraKeysInfo by mutableStateOf<ExtraKeysInfo?>(null)
        private set

    var allCaps by mutableStateOf(true)
        private set

    var scrollLockActive by mutableStateOf(false)

    var currentPage by mutableIntStateOf(PAGE_EXTRA_KEYS)
        internal set

    var isTextInputFocused by mutableStateOf(false)
        internal set

    internal var textInputFocusTrigger by mutableIntStateOf(0)
        private set

    var specialButtonStates by mutableStateOf<Map<SpecialButton, SpecialKeyVisualState>>(
        defaultSpecialButtonMap(),
    )
        private set

    private var registeredSpecialButtons: Set<SpecialButton> = emptySet()

    val textFieldState: TextFieldState = TextFieldState()

    fun updateMatrix(
        info: ExtraKeysInfo?,
        allCaps: Boolean,
    ) {
        this.extraKeysInfo = info
        this.allCaps = allCaps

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

    fun getSavedTextInput(): String = textFieldState.text.toString()

    fun restoreTextInput(text: String?) {
        if (text.isNullOrEmpty()) return
        textFieldState.edit {
            replace(0, length, text)
        }
    }

    fun toggleSpecialButton(button: SpecialButton) {
        val current = specialButtonStates[button] ?: SpecialKeyVisualState.INACTIVE
        val next = if (current == SpecialKeyVisualState.INACTIVE) {
            SpecialKeyVisualState.ACTIVE
        } else {
            SpecialKeyVisualState.INACTIVE
        }
        updateSpecialButtonState(button, next)
    }

    fun longPressSpecialButton(button: SpecialButton) {
        val current = specialButtonStates[button] ?: SpecialKeyVisualState.INACTIVE
        val next = if (current == SpecialKeyVisualState.LOCKED) {
            SpecialKeyVisualState.INACTIVE
        } else {
            SpecialKeyVisualState.LOCKED
        }
        updateSpecialButtonState(button, next)
    }

    /**
     * Read whether [button] is currently active or locked.
     *
     * Returns `null` if [button] is not registered in [specialButtonStates].
     * Returns `false` if [button] is absent from the current matrix or inactive.
     * When [autoSetInactive] is `true`, a one-shot [SpecialKeyVisualState.ACTIVE] key is reset
     * to [SpecialKeyVisualState.INACTIVE], while a [SpecialKeyVisualState.LOCKED] key remains locked.
     */
    fun readSpecialButton(
        button: SpecialButton,
        autoSetInactive: Boolean,
    ): Boolean? {
        val current = specialButtonStates[button] ?: return null
        if (button !in registeredSpecialButtons || current == SpecialKeyVisualState.INACTIVE) {
            return false
        }
        if (autoSetInactive && current == SpecialKeyVisualState.ACTIVE) {
            updateSpecialButtonState(button, SpecialKeyVisualState.INACTIVE)
        }
        return true
    }

    fun getSpecialButtonState(button: SpecialButton): SpecialKeyVisualState = specialButtonStates[button] ?: SpecialKeyVisualState.INACTIVE

    private fun updateSpecialButtonState(
        button: SpecialButton,
        state: SpecialKeyVisualState,
    ) {
        val updated = HashMap(specialButtonStates)
        updated[button] = state
        specialButtonStates = updated
    }

    private companion object {
        fun defaultSpecialButtonMap(): Map<SpecialButton, SpecialKeyVisualState> = mapOf(
            SpecialButton.CTRL to SpecialKeyVisualState.INACTIVE,
            SpecialButton.ALT to SpecialKeyVisualState.INACTIVE,
            SpecialButton.SHIFT to SpecialKeyVisualState.INACTIVE,
            SpecialButton.FN to SpecialKeyVisualState.INACTIVE,
        )
    }
}

interface TermuxToolbarCallbacks {
    fun onExtraKeyClick(buttonInfo: ExtraKeyButton)
    fun onSendText(text: String): Boolean
    fun onPageChanged(page: Int)
    fun onTextInputFocusChanged(focused: Boolean)
}

object TermuxToolbarHost {
    @JvmStatic
    fun bind(
        composeView: ComposeView,
        stateHolder: TermuxToolbarStateHolder,
        callbacks: TermuxToolbarCallbacks,
    ) {
        composeView.setViewCompositionStrategy(
            ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed,
        )
        composeView.setContent {
            ModernTermuxTheme {
                TermuxTerminalToolbar(
                    stateHolder = stateHolder,
                    onExtraKeyClick = callbacks::onExtraKeyClick,
                    onSendText = callbacks::onSendText,
                    onPageChanged = callbacks::onPageChanged,
                    onTextInputFocusChanged = callbacks::onTextInputFocusChanged,
                )
            }
        }
    }
}

@Composable
fun TermuxTerminalToolbar(
    stateHolder: TermuxToolbarStateHolder,
    onExtraKeyClick: (ExtraKeyButton) -> Unit,
    onSendText: (String) -> Boolean,
    onPageChanged: (Int) -> Unit,
    onTextInputFocusChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pagerState = rememberPagerState(
        initialPage = stateHolder.currentPage.coerceIn(0, TOOLBAR_PAGE_COUNT - 1),
        pageCount = { TOOLBAR_PAGE_COUNT },
    )
    val latestOnPageChanged by rememberUpdatedState(onPageChanged)

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .drop(1)
            .collect { page ->
                stateHolder.currentPage = page
                latestOnPageChanged(page)
            }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("terminal_toolbar_root"),
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            if (page == PAGE_EXTRA_KEYS) {
                ExtraKeysPage(
                    extraKeysInfo = stateHolder.extraKeysInfo,
                    allCaps = stateHolder.allCaps,
                    scrollLockActive = stateHolder.scrollLockActive,
                    specialButtonStates = stateHolder.specialButtonStates,
                    onToggleSpecial = stateHolder::toggleSpecialButton,
                    onLongPressSpecial = stateHolder::longPressSpecialButton,
                    onExtraKeyClick = onExtraKeyClick,
                )
            } else {
                TerminalTextInputPage(
                    textFieldState = stateHolder.textFieldState,
                    isPageActive = pagerState.settledPage == PAGE_TEXT_INPUT,
                    focusTrigger = stateHolder.textInputFocusTrigger,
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

@Composable
internal fun ExtraKeysPage(
    extraKeysInfo: ExtraKeysInfo?,
    allCaps: Boolean,
    scrollLockActive: Boolean,
    specialButtonStates: Map<SpecialButton, SpecialKeyVisualState>,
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

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("terminal_toolbar_extra_keys"),
    ) {
        for (rowIndex in matrix.indices) {
            val row = matrix[rowIndex]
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
                        specialButtonStates[specialButton] ?: SpecialKeyVisualState.INACTIVE
                    } else {
                        SpecialKeyVisualState.INACTIVE
                    }
                    val isScrollKey = buttonInfo.key == KEY_SCROLL
                    ExtraKeyCell(
                        buttonInfo = buttonInfo,
                        allCaps = allCaps,
                        specialButton = specialButton,
                        specialState = specialState,
                        isScrollLocked = isScrollKey && scrollLockActive,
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

@Composable
private fun ExtraKeyCell(
    buttonInfo: ExtraKeyButton,
    allCaps: Boolean,
    specialButton: SpecialButton?,
    specialState: SpecialKeyVisualState,
    isScrollLocked: Boolean,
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

    val label = remember(buttonInfo.display, allCaps) {
        if (allCaps) buttonInfo.display.uppercase(Locale.getDefault()) else buttonInfo.display
    }

    val isHighlighted = specialState != SpecialKeyVisualState.INACTIVE || isScrollLocked
    val keyColors = resolveExtraKeyColors(
        showPressFlash = showPressFlash,
        specialState = specialState,
        isScrollLocked = isScrollLocked,
        colorScheme = colorScheme,
    )

    val backgroundColor by animateColorAsState(
        targetValue = keyColors.containerColor,
        animationSpec = if (showPressFlash) snap() else motionScheme.fastEffectsSpec(),
        label = "extra_key_bg",
    )
    val textColor by animateColorAsState(
        targetValue = keyColors.contentColor,
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "extra_key_fg",
    )
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.92f else 1f,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "extra_key_scale",
    )
    val cornerMorphFraction by animateFloatAsState(
        targetValue = if (specialState == SpecialKeyVisualState.LOCKED) 1f else 0f,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "extra_key_corner",
    )

    val popupButton = buttonInfo.popup
    val isRepetitive = buttonInfo.key in RepetitiveKeysSet
    val popupOffsetY = remember(density) { with(density) { 44.dp.roundToPx() } }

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
                contentDescription = label
                if (specialButton != null) {
                    selected = specialState != SpecialKeyVisualState.INACTIVE
                    stateDescription = specialState.name
                } else if (buttonInfo.key == KEY_SCROLL) {
                    selected = isScrollLocked
                }
                onClick {
                    performExtraKeyHapticFeedback(hostView)
                    if (specialButton != null) {
                        latestOnToggleSpecial(specialButton)
                    } else {
                        latestOnExtraKeyClick(buttonInfo)
                    }
                    true
                }
                if (specialButton != null) {
                    onLongClick {
                        performExtraKeyHapticFeedback(hostView)
                        latestOnLongPressSpecial(specialButton)
                        true
                    }
                }
            }
            .pointerInput(buttonInfo, specialButton, isRepetitive, longPressTimeoutMs, repeatDelayMs) {
                val touchSlop = viewConfiguration.touchSlop
                awaitPointerEventScope {
                    while (true) {
                        val downEvent = awaitPointerEvent(PointerEventPass.Main)
                        val downChange = downEvent.changes.firstOrNull { !it.previousPressed && it.pressed && !it.isConsumed }
                            ?: continue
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
                                    // Stopped on release, horizontal swipe, or swipe-up popup
                                }
                            }

                            specialButton != null -> scope.launch {
                                try {
                                    delay(longPressTimeoutMs)
                                    longPressTriggered = true
                                    performExtraKeyHapticFeedback(hostView)
                                    latestOnLongPressSpecial(specialButton)
                                } catch (_: CancellationException) {
                                    // Stopped on short tap release, horizontal swipe, or swipe-up popup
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
                                val dy = downPos.y - change.position.y
                                if (!isPopupVisible && dx > touchSlop && dx > abs(dy)) {
                                    // Yield to HorizontalPager horizontal swipe without triggering the key.
                                    cancelled = true
                                    break
                                }
                                if (popupButton != null) {
                                    if (!isPopupVisible && change.position.y < 0f) {
                                        holdJob?.cancel()
                                        isPopupVisible = true
                                        change.consume()
                                    } else if (isPopupVisible && change.position.y >= 0f) {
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
                                    performExtraKeyHapticFeedback(hostView)
                                    latestOnExtraKeyClick(popupButton)
                                } else if (!longPressTriggered) {
                                    performExtraKeyHapticFeedback(hostView)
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
            .testTag("extra_key_${buttonInfo.key}"),
    ) {
        Text(
            text = label,
            color = textColor,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 13.sp,
                lineHeight = 16.sp,
                fontWeight = if (isHighlighted) FontWeight.Bold else FontWeight.Medium,
                letterSpacing = 0.2.sp,
            ),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            modifier = Modifier.graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            },
        )

        if (isPopupVisible && popupButton != null) {
            val popupLabel = if (allCaps) {
                popupButton.display.uppercase(Locale.getDefault())
            } else {
                popupButton.display
            }
            Popup(
                alignment = Alignment.TopCenter,
                offset = IntOffset(0, -popupOffsetY),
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
                        .testTag("extra_key_popup_${popupButton.key}"),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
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

@Composable
internal fun TerminalTextInputPage(
    textFieldState: TextFieldState,
    isPageActive: Boolean,
    focusTrigger: Int,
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
        BasicTextField(
            state = textFieldState,
            lineLimits = TextFieldLineLimits.SingleLine,
            textStyle = MonospaceValueTextStyle.copy(color = colorScheme.onSurface),
            cursorBrush = SolidColor(colorScheme.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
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
                .testTag("terminal_toolbar_text_input"),
            decorator = { innerTextField ->
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    innerTextField()
                }
            },
        )

        IconButton(
            onClick = submit,
            modifier = Modifier
                .size(36.dp)
                .testTag("terminal_toolbar_send_button"),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Send,
                contentDescription = stringResource(R.string.action_send_text_input),
                tint = colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

private fun performExtraKeyHapticFeedback(view: View) {
    // View.performHapticFeedback respects the system-wide touch feedback preference automatically.
    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
}

@Preview(showBackground = true, backgroundColor = 0xFF000000, widthDp = 412, heightDp = 75)
@Composable
private fun ExtraKeysPagePhonePreview() {
    val info = remember {
        ExtraKeysInfo(
            TermuxPropertyConstants.DEFAULT_IVALUE_EXTRA_KEYS,
            TermuxPropertyConstants.DEFAULT_IVALUE_EXTRA_KEYS_STYLE,
            ExtraKeysConstants.CONTROL_CHARS_ALIASES,
        )
    }
    ModernTermuxTheme {
        ExtraKeysPage(
            extraKeysInfo = info,
            allCaps = true,
            scrollLockActive = true,
            specialButtonStates = mapOf(
                SpecialButton.CTRL to SpecialKeyVisualState.ACTIVE,
                SpecialButton.ALT to SpecialKeyVisualState.LOCKED,
                SpecialButton.SHIFT to SpecialKeyVisualState.INACTIVE,
                SpecialButton.FN to SpecialKeyVisualState.INACTIVE,
            ),
            onToggleSpecial = {},
            onLongPressSpecial = {},
            onExtraKeyClick = {},
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF000000, widthDp = 840, heightDp = 75)
@Composable
private fun ExtraKeysPageTabletPreview() {
    val info = remember {
        ExtraKeysInfo(
            TermuxPropertyConstants.DEFAULT_IVALUE_EXTRA_KEYS,
            TermuxPropertyConstants.DEFAULT_IVALUE_EXTRA_KEYS_STYLE,
            ExtraKeysConstants.CONTROL_CHARS_ALIASES,
        )
    }
    ModernTermuxTheme {
        ExtraKeysPage(
            extraKeysInfo = info,
            allCaps = true,
            scrollLockActive = false,
            specialButtonStates = emptyMap(),
            onToggleSpecial = {},
            onLongPressSpecial = {},
            onExtraKeyClick = {},
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF000000, widthDp = 412, heightDp = 44)
@Composable
private fun TerminalTextInputPagePreview() {
    val state = remember { TextFieldState(initialText = "pkg upgrade") }
    ModernTermuxTheme {
        TerminalTextInputPage(
            textFieldState = state,
            isPageActive = false,
            focusTrigger = 0,
            onSendText = { true },
            onFocusChanged = {},
        )
    }
}
