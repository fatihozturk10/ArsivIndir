package com.example.ui.screens

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import android.os.Build
import android.util.Rational
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.BrightnessHigh
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Forward10
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Replay10
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.R
import com.example.core.SystemChecks
import com.example.data.DownloadEntity
import com.example.ui.components.AuroraStudioBackdrop
import com.example.ui.components.LuminousGlassCard
import com.example.ui.components.NextGenGradientButton
import com.example.ui.components.ResumePlaybackBanner
import com.example.ui.components.SizeMetricBadge
import com.example.ui.components.VolumeBoostCard
import com.example.ui.motion.StudioMotion
import com.example.ui.motion.pressScaleHaptic
import com.example.ui.theme.StudioAccent
import com.example.ui.theme.StudioAccentEnd
import com.example.ui.theme.StudioBrushes
import com.example.ui.theme.StudioCorners
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioElevatedSurface
import com.example.ui.theme.StudioMonoLabel
import com.example.ui.theme.StudioOnAccent
import com.example.ui.theme.StudioSpacing
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

private val PLAYBACK_SPEEDS = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

private sealed interface PlayerGestureHud {
    data class Level(val isBrightness: Boolean, val fraction: Float) : PlayerGestureHud
    data class SeekDelta(val forward: Boolean) : PlayerGestureHud
}

