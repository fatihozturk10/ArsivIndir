package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.SystemChecks
import com.example.core.SystemChecks.HistoryDateGroup
import com.example.data.DownloadEntity
import com.example.data.DownloadStatus
import com.example.ui.DownloadManagerTab
import com.example.ui.components.AuroraStudioBackdrop
import com.example.ui.components.DownloadItemCard
import com.example.ui.components.LuminousGlassCard
import com.example.ui.components.StorageCleanupBottomSheet
import com.example.ui.motion.StudioMotion
import com.example.ui.motion.pressScaleHaptic
import com.example.ui.theme.StudioAccent
import com.example.ui.theme.StudioAccentContainer
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCorners
import com.example.ui.theme.StudioElevatedSurface
import com.example.ui.theme.StudioError
import com.example.ui.theme.StudioMonoLabel
import com.example.ui.theme.StudioOnAccent
import com.example.ui.theme.StudioOnError
import com.example.ui.theme.StudioSpacing
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    items: List<DownloadEntity>,
    allDownloads: List<DownloadEntity>,
    pendingDeletionIds: Set<Long>,
    searchQuery: String,
    selectedTab: DownloadManagerTab,
    animationsEnabled: Boolean,
    onSearchQueryChanged: (String) -> Unit,
    onTabSelected: (DownloadManagerTab) -> Unit,
    onPauseDownload: (DownloadEntity) -> Unit,
    onResumeDownload: (DownloadEntity) -> Unit,
    onCancelDownload: (DownloadEntity) -> Unit,
    onRetryDownload: (DownloadEntity) -> Unit,
    onOpenFile: (DownloadEntity) -> Unit,
    onShareFile: (DownloadEntity) -> Unit,
    onSwipeDelete: (DownloadEntity) -> Unit,
    onBulkDeleteCompleted: (List<DownloadEntity>) -> Unit = {},
    thumbnailModifierFor: @Composable (DownloadEntity) -> Modifier = { Modifier },
    modifier: Modifier = Modifier
) {
    var showStorageCleanupSheet by remember { mutableStateOf(false) }

    val visibleCount = remember(items, pendingDeletionIds) {
        items.count { it.id !in pendingDeletionIds }
    }
    val allCount = allDownloads.size
    val inProgressCount = remember(allDownloads) {
        allDownloads.count { it.downloadStatus().isInProgressTab }
    }
    val completedList = remember(allDownloads) {
        allDownloads.filter { it.downloadStatus() == DownloadStatus.COMPLETED }
    }
    val completedCount = completedList.size
    val totalArchivedBytes = remember(completedList) {
        completedList.sumOf { it.fileSizeBytes.coerceAtLeast(0L) }
    }
    val failedCount = remember(allDownloads) {
        allDownloads.count { it.downloadStatus().isFailedTab }
    }

    // Group items by real creation date (Today / Yesterday / This Week / Older)
    val groupedByDate = remember(items) {
        val now = System.currentTimeMillis()
        val grouped = items.groupBy { SystemChecks.dateGroupFor(it.createdAt, now) }
        HistoryDateGroup.entries.mapNotNull { group ->
            val list = grouped[group].orEmpty()
            if (list.isEmpty()) null else group to list
        }
    }

    AuroraStudioBackdrop(
        animationsEnabled = animationsEnabled,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .padding(horizontal = StudioSpacing.lg, vertical = StudioSpacing.lg)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.history_title),
                    style = MaterialTheme.typography.headlineLarge,
                    color = StudioTextPrimary,
                    modifier = Modifier.weight(1f)
                )

                if (completedList.isNotEmpty()) {
                    val cleanupInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .pressScaleHaptic(cleanupInteraction, animationsEnabled)
                            .clip(StudioCorners.chip)
                            .clickable(
                                interactionSource = cleanupInteraction,
                                indication = null,
                                role = Role.Button,
                                onClick = { showStorageCleanupSheet = true }
                            )
                            .testTag("history_total_size_badge"),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = StudioCorners.chip,
                            color = StudioElevatedSurface,
                            border = BorderStroke(1.dp, StudioBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CleaningServices,
                                    contentDescription = stringResource(R.string.storage_cleanup_title),
                                    tint = StudioAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (totalArchivedBytes > 0L) {
                                        SystemChecks.formatBytes(totalArchivedBytes)
                                    } else {
                                        "${completedList.size}"
                                    },
                                    style = StudioMonoLabel,
                                    color = StudioTextPrimary
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(StudioSpacing.md))

            ArchiveSearchBar(
                query = searchQuery,
                onQueryChanged = onSearchQueryChanged
            )

            Spacer(modifier = Modifier.height(StudioSpacing.smMd))

            HistoryFilterChipRow(
                selectedTab = selectedTab,
                allCount = allCount,
                inProgressCount = inProgressCount,
                completedCount = completedCount,
                failedCount = failedCount,
                animationsEnabled = animationsEnabled,
                onTabSelected = onTabSelected
            )

            Spacer(modifier = Modifier.height(StudioSpacing.md))

            if (visibleCount == 0 && items.isEmpty()) {
                EmptyHistoryState(
                    selectedTab = selectedTab,
                    hasSearchQuery = searchQuery.isNotBlank()
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = StudioSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(StudioSpacing.smMd)
                ) {
                    groupedByDate.forEach { (dateGroup, groupItems) ->
                        val visibleInGroup = groupItems.any { it.id !in pendingDeletionIds }
                        if (visibleInGroup) {
                            item(key = "header_${dateGroup.name}") {
                                DateGroupHeader(
                                    group = dateGroup,
                                    modifier = Modifier.animateItem()
                                )
                            }
                        }

                        items(items = groupItems, key = { it.id }) { item ->
                            val isPendingDelete = item.id in pendingDeletionIds
                            val status = item.downloadStatus()
                            val canSwipeDelete = !status.isActive
                            val canSwipeShare = status == DownloadStatus.COMPLETED

                            if (canSwipeDelete || canSwipeShare) {
                                BidirectionalSwipeHistoryRow(
                                    item = item,
                                    isPendingDelete = isPendingDelete,
                                    canSwipeShare = canSwipeShare,
                                    canSwipeDelete = canSwipeDelete,
                                    animationsEnabled = animationsEnabled,
                                    onPause = { onPauseDownload(item) },
                                    onResume = { onResumeDownload(item) },
                                    onCancel = { onCancelDownload(item) },
                                    onRetry = { onRetryDownload(item) },
                                    onOpen = { onOpenFile(item) },
                                    onShare = { onShareFile(item) },
                                    onSwipeDelete = { onSwipeDelete(item) },
                                    thumbnailModifier = thumbnailModifierFor(item),
                                    modifier = Modifier.animateItem()
                                )
                            } else {
                                DownloadItemCard(
                                    item = item,
                                    animationsEnabled = animationsEnabled,
                                    onPause = { onPauseDownload(item) },
                                    onResume = { onResumeDownload(item) },
                                    onCancel = { onCancelDownload(item) },
                                    onRetry = { onRetryDownload(item) },
                                    onOpen = { onOpenFile(item) },
                                    onShare = { onShareFile(item) },
                                    onDelete = {},
                                    thumbnailModifier = thumbnailModifierFor(item),
                                    showDeleteAction = false,
                                    modifier = Modifier.animateItem()
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showStorageCleanupSheet) {
        StorageCleanupBottomSheet(
            completedItems = completedList,
            animationsEnabled = animationsEnabled,
            onBulkDelete = onBulkDeleteCompleted,
            onDismiss = { showStorageCleanupSheet = false }
        )
    }
}

@Composable
private fun DateGroupHeader(
    group: HistoryDateGroup,
    modifier: Modifier = Modifier
) {
    val labelRes = when (group) {
        HistoryDateGroup.TODAY -> R.string.history_group_today
        HistoryDateGroup.YESTERDAY -> R.string.history_group_yesterday
        HistoryDateGroup.THIS_WEEK -> R.string.history_group_this_week
        HistoryDateGroup.OLDER -> R.string.history_group_older
    }
    Text(
        text = stringResource(labelRes),
        style = MaterialTheme.typography.titleSmall,
        color = StudioTextSecondary,
        modifier = modifier.padding(top = StudioSpacing.xs, start = StudioSpacing.xs)
    )
}

@Composable
private fun HistoryFilterChipRow(
    selectedTab: DownloadManagerTab,
    allCount: Int,
    inProgressCount: Int,
    completedCount: Int,
    failedCount: Int,
    animationsEnabled: Boolean,
    onTabSelected: (DownloadManagerTab) -> Unit
) {
    val tabs = listOf(
        Triple(DownloadManagerTab.ALL, formatFilterLabel(stringResource(R.string.history_tab_all), allCount), "history_tab_all"),
        Triple(DownloadManagerTab.IN_PROGRESS, formatFilterLabel(stringResource(R.string.history_tab_in_progress), inProgressCount), "history_tab_in_progress"),
        Triple(DownloadManagerTab.COMPLETED, formatFilterLabel(stringResource(R.string.history_tab_completed), completedCount), "history_tab_completed"),
        Triple(DownloadManagerTab.FAILED, formatFilterLabel(stringResource(R.string.history_tab_failed), failedCount), "history_tab_failed")
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .testTag("history_filter_chips"),
        horizontalArrangement = Arrangement.spacedBy(StudioSpacing.sm)
    ) {
        tabs.forEach { (tab, label, tag) ->
            val isSelected = selectedTab == tab
            val interaction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .pressScaleHaptic(interaction, animationsEnabled)
                    .clip(StudioCorners.chip)
                    .background(if (isSelected) StudioAccentContainer else StudioElevatedSurface)
                    .border(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) StudioAccent else StudioBorder,
                        shape = StudioCorners.chip
                    )
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                        role = Role.Tab,
                        onClick = { onTabSelected(tab) }
                    )
                    .padding(horizontal = StudioSpacing.smMd)
                    .testTag(tag),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isSelected) StudioAccent else StudioTextSecondary,
                    maxLines = 1
                )
            }
        }
    }
}

