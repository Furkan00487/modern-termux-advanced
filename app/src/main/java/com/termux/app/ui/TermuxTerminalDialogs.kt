package com.termux.app.ui

import android.os.Build
import android.view.View
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.termux.R
import com.termux.app.settings.theme.ModernTermuxTheme
import com.termux.app.settings.theme.MonospaceValueTextStyle
import com.termux.shared.termux.TermuxConstants
import com.termux.shared.webkit.TermuxWebViewHelper

/**
 * Reusable Compose overlay host for dialogs launched from {@link com.termux.app.TermuxActivity}.
 */
object TermuxTerminalDialogHost {
    @JvmStatic
    fun showStylingNotInstalled(
        composeView: ComposeView,
        onInstall: () -> Unit,
        onDismiss: () -> Unit,
    ) {
        composeView.setViewCompositionStrategy(
            ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed,
        )
        composeView.visibility = View.VISIBLE
        composeView.setContent {
            ModernTermuxTheme {
                StylingNotInstalledDialog(
                    onInstall = {
                        hide(composeView)
                        onInstall()
                    },
                    onDismiss = {
                        hide(composeView)
                        onDismiss()
                    },
                )
            }
        }
    }

    @JvmStatic
    fun showReportIssueConfirmation(
        composeView: ComposeView,
        onIncludeDebug: () -> Unit,
        onExcludeDebug: () -> Unit,
        onDismiss: () -> Unit,
    ) {
        composeView.setViewCompositionStrategy(
            ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed,
        )
        composeView.visibility = View.VISIBLE
        composeView.setContent {
            ModernTermuxTheme {
                ReportIssueConfirmationDialog(
                    onIncludeDebug = {
                        hide(composeView)
                        onIncludeDebug()
                    },
                    onExcludeDebug = {
                        hide(composeView)
                        onExcludeDebug()
                    },
                    onDismiss = {
                        hide(composeView)
                        onDismiss()
                    },
                )
            }
        }
    }

    @JvmStatic
    fun showKillSessionConfirmation(
        composeView: ComposeView,
        pid: Int,
        onConfirm: () -> Unit,
        onDismiss: () -> Unit,
    ) {
        composeView.setViewCompositionStrategy(
            ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed,
        )
        composeView.visibility = View.VISIBLE
        composeView.setContent {
            ModernTermuxTheme {
                KillSessionConfirmationDialog(
                    pid = pid,
                    onConfirm = {
                        hide(composeView)
                        onConfirm()
                    },
                    onDismiss = {
                        hide(composeView)
                        onDismiss()
                    },
                )
            }
        }
    }

    @JvmStatic
    fun showMaxTerminalsReached(
        composeView: ComposeView,
        onDismiss: () -> Unit,
    ) {
        composeView.setViewCompositionStrategy(
            ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed,
        )
        composeView.visibility = View.VISIBLE
        composeView.setContent {
            ModernTermuxTheme {
                MaxTerminalsReachedDialog(
                    onDismiss = {
                        hide(composeView)
                        onDismiss()
                    },
                )
            }
        }
    }

    @JvmStatic
    fun showMultiLinePaste(
        composeView: ComposeView,
        lineCount: Int,
        preview: String,
        hasUnclosedQuote: Boolean,
        onPasteNormal: () -> Unit,
        onPasteAsSpaces: () -> Unit,
        onDismiss: () -> Unit,
    ) {
        composeView.setViewCompositionStrategy(
            ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed,
        )
        composeView.visibility = View.VISIBLE
        composeView.setContent {
            ModernTermuxTheme {
                MultiLinePasteDialog(
                    lineCount = lineCount,
                    preview = preview,
                    hasUnclosedQuote = hasUnclosedQuote,
                    onPasteNormal = {
                        hide(composeView)
                        onPasteNormal()
                    },
                    onPasteAsSpaces = {
                        hide(composeView)
                        onPasteAsSpaces()
                    },
                    onDismiss = {
                        hide(composeView)
                        onDismiss()
                    },
                )
            }
        }
    }

