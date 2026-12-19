package com.termux.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.settings.theme.ModernTermuxTheme
import com.termux.app.settings.theme.MonospaceValueTextStyle

data class DrawerSessionItem(
    val handle: String,
    val index: Int,
    val name: String,
    val title: String,
    val isCurrent: Boolean,
    val isRunning: Boolean,
    val exitStatus: Int,
)

class TermuxDrawerStateHolder {
    var sessions by mutableStateOf<List<DrawerSessionItem>>(emptyList())
        private set

    var scrollToIndex by mutableStateOf<Int?>(null)
        private set

    var scrollTrigger by mutableIntStateOf(0)
        private set

    var isToolbarVisible by mutableStateOf(false)
        private set

    fun updateSessions(items: List<DrawerSessionItem>) {
        sessions = items.toList()
    }

    fun updateToolbarVisible(visible: Boolean) {
        isToolbarVisible = visible
    }

    fun requestScrollTo(index: Int) {
        scrollToIndex = index
        scrollTrigger++
    }

    fun consumeScrollRequest() {
        scrollToIndex = null
    }
}

interface TermuxDrawerCallbacks {
    fun onSelectSession(index: Int)
    fun onRenameSession(index: Int)
    fun onNewSession()
    fun onNewNamedSession()
    fun onToggleKeyboard()
    fun onToggleToolbar()
    fun onOpenX11()
    fun onOpenX11Settings()
    fun onOpenSettings()
}

object TermuxDrawerHost {
    @JvmStatic
    fun bind(
        composeView: ComposeView,
        stateHolder: TermuxDrawerStateHolder,
        callbacks: TermuxDrawerCallbacks,
    ) {
        composeView.setViewCompositionStrategy(
            ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed,
        )
        composeView.setContent {
            ModernTermuxTheme {
                TermuxDrawerPanel(
                    sessions = stateHolder.sessions,
                    isToolbarVisible = stateHolder.isToolbarVisible,
                    scrollToIndex = stateHolder.scrollToIndex,
                    scrollTrigger = stateHolder.scrollTrigger,
                    onConsumeScrollRequest = stateHolder::consumeScrollRequest,
                    onSelectSession = callbacks::onSelectSession,
                    onRenameSession = callbacks::onRenameSession,
                    onNewSession = callbacks::onNewSession,
                    onNewNamedSession = callbacks::onNewNamedSession,
                    onToggleKeyboard = callbacks::onToggleKeyboard,
                    onToggleToolbar = callbacks::onToggleToolbar,
                    onOpenX11 = callbacks::onOpenX11,
                    onOpenX11Settings = callbacks::onOpenX11Settings,
                    onOpenSettings = callbacks::onOpenSettings,
                )
            }
        }
    }
}

private val ActionButtonShape = RoundedCornerShape(14.dp)

