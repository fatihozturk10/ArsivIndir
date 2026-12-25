package com.example.ui

import android.content.ActivityNotFoundException
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.R
import com.example.data.DownloadEntity
import com.example.data.DownloadStatus
import com.example.data.MediaStoreExporter
import com.example.ui.components.FloatingNavTab
import com.example.ui.components.FloatingStudioNavBar
import com.example.ui.motion.StudioMotion
import com.example.ui.motion.rememberAnimationsEnabled
import com.example.ui.screens.BrowserScreen
import com.example.ui.screens.DownloadScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.MediaPlayerScreen
import com.example.ui.screens.SettingsScreen
import kotlinx.coroutines.launch

const val ROUTE_DOWNLOAD = "download"
const val ROUTE_BROWSER = "browser"
const val ROUTE_HISTORY = "history"
const val ROUTE_SETTINGS = "settings"
const val ROUTE_PLAYER_BASE = "player"
const val ROUTE_PLAYER = "$ROUTE_PLAYER_BASE/{downloadId}"

private val floatingNavTabs = listOf(
    FloatingNavTab(
        route = ROUTE_DOWNLOAD,
        labelRes = R.string.nav_download,
        selectedIcon = Icons.Outlined.Download,
        unselectedIcon = Icons.Outlined.Download,
        testTag = "nav_download"
    ),
    FloatingNavTab(
        route = ROUTE_BROWSER,
        labelRes = R.string.nav_browser,
        selectedIcon = Icons.Outlined.Language,
        unselectedIcon = Icons.Outlined.Language,
        testTag = "nav_browser"
    ),
    FloatingNavTab(
        route = ROUTE_HISTORY,
        labelRes = R.string.nav_history,
        selectedIcon = Icons.Outlined.History,
        unselectedIcon = Icons.Outlined.History,
        testTag = "nav_history"
    ),
    FloatingNavTab(
        route = ROUTE_SETTINGS,
        labelRes = R.string.nav_settings,
        selectedIcon = Icons.Outlined.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        testTag = "nav_settings"
    )
)

