package com.example.ui.screens

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.core.AnalyzeUiState
import com.example.core.AudioFormatPreference
import com.example.core.DownloadErrorType
import com.example.core.EngineInitState
import com.example.core.SystemChecks
import com.example.data.DownloadEntity
import com.example.ui.DownloadModeTab
import com.example.ui.components.AnalysisResultBottomSheet
import com.example.ui.components.AnimatedStrokeCheckmark
import com.example.ui.components.AuroraStudioBackdrop
import com.example.ui.components.DownloadItemCard
import com.example.ui.components.LuminousGlassCard
import com.example.ui.components.NextGenGradientButton
import com.example.ui.components.ResultCardShimmerSkeleton
import com.example.ui.components.SlidingModeSelector
import com.example.ui.motion.StudioHaptics
import com.example.ui.motion.StudioMotion
import com.example.ui.motion.pressScaleHaptic
import com.example.ui.theme.StudioAccent
import com.example.ui.theme.StudioAccentContainer
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCorners
import com.example.ui.theme.StudioElevatedSurface
import com.example.ui.theme.StudioError
import com.example.ui.theme.StudioErrorContainer
import com.example.ui.theme.StudioMonoLabel
import com.example.ui.theme.StudioSpacing
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import kotlinx.coroutines.delay

@Composable
fun DownloadScreen(
    urlInput: String,
    customFilename: String,
    downloadSubtitles: Boolean,
    autoDetectClipboard: Boolean,
    notificationsEnabled: Boolean,
    detectedClipboardUrl: String?,
    analyzeState: AnalyzeUiState,
    isAnalysisSheetOpen: Boolean,
    selectedMode: DownloadModeTab,
    selectedQualityId: String?,
    selectedAudioFormat: AudioFormatPreference,
    engineState: EngineInitState,
    previewDownload: DownloadEntity?,
    activeDownloads: List<DownloadEntity>,
    recentArchivedDownloads: List<DownloadEntity>,
    animationsEnabled: Boolean,
    onUrlChanged: (String) -> Unit,
    onCustomFilenameChanged: (String) -> Unit,
    onToggleDownloadSubtitles: () -> Unit,
    onClipboardCandidateChecked: (String?) -> Unit,
    onAcceptClipboardUrl: () -> Unit,
    onDismissClipboardUrl: () -> Unit,
    onClearUrl: () -> Unit,
    onPasteClicked: (String?) -> Boolean,
    onAnalyzeClicked: () -> Unit,
    onDismissAnalysisSheet: () -> Unit,
    onReopenAnalysisSheet: () -> Unit,
    onSelectMode: (DownloadModeTab) -> Unit,
    onSelectQuality: (String) -> Unit,
    onSelectAudioFormat: (AudioFormatPreference) -> Unit,
    onStartDownload: () -> Unit,
    onPauseDownload: (DownloadEntity) -> Unit,
    onResumeDownload: (DownloadEntity) -> Unit,
    onCancelDownload: (DownloadEntity) -> Unit,
    onRetryDownload: (DownloadEntity) -> Unit,
    onOpenFile: (DownloadEntity) -> Unit,
    onShareFile: (DownloadEntity) -> Unit,
    onRetryEngineInit: () -> Unit,
    thumbnailModifierFor: @Composable (DownloadEntity) -> Modifier = { Modifier },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val focusManager = LocalFocusManager.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestOnClipboardChecked by rememberUpdatedState(onClipboardCandidateChecked)
    val latestAutoDetect by rememberUpdatedState(autoDetectClipboard)

    // Real system states: network connectivity & storage health
    var isOnline by remember { mutableStateOf(SystemChecks.isNetworkAvailable(context)) }
    var hasEnoughStorage by remember { mutableStateOf(SystemChecks.hasEnoughStorage(context)) }

    DisposableEffect(context) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                isOnline = true
            }

            override fun onLost(network: Network) {
                isOnline = SystemChecks.isNetworkAvailable(context)
            }
        }
        runCatching { cm?.registerDefaultNetworkCallback(callback) }
        onDispose {
            runCatching { cm?.unregisterNetworkCallback(callback) }
        }
    }

    // Paste success checkmark state (1.2s)
    var pasteSuccessNonce by remember { mutableIntStateOf(0) }
    var showPasteSuccess by remember { mutableStateOf(false) }
    val pasteCheckProgress = remember { Animatable(0f) }

    LaunchedEffect(pasteSuccessNonce) {
        if (pasteSuccessNonce > 0) {
            showPasteSuccess = true
            if (animationsEnabled) {
                pasteCheckProgress.snapTo(0f)
                pasteCheckProgress.animateTo(1f, tween(200, easing = StudioMotion.EnterEasing))
            } else {
                pasteCheckProgress.snapTo(1f)
            }
            delay(1200L)
            showPasteSuccess = false
        }
    }

    // Invalid URL horizontal shake + haptic error
    val shakeOffset = remember { Animatable(0f) }
    val isUrlError = analyzeState is AnalyzeUiState.Error && (
        analyzeState.errorType == DownloadErrorType.InvalidUrl ||
            analyzeState.errorType == DownloadErrorType.EmptyUrl ||
            analyzeState.errorType == DownloadErrorType.DrmOrProtected
        )

    LaunchedEffect(analyzeState) {
        if (analyzeState is AnalyzeUiState.Error) {
            StudioHaptics.performError(view)
            if (animationsEnabled && isUrlError) {
                val steps = listOf(-10f, 10f, -7f, 7f, -3f, 0f)
                for (dx in steps) {
                    shakeOffset.animateTo(dx, tween(durationMillis = 42))
                }
            } else {
                shakeOffset.snapTo(0f)
            }
        }
    }

    var hasNotificationPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isOnline = SystemChecks.isNetworkAvailable(context)
                hasEnoughStorage = SystemChecks.hasEnoughStorage(context)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    hasNotificationPermission = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                }
                if (latestAutoDetect) {
                    val clipText = runCatching {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                    }.getOrNull()
                    latestOnClipboardChecked(clipText)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(autoDetectClipboard) {
        if (autoDetectClipboard) {
            val clipText = runCatching {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
            }.getOrNull()
            onClipboardCandidateChecked(clipText)
        }
    }

    AuroraStudioBackdrop(
        animationsEnabled = animationsEnabled,
        modifier = modifier
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(
                horizontal = StudioSpacing.lg,
                vertical = StudioSpacing.lg
            ),
            verticalArrangement = Arrangement.spacedBy(StudioSpacing.md)
        ) {
            // 1. Header: Title + "Bugün arşivine ne ekliyorsun?"
            item(key = "header") {
                Column(verticalArrangement = Arrangement.spacedBy(StudioSpacing.xs)) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineLarge,
                        color = StudioTextPrimary
                    )
                    Text(
                        text = stringResource(R.string.home_prompt_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = StudioTextSecondary
                    )
                }
            }

            // 2. Real System Status Banners (Offline / Storage Full / Permission Denied / Engine Init)
            if (!isOnline) {
                item(key = "offline_banner") {
                    SystemStatusBanner(
                        icon = Icons.Outlined.WifiOff,
                        title = stringResource(R.string.state_offline_title),
                        description = stringResource(R.string.state_offline_desc),
                        accentColor = StudioError,
                        testTag = "state_offline_banner"
                    )
                }
            }

            if (!hasEnoughStorage) {
                item(key = "storage_low_banner") {
                    SystemStatusBanner(
                        icon = Icons.Outlined.Storage,
                        title = stringResource(R.string.state_storage_low_title),
                        description = stringResource(R.string.state_storage_low_desc),
                        accentColor = StudioError,
                        testTag = "state_storage_low_banner"
                    )
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && notificationsEnabled && !hasNotificationPermission) {
                item(key = "notification_banner") {
                    SystemStatusBanner(
                        icon = Icons.Outlined.NotificationsOff,
                        title = stringResource(R.string.state_permission_denied_title),
                        description = stringResource(R.string.state_permission_denied_desc),
                        accentColor = StudioAccent,
                        actionLabel = stringResource(R.string.action_open_settings),
                        onAction = {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        },
                        testTag = "notification_permission_banner"
                    )
                }
            }

            if (engineState is EngineInitState.Failed) {
                item(key = "engine_error_banner") {
                    SystemStatusBanner(
                        icon = Icons.Outlined.ErrorOutline,
                        title = stringResource(R.string.status_failed),
                        description = engineState.errorMessage,
                        accentColor = StudioError,
                        actionLabel = stringResource(R.string.action_retry),
                        onAction = onRetryEngineInit,
                        testTag = "engine_failed_banner"
                    )
                }
            }

            if (!detectedClipboardUrl.isNullOrBlank()) {
                item(key = "clipboard_banner") {
                    ClipboardSuggestionCard(
                        detectedUrl = detectedClipboardUrl,
                        animationsEnabled = animationsEnabled,
                        onAnalyze = onAcceptClipboardUrl,
                        onDismiss = onDismissClipboardUrl
                    )
                }
            }

            // 3. Connection Card (24dp): URL input, Paste (1.2s checkmark), Video/Audio + Subtitle chip, Analyze (Soundwave)
            item(key = "connection_card") {
                Column(verticalArrangement = Arrangement.spacedBy(StudioSpacing.sm)) {
                    LuminousGlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("connection_card"),
                        shape = StudioCorners.card
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(StudioSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(StudioSpacing.smMd)
                        ) {
                            var urlFocused by remember { mutableStateOf(false) }

                            // URL input field with shake on error
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .graphicsLayer { translationX = shakeOffset.value }
                                    .clip(StudioCorners.button)
                                    .background(StudioElevatedSurface)
                                    .border(
                                        width = if (urlFocused || isUrlError) 1.5.dp else 1.dp,
                                        color = when {
                                            isUrlError -> StudioError
                                            urlFocused -> StudioAccent
                                            else -> StudioBorder
                                        },
                                        shape = StudioCorners.button
                                    )
                                    .padding(start = StudioSpacing.smMd, end = StudioSpacing.xs),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Link,
                                    contentDescription = null,
                                    tint = when {
                                        isUrlError -> StudioError
                                        urlFocused -> StudioAccent
                                        else -> StudioTextSecondary
                                    },
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(StudioSpacing.sm))
                                Box(
                                    modifier = Modifier.weight(1f),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    if (urlInput.isEmpty()) {
                                        Text(
                                            text = stringResource(R.string.url_input_placeholder),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = StudioTextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    BasicTextField(
                                        value = urlInput,
                                        onValueChange = onUrlChanged,
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = StudioTextPrimary),
                                        cursorBrush = SolidColor(StudioAccent),
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Uri,
                                            imeAction = ImeAction.Go
                                        ),
                                        keyboardActions = KeyboardActions(
                                            onGo = {
                                                focusManager.clearFocus()
                                                onAnalyzeClicked()
                                            }
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .onFocusChanged { urlFocused = it.isFocused }
                                            .testTag("url_input_field")
                                    )
                                }
                                if (urlInput.isNotEmpty()) {
                                    IconButton(
                                        onClick = onClearUrl,
                                        modifier = Modifier.testTag("clear_url_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = stringResource(R.string.cd_clear_url),
                                            tint = StudioTextSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            // Inline Error Message with Problem & Solution right under URL field
                            AnimatedVisibility(
                                visible = analyzeState is AnalyzeUiState.Error,
                                enter = fadeIn(tween(StudioMotion.COMPONENT_ENTER_MS, easing = StudioMotion.EnterEasing)),
                                exit = fadeOut(tween(StudioMotion.COMPONENT_EXIT_MS, easing = StudioMotion.ExitEasing))
                            ) {
                                val errState = analyzeState as? AnalyzeUiState.Error
                                if (errState != null) {
                                    val errorText = if (errState.errorType == DownloadErrorType.InvalidUrl || errState.errorType == DownloadErrorType.EmptyUrl) {
                                        stringResource(R.string.error_invalid_url_solution)
                                    } else {
                                        errState.message
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(StudioCorners.chip)
                                            .background(StudioErrorContainer)
                                            .border(1.dp, StudioError.copy(alpha = 0.4f), StudioCorners.chip)
                                            .padding(horizontal = StudioSpacing.smMd, vertical = StudioSpacing.sm)
                                            .testTag("analyze_error_inline"),
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(StudioSpacing.sm)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.ErrorOutline,
                                            contentDescription = null,
                                            tint = StudioError,
                                            modifier = Modifier
                                                .padding(top = 2.dp)
                                                .size(18.dp)
                                        )
                                        Text(
                                            text = errorText,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = StudioTextPrimary,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }

                            // Sliding Video / Audio Only Mode Selector
                            SlidingModeSelector(
                                selectedMode = selectedMode,
                                animationsEnabled = animationsEnabled,
                                onSelectMode = onSelectMode
                            )

                            // Secondary Action Row: Paste (with 1.2s checkmark) + Subtitle toggle chip
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(StudioSpacing.sm),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val pasteInteraction = remember { MutableInteractionSource() }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .pressScaleHaptic(pasteInteraction, animationsEnabled)
                                        .clip(StudioCorners.button)
                                        .background(StudioElevatedSurface)
                                        .border(
                                            width = 1.dp,
                                            color = if (showPasteSuccess) StudioSuccess else StudioBorder,
                                            shape = StudioCorners.button
                                        )
                                        .clickable(
                                            interactionSource = pasteInteraction,
                                            indication = null,
                                            role = Role.Button,
                                            onClick = {
                                                focusManager.clearFocus()
                                                val clipText = runCatching {
                                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                    cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                                                }.getOrNull()
                                                val ok = onPasteClicked(clipText)
                                                if (ok) {
                                                    StudioHaptics.performPaste(view)
                                                    pasteSuccessNonce++
                                                } else {
                                                    StudioHaptics.performError(view)
                                                }
                                            }
                                        )
                                        .padding(horizontal = StudioSpacing.smMd)
                                        .testTag("paste_url_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    AnimatedContent(
                                        targetState = showPasteSuccess,
                                        transitionSpec = {
                                            fadeIn(tween(StudioMotion.MICRO_MS)) togetherWith
                                                fadeOut(tween(StudioMotion.MICRO_PRESS_MS))
                                        },
                                        label = "paste_button_icon"
                                    ) { pasted ->
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(StudioSpacing.sm)
                                        ) {
                                            if (pasted) {
                                                AnimatedStrokeCheckmark(
                                                    progress = pasteCheckProgress.value,
                                                    color = StudioSuccess,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Text(
                                                    text = stringResource(R.string.action_paste_done),
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = StudioSuccess,
                                                    maxLines = 1
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = Icons.Outlined.ContentPaste,
                                                    contentDescription = stringResource(R.string.cd_paste_url),
                                                    tint = StudioTextPrimary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Text(
                                                    text = stringResource(R.string.action_paste_short),
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = StudioTextPrimary,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }

                                // Subtitle Toggle Chip (12dp corners, >= 48dp height)
                                val subInteraction = remember { MutableInteractionSource() }
                                val subEnabled = selectedMode == DownloadModeTab.VIDEO
                                Row(
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .pressScaleHaptic(subInteraction, animationsEnabled, enabled = subEnabled)
                                        .clip(StudioCorners.chip)
                                        .background(
                                            if (downloadSubtitles && subEnabled) StudioAccentContainer else StudioElevatedSurface
                                        )
                                        .border(
                                            width = 1.dp,
                                            color = if (downloadSubtitles && subEnabled) StudioAccent else StudioBorder,
                                            shape = StudioCorners.chip
                                        )
                                        .clickable(
                                            enabled = subEnabled,
                                            interactionSource = subInteraction,
                                            indication = null,
                                            role = Role.Checkbox,
                                            onClick = onToggleDownloadSubtitles
                                        )
                                        .padding(horizontal = StudioSpacing.smMd)
                                        .testTag("home_subtitle_chip"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Subtitles,
                                        contentDescription = stringResource(R.string.chip_subtitle_label),
                                        tint = when {
                                            !subEnabled -> StudioTextSecondary.copy(alpha = 0.45f)
                                            downloadSubtitles -> StudioAccent
                                            else -> StudioTextSecondary
                                        },
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.chip_subtitle_label),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = when {
                                            !subEnabled -> StudioTextSecondary.copy(alpha = 0.45f)
                                            downloadSubtitles -> StudioAccent
                                            else -> StudioTextSecondary
                                        },
                                        maxLines = 1
                                    )
                                }
                            }

                            // Primary Analyze CTA (Fixed height 52dp; transitions text -> animated soundwave while loading)
                            NextGenGradientButton(
                                text = stringResource(R.string.action_analyze_now),
                                icon = Icons.Outlined.Search,
                                enabled = urlInput.isNotBlank() && isOnline && engineState !is EngineInitState.Failed,
                                isLoading = analyzeState is AnalyzeUiState.Loading,
                                animationsEnabled = animationsEnabled,
                                onClick = {
                                    focusManager.clearFocus()
                                    onAnalyzeClicked()
                                },
                                height = 52.dp,
                                testTag = "analyze_url_button"
                            )

                            // If analysis succeeded and user closed the bottom sheet, let them reopen instantly
                            if (analyzeState is AnalyzeUiState.Success && !isAnalysisSheetOpen) {
                                TextButton(
                                    onClick = onReopenAnalysisSheet,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("reopen_analysis_sheet_button")
                                ) {
                                    Text(
                                        text = "${stringResource(R.string.action_reopen_result)} • ${analyzeState.mediaInfo.title}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = StudioAccent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    // Mandatory visible compliance notice right beneath the link card
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = StudioSpacing.xs)
                            .testTag("compliance_notice_row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.VerifiedUser,
                            contentDescription = null,
                            tint = StudioTextSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = stringResource(R.string.compliance_notice_inline),
                            style = MaterialTheme.typography.bodySmall,
                            color = StudioTextSecondary
                        )
                    }
                }
            }

            // Loading Skeleton while Engine initializes or Analyzing
            if (engineState is EngineInitState.Initializing || analyzeState is AnalyzeUiState.Loading) {
                item(key = "loading_skeleton") {
                    ResultCardShimmerSkeleton(animationsEnabled = animationsEnabled)
                }
            }

            // 4. Active Downloads Section
            if (activeDownloads.isNotEmpty()) {
                item(key = "active_section_header") {
                    SectionLabelRow(
                        title = stringResource(R.string.section_active_downloads_title),
                        count = activeDownloads.size
                    )
                }
                items(items = activeDownloads, key = { "active_${it.id}" }) { item ->
                    DownloadItemCard(
                        item = item,
                        animationsEnabled = animationsEnabled,
                        onPause = { onPauseDownload(item) },
                        onResume = { onResumeDownload(item) },
                        onCancel = { onCancelDownload(item) },
                        onRetry = { onRetryDownload(item) },
                        onOpen = { onOpenFile(item) },
                        onShare = { onShareFile(item) },
                        onDelete = {},
                        thumbnailModifier = thumbnailModifierFor(item),
                        modifier = Modifier.animateItem()
                    )
                }
            }

            // 5. Recent Archived Section
            if (recentArchivedDownloads.isNotEmpty()) {
                item(key = "recent_section_header") {
                    SectionLabelRow(
                        title = stringResource(R.string.section_recent_archived),
                        count = recentArchivedDownloads.size
                    )
                }
                items(items = recentArchivedDownloads, key = { "recent_${it.id}" }) { item ->
                    DownloadItemCard(
                        item = item,
                        animationsEnabled = animationsEnabled,
                        onPause = {},
                        onResume = {},
                        onCancel = {},
                        onRetry = { onRetryDownload(item) },
                        onOpen = { onOpenFile(item) },
                        onShare = { onShareFile(item) },
                        onDelete = {},
                        thumbnailModifier = thumbnailModifierFor(item),
                        modifier = Modifier.animateItem()
                    )
                }
            } else if (activeDownloads.isEmpty() && analyzeState !is AnalyzeUiState.Loading) {
                item(key = "empty_home_state") {
                    LuminousGlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_empty_state"),
                        shape = StudioCorners.card
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(StudioSpacing.lg),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(StudioSpacing.sm)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Archive,
                                contentDescription = null,
                                tint = StudioTextSecondary,
                                modifier = Modifier.size(32.dp)
                            )
                            Text(
                                text = stringResource(R.string.empty_home_archive_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = StudioTextPrimary,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = stringResource(R.string.empty_home_archive_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = StudioTextSecondary,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(StudioSpacing.md))
            }
        }
    }

    // 6. Analysis Result Rising Bottom Sheet
    val successMediaInfo = (analyzeState as? AnalyzeUiState.Success)?.mediaInfo
    if (isAnalysisSheetOpen && successMediaInfo != null) {
        AnalysisResultBottomSheet(
            mediaInfo = successMediaInfo,
            customFilename = customFilename,
            downloadSubtitles = downloadSubtitles,
            selectedMode = selectedMode,
            selectedQualityId = selectedQualityId,
            selectedAudioFormat = selectedAudioFormat,
            previewDownload = previewDownload,
            animationsEnabled = animationsEnabled,
            onCustomFilenameChanged = onCustomFilenameChanged,
            onToggleDownloadSubtitles = onToggleDownloadSubtitles,
            onSelectMode = onSelectMode,
            onSelectQuality = onSelectQuality,
            onSelectAudioFormat = onSelectAudioFormat,
            onStartDownload = onStartDownload,
            onPauseDownload = onPauseDownload,
            onResumeDownload = onResumeDownload,
            onCancelDownload = onCancelDownload,
            onOpenCompleted = onOpenFile,
            onDismiss = onDismissAnalysisSheet
        )
    }
}

@Composable
private fun SectionLabelRow(
    title: String,
    count: Int
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = StudioSpacing.xs),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = StudioTextPrimary
        )
        Surface(
            shape = StudioCorners.chip,
            color = StudioElevatedSurface,
            border = BorderStroke(1.dp, StudioBorder)
        ) {
            Text(
                text = count.toString(),
                style = StudioMonoLabel,
                color = StudioTextSecondary,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun SystemStatusBanner(
    icon: ImageVector,
    title: String,
    description: String,
    accentColor: Color,
    testTag: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    LuminousGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
        shape = StudioCorners.button,
        containerColor = StudioSurface,
        borderBrush = SolidColor(accentColor.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = StudioSpacing.md, vertical = StudioSpacing.smMd),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(StudioSpacing.smMd)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(22.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = StudioTextPrimary
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioTextSecondary
                )
            }
            if (actionLabel != null && onAction != null) {
                TextButton(
                    onClick = onAction,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = accentColor
                    )
                }
            }
        }
    }
}

@Composable
private fun ClipboardSuggestionCard(
    detectedUrl: String,
    animationsEnabled: Boolean,
    onAnalyze: () -> Unit,
    onDismiss: () -> Unit
) {
    LuminousGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("clipboard_detected_banner"),
        shape = StudioCorners.button,
        borderBrush = SolidColor(StudioAccent.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = StudioSpacing.smMd, vertical = StudioSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(StudioSpacing.sm)
        ) {
            Icon(
                imageVector = Icons.Outlined.ContentPaste,
                contentDescription = null,
                tint = StudioAccent,
                modifier = Modifier.size(20.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.clipboard_detected_title),
                    style = MaterialTheme.typography.labelMedium,
                    color = StudioAccent
                )
                Text(
                    text = detectedUrl,
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(
                onClick = onAnalyze,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("clipboard_analyze_button")
            ) {
                Text(
                    text = stringResource(R.string.clipboard_analyze_now),
                    style = MaterialTheme.typography.labelLarge,
                    color = StudioAccent
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("clipboard_dismiss_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.action_cancel),
                    tint = StudioTextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