private fun formatFilterLabel(base: String, count: Int): String {
    return if (count > 0) "$base ($count)" else base
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BidirectionalSwipeHistoryRow(
    item: DownloadEntity,
    isPendingDelete: Boolean,
    canSwipeShare: Boolean,
    canSwipeDelete: Boolean,
    animationsEnabled: Boolean,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onSwipeDelete: () -> Unit,
    thumbnailModifier: Modifier,
    modifier: Modifier = Modifier
) {
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    if (canSwipeShare) {
                        onShare()
                    }
                    // Snap back after launching share sheet
                    false
                }

                SwipeToDismissBoxValue.EndToStart -> {
                    if (canSwipeDelete) {
                        onSwipeDelete()
                        true
                    } else {
                        false
                    }
                }

                SwipeToDismissBoxValue.Settled -> false
            }
        }
    )

    LaunchedEffect(isPendingDelete) {
        if (!isPendingDelete && dismissState.currentValue != SwipeToDismissBoxValue.Settled) {
            dismissState.reset()
        }
    }

    AnimatedVisibility(
        visible = !isPendingDelete,
        modifier = modifier,
        enter = if (animationsEnabled) {
            expandVertically(tween(StudioMotion.COMPONENT_ENTER_MS, easing = StudioMotion.EnterEasing)) +
                fadeIn(tween(StudioMotion.COMPONENT_ENTER_MS))
        } else {
            fadeIn(tween(StudioMotion.REDUCED_FADE_MS))
        },
        exit = if (animationsEnabled) {
            shrinkVertically(tween(StudioMotion.COMPONENT_EXIT_MS, easing = StudioMotion.ExitEasing)) +
                fadeOut(tween(StudioMotion.COMPONENT_EXIT_MS))
        } else {
            fadeOut(tween(StudioMotion.REDUCED_FADE_MS))
        }
    ) {
        SwipeToDismissBox(
            state = dismissState,
            enableDismissFromStartToEnd = canSwipeShare,
            enableDismissFromEndToStart = canSwipeDelete,
            backgroundContent = {
                val direction = dismissState.dismissDirection
                val isShareDir = direction == SwipeToDismissBoxValue.StartToEnd
                val bgColor = if (isShareDir) StudioSuccess else StudioError
                val fgColor = if (isShareDir) StudioOnAccent else StudioOnError
                val alignment = if (isShareDir) Alignment.CenterStart else Alignment.CenterEnd

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(StudioCorners.card)
                        .background(bgColor)
                        .padding(horizontal = StudioSpacing.lg),
                    contentAlignment = alignment
                ) {
                    if (isShareDir) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(StudioSpacing.sm)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = stringResource(R.string.cd_share_file),
                                tint = fgColor,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = stringResource(R.string.action_share_short),
                                style = MaterialTheme.typography.labelLarge,
                                color = fgColor
                            )
                        }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(StudioSpacing.sm)
                        ) {
                            Text(
                                text = stringResource(R.string.action_delete),
                                style = MaterialTheme.typography.labelLarge,
                                color = fgColor
                            )
                            Icon(
                                imageVector = Icons.Outlined.Delete,
                                contentDescription = stringResource(R.string.cd_delete_record),
                                tint = fgColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        ) {
            DownloadItemCard(
                item = item,
                animationsEnabled = animationsEnabled,
                onPause = onPause,
                onResume = onResume,
                onCancel = onCancel,
                onRetry = onRetry,
                onOpen = onOpen,
                onShare = onShare,
                onDelete = onSwipeDelete,
                thumbnailModifier = thumbnailModifier,
                showDeleteAction = false,
                showShareAction = false
            )
        }
    }
}