private fun tabIndexOf(route: String?): Int = when (route) {
    ROUTE_DOWNLOAD -> 0
    ROUTE_BROWSER -> 1
    ROUTE_HISTORY -> 2
    ROUTE_SETTINGS -> 3
    else -> -1
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun ArsivIndirRoot(
    viewModel: MainViewModel,
    browserViewModel: BrowserViewModel,
    incomingShareCounter: Int,
    isInPipMode: Boolean = false
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val animationsEnabled = rememberAnimationsEnabled(reduceMotionPreference = settings.reduceMotion)

    val urlInput by viewModel.urlInput.collectAsStateWithLifecycle()
    val customFilename by viewModel.customFilename.collectAsStateWithLifecycle()
    val downloadSubtitles by viewModel.downloadSubtitles.collectAsStateWithLifecycle()
    val detectedClipboardUrl by viewModel.detectedClipboardUrl.collectAsStateWithLifecycle()
    val analyzeState by viewModel.analyzeState.collectAsStateWithLifecycle()
    val isAnalysisSheetOpen by viewModel.isAnalysisSheetOpen.collectAsStateWithLifecycle()
    val selectedMode by viewModel.selectedMode.collectAsStateWithLifecycle()
    val selectedQualityId by viewModel.selectedQualityId.collectAsStateWithLifecycle()
    val selectedAudioFormat by viewModel.selectedAudioFormat.collectAsStateWithLifecycle()
    val engineState by viewModel.engineState.collectAsStateWithLifecycle()
    val previewDownload by viewModel.previewDownload.collectAsStateWithLifecycle()
    val activeDownloads by viewModel.activeDownloads.collectAsStateWithLifecycle()
    val recentArchivedDownloads by viewModel.recentArchivedDownloads.collectAsStateWithLifecycle()
    val allDownloads by viewModel.allDownloads.collectAsStateWithLifecycle()
    val filteredHistory by viewModel.filteredHistory.collectAsStateWithLifecycle()
    val pendingDeletionIds by viewModel.pendingDeletionIds.collectAsStateWithLifecycle()
    val historyQuery by viewModel.historyQuery.collectAsStateWithLifecycle()
    val selectedHistoryTab by viewModel.selectedHistoryTab.collectAsStateWithLifecycle()
    val isUpdatingYtDlp by viewModel.isUpdatingYtDlp.collectAsStateWithLifecycle()
    val browserUiState by browserViewModel.uiState.collectAsStateWithLifecycle()

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_DOWNLOAD
    val isPlayerScreen = currentRoute.startsWith(ROUTE_PLAYER_BASE)

    val activeDownloadProgress by remember(activeDownloads) {
        derivedStateOf {
            val downloading = activeDownloads.filter { it.downloadStatus() == DownloadStatus.DOWNLOADING }
            if (downloading.isEmpty()) null else downloading.map { it.progressPercent }.average().toFloat() / 100f
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.snackbarEvents.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(browserViewModel) {
        browserViewModel.snackbarMessages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(incomingShareCounter) {
        if (incomingShareCounter > 0 && currentRoute != ROUTE_DOWNLOAD) {
            navController.navigate(ROUTE_DOWNLOAD) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    val openExternally: (DownloadEntity) -> Unit = { item ->
        val uri = item.mediaStoreUri
        if (uri.isNullOrBlank() || !MediaStoreExporter.fileExists(context, uri)) {
            viewModel.emitMessage(context.getString(R.string.file_missing_error))
        } else {
            try {
                context.startActivity(
                    MediaStoreExporter.buildOpenIntent(uri, item.downloadMediaType().mimeType)
                )
            } catch (_: ActivityNotFoundException) {
                viewModel.emitMessage(context.getString(R.string.no_app_to_open))
            }
        }
    }

    val openInAppPlayer: (DownloadEntity) -> Unit = { item ->
        val uri = item.mediaStoreUri
        if (uri.isNullOrBlank() || !MediaStoreExporter.fileExists(context, uri)) {
            viewModel.emitMessage(context.getString(R.string.file_missing_error))
        } else {
            navController.navigate("$ROUTE_PLAYER_BASE/${item.id}") {
                launchSingleTop = true
            }
        }
    }

    val shareDownloadedItem: (DownloadEntity) -> Unit = { item ->
        val uri = item.mediaStoreUri
        if (uri.isNullOrBlank() || !MediaStoreExporter.fileExists(context, uri)) {
            viewModel.emitMessage(context.getString(R.string.file_missing_error))
        } else {
            runCatching {
                context.startActivity(
                    MediaStoreExporter.buildShareIntent(
                        uriString = uri,
                        mimeType = item.downloadMediaType().mimeType,
                        title = item.title
                    )
                )
            }.onFailure {
                viewModel.emitMessage(context.getString(R.string.no_app_to_open))
            }
        }
    }

    val handleSwipeDelete: (DownloadEntity) -> Unit = { item ->
        viewModel.stageSoftDelete(item.id)
        coroutineScope.launch {
            val result = snackbarHostState.showSnackbar(
                message = context.getString(R.string.snackbar_record_deleted),
                actionLabel = context.getString(R.string.action_undo),
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.undoSoftDelete(item.id)
            } else {
                viewModel.commitSoftDelete(item)
            }
        }
    }

    val navigateTo: (String) -> Unit = { route ->
        if (route != currentRoute) {
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(bottom = if (isPlayerScreen) 16.dp else 88.dp)
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = if (isInPipMode) 0.dp else innerPadding.calculateTopPadding())
        ) {
            val contentBottomPadding = when {
                isInPipMode -> 0.dp
                isPlayerScreen -> innerPadding.calculateBottomPadding()
                else -> innerPadding.calculateBottomPadding() + 88.dp
            }

            SharedTransitionLayout(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = contentBottomPadding)
            ) {
                NavHost(
                    navController = navController,
                    startDestination = ROUTE_DOWNLOAD,
                    modifier = Modifier.fillMaxSize(),
                    enterTransition = {
                        if (!animationsEnabled) {
                            fadeIn(tween(StudioMotion.REDUCED_FADE_MS))
                        } else {
                            val from = tabIndexOf(initialState.destination.route)
                            val to = tabIndexOf(targetState.destination.route)
                            val direction = if (from >= 0 && to >= 0 && to < from) -1 else 1
                            slideInHorizontally(
                                animationSpec = tween(
                                    durationMillis = StudioMotion.SCREEN_ENTER_MS,
                                    easing = StudioMotion.EnterEasing
                                ),
                                initialOffsetX = { fullWidth -> direction * (fullWidth / 5) }
                            ) + fadeIn(
                                tween(
                                    durationMillis = StudioMotion.SCREEN_ENTER_MS,
                                    easing = StudioMotion.EnterEasing
                                )
                            )
                        }
                    },
                    exitTransition = {
                        if (!animationsEnabled) {
                            fadeOut(tween(StudioMotion.REDUCED_FADE_MS))
                        } else {
                            val from = tabIndexOf(initialState.destination.route)
                            val to = tabIndexOf(targetState.destination.route)
                            val direction = if (from >= 0 && to >= 0 && to < from) 1 else -1
                            slideOutHorizontally(
                                animationSpec = tween(
                                    durationMillis = StudioMotion.SCREEN_EXIT_MS,
                                    easing = StudioMotion.ExitEasing
                                ),
                                targetOffsetX = { fullWidth -> direction * (fullWidth / 5) }
                            ) + fadeOut(
                                tween(
                                    durationMillis = StudioMotion.SCREEN_EXIT_MS,
                                    easing = StudioMotion.ExitEasing
                                )
                            )
                        }
                    },
                    popEnterTransition = {
                        if (!animationsEnabled) {
                            fadeIn(tween(StudioMotion.REDUCED_FADE_MS))
                        } else {
                            slideInHorizontally(
                                animationSpec = tween(
                                    durationMillis = StudioMotion.SCREEN_ENTER_MS,
                                    easing = StudioMotion.EnterEasing
                                ),
                                initialOffsetX = { fullWidth -> -(fullWidth / 5) }
                            ) + fadeIn(
                                tween(
                                    durationMillis = StudioMotion.SCREEN_ENTER_MS,
                                    easing = StudioMotion.EnterEasing
                                )
                            )
                        }
                    },
                    popExitTransition = {
                        if (!animationsEnabled) {
                            fadeOut(tween(StudioMotion.REDUCED_FADE_MS))
                        } else {
                            slideOutHorizontally(
                                animationSpec = tween(
                                    durationMillis = StudioMotion.SCREEN_EXIT_MS,
                                    easing = StudioMotion.ExitEasing
                                ),
                                targetOffsetX = { fullWidth -> fullWidth / 5 }
                            ) + fadeOut(
                                tween(
                                    durationMillis = StudioMotion.SCREEN_EXIT_MS,
                                    easing = StudioMotion.ExitEasing
                                )
                            )
                        }
                    }
                ) {
                    composable(ROUTE_DOWNLOAD) {
                        val animatedScope = this
                        DownloadScreen(
                            urlInput = urlInput,
                            customFilename = customFilename,
                            downloadSubtitles = downloadSubtitles,
                            autoDetectClipboard = settings.autoDetectClipboard,
                            notificationsEnabled = settings.notificationsEnabled,
                            detectedClipboardUrl = detectedClipboardUrl,
                            analyzeState = analyzeState,
                            isAnalysisSheetOpen = isAnalysisSheetOpen,
                            selectedMode = selectedMode,
                            selectedQualityId = selectedQualityId,
                            selectedAudioFormat = selectedAudioFormat,
                            engineState = engineState,
                            previewDownload = previewDownload,
                            activeDownloads = activeDownloads,
                            recentArchivedDownloads = recentArchivedDownloads,
                            animationsEnabled = animationsEnabled,
                            onUrlChanged = viewModel::onUrlChanged,
                            onCustomFilenameChanged = viewModel::onCustomFilenameChanged,
                            onToggleDownloadSubtitles = viewModel::toggleDownloadSubtitles,
                            onClipboardCandidateChecked = viewModel::checkClipboardCandidate,
                            onAcceptClipboardUrl = viewModel::acceptDetectedClipboardUrl,
                            onDismissClipboardUrl = viewModel::dismissDetectedClipboardUrl,
                            onClearUrl = viewModel::onClearUrl,
                            onPasteClicked = viewModel::onPasteFromClipboard,
                            onAnalyzeClicked = viewModel::analyzeCurrentUrl,
                            onDismissAnalysisSheet = viewModel::dismissAnalysisSheet,
                            onReopenAnalysisSheet = viewModel::reopenAnalysisSheet,
                            onSelectMode = viewModel::selectDownloadMode,
                            onSelectQuality = viewModel::selectVideoQuality,
                            onSelectAudioFormat = viewModel::selectAudioFormat,
                            onStartDownload = viewModel::startSelectedDownload,
                            onPauseDownload = viewModel::pauseDownload,
                            onResumeDownload = viewModel::resumeDownload,
                            onCancelDownload = viewModel::cancelDownload,
                            onRetryDownload = viewModel::retryDownload,
                            onOpenFile = openInAppPlayer,
                            onShareFile = shareDownloadedItem,
                            onRetryEngineInit = viewModel::retryEngineInit,
                            thumbnailModifierFor = { item ->
                                if (animationsEnabled) {
                                    Modifier.sharedElement(
                                        sharedContentState = rememberSharedContentState(key = "media_thumb_${item.id}"),
                                        animatedVisibilityScope = animatedScope
                                    )
                                } else {
                                    Modifier
                                }
                            }
                        )
                    }

                    composable(ROUTE_BROWSER) {
                        BrowserScreen(
                            uiState = browserUiState,
                            navigationRequests = browserViewModel.navigationRequests,
                            animationsEnabled = animationsEnabled,
                            onAddressChanged = browserViewModel::onAddressInputChanged,
                            onSubmitAddress = browserViewModel::submitAddress,
                            onOpenUrlInActiveTab = browserViewModel::openUrlInActiveTab,
                            onCreateNewTab = { browserViewModel.createNewTab() },
                            onSwitchTab = browserViewModel::switchTab,
                            onCloseTab = browserViewModel::closeTab,
                            onOpenTabsSheet = browserViewModel::openTabsSheet,
                            onDismissTabsSheet = browserViewModel::dismissTabsSheet,
                            onToggleBookmark = browserViewModel::toggleCurrentPageBookmark,
                            onRemoveBookmark = browserViewModel::removeBookmark,
                            onOpenBookmarksSheet = browserViewModel::openBookmarksSheet,
                            onDismissBookmarksSheet = browserViewModel::dismissBookmarksSheet,
                            onToggleAdBlocker = browserViewModel::toggleAdBlocker,
                            onAdOrPopupBlocked = browserViewModel::onAdOrPopupBlocked,
                            onPageStarted = browserViewModel::onPageStarted,
                            onPageProgressChanged = browserViewModel::onPageProgressChanged,
                            onPageFinished = browserViewModel::onPageFinished,
                            onInterceptedRequest = browserViewModel::onInterceptedNetworkRequest,
                            onCandidateDetected = browserViewModel::onCandidateDetected,
                            onSubtitleDetected = browserViewModel::onSubtitleDetected,
                            onPageContextDetected = browserViewModel::onPageContextDetected,
                            onDrmDetected = browserViewModel::onDrmDetected,
                            onOpenCapturedSheet = browserViewModel::openCapturedSheet,
                            onDismissCapturedSheet = browserViewModel::dismissCapturedSheet,
                            onSelectVariant = browserViewModel::selectVariant,
                            onDownloadCapturedItem = browserViewModel::downloadCapturedItem
                        )
                    }

                    composable(ROUTE_HISTORY) {
                        val animatedScope = this
                        HistoryScreen(
                            items = filteredHistory,
                            allDownloads = allDownloads,
                            pendingDeletionIds = pendingDeletionIds,
                            searchQuery = historyQuery,
                            selectedTab = selectedHistoryTab,
                            animationsEnabled = animationsEnabled,
                            onSearchQueryChanged = viewModel::onHistoryQueryChanged,
                            onTabSelected = viewModel::onHistoryTabSelected,
                            onPauseDownload = viewModel::pauseDownload,
                            onResumeDownload = viewModel::resumeDownload,
                            onCancelDownload = viewModel::cancelDownload,
                            onRetryDownload = viewModel::retryDownload,
                            onOpenFile = openInAppPlayer,
                            onShareFile = shareDownloadedItem,
                            onSwipeDelete = handleSwipeDelete,
                            onBulkDeleteCompleted = { itemsToDelete ->
                                viewModel.deleteMultipleDownloads(itemsToDelete, deleteFilesToo = true)
                            },
                            thumbnailModifierFor = { item ->
                                if (animationsEnabled) {
                                    Modifier.sharedElement(
                                        sharedContentState = rememberSharedContentState(key = "media_thumb_${item.id}"),
                                        animatedVisibilityScope = animatedScope
                                    )
                                } else {
                                    Modifier
                                }
                            }
                        )
                    }

                    composable(ROUTE_SETTINGS) {
                        val completedDownloads = remember(allDownloads) {
                            allDownloads.filter { it.downloadStatus() == DownloadStatus.COMPLETED }
                        }
                        SettingsScreen(
                            settings = settings,
                            engineState = engineState,
                            isUpdatingYtDlp = isUpdatingYtDlp,
                            animationsEnabled = animationsEnabled,
                            onUpdateYtDlpClick = viewModel::updateYtDlpStable,
                            onDefaultVideoQualitySelected = viewModel::setDefaultVideoQuality,
                            onDefaultAudioFormatSelected = viewModel::setDefaultAudioFormat,
                            onNotificationsEnabledChanged = viewModel::setNotificationsEnabled,
                            onReduceMotionChanged = viewModel::setReduceMotion,
                            onAutoDetectClipboardChanged = viewModel::setAutoDetectClipboard,
                            onAdBlockerEnabledChanged = viewModel::setAdBlockerEnabled,
                            completedDownloads = completedDownloads,
                            onBulkDeleteCompleted = { itemsToDelete ->
                                viewModel.deleteMultipleDownloads(itemsToDelete, deleteFilesToo = true)
                            }
                        )
                    }

                    composable(
                        route = ROUTE_PLAYER,
                        arguments = listOf(navArgument("downloadId") { type = NavType.LongType })
                    ) { entry ->
                        val animatedScope = this
                        val downloadId = entry.arguments?.getLong("downloadId") ?: -1L
                        val mediaItem = allDownloads.firstOrNull { it.id == downloadId }
                        if (mediaItem != null) {
                            val stageModifier = if (animationsEnabled) {
                                Modifier.sharedElement(
                                    sharedContentState = rememberSharedContentState(key = "media_thumb_${mediaItem.id}"),
                                    animatedVisibilityScope = animatedScope
                                )
                            } else {
                                Modifier
                            }
                            MediaPlayerScreen(
                                item = mediaItem,
                                animationsEnabled = animationsEnabled,
                                isInPipMode = isInPipMode,
                                onBack = { navController.popBackStack() },
                                onOpenExternal = { openExternally(mediaItem) },
                                onShare = { shareDownloadedItem(mediaItem) },
                                onSavePlaybackPosition = viewModel::savePlaybackPosition,
                                mediaStageModifier = stageModifier
                            )
                        } else {
                            LaunchedEffect(downloadId) {
                                navController.popBackStack()
                            }
                        }
                    }
                }
            }

            if (!isPlayerScreen && !isInPipMode) {
                FloatingStudioNavBar(
                    tabs = floatingNavTabs,
                    selectedRoute = currentRoute,
                    hasActiveDownloads = activeDownloads.any { it.downloadStatus().isActive },
                    activeDownloadProgress = activeDownloadProgress,
                    animationsEnabled = animationsEnabled,
                    onTabSelected = navigateTo,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
    }
}
