package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.SystemChecks
import com.example.ui.motion.StudioMotion
import com.example.ui.motion.pressScaleHaptic
import com.example.ui.theme.StudioAccent
import com.example.ui.theme.StudioBrushes
import com.example.ui.theme.StudioCorners
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioCyanContainer
import com.example.ui.theme.StudioElevatedSurface
import com.example.ui.theme.StudioMonoLabel
import com.example.ui.theme.StudioOnAccent
import com.example.ui.theme.StudioSpacing
import java.util.Locale
import kotlin.math.roundToInt

private val VOLUME_BOOST_PRESETS = listOf(100, 125, 150, 175, 200)

@Composable
fun ResumePlaybackBanner(
    resumedPositionMs: Long,
    animationsEnabled: Boolean,
    onRestartFromBeginning: () -> Unit,
    modifier: Modifier = Modifier
) {
    val restartInteraction = remember { MutableInteractionSource() }
    val formattedTime = remember(resumedPositionMs) {
        SystemChecks.formatDuration(resumedPositionMs / 1000L)
    }

    LuminousGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("player_resume_banner"),
        shape = MaterialTheme.shapes.medium,
        borderBrush = StudioBrushes.activeBorder
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = StudioSpacing.md, vertical = StudioSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(StudioSpacing.sm)
        ) {
            Icon(
                imageVector = Icons.Outlined.Replay,
                contentDescription = null,
                tint = StudioCyan,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = stringResource(R.string.player_resumed_from, formattedTime),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .pressScaleHaptic(restartInteraction, animationsEnabled)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = restartInteraction,
                        indication = null,
                        role = Role.Button,
                        onClick = onRestartFromBeginning
                    )
                    .padding(horizontal = StudioSpacing.sm)
                    .testTag("player_restart_beginning_button"),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = CircleShape,
                    color = StudioCyanContainer.copy(alpha = 0.9f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, StudioCyan.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = stringResource(R.string.player_restart_beginning),
                        style = StudioMonoLabel,
                        color = StudioCyan,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun VolumeBoostCard(
    boostPercent: Int,
    animationsEnabled: Boolean,
    onBoostChanged: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val isBoosted = boostPercent > 100
    val gainDb = SystemChecks.boostGainMillibels(boostPercent) / 100f
    val badgeBg by animateColorAsState(
        targetValue = if (isBoosted) StudioCyanContainer.copy(alpha = 0.92f) else StudioElevatedSurface,
        animationSpec = StudioMotion.fastTweenSpec(animationsEnabled, 180),
        label = "boost_badge_bg"
    )
    val badgeText by animateColorAsState(
        targetValue = if (isBoosted) StudioCyan else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = StudioMotion.fastTweenSpec(animationsEnabled, 180),
        label = "boost_badge_text"
    )

    LuminousGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("player_volume_boost_card"),
        shape = MaterialTheme.shapes.large,
        borderBrush = if (isBoosted) StudioBrushes.activeBorder else StudioBrushes.glassBorder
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
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(StudioSpacing.sm)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.VolumeUp,
                        contentDescription = null,
                        tint = if (isBoosted) StudioCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.player_volume_boost),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = badgeBg,
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (isBoosted) StudioCyan.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline
                    )
                ) {
                    Text(
                        text = if (isBoosted) {
                            "%$boostPercent • +${String.format(Locale.US, "%.1f", gainDb)} dB"
                        } else {
                            stringResource(R.string.player_volume_boost_normal)
                        },
                        style = StudioMonoLabel,
                        color = badgeText,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            Slider(
                value = boostPercent.toFloat(),
                onValueChange = { raw ->
                    onBoostChanged(raw.roundToInt().coerceIn(100, 200))
                },
                valueRange = 100f..200f,
                steps = 19,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("player_volume_boost_slider"),
                colors = SliderDefaults.colors(
                    thumbColor = if (isBoosted) StudioCyan else StudioAccent,
                    activeTrackColor = if (isBoosted) StudioCyan else StudioAccent,
                    inactiveTrackColor = StudioElevatedSurface
                )
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                VOLUME_BOOST_PRESETS.forEach { preset ->
                    val selected = boostPercent == preset
                    val interaction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .pressScaleHaptic(interaction, animationsEnabled)
                            .clip(StudioCorners.chip)
                            .then(
                                if (selected) {
                                    Modifier.background(StudioBrushes.primaryCta)
                                } else {
                                    Modifier.background(StudioElevatedSurface)
                                }
                            )
                            .border(
                                width = 1.dp,
                                brush = if (selected) StudioBrushes.activeBorder else StudioBrushes.glassBorder,
                                shape = StudioCorners.chip
                            )
                            .clickable(
                                interactionSource = interaction,
                                indication = null,
                                role = Role.RadioButton,
                                onClick = { onBoostChanged(preset) }
                            )
                            .testTag("player_boost_preset_$preset"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "%$preset",
                            style = StudioMonoLabel,
                            color = if (selected) StudioOnAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
