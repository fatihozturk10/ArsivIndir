package com.example.ui.components

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.motion.StudioMotion
import com.example.ui.motion.pressScaleHaptic
import com.example.ui.theme.StudioAccent
import com.example.ui.theme.StudioAccentEnd
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCorners
import com.example.ui.theme.StudioDockSurface
import com.example.ui.theme.StudioOnAccent
import com.example.ui.theme.StudioSpacing
import com.example.ui.theme.StudioTextSecondary
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

data class FloatingNavTab(
    val route: String,
    @StringRes val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private data class TabBounds(
    val left: Float,
    val right: Float
)

@Composable
fun FloatingStudioNavBar(
    tabs: List<FloatingNavTab>,
    selectedRoute: String,
    hasActiveDownloads: Boolean,
    activeDownloadProgress: Float?,
    animationsEnabled: Boolean,
    onTabSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val imeBottomPx = WindowInsets.ime.getBottom(density)
    val isImeVisible = imeBottomPx > 0
    val hideOffsetPx = with(density) { 128.dp.toPx() }

    val navTranslationY by animateFloatAsState(
        targetValue = if (isImeVisible) hideOffsetPx else 0f,
        animationSpec = if (isImeVisible) {
            StudioMotion.exitSpec(animationsEnabled, StudioMotion.COMPONENT_EXIT_MS)
        } else {
            StudioMotion.enterSpec(animationsEnabled, StudioMotion.COMPONENT_ENTER_MS)
        },
        label = "navbar_ime_translation"
    )
    val navAlpha by animateFloatAsState(
        targetValue = if (isImeVisible) 0f else 1f,
        animationSpec = StudioMotion.fastTweenSpec(animationsEnabled, StudioMotion.MICRO_MS),
        label = "navbar_ime_alpha"
    )

    val tabBounds = remember { mutableStateMapOf<String, TabBounds>() }
    val selectedBounds = tabBounds[selectedRoute]

    val pillLeft = remember { Animatable(0f) }
    val pillRight = remember { Animatable(0f) }
    val hasInitialBounds = remember { mutableStateOf(false) }

    LaunchedEffect(selectedBounds, animationsEnabled) {
        val target = selectedBounds ?: return@LaunchedEffect
        if (!hasInitialBounds.value || !animationsEnabled) {
            pillLeft.snapTo(target.left)
            pillRight.snapTo(target.right)
            hasInitialBounds.value = true
        } else {
            val spec = StudioMotion.pillSpringSpec<Float>(true)
            coroutineScope {
                launch { pillLeft.animateTo(target.left, spec) }
                launch { pillRight.animateTo(target.right, spec) }
            }
        }
    }

    val pillInsetPx = with(density) { StudioSpacing.sm.toPx() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = StudioSpacing.md, vertical = StudioSpacing.smMd)
            .graphicsLayer {
                translationY = navTranslationY
                alpha = navAlpha
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 480.dp)
                .height(64.dp)
                .clip(StudioCorners.card)
                .background(StudioDockSurface)
                .border(width = 1.dp, color = StudioBorder, shape = StudioCorners.card)
                .testTag("floating_studio_navbar")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = StudioSpacing.sm)
                    .drawBehind {
                        if (hasInitialBounds.value && pillRight.value > pillLeft.value) {
                            val pillHeight = size.height - (pillInsetPx * 2f)
                            val pillWidth = (pillRight.value - pillLeft.value).coerceAtLeast(pillHeight)
                            val radius = 16.dp.toPx()
                            val topLeft = Offset(x = pillLeft.value, y = pillInsetPx)

                            drawRoundRect(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(StudioAccent, StudioAccentEnd),
                                    startX = topLeft.x,
                                    endX = topLeft.x + pillWidth
                                ),
                                topLeft = topLeft,
                                size = Size(pillWidth, pillHeight),
                                cornerRadius = CornerRadius(radius, radius)
                            )
                        }
                    },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEachIndexed { index, tab ->
                    val isSelected = tab.route == selectedRoute
                    val isDownloadTab = index == 0

                    FloatingNavTabItem(
                        tab = tab,
                        selected = isSelected,
                        showProgressRing = isDownloadTab && hasActiveDownloads,
                        progressFraction = activeDownloadProgress,
                        animationsEnabled = animationsEnabled,
                        enabled = !isImeVisible,
                        onClick = { onTabSelected(tab.route) },
                        modifier = Modifier
                            .weight(if (isSelected) 1.65f else 1f)
                            .onGloballyPositioned { coords ->
                                val left = coords.positionInParent().x
                                val right = left + coords.size.width.toFloat()
                                val current = tabBounds[tab.route]
                                if (current == null || current.left != left || current.right != right) {
                                    tabBounds[tab.route] = TabBounds(left, right)
                                }
                            }
                    )
                }
            }
        }
    }
}

