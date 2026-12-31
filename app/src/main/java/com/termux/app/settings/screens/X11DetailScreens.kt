package com.termux.app.settings.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DisplaySettings
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mouse
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.settings.components.ChoicePickerDialog
import com.termux.app.settings.components.CustomResolutionDialog
import com.termux.app.settings.components.ExpressiveActionRow
import com.termux.app.settings.components.ExpressiveChoiceRow
import com.termux.app.settings.components.ExpressiveNavRow
import com.termux.app.settings.components.ExpressiveSliderRow
import com.termux.app.settings.components.ExpressiveSwitchRow
import com.termux.app.settings.components.ExtraKeysConfigDialog
import com.termux.app.settings.components.SettingsDetailTopBar
import com.termux.app.settings.components.SettingsGroupHeader
import com.termux.app.settings.components.SettingsInfoBanner
import com.termux.app.settings.components.SettingsSegmentedGroup
import com.termux.app.settings.data.ResolutionUpdateResult
import com.termux.app.settings.data.X11SettingsRules
import com.termux.app.settings.data.X11SettingsUiState
import com.termux.x11.R as X11R

private data class ChoiceDialogState(
    val key: String,
    val title: String,
    val selectedValue: String,
)

data class PreferenceHighlightRequest(
    val key: String,
    val id: Int,
)

private const val HIGHLIGHT_FLASH_COUNT = 3
private const val HIGHLIGHT_STEP_DURATION_MS = 250

@Stable
private class PreferenceHighlightState(
    private val listState: LazyListState,
    private val itemIndexForKey: (String) -> Int?,
) {
    private var nextId = 0
    private var localRequest by mutableStateOf<PreferenceHighlightRequest?>(null)
    private var activeKey by mutableStateOf<String?>(null)
    private val alpha = Animatable(0f)

    fun trigger(key: String) {
        nextId += 1
        localRequest = PreferenceHighlightRequest(key = key, id = nextId)
    }

    fun currentRequest(externalRequest: PreferenceHighlightRequest?): PreferenceHighlightRequest? = localRequest ?: externalRequest

    suspend fun run(
        request: PreferenceHighlightRequest,
        isExternal: Boolean,
        onExternalConsumed: () -> Unit,
    ) {
        val targetIndex = itemIndexForKey(request.key)
        if (targetIndex != null) {
            listState.animateScrollToItem(targetIndex)
        }
        activeKey = request.key
        try {
            alpha.snapTo(0f)
            repeat(HIGHLIGHT_FLASH_COUNT) {
                alpha.animateTo(1f, animationSpec = tween(HIGHLIGHT_STEP_DURATION_MS))
                alpha.animateTo(0f, animationSpec = tween(HIGHLIGHT_STEP_DURATION_MS))
            }
        } finally {
            activeKey = null
            if (isExternal) {
                onExternalConsumed()
            } else if (localRequest?.id == request.id) {
                localRequest = null
            }
        }
    }

    fun fractionFor(key: String): Float = if (activeKey == key) alpha.value else 0f
}