    @JvmStatic
    fun showTerminalMenu(
        composeView: ComposeView,
        config: TerminalMenuConfig,
        onAction: (TerminalMenuAction) -> Unit,
        onToggleKeepScreenOn: () -> Boolean,
        onDismiss: () -> Unit,
        onAfterMenuClose: () -> Unit,
    ) {
        composeView.setViewCompositionStrategy(
            ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed,
        )
        composeView.visibility = View.VISIBLE
        composeView.setContent {
            ModernTermuxTheme {
                TerminalMoreMenuDialog(
                    config = config,
                    onAction = { action ->
                        hide(composeView)
                        onAction(action)
                        onAfterMenuClose()
                    },
                    onToggleKeepScreenOn = onToggleKeepScreenOn,
                    onDismiss = {
                        hide(composeView)
                        onDismiss()
                        onAfterMenuClose()
                    },
                )
            }
        }
    }

    @JvmStatic
    fun showUrlSelection(
        composeView: ComposeView,
        urls: List<String>,
        onCopyUrl: (String) -> Unit,
        onOpenUrl: (String) -> Unit,
        onDismiss: () -> Unit,
    ) {
        composeView.setViewCompositionStrategy(
            ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed,
        )
        composeView.visibility = View.VISIBLE
        composeView.setContent {
            ModernTermuxTheme {
                UrlSelectionDialog(
                    urls = urls,
                    onCopyUrl = onCopyUrl,
                    onOpenUrl = { url ->
                        hide(composeView)
                        onOpenUrl(url)
                    },
                    onDismiss = {
                        hide(composeView)
                        onDismiss()
                    },
                )
            }
        }
    }

    @JvmStatic
    fun showSessionNameDialog(
        composeView: ComposeView,
        @StringRes titleResId: Int,
        @StringRes confirmResId: Int,
        initialText: String?,
        @StringRes failsafeResId: Int?,
        onConfirm: (String) -> Unit,
        onFailsafe: ((String) -> Unit)?,
        onDismiss: () -> Unit,
    ) {
        composeView.setViewCompositionStrategy(
            ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed,
        )
        composeView.visibility = View.VISIBLE
        composeView.setContent {
            ModernTermuxTheme {
                SessionNameDialog(
                    title = stringResource(titleResId),
                    confirmLabel = stringResource(confirmResId),
                    initialText = initialText.orEmpty(),
                    failsafeLabel = failsafeResId?.let { stringResource(it) },
                    isRename = onFailsafe == null,
                    onConfirm = { text ->
                        hide(composeView)
                        onConfirm(text)
                    },
                    onFailsafe = onFailsafe?.let { callback ->
                        { text: String ->
                            hide(composeView)
                            callback(text)
                        }
                    },
                    onDismiss = {
                        hide(composeView)
                        onDismiss()
                    },
                )
            }
        }
    }

    @JvmStatic
    fun showBootstrapProgress(
        composeView: ComposeView,
        message: String,
    ) {
        composeView.setViewCompositionStrategy(
            ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed,
        )
        composeView.visibility = View.VISIBLE
        composeView.setContent {
            ModernTermuxTheme {
                BootstrapProgressDialog(message = message)
            }
        }
    }

    @JvmStatic
    fun showBootstrapError(
        composeView: ComposeView,
        title: String,
        message: String,
        technicalDetails: String?,
        confirmLabel: String,
        dismissLabel: String?,
        dismissOnOutsideOrBack: Boolean,
        onConfirm: () -> Unit,
        onDismiss: (() -> Unit)?,
    ) {
        composeView.setViewCompositionStrategy(
            ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed,
        )
        composeView.visibility = View.VISIBLE
        composeView.setContent {
            ModernTermuxTheme {
                BootstrapErrorDialog(
                    title = title,
                    message = message,
                    technicalDetails = technicalDetails,
                    confirmLabel = confirmLabel,
                    dismissLabel = dismissLabel,
                    dismissOnOutsideOrBack = dismissOnOutsideOrBack,
                    onConfirm = {
                        hide(composeView)
                        onConfirm()
                    },
                    onDismiss = onDismiss?.let { callback ->
                        {
                            hide(composeView)
                            callback()
                        }
                    },
                )
            }
        }
    }

    @JvmStatic
    fun hide(composeView: ComposeView?) {
        if (composeView == null) return
        composeView.setContent {}
        composeView.visibility = View.GONE
    }
}

