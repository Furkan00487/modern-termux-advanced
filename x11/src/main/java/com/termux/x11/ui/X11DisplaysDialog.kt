package com.termux.x11.ui

import android.view.View
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DesktopAccessDisabled
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.termux.x11.R
import com.termux.x11.ui.theme.X11MonospaceValueTextStyle
import com.termux.x11.ui.theme.X11Theme
import java.util.TreeMap
import java.util.function.Consumer

data class X11DisplayEntry(
    val tag: String,
    val isPending: Boolean,
)

/**
 * Reusable Compose overlay host for dialogs launched from {@link com.termux.x11.MainActivity}.
 */
object X11DisplaysDialogHost {
    @JvmStatic
    fun collectEntries(
        activeTags: Collection<String>,
        pendingTags: Collection<String>,
        currentTag: String,
    ): List<X11DisplayEntry> {
        val merged = TreeMap<String, Boolean>()
        for (pendingTag in pendingTags) {
            if (pendingTag.isNotEmpty() && pendingTag != currentTag) {
                merged[pendingTag] = true
            }
        }
        // Live windows always take precedence over pending connections for the same tag.
        for (activeTag in activeTags) {
            if (activeTag.isNotEmpty() && activeTag != currentTag) {
                merged[activeTag] = false
            }
        }
        return merged.map { (tag, isPending) -> X11DisplayEntry(tag = tag, isPending = isPending) }
    }

    @JvmStatic
    fun showDisplaysDialog(
        composeView: ComposeView,
        entries: List<X11DisplayEntry>,
        onSelectDisplay: Consumer<String>,
        onDismiss: Runnable,
    ) {
        composeView.setViewCompositionStrategy(
            ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed,
        )
        composeView.visibility = View.VISIBLE
        composeView.setContent {
            X11Theme {
                X11DisplaysDialog(
                    entries = entries,
                    onSelectDisplay = { selectedTag ->
                        hide(composeView)
                        onSelectDisplay.accept(selectedTag)
                    },
                    onDismiss = {
                        hide(composeView)
                        onDismiss.run()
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun X11DisplaysDialog(
    entries: List<X11DisplayEntry>,
    onSelectDisplay: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("x11_displays_dialog"),
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        title = {
            X11CompactDialogHeader(
                icon = Icons.Rounded.DesktopWindows,
                title = stringResource(R.string.displays_dialog_title),
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (entries.isEmpty()) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("x11_displays_empty_state"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DesktopAccessDisabled,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = stringResource(R.string.displays_dialog_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp),
                    ) {
                        LazyColumn(modifier = Modifier.fillMaxWidth()) {
                            itemsIndexed(entries, key = { _, entry -> entry.tag }) { idx, entry ->
                                X11DisplayRow(
                                    entry = entry,
                                    index = idx,
                                    onClick = { onSelectDisplay(entry.tag) },
                                )
                                if (idx < entries.lastIndex) {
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
                modifier = Modifier.testTag("x11_displays_cancel_button"),
            ) {
                Text(text = stringResource(android.R.string.cancel))
            }
        },
    )
}

@Composable
private fun X11CompactDialogHeader(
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
private fun X11DisplayRow(
    entry: X11DisplayEntry,
    index: Int,
    onClick: () -> Unit,
) {
    val badgeContainer = if (entry.isPending) {
        X11Theme.extendedColors.warningContainer
    } else {
        MaterialTheme.colorScheme.primaryContainer
    }
    val badgeContent = if (entry.isPending) {
        X11Theme.extendedColors.warning
    } else {
        MaterialTheme.colorScheme.onPrimaryContainer
    }
    val iconTint = if (entry.isPending) {
        X11Theme.extendedColors.warning
    } else {
        MaterialTheme.colorScheme.primary
    }
    val badgeLabel = stringResource(
        if (entry.isPending) {
            R.string.displays_dialog_status_pending
        } else {
            R.string.displays_dialog_status_open
        },
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("x11_display_item_$index"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.DesktopWindows,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = entry.tag,
            style = X11MonospaceValueTextStyle,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = badgeContainer,
            modifier = Modifier.testTag("x11_display_badge_$index"),
        ) {
            Text(
                text = badgeLabel,
                style = MaterialTheme.typography.labelMedium,
                color = badgeContent,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF000000)
@Composable
private fun X11DisplaysDialogPreview() {
    X11Theme {
        X11DisplaysDialog(
            entries = listOf(
                X11DisplayEntry(tag = "desktop-main", isPending = false),
                X11DisplayEntry(tag = "secondary-1", isPending = true),
            ),
            onSelectDisplay = {},
            onDismiss = {},
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF000000)
@Composable
private fun X11DisplaysDialogEmptyPreview() {
    X11Theme {
        X11DisplaysDialog(
            entries = emptyList(),
            onSelectDisplay = {},
            onDismiss = {},
        )
    }
}
