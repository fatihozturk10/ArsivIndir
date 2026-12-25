package com.example.ui.components

import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.browser.CapturedMediaFormat
import com.example.browser.CapturedMediaItem
import com.example.core.SystemChecks
import com.example.ui.theme.StudioAccent
import com.example.ui.theme.StudioBackground
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCorners
import com.example.ui.theme.StudioElevatedSurface
import com.example.ui.theme.StudioError
import com.example.ui.theme.StudioMonoLabel
import com.example.ui.theme.StudioSpacing
import com.example.ui.theme.StudioSurface
import kotlinx.coroutines.delay

@OptIn(UnstableApi::class)
@Composable
fun CapturedVideoPreviewDialog(
    item: CapturedMediaItem,
    previewUrl: String,
    indexBadge: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    var isLoading by remember { mutableStateOf(true) }
    var isPlaying by remember { mutableStateOf(false) }
    var isMuted by remember { mutableStateOf(false) }
    var hasError by remember { mutableStateOf(false) }
    var detectedResolution by remember { mutableStateOf<String?>(null) }
    var durationMs by remember { mutableLongStateOf(item.durationSeconds * 1000L) }
    var positionMs by remember { mutableLongStateOf(0L) }

    val exoPlayer = remember(previewUrl) {
        val headerMap = item.headers.toHeaderMap()
        val ua = headerMap["User-Agent"]
        val extraHeaders = headerMap.filterKeys { !it.equals("User-Agent", ignoreCase = true) }

        val dataSourceFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(12_000)
            .setReadTimeoutMs(15_000)
            .apply {
                if (!ua.isNullOrBlank()) setUserAgent(ua)
                if (extraHeaders.isNotEmpty()) setDefaultRequestProperties(extraHeaders)
            }

        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(mediaSourceFactory)
            .build()
            .apply {
                val mediaItemBuilder = MediaItem.Builder().setUri(Uri.parse(previewUrl))
                when (item.format) {
                    CapturedMediaFormat.HLS -> mediaItemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
                    CapturedMediaFormat.DASH -> mediaItemBuilder.setMimeType(MimeTypes.APPLICATION_MPD)
                    else -> Unit
                }
                setMediaItem(mediaItemBuilder.build())
                playWhenReady = true
                prepare()
            }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isLoading = playbackState == Player.STATE_BUFFERING || playbackState == Player.STATE_IDLE
                if (playbackState == Player.STATE_READY) {
                    hasError = false
                    val dur = exoPlayer.duration
                    if (dur > 0L) durationMs = dur
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    detectedResolution = "${videoSize.width}×${videoSize.height}"
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                isLoading = false
                hasError = true
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(exoPlayer, hasError) {
        while (!hasError) {
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            val dur = exoPlayer.duration
            if (dur > 0L) durationMs = dur
            delay(350L)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = StudioSpacing.md)
                .widthIn(max = 560.dp)
                .testTag("captured_preview_dialog"),
            shape = StudioCorners.card,
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(StudioSpacing.md),
                verticalArrangement = Arrangement.spacedBy(StudioSpacing.smMd)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(StudioSpacing.sm)
                    ) {
                        Surface(
                            shape = StudioCorners.chip,
                            color = StudioElevatedSurface,
                            border = BorderStroke(1.dp, StudioBorder)
                        ) {
                            Text(
                                text = indexBadge,
                                style = StudioMonoLabel,
                                color = StudioAccent,
                                modifier = Modifier.padding(horizontal = StudioSpacing.sm, vertical = 4.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.browser_preview_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val subtitleText = buildList {
                                if (item.sourceHost.isNotBlank()) add(item.sourceHost)
                                detectedResolution?.let { add(it) }
                                    ?: item.resolutionLabel?.let { add(it) }
                                if (durationMs > 0L) add(SystemChecks.formatDuration(durationMs / 1000L))
                            }.joinToString(" • ")
                            if (subtitleText.isNotBlank()) {
                                Text(
                                    text = subtitleText,
                                    style = StudioMonoLabel,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("preview_close_icon_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.browser_preview_close),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(StudioCorners.button)
                        .background(StudioBackground),
                    contentAlignment = Alignment.Center
                ) {
                    if (!hasError) {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx ->
                                PlayerView(ctx).apply {
                                    layoutParams = FrameLayout.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                    useController = false
                                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                    setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                                    player = exoPlayer
                                }
                            },
                            update = { view ->
                                if (view.player !== exoPlayer) {
                                    view.player = exoPlayer
                                }
                            }
                        )
                    }

                    if (isLoading && !hasError) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(StudioSpacing.sm)
                        ) {
                            CircularProgressIndicator(
                                color = StudioAccent,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = stringResource(R.string.browser_preview_loading),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (hasError) {
                        Column(
                            modifier = Modifier.padding(StudioSpacing.md),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(StudioSpacing.sm)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = StudioError,
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = stringResource(R.string.browser_preview_error),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (!hasError && durationMs > 0L) {
                    val progress = (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Slider(
                            value = progress,
                            onValueChange = { fraction ->
                                val seekTarget = (fraction * durationMs).toLong()
                                positionMs = seekTarget
                                exoPlayer.seekTo(seekTarget)
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = StudioAccent,
                                activeTrackColor = StudioAccent,
                                inactiveTrackColor = StudioElevatedSurface
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = SystemChecks.formatDuration(positionMs / 1000L),
                                style = StudioMonoLabel,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = SystemChecks.formatDuration(durationMs / 1000L),
                                style = StudioMonoLabel,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(StudioSpacing.xs)
                    ) {
                        IconButton(
                            onClick = {
                                if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                            },
                            enabled = !hasError,
                            modifier = Modifier.testTag("preview_play_pause_button")
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                                contentDescription = stringResource(
                                    if (isPlaying) R.string.cd_player_pause else R.string.cd_player_play
                                ),
                                tint = if (hasError) Color.Gray else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        IconButton(
                            onClick = {
                                isMuted = !isMuted
                                exoPlayer.volume = if (isMuted) 0f else 1f
                            },
                            enabled = !hasError,
                            modifier = Modifier.testTag("preview_mute_button")
                        ) {
                            Icon(
                                imageVector = if (isMuted) {
                                    Icons.AutoMirrored.Outlined.VolumeOff
                                } else {
                                    Icons.AutoMirrored.Outlined.VolumeUp
                                },
                                contentDescription = stringResource(R.string.cd_preview_mute),
                                tint = if (hasError) Color.Gray else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("preview_close_button")
                    ) {
                        Text(
                            text = stringResource(R.string.browser_preview_close),
                            style = MaterialTheme.typography.labelLarge,
                            color = StudioAccent
                        )
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))
            }
        }
    }
}
