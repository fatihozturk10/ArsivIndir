package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.SystemChecks
import com.example.data.DownloadEntity
import com.example.data.DownloadStatus
import com.example.ui.motion.pressScaleHaptic
import com.example.ui.theme.StudioAccent
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioBrushes
import com.example.ui.theme.StudioCorners
import com.example.ui.theme.StudioElevatedSurface
import com.example.ui.theme.StudioMonoLabel
import com.example.ui.theme.StudioOnAccent
import com.example.ui.theme.StudioSpacing
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary

@Composable
fun DownloadItemCard(
    item: DownloadEntity,
    animationsEnabled: Boolean,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    thumbnailModifier: Modifier = Modifier,
    onPause: () -> Unit = {},
    onResume: () -> Unit = {},
    showDeleteAction: Boolean = false,
    showShareAction: Boolean = true
) {
    val status = item.downloadStatus()
    val mediaType = item.downloadMediaType()
    val isPaused = status == DownloadStatus.PAUSED
    val showProgressSection = status.isActive || isPaused
    val cardInteraction = remember { MutableInteractionSource() }

    val displaySizeBytes = when {
        item.fileSizeBytes > 0L -> item.fileSizeBytes
        item.totalBytes > 0L -> item.totalBytes
        else -> 0L
    }
    val durationMs = (item.durationSeconds * 1000L).coerceAtLeast(0L)
    val hasResumeProgress = status == DownloadStatus.COMPLETED &&
        SystemChecks.shouldResumePlayback(item.lastPositionMs, durationMs)
    val resumeFraction = if (hasResumeProgress) {
        if (durationMs > 0L) {
            (item.lastPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0.05f, 1f)
        } else {
            0.25f
        }
    } else {
        0f
    }

    LuminousGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .pressScaleHaptic(
                interactionSource = cardInteraction,
                animationsEnabled = animationsEnabled,
                enabled = status == DownloadStatus.COMPLETED
            )
            .clip(StudioCorners.card)
            .then(
                if (status == DownloadStatus.COMPLETED) {
                    Modifier.clickable(
                        interactionSource = cardInteraction,
                        indication = null,
                        onClick = onOpen
                    )
                } else {
                    Modifier
                }
            )
            .testTag("download_card_${item.id}"),
        shape = StudioCorners.card,
        borderBrush = if (status.isActive) StudioBrushes.activeBorder else StudioBrushes.glassBorder
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(StudioSpacing.md)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = thumbnailModifier
                        .size(width = 88.dp, height = 56.dp)
                        .clip(StudioCorners.chip)
                        .background(StudioElevatedSurface)
                        .border(1.dp, StudioBorder, StudioCorners.chip),
                    contentAlignment = Alignment.Center
                ) {
                    if (!item.thumbnailUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = item.thumbnailUrl,
                            contentDescription = stringResource(R.string.cd_video_thumbnail),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = if (mediaType.isAudio) Icons.Outlined.AudioFile else Icons.Outlined.Movie,
                            contentDescription = null,
                            tint = if (status == DownloadStatus.COMPLETED) StudioAccent else StudioTextSecondary,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    if (item.durationSeconds > 0L) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.78f),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(
                                    end = 4.dp,
                                    bottom = if (hasResumeProgress) 6.dp else 4.dp
                                )
                        ) {
                            Text(
                                text = SystemChecks.formatDuration(item.durationSeconds),
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioTextPrimary,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }

                    if (hasResumeProgress) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .height(3.dp)
                                .background(Color.Black.copy(alpha = 0.6f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(resumeFraction)
                                    .background(StudioBrushes.progressBar)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(StudioSpacing.smMd))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = StudioTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val badgeColor = when (status) {
                            DownloadStatus.COMPLETED -> StudioSuccess
                            DownloadStatus.FAILED -> MaterialTheme.colorScheme.error
                            DownloadStatus.PAUSED -> StudioTextSecondary
                            else -> StudioAccent
                        }
                        Text(
                            text = mediaType.displayBadge,
                            style = StudioMonoLabel,
                            color = badgeColor
                        )

                        if (item.qualityLabel.isNotBlank()) {
                            Text(
                                text = "• ${item.qualityLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = StudioTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                    }

                    if ((displaySizeBytes > 0L || hasResumeProgress) && !showProgressSection) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (displaySizeBytes > 0L) {
                                SizeMetricBadge(
                                    bytes = displaySizeBytes,
                                    showIcon = false
                                )
                            }
                            if (hasResumeProgress) {
                                Text(
                                    text = stringResource(
                                        R.string.history_resume_badge,
                                        SystemChecks.formatDuration(item.lastPositionMs / 1000L)
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StudioAccent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("resume_badge_${item.id}")
                                )
                            }
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    when {
                        status.isActive -> {
                            IconButton(
                                onClick = onPause,
                                modifier = Modifier.testTag("pause_button_${item.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Pause,
                                    contentDescription = stringResource(R.string.cd_pause_download),
                                    tint = StudioTextPrimary
                                )
                            }
                            IconButton(
                                onClick = onCancel,
                                modifier = Modifier.testTag("cancel_button_${item.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = stringResource(R.string.cd_cancel_download),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }

                        isPaused -> {
                            IconButton(
                                onClick = onResume,
                                modifier = Modifier.testTag("resume_button_${item.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.PlayArrow,
                                    contentDescription = stringResource(R.string.cd_resume_download),
                                    tint = StudioAccent
                                )
                            }
                            IconButton(
                                onClick = onCancel,
                                modifier = Modifier.testTag("cancel_button_${item.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = stringResource(R.string.cd_cancel_download),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }

                        status == DownloadStatus.COMPLETED -> {
                            IconButton(
                                onClick = onOpen,
                                modifier = Modifier.testTag("open_button_${item.id}")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(StudioCorners.chip)
                                        .background(StudioBrushes.primaryCta),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.PlayArrow,
                                        contentDescription = stringResource(R.string.cd_play_in_app),
                                        tint = StudioOnAccent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            if (showShareAction) {
                                IconButton(
                                    onClick = onShare,
                                    modifier = Modifier.testTag("share_button_${item.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Share,
                                        contentDescription = stringResource(R.string.cd_share_file),
                                        tint = StudioTextSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        status == DownloadStatus.FAILED || status == DownloadStatus.CANCELLED -> {
                            IconButton(
                                onClick = onRetry,
                                modifier = Modifier.testTag("retry_button_${item.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = stringResource(R.string.cd_retry_download),
                                    tint = StudioAccent
                                )
                            }
                        }
                    }

                    if (showDeleteAction && !showProgressSection) {
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.testTag("delete_button_${item.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Delete,
                                contentDescription = stringResource(R.string.cd_delete_record),
                                tint = StudioTextSecondary
                            )
                        }
                    }
                }
            }

            if (showProgressSection) {
                Spacer(modifier = Modifier.height(StudioSpacing.smMd))

                val realFraction = when (status) {
                    DownloadStatus.DOWNLOADING, DownloadStatus.PAUSED -> (item.progressPercent / 100f).coerceIn(0f, 1f)
                    DownloadStatus.PROCESSING, DownloadStatus.SAVING -> 1f
                    DownloadStatus.QUEUED -> 0.05f
                    else -> 0f
                }

                SoundwaveProgressBar(
                    progress = realFraction,
                    isPaused = isPaused,
                    animationsEnabled = animationsEnabled
                )

                Spacer(modifier = Modifier.height(StudioSpacing.sm))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val stageText = when (status) {
                        DownloadStatus.QUEUED -> stringResource(R.string.status_queued)
                        DownloadStatus.DOWNLOADING -> "%${item.progressPercent}"
                        DownloadStatus.PAUSED -> {
                            if (item.progressPercent > 0) {
                                "${stringResource(R.string.status_paused)} • %${item.progressPercent}"
                            } else {
                                stringResource(R.string.status_paused)
                            }
                        }
                        DownloadStatus.PROCESSING -> stringResource(R.string.status_processing)
                        DownloadStatus.SAVING -> stringResource(R.string.status_saving)
                        else -> ""
                    }
                    Text(
                        text = stageText,
                        style = StudioMonoLabel,
                        color = if (isPaused) StudioTextSecondary else StudioAccent
                    )

                    val byteTelemetry = when {
                        item.downloadedBytes > 0L && item.totalBytes > 0L ->
                            "${SystemChecks.formatBytes(item.downloadedBytes)} / ${SystemChecks.formatBytes(item.totalBytes)}"
                        item.totalBytes > 0L ->
                            SystemChecks.formatBytes(item.totalBytes)
                        else -> null
                    }
                    val telemetry = listOfNotNull(
                        byteTelemetry,
                        item.speedText.takeIf { it.isNotBlank() && !isPaused },
                        SystemChecks.formatEta(item.etaSeconds).takeIf { it.isNotBlank() && !isPaused }
                    ).joinToString(" • ")

                    if (telemetry.isNotBlank()) {
                        Text(
                            text = telemetry,
                            style = StudioMonoLabel,
                            color = StudioTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = StudioSpacing.sm)
                        )
                    }
                }

                if (isPaused && !item.errorMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(StudioSpacing.xs))
                    Text(
                        text = item.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if ((status == DownloadStatus.FAILED || status == DownloadStatus.CANCELLED) && !item.errorMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(StudioSpacing.sm))
                Text(
                    text = item.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