@Composable
private fun FloatingNavTabItem(
    tab: FloatingNavTab,
    selected: Boolean,
    showProgressRing: Boolean,
    progressFraction: Float?,
    animationsEnabled: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val contentColor = if (selected) StudioOnAccent else StudioTextSecondary
    val ringColor = if (selected) StudioOnAccent else StudioAccent
    val ringTrackColor = if (selected) StudioOnAccent.copy(alpha = 0.28f) else StudioBorder

    Box(
        modifier = modifier
            .fillMaxHeight()
            .padding(vertical = StudioSpacing.sm)
            .pressScaleHaptic(
                interactionSource = interactionSource,
                animationsEnabled = animationsEnabled,
                enabled = enabled
            )
            .clip(StudioCorners.button)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
            .testTag(tab.testTag),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier.padding(horizontal = StudioSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier.size(28.dp),
                contentAlignment = Alignment.Center
            ) {
                if (showProgressRing) {
                    ActiveDownloadIconRing(
                        progressFraction = progressFraction,
                        ringColor = ringColor,
                        trackColor = ringTrackColor,
                        animationsEnabled = animationsEnabled
                    )
                }

                Icon(
                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                    contentDescription = stringResource(tab.labelRes),
                    tint = contentColor,
                    modifier = Modifier.size(if (showProgressRing) 16.dp else 22.dp)
                )
            }

            AnimatedVisibility(
                visible = selected,
                enter = if (animationsEnabled) {
                    fadeIn(tween(StudioMotion.COMPONENT_ENTER_MS, easing = StudioMotion.EnterEasing)) +
                        expandHorizontally(
                            animationSpec = StudioMotion.pillSpringSpec(true),
                            expandFrom = Alignment.Start
                        )
                } else {
                    fadeIn(tween(StudioMotion.REDUCED_FADE_MS))
                },
                exit = if (animationsEnabled) {
                    fadeOut(tween(StudioMotion.MICRO_MS, easing = StudioMotion.ExitEasing)) +
                        shrinkHorizontally(
                            animationSpec = tween(StudioMotion.MICRO_MS, easing = StudioMotion.ExitEasing),
                            shrinkTowards = Alignment.Start
                        )
                } else {
                    fadeOut(tween(StudioMotion.REDUCED_FADE_MS))
                }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(tab.labelRes),
                        style = MaterialTheme.typography.labelLarge,
                        color = contentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun ActiveDownloadIconRing(
    progressFraction: Float?,
    ringColor: Color,
    trackColor: Color,
    animationsEnabled: Boolean
) {
    val infiniteTransition = rememberInfiniteTransition(label = "download_ring_spin")
    val spinAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring_rotation"
    )

    val animatedProgress by animateFloatAsState(
        targetValue = (progressFraction ?: 0f).coerceIn(0f, 1f),
        animationSpec = StudioMotion.enterSpec(animationsEnabled, StudioMotion.COMPONENT_ENTER_MS),
        label = "ring_progress"
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        val strokeWidth = 2.dp.toPx()
        val inset = strokeWidth / 2f
        val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
        val topLeft = Offset(inset, inset)

        drawArc(
            color = trackColor,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth)
        )

        val isDeterminate = progressFraction != null && progressFraction > 0f
        val startAngle = if (isDeterminate) -90f else if (animationsEnabled) spinAngle - 90f else -90f
        val sweepAngle = if (isDeterminate) (animatedProgress * 360f).coerceAtLeast(24f) else 110f

        drawArc(
            color = ringColor,
            startAngle = startAngle,
            sweepAngle = sweepAngle,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        )
    }
}
