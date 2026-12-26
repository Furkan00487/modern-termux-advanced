package com.termux.x11.ui

import android.os.SystemClock
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.termux.ui.theme.ModernTermuxTheme
import com.termux.x11.R
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Compose host for the disconnected X11 screen in {@link com.termux.x11.MainActivity}.
 */
object X11StubHost {
    @JvmStatic
    fun bind(
        composeView: ComposeView?,
        onOpenPreferences: Runnable,
        onOpenDisplays: Runnable,
        onOpenHelp: Runnable,
        onExit: Runnable,
    ) {
        if (composeView == null) return
        composeView.setViewCompositionStrategy(
            ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed,
        )
        composeView.setContent {
            ModernTermuxTheme {
                X11StubScreen(
                    onOpenPreferences = onOpenPreferences::run,
                    onOpenDisplays = onOpenDisplays::run,
                    onOpenHelp = onOpenHelp::run,
                    onExit = onExit::run,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun X11StubScreen(
    onOpenPreferences: () -> Unit,
    onOpenDisplays: () -> Unit,
    onOpenHelp: () -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val preferencesLabel = stringResource(R.string.preferences_button_text)
    val displaysLabel = stringResource(R.string.displays_button_text)
    val helpLabel = stringResource(R.string.help_button_text)
    val helpTooltip = stringResource(R.string.help_button_upstream_content_description)
    val exitLabel = stringResource(R.string.exit_button_text)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colorScheme.background)
            .safeDrawingPadding()
            .testTag("x11_stub_screen"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            X11LogoHero()

            Spacer(modifier = Modifier.height(16.dp))

            X11ConnectionStatusBadge()

            Spacer(modifier = Modifier.height(28.dp))

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                X11StubActionItem(
                    icon = Icons.Rounded.Settings,
                    label = preferencesLabel,
                    tooltip = preferencesLabel,
                    containerColor = colorScheme.surfaceContainerHigh,
                    contentColor = colorScheme.onSurface,
                    labelColor = colorScheme.onSurfaceVariant,
                    testTag = "x11_stub_preferences_button",
                    onClick = onOpenPreferences,
                )
                X11StubActionItem(
                    icon = Icons.Rounded.DesktopWindows,
                    label = displaysLabel,
                    tooltip = displaysLabel,
                    containerColor = colorScheme.surfaceContainerHigh,
                    contentColor = colorScheme.onSurface,
                    labelColor = colorScheme.onSurfaceVariant,
                    testTag = "x11_stub_displays_button",
                    onClick = onOpenDisplays,
                )
                X11StubActionItem(
                    icon = Icons.AutoMirrored.Rounded.HelpOutline,
                    label = helpLabel,
                    tooltip = helpTooltip,
                    containerColor = colorScheme.surfaceContainerHigh,
                    contentColor = colorScheme.onSurface,
                    labelColor = colorScheme.onSurfaceVariant,
                    testTag = "x11_stub_help_button",
                    onClick = onOpenHelp,
                )
                X11StubActionItem(
                    icon = Icons.AutoMirrored.Rounded.Logout,
                    label = exitLabel,
                    tooltip = exitLabel,
                    containerColor = colorScheme.errorContainer,
                    contentColor = colorScheme.onErrorContainer,
                    labelColor = colorScheme.error,
                    testTag = "x11_stub_exit_button",
                    onClick = onExit,
                )
            }
        }
    }
}

@Composable
private fun X11LogoHero() {
    val glowColor = ModernTermuxTheme.extendedColors.cyanGlow
    Box(
        modifier = Modifier
            .size(156.dp)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(glowColor, Color.Transparent),
                        center = center,
                        radius = size.minDimension * 0.5f,
                    ),
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_x11_icon),
            contentDescription = stringResource(R.string.x11_stub_logo_content_description),
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .size(120.dp)
                .testTag("x11_stub_logo"),
        )
    }
}

@Composable
private fun X11ConnectionStatusBadge() {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, colorScheme.outlineVariant),
        modifier = Modifier.testTag("x11_stub_status_badge"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(color = colorScheme.outline, shape = CircleShape),
            )
            Text(
                text = stringResource(R.string.not_connected),
                style = MaterialTheme.typography.labelLarge,
                color = colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private val X11StubButtonDefaultCorner = 28.dp
private val X11StubButtonPressedCorner = 12.dp
private const val X11_STUB_BUTTON_MIN_PRESSED_HOLD_MS = 100L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun X11StubActionItem(
    icon: ImageVector,
    label: String,
    tooltip: String,
    containerColor: Color,
    contentColor: Color,
    labelColor: Color,
    testTag: String,
    onClick: () -> Unit,
) {
    var visuallyPressed by remember { mutableStateOf(false) }
    val releaseSpec = MaterialTheme.motionScheme.fastSpatialSpec<Dp>()
    val cornerRadius by animateDpAsState(
        targetValue = if (visuallyPressed) X11StubButtonPressedCorner else X11StubButtonDefaultCorner,
        animationSpec = if (visuallyPressed) snap() else releaseSpec,
        label = "x11_stub_button_corner",
    )
    val scope = rememberCoroutineScope()

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        TooltipBox(
            positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
            tooltip = {
                PlainTooltip(
                    modifier = Modifier.semantics {
                        liveRegion = LiveRegionMode.Assertive
                        paneTitle = tooltip
                    },
                ) {
                    Text(text = tooltip)
                }
            },
            state = rememberTooltipState(),
        ) {
            Surface(
                onClick = onClick,
                shape = RectangleShape,
                color = containerColor,
                contentColor = contentColor,
                modifier = Modifier
                    .size(56.dp)
                    .graphicsLayer {
                        shape = RoundedCornerShape(cornerRadius)
                        clip = true
                    }
                    .pointerInput(Unit) {
                        var releaseJob: Job? = null
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            releaseJob?.cancel()
                            val downTime = SystemClock.uptimeMillis()
                            visuallyPressed = true
                            waitForUpOrCancellation(pass = PointerEventPass.Initial)
                            releaseJob = scope.launch {
                                val elapsed = SystemClock.uptimeMillis() - downTime
                                val remaining = (X11_STUB_BUTTON_MIN_PRESSED_HOLD_MS - elapsed).coerceAtLeast(0L)
                                if (remaining > 0L) delay(remaining)
                                visuallyPressed = false
                            }
                        }
                    }
                    .semantics { role = Role.Button }
                    .testTag(testTag),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = tooltip,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { hideFromAccessibility() },
        )
    }
}

@Preview(name = "Phone", widthDp = 390, heightDp = 844, showBackground = true, backgroundColor = 0xFF000000)
@Composable
private fun X11StubScreenPhonePreview() {
    ModernTermuxTheme {
        X11StubScreen(
            onOpenPreferences = {},
            onOpenDisplays = {},
            onOpenHelp = {},
            onExit = {},
        )
    }
}

@Preview(name = "Landscape", widthDp = 800, heightDp = 360, showBackground = true, backgroundColor = 0xFF000000)
@Composable
private fun X11StubScreenLandscapePreview() {
    ModernTermuxTheme {
        X11StubScreen(
            onOpenPreferences = {},
            onOpenDisplays = {},
            onOpenHelp = {},
            onExit = {},
        )
    }
}
