package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.SystemChecks
import com.example.data.DownloadEntity
import com.example.ui.motion.pressScaleHaptic
import com.example.ui.theme.StudioAccent
import com.example.ui.theme.StudioAccentEnd
import com.example.ui.theme.StudioBrushes
import com.example.ui.theme.StudioCorners
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioElevatedSurface
import com.example.ui.theme.StudioMonoLabel
import com.example.ui.theme.StudioOnAccent
import com.example.ui.theme.StudioSpacing
import com.example.ui.theme.StudioSurface
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class CleanupFilterMode(val labelRes: Int) {
    LARGEST(R.string.storage_cleanup_sort_largest),
    OLDEST(R.string.storage_cleanup_sort_oldest),
    VIDEO_ONLY(R.string.storage_cleanup_filter_video),
    AUDIO_ONLY(R.string.storage_cleanup_filter_audio)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StorageCleanupBottomSheet(
    completedItems: List<DownloadEntity>,
    animationsEnabled: Boolean,
    onBulkDelete: (List<DownloadEntity>) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var filterMode by remember { mutableStateOf(CleanupFilterMode.LARGEST) }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }
    var showConfirmDialog by remember { mutableStateOf(false) }

    // Keep selection in sync when items are deleted
    LaunchedEffect(completedItems) {
        val existingIds = completedItems.map { it.id }.toSet()
        selectedIds = selectedIds.intersect(existingIds)
    }

    val deviceFreeBytes = remember(completedItems.size) {
        SystemChecks.availableStorageBytes(context)
    }

    val videoItems = remember(completedItems) {
        completedItems.filter { !it.downloadMediaType().isAudio }
    }
    val audioItems = remember(completedItems) {
        completedItems.filter { it.downloadMediaType().isAudio }
    }
    val videoBytes = remember(videoItems) {
        videoItems.sumOf { it.fileSizeBytes.coerceAtLeast(0L) }
    }
    val audioBytes = remember(audioItems) {
        audioItems.sumOf { it.fileSizeBytes.coerceAtLeast(0L) }
    }
    val totalArchiveBytes = videoBytes + audioBytes

    val filteredItems = remember(completedItems, filterMode) {
        when (filterMode) {
            CleanupFilterMode.LARGEST ->
                completedItems.sortedWith(compareByDescending<DownloadEntity> { it.fileSizeBytes }.thenByDescending { it.createdAt })
            CleanupFilterMode.OLDEST ->
                completedItems.sortedBy { it.createdAt }
            CleanupFilterMode.VIDEO_ONLY ->
                videoItems.sortedWith(compareByDescending<DownloadEntity> { it.fileSizeBytes }.thenByDescending { it.createdAt })
            CleanupFilterMode.AUDIO_ONLY ->
                audioItems.sortedWith(compareByDescending<DownloadEntity> { it.fileSizeBytes }.thenByDescending { it.createdAt })
        }
    }

    val selectedItems = remember(completedItems, selectedIds) {
        completedItems.filter { it.id in selectedIds }
    }
    val selectedBytes = remember(selectedItems) {
        selectedItems.sumOf { it.fileSizeBytes.coerceAtLeast(0L) }
    }

    val allFilteredSelected = filteredItems.isNotEmpty() && filteredItems.all { it.id in selectedIds }
    val dateFormatter = remember { SimpleDateFormat("dd MMM", Locale.getDefault()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StudioSurface,
        dragHandle = {
            BottomSheetDefaults.DragHandle(color = MaterialTheme.colorScheme.outline)
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = StudioSpacing.lg)
                .padding(bottom = StudioSpacing.md),
            verticalArrangement = Arrangement.spacedBy(StudioSpacing.md)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(StudioSpacing.sm),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CleaningServices,
                        contentDescription = null,
                        tint = StudioCyan,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = stringResource(R.string.storage_cleanup_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("storage_cleanup_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.action_cancel),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Storage Overview Card
            LuminousGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(StudioSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(StudioSpacing.sm)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(R.string.storage_cleanup_total_used),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = if (totalArchiveBytes > 0L) SystemChecks.formatBytes(totalArchiveBytes) else "0 MB",
                                style = MaterialTheme.typography.titleLarge,
                                color = StudioCyan
                            )
                        }
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.storage_cleanup_device_free),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = if (deviceFreeBytes > 0L) SystemChecks.formatBytes(deviceFreeBytes) else "—",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    // Video vs Audio breakdown bar
                    val videoRatio = if (totalArchiveBytes > 0L) {
                        (videoBytes.toFloat() / totalArchiveBytes.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    val audioRatio = if (totalArchiveBytes > 0L) {
                        (audioBytes.toFloat() / totalArchiveBytes.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(CircleShape)
                            .background(StudioElevatedSurface)
                    ) {
                        if (videoRatio > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .weight(videoRatio.coerceAtLeast(0.03f))
                                    .background(
                                        Brush.horizontalGradient(listOf(StudioAccent, StudioAccentEnd))
                                    )
                            )
                        }
                        if (audioRatio > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .weight(audioRatio.coerceAtLeast(0.03f))
                                    .background(StudioCyan)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(StudioAccent)
                            )
                            Text(
                                text = "${stringResource(R.string.storage_cleanup_video_label)} (${videoItems.size}) • ${if (videoBytes > 0L) SystemChecks.formatBytes(videoBytes) else "0 MB"}",
                                style = StudioMonoLabel,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(StudioCyan)
                            )
                            Text(
                                text = "${stringResource(R.string.storage_cleanup_audio_label)} (${audioItems.size}) • ${if (audioBytes > 0L) SystemChecks.formatBytes(audioBytes) else "0 MB"}",
                                style = StudioMonoLabel,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Filter & Sort Pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(StudioSpacing.sm)
            ) {
                CleanupFilterMode.entries.forEach { mode ->
                    val isSelected = filterMode == mode
                    val interaction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .pressScaleHaptic(interaction, animationsEnabled)
                            .clip(StudioCorners.chip)
                            .then(
                                if (isSelected) {
                                    Modifier.background(StudioBrushes.primaryCta)
                                } else {
                                    Modifier.background(StudioElevatedSurface)
                                }
                            )
                            .border(
                                width = 1.dp,
                                brush = if (isSelected) StudioBrushes.activeBorder else StudioBrushes.glassBorder,
                                shape = StudioCorners.chip
                            )
                            .clickable(
                                interactionSource = interaction,
                                indication = null,
                                role = Role.Tab,
                                onClick = { filterMode = mode }
                            )
                            .padding(horizontal = StudioSpacing.md)
                            .testTag("storage_filter_${mode.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(mode.labelRes),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isSelected) StudioOnAccent else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Quick Selection Toolbar
            if (filteredItems.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(StudioSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            selectedIds = if (allFilteredSelected) {
                                selectedIds - filteredItems.map { it.id }.toSet()
                            } else {
                                selectedIds + filteredItems.map { it.id }.toSet()
                            }
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("storage_select_all_button")
                    ) {
                        Text(
                            text = stringResource(
                                if (allFilteredSelected) {
                                    R.string.storage_cleanup_clear_selection
                                } else {
                                    R.string.storage_cleanup_select_all
                                }
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            color = StudioCyan
                        )
                    }

                    if (filteredItems.size > 5) {
                        TextButton(
                            onClick = {
                                val top5 = filteredItems
                                    .sortedByDescending { it.fileSizeBytes }
                                    .take(5)
                                    .map { it.id }
                                    .toSet()
                                selectedIds = top5
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("storage_select_top5_button")
                        ) {
                            Text(
                                text = stringResource(R.string.storage_cleanup_select_top5),
                                style = MaterialTheme.typography.labelLarge,
                                color = StudioAccent
                            )
                        }
                    }
                }
            }

            // File List sorted by size / age
            if (filteredItems.isEmpty()) {
                LuminousGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(StudioSpacing.lg),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(StudioSpacing.sm)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Storage,
                            contentDescription = null,
                            tint = StudioCyan.copy(alpha = 0.7f),
                            modifier = Modifier.size(30.dp)
                        )
                        Text(
                            text = stringResource(R.string.storage_cleanup_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp),
                    contentPadding = PaddingValues(vertical = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(StudioSpacing.sm)
                ) {
                    items(items = filteredItems, key = { it.id }) { item ->
                        val isChecked = item.id in selectedIds
                        val mediaType = item.downloadMediaType()
                        val dateText = remember(item.createdAt) {
                            dateFormatter.format(Date(item.createdAt))
                        }

                        LuminousGlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .clickable(
                                    role = Role.Checkbox,
                                    onClick = {
                                        selectedIds = if (isChecked) {
                                            selectedIds - item.id
                                        } else {
                                            selectedIds + item.id
                                        }
                                    }
                                )
                                .testTag("storage_item_${item.id}"),
                            shape = MaterialTheme.shapes.medium,
                            borderBrush = if (isChecked) StudioBrushes.activeBorder else StudioBrushes.glassBorder
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = StudioSpacing.sm, vertical = StudioSpacing.sm),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(StudioSpacing.sm)
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = { checked ->
                                        selectedIds = if (checked) {
                                            selectedIds + item.id
                                        } else {
                                            selectedIds - item.id
                                        }
                                    },
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = StudioAccent,
                                        uncheckedColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        checkmarkColor = StudioOnAccent
                                    )
                                )

                                Box(
                                    modifier = Modifier
                                        .size(width = 56.dp, height = 40.dp)
                                        .clip(StudioCorners.chip)
                                        .background(StudioElevatedSurface)
                                        .border(1.dp, StudioBrushes.glassBorder, StudioCorners.chip),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (!item.thumbnailUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = item.thumbnailUrl,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(
                                            imageVector = if (mediaType.isAudio) Icons.Outlined.AudioFile else Icons.Outlined.Movie,
                                            contentDescription = null,
                                            tint = StudioCyan,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${mediaType.displayBadge} • $dateText",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }

                                if (item.fileSizeBytes > 0L) {
                                    SizeMetricBadge(
                                        bytes = item.fileSizeBytes,
                                        showIcon = false
                                    )
                                } else {
                                    Surface(
                                        shape = CircleShape,
                                        color = StudioElevatedSurface,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                    ) {
                                        Text(
                                            text = "—",
                                            style = StudioMonoLabel,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Sticky Bulk Delete CTA
            Button(
                onClick = { showConfirmDialog = true },
                enabled = selectedItems.isNotEmpty(),
                shape = StudioCorners.button,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = StudioOnAccent,
                    disabledContainerColor = StudioElevatedSurface,
                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("storage_bulk_delete_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteSweep,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(StudioSpacing.sm))
                Text(
                    text = if (selectedItems.isNotEmpty()) {
                        stringResource(
                            R.string.storage_cleanup_delete_cta,
                            selectedItems.size,
                            if (selectedBytes > 0L) SystemChecks.formatBytes(selectedBytes) else "0 MB"
                        )
                    } else {
                        stringResource(R.string.storage_cleanup_delete_cta_empty)
                    },
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }

    if (showConfirmDialog && selectedItems.isNotEmpty()) {
        val sizeText = if (selectedBytes > 0L) SystemChecks.formatBytes(selectedBytes) else "0 MB"
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            containerColor = StudioSurface,
            title = {
                Text(
                    text = stringResource(R.string.storage_cleanup_confirm_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Text(
                    text = stringResource(
                        R.string.storage_cleanup_confirm_message,
                        selectedItems.size,
                        sizeText
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val targets = selectedItems.toList()
                        showConfirmDialog = false
                        selectedIds = emptySet()
                        onBulkDelete(targets)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = StudioOnAccent
                    ),
                    shape = StudioCorners.button,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("storage_confirm_delete_button")
                ) {
                    Text(text = stringResource(R.string.storage_cleanup_confirm_button))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showConfirmDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            }
        )
    }
}
