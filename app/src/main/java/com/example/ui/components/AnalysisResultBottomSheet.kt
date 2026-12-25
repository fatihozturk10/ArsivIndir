package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.AudioFormatPreference
import com.example.core.MediaInfo
import com.example.core.SystemChecks
import com.example.data.DownloadEntity
import com.example.ui.DownloadModeTab
import com.example.ui.motion.pressScaleHaptic
import com.example.ui.theme.StudioAccent
import com.example.ui.theme.StudioAccentContainer
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCorners
import com.example.ui.theme.StudioElevatedSurface
import com.example.ui.theme.StudioMonoLabel
import com.example.ui.theme.StudioSpacing
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AnalysisResultBottomSheet(
    mediaInfo: MediaInfo,
    customFilename: String,
    downloadSubtitles: Boolean,
    selectedMode: DownloadModeTab,
    selectedQualityId: String?,
    selectedAudioFormat: AudioFormatPreference,
    previewDownload: DownloadEntity?,
    animationsEnabled: Boolean,
    onCustomFilenameChanged: (String) -> Unit,
    onToggleDownloadSubtitles: () -> Unit,
    onSelectMode: (DownloadModeTab) -> Unit,
    onSelectQuality: (String) -> Unit,
    onSelectAudioFormat: (AudioFormatPreference) -> Unit,
    onStartDownload: () -> Unit,
    onPauseDownload: (DownloadEntity) -> Unit,
    onResumeDownload: (DownloadEntity) -> Unit,
    onCancelDownload: (DownloadEntity) -> Unit,
    onOpenCompleted: (DownloadEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val selectedQuality = mediaInfo.videoQualities.firstOrNull { it.id == selectedQualityId }
        ?: mediaInfo.videoQualities.firstOrNull()

    val activeSizeBytes = when (selectedMode) {
        DownloadModeTab.VIDEO -> selectedQuality?.estimatedSizeBytes ?: 0L
        DownloadModeTab.AUDIO -> mediaInfo.estimatedAudioBytes
    }
    val sizeBadge = activeSizeBytes.takeIf { it > 0L }?.let {
        SystemChecks.formatBytes(it, approximate = !mediaInfo.isDirectHttp)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StudioSurface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = { BottomSheetDefaults.DragHandle(color = StudioBorder) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = StudioSpacing.lg)
                .padding(bottom = StudioSpacing.lg)
                .testTag("analysis_result_sheet"),
            verticalArrangement = Arrangement.spacedBy(StudioSpacing.md)
        ) {
            // Sheet Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.analysis_sheet_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = StudioTextPrimary
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("analysis_sheet_close")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.action_cancel),
                        tint = StudioTextSecondary
                    )
                }
            }

            // Thumbnail Preview + Duration & Size Chips
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(StudioCorners.button)
                    .background(StudioElevatedSurface)
                    .border(1.dp, StudioBorder, StudioCorners.button),
                contentAlignment = Alignment.Center
            ) {
                if (!mediaInfo.thumbnailUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = mediaInfo.thumbnailUrl,
                        contentDescription = stringResource(R.string.cd_video_thumbnail),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.Videocam,
                        contentDescription = null,
                        tint = StudioTextSecondary,
                        modifier = Modifier.size(36.dp)
                    )
                }

                if (mediaInfo.durationSeconds > 0L) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.78f),
                        shape = StudioCorners.chip,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(StudioSpacing.smMd)
                    ) {
                        Text(
                            text = SystemChecks.formatDuration(mediaInfo.durationSeconds),
                            style = StudioMonoLabel,
                            color = StudioTextPrimary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Title & Source
            Column(verticalArrangement = Arrangement.spacedBy(StudioSpacing.xs)) {
                Text(
                    text = mediaInfo.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = StudioTextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val subtitle = listOfNotNull(
                    mediaInfo.uploader.takeIf { it.isNotBlank() },
                    mediaInfo.extractor.takeIf { it.isNotBlank() }
                ).joinToString(" • ")
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Mode selector inside sheet (keeps Video / Audio switch effortless)
            SlidingModeSelector(
                selectedMode = selectedMode,
                animationsEnabled = animationsEnabled,
                onSelectMode = onSelectMode
            )

            // Editable filename input
            var filenameFocused by remember { mutableStateOf(false) }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.download_filename_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = StudioTextSecondary
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(StudioCorners.button)
                        .background(StudioElevatedSurface)
                        .border(
                            width = if (filenameFocused) 1.5.dp else 1.dp,
                            color = if (filenameFocused) StudioAccent else StudioBorder,
                            shape = StudioCorners.button
                        )
                        .padding(horizontal = StudioSpacing.smMd, vertical = StudioSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(StudioSpacing.sm)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = null,
                        tint = if (filenameFocused) StudioAccent else StudioTextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (customFilename.isEmpty()) {
                            Text(
                                text = stringResource(R.string.download_filename_placeholder),
                                style = MaterialTheme.typography.bodyMedium,
                                color = StudioTextSecondary
                            )
                        }
                        BasicTextField(
                            value = customFilename,
                            onValueChange = onCustomFilenameChanged,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = StudioTextPrimary),
                            cursorBrush = SolidColor(StudioAccent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { filenameFocused = it.isFocused }
                                .testTag("analysis_filename_input")
                        )
                    }
                }
            }

            // Quality & Size or Audio Format Chips (12dp corners, >= 48dp height)
            if (selectedMode == DownloadModeTab.VIDEO) {
                Column(verticalArrangement = Arrangement.spacedBy(StudioSpacing.sm)) {
                    Text(
                        text = stringResource(R.string.analysis_quality_section),
                        style = MaterialTheme.typography.labelMedium,
                        color = StudioTextSecondary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(StudioSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(StudioSpacing.sm)
                    ) {
                        mediaInfo.videoQualities.forEach { option ->
                            val isSelected = option.id == selectedQuality?.id
                            val sizeLabel = option.estimatedSizeBytes.takeIf { it > 0L }?.let {
                                SystemChecks.formatBytes(it, approximate = !mediaInfo.isDirectHttp)
                            }
                            ArchiveSelectableChip(
                                title = option.label,
                                subtitle = sizeLabel,
                                selected = isSelected,
                                animationsEnabled = animationsEnabled,
                                onClick = { onSelectQuality(option.id) },
                                testTag = "quality_chip_${option.id}"
                            )
                        }
                    }

                    // Subtitle toggle chip
                    if (!mediaInfo.isDirectHttp) {
                        val subInteraction = remember { MutableInteractionSource() }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .pressScaleHaptic(subInteraction, animationsEnabled)
                                .clip(StudioCorners.chip)
                                .background(if (downloadSubtitles) StudioAccentContainer else StudioElevatedSurface)
                                .border(
                                    width = 1.dp,
                                    color = if (downloadSubtitles) StudioAccent else StudioBorder,
                                    shape = StudioCorners.chip
                                )
                                .clickable(
                                    interactionSource = subInteraction,
                                    indication = null,
                                    role = Role.Checkbox,
                                    onClick = onToggleDownloadSubtitles
                                )
                                .padding(horizontal = StudioSpacing.smMd, vertical = StudioSpacing.sm)
                                .testTag("sheet_subtitle_toggle"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(StudioSpacing.sm)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Subtitles,
                                contentDescription = null,
                                tint = if (downloadSubtitles) StudioAccent else StudioTextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.download_subtitle_toggle_label),
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (downloadSubtitles) StudioTextPrimary else StudioTextSecondary,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = if (downloadSubtitles) "AÇIK" else "KAPALI",
                                style = StudioMonoLabel,
                                color = if (downloadSubtitles) StudioAccent else StudioTextSecondary
                            )
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(StudioSpacing.sm)) {
                    Text(
                        text = stringResource(R.string.analysis_audio_section),
                        style = MaterialTheme.typography.labelMedium,
                        color = StudioTextSecondary
                    )
                    val audioSizeText = mediaInfo.estimatedAudioBytes.takeIf { it > 0L }?.let {
                        SystemChecks.formatBytes(it, approximate = true)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(StudioSpacing.sm)
                    ) {
                        ArchiveSelectableChip(
                            title = "M4A",
                            subtitle = audioSizeText ?: stringResource(R.string.audio_m4a_label),
                            selected = selectedAudioFormat == AudioFormatPreference.M4A,
                            animationsEnabled = animationsEnabled,
                            onClick = { onSelectAudioFormat(AudioFormatPreference.M4A) },
                            testTag = "audio_chip_m4a",
                            modifier = Modifier.weight(1f)
                        )
                        ArchiveSelectableChip(
                            title = "MP3",
                            subtitle = audioSizeText ?: stringResource(R.string.audio_mp3_label),
                            selected = selectedAudioFormat == AudioFormatPreference.MP3,
                            animationsEnabled = animationsEnabled,
                            onClick = { onSelectAudioFormat(AudioFormatPreference.MP3) },
                            testTag = "audio_chip_mp3",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(StudioSpacing.xs))

            // Primary Morphing Download Button (Download -> Soundwave Progress -> Checkmark)
            MorphingDownloadButton(
                download = previewDownload,
                animationsEnabled = animationsEnabled,
                onStartDownload = onStartDownload,
                onPauseDownload = onPauseDownload,
                onResumeDownload = onResumeDownload,
                onCancelDownload = onCancelDownload,
                onOpenCompleted = { completed ->
                    onDismiss()
                    onOpenCompleted(completed)
                },
                sizeBadge = sizeBadge
            )
        }
    }
}

@Composable
private fun ArchiveSelectableChip(
    title: String,
    subtitle: String?,
    selected: Boolean,
    animationsEnabled: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .pressScaleHaptic(interaction, animationsEnabled)
            .clip(StudioCorners.chip)
            .background(if (selected) StudioAccentContainer else StudioElevatedSurface)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) StudioAccent else StudioBorder,
                shape = StudioCorners.chip
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick
            )
            .padding(horizontal = StudioSpacing.smMd, vertical = StudioSpacing.sm)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) StudioAccent else StudioTextPrimary,
            maxLines = 1
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = StudioMonoLabel,
                color = if (selected) StudioTextPrimary else StudioTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