@Composable
private fun rememberPreferenceHighlightState(
    listState: LazyListState,
    externalRequest: PreferenceHighlightRequest?,
    onExternalConsumed: () -> Unit,
    itemIndexForKey: (String) -> Int?,
): PreferenceHighlightState {
    val state = remember(listState) { PreferenceHighlightState(listState, itemIndexForKey) }
    val request = state.currentRequest(externalRequest)
    val isExternal = request != null && request === externalRequest
    LaunchedEffect(request, isExternal) {
        if (request != null) {
            state.run(request, isExternal, onExternalConsumed)
        }
    }
    return state
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun X11OutputScreen(
    state: X11SettingsUiState,
    showBackButton: Boolean,
    onBack: () -> Unit,
    onSetBoolean: (String, Boolean) -> Unit,
    onSetList: (String, String) -> Unit,
    onSetDisplayScale: (Int) -> Int,
    onSetCustomResolution: (String) -> ResolutionUpdateResult,
    modifier: Modifier = Modifier,
    highlightRequest: PreferenceHighlightRequest? = null,
    onHighlightConsumed: () -> Unit = {},
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val listState = rememberLazyListState()
    val highlightState = rememberPreferenceHighlightState(
        listState = listState,
        externalRequest = highlightRequest,
        onExternalConsumed = onHighlightConsumed,
        itemIndexForKey = { key -> if (key == "displayResolutionMode") 0 else null },
    )
    var activeChoice by remember { mutableStateOf<ChoiceDialogState?>(null) }
    var showCustomResDialog by remember { mutableStateOf(false) }

    val displayItemsCount = buildList {
        if (state.hasHardwareAccelerationFeature) add("hardwareAcceleration")
        add("displayResolutionMode")
        if (state.isDisplayScaleVisible) add("displayScale")
        if (state.isDisplayExactVisible) add("displayResolutionExact")
        if (state.isDisplayCustomVisible) add("displayResolutionCustom")
        add("displayFilteringMode")
        add("adjustResolution")
        add("displayStretch")
    }.size
    val windowItemsCount = if (state.hideCutoutAvailable) 6 else 5

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            SettingsDetailTopBar(
                title = stringResource(X11R.string.lorie_pref_output),
                sectionBadge = stringResource(R.string.settings_section_x11),
                showBackButton = showBackButton,
                onBack = onBack,
                scrollBehavior = scrollBehavior,
            )
        },
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "display_scaling_group") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingsGroupHeader(stringResource(R.string.settings_group_x11_display))
                    SettingsSegmentedGroup {
                        var idx = 0
                        if (state.hasHardwareAccelerationFeature) {
                            ExpressiveSwitchRow(
                                title = stringResource(X11R.string.lorie_pref_hardware_acceleration),
                                summary = stringResource(X11R.string.lorie_pref_hardware_acceleration_summary),
                                checked = state.hardwareAcceleration,
                                onCheckedChange = { onSetBoolean("hardwareAcceleration", it) },
                                icon = Icons.Rounded.Speed,
                                index = idx++,
                                count = displayItemsCount,
                            )
                        }
                        val modeTitle = stringResource(X11R.string.lorie_pref_displayResolutionMode)
                        ExpressiveChoiceRow(
                            title = modeTitle,
                            currentLabel = state.labelForChoice("displayResolutionMode", state.displayResolutionMode),
                            icon = Icons.Rounded.DisplaySettings,
                            index = idx++,
                            count = displayItemsCount,
                            highlightFraction = highlightState.fractionFor("displayResolutionMode"),
                            modifier = Modifier.testTag("pref_displayResolutionMode"),
                            onClick = {
                                activeChoice = ChoiceDialogState(
                                    key = "displayResolutionMode",
                                    title = modeTitle,
                                    selectedValue = state.displayResolutionMode,
                                )
                            },
                        )
                        if (state.isDisplayScaleVisible) {
                            ExpressiveSliderRow(
                                title = stringResource(X11R.string.lorie_pref_displayScale),
                                value = state.displayScale,
                                valueRange = X11SettingsRules.DISPLAY_SCALE_MIN..X11SettingsRules.DISPLAY_SCALE_MAX,
                                step = 10,
                                onValueCommitted = { onSetDisplayScale(it).let { } },
                                snapTransform = X11SettingsRules::snapDisplayScale,
                                index = idx++,
                                count = displayItemsCount,
                            )
                        }
                        if (state.isDisplayExactVisible) {
                            val exactTitle = stringResource(X11R.string.lorie_pref_displayResolutionExact)
                            ExpressiveChoiceRow(
                                title = exactTitle,
                                currentLabel = state.labelForChoice("displayResolutionExact", state.displayResolutionExact),
                                icon = Icons.Rounded.AspectRatio,
                                index = idx++,
                                count = displayItemsCount,
                                onClick = {
                                    activeChoice = ChoiceDialogState(
                                        key = "displayResolutionExact",
                                        title = exactTitle,
                                        selectedValue = state.displayResolutionExact,
                                    )
                                },
                            )
                        }
                        if (state.isDisplayCustomVisible) {
                            ExpressiveActionRow(
                                title = stringResource(X11R.string.lorie_pref_displayResolutionCustom),
                                valueBadge = state.displayResolutionCustom,
                                icon = Icons.Rounded.Edit,
                                index = idx++,
                                count = displayItemsCount,
                                onClick = { showCustomResDialog = true },
                            )
                        }
                        val filteringTitle = stringResource(X11R.string.lorie_pref_displayFilteringMode)
                        ExpressiveChoiceRow(
                            title = filteringTitle,
                            currentLabel = state.labelForChoice("displayFilteringMode", state.displayFilteringMode),
                            icon = Icons.Rounded.Tune,
                            index = idx++,
                            count = displayItemsCount,
                            onClick = {
                                activeChoice = ChoiceDialogState(
                                    key = "displayFilteringMode",
                                    title = filteringTitle,
                                    selectedValue = state.displayFilteringMode,
                                )
                            },
                        )
                        ExpressiveSwitchRow(
                            title = stringResource(X11R.string.lorie_pref_adjustResolution),
                            summary = if (!state.isDisplayStretchEnabled) {
                                stringResource(X11R.string.lorie_pref_summary_requiresExactOrCustom)
                            } else {
                                null
                            },
                            checked = state.effectiveAdjustResolution,
                            enabled = state.isDisplayStretchEnabled,
                            onCheckedChange = { onSetBoolean("adjustResolution", it) },
                            onDisabledClick = { highlightState.trigger("displayResolutionMode") },
                            icon = Icons.Rounded.ScreenRotation,
                            index = idx++,
                            count = displayItemsCount,
                        )
                        ExpressiveSwitchRow(
                            title = stringResource(X11R.string.lorie_pref_displayStretch),
                            summary = if (!state.isDisplayStretchEnabled) {
                                stringResource(X11R.string.lorie_pref_summary_requiresExactOrCustom)
                            } else {
                                null
                            },
                            checked = state.effectiveDisplayStretch,
                            enabled = state.isDisplayStretchEnabled,
                            onCheckedChange = { onSetBoolean("displayStretch", it) },
                            onDisabledClick = { highlightState.trigger("displayResolutionMode") },
                            icon = Icons.Rounded.AspectRatio,
                            index = idx,
                            count = displayItemsCount,
                        )
                    }
                }
            }

            item(key = "window_power_group") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingsGroupHeader(stringResource(R.string.settings_group_x11_window))
                    SettingsSegmentedGroup {
                        var idx = 0
                        ExpressiveSwitchRow(
                            title = stringResource(X11R.string.lorie_pref_Reseed),
                            summary = stringResource(X11R.string.lorie_pref_Reseed_summary),
                            checked = state.reseed,
                            onCheckedChange = { onSetBoolean("Reseed", it) },
                            icon = Icons.Rounded.Keyboard,
                            index = idx++,
                            count = windowItemsCount,
                        )
                        ExpressiveSwitchRow(
                            title = stringResource(X11R.string.lorie_pref_PIP),
                            summary = stringResource(X11R.string.lorie_pref_PIP_summary),
                            checked = state.pip,
                            onCheckedChange = { onSetBoolean("PIP", it) },
                            icon = Icons.Rounded.PictureInPictureAlt,
                            index = idx++,
                            count = windowItemsCount,
                        )
                        ExpressiveSwitchRow(
                            title = stringResource(X11R.string.lorie_pref_fullscreen),
                            summary = stringResource(X11R.string.lorie_pref_fullscreen_summary),
                            checked = state.fullscreen,
                            onCheckedChange = { onSetBoolean("fullscreen", it) },
                            icon = Icons.Rounded.Fullscreen,
                            index = idx++,
                            count = windowItemsCount,
                        )
                        val orientationTitle = stringResource(X11R.string.lorie_pref_forceOrientation)
                        ExpressiveChoiceRow(
                            title = orientationTitle,
                            currentLabel = state.labelForChoice("forceOrientation", state.forceOrientation),
                            icon = Icons.Rounded.ScreenRotation,
                            index = idx++,
                            count = windowItemsCount,
                            onClick = {
                                activeChoice = ChoiceDialogState(
                                    key = "forceOrientation",
                                    title = orientationTitle,
                                    selectedValue = state.forceOrientation,
                                )
                            },
                        )
                        if (state.hideCutoutAvailable) {
                            ExpressiveSwitchRow(
                                title = stringResource(X11R.string.lorie_pref_hideCutout),
                                checked = state.hideCutout,
                                onCheckedChange = { onSetBoolean("hideCutout", it) },
                                icon = Icons.Rounded.Fullscreen,
                                index = idx++,
                                count = windowItemsCount,
                            )
                        }
                        val timeoutTitle = stringResource(X11R.string.lorie_pref_screenIdleTimeout)
                        ExpressiveChoiceRow(
                            title = timeoutTitle,
                            currentLabel = state.labelForChoice("screenIdleTimeout", state.screenIdleTimeout),
                            icon = Icons.Rounded.Timer,
                            index = idx,
                            count = windowItemsCount,
                            onClick = {
                                activeChoice = ChoiceDialogState(
                                    key = "screenIdleTimeout",
                                    title = timeoutTitle,
                                    selectedValue = state.screenIdleTimeout,
                                )
                            },
                        )
                    }
                }
            }

            if (state.hasScreenIdleConflict) {
                item(key = "screen_idle_conflict_warning") {
                    SettingsInfoBanner(
                        title = stringResource(X11R.string.lorie_pref_screenIdleTimeout),
                        message = stringResource(
                            X11R.string.lorie_pref_summary_screenIdleTimeoutConflict,
                            state.systemTimeoutFormatted,
                        ),
                        icon = Icons.Rounded.Warning,
                        isWarning = true,
                    )
                }
            }
        }
    }

    activeChoice?.let { choice ->
        ChoicePickerDialog(
            title = choice.title,
            options = state.choiceOptionsByKey[choice.key].orEmpty(),
            selectedValue = choice.selectedValue,
            onSelect = { selected -> onSetList(choice.key, selected) },
            onDismiss = { activeChoice = null },
        )
    }

    if (showCustomResDialog) {
        CustomResolutionDialog(
            initialValue = state.displayResolutionCustom,
            onSave = { onSetCustomResolution(it) == ResolutionUpdateResult.Saved },
            onDismiss = { showCustomResDialog = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun X11PointerScreen(
    state: X11SettingsUiState,
    showBackButton: Boolean,
    onBack: () -> Unit,
    onSetBoolean: (String, Boolean) -> Unit,
    onSetList: (String, String) -> Unit,
    onSetInt: (String, Int) -> Unit,
    modifier: Modifier = Modifier,
    onExplainDisplayResolutionMode: () -> Unit = {},
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val listState = rememberLazyListState()
    val highlightState = rememberPreferenceHighlightState(
        listState = listState,
        externalRequest = null,
        onExternalConsumed = {},
        itemIndexForKey = { key -> if (key == "touchMode") 0 else null },
    )
    var activeChoice by remember { mutableStateOf<ChoiceDialogState?>(null) }

    val touchCount = 3 + if (state.stylusAvailable) 3 else 0
    val mouseCount = 6 + if (state.pointerCaptureAvailable) 1 else 0

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            SettingsDetailTopBar(
                title = stringResource(X11R.string.lorie_pref_pointer),
                sectionBadge = stringResource(R.string.settings_section_x11),
                showBackButton = showBackButton,
                onBack = onBack,
                scrollBehavior = scrollBehavior,
            )
        },
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "touch_stylus_group") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingsGroupHeader(stringResource(R.string.settings_group_x11_touch))
                    SettingsSegmentedGroup {
                        var idx = 0
                        val touchTitle = stringResource(X11R.string.lorie_pref_touchMode)
                        ExpressiveChoiceRow(
                            title = touchTitle,
                            currentLabel = state.labelForChoice("touchMode", state.touchMode),
                            icon = Icons.Rounded.TouchApp,
                            index = idx++,
                            count = touchCount,
                            highlightFraction = highlightState.fractionFor("touchMode"),
                            modifier = Modifier.testTag("pref_touchMode"),
                            onClick = {
                                activeChoice = ChoiceDialogState(
                                    key = "touchMode",
                                    title = touchTitle,
                                    selectedValue = state.touchMode,
                                )
                            },
                        )
                        ExpressiveSwitchRow(
                            title = stringResource(X11R.string.lorie_pref_scaleTouchpad),
                            summary = if (!state.isScaleTouchpadEnabled) {
                                stringResource(X11R.string.lorie_pref_summary_requiresTrackpadAndNative)
                            } else {
                                null
                            },
                            checked = state.effectiveScaleTouchpad,
                            enabled = state.isScaleTouchpadEnabled,
                            onCheckedChange = { onSetBoolean("scaleTouchpad", it) },
                            onDisabledClick = {
                                if (state.touchMode != "1") {
                                    highlightState.trigger("touchMode")
                                } else {
                                    onExplainDisplayResolutionMode()
                                }
                            },
                            icon = Icons.Rounded.AspectRatio,
                            index = idx++,
                            count = touchCount,
                        )
                        if (state.stylusAvailable) {
                            ExpressiveSwitchRow(
                                title = stringResource(X11R.string.lorie_pref_showStylusClickOverride),
                                summary = stringResource(X11R.string.lorie_pref_showStylusClickOverride_summary),
                                checked = state.showStylusClickOverride,
                                onCheckedChange = { onSetBoolean("showStylusClickOverride", it) },
                                icon = Icons.Rounded.Draw,
                                index = idx++,
                                count = touchCount,
                            )
                            ExpressiveSwitchRow(
                                title = stringResource(X11R.string.lorie_pref_stylusIsMouse),
                                summary = stringResource(X11R.string.lorie_pref_stylusIsMouse_summary),
                                checked = state.stylusIsMouse,
                                onCheckedChange = { onSetBoolean("stylusIsMouse", it) },
                                icon = Icons.Rounded.Draw,
                                index = idx++,
                                count = touchCount,
                            )
                            ExpressiveSwitchRow(
                                title = stringResource(X11R.string.lorie_pref_stylusButtonContactModifierMode),
                                summary = stringResource(X11R.string.lorie_pref_stylusButtonContactModifierMode_summary),
                                checked = state.stylusButtonContactModifierMode,
                                onCheckedChange = { onSetBoolean("stylusButtonContactModifierMode", it) },
                                icon = Icons.Rounded.Draw,
                                index = idx++,
                                count = touchCount,
                            )
                        }
                        ExpressiveSwitchRow(
                            title = stringResource(X11R.string.lorie_pref_showMouseHelper),
                            summary = stringResource(X11R.string.lorie_pref_showMouseHelper_summary),
                            checked = state.effectiveShowMouseHelper,
                            enabled = state.isMouseHelperEnabled,
                            onCheckedChange = { onSetBoolean("showMouseHelper", it) },
                            onDisabledClick = { highlightState.trigger("touchMode") },
                            icon = Icons.Rounded.Mouse,
                            index = idx,
                            count = touchCount,
                        )
                    }
                }
            }

            item(key = "mouse_input_group") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingsGroupHeader(stringResource(R.string.settings_group_x11_mouse))
                    SettingsSegmentedGroup {
                        var idx = 0
                        if (state.pointerCaptureAvailable) {
                            ExpressiveSwitchRow(
                                title = stringResource(X11R.string.lorie_pref_pointerCapture),
                                summary = stringResource(X11R.string.lorie_pref_pointerCapture_summary),
                                checked = state.pointerCapture,
                                onCheckedChange = { onSetBoolean("pointerCapture", it) },
                                icon = Icons.Rounded.Mouse,
                                index = idx++,
                                count = mouseCount,
                            )
                        }
                        val transformTitle = stringResource(X11R.string.lorie_pref_transformCapturedPointer)
                        ExpressiveChoiceRow(
                            title = transformTitle,
                            currentLabel = state.labelForChoice("transformCapturedPointer", state.transformCapturedPointer),
                            icon = Icons.Rounded.Tune,
                            index = idx++,
                            count = mouseCount,
                            onClick = {
                                activeChoice = ChoiceDialogState(
                                    key = "transformCapturedPointer",
                                    title = transformTitle,
                                    selectedValue = state.transformCapturedPointer,
                                )
                            },
                        )
                        ExpressiveSliderRow(
                            title = stringResource(X11R.string.lorie_pref_capturedPointerSpeedFactor),
                            value = state.capturedPointerSpeedFactor,
                            valueRange = X11SettingsRules.POINTER_SPEED_MIN..X11SettingsRules.POINTER_SPEED_MAX,
                            step = 1,
                            onValueCommitted = { onSetInt("capturedPointerSpeedFactor", it) },
                            index = idx++,
                            count = mouseCount,
                        )
                        ExpressiveSwitchRow(
                            title = stringResource(X11R.string.lorie_pref_tapToMove),
                            checked = state.tapToMove,
                            onCheckedChange = { onSetBoolean("tapToMove", it) },
                            icon = Icons.Rounded.TouchApp,
                            index = idx++,
                            count = mouseCount,
                        )
                        ExpressiveSwitchRow(
                            title = stringResource(X11R.string.lorie_pref_invertScrolling),
                            summary = stringResource(X11R.string.lorie_pref_invertScrolling_summary),
                            checked = state.invertScrolling,
                            onCheckedChange = { onSetBoolean("invertScrolling", it) },
                            icon = Icons.Rounded.SwapVert,
                            index = idx++,
                            count = mouseCount,
                        )
                        ExpressiveSwitchRow(
                            title = stringResource(X11R.string.lorie_pref_ignoreGamepadEvents),
                            summary = stringResource(X11R.string.lorie_pref_ignoreGamepadEvents_summary),
                            checked = state.ignoreGamepadEvents,
                            onCheckedChange = { onSetBoolean("ignoreGamepadEvents", it) },
                            icon = Icons.Rounded.SportsEsports,
                            index = idx++,
                            count = mouseCount,
                        )
                        ExpressiveSwitchRow(
                            title = stringResource(X11R.string.lorie_pref_zoomFollowsCursor),
                            checked = state.zoomFollowsCursor,
                            onCheckedChange = { onSetBoolean("zoomFollowsCursor", it) },
                            icon = Icons.Rounded.ZoomIn,
                            index = idx,
                            count = mouseCount,
                        )
                    }
                }
            }
        }
    }

    activeChoice?.let { choice ->
        ChoicePickerDialog(
            title = choice.title,
            options = state.choiceOptionsByKey[choice.key].orEmpty(),
            selectedValue = choice.selectedValue,
            onSelect = { selected -> onSetList(choice.key, selected) },
            onDismiss = { activeChoice = null },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun X11KeyboardScreen(
    state: X11SettingsUiState,
    showBackButton: Boolean,
    onBack: () -> Unit,
    onOpenEkBar: () -> Unit,
    onSetBoolean: (String, Boolean) -> Unit,
    onSetList: (String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val listState = rememberLazyListState()
    val highlightState = rememberPreferenceHighlightState(
        listState = listState,
        externalRequest = null,
        onExternalConsumed = {},
        itemIndexForKey = { key -> if (key == "dexMetaKeyCapture") 1 else null },
    )
    var activeChoice by remember { mutableStateOf<ChoiceDialogState?>(null) }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            SettingsDetailTopBar(
                title = stringResource(X11R.string.lorie_pref_kbd),
                sectionBadge = stringResource(R.string.settings_section_x11),
                showBackButton = showBackButton,
                onBack = onBack,
                scrollBehavior = scrollBehavior,
            )
        },
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "kbd_bars_hardware") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingsGroupHeader(stringResource(R.string.settings_group_x11_kbd_bars))
                    SettingsSegmentedGroup {
                        val kbdModeTitle = stringResource(X11R.string.lorie_pref_showAdditionalKbd)
                        ExpressiveChoiceRow(
                            title = kbdModeTitle,
                            currentLabel = state.labelForChoice("additionalKbdMode", state.additionalKbdMode),
                            icon = Icons.Rounded.Keyboard,
                            index = 0,
                            count = 6,
                            onClick = {
                                activeChoice = ChoiceDialogState(
                                    key = "additionalKbdMode",
                                    title = kbdModeTitle,
                                    selectedValue = state.additionalKbdMode,
                                )
                            },
                        )
                        ExpressiveNavRow(
                            title = stringResource(X11R.string.lorie_pref_ekbar),
                            trailingBadge = "${state.opacityEKBar}%",
                            icon = Icons.Rounded.Tune,
                            index = 1,
                            count = 6,
                            onClick = onOpenEkBar,
                        )
                        ExpressiveSwitchRow(
                            title = stringResource(X11R.string.lorie_pref_showIMEWhileExternalConnected),
                            summary = stringResource(X11R.string.lorie_pref_showIMEWhileExternalConnected_summary),
                            checked = state.showIMEWhileExternalConnected,
                            onCheckedChange = { onSetBoolean("showIMEWhileExternalConnected", it) },
                            icon = Icons.Rounded.Keyboard,
                            index = 2,
                            count = 6,
                        )
                        ExpressiveSwitchRow(
                            title = stringResource(X11R.string.lorie_pref_preferScancodes),
                            summary = stringResource(X11R.string.lorie_pref_preferScancodes_summary),
                            checked = state.preferScancodes,
                            onCheckedChange = { onSetBoolean("preferScancodes", it) },
                            icon = Icons.Rounded.Keyboard,
                            index = 3,
                            count = 6,
                        )
                        ExpressiveSwitchRow(
                            title = stringResource(X11R.string.lorie_pref_hardwareKbdScancodesWorkaround),
                            summary = stringResource(X11R.string.lorie_pref_hardwareKbdScancodesWorkaround_summary),
                            checked = state.hardwareKbdScancodesWorkaround,
                            onCheckedChange = { onSetBoolean("hardwareKbdScancodesWorkaround", it) },
                            icon = Icons.Rounded.Keyboard,
                            index = 4,
                            count = 6,
                        )
                        ExpressiveSwitchRow(
                            title = stringResource(X11R.string.lorie_pref_enforceCharBasedInput),
                            summary = stringResource(X11R.string.lorie_pref_enforceCharBasedInput_summary),
                            checked = state.enforceCharBasedInput,
                            onCheckedChange = { onSetBoolean("enforceCharBasedInput", it) },
                            icon = Icons.Rounded.Keyboard,
                            index = 5,
                            count = 6,
                        )
                    }
                }
            }

            if (state.dexAvailable) {
                item(key = "kbd_intercept_dex") {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        SettingsGroupHeader(stringResource(R.string.settings_group_x11_kbd_intercept))
                        SettingsSegmentedGroup {
                            ExpressiveSwitchRow(
                                title = stringResource(X11R.string.lorie_pref_dexMetaKeyCapture),
                                summary = stringResource(X11R.string.lorie_pref_dexMetaKeyCapture_summary),
                                checked = state.dexMetaKeyCapture,
                                onCheckedChange = { onSetBoolean("dexMetaKeyCapture", it) },
                                highlightFraction = highlightState.fractionFor("dexMetaKeyCapture"),
                                modifier = Modifier.testTag("pref_dexMetaKeyCapture"),
                                icon = Icons.Rounded.Tv,
                                index = 0,
                                count = 2,
                            )
                            ExpressiveSwitchRow(
                                title = stringResource(X11R.string.lorie_pref_pauseKeyInterceptingWithEsc),
                                summary = if (!state.isPauseEscEnabled) {
                                    stringResource(X11R.string.lorie_pref_summary_requiresIntercepting)
                                } else {
                                    null
                                },
                                checked = state.effectivePauseKeyInterceptingWithEsc,
                                enabled = state.isPauseEscEnabled,
                                onCheckedChange = { onSetBoolean("pauseKeyInterceptingWithEsc", it) },
                                onDisabledClick = { highlightState.trigger("dexMetaKeyCapture") },
                                icon = Icons.Rounded.Keyboard,
                                index = 1,
                                count = 2,
                            )
                        }
                    }
                }
            }
        }
    }

    activeChoice?.let { choice ->
        ChoicePickerDialog(
            title = choice.title,
            options = state.choiceOptionsByKey[choice.key].orEmpty(),
            selectedValue = choice.selectedValue,
            onSelect = { selected -> onSetList(choice.key, selected) },
            onDismiss = { activeChoice = null },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun X11ExtraKeysBarScreen(
    state: X11SettingsUiState,
    showBackButton: Boolean,
    onBack: () -> Unit,
    onSetBoolean: (String, Boolean) -> Unit,
    onSetList: (String, String) -> Unit,
    onSetInt: (String, Int) -> Unit,
    onSaveExtraKeysConfig: (String) -> Unit,
    onResetExtraKeysConfig: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val listState = rememberLazyListState()
    val highlightState = rememberPreferenceHighlightState(
        listState = listState,
        externalRequest = null,
        onExternalConsumed = {},
        itemIndexForKey = { key -> if (key == "hideEKBarWithoutIme") 0 else null },
    )
    var activeChoice by remember { mutableStateOf<ChoiceDialogState?>(null) }
    var showExtraKeysDialog by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            SettingsDetailTopBar(
                title = stringResource(X11R.string.lorie_pref_ekbar),
                sectionBadge = stringResource(R.string.settings_section_x11),
                showBackButton = showBackButton,
                onBack = onBack,
                scrollBehavior = scrollBehavior,
            )
        },
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "ekbar_layout_group") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingsGroupHeader(stringResource(R.string.settings_group_x11_ekbar_layout))
                    SettingsSegmentedGroup {
                        val layoutCount = if (state.hideEKBarWithoutImeAvailable) 6 else 5
                        var idx = 0
                        ExpressiveSwitchRow(
                            title = stringResource(X11R.string.lorie_pref_adjustHeightForEK),
                            summary = if (!state.isAdjustHeightForEkEnabled) {
                                stringResource(X11R.string.lorie_pref_summary_followsReseed)
                            } else {
                                null
                            },
                            checked = state.effectiveAdjustHeightForEK,
                            enabled = state.isAdjustHeightForEkEnabled,
                            onCheckedChange = { onSetBoolean("adjustHeightForEK", it) },
                            onDisabledClick = if (state.hideEKBarWithoutImeAvailable) {
                                { highlightState.trigger("hideEKBarWithoutIme") }
                            } else {
                                null
                            },
                            icon = Icons.Rounded.AspectRatio,
                            index = idx++,
                            count = layoutCount,
                        )
                        if (state.hideEKBarWithoutImeAvailable) {
                            ExpressiveSwitchRow(
                                title = stringResource(X11R.string.lorie_pref_hideEKBarWithoutIme),
                                summary = stringResource(X11R.string.lorie_pref_hideEKBarWithoutIme_summary),
                                checked = state.hideEKBarWithoutIme,
                                onCheckedChange = { onSetBoolean("hideEKBarWithoutIme", it) },
                                highlightFraction = highlightState.fractionFor("hideEKBarWithoutIme"),
                                modifier = Modifier.testTag("pref_hideEKBarWithoutIme"),
                                icon = Icons.Rounded.Keyboard,
                                index = idx++,
                                count = layoutCount,
                            )
                        }
                        ExpressiveSwitchRow(
                            title = stringResource(X11R.string.lorie_pref_useTermuxEKBarBehaviour),
                            summary = stringResource(X11R.string.lorie_pref_useTermuxEKBarBehaviour_summary),
                            checked = state.useTermuxEKBarBehaviour,
                            onCheckedChange = { onSetBoolean("useTermuxEKBarBehaviour", it) },
                            icon = Icons.Rounded.TouchApp,
                            index = idx++,
                            count = layoutCount,
                        )
                        val posTitle = stringResource(X11R.string.lorie_pref_ekbarPosition)
                        ExpressiveChoiceRow(
                            title = posTitle,
                            currentLabel = state.labelForChoice("ekbarPosition", state.ekbarPosition),
                            icon = Icons.Rounded.Tune,
                            index = idx++,
                            count = layoutCount,
                            onClick = {
                                activeChoice = ChoiceDialogState(
                                    key = "ekbarPosition",
                                    title = posTitle,
                                    selectedValue = state.ekbarPosition,
                                )
                            },
                        )
                        ExpressiveSwitchRow(
                            title = stringResource(X11R.string.lorie_pref_ekbarPositionIgnoreOrientation),
                            checked = state.ekbarPositionIgnoreOrientation,
                            onCheckedChange = { onSetBoolean("ekbarPositionIgnoreOrientation", it) },
                            icon = Icons.Rounded.ScreenRotation,
                            index = idx++,
                            count = layoutCount,
                        )
                        ExpressiveSliderRow(
                            title = stringResource(X11R.string.lorie_pref_opacityEKBar),
                            value = state.opacityEKBar,
                            valueRange = X11SettingsRules.EKBAR_OPACITY_MIN..X11SettingsRules.EKBAR_OPACITY_MAX,
                            step = 1,
                            onValueCommitted = { onSetInt("opacityEKBar", it) },
                            index = idx,
                            count = layoutCount,
                        )
                    }
                }
            }

            item(key = "ekbar_keys_group") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingsGroupHeader(stringResource(R.string.settings_group_x11_ekbar_keys))
                    SettingsSegmentedGroup {
                        ExpressiveActionRow(
                            title = stringResource(X11R.string.lorie_pref_extra_keys_config),
                            summary = state.extraKeysConfig.lineSequence().firstOrNull().orEmpty(),
                            icon = Icons.Rounded.Edit,
                            index = 0,
                            count = 1,
                            onClick = { showExtraKeysDialog = true },
                        )
                    }
                }
            }
        }
    }

    activeChoice?.let { choice ->
        ChoicePickerDialog(
            title = choice.title,
            options = state.choiceOptionsByKey[choice.key].orEmpty(),
            selectedValue = choice.selectedValue,
            onSelect = { selected -> onSetList(choice.key, selected) },
            onDismiss = { activeChoice = null },
        )
    }

    if (showExtraKeysDialog) {
        ExtraKeysConfigDialog(
            initialConfig = state.extraKeysConfig,
            onSave = onSaveExtraKeysConfig,
            onReset = onResetExtraKeysConfig,
            onDismiss = { showExtraKeysDialog = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun X11OtherScreen(
    state: X11SettingsUiState,
    showBackButton: Boolean,
    onBack: () -> Unit,
    onSetBoolean: (String, Boolean) -> Unit,
    onSetList: (String, String) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenUserActions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var activeChoice by remember { mutableStateOf<ChoiceDialogState?>(null) }
    val totalCount = 4 + if (state.notificationPermissionVisible) 1 else 0

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            SettingsDetailTopBar(
                title = stringResource(X11R.string.lorie_pref_other),
                sectionBadge = stringResource(R.string.settings_section_x11),
                showBackButton = showBackButton,
                onBack = onBack,
                scrollBehavior = scrollBehavior,
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "other_actions_group") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingsGroupHeader(stringResource(R.string.settings_group_x11_other_actions))
                    SettingsSegmentedGroup {
                        var idx = 0
                        ExpressiveSwitchRow(
                            title = stringResource(X11R.string.lorie_pref_clipboardEnable),
                            summary = stringResource(R.string.settings_clipboard_sync_summary),
                            checked = state.clipboardEnable,
                            onCheckedChange = { onSetBoolean("clipboardEnable", it) },
                            icon = Icons.Rounded.ContentPaste,
                            index = idx++,
                            count = totalCount,
                        )
                        val bellTitle = stringResource(X11R.string.lorie_pref_bellBehaviour)
                        ExpressiveChoiceRow(
                            title = bellTitle,
                            summary = stringResource(X11R.string.lorie_pref_bellBehaviour_summary),
                            currentLabel = state.labelForChoice("bellBehaviour", state.bellBehaviour),
                            icon = Icons.AutoMirrored.Rounded.VolumeUp,
                            index = idx++,
                            count = totalCount,
                            onClick = {
                                activeChoice = ChoiceDialogState(
                                    key = "bellBehaviour",
                                    title = bellTitle,
                                    selectedValue = state.bellBehaviour,
                                )
                            },
                        )
                        if (state.notificationPermissionVisible) {
                            ExpressiveActionRow(
                                title = stringResource(X11R.string.lorie_pref_requestNotificationPermission),
                                summary = stringResource(R.string.settings_notification_permission_summary),
                                valueBadge = stringResource(R.string.settings_grant),
                                icon = Icons.Rounded.Notifications,
                                index = idx++,
                                count = totalCount,
                                onClick = onRequestNotificationPermission,
                            )
                        }
                        ExpressiveNavRow(
                            title = stringResource(X11R.string.lorie_pref_configureResponseToUserActions),
                            icon = Icons.Rounded.Gesture,
                            index = idx++,
                            count = totalCount,
                            onClick = onOpenUserActions,
                        )
                        ExpressiveSwitchRow(
                            title = stringResource(X11R.string.lorie_pref_storeSecondaryDisplayPreferencesSeparately),
                            summary = stringResource(X11R.string.lorie_pref_storeSecondaryDisplayPreferencesSeparately_summary),
                            checked = state.storeSecondaryDisplayPreferencesSeparately,
                            onCheckedChange = { onSetBoolean("storeSecondaryDisplayPreferencesSeparately", it) },
                            icon = Icons.Rounded.Tv,
                            index = idx,
                            count = totalCount,
                        )
                    }
                }
            }
        }
    }

    activeChoice?.let { choice ->
        ChoicePickerDialog(
            title = choice.title,
            options = state.choiceOptionsByKey[choice.key].orEmpty(),
            selectedValue = choice.selectedValue,
            onSelect = { selected -> onSetList(choice.key, selected) },
            onDismiss = { activeChoice = null },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun X11UserActionsScreen(
    state: X11SettingsUiState,
    showBackButton: Boolean,
    onBack: () -> Unit,
    onSetList: (String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var activeChoice by remember { mutableStateOf<ChoiceDialogState?>(null) }

    val actionEntries = listOf(
        Triple("swipeUpAction", stringResource(X11R.string.lorie_pref_swipeUpAction), state.swipeUpAction),
        Triple("swipeDownAction", stringResource(X11R.string.lorie_pref_swipeDownAction), state.swipeDownAction),
        Triple("volumeUpAction", stringResource(X11R.string.lorie_pref_volumeUpAction), state.volumeUpAction),
        Triple("volumeDownAction", stringResource(X11R.string.lorie_pref_volumeDownAction), state.volumeDownAction),
        Triple("backButtonAction", stringResource(X11R.string.lorie_pref_backButtonAction), state.backButtonAction),
        Triple("notificationTapAction", stringResource(X11R.string.lorie_pref_notificationTapAction), state.notificationTapAction),
        Triple("notificationButton0Action", stringResource(X11R.string.lorie_pref_notificationButton0Action), state.notificationButton0Action),
        Triple("notificationButton1Action", stringResource(X11R.string.lorie_pref_notificationButton1Action), state.notificationButton1Action),
        Triple("mediaKeysAction", stringResource(X11R.string.lorie_pref_mediaKeysAction), state.mediaKeysAction),
    )

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            SettingsDetailTopBar(
                title = stringResource(X11R.string.lorie_pref_userActions),
                sectionBadge = stringResource(R.string.settings_section_x11),
                showBackButton = showBackButton,
                onBack = onBack,
                scrollBehavior = scrollBehavior,
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "user_actions_group") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingsGroupHeader(stringResource(X11R.string.lorie_pref_configureResponseToUserActions))
                    SettingsSegmentedGroup {
                        actionEntries.forEachIndexed { idx, (key, title, currentValue) ->
                            val icon = when (key) {
                                "volumeUpAction" -> Icons.AutoMirrored.Rounded.VolumeUp

                                "volumeDownAction" -> Icons.AutoMirrored.Rounded.VolumeDown

                                "backButtonAction" -> Icons.AutoMirrored.Rounded.ArrowBack

                                "notificationTapAction",
                                "notificationButton0Action",
                                "notificationButton1Action",
                                -> Icons.Rounded.Notifications

                                "mediaKeysAction" -> Icons.Rounded.Speed

                                else -> Icons.Rounded.Gesture
                            }
                            ExpressiveChoiceRow(
                                title = title,
                                currentLabel = state.labelForChoice(key, currentValue),
                                icon = icon,
                                index = idx,
                                count = actionEntries.size,
                                onClick = {
                                    activeChoice = ChoiceDialogState(
                                        key = key,
                                        title = title,
                                        selectedValue = currentValue,
                                    )
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    activeChoice?.let { choice ->
        ChoicePickerDialog(
            title = choice.title,
            options = state.choiceOptionsByKey[choice.key].orEmpty(),
            selectedValue = choice.selectedValue,
            onSelect = { selected -> onSetList(choice.key, selected) },
            onDismiss = { activeChoice = null },
        )
    }
}
