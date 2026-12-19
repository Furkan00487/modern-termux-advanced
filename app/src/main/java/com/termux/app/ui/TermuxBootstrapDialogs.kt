package com.termux.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.termux.R
import com.termux.app.settings.theme.ModernTermuxTheme
import com.termux.app.settings.theme.MonospaceValueTextStyle

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BootstrapProgressDialog(
    message: String,
) {
    AlertDialog(
        onDismissRequest = {},
        modifier = Modifier.testTag("bootstrap_progress_dialog"),
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
        ),
        confirmButton = {},
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ContainedLoadingIndicator(
                    modifier = Modifier
                        .size(64.dp)
                        .testTag("bootstrap_loading_indicator"),
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    indicatorColor = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
            }
        },
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BootstrapErrorDialog(
    title: String,
    message: String,
    technicalDetails: String?,
    confirmLabel: String,
    dismissLabel: String? = null,
    dismissOnOutsideOrBack: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    var detailsExpanded by rememberSaveable(technicalDetails) { mutableStateOf(false) }
    val displayDetails = remember(technicalDetails) {
        technicalDetails?.let(::formatTechnicalDetailsForDisplay)
    }

    AlertDialog(
        onDismissRequest = {
            if (dismissOnOutsideOrBack) {
                onDismiss?.invoke()
            }
        },
        modifier = Modifier.testTag("bootstrap_error_dialog"),
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        properties = DialogProperties(
            dismissOnBackPress = dismissOnOutsideOrBack,
            dismissOnClickOutside = dismissOnOutsideOrBack,
        ),
        icon = {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.size(52.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
        },
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (!technicalDetails.isNullOrBlank()) {
                    val detailsLabel = stringResource(R.string.bootstrap_technical_details)
                    val copiedToast = stringResource(R.string.msg_bootstrap_details_copied)
                    val toggleShape = MaterialTheme.shapes.medium

                    Surface(
                        shape = toggleShape,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(toggleShape)
                            .clickable { detailsExpanded = !detailsExpanded }
                            .testTag("bootstrap_details_toggle"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = detailsLabel,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Icon(
                                imageVector = if (detailsExpanded) {
                                    Icons.Rounded.ExpandLess
                                } else {
                                    Icons.Rounded.ExpandMore
                                },
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = detailsExpanded,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("bootstrap_details_box"),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                ) {
                                    TextButton(
                                        onClick = {
                                            val clipboard = ContextCompat.getSystemService(
                                                context,
                                                ClipboardManager::class.java,
                                            )
                                            val clip = ClipData.newPlainText(
                                                detailsLabel,
                                                technicalDetails,
                                            )
                                            clipboard?.setPrimaryClip(clip)
                                            if (Build.VERSION.SDK_INT <
                                                Build.VERSION_CODES.TIRAMISU
                                            ) {
                                                Toast.makeText(
                                                    context,
                                                    copiedToast,
                                                    Toast.LENGTH_SHORT,
                                                ).show()
                                            }
                                        },
                                        contentPadding = PaddingValues(
                                            horizontal = 8.dp,
                                            vertical = 4.dp,
                                        ),
                                        modifier = Modifier.testTag("bootstrap_details_copy"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ContentCopy,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(R.string.settings_copy),
                                            style = MaterialTheme.typography.labelLarge,
                                        )
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 220.dp)
                                        .verticalScroll(rememberScrollState()),
                                ) {
                                    SelectionContainer {
                                        Text(
                                            text = displayDetails ?: technicalDetails,
                                            style = MonospaceValueTextStyle,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                modifier = Modifier.testTag("bootstrap_error_confirm_button"),
            ) {
                Text(text = confirmLabel)
            }
        },
        dismissButton = dismissLabel?.let { label ->
            {
                TextButton(
                    onClick = { onDismiss?.invoke() },
                    modifier = Modifier.testTag("bootstrap_error_dismiss_button"),
                ) {
                    Text(text = label)
                }
            }
        },
    )
}

private val MARKDOWN_HEADING_REGEX = Regex("(?m)^#{1,6}\\s+")
private val MARKDOWN_FENCE_REGEX = Regex("(?m)^```[^\\n]*\\n?")

private fun formatTechnicalDetailsForDisplay(raw: String): String = raw
    .replace(MARKDOWN_FENCE_REGEX, "")
    .replace(MARKDOWN_HEADING_REGEX, "")
    .replace("**", "")
    .replace("`", "")
    .trim()

@Preview(showBackground = true, backgroundColor = 0xFF000000)
@Composable
private fun BootstrapProgressDialogPreview() {
    ModernTermuxTheme {
        BootstrapProgressDialog(message = "Başlangıç paketleri güncelleniyor…")
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF000000)
@Composable
private fun BootstrapErrorDialogPreview() {
    ModernTermuxTheme {
        BootstrapErrorDialog(
            title = "Termux Başlangıç Hatası",
            message = "Termux başlangıç paketlerini yükleyemedi.",
            technicalDetails = "Error: Permission denied at /data/data/com.termux/files/usr",
            confirmLabel = "Yeniden dene",
            dismissLabel = "Durdur",
            onConfirm = {},
            onDismiss = {},
        )
    }
}
