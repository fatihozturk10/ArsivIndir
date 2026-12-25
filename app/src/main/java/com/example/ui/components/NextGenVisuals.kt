package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.core.SystemChecks
import com.example.ui.motion.StudioMotion
import com.example.ui.motion.pressScaleHaptic
import com.example.ui.theme.StudioAccent
import com.example.ui.theme.StudioAccentEnd
import com.example.ui.theme.StudioBackground
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioBrushes
import com.example.ui.theme.StudioCorners
import com.example.ui.theme.StudioElevatedSurface
import com.example.ui.theme.StudioMonoLabel
import com.example.ui.theme.StudioOnAccent
import com.example.ui.theme.StudioOnSuccess
import com.example.ui.theme.StudioSpacing
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import kotlin.math.PI
import kotlin.math.sin

enum class ActionButtonState {
    NORMAL,
    DISABLED,
    LOADING,
    SUCCESS
}

/**
 * Calm, matte cinematic dark backdrop (#0B0E14) with a barely perceptible top amber projector halo.
 */
@Composable
fun AuroraStudioBackdrop(
    animationsEnabled: Boolean,
    modifier: Modifier = Modifier,
    contentAlignment: Alignment = Alignment.TopCenter,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(StudioBackground)
            .drawBehind {
                val w = size.width
                val h = size.height
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            StudioAccent.copy(alpha = 0.045f),
                            StudioAccentEnd.copy(alpha = 0.015f),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.5f, h * 0.02f),
                        radius = w * 0.95f
                    ),
                    radius = w * 0.95f,
                    center = Offset(w * 0.5f, h * 0.02f)
                )
            },
        contentAlignment = contentAlignment,
        content = content
    )
}

/**
 * Cinematic matte archival card (#151A23) with 24dp radius and crisp 1dp #262E3C hairline border.
 */
@Composable
fun LuminousGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = StudioCorners.card,
    containerColor: Color = StudioSurface,
    borderBrush: Brush = StudioBrushes.glassBorder,
    borderWidth: Dp = 1.dp,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(containerColor)
            .background(StudioBrushes.cardTopHighlight)
            .border(width = borderWidth, brush = borderBrush, shape = shape),
        content = content
    )
}

/**
 * Animated multi-bar soundwave indicator for Loading buttons and media analysis.
 * Keeps fixed height & width so buttons never jump or resize.
 */
