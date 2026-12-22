package com.termux.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.settings.components.SettingsDetailTopBar
import com.termux.app.settings.theme.MonospaceValueTextStyle

internal data class ReportSection(
    val id: String,
    val title: String,
    val body: String,
)

/** Splits a CommonMark diagnostic report into heading sections while ignoring fenced code blocks. */
internal fun parseReportSections(markdown: String, fallbackTitle: String): List<ReportSection> {
    if (markdown.isBlank()) return emptyList()

    val sections = mutableListOf<ReportSection>()
    var currentTitle = fallbackTitle
    val currentLines = mutableListOf<String>()
    var openFenceChar: Char? = null
    var openFenceLen = 0

    fun flushSection() {
        val cleaned = currentLines.joinToString("\n").trim()
        if (cleaned.isNotEmpty()) {
            val sectionIndex = sections.size
            sections.add(
                ReportSection(
                    id = "section_${sectionIndex}_${currentTitle.hashCode()}",
                    title = currentTitle,
                    body = stripOuterFence(cleaned),
                ),
            )
        }
        currentLines.clear()
    }

    for (line in markdown.lineSequence()) {
        val trimmed = line.trimStart()
        val fenceChar = trimmed.firstOrNull()?.takeIf { it == '`' || it == '~' }
        if (fenceChar != null) {
            val fenceLen = trimmed.takeWhile { it == fenceChar }.length
            if (fenceLen >= 3) {
                if (openFenceChar == null) {
                    openFenceChar = fenceChar
                    openFenceLen = fenceLen
                } else if (openFenceChar == fenceChar && fenceLen >= openFenceLen && trimmed.drop(fenceLen).isBlank()) {
                    openFenceChar = null
                    openFenceLen = 0
                }
            }
        }

        if (openFenceChar == null) {
            when {
                trimmed == "##" -> {
                    flushSection()
                    currentTitle = fallbackTitle
                    continue
                }

                trimmed.startsWith("## ") -> {
                    flushSection()
                    currentTitle = trimmed.removePrefix("## ").trim().ifEmpty { fallbackTitle }
                    continue
                }
            }
        }
        currentLines.add(line)
    }

    flushSection()
    return sections
}

private fun stripOuterFence(block: String): String {
    val lines = block.lines()
    if (lines.size < 2) return block
    val first = lines.first().trim()
    val last = lines.last().trim()
    val fenceChar = first.firstOrNull()?.takeIf { it == '`' || it == '~' } ?: return block
    val fenceLen = first.takeWhile { it == fenceChar }.length
    val isClosing = last.length >= fenceLen && last.all { it == fenceChar }
    return if (fenceLen >= 3 && isClosing) {
        lines.subList(1, lines.size - 1).joinToString("\n").trimEnd()
    } else {
        block
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TermuxReportScreen(
    title: String,
    subtitle: String?,
    previewMarkdown: String,
    isTruncated: Boolean,
    saveFilePath: String?,
    onBack: () -> Unit,
    onCopyFullReport: () -> Unit,
    onCopySection: (String) -> Unit,
    onShareFullReport: () -> Unit,
    onSaveToFile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var showRawMarkdown by remember { mutableStateOf(false) }
    val fallbackSectionTitle = stringResource(com.termux.shared.R.string.title_report_text)
    val sections = remember(previewMarkdown, fallbackSectionTitle) {
        parseReportSections(previewMarkdown, fallbackSectionTitle)
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            SettingsDetailTopBar(
                title = title,
                sectionBadge = stringResource(R.string.report_section_badge),
                showBackButton = true,
                onBack = onBack,
                scrollBehavior = scrollBehavior,
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("report_screen_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "report_hero", contentType = "hero") {
                ReportHeroCard(
                    title = title,
                    subtitle = subtitle,
                    saveFilePath = saveFilePath,
                    showRawMarkdown = showRawMarkdown,
                    onSelectSections = { showRawMarkdown = false },
                    onSelectRaw = { showRawMarkdown = true },
                    onCopy = onCopyFullReport,
                    onShare = onShareFullReport,
                    onSave = onSaveToFile,
                )
            }

            if (isTruncated) {
                item(key = "report_truncated", contentType = "warning") {
                    ReportTruncatedBanner()
                }
            }

            if (showRawMarkdown || sections.isEmpty()) {
                item(key = "report_raw_markdown", contentType = "raw_code") {
                    RawReportSurface(
                        markdown = previewMarkdown,
                        modifier = Modifier.testTag("report_raw_markdown_box"),
                    )
                }
            } else {
                itemsIndexed(
                    items = sections,
                    key = { _, section -> section.id },
                    contentType = { _, _ -> "report_section" },
                ) { index, section ->
                    ReportSectionCard(
                        section = section,
                        onCopy = { onCopySection(section.body) },
                        modifier = Modifier.testTag("report_section_$index"),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReportHeroCard(
    title: String,
    subtitle: String?,
    saveFilePath: String?,
    showRawMarkdown: Boolean,
    onSelectSections: () -> Unit,
    onSelectRaw: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onSave: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("report_hero_card"),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_modern_termux_logo),
                    contentDescription = title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(48.dp),
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                        ) {
                            Text(
                                text = subtitle,
                                style = MonospaceValueTextStyle,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }

            if (!saveFilePath.isNullOrBlank()) {
                Text(
                    text = stringResource(R.string.report_save_target_label, saveFilePath),
                    style = MonospaceValueTextStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ReportViewModePill(
                    label = stringResource(R.string.report_mode_sections),
                    selected = !showRawMarkdown,
                    onClick = onSelectSections,
                    modifier = Modifier.testTag("report_mode_sections_pill"),
                )
                ReportViewModePill(
                    label = stringResource(R.string.report_mode_markdown),
                    selected = showRawMarkdown,
                    onClick = onSelectRaw,
                    modifier = Modifier.testTag("report_mode_markdown_pill"),
                )
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalButton(
                    onClick = onCopy,
                    modifier = Modifier.testTag("report_copy_button"),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.report_action_copy),
                        maxLines = 1,
                        softWrap = false,
                    )
                }

                OutlinedButton(
                    onClick = onShare,
                    modifier = Modifier.testTag("report_share_button"),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.report_action_share),
                        maxLines = 1,
                        softWrap = false,
                    )
                }

                if (!saveFilePath.isNullOrBlank()) {
                    OutlinedButton(
                        onClick = onSave,
                        modifier = Modifier.testTag("report_save_button"),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Save,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.report_action_save),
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
private fun ReportTruncatedBanner() {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("report_truncated_banner"),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = stringResource(R.string.report_truncated_notice),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
        }
    }
}

@Composable
private fun ReportSectionCard(
    section: ReportSection,
    onCopy: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BugReport,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = section.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                IconButton(
                    onClick = onCopy,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = stringResource(R.string.report_copy_section),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                SelectionContainer {
                    Text(
                        text = section.body,
                        style = MonospaceValueTextStyle,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun RawReportSurface(
    markdown: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth(),
    ) {
        SelectionContainer {
            Text(
                text = markdown,
                style = MonospaceValueTextStyle,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(14.dp),
            )
        }
    }
}

@Composable
private fun ReportViewModePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}
