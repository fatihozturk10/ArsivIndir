package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.SystemChecks
import com.example.data.DownloadEntity
import com.example.data.DownloadStatus
import com.example.ui.DownloadModeTab
import com.example.ui.motion.StudioHaptics
import com.example.ui.motion.StudioMotion
import com.example.ui.motion.pressScaleHaptic
import com.example.ui.theme.StudioAccent
import com.example.ui.theme.StudioAccentEnd
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioBrushes
import com.example.ui.theme.StudioCorners
import com.example.ui.theme.StudioElevatedSurface
import com.example.ui.theme.StudioMonoLabel
import com.example.ui.theme.StudioOnAccent
import com.example.ui.theme.StudioOnSuccess
import com.example.ui.theme.StudioSpacing
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary

@Composable
fun SlidingModeSelector(
    selectedMode: DownloadModeTab,
    animationsEnabled: Boolean,
    onSelectMode: (DownloadModeTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedIndex = if (selectedMode == DownloadModeTab.VIDEO) 0 else 1
    val indicatorFraction by animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = StudioMotion.pillSpringSpec(animationsEnabled),
        label = "mode_selector_indicator"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(StudioCorners.button)
            .background(StudioElevatedSurface)
            .border(1.dp, StudioBorder, StudioCorners.button)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(StudioSpacing.xs)
                .drawBehind {
                    val halfWidth = size.width / 2f
                    val left = halfWidth * indicatorFraction
                    val radius = 12.dp.toPx()
                    drawRoundRect(
                        color = StudioSurface,
                        topLeft = Offset(left, 0f),
                        size = Size(halfWidth, size.height),
                        cornerRadius = CornerRadius(radius, radius)
                    )
                    drawRoundRect(
                        color = StudioBorder,
                        topLeft = Offset(left, 0f),
                        size = Size(halfWidth, size.height),
                        cornerRadius = CornerRadius(radius, radius),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
                    )
                },
            verticalAlignment = Alignment.CenterVertically
        ) {
            ModeSegment(
                label = stringResource(R.string.tab_video_mp4),
                icon = Icons.Outlined.Videocam,
                selected = selectedMode == DownloadModeTab.VIDEO,
                animationsEnabled = animationsEnabled,
                onClick = { onSelectMode(DownloadModeTab.VIDEO) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("mode_video_tab")
            )
            ModeSegment(
                label = stringResource(R.string.tab_audio_only),
                icon = Icons.Outlined.Headphones,
                selected = selectedMode == DownloadModeTab.AUDIO,
                animationsEnabled = animationsEnabled,
                onClick = { onSelectMode(DownloadModeTab.AUDIO) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("mode_audio_tab")
            )
        }
    }
}

@Composable
private fun ModeSegment(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    animationsEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val contentColor by animateColorAsState(
        targetValue = if (selected) StudioTextPrimary else StudioTextSecondary,
        animationSpec = StudioMotion.fastTweenSpec(animationsEnabled, StudioMotion.MICRO_MS),
        label = "mode_segment_color"
    )
    val iconColor by animateColorAsState(
        targetValue = if (selected) StudioAccent else StudioTextSecondary,
        animationSpec = StudioMotion.fastTweenSpec(animationsEnabled, StudioMotion.MICRO_MS),
        label = "mode_segment_icon"
    )

    Box(
        modifier = modifier
            .fillMaxHeight()
            .pressScaleHaptic(interactionSource, animationsEnabled)
            .clip(StudioCorners.chip)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(StudioSpacing.sm)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Soundwave progress bar that fills strictly left-to-right according to the real download percentage.
 */
@Composable
fun SoundwaveProgressBar(
    progress: Float,
    isPaused: Boolean,
    animationsEnabled: Boolean,
    modifier: Modifier = Modifier,
    barCount: Int = 34
) {
    val clamped = progress.coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = clamped,
        animationSpec = StudioMotion.enterSpec(animationsEnabled, StudioMotion.COMPONENT_ENTER_MS),
        label = "wave_progress_fill"
    )

    val heights = remember(barCount) {
        List(barCount) { i ->
            val pattern = listOf(0.42f, 0.72f, 0.94f, 0.58f, 0.85f, 0.48f, 0.98f, 0.66f, 0.52f, 0.88f)
            pattern[i % pattern.size]
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(14.dp)
    ) {
        val spacing = size.width / barCount
        val barWidth = (spacing * 0.54f).coerceAtLeast(2.dp.toPx())
        val filledBrush = if (isPaused) {
            Brush.horizontalGradient(listOf(StudioTextSecondary, StudioTextSecondary))
        } else {
            StudioBrushes.progressBar
        }
        val activeThresholdX = size.width * animatedProgress

        for (i in 0 until barCount) {
            val left = i * spacing + (spacing - barWidth) / 2f
            val center = left + barWidth / 2f
            val h = size.height * heights[i]
            val top = (size.height - h) / 2f
            val isFilled = center <= activeThresholdX && animatedProgress > 0f
            if (isFilled) {
                drawRoundRect(
                    brush = filledBrush,
                    topLeft = Offset(left, top),
                    size = Size(barWidth, h),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                )
            } else {
                drawRoundRect(
                    color = StudioBorder,
                    topLeft = Offset(left, top),
                    size = Size(barWidth, h),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                )
            }
        }
    }
}

/**
 * Primary Download button that morphs into a real-percentage left-to-right soundwave bar
 * with Pause/Resume/Cancel controls, and draws an animated checkmark upon completion.
 */
@Composable
fun MorphingDownloadButton(
    download: DownloadEntity?,
    animationsEnabled: Boolean,
    onStartDownload: () -> Unit,
    onPauseDownload: (DownloadEntity) -> Unit,
    onResumeDownload: (DownloadEntity) -> Unit,
    onCancelDownload: (DownloadEntity) -> Unit,
    onOpenCompleted: (DownloadEntity) -> Unit,
    modifier: Modifier = Modifier,
    sizeBadge: String? = null
) {
    val view = LocalView.current
    val status = download?.downloadStatus()
    val isActive = status?.isActive == true
    val isPaused = status == DownloadStatus.PAUSED
    val isInProgress = isActive || isPaused
    val isCompleted = status == DownloadStatus.COMPLETED
    val isFailed = status == DownloadStatus.FAILED || status == DownloadStatus.CANCELLED

    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()

    val progressTarget = when {
        status == DownloadStatus.DOWNLOADING || isPaused -> (download.progressPercent / 100f).coerceIn(0f, 1f)
        status == DownloadStatus.PROCESSING || status == DownloadStatus.SAVING -> 1f
        status == DownloadStatus.QUEUED -> 0.06f
        else -> 0f
    }

    val animatedFill by animateFloatAsState(
        targetValue = progressTarget,
        animationSpec = StudioMotion.enterSpec(animationsEnabled, StudioMotion.COMPONENT_ENTER_MS),
        label = "button_progress_fill"
    )

    val checkProgress = remember { Animatable(0f) }
    LaunchedEffect(isCompleted, animationsEnabled) {
        if (isCompleted) {
            StudioHaptics.performSuccess(view)
            if (animationsEnabled) {
                checkProgress.snapTo(0f)
                checkProgress.animateTo(1f, animationSpec = tween(durationMillis = 250, easing = StudioMotion.EnterEasing))
            } else {
                checkProgress.snapTo(1f)
            }
        } else {
            checkProgress.snapTo(0f)
        }
    }

    val shape = StudioCorners.button
    val bgBrush = when {
        isCompleted -> StudioBrushes.successCta
        isInProgress -> Brush.horizontalGradient(listOf(StudioElevatedSurface, StudioElevatedSurface))
        else -> StudioBrushes.primaryCta
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .pressScaleHaptic(
                interactionSource = interactionSource,
                animationsEnabled = animationsEnabled,
                enabled = !isInProgress
            )
            .clip(shape)
            .background(bgBrush)
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = when {
                    isFocused -> StudioTextPrimary
                    isActive -> StudioAccent.copy(alpha = 0.55f)
                    isInProgress -> StudioBorder
                    else -> Color.Transparent
                },
                shape = shape
            )
            .drawBehind {
                if (isInProgress && animatedFill > 0f) {
                    val fillWidth = (size.width * animatedFill).coerceAtLeast(8.dp.toPx())
                    val alphaScale = if (isPaused) 0.35f else 1f
                    // Subtle warm gradient fill left-to-right behind the wave bars
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                StudioAccent.copy(alpha = 0.18f * alphaScale),
                                StudioAccentEnd.copy(alpha = 0.16f * alphaScale)
                            ),
                            startX = 0f,
                            endX = fillWidth
                        ),
                        topLeft = Offset.Zero,
                        size = Size(fillWidth, size.height)
                    )
                    // Crisp bottom soundwave rail
                    val barCount = 32
                    val spacing = size.width / barCount
                    val barW = (spacing * 0.45f).coerceAtLeast(2.dp.toPx())
                    val pattern = floatArrayOf(0.45f, 0.85f, 0.65f, 1.0f, 0.55f, 0.9f, 0.4f, 0.78f)
                    val maxBarH = 6.dp.toPx()
                    for (i in 0 until barCount) {
                        val bx = i * spacing + (spacing - barW) / 2f
                        val bh = maxBarH * pattern[i % pattern.size]
                        val active = (bx + barW / 2f) <= fillWidth
                        drawRoundRect(
                            color = if (active) {
                                (if (isPaused) StudioTextSecondary else StudioAccent).copy(alpha = 0.9f)
                            } else {
                                StudioBorder
                            },
                            topLeft = Offset(bx, size.height - bh - 3.dp.toPx()),
                            size = Size(barW, bh),
                            cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                        )
                    }
                }
            }
            .then(
                if (!isInProgress) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Button,
                        onClick = {
                            if (isCompleted && download != null) {
                                onOpenCompleted(download)
                            } else {
                                StudioHaptics.performDownloadStart(view)
                                onStartDownload()
                            }
                        }
                    )
                } else {
                    Modifier
                }
            )
            .testTag("start_download_button"),
        contentAlignment = Alignment.Center
    ) {
        when {
            isInProgress && download != null -> {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = StudioSpacing.md, end = StudioSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(StudioSpacing.sm),
                        modifier = Modifier.weight(1f)
                    ) {
                        val percentOrStage = when (status) {
                            DownloadStatus.QUEUED -> stringResource(R.string.status_queued)
                            DownloadStatus.DOWNLOADING -> "%${download.progressPercent}"
                            DownloadStatus.PAUSED -> if (download.progressPercent > 0) {
                                "${stringResource(R.string.status_paused)} • %${download.progressPercent}"
                            } else {
                                stringResource(R.string.status_paused)
                            }
                            DownloadStatus.PROCESSING -> stringResource(R.string.status_processing)
                            DownloadStatus.SAVING -> stringResource(R.string.status_saving)
                            else -> ""
                        }
                        Text(
                            text = percentOrStage,
                            style = StudioMonoLabel,
                            color = if (isPaused) StudioTextSecondary else StudioAccent
                        )

                        val liveBytePart = if (download.downloadedBytes > 0L && download.totalBytes > 0L) {
                            "${SystemChecks.formatBytes(download.downloadedBytes)} / ${SystemChecks.formatBytes(download.totalBytes)}"
                        } else if (download.totalBytes > 0L) {
                            SystemChecks.formatBytes(download.totalBytes)
                        } else {
                            null
                        }

                        val telemetryLine = listOfNotNull(
                            liveBytePart,
                            download.speedText.takeIf { it.isNotBlank() && status == DownloadStatus.DOWNLOADING }
                        ).joinToString(" • ")

                        if (telemetryLine.isNotBlank()) {
                            Text(
                                text = telemetryLine,
                                style = StudioMonoLabel,
                                color = StudioTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isPaused) {
                            IconButton(
                                onClick = { onResumeDownload(download) },
                                modifier = Modifier.testTag("morph_resume_download_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.PlayArrow,
                                    contentDescription = stringResource(R.string.cd_resume_download),
                                    tint = StudioAccent,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        } else {
                            IconButton(
                                onClick = { onPauseDownload(download) },
                                modifier = Modifier.testTag("morph_pause_download_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Pause,
                                    contentDescription = stringResource(R.string.cd_pause_download),
                                    tint = StudioTextPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = { onCancelDownload(download) },
                            modifier = Modifier.testTag("morph_cancel_download_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.cd_cancel_download),
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            isCompleted -> {
                val finalSize = download?.fileSizeBytes?.takeIf { it > 0L }?.let {
                    SystemChecks.formatBytes(it)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(StudioSpacing.sm)
                ) {
                    AnimatedStrokeCheckmark(
                        progress = checkProgress.value,
                        color = StudioOnSuccess,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = stringResource(R.string.status_completed),
                        style = MaterialTheme.typography.labelLarge,
                        color = StudioOnSuccess
                    )
                    if (!finalSize.isNullOrBlank()) {
                        Surface(
                            shape = StudioCorners.chip,
                            color = Color.Black.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = finalSize,
                                style = StudioMonoLabel,
                                color = StudioOnSuccess,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            else -> {
                val labelRes = if (isFailed) R.string.action_retry else R.string.action_download_short
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(StudioSpacing.sm)
                ) {
                    Icon(
                        imageVector = if (isFailed) Icons.Outlined.Refresh else Icons.Outlined.Download,
                        contentDescription = null,
                        tint = StudioOnAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(labelRes),
                        style = MaterialTheme.typography.labelLarge,
                        color = StudioOnAccent
                    )
                    if (!sizeBadge.isNullOrBlank()) {
                        Surface(
                            shape = StudioCorners.chip,
                            color = Color.Black.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = sizeBadge,
                                style = StudioMonoLabel,
                                color = StudioOnAccent,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ResultCardShimmerSkeleton(
    animationsEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val shimmerShift = if (animationsEnabled) {
        val infiniteTransition = rememberInfiniteTransition(label = "shimmer_sweep")
        val value by infiniteTransition.animateFloat(
            initialValue = -0.6f,
            targetValue = 1.8f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "shimmer_x"
        )
        value
    } else {
        0.5f
    }

    val shimmerBrush = Brush.linearGradient(
        colors = listOf(
            StudioSurface,
            StudioElevatedSurface,
            StudioSurface
        ),
        start = Offset(shimmerShift * 700f - 220f, 0f),
        end = Offset(shimmerShift * 700f + 220f, 320f)
    )

    LuminousGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("result_shimmer_skeleton"),
        shape = StudioCorners.card
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(shimmerBrush)
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(StudioSpacing.md),
                verticalArrangement = Arrangement.spacedBy(StudioSpacing.md)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(StudioSpacing.sm)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.84f)
                            .height(20.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(shimmerBrush)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.46f)
                            .height(14.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(shimmerBrush)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(StudioSpacing.sm)) {
                    repeat(3) {
                        Box(
                            modifier = Modifier
                                .width(88.dp)
                                .height(40.dp)
                                .clip(StudioCorners.chip)
                                .background(shimmerBrush)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(StudioCorners.button)
                        .background(shimmerBrush)
                )
            }
        }
    }
}