@Composable
fun StylingNotInstalledDialog(
    onInstall: () -> Unit,
    onDismiss: () -> Unit,
) {
    val stylingHost = TermuxWebViewHelper.extractHostLabel(
        TermuxConstants.TERMUX_STYLING_FDROID_PACKAGE_URL,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("styling_not_installed_dialog"),
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        icon = {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(52.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Palette,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
        },
        title = {
            Text(
                text = stringResource(R.string.action_style_terminal),
                style = MaterialTheme.typography.headlineSmall,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.error_styling_not_installed),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "$stylingHost • ${TermuxConstants.TERMUX_STYLING_PACKAGE_NAME}",
                            style = MonospaceValueTextStyle,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onInstall,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.testTag("styling_install_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = stringResource(R.string.action_styling_install))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.testTag("styling_cancel_button"),
            ) {
                Text(text = stringResource(android.R.string.cancel))
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportIssueConfirmationDialog(
    onIncludeDebug: () -> Unit,
    onExcludeDebug: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("report_issue_confirm_dialog"),
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        icon = {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(52.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.BugReport,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
        },
        title = {
            Text(
                text = stringResource(R.string.action_report_issue),
                style = MaterialTheme.typography.headlineSmall,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.msg_add_termux_debug_info),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.report_confirm_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
            }
        },
        confirmButton = {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TextButton(
                    onClick = onDismiss,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.testTag("report_confirm_cancel_button"),
                ) {
                    Text(text = stringResource(R.string.action_report_cancel))
                }
                TextButton(
                    onClick = onExcludeDebug,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.testTag("report_confirm_exclude_debug_button"),
                ) {
                    Text(text = stringResource(R.string.action_report_exclude_debug))
                }
                TextButton(
                    onClick = onIncludeDebug,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.testTag("report_confirm_include_debug_button"),
                ) {
                    Text(text = stringResource(R.string.action_report_include_debug))
                }
            }
        },
    )
}

@Composable
fun KillSessionConfirmationDialog(
    pid: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("kill_session_dialog"),
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        icon = {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.size(52.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.PowerSettingsNew,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
        },
        title = {
            Text(
                text = stringResource(R.string.title_kill_process_dialog),
                style = MaterialTheme.typography.headlineSmall,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.title_confirm_kill_process),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Terminal,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.msg_kill_process_pid_badge, pid),
                            style = MonospaceValueTextStyle,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                shape = MaterialTheme.shapes.large,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.error,
                ),
                modifier = Modifier.testTag("kill_session_confirm_button"),
            ) {
                Text(text = stringResource(R.string.action_confirm_kill_process))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.testTag("kill_session_cancel_button"),
            ) {
                Text(text = stringResource(android.R.string.cancel))
            }
        },
    )
}

@Composable
fun MaxTerminalsReachedDialog(
    onDismiss: () -> Unit,
) {
    val extendedColors = ModernTermuxTheme.extendedColors

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("max_terminals_dialog"),
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        icon = {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = extendedColors.warningContainer,
                modifier = Modifier.size(52.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = extendedColors.warning,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
        },
        title = {
            Text(
                text = stringResource(R.string.title_max_terminals_reached),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
            )
        },
        text = {
            Text(
                text = stringResource(R.string.msg_max_terminals_reached),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.testTag("max_terminals_ok_button"),
            ) {
                Text(text = stringResource(android.R.string.ok))
            }
        },
    )
}

