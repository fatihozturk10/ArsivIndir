package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.VideocamOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.browser.BrowserDownloadSelection
import com.example.browser.CapturedMediaFormat
import com.example.browser.CapturedMediaItem
import com.example.browser.CapturedSubtitleTrack
import com.example.browser.MediaContentTag
import com.example.core.SystemChecks
import com.example.ui.motion.StudioMotion
import com.example.ui.motion.pressScaleHaptic
import com.example.ui.theme.StudioAccent
import com.example.ui.theme.StudioAccentContainer
import com.example.ui.theme.StudioBackground
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioBrushes
import com.example.ui.theme.StudioCorners
import com.example.ui.theme.StudioElevatedSurface
import com.example.ui.theme.StudioGlassSurface
import com.example.ui.theme.StudioMonoLabel
import com.example.ui.theme.StudioOnAccent
import com.example.ui.theme.StudioSpacing
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioSuccessContainer
import com.example.ui.theme.StudioSurface

private data class PreviewRequest(
    val item: CapturedMediaItem,
    val previewUrl: String,
    val indexBadge: String
)

private val FALLBACK_QUALITY_OPTIONS: List<Pair<Int?, Int>> = listOf(
    null to R.string.browser_quality_best,
    1080 to 0,
    720 to 0,
    480 to 0,
    360 to 0
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CapturedMediaBottomSheet(
    items: List<CapturedMediaItem>,
    pageSubtitles: List<CapturedSubtitleTrack>,
    selectedVariants: Map<String, String>,
    drmWarningMessage: String?,
    animationsEnabled: Boolean,
    onSelectVariant: (mediaId: String, variantId: String) -> Unit,
    onDownloadClick: (item: CapturedMediaItem, selection: BrowserDownloadSelection) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var activePreview by remember { mutableStateOf<PreviewRequest?>(null) }

    val maxDurationSec = remember(items) { items.maxOfOrNull { it.durationSeconds } ?: 0L }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StudioSurface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.testTag("captured_media_bottom_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = StudioSpacing.lg)
                .padding(bottom = StudioSpacing.lg)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(StudioSpacing.sm)
                ) {
                    GlowingStatusDot(
                        color = if (items.isNotEmpty()) StudioAccent else MaterialTheme.colorScheme.outline,
                        animationsEnabled = animationsEnabled && items.isNotEmpty()
                    )
                    Text(
                        text = stringResource(R.string.browser_captured_sheet_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = StudioAccentContainer,
                    border = BorderStroke(1.dp, StudioAccent.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = items.size.toString(),
                        style = StudioMonoLabel,
                        color = StudioAccent,
                        modifier = Modifier.padding(horizontal = StudioSpacing.md, vertical = 4.dp)
                    )
                }
            }

            if (items.size > 1) {
                Spacer(modifier = Modifier.height(StudioSpacing.xs))
                Text(
                    text = stringResource(R.string.browser_captured_multi_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(StudioSpacing.md))

            if (!drmWarningMessage.isNullOrBlank()) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("browser_drm_warning_card"),
                    shape = StudioCorners.button,
                    color = MaterialTheme.colorScheme.errorContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(StudioSpacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(StudioSpacing.sm)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = drmWarningMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(StudioSpacing.md))
            }

            if (items.isEmpty()) {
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
                            imageVector = Icons.Outlined.VideocamOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = stringResource(R.string.browser_no_media_yet),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 540.dp),
                    contentPadding = PaddingValues(vertical = StudioSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(StudioSpacing.md)
                ) {
                    itemsIndexed(items = items, key = { _, media -> media.id }) { index, media ->
                        val roleBadge = when {
                            items.size <= 1 -> null
                            index == 0 && (media.durationSeconds >= 180L || media.hlsVariants.isNotEmpty()) ->
                                stringResource(R.string.browser_role_main_video)
                            media.durationSeconds in 1L..179L && maxDurationSec >= 600L ->
                                stringResource(R.string.browser_role_short_trailer)
                            else -> null
                        }
                        val mergedSubtitles = remember(media.subtitleTracks, pageSubtitles) {
                            (media.subtitleTracks + pageSubtitles).distinctBy { it.id }
                        }
                        val badgeLabel = "#${index + 1}"

                        CapturedMediaRowCard(
                            item = media,
                            indexBadge = badgeLabel,
                            roleBadge = roleBadge,
                            availableSubtitles = mergedSubtitles,
                            selectedVariantId = selectedVariants[media.id]
                                ?: media.hlsVariants.firstOrNull()?.id,
                            animationsEnabled = animationsEnabled,
                            onSelectVariant = { variantId -> onSelectVariant(media.id, variantId) },
                            onPreviewClick = { previewUrl ->
                                activePreview = PreviewRequest(
                                    item = media,
                                    previewUrl = previewUrl,
                                    indexBadge = badgeLabel
                                )
                            },
                            onDownloadClick = { selection -> onDownloadClick(media, selection) }
                        )
                    }
                }
            }
        }
    }

    activePreview?.let { req ->
        CapturedVideoPreviewDialog(
            item = req.item,
            previewUrl = req.previewUrl,
            indexBadge = req.indexBadge,
            onDismiss = { activePreview = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CapturedMediaRowCard(
    item: CapturedMediaItem,
    indexBadge: String,
    roleBadge: String?,
    availableSubtitles: List<CapturedSubtitleTrack>,
    selectedVariantId: String?,
    animationsEnabled: Boolean,
    onSelectVariant: (String) -> Unit,
    onPreviewClick: (previewUrl: String) -> Unit,
    onDownloadClick: (BrowserDownloadSelection) -> Unit
) {
    var editableTitle by remember(item.id, item.title) { mutableStateOf(item.title) }
    var audioOnly by remember(item.id) { mutableStateOf(false) }
    var fallbackMaxHeight by remember(item.id) { mutableStateOf<Int?>(null) }
    var selectedAudioTrackId by remember(item.id, item.audioTracks) {
        mutableStateOf(
            item.audioTracks.firstOrNull { it.isDefault }?.id
                ?: item.audioTracks.firstOrNull()?.id
        )
    }
    var selectedContentTag by remember(item.id, item.detectedTag) {
        mutableStateOf(item.detectedTag)
    }
    // Subtitle selection: null = none, specific track = external/HLS subtitle, autoSubtitles = yt-dlp TR/EN
    var selectedSubtitleTrack by remember(item.id, availableSubtitles) {
        mutableStateOf(
            availableSubtitles.firstOrNull { it.language.equals("tr", ignoreCase = true) }
        )
    }
    var autoSubtitles by remember(item.id) { mutableStateOf(false) }

    val selectedVariant = remember(item.hlsVariants, selectedVariantId) {
        item.hlsVariants.firstOrNull { it.id == selectedVariantId }
            ?: item.hlsVariants.firstOrNull()
    }

    val effectiveSizeBytes = remember(item, selectedVariant, audioOnly) {
        if (audioOnly) 0L
        else selectedVariant?.estimatedSizeBytes?.takeIf { it > 0L }
            ?: item.contentLengthBytes.takeIf { it > 0L }
            ?: 0L
    }
    val isEstimated = remember(item, selectedVariant) {
        selectedVariant != null || item.isEstimatedSize || !item.format.isDirectFile
    }
    val formattedSize = remember(effectiveSizeBytes, isEstimated) {
        SystemChecks.formatBytes(effectiveSizeBytes, approximate = isEstimated)
    }
    val effectiveDuration = selectedVariant?.durationSeconds?.takeIf { it > 0L } ?: item.durationSeconds
    val previewStreamUrl = selectedVariant?.streamUrl?.takeIf { it.isNotBlank() } ?: item.url

    LuminousGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("captured_media_card_${item.id}"),
        shape = StudioCorners.card,
        containerColor = StudioElevatedSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(StudioSpacing.md),
            verticalArrangement = Arrangement.spacedBy(StudioSpacing.smMd)
        ) {
            // 1. Visual Identification Header: Poster + Index # + Role + Source Hint + Live Önizle Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(StudioSpacing.smMd),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(84.dp)
                        .height(54.dp)
                        .clip(StudioCorners.chip)
                        .background(StudioBackground)
                        .border(1.dp, StudioBorder, StudioCorners.chip)
                        .clickable(
                            role = Role.Button,
                            onClick = { onPreviewClick(previewStreamUrl) }
                        )
                        .testTag("captured_poster_preview_${item.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    if (!item.posterUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = item.posterUrl,
                            contentDescription = stringResource(R.string.cd_preview_video),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(StudioBackground.copy(alpha = 0.32f))
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Movie,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    // Index badge (#1, #2, #3)
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(4.dp),
                        shape = RoundedCornerShape(6.dp),
                        color = StudioBackground.copy(alpha = 0.85f)
                    ) {
                        Text(
                            text = indexBadge,
                            style = StudioMonoLabel,
                            color = StudioAccent,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }

                    Icon(
                        imageVector = Icons.Outlined.PlayCircleOutline,
                        contentDescription = stringResource(R.string.cd_preview_video),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(22.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = StudioAccentContainer,
                            border = BorderStroke(1.dp, StudioAccent.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = item.format.badge,
                                style = StudioMonoLabel,
                                color = StudioAccent,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }

                        if (!roleBadge.isNullOrBlank()) {
                            val isMain = roleBadge == stringResource(R.string.browser_role_main_video)
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isMain) StudioSuccessContainer else StudioSurface,
                                border = BorderStroke(
                                    1.dp,
                                    if (isMain) StudioSuccess.copy(alpha = 0.5f) else StudioBorder
                                )
                            ) {
                                Text(
                                    text = roleBadge,
                                    style = StudioMonoLabel,
                                    color = if (isMain) StudioSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    val sourceMeta = buildList {
                        if (item.sourceHost.isNotBlank()) add(item.sourceHost)
                        item.sourceHint?.takeIf { it.isNotBlank() }?.let { add(it) }
                    }.joinToString(" • ")

                    if (sourceMeta.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Language,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = sourceMeta,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(StudioSpacing.sm)
                    ) {
                        val resLabel = selectedVariant?.label ?: item.resolutionLabel
                        if (!resLabel.isNullOrBlank() && !audioOnly) {
                            Text(
                                text = resLabel,
                                style = StudioMonoLabel,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (effectiveDuration > 0L) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Schedule,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = SystemChecks.formatDuration(effectiveDuration),
                                    style = StudioMonoLabel,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (formattedSize.isNotBlank()) {
                            Text(
                                text = formattedSize,
                                style = StudioMonoLabel,
                                color = StudioAccent
                            )
                        }
                    }
                }

                // Dedicated 48dp Live Preview button
                val previewInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .pressScaleHaptic(previewInteraction, animationsEnabled)
                        .clip(StudioCorners.chip)
                        .background(StudioSurface)
                        .border(1.dp, StudioAccent.copy(alpha = 0.55f), StudioCorners.chip)
                        .clickable(
                            interactionSource = previewInteraction,
                            indication = null,
                            role = Role.Button,
                            onClick = { onPreviewClick(previewStreamUrl) }
                        )
                        .padding(horizontal = StudioSpacing.smMd)
                        .testTag("captured_preview_button_${item.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PlayCircleOutline,
                            contentDescription = stringResource(R.string.cd_preview_video),
                            tint = StudioAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.browser_preview_action),
                            style = MaterialTheme.typography.labelMedium,
                            color = StudioAccent
                        )
                    }
                }
            }

            // 2. Editable filename field
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(StudioCorners.chip)
                    .background(StudioGlassSurface)
                    .border(1.dp, StudioBrushes.glassBorder, StudioCorners.chip)
                    .padding(horizontal = StudioSpacing.smMd, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = null,
                    tint = StudioAccent,
                    modifier = Modifier.size(16.dp)
                )
                Box(modifier = Modifier.weight(1f)) {
                    if (editableTitle.isEmpty()) {
                        Text(
                            text = stringResource(R.string.filename_input_placeholder),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = editableTitle,
                        onValueChange = { editableTitle = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.titleSmall.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(StudioAccent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("captured_filename_input_${item.id}")
                    )
                }
            }

            // 3. Quality Selection (ALWAYS visible: Multi-variant HLS/DASH OR fallback ceiling OR Original + Audio-only)
            SectionMiniHeader(
                icon = Icons.Outlined.HighQuality,
                title = stringResource(R.string.browser_section_quality)
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(StudioSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(StudioSpacing.sm),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (item.hlsVariants.isNotEmpty()) {
                    item.hlsVariants.take(6).forEach { variant ->
                        val isSelected = !audioOnly && variant.id == selectedVariant?.id
                        val variantSize = SystemChecks.formatBytes(variant.estimatedSizeBytes, approximate = true)
                        val chipLabel = if (variantSize.isNotBlank()) {
                            "${variant.label} • $variantSize"
                        } else {
                            variant.label
                        }
                        SelectableArchiveChip(
                            label = chipLabel,
                            selected = isSelected,
                            animationsEnabled = animationsEnabled,
                            testTag = "hls_variant_${variant.id}",
                            onClick = {
                                audioOnly = false
                                onSelectVariant(variant.id)
                            }
                        )
                    }
                } else if (!item.format.isDirectFile) {
                    FALLBACK_QUALITY_OPTIONS.forEach { (heightOpt, labelRes) ->
                        val isSelected = !audioOnly && fallbackMaxHeight == heightOpt
                        val label = if (heightOpt == null) {
                            stringResource(labelRes)
                        } else {
                            "${heightOpt}p"
                        }
                        SelectableArchiveChip(
                            label = label,
                            selected = isSelected,
                            animationsEnabled = animationsEnabled,
                            testTag = "fallback_quality_${heightOpt ?: "best"}",
                            onClick = {
                                audioOnly = false
                                fallbackMaxHeight = heightOpt
                            }
                        )
                    }
                } else {
                    val originalLabel = buildString {
                        append(stringResource(R.string.browser_quality_original))
                        item.resolutionLabel?.takeIf { it.isNotBlank() }?.let { append(" • $it") }
                    }
                    SelectableArchiveChip(
                        label = originalLabel,
                        selected = !audioOnly,
                        animationsEnabled = animationsEnabled,
                        testTag = "direct_quality_original",
                        onClick = { audioOnly = false }
                    )
                }

                SelectableArchiveChip(
                    label = stringResource(R.string.browser_quality_audio_only),
                    selected = audioOnly,
                    animationsEnabled = animationsEnabled,
                    testTag = "quality_audio_only_${item.id}",
                    onClick = { audioOnly = true }
                )
            }

            // 4. Audio / Dubbing Track Selection (real HLS/DASH tracks if present) + Version Tag
            if (item.audioTracks.isNotEmpty()) {
                SectionMiniHeader(
                    icon = Icons.Outlined.GraphicEq,
                    title = stringResource(R.string.browser_section_audio_dub)
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(StudioSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(StudioSpacing.sm),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    item.audioTracks.forEach { track ->
                        SelectableArchiveChip(
                            label = track.label,
                            selected = selectedAudioTrackId == track.id,
                            animationsEnabled = animationsEnabled,
                            testTag = "audio_track_${track.id}",
                            onClick = { selectedAudioTrackId = track.id }
                        )
                    }
                }
            }

            SectionMiniHeader(
                icon = Icons.Outlined.GraphicEq,
                title = stringResource(R.string.browser_section_version_tag)
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(StudioSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(StudioSpacing.sm),
                modifier = Modifier.fillMaxWidth()
            ) {
                MediaContentTag.entries.forEach { tag ->
                    SelectableArchiveChip(
                        label = tag.displayLabel,
                        selected = selectedContentTag == tag,
                        animationsEnabled = animationsEnabled,
                        testTag = "content_tag_${tag.name.lowercase()}",
                        onClick = { selectedContentTag = tag }
                    )
                }
            }

            // 5. Subtitle Selection (when not audioOnly)
            if (!audioOnly) {
                SectionMiniHeader(
                    icon = Icons.Outlined.Subtitles,
                    title = stringResource(R.string.browser_section_subtitles)
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(StudioSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(StudioSpacing.sm),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    SelectableArchiveChip(
                        label = stringResource(R.string.browser_subtitle_none),
                        selected = selectedSubtitleTrack == null && !autoSubtitles,
                        animationsEnabled = animationsEnabled,
                        testTag = "subtitle_none_${item.id}",
                        onClick = {
                            selectedSubtitleTrack = null
                            autoSubtitles = false
                        }
                    )

                    availableSubtitles.take(5).forEach { sub ->
                        SelectableArchiveChip(
                            label = sub.label,
                            selected = selectedSubtitleTrack?.id == sub.id,
                            animationsEnabled = animationsEnabled,
                            testTag = "subtitle_track_${sub.id}",
                            onClick = {
                                selectedSubtitleTrack = sub
                                autoSubtitles = false
                            }
                        )
                    }

                    if (!item.format.isDirectFile) {
                        SelectableArchiveChip(
                            label = stringResource(R.string.browser_subtitle_auto),
                            selected = autoSubtitles && selectedSubtitleTrack == null,
                            animationsEnabled = animationsEnabled,
                            testTag = "subtitle_auto_${item.id}",
                            onClick = {
                                selectedSubtitleTrack = null
                                autoSubtitles = true
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            NextGenGradientButton(
                text = stringResource(R.string.action_download_short),
                icon = Icons.Outlined.Download,
                trailingBadge = formattedSize.takeIf { it.isNotBlank() && !audioOnly },
                onClick = {
                    onDownloadClick(
                        BrowserDownloadSelection(
                            customTitle = editableTitle.trim().takeIf { it.isNotEmpty() },
                            selectedVariantId = if (audioOnly) null else selectedVariant?.id,
                            fallbackMaxHeight = if (audioOnly) null else fallbackMaxHeight,
                            audioOnly = audioOnly,
                            selectedAudioTrackId = selectedAudioTrackId,
                            selectedSubtitleTrack = if (audioOnly) null else selectedSubtitleTrack,
                            autoSubtitles = !audioOnly && autoSubtitles,
                            contentTag = selectedContentTag
                        )
                    )
                },
                animationsEnabled = animationsEnabled,
                height = 50.dp,
                testTag = "captured_download_button_${item.id}"
            )
        }
    }
}

@Composable
private fun SectionMiniHeader(
    icon: ImageVector,
    title: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SelectableArchiveChip(
    label: String,
    selected: Boolean,
    animationsEnabled: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val chipInteraction = remember { MutableInteractionSource() }
    val bgColor by animateColorAsState(
        targetValue = if (selected) StudioAccentContainer else StudioSurface,
        animationSpec = StudioMotion.fastTweenSpec(animationsEnabled, 140),
        label = "browser_chip_bg"
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) StudioAccent else MaterialTheme.colorScheme.onSurface,
        animationSpec = StudioMotion.fastTweenSpec(animationsEnabled, 140),
        label = "browser_chip_text"
    )

    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .pressScaleHaptic(chipInteraction, animationsEnabled)
            .clip(StudioCorners.chip)
            .background(bgColor)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                brush = if (selected) StudioBrushes.primaryCta else StudioBrushes.glassBorder,
                shape = StudioCorners.chip
            )
            .clickable(
                interactionSource = chipInteraction,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick
            )
            .padding(horizontal = StudioSpacing.smMd)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = StudioMonoLabel,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