@Composable
private fun ArchiveSearchBar(
    query: String,
    onQueryChanged: (String) -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(StudioCorners.button)
            .background(StudioElevatedSurface)
            .border(
                width = if (isFocused) 1.5.dp else 1.dp,
                color = if (isFocused) StudioAccent else StudioBorder,
                shape = StudioCorners.button
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = StudioSpacing.md, end = StudioSpacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                tint = if (isFocused) StudioAccent else StudioTextSecondary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(StudioSpacing.sm))
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = stringResource(R.string.history_search_placeholder),
                        style = MaterialTheme.typography.bodyMedium,
                        color = StudioTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChanged,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = StudioTextPrimary),
                    cursorBrush = SolidColor(StudioAccent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { isFocused = it.isFocused }
                        .testTag("history_search_input")
                )
            }
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = { onQueryChanged("") },
                    modifier = Modifier.testTag("history_clear_search_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.cd_clear_url),
                        tint = StudioTextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyHistoryState(
    selectedTab: DownloadManagerTab,
    hasSearchQuery: Boolean
) {
    val messageRes = when {
        hasSearchQuery -> R.string.history_filter_empty
        selectedTab == DownloadManagerTab.ALL -> R.string.history_empty_all
        selectedTab == DownloadManagerTab.IN_PROGRESS -> R.string.history_empty_in_progress
        selectedTab == DownloadManagerTab.COMPLETED -> R.string.history_empty_completed
        else -> R.string.history_empty_failed
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(StudioSpacing.lg),
        contentAlignment = Alignment.Center
    ) {
        LuminousGlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = StudioCorners.card
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(StudioSpacing.xl),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(StudioSpacing.sm)
            ) {
                Icon(
                    imageVector = Icons.Outlined.FolderOff,
                    contentDescription = null,
                    tint = StudioTextSecondary,
                    modifier = Modifier.size(34.dp)
                )
                Text(
                    text = stringResource(messageRes),
                    style = MaterialTheme.typography.titleMedium,
                    color = StudioTextPrimary,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
