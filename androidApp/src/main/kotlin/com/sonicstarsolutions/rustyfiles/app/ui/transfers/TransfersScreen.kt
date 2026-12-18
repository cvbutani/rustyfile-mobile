package com.sonicstarsolutions.rustyfiles.app.ui.transfers

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sonicstarsolutions.rustyfiles.app.ui.components.Banner
import com.sonicstarsolutions.rustyfiles.app.ui.components.BannerKind
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryButton
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryButtonStyle
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryEmptyState
import com.sonicstarsolutions.rustyfiles.app.ui.components.PourLine
import com.sonicstarsolutions.rustyfiles.app.ui.components.PourState
import com.sonicstarsolutions.rustyfiles.app.ui.components.SectionLabel
import com.sonicstarsolutions.rustyfiles.app.ui.components.Stamp
import com.sonicstarsolutions.rustyfiles.app.ui.components.TypeTile
import com.sonicstarsolutions.rustyfiles.app.ui.components.tileKindForName
import com.sonicstarsolutions.rustyfiles.app.ui.theme.formatBytes
import com.sonicstarsolutions.rustyfiles.app.ui.theme.FoundryIcons
import com.sonicstarsolutions.rustyfiles.app.ui.theme.FoundryTheme
import com.sonicstarsolutions.rustyfiles.shared.data.UploadState
import com.sonicstarsolutions.rustyfiles.shared.data.UploadTask
import kotlin.math.roundToInt

@Composable
fun TransfersRoute(
    viewModel: TransfersViewModel,
    isTablet: Boolean,
    onBrowseFiles: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uploads by viewModel.uploads.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.reload() }
    TransfersScreen(
        uploads = uploads,
        isTablet = isTablet,
        onRetry = viewModel::retry,
        onRemove = viewModel::remove,
        onDismiss = viewModel::dismissCompleted,
        onBrowseFiles = onBrowseFiles,
        modifier = modifier,
    )
}