@Composable
fun SoundwaveLoader(
    color: Color,
    animationsEnabled: Boolean,
    modifier: Modifier = Modifier,
    barCount: Int = 7
) {
    val phase = if (animationsEnabled) {
        val transition = rememberInfiniteTransition(label = "soundwave_loader")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "wave_phase"
        )
        value
    } else {
        0.9f
    }

    Canvas(modifier = modifier.size(width = 44.dp, height = 20.dp)) {
        val spacing = size.width / barCount
        val barWidth = (spacing * 0.48f).coerceAtLeast(2.dp.toPx())
        for (i in 0 until barCount) {
            val factor = if (animationsEnabled) {
                val wave = sin(phase + i * 0.72f)
                0.28f + 0.72f * ((wave + 1f) / 2f)
            } else {
                0.35f + 0.45f * (((i + 1) % 3) / 2f)
            }
            val barH = size.height * factor
            val top = (size.height - barH) / 2f
            drawRoundRect(
                color = color,
                topLeft = Offset(x = i * spacing + (spacing - barWidth) / 2f, y = top),
                size = Size(width = barWidth, height = barH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

/**
 * Self-drawing checkmark stroke used for Success states (Paste confirmation & Completed download).
 */
@Composable
fun AnimatedStrokeCheckmark(
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier,
    strokeWidth: Dp = 2.4.dp
) {
    Canvas(modifier = modifier) {
        val fullPath = Path().apply {
            moveTo(size.width * 0.16f, size.height * 0.52f)
            lineTo(size.width * 0.42f, size.height * 0.76f)
            lineTo(size.width * 0.84f, size.height * 0.26f)
        }
        val dstPath = Path()
        val measure = PathMeasure()
        measure.setPath(fullPath, false)
        measure.getSegment(0f, measure.length * progress.coerceIn(0f, 1f), dstPath, true)

        drawPath(
            path = dstPath,
            color = color,
            style = Stroke(
                width = strokeWidth.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}

/**
 * 6-state Primary Action Button (Normal, Pressed 0.96/90ms, Focused, Disabled, Loading Soundwave, Success).
 * Enforces 16dp button corners, >= 48dp touch height, and warm #FFC56E -> #FF7A52 gradient.
 */
@Composable
fun NextGenGradientButton(
    text: String,
    onClick: () -> Unit,
    animationsEnabled: Boolean,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    trailingBadge: String? = null,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    isSuccess: Boolean = false,
    gradient: Brush = StudioBrushes.primaryCta,
    glowColor: Color = StudioAccent,
    contentColor: Color = StudioOnAccent,
    height: Dp = 52.dp,
    testTag: String? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val buttonState = when {
        isSuccess -> ActionButtonState.SUCCESS
        isLoading -> ActionButtonState.LOADING
        !enabled -> ActionButtonState.DISABLED
        else -> ActionButtonState.NORMAL
    }
    val interactive = buttonState == ActionButtonState.NORMAL || buttonState == ActionButtonState.SUCCESS

    val checkProgress = remember { Animatable(0f) }
    LaunchedEffect(isSuccess, animationsEnabled) {
        if (isSuccess) {
            if (animationsEnabled) {
                checkProgress.snapTo(0f)
                checkProgress.animateTo(1f, animationSpec = tween(durationMillis = 220, easing = StudioMotion.EnterEasing))
            } else {
                checkProgress.snapTo(1f)
            }
        } else {
            checkProgress.snapTo(0f)
        }
    }

    val shape = StudioCorners.button
    val resolvedBg = when (buttonState) {
        ActionButtonState.DISABLED -> Brush.horizontalGradient(listOf(StudioElevatedSurface, StudioElevatedSurface))
        ActionButtonState.SUCCESS -> StudioBrushes.successCta
        ActionButtonState.LOADING, ActionButtonState.NORMAL -> gradient
    }
    val resolvedContentColor = when (buttonState) {
        ActionButtonState.DISABLED -> StudioTextSecondary
        ActionButtonState.SUCCESS -> StudioOnSuccess
        ActionButtonState.LOADING, ActionButtonState.NORMAL -> contentColor
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height.coerceAtLeast(48.dp))
            .pressScaleHaptic(interactionSource, animationsEnabled, enabled = interactive)
            .clip(shape)
            .background(brush = resolvedBg)
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = when {
                    isFocused -> StudioTextPrimary
                    buttonState == ActionButtonState.DISABLED -> StudioBorder
                    else -> Color.Transparent
                },
                shape = shape
            )
            .clickable(
                enabled = interactive,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(
            targetState = buttonState,
            transitionSpec = {
                fadeIn(tween(StudioMotion.MICRO_MS, easing = StudioMotion.EnterEasing)) togetherWith
                    fadeOut(tween(StudioMotion.MICRO_PRESS_MS, easing = StudioMotion.ExitEasing))
            },
            label = "primary_button_state"
        ) { state ->
            when (state) {
                ActionButtonState.LOADING -> {
                    SoundwaveLoader(
                        color = resolvedContentColor,
                        animationsEnabled = animationsEnabled
                    )
                }

                ActionButtonState.SUCCESS -> {
                    Row(
                        modifier = Modifier.padding(horizontal = StudioSpacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(StudioSpacing.sm)
                    ) {
                        AnimatedStrokeCheckmark(
                            progress = checkProgress.value,
                            color = resolvedContentColor,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = text,
                            style = MaterialTheme.typography.labelLarge,
                            color = resolvedContentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                ActionButtonState.NORMAL, ActionButtonState.DISABLED -> {
                    Row(
                        modifier = Modifier.padding(horizontal = StudioSpacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        if (icon != null) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = resolvedContentColor,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(StudioSpacing.sm))
                        }
                        Text(
                            text = text,
                            style = MaterialTheme.typography.labelLarge,
                            color = resolvedContentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!trailingBadge.isNullOrBlank()) {
                            Spacer(modifier = Modifier.width(StudioSpacing.sm))
                            Surface(
                                shape = StudioCorners.chip,
                                color = Color.Black.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = trailingBadge,
                                    style = StudioMonoLabel,
                                    color = resolvedContentColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Clean 12dp metric chip showing real MB/GB size with tabular numerals and high contrast.
 */
@Composable
fun SizeMetricBadge(
    bytes: Long,
    modifier: Modifier = Modifier,
    approximate: Boolean = false,
    showIcon: Boolean = true,
    fallbackText: String? = null,
    highlightColor: Color = StudioTextPrimary
) {
    val label = SystemChecks.formatBytes(bytes, approximate = approximate)
        .ifBlank { fallbackText.orEmpty() }
    if (label.isBlank()) return

    val isKnown = bytes > 0L
    val textColor = if (isKnown) highlightColor else StudioTextSecondary

    Surface(
        modifier = modifier,
        shape = StudioCorners.chip,
        color = StudioElevatedSurface,
        border = BorderStroke(1.dp, StudioBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (showIcon) {
                Icon(
                    imageVector = Icons.Outlined.Storage,
                    contentDescription = null,
                    tint = StudioTextSecondary,
                    modifier = Modifier.size(13.dp)
                )
            }
            Text(
                text = label,
                style = StudioMonoLabel,
                color = textColor,
                maxLines = 1
            )
        }
    }
}

@Composable
fun GlowingStatusDot(
    color: Color,
    animationsEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val pulseScale = if (animationsEnabled) {
        val transition = rememberInfiniteTransition(label = "status_dot")
        val value by transition.animateFloat(
            initialValue = 0.9f,
            targetValue = 1.35f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "dot_pulse"
        )
        value
    } else {
        1f
    }

    Box(
        modifier = modifier.size(12.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .graphicsLayer {
                    scaleX = pulseScale
                    scaleY = pulseScale
                    alpha = 0.28f
                }
                .clip(CircleShape)
                .background(color)
        )
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color)
        )
    }
}
