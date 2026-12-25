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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.VideocamOff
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.browser.CapturedMediaFormat
import com.example.browser.CapturedMediaItem
import com.example.core.SystemChecks
import com.example.ui.motion.StudioMotion
import com.example.ui.motion.pressScaleHaptic
import com.example.ui.theme.StudioAccent
import com.example.ui.theme.StudioBrushes
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioCyanContainer
import com.example.ui.theme.StudioElevatedSurface
import com.example.ui.theme.StudioGlassSurface
import com.example.ui.theme.StudioMonoLabel
import com.example.ui.theme.StudioSpacing
import com.example.ui.theme.StudioSurface

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CapturedMediaBottomSheet(
    items: List<CapturedMediaItem>,
    selectedVariants: Map<String, String>,
    drmWarningMessage: String?,
    animationsEnabled: Boolean,
    onSelectVariant: (mediaId: String, variantId: String) -> Unit,
    onDownloadClick: (item: CapturedMediaItem, customTitle: String?) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StudioSurface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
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
                        color = if (items.isNotEmpty()) StudioCyan else MaterialTheme.colorScheme.outline,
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
                    color = StudioCyanContainer,
                    border = BorderStroke(1.dp, StudioCyan.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = items.size.toString(),
                        style = StudioMonoLabel,
                        color = StudioCyan,
                        modifier = Modifier.padding(horizontal = StudioSpacing.md, vertical = 5.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(StudioSpacing.md))

            if (!drmWarningMessage.isNullOrBlank()) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("browser_drm_warning_card"),
                    shape = MaterialTheme.shapes.medium,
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
                            imageVector = Icons.Filled.Lock,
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
                    shape = MaterialTheme.shapes.medium
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(StudioSpacing.xl),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(StudioSpacing.sm)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.VideocamOff,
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
                        .heightIn(max = 460.dp),
                    contentPadding = PaddingValues(vertical = StudioSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(StudioSpacing.md)
                ) {
                    items(items = items, key = { it.id }) { media ->
                        CapturedMediaRowCard(
                            item = media,
                            selectedVariantId = selectedVariants[media.id]
                                ?: media.hlsVariants.firstOrNull()?.id,
                            animationsEnabled = animationsEnabled,
                            onSelectVariant = { variantId -> onSelectVariant(media.id, variantId) },
                            onDownloadClick = { editedTitle -> onDownloadClick(media, editedTitle) }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CapturedMediaRowCard(
    item: CapturedMediaItem,
    selectedVariantId: String?,
    animationsEnabled: Boolean,
    onSelectVariant: (String) -> Unit,
    onDownloadClick: (customTitle: String?) -> Unit
) {
    var editableTitle by remember(item.id, item.title) { mutableStateOf(item.title) }

    val selectedVariant = remember(item.hlsVariants, selectedVariantId) {
        item.hlsVariants.firstOrNull { it.id == selectedVariantId }
            ?: item.hlsVariants.firstOrNull()
    }

    val effectiveSizeBytes = remember(item, selectedVariant) {
        selectedVariant?.estimatedSizeBytes?.takeIf { it > 0L }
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

    LuminousGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("captured_media_card"),
        shape = MaterialTheme.shapes.large,
        containerColor = StudioElevatedSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(StudioSpacing.md),
            verticalArrangement = Arrangement.spacedBy(StudioSpacing.sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = StudioSpacing.sm)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(StudioGlassSurface)
                        .border(1.dp, StudioBrushes.glassBorder, RoundedCornerShape(12.dp))
                        .padding(horizontal = StudioSpacing.sm, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = null,
                        tint = StudioCyan,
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

                // Prominent MB / GB badge right at the top-right of every captured web video!
                SizeMetricBadge(
                    bytes = effectiveSizeBytes,
                    approximate = isEstimated,
                    fallbackText = if (!item.format.isDirectFile) {
                        stringResource(R.string.browser_stream_merge_mp4)
                    } else {
                        stringResource(R.string.browser_size_unknown)
                    }
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(StudioSpacing.sm)
            ) {
                val isStream = item.format == CapturedMediaFormat.HLS || item.format == CapturedMediaFormat.DASH
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isStream) StudioCyanContainer else MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(
                        1.dp,
                        if (isStream) StudioCyan.copy(alpha = 0.55f) else StudioAccent.copy(alpha = 0.65f)
                    )
                ) {
                    Text(
                        text = item.format.badge,
                        style = StudioMonoLabel,
                        color = if (isStream) StudioCyan else StudioAccent,
                        modifier = Modifier.padding(horizontal = StudioSpacing.sm, vertical = 3.dp)
                    )
                }

                val resLabel = selectedVariant?.label ?: item.resolutionLabel
                if (!resLabel.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Text(
                            text = resLabel,
                            style = StudioMonoLabel,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = StudioSpacing.sm, vertical = 3.dp)
                        )
                    }
                }

                if (effectiveDuration > 0L) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = SystemChecks.formatDuration(effectiveDuration),
                            style = StudioMonoLabel,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (item.hlsVariants.size > 1) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(StudioSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(StudioSpacing.sm),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    item.hlsVariants.take(6).forEach { variant ->
                        val isSelected = variant.id == selectedVariant?.id
                        val chipInteraction = remember { MutableInteractionSource() }
                        val variantSize = SystemChecks.formatBytes(
                            variant.estimatedSizeBytes,
                            approximate = true
                        )
                        val chipLabel = if (variantSize.isNotBlank()) {
                            "${variant.label} • $variantSize"
                        } else {
                            variant.label
                        }

                        val bgColor by animateColorAsState(
                            targetValue = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            animationSpec = StudioMotion.fastTweenSpec(animationsEnabled, 160),
                            label = "hls_chip_bg"
                        )
                        val textColor by animateColorAsState(
                            targetValue = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            animationSpec = StudioMotion.fastTweenSpec(animationsEnabled, 160),
                            label = "hls_chip_text"
                        )

                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .pressScaleHaptic(chipInteraction, animationsEnabled)
                                .clip(CircleShape)
                                .background(bgColor)
                                .border(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    brush = if (isSelected) StudioBrushes.primaryCta else StudioBrushes.glassBorder,
                                    shape = CircleShape
                                )
                                .clickable(
                                    interactionSource = chipInteraction,
                                    indication = null,
                                    role = Role.RadioButton,
                                    onClick = { onSelectVariant(variant.id) }
                                )
                                .padding(horizontal = StudioSpacing.md)
                                .testTag("hls_variant_${variant.id}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = chipLabel,
                                style = StudioMonoLabel,
                                color = textColor
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            NextGenGradientButton(
                text = stringResource(R.string.action_download_short),
                icon = Icons.Filled.Download,
                trailingBadge = formattedSize.takeIf { it.isNotBlank() },
                onClick = { onDownloadClick(editableTitle.trim().takeIf { it.isNotEmpty() }) },
                animationsEnabled = animationsEnabled,
                height = 50.dp,
                testTag = "captured_download_button"
            )
        }
    }
}