@OptIn(UnstableApi::class)
@Composable
fun MediaPlayerScreen(
    item: DownloadEntity,
    animationsEnabled: Boolean,
    isInPipMode: Boolean = false,
    onBack: () -> Unit,
    onOpenExternal: () -> Unit,
    onShare: () -> Unit,
    onSavePlaybackPosition: (downloadId: Long, positionMs: Long) -> Unit = { _, _ -> },
    mediaStageModifier: Modifier = Modifier,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    val mediaType = item.downloadMediaType()
    val uriString = item.mediaStoreUri

    val initialDurationMs = remember(item.id) { (item.durationSeconds * 1000L).coerceAtLeast(0L) }
    val resumeStartMs = remember(item.id) {
        if (SystemChecks.shouldResumePlayback(item.lastPositionMs, initialDurationMs)) {
            item.lastPositionMs
        } else {
            0L
        }
    }

    var isPlaying by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(true) }
    var playbackError by remember { mutableStateOf(false) }
    var currentPositionMs by remember { mutableLongStateOf(resumeStartMs) }
    var durationMs by remember { mutableLongStateOf(initialDurationMs) }
    var isSeeking by remember { mutableStateOf(false) }
    var seekSliderPosition by remember { mutableFloatStateOf(0f) }
    var speedIndex by remember { mutableIntStateOf(1) }
    var showResumeBanner by remember(item.id) { mutableStateOf(resumeStartMs > 0L) }
    var boostPercent by remember { mutableIntStateOf(100) }

    // Pro Player state: Background Audio, Landscape Fullscreen, Overlay Controls, Touch Gestures HUD
    var playInBackground by remember(mediaType) { mutableStateOf(mediaType.isAudio) }
    var isFullscreen by remember { mutableStateOf(false) }
    var showFullscreenControls by remember { mutableStateOf(true) }
    var gestureHud by remember { mutableStateOf<PlayerGestureHud?>(null) }
    var hudTriggerNonce by remember { mutableIntStateOf(0) }

    val latestPlayInBackground by rememberUpdatedState(playInBackground)
    val latestIsInPipMode by rememberUpdatedState(isInPipMode)
    val latestSavePlaybackPosition by rememberUpdatedState(onSavePlaybackPosition)
    val latestItemId by rememberUpdatedState(item.id)

    val persistPosition: (Long, Long, Boolean) -> Unit = { posMs, durMs, forceReset ->
        val toSave = when {
            forceReset -> 0L
            durMs > 0L && posMs >= durMs - 3_000L -> 0L
            posMs >= 3_000L -> posMs
            else -> 0L
        }
        latestSavePlaybackPosition(latestItemId, toSave)
    }

    LaunchedEffect(showResumeBanner) {
        if (showResumeBanner) {
            delay(5000L)
            showResumeBanner = false
        }
    }

    BackHandler {
        if (isFullscreen) {
            isFullscreen = false
        } else {
            onBack()
        }
    }

    // Automatically exit fullscreen if entering PiP
    LaunchedEffect(isInPipMode) {
        if (isInPipMode && isFullscreen) {
            isFullscreen = false
        }
    }

    // Auto-hide gesture HUD after 850ms
    LaunchedEffect(hudTriggerNonce) {
        if (hudTriggerNonce > 0) {
            delay(850L)
            gestureHud = null
        }
    }

    // Auto-hide fullscreen overlay controls after 3.5s while playing
    LaunchedEffect(isFullscreen, showFullscreenControls, isPlaying) {
        if (isFullscreen && showFullscreenControls && isPlaying) {
            delay(3500L)
            showFullscreenControls = false
        }
    }

    // Manage landscape orientation & immersive system bars for fullscreen
    LaunchedEffect(isFullscreen, activity) {
        val act = activity ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(act.window, act.window.decorView)
        if (isFullscreen) {
            act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    DisposableEffect(activity) {
        onDispose {
            activity?.let { act ->
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                val controller = WindowCompat.getInsetsController(act.window, act.window.decorView)
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    val exoPlayer = remember(uriString) {
        ExoPlayer.Builder(context).build().apply {
            if (!uriString.isNullOrBlank()) {
                setMediaItem(MediaItem.fromUri(Uri.parse(uriString)))
                prepare()
                if (resumeStartMs > 0L) {
                    seekTo(resumeStartMs)
                }
                playWhenReady = true
            }
        }
    }

    var audioSessionId by remember(exoPlayer) { mutableIntStateOf(exoPlayer.audioSessionId) }

    val loudnessEnhancer = remember(audioSessionId) {
        if (audioSessionId != C.AUDIO_SESSION_ID_UNSET && audioSessionId != 0) {
            runCatching { LoudnessEnhancer(audioSessionId) }.getOrNull()
        } else {
            null
        }
    }

    DisposableEffect(loudnessEnhancer) {
        onDispose {
            runCatching {
                loudnessEnhancer?.enabled = false
                loudnessEnhancer?.release()
            }
        }
    }

    LaunchedEffect(loudnessEnhancer, boostPercent) {
        loudnessEnhancer?.let { enhancer ->
            runCatching {
                val gainMb = SystemChecks.boostGainMillibels(boostPercent)
                enhancer.setTargetGain(gainMb)
                enhancer.enabled = gainMb > 0
            }
        }
    }

    DisposableEffect(exoPlayer, lifecycleOwner) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (!playing && exoPlayer.playbackState != Player.STATE_ENDED) {
                    val dur = exoPlayer.duration.takeIf { it > 0L } ?: durationMs
                    persistPosition(exoPlayer.currentPosition.coerceAtLeast(0L), dur, false)
                }
            }

            override fun onPlaybackStateChanged(state: Int) {
                isBuffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) {
                    if (exoPlayer.duration > 0L) {
                        durationMs = exoPlayer.duration
                    }
                    if (exoPlayer.audioSessionId != C.AUDIO_SESSION_ID_UNSET) {
                        audioSessionId = exoPlayer.audioSessionId
                    }
                } else if (state == Player.STATE_ENDED) {
                    persistPosition(0L, durationMs, true)
                }
            }

            override fun onAudioSessionIdChanged(newSessionId: Int) {
                audioSessionId = newSessionId
            }

            override fun onPlayerError(error: PlaybackException) {
                playbackError = true
                isBuffering = false
                isPlaying = false
            }
        }
        exoPlayer.addListener(listener)

        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                val dur = exoPlayer.duration.takeIf { it > 0L } ?: durationMs
                persistPosition(
                    exoPlayer.currentPosition.coerceAtLeast(0L),
                    dur,
                    exoPlayer.playbackState == Player.STATE_ENDED
                )
                val keepPlaying = latestPlayInBackground || latestIsInPipMode ||
                    (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && activity?.isInPictureInPictureMode == true)
                if (!keepPlaying) {
                    exoPlayer.pause()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)

        onDispose {
            val dur = exoPlayer.duration.takeIf { it > 0L } ?: durationMs
            persistPosition(
                exoPlayer.currentPosition.coerceAtLeast(0L),
                dur,
                exoPlayer.playbackState == Player.STATE_ENDED
            )
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(exoPlayer, isPlaying, isSeeking) {
        var saveTick = 0
        while (true) {
            if (!isSeeking) {
                currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                if (exoPlayer.duration > 0L) {
                    durationMs = exoPlayer.duration
                }
                seekSliderPosition = if (durationMs > 0L) {
                    (currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
                if (isPlaying) {
                    saveTick++
                    if (saveTick >= 12) {
                        saveTick = 0
                        persistPosition(currentPositionMs, durationMs, false)
                    }
                }
            }
            delay(250L)
        }
    }

    val togglePlayPause: () -> Unit = {
        if (exoPlayer.playbackState == Player.STATE_ENDED) {
            exoPlayer.seekTo(0L)
            exoPlayer.play()
        } else if (exoPlayer.isPlaying) {
            exoPlayer.pause()
        } else {
            exoPlayer.play()
        }
    }

    val seekBy: (Long) -> Unit = { deltaMs ->
        val maxPos = durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
        val nextPos = (exoPlayer.currentPosition + deltaMs).coerceIn(0L, maxPos)
        exoPlayer.seekTo(nextPos)
        currentPositionMs = nextPos
    }

    val enterPipMode: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null) {
            runCatching {
                val params = PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                    .build()
                activity.enterPictureInPictureMode(params)
            }
        }
    }

    // Minimal clean PiP surface when inside Picture-in-Picture window
    if (isInPipMode) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = exoPlayer
                        useController = false
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                },
                update = { view ->
                    if (view.player !== exoPlayer) view.player = exoPlayer
                },
                modifier = Modifier.fillMaxSize()
            )
        }
        return
    }

    // Immersive Landscape Fullscreen Video Mode with Touch Gestures & Overlaid Controls
    if (isFullscreen && !mediaType.isAudio) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Black)
                .testTag("player_fullscreen_container")
        ) {
            VideoGestureSurface(
                exoPlayer = exoPlayer,
                activity = activity,
                audioManager = audioManager,
                isBuffering = isBuffering,
                playbackError = playbackError,
                gestureHud = gestureHud,
                onSingleTap = { showFullscreenControls = !showFullscreenControls },
                onDoubleTapSeek = { forward ->
                    seekBy(if (forward) 10_000L else -10_000L)
                    gestureHud = PlayerGestureHud.SeekDelta(forward)
                    hudTriggerNonce++
                },
                onLevelChanged = { isBrightness, fraction ->
                    gestureHud = PlayerGestureHud.Level(isBrightness, fraction)
                    hudTriggerNonce++
                },
                modifier = Modifier.fillMaxSize()
            )

            AnimatedVisibility(
                visible = showFullscreenControls,
                enter = fadeIn(StudioMotion.fastTweenSpec(animationsEnabled, 180)),
                exit = fadeOut(StudioMotion.fastTweenSpec(animationsEnabled, 220)),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.42f))
                        .padding(StudioSpacing.md)
                ) {
                    // Top bar in fullscreen
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            IconButton(
                                onClick = { isFullscreen = false },
                                modifier = Modifier.testTag("player_exit_fullscreen_back")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                    contentDescription = stringResource(R.string.player_exit_fullscreen),
                                    tint = Color.White
                                )
                            }
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(StudioCorners.chip)
                                    .clickable(
                                        role = Role.Button,
                                        onClick = {
                                            boostPercent = when {
                                                boostPercent < 150 -> 150
                                                boostPercent < 200 -> 200
                                                else -> 100
                                            }
                                        }
                                    )
                                    .padding(horizontal = 6.dp)
                                    .testTag("player_fullscreen_boost_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = StudioCorners.chip,
                                    color = if (boostPercent > 100) StudioCyan.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.14f),
                                    border = BorderStroke(
                                        1.dp,
                                        if (boostPercent > 100) StudioCyan else Color.White.copy(alpha = 0.25f)
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Outlined.VolumeUp,
                                            contentDescription = stringResource(R.string.player_volume_boost),
                                            tint = if (boostPercent > 100) StudioCyan else Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "%$boostPercent",
                                            style = StudioMonoLabel,
                                            color = if (boostPercent > 100) StudioCyan else Color.White
                                        )
                                    }
                                }
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                IconButton(
                                    onClick = enterPipMode,
                                    modifier = Modifier.testTag("player_pip_fullscreen_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.PictureInPictureAlt,
                                        contentDescription = stringResource(R.string.player_pip_mode),
                                        tint = StudioCyan
                                    )
                                }
                            }
                            IconButton(
                                onClick = { isFullscreen = false },
                                modifier = Modifier.testTag("player_fullscreen_exit_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.FullscreenExit,
                                    contentDescription = stringResource(R.string.player_exit_fullscreen),
                                    tint = Color.White
                                )
                            }
                        }
                    }

                    // Center transport buttons
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalArrangement = Arrangement.spacedBy(StudioSpacing.xl),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { seekBy(-10_000L) }) {
                            Icon(
                                imageVector = Icons.Outlined.Replay10,
                                contentDescription = stringResource(R.string.cd_player_rewind_10),
                                tint = Color.White,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(StudioBrushes.primaryCta)
                                .clickable(role = Role.Button, onClick = togglePlayPause),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                                contentDescription = stringResource(
                                    if (isPlaying) R.string.cd_player_pause else R.string.cd_player_play
                                ),
                                tint = StudioOnAccent,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                        IconButton(onClick = { seekBy(10_000L) }) {
                            Icon(
                                imageVector = Icons.Outlined.Forward10,
                                contentDescription = stringResource(R.string.cd_player_forward_10),
                                tint = Color.White,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }

                    // Bottom scrub slider
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                    ) {
                        Slider(
                            value = seekSliderPosition,
                            onValueChange = {
                                isSeeking = true
                                seekSliderPosition = it
                            },
                            onValueChangeFinished = {
                                val targetMs = (seekSliderPosition * durationMs).toLong()
                                exoPlayer.seekTo(targetMs)
                                currentPositionMs = targetMs
                                isSeeking = false
                            },
                            enabled = durationMs > 0L && !playbackError,
                            colors = SliderDefaults.colors(
                                thumbColor = StudioAccent,
                                activeTrackColor = StudioAccent,
                                inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                            )
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = SystemChecks.formatDuration(currentPositionMs / 1000L),
                                style = StudioMonoLabel,
                                color = Color.White
                            )
                            Text(
                                text = SystemChecks.formatDuration(durationMs / 1000L),
                                style = StudioMonoLabel,
                                color = Color.White.copy(alpha = 0.78f)
                            )
                        }
                    }
                }
            }
        }
        return
    }

    val playInteraction = remember { MutableInteractionSource() }
    val speedInteraction = remember { MutableInteractionSource() }

    AuroraStudioBackdrop(
        animationsEnabled = animationsEnabled,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = StudioSpacing.lg, vertical = StudioSpacing.md),
            verticalArrangement = Arrangement.spacedBy(StudioSpacing.md)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("player_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = stringResource(R.string.cd_player_back),
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }

                Text(
                    text = stringResource(R.string.player_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = StudioSpacing.xs),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!mediaType.isAudio && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        IconButton(
                            onClick = enterPipMode,
                            modifier = Modifier.testTag("player_pip_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PictureInPictureAlt,
                                contentDescription = stringResource(R.string.player_pip_mode),
                                tint = StudioCyan
                            )
                        }
                    }
                    IconButton(
                        onClick = onShare,
                        modifier = Modifier.testTag("player_share_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = stringResource(R.string.cd_share_file),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(
                        onClick = {
                            exoPlayer.pause()
                            onOpenExternal()
                        },
                        modifier = Modifier.testTag("player_open_external_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                            contentDescription = stringResource(R.string.player_open_external),
                            tint = StudioCyan
                        )
                    }
                }
            }

            if (mediaType.isAudio) {
                AudioStudioStage(
                    thumbnailUrl = item.thumbnailUrl,
                    isPlaying = isPlaying,
                    animationsEnabled = animationsEnabled,
                    badge = mediaType.displayBadge,
                    coverModifier = mediaStageModifier
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = mediaStageModifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(StudioCorners.card)
                            .background(Color.Black)
                            .border(1.dp, StudioBrushes.glassBorder, StudioCorners.card)
                            .testTag("player_video_surface")
                    ) {
                        VideoGestureSurface(
                            exoPlayer = exoPlayer,
                            activity = activity,
                            audioManager = audioManager,
                            isBuffering = isBuffering,
                            playbackError = playbackError,
                            gestureHud = gestureHud,
                            onSingleTap = togglePlayPause,
                            onDoubleTapSeek = { forward ->
                                seekBy(if (forward) 10_000L else -10_000L)
                                gestureHud = PlayerGestureHud.SeekDelta(forward)
                                hudTriggerNonce++
                            },
                            onLevelChanged = { isBrightness, fraction ->
                                gestureHud = PlayerGestureHud.Level(isBrightness, fraction)
                                hudTriggerNonce++
                            },
                            modifier = Modifier.fillMaxSize()
                        )

                        // Fullscreen button pinned at bottom-end of video viewport
                        IconButton(
                            onClick = {
                                showFullscreenControls = true
                                isFullscreen = true
                            },
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(4.dp)
                                .testTag("player_fullscreen_button")
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.62f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Fullscreen,
                                    contentDescription = stringResource(R.string.player_fullscreen),
                                    tint = Color.White,
                                    modifier = Modifier
                                        .padding(6.dp)
                                        .size(20.dp)
                                )
                            }
                        }
                    }

                    Text(
                        text = stringResource(R.string.player_gesture_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = StudioSpacing.xs)
                    )
                }
            }

            AnimatedVisibility(
                visible = showResumeBanner && resumeStartMs > 0L,
                enter = fadeIn(StudioMotion.fastTweenSpec(animationsEnabled, 200)),
                exit = fadeOut(StudioMotion.fastTweenSpec(animationsEnabled, 220))
            ) {
                ResumePlaybackBanner(
                    resumedPositionMs = resumeStartMs,
                    animationsEnabled = animationsEnabled,
                    onRestartFromBeginning = {
                        exoPlayer.seekTo(0L)
                        currentPositionMs = 0L
                        seekSliderPosition = 0f
                        showResumeBanner = false
                        persistPosition(0L, durationMs, true)
                    }
                )
            }

            if (playbackError) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.errorContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(StudioSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(StudioSpacing.sm)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(StudioSpacing.sm)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                            Text(
                                text = stringResource(R.string.player_error_playback),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        NextGenGradientButton(
                            text = stringResource(R.string.player_open_external),
                            onClick = onOpenExternal,
                            animationsEnabled = animationsEnabled,
                            height = 48.dp
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(StudioSpacing.sm)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(StudioSpacing.sm)
                ) {
                    Text(
                        text = mediaType.displayBadge,
                        style = StudioMonoLabel,
                        color = StudioAccent
                    )
                    if (item.qualityLabel.isNotBlank()) {
                        Text(
                            text = "• ${item.qualityLabel}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (item.fileSizeBytes > 0L) {
                        SizeMetricBadge(bytes = item.fileSizeBytes, showIcon = false)
                    }
                }
            }

            // Background Audio & PiP Quick Action Bar
            BackgroundPlaybackToggleBar(
                playInBackground = playInBackground,
                showPipButton = !mediaType.isAudio && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O,
                animationsEnabled = animationsEnabled,
                onToggleBackground = { playInBackground = !playInBackground },
                onEnterPip = enterPipMode
            )

            LuminousGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(StudioSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(StudioSpacing.sm)
                ) {
                    Slider(
                        value = seekSliderPosition,
                        onValueChange = { value ->
                            isSeeking = true
                            seekSliderPosition = value
                        },
                        onValueChangeFinished = {
                            val targetMs = (seekSliderPosition * durationMs).toLong()
                            exoPlayer.seekTo(targetMs)
                            currentPositionMs = targetMs
                            isSeeking = false
                        },
                        enabled = durationMs > 0L && !playbackError,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("player_seek_slider"),
                        colors = SliderDefaults.colors(
                            thumbColor = StudioAccent,
                            activeTrackColor = StudioAccent,
                            inactiveTrackColor = StudioElevatedSurface
                        )
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val displayElapsedMs = if (isSeeking) {
                            (seekSliderPosition * durationMs).toLong()
                        } else {
                            currentPositionMs
                        }
                        Text(
                            text = SystemChecks.formatDuration(displayElapsedMs / 1000L),
                            style = StudioMonoLabel,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = SystemChecks.formatDuration(durationMs / 1000L),
                            style = StudioMonoLabel,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val currentSpeed = PLAYBACK_SPEEDS[speedIndex]
                        OutlinedButton(
                            onClick = {
                                speedIndex = (speedIndex + 1) % PLAYBACK_SPEEDS.size
                                exoPlayer.setPlaybackSpeed(PLAYBACK_SPEEDS[speedIndex])
                            },
                            interactionSource = speedInteraction,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .pressScaleHaptic(speedInteraction, animationsEnabled)
                                .testTag("player_speed_button"),
                            shape = StudioCorners.chip,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Speed,
                                contentDescription = stringResource(R.string.cd_player_speed),
                                tint = StudioCyan,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(StudioSpacing.xs))
                            Text(
                                text = "${currentSpeed}x",
                                style = StudioMonoLabel,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        IconButton(
                            onClick = { seekBy(-10_000L) },
                            modifier = Modifier.testTag("player_rewind_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Replay10,
                                contentDescription = stringResource(R.string.cd_player_rewind_10),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(28.dp)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .pressScaleHaptic(playInteraction, animationsEnabled)
                                .clip(CircleShape)
                                .background(StudioBrushes.primaryCta)
                                .clickable(
                                    interactionSource = playInteraction,
                                    indication = null,
                                    role = Role.Button,
                                    onClick = togglePlayPause
                                )
                                .testTag("player_play_pause_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                                contentDescription = stringResource(
                                    if (isPlaying) R.string.cd_player_pause else R.string.cd_player_play
                                ),
                                tint = StudioOnAccent,
                                modifier = Modifier.size(30.dp)
                            )
                        }

                        IconButton(
                            onClick = { seekBy(10_000L) },
                            modifier = Modifier.testTag("player_forward_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Forward10,
                                contentDescription = stringResource(R.string.cd_player_forward_10),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                }
            }

            VolumeBoostCard(
                boostPercent = boostPercent,
                animationsEnabled = animationsEnabled,
                onBoostChanged = { boostPercent = it }
            )

            Spacer(modifier = Modifier.height(StudioSpacing.md))
        }
    }
}

@Composable
private fun VideoGestureSurface(
    exoPlayer: ExoPlayer,
    activity: Activity?,
    audioManager: AudioManager?,
    isBuffering: Boolean,
    playbackError: Boolean,
    gestureHud: PlayerGestureHud?,
    onSingleTap: () -> Unit,
    onDoubleTapSeek: (forward: Boolean) -> Unit,
    onLevelChanged: (isBrightness: Boolean, fraction: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val latestSingleTap by rememberUpdatedState(onSingleTap)
    val latestDoubleTap by rememberUpdatedState(onDoubleTapSeek)
    val latestLevelChanged by rememberUpdatedState(onLevelChanged)

    Box(
        modifier = modifier
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { latestSingleTap() },
                    onDoubleTap = { offset ->
                        latestDoubleTap(offset.x >= size.width / 2f)
                    }
                )
            }
            .pointerInput(activity, audioManager) {
                var isLeftSide = true
                var currentLevel = 0.5f
                detectVerticalDragGestures(
                    onDragStart = { startOffset ->
                        isLeftSide = startOffset.x < size.width / 2f
                        currentLevel = if (isLeftSide) {
                            val current = activity?.window?.attributes?.screenBrightness ?: -1f
                            if (current in 0f..1f) current else 0.5f
                        } else {
                            val maxVol = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 15
                            val curVol = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: (maxVol / 2)
                            (curVol.toFloat() / maxVol.toFloat()).coerceIn(0f, 1f)
                        }
                    },
                    onVerticalDrag = { _, dragAmount ->
                        val heightPx = size.height.coerceAtLeast(1).toFloat()
                        val delta = (-dragAmount / (heightPx * 0.75f))
                        currentLevel = (currentLevel + delta).coerceIn(0.02f, 1f)
                        if (isLeftSide) {
                            activity?.window?.let { win ->
                                val lp = win.attributes
                                lp.screenBrightness = currentLevel
                                win.attributes = lp
                            }
                            latestLevelChanged(true, currentLevel)
                        } else {
                            audioManager?.let { am ->
                                val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                val targetVol = (currentLevel * maxVol).roundToInt().coerceIn(0, maxVol)
                                runCatching {
                                    am.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                                }
                            }
                            latestLevelChanged(false, currentLevel)
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { view ->
                if (view.player !== exoPlayer) {
                    view.player = exoPlayer
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        if (isBuffering && !playbackError) {
            CircularProgressIndicator(
                color = StudioAccent,
                modifier = Modifier.size(36.dp)
            )
        }

        if (gestureHud != null) {
            GestureHudOverlay(hud = gestureHud)
        }
    }
}

@Composable
private fun GestureHudOverlay(hud: PlayerGestureHud) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color.Black.copy(alpha = 0.76f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
    ) {
        when (hud) {
            is PlayerGestureHud.Level -> {
                val icon: ImageVector = if (hud.isBrightness) {
                    Icons.Outlined.BrightnessHigh
                } else {
                    Icons.AutoMirrored.Outlined.VolumeUp
                }
                val label = stringResource(
                    if (hud.isBrightness) R.string.player_brightness else R.string.player_volume
                )
                Column(
                    modifier = Modifier
                        .width(156.dp)
                        .padding(horizontal = StudioSpacing.md, vertical = StudioSpacing.sm),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = label,
                            tint = StudioCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "${(hud.fraction * 100).roundToInt()}%",
                            style = StudioMonoLabel,
                            color = Color.White
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.2f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(hud.fraction.coerceIn(0.02f, 1f))
                                .clip(CircleShape)
                                .background(StudioBrushes.progressBar)
                        )
                    }
                }
            }

            is PlayerGestureHud.SeekDelta -> {
                Row(
                    modifier = Modifier.padding(horizontal = StudioSpacing.md, vertical = StudioSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (hud.forward) Icons.Outlined.Forward10 else Icons.Outlined.Replay10,
                        contentDescription = null,
                        tint = StudioCyan,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = if (hud.forward) "+10 sn" else "-10 sn",
                        style = StudioMonoLabel,
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun BackgroundPlaybackToggleBar(
    playInBackground: Boolean,
    showPipButton: Boolean,
    animationsEnabled: Boolean,
    onToggleBackground: () -> Unit,
    onEnterPip: () -> Unit
) {
    val bgInteraction = remember { MutableInteractionSource() }
    val pipInteraction = remember { MutableInteractionSource() }
    val chipBg by animateColorAsState(
        targetValue = if (playInBackground) MaterialTheme.colorScheme.secondaryContainer else StudioElevatedSurface,
        animationSpec = StudioMotion.fastTweenSpec(animationsEnabled, 180),
        label = "bg_play_chip"
    )
    val chipTint by animateColorAsState(
        targetValue = if (playInBackground) StudioCyan else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = StudioMotion.fastTweenSpec(animationsEnabled, 180),
        label = "bg_play_tint"
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(StudioSpacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .pressScaleHaptic(bgInteraction, animationsEnabled)
                .clip(StudioCorners.button)
                .background(chipBg)
                .border(
                    width = if (playInBackground) 1.5.dp else 1.dp,
                    brush = if (playInBackground) StudioBrushes.activeBorder else StudioBrushes.glassBorder,
                    shape = StudioCorners.button
                )
                .clickable(
                    interactionSource = bgInteraction,
                    indication = null,
                    role = Role.Switch,
                    onClick = onToggleBackground
                )
                .padding(horizontal = StudioSpacing.md)
                .testTag("player_background_audio_toggle"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(StudioSpacing.sm)
        ) {
            Icon(
                imageVector = Icons.Outlined.Headphones,
                contentDescription = null,
                tint = chipTint,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = stringResource(R.string.player_background_audio),
                style = MaterialTheme.typography.titleSmall,
                color = if (playInBackground) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = if (playInBackground) "AÇIK" else "KAPALI",
                style = StudioMonoLabel,
                color = chipTint
            )
        }

        if (showPipButton) {
            Row(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .pressScaleHaptic(pipInteraction, animationsEnabled)
                    .clip(StudioCorners.button)
                    .background(StudioElevatedSurface)
                    .border(1.dp, StudioBrushes.glassBorder, StudioCorners.button)
                    .clickable(
                        interactionSource = pipInteraction,
                        indication = null,
                        role = Role.Button,
                        onClick = onEnterPip
                    )
                    .padding(horizontal = StudioSpacing.md)
                    .testTag("player_pip_pill_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.PictureInPictureAlt,
                    contentDescription = stringResource(R.string.player_pip_mode),
                    tint = StudioCyan,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "PiP",
                    style = StudioMonoLabel,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
private fun AudioStudioStage(
    thumbnailUrl: String?,
    isPlaying: Boolean,
    animationsEnabled: Boolean,
    badge: String,
    coverModifier: Modifier = Modifier
) {
    val phase = if (animationsEnabled) {
        val infiniteTransition = rememberInfiniteTransition(label = "audio_wave")
        val value by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1500, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "wave_phase"
        )
        value
    } else {
        0f
    }

    val mutedColor = MaterialTheme.colorScheme.outline

    LuminousGlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = StudioCorners.card
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(StudioSpacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(StudioSpacing.md)
        ) {
            Box(
                modifier = coverModifier
                    .size(164.dp)
                    .clip(StudioCorners.card)
                    .background(StudioElevatedSurface)
                    .border(1.dp, StudioBrushes.glassBorder, StudioCorners.card),
                contentAlignment = Alignment.Center
            ) {
                if (!thumbnailUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = thumbnailUrl,
                        contentDescription = stringResource(R.string.cd_video_thumbnail),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.AudioFile,
                        contentDescription = null,
                        tint = StudioAccent,
                        modifier = Modifier.size(50.dp)
                    )
                }

                Surface(
                    color = Color.Black.copy(alpha = 0.78f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(StudioSpacing.sm)
                ) {
                    Text(
                        text = badge,
                        style = StudioMonoLabel,
                        color = StudioCyan,
                        modifier = Modifier.padding(horizontal = StudioSpacing.sm, vertical = StudioSpacing.xs)
                    )
                }
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(36.dp)
            ) {
                val barCount = 26
                val spacing = size.width / barCount
                val barWidth = spacing * 0.45f
                val activeBrush = Brush.horizontalGradient(
                    colors = listOf(StudioAccent, StudioAccentEnd, StudioCyan)
                )
                for (i in 0 until barCount) {
                    val normalized = if (isPlaying && animationsEnabled) {
                        val wave = sin(phase + i * 0.55f)
                        0.26f + 0.70f * ((wave + 1f) / 2f)
                    } else {
                        0.20f + 0.16f * ((i % 3) / 2f)
                    }
                    val barHeight = size.height * normalized
                    val topY = (size.height - barHeight) / 2f
                    if (isPlaying) {
                        drawRoundRect(
                            brush = activeBrush,
                            topLeft = Offset(x = i * spacing + (spacing - barWidth) / 2f, y = topY),
                            size = Size(width = barWidth, height = barHeight),
                            cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                        )
                    } else {
                        drawRoundRect(
                            color = mutedColor,
                            topLeft = Offset(x = i * spacing + (spacing - barWidth) / 2f, y = topY),
                            size = Size(width = barWidth, height = barHeight),
                            cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                        )
                    }
                }
            }
        }
    }
}