@Composable
fun TransfersScreen(
    uploads: List<UploadTask>,
    isTablet: Boolean,
    onRetry: (String) -> Unit,
    onRemove: (String) -> Unit,
    onDismiss: (String) -> Unit,
    onBrowseFiles: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    // PAUSED / CANCELED are never produced by the current UploadManager, so no section exists for them.
    val uploading = uploads.filter { it.state == UploadState.UPLOADING || it.state == UploadState.QUEUED }
    val failed = uploads.filter { it.state == UploadState.FAILED }
    val finished = uploads.filter { it.state == UploadState.COMPLETED }
    val horizontal = if (isTablet) 28.dp else 16.dp

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.ground),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = horizontal, end = horizontal, top = if (isTablet) 14.dp else 8.dp, bottom = 10.dp),
        ) {
            Text(
                text = "Transfers",
                style = type.screenTitle.copy(color = colors.ink),
            )
        }

        TransferSummaryStrip(
            uploading = uploading.size,
            attention = failed.size,
            finished = finished.size,
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 840.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 28.dp),
            ) {
                val empty = uploading.isEmpty() && failed.isEmpty() && finished.isEmpty()
                if (empty) {
                    FoundryEmptyState(
                        icon = FoundryIcons.Upload,
                        title = "Queue is clear",
                        body = "Files you upload from Files show up here. Interrupted uploads resume from the last chunk.",
                        actionLabel = "Browse files",
                        onAction = onBrowseFiles,
                        tonalIcon = true,
                        modifier = Modifier.padding(top = 36.dp),
                    )
                } else {
                    if (uploading.isNotEmpty()) {
                        TransferSectionHeader(
                            label = "UPLOADING",
                            trailing = "${uploading.size} ACTIVE",
                            horizontal = horizontal,
                        )
                        uploading.forEach { task ->
                            UploadRow(
                                task = task,
                                state = PourState.Uploading,
                                horizontal = horizontal,
                                onRetry = { onRetry(task.id) },
                                onRemove = { onRemove(task.id) },
                                onDismiss = { onDismiss(task.id) },
                            )
                        }
                    }
                    if (failed.isNotEmpty()) {
                        TransferSectionHeader(
                            label = "NEEDS ATTENTION",
                            trailing = "${failed.size} WAITING",
                            horizontal = horizontal,
                        )
                        failed.forEach { task ->
                            UploadRow(
                                task = task,
                                state = PourState.Failed,
                                horizontal = horizontal,
                                onRetry = { onRetry(task.id) },
                                onRemove = { onRemove(task.id) },
                                onDismiss = { onDismiss(task.id) },
                            )
                        }
                    }
                    if (finished.isNotEmpty()) {
                        TransferSectionHeader(
                            label = "FINISHED",
                            trailing = "${finished.size} UPLOADED",
                            horizontal = horizontal,
                        )
                        finished.forEach { task ->
                            UploadRow(
                                task = task,
                                state = PourState.Completed,
                                horizontal = horizontal,
                                onRetry = { onRetry(task.id) },
                                onRemove = { onRemove(task.id) },
                                onDismiss = { onDismiss(task.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TransferSummaryStrip(
    uploading: Int,
    attention: Int,
    finished: Int,
    modifier: Modifier = Modifier,
) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    data class Cell(val label: String, val count: Int, val activeColor: Color)

    val cells = listOf(
        Cell("Uploading", uploading, colors.accent),
        Cell("Needs attention", attention, colors.danger),
        Cell("Finished", finished, colors.ok),
    )
    Column(modifier.fillMaxWidth().background(colors.surface)) {
        HorizontalDivider(color = colors.rule, thickness = 1.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
        ) {
            cells.forEachIndexed { index, cell ->
                if (index > 0) {
                    Box(Modifier.width(1.dp).fillMaxHeight().background(colors.rule))
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = cell.count.toString(),
                        style = type.summaryCount.copy(
                            color = if (cell.count > 0) cell.activeColor else colors.inkTertiary,
                        ),
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = cell.label.uppercase(),
                        style = type.monoLabel.copy(
                            color = colors.inkSecondary,
                            fontSize = 10.sp,
                            letterSpacing = 0.7.sp,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        HorizontalDivider(color = colors.rule, thickness = 1.dp)
    }
}

@Composable
private fun TransferSectionHeader(
    label: String,
    trailing: String,
    horizontal: Dp,
) {
    val colors = FoundryTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = horizontal, end = horizontal, top = 18.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SectionLabel(label, Modifier.weight(1f))
        SectionLabel(trailing, color = colors.inkTertiary)
    }
}

@Composable
private fun UploadRow(
    task: UploadTask,
    state: PourState,
    horizontal: Dp,
    onRetry: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    val pct = (task.progress.coerceIn(0f, 1f) * 100f).roundToInt()
    val shownPct = if (state == PourState.Completed) 100 else pct
    val destination = if (task.destination.isBlank()) "Root" else "/${task.destination.trimStart('/')}"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontal),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TypeTile(kind = tileKindForName(task.filename), size = 36.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = task.filename,
                    style = type.rowName.copy(color = colors.ink),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = destination,
                        style = type.monoSmall.copy(color = colors.inkSecondary),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${formatBytes(task.uploadedBytes)} of ${formatBytes(task.totalBytes)}",
                        style = type.monoSmall.copy(color = colors.inkSecondary),
                        maxLines = 1,
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Text(
                text = "$shownPct%",
                style = type.monoPercent.copy(color = colors.ink),
                maxLines = 1,
            )
        }
        Spacer(Modifier.height(9.dp))
        PourLine(
            progress = task.progress,
            state = state,
            contentDescription = "Upload progress for ${task.filename}",
        )
        Spacer(Modifier.height(8.dp))

        when (state) {
            PourState.Uploading -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = FoundryIcons.Upload,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(13.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "UPLOADING · RESUMABLE IN 8 MB CHUNKS",
                        style = type.monoLabel.copy(color = colors.accent, fontSize = 10.sp, letterSpacing = 0.6.sp),
                    )
                }
            }
            PourState.Failed -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = FoundryIcons.Error,
                        contentDescription = null,
                        tint = colors.danger,
                        modifier = Modifier.size(13.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "FAILED · SAVED AT CHUNK BOUNDARY",
                        style = type.monoLabel.copy(color = colors.danger, fontSize = 10.sp, letterSpacing = 0.6.sp),
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = task.error?.takeIf { it.isNotBlank() } ?: "The upload did not finish. Your progress is saved.",
                    style = type.body.copy(fontSize = 14.sp, lineHeight = 20.sp, color = colors.danger),
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    FoundryButton(
                        text = "Retry",
                        onClick = onRetry,
                        style = FoundryButtonStyle.Tonal,
                        leadingIcon = FoundryIcons.Refresh,
                        height = 48.dp,
                    )
                    FoundryButton(
                        text = "Remove",
                        onClick = onRemove,
                        style = FoundryButtonStyle.DangerText,
                        height = 48.dp,
                    )
                }
            }
            PourState.Completed -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = FoundryIcons.CheckCircle,
                        contentDescription = null,
                        tint = colors.ok,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "UPLOADED",
                        style = type.monoLabel.copy(color = colors.ok, fontSize = 10.sp, letterSpacing = 0.6.sp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Stamp("CAST")
                }
                Spacer(Modifier.height(4.dp))
                Box(Modifier.padding(start = 0.dp)) {
                    FoundryButton(
                        text = "Dismiss",
                        onClick = onDismiss,
                        style = FoundryButtonStyle.Text,
                        height = 48.dp,
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        HorizontalDivider(color = colors.rule, thickness = 1.dp)
    }
}