@Composable
fun TermuxDrawerPanel(
    sessions: List<DrawerSessionItem>,
    isToolbarVisible: Boolean,
    scrollToIndex: Int?,
    scrollTrigger: Int,
    onConsumeScrollRequest: () -> Unit,
    onSelectSession: (Int) -> Unit,
    onRenameSession: (Int) -> Unit,
    onNewSession: () -> Unit,
    onNewNamedSession: () -> Unit,
    onToggleKeyboard: () -> Unit,
    onToggleToolbar: () -> Unit,
    onOpenX11: () -> Unit,
    onOpenX11Settings: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val unnamedLabel = stringResource(R.string.drawer_session_unnamed)
    val runningLabel = stringResource(R.string.drawer_session_running)
    val renameLabel = stringResource(R.string.drawer_action_rename_session)
    val namedSessionLabel = stringResource(R.string.drawer_action_named_session)
    val x11SettingsLabel = stringResource(R.string.drawer_action_x11_settings)
    val openSettingsLabel = stringResource(R.string.action_open_settings)

    LaunchedEffect(scrollTrigger, sessions.size) {
        val target = scrollToIndex ?: return@LaunchedEffect
        if (target in sessions.indices) {
            listState.animateScrollToItem(target)
            onConsumeScrollRequest()
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .testTag("termux_drawer_panel"),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
    ) {
        Row(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            ) {
                DrawerHeader(
                    x11SettingsLabel = x11SettingsLabel,
                    openSettingsLabel = openSettingsLabel,
                    onOpenX11 = onOpenX11,
                    onOpenX11Settings = onOpenX11Settings,
                    onOpenSettings = onOpenSettings,
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("drawer_sessions_list"),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
                ) {
                    itemsIndexed(
                        items = sessions,
                        key = { _, item -> item.handle },
                        contentType = { _, _ -> "session" },
                    ) { idx, item ->
                        val statusText = if (item.isRunning) {
                            runningLabel
                        } else {
                            stringResource(R.string.drawer_session_exited, item.exitStatus)
                        }
                        DrawerSessionRow(
                            item = item,
                            indexInList = idx,
                            totalCount = sessions.size,
                            unnamedLabel = unnamedLabel,
                            statusText = statusText,
                            renameLabel = renameLabel,
                            onSelect = { onSelectSession(item.index) },
                            onRename = { onRenameSession(item.index) },
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                DrawerBottomActions(
                    namedSessionLabel = namedSessionLabel,
                    isToolbarVisible = isToolbarVisible,
                    onNewSession = onNewSession,
                    onNewNamedSession = onNewNamedSession,
                    onToggleKeyboard = onToggleKeyboard,
                    onToggleToolbar = onToggleToolbar,
                )
            }

            VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@Composable
private fun DrawerHeader(
    x11SettingsLabel: String,
    openSettingsLabel: String,
    onOpenX11: () -> Unit,
    onOpenX11Settings: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.drawer_sessions_header),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )

        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.height(40.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp))
                        .combinedClickable(
                            role = Role.Button,
                            onClick = onOpenX11,
                            onLongClick = onOpenX11Settings,
                            onLongClickLabel = x11SettingsLabel,
                        )
                        .padding(start = 12.dp, end = 10.dp)
                        .testTag("drawer_x11_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(com.termux.x11.R.drawable.ic_x11_icon),
                        contentDescription = "Termux:X11",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(22.dp),
                    )
                }

                VerticalDivider(
                    modifier = Modifier.height(20.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )

                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(topEnd = 20.dp, bottomEnd = 20.dp))
                        .clickable(role = Role.Button, onClick = onOpenX11Settings)
                        .padding(start = 9.dp, end = 11.dp)
                        .testTag("drawer_x11_settings_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = x11SettingsLabel,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onOpenSettings)
                .testTag("drawer_settings_button"),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = openSettingsLabel,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun DrawerSessionRow(
    item: DrawerSessionItem,
    indexInList: Int,
    totalCount: Int,
    unnamedLabel: String,
    statusText: String,
    renameLabel: String,
    onSelect: () -> Unit,
    onRename: () -> Unit,
) {
    val topRadius = if (indexInList == 0) 24.dp else 6.dp
    val bottomRadius = if (indexInList == totalCount - 1) 24.dp else 6.dp
    val cardShape = RoundedCornerShape(
        topStart = topRadius,
        topEnd = topRadius,
        bottomStart = bottomRadius,
        bottomEnd = bottomRadius,
    )
    val failedExit = !item.isRunning && item.exitStatus != 0
    val containerColor = if (item.isCurrent) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }
    val headlineColor = when {
        failedExit -> MaterialTheme.colorScheme.error
        item.isCurrent -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    val secondaryColor = when {
        failedExit -> MaterialTheme.colorScheme.error.copy(alpha = 0.85f)
        item.isCurrent -> MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val iconBadgeColor = if (item.isCurrent) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.20f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val displayName = item.name.ifBlank { unnamedLabel }
    val showTitle = item.title.isNotBlank() && item.title != item.name

    Surface(
        shape = cardShape,
        color = containerColor,
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .semantics { selected = item.isCurrent }
            .combinedClickable(
                role = Role.Button,
                onClick = onSelect,
                onLongClick = onRename,
                onLongClickLabel = renameLabel,
            )
            .testTag("drawer_session_item_${item.index}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = iconBadgeColor,
                modifier = Modifier.size(38.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Terminal,
                        contentDescription = null,
                        tint = if (failedExit) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "[${item.index + 1}] $displayName",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = if (item.isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                    color = headlineColor,
                    textDecoration = if (item.isRunning) TextDecoration.None else TextDecoration.LineThrough,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (showTitle) {
                    Text(
                        text = item.title,
                        style = MonospaceValueTextStyle.copy(
                            fontSize = MaterialTheme.typography.bodySmall.fontSize,
                            lineHeight = MaterialTheme.typography.bodySmall.lineHeight,
                        ),
                        color = secondaryColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = secondaryColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            IconButton(
                onClick = onRename,
                modifier = Modifier
                    .size(40.dp)
                    .testTag("drawer_session_rename_${item.index}"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = renameLabel,
                    tint = secondaryColor,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun DrawerBottomActions(
    namedSessionLabel: String,
    isToolbarVisible: Boolean,
    onNewSession: () -> Unit,
    onNewNamedSession: () -> Unit,
    onToggleKeyboard: () -> Unit,
    onToggleToolbar: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = ActionButtonShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(ActionButtonShape)
                    .combinedClickable(
                        role = Role.Button,
                        onClick = onNewSession,
                        onLongClick = onNewNamedSession,
                        onLongClickLabel = namedSessionLabel,
                    )
                    .testTag("drawer_new_session_button"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.action_new_session),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Surface(
                shape = ActionButtonShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .size(48.dp)
                    .clip(ActionButtonShape)
                    .semantics { contentDescription = namedSessionLabel }
                    .clickable(role = Role.Button, onClick = onNewNamedSession)
                    .testTag("drawer_new_named_session_button"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        Surface(
            shape = ActionButtonShape,
            color = Color.Transparent,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(ActionButtonShape)
                .combinedClickable(
                    role = Role.Button,
                    onClick = onToggleKeyboard,
                    onLongClick = onToggleToolbar,
                )
                .testTag("drawer_toggle_keyboard_button"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Keyboard,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.action_toggle_soft_keyboard),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        val toolbarLabel = stringResource(
            if (isToolbarVisible) {
                R.string.drawer_action_disable_toolbar
            } else {
                R.string.drawer_action_enable_toolbar
            },
        )
        Surface(
            shape = ActionButtonShape,
            color = if (isToolbarVisible) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                Color.Transparent
            },
            contentColor = if (isToolbarVisible) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(ActionButtonShape)
                .clickable(role = Role.Button, onClick = onToggleToolbar)
                .testTag("drawer_toggle_toolbar_button"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = if (isToolbarVisible) {
                        Icons.Rounded.VisibilityOff
                    } else {
                        Icons.Rounded.Visibility
                    },
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = toolbarLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isToolbarVisible) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 280, heightDp = 640)
@Composable
private fun TermuxDrawerPanelPreview() {
    ModernTermuxTheme {
        TermuxDrawerPanel(
            sessions = listOf(
                DrawerSessionItem(
                    handle = "1",
                    index = 0,
                    name = "",
                    title = "~/work/modern-termux",
                    isCurrent = true,
                    isRunning = true,
                    exitStatus = 0,
                ),
                DrawerSessionItem(
                    handle = "2",
                    index = 1,
                    name = "Derleme",
                    title = "bash",
                    isCurrent = false,
                    isRunning = true,
                    exitStatus = 0,
                ),
                DrawerSessionItem(
                    handle = "3",
                    index = 2,
                    name = "Test",
                    title = "",
                    isCurrent = false,
                    isRunning = false,
                    exitStatus = 1,
                ),
            ),
            isToolbarVisible = true,
            scrollToIndex = null,
            scrollTrigger = 0,
            onConsumeScrollRequest = {},
            onSelectSession = {},
            onRenameSession = {},
            onNewSession = {},
            onNewNamedSession = {},
            onToggleKeyboard = {},
            onToggleToolbar = {},
            onOpenX11 = {},
            onOpenX11Settings = {},
            onOpenSettings = {},
        )
    }
}
