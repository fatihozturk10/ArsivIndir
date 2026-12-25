package com.example.ui.motion

import android.os.Build
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView

object StudioMotion {
    // Micro: 90-150 ms, Component: 200-250 ms, Screen: 300-350 ms
    const val MICRO_PRESS_MS = 90
    const val MICRO_MS = 140
    const val COMPONENT_ENTER_MS = 240
    const val COMPONENT_EXIT_MS = 180
    const val SCREEN_ENTER_MS = 320
    const val SCREEN_EXIT_MS = 240
    const val REDUCED_FADE_MS = 120
    const val TAB_TRANSITION_MS = SCREEN_ENTER_MS

    const val PILL_DAMPING_RATIO = 0.78f
    const val PRESS_SCALE = 0.96f

    val EnterEasing: Easing = LinearOutSlowInEasing
    val ExitEasing: Easing = FastOutLinearInEasing
    val StandardEasing: Easing = FastOutSlowInEasing

    fun <T> pillSpringSpec(animationsEnabled: Boolean): FiniteAnimationSpec<T> {
        return if (animationsEnabled) {
            spring(
                dampingRatio = PILL_DAMPING_RATIO,
                stiffness = Spring.StiffnessMedium
            )
        } else {
            tween(durationMillis = REDUCED_FADE_MS, easing = StandardEasing)
        }
    }

    fun <T> enterSpec(animationsEnabled: Boolean, durationMs: Int = COMPONENT_ENTER_MS): FiniteAnimationSpec<T> {
        return if (animationsEnabled) {
            tween(durationMillis = durationMs, easing = EnterEasing)
        } else {
            tween(durationMillis = REDUCED_FADE_MS, easing = StandardEasing)
        }
    }

    fun <T> exitSpec(animationsEnabled: Boolean, durationMs: Int = COMPONENT_EXIT_MS): FiniteAnimationSpec<T> {
        return if (animationsEnabled) {
            tween(durationMillis = durationMs, easing = ExitEasing)
        } else {
            tween(durationMillis = REDUCED_FADE_MS, easing = StandardEasing)
        }
    }

    fun <T> fastTweenSpec(animationsEnabled: Boolean, durationMs: Int = MICRO_MS): FiniteAnimationSpec<T> {
        return if (animationsEnabled) {
            tween(durationMillis = durationMs, easing = StandardEasing)
        } else {
            snap()
        }
    }
}

object StudioHaptics {
    fun performPaste(view: View) {
        val flag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.KEYBOARD_TAP
        }
        view.performHapticFeedback(flag)
    }

    fun performDownloadStart(view: View) {
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }

    fun performSuccess(view: View) {
        val flag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.LONG_PRESS
        }
        view.performHapticFeedback(flag)
    }

    fun performError(view: View) {
        val flag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.REJECT
        } else {
            HapticFeedbackConstants.LONG_PRESS
        }
        view.performHapticFeedback(flag)
    }
}

@Composable
fun rememberAnimationsEnabled(reduceMotionPreference: Boolean = false): Boolean {
    val context = LocalContext.current
    val systemEnabled = remember(context) {
        try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) > 0f
        } catch (_: Exception) {
            true
        }
    }
    return systemEnabled && !reduceMotionPreference
}

@Composable
fun Modifier.pressScaleHaptic(
    interactionSource: InteractionSource,
    animationsEnabled: Boolean,
    enabled: Boolean = true,
    triggerHaptic: Boolean = false
): Modifier {
    val view = LocalView.current
    val isPressed by interactionSource.collectIsPressedAsState()

    LaunchedEffect(isPressed, enabled, triggerHaptic) {
        if (isPressed && enabled && triggerHaptic) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
    }

    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled && animationsEnabled) StudioMotion.PRESS_SCALE else 1f,
        animationSpec = if (!animationsEnabled) {
            snap()
        } else if (isPressed) {
            tween(durationMillis = StudioMotion.MICRO_PRESS_MS, easing = StudioMotion.StandardEasing)
        } else {
            spring(
                dampingRatio = 0.62f,
                stiffness = Spring.StiffnessMedium
            )
        },
        label = "press_scale_096"
    )

    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