@Preview(showBackground = true, backgroundColor = 0xFF000000)
@Composable
private fun MaxTerminalsReachedDialogPreview() {
    ModernTermuxTheme {
        MaxTerminalsReachedDialog(onDismiss = {})
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MultiLinePasteDialog(
    lineCount: Int,
    preview: String,
    hasUnclosedQuote: Boolean,
    onPasteNormal: () -> Unit,
    onPasteAsSpaces: () -> Unit,
    onDismiss: () -> Unit,
) {
    val extendedColors = ModernTermuxTheme.extendedColors

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("multiline_paste_dialog"),
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        icon = {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = if (hasUnclosedQuote) {
                    extendedColors.warningContainer
                } else {
                    MaterialTheme.colorScheme.primaryContainer
                },
                modifier = Modifier.size(52.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (hasUnclosedQuote) {
                            Icons.Rounded.WarningAmber
                        } else {
                            Icons.Rounded.ContentPaste
                        },
                        contentDescription = null,
                        tint = if (hasUnclosedQuote) {
                            extendedColors.warning
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        },
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
        },
        title = {
            Text(
                text = stringResource(R.string.title_multiline_paste),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.msg_multiline_paste, lineCount),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (hasUnclosedQuote) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = extendedColors.warningContainer,
                        border = BorderStroke(1.dp, extendedColors.warning.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("multiline_paste_quote_warning"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = extendedColors.warning,
                                modifier = Modifier
                                    .padding(top = 1.dp)
                                    .size(18.dp),
                            )
                            Text(
                                text = stringResource(R.string.msg_multiline_paste_unclosed_quote_warning),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("multiline_paste_preview_box"),
                ) {
                    Text(
                        text = preview,
                        style = MonospaceValueTextStyle,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
            }
        },
        confirmButton = {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TextButton(
                    onClick = onDismiss,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.testTag("multiline_paste_cancel_button"),
                ) {
                    Text(text = stringResource(R.string.action_cancel))
                }
                TextButton(
                    onClick = onPasteAsSpaces,
                    shape = MaterialTheme.shapes.large,
                    colors = if (hasUnclosedQuote) {
                        ButtonDefaults.textButtonColors(
                            contentColor = extendedColors.warning,
                        )
                    } else {
                        ButtonDefaults.textButtonColors()
                    },
                    modifier = Modifier.testTag("multiline_paste_single_line_button"),
                ) {
                    Text(text = stringResource(R.string.action_paste_as_spaces))
                }
                TextButton(
                    onClick = onPasteNormal,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.testTag("multiline_paste_normal_button"),
                ) {
                    Text(text = stringResource(R.string.action_paste_normal))
                }
            }
        },
    )
}

@Preview(showBackground = true, backgroundColor = 0xFF000000)
@Composable
private fun MultiLinePasteDialogPreview() {
    ModernTermuxTheme {
        MultiLinePasteDialog(
            lineCount = 3,
            preview = "echo \"hello\"\nls -la\npwd",
            hasUnclosedQuote = false,
            onPasteNormal = {},
            onPasteAsSpaces = {},
            onDismiss = {},
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF000000)
@Composable
private fun MultiLinePasteDialogWarningPreview() {
    ModernTermuxTheme {
        MultiLinePasteDialog(
            lineCount = 2,
            preview = "echo \"hello\nworld\"",
            hasUnclosedQuote = true,
            onPasteNormal = {},
            onPasteAsSpaces = {},
            onDismiss = {},
        )
    }
}

enum class TerminalMenuAction {
    SELECT_URL,
    SHARE_TRANSCRIPT,
    SHARE_SELECTED_TEXT,
    COPY_SELECTED_TEXT_SINGLE_LINE,
    AUTOFILL_USERNAME,
    AUTOFILL_PASSWORD,
    RESET_TERMINAL,
    KILL_PROCESS,
    STYLING,
    HELP,
    SETTINGS,
    REPORT_ISSUE,
}

data class TerminalMenuConfig(
    val pid: Int,
    val isSessionRunning: Boolean,
    val hasSelectedText: Boolean,
    val autoFillEnabled: Boolean,
    val keepScreenOn: Boolean,
)

private data class TerminalMenuRow(
    val tag: String,
    val label: String,
    val icon: ImageVector,
    val action: TerminalMenuAction? = null,
    val enabled: Boolean = true,
    val isDestructive: Boolean = false,
    val isKeepScreenOnToggle: Boolean = false,
)

@Composable
fun TerminalMoreMenuDialog(
    config: TerminalMenuConfig,
    onAction: (TerminalMenuAction) -> Unit,
    onToggleKeepScreenOn: () -> Boolean,
    onDismiss: () -> Unit,
) {
    var keepScreenOn by remember(config.keepScreenOn) { mutableStateOf(config.keepScreenOn) }

    val rows = buildList {
        add(TerminalMenuRow("terminal_menu_item_select_url", stringResource(R.string.action_select_url), Icons.Rounded.Link, TerminalMenuAction.SELECT_URL))
        add(TerminalMenuRow("terminal_menu_item_share_transcript", stringResource(R.string.action_share_transcript), Icons.Rounded.Description, TerminalMenuAction.SHARE_TRANSCRIPT))
        if (config.hasSelectedText) {
            add(TerminalMenuRow("terminal_menu_item_share_selected", stringResource(R.string.action_share_selected_text), Icons.Rounded.Share, TerminalMenuAction.SHARE_SELECTED_TEXT))
            add(TerminalMenuRow("terminal_menu_item_copy_single_line", stringResource(R.string.action_copy_selected_text_single_line), Icons.Rounded.ContentCopy, TerminalMenuAction.COPY_SELECTED_TEXT_SINGLE_LINE))
        }
        if (config.autoFillEnabled) {
            add(TerminalMenuRow("terminal_menu_item_autofill_username", stringResource(R.string.action_autofill_username), Icons.Rounded.Person, TerminalMenuAction.AUTOFILL_USERNAME))
            add(TerminalMenuRow("terminal_menu_item_autofill_password", stringResource(R.string.action_autofill_password), Icons.Rounded.Key, TerminalMenuAction.AUTOFILL_PASSWORD))
        }
        add(TerminalMenuRow("terminal_menu_item_reset", stringResource(R.string.action_reset_terminal), Icons.Rounded.Refresh, TerminalMenuAction.RESET_TERMINAL))
        add(
            TerminalMenuRow(
                tag = "terminal_menu_item_kill_process",
                label = stringResource(R.string.action_kill_process, config.pid),
                icon = Icons.Rounded.PowerSettingsNew,
                action = TerminalMenuAction.KILL_PROCESS,
                enabled = config.isSessionRunning,
                isDestructive = true,
            ),
        )
        add(TerminalMenuRow("terminal_menu_item_style", stringResource(R.string.action_style_terminal), Icons.Rounded.Palette, TerminalMenuAction.STYLING))
        add(
            TerminalMenuRow(
                tag = "terminal_menu_item_keep_screen_on",
                label = stringResource(R.string.action_toggle_keep_screen_on),
                icon = Icons.Rounded.BrightnessHigh,
                isKeepScreenOnToggle = true,
            ),
        )
        add(TerminalMenuRow("terminal_menu_item_help", stringResource(R.string.action_open_help), Icons.AutoMirrored.Rounded.HelpOutline, TerminalMenuAction.HELP))
        add(TerminalMenuRow("terminal_menu_item_settings", stringResource(R.string.action_open_settings), Icons.Rounded.Settings, TerminalMenuAction.SETTINGS))
        add(TerminalMenuRow("terminal_menu_item_report_issue", stringResource(R.string.action_report_issue), Icons.Rounded.BugReport, TerminalMenuAction.REPORT_ISSUE))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("more_menu_dialog"),
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        title = {
            CompactDialogHeader(
                icon = Icons.Rounded.MoreHoriz,
                title = stringResource(R.string.title_more_menu_dialog),
            )
        },
        text = {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                ) {
                    rows.forEachIndexed { idx, row ->
                        when {
                            row.isDestructive -> {
                                val bgColor = if (row.enabled) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
                                }
                                val fgColor = if (row.enabled) {
                                    MaterialTheme.colorScheme.onError
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                                }
                                Surface(
                                    color = bgColor,
                                    contentColor = fgColor,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(
                                            if (row.enabled && row.action != null) {
                                                Modifier.clickable { onAction(row.action) }
                                            } else {
                                                Modifier
                                            },
                                        )
                                        .testTag(row.tag),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Icon(
                                            imageVector = row.icon,
                                            contentDescription = null,
                                            tint = fgColor,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Text(
                                            text = row.label,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = fgColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }

                            row.isKeepScreenOnToggle -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .toggleable(
                                            value = keepScreenOn,
                                            role = Role.Switch,
                                            onValueChange = { keepScreenOn = onToggleKeepScreenOn() },
                                        )
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                        .testTag(row.tag),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Icon(
                                        imageVector = row.icon,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = row.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Switch(
                                        checked = keepScreenOn,
                                        onCheckedChange = null,
                                        modifier = Modifier.testTag("terminal_menu_keep_screen_on_switch"),
                                    )
                                }
                            }

                            else -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clickable(enabled = row.enabled && row.action != null) {
                                            row.action?.let(onAction)
                                        }
                                        .alpha(if (row.enabled) 1f else 0.38f)
                                        .padding(horizontal = 12.dp, vertical = 10.dp)
                                        .testTag(row.tag),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Icon(
                                        imageVector = row.icon,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = row.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        if (idx < rows.lastIndex) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.testTag("more_menu_close_button"),
            ) {
                Text(text = stringResource(R.string.action_more_menu_close))
            }
        },
    )
}

@Composable
private fun CompactDialogHeader(
    icon: ImageVector,
    title: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(40.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
fun UrlSelectionDialog(
    urls: List<String>,
    onCopyUrl: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var copiedUrl by remember(urls) { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("url_selection_dialog"),
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        title = {
            CompactDialogHeader(
                icon = if (urls.isEmpty()) Icons.Rounded.LinkOff else Icons.Rounded.Link,
                title = stringResource(R.string.action_select_url),
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (urls.isEmpty()) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("url_selection_empty_state"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LinkOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = stringResource(R.string.title_select_url_none_found),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    Text(
                        text = stringResource(R.string.title_select_url_dialog),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp),
                    ) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            itemsIndexed(urls, key = { idx, url -> "$idx:$url" }) { idx, url ->
                                val isCopied = copiedUrl == url
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .clip(MaterialTheme.shapes.extraSmall)
                                            .clickable {
                                                copiedUrl = url
                                                onCopyUrl(url)
                                            }
                                            .padding(horizontal = 6.dp, vertical = 6.dp)
                                            .testTag("url_selection_item_$idx"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (isCopied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                            contentDescription = null,
                                            tint = if (isCopied) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Text(
                                            text = url,
                                            style = MonospaceValueTextStyle,
                                            color = if (isCopied) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }

                                    FilledTonalButton(
                                        onClick = { onOpenUrl(url) },
                                        shape = MaterialTheme.shapes.large,
                                        colors = ButtonDefaults.filledTonalButtonColors(
                                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        ),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                        modifier = Modifier.testTag("url_selection_open_$idx"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = stringResource(R.string.action_open_url),
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                        )
                                    }
                                }
                                if (idx < urls.lastIndex) {
                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.testTag("url_selection_close_button"),
            ) {
                Text(text = stringResource(R.string.action_more_menu_close))
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SessionNameDialog(
    title: String,
    confirmLabel: String,
    initialText: String,
    failsafeLabel: String?,
    isRename: Boolean,
    onConfirm: (String) -> Unit,
    onFailsafe: ((String) -> Unit)?,
    onDismiss: () -> Unit,
) {
    var fieldValue by remember(initialText) {
        mutableStateOf(
            TextFieldValue(
                text = initialText,
                selection = TextRange(initialText.length),
            ),
        )
    }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    val failsafeAction = if (!failsafeLabel.isNullOrBlank()) onFailsafe else null

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            decorFitsSystemWindows = Build.VERSION.SDK_INT < Build.VERSION_CODES.R,
        ),
        modifier = Modifier
            .imePadding()
            .testTag("session_name_dialog"),
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        icon = {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(52.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isRename) Icons.Rounded.Edit else Icons.Rounded.Terminal,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
        },
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
            ) {
                OutlinedTextField(
                    value = fieldValue,
                    onValueChange = { fieldValue = it },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    label = { Text(stringResource(R.string.session_name_input_label)) },
                    textStyle = MonospaceValueTextStyle.copy(color = MaterialTheme.colorScheme.onSurface),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onConfirm(fieldValue.text) }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        cursorColor = MaterialTheme.colorScheme.primary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .testTag("session_name_input"),
                )
            }
        },
        confirmButton = {
            if (failsafeAction != null && !failsafeLabel.isNullOrBlank()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    TextButton(
                        onClick = onDismiss,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier.testTag("session_name_cancel_button"),
                    ) {
                        Text(text = stringResource(android.R.string.cancel))
                    }
                    TextButton(
                        onClick = { failsafeAction(fieldValue.text) },
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier.testTag("session_name_failsafe_button"),
                    ) {
                        Text(text = failsafeLabel)
                    }
                    TextButton(
                        onClick = { onConfirm(fieldValue.text) },
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier.testTag("session_name_confirm_button"),
                    ) {
                        Text(text = confirmLabel)
                    }
                }
            } else {
                TextButton(
                    onClick = { onConfirm(fieldValue.text) },
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.testTag("session_name_confirm_button"),
                ) {
                    Text(text = confirmLabel)
                }
            }
        },
        dismissButton = if (failsafeAction != null) {
            null
        } else {
            {
                TextButton(
                    onClick = onDismiss,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.testTag("session_name_cancel_button"),
                ) {
                    Text(text = stringResource(android.R.string.cancel))
                }
            }
        },
    )
}
