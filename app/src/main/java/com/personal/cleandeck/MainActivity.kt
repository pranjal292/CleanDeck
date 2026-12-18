package com.personal.cleandeck

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.personal.cleandeck.core.theme.CleanDeckTheme
import com.personal.cleandeck.core.util.FormatUtils
import com.personal.cleandeck.core.util.TrashedEntry
import com.personal.cleandeck.data.local.AppSettings
import com.personal.cleandeck.data.local.CleanupScope
import com.personal.cleandeck.data.local.DeletionMode
import com.personal.cleandeck.data.reminder.ReminderNotifier
import com.personal.cleandeck.data.scanner.CleanTrashPlan
import com.personal.cleandeck.data.scanner.TrashBatchPlan
import com.personal.cleandeck.domain.ReviewBinItem
import com.personal.cleandeck.ui.components.FloatingNavPill
import com.personal.cleandeck.ui.components.ReminderStatusChip
import com.personal.cleandeck.ui.components.ReviewBinBottomSheet
import com.personal.cleandeck.ui.components.SessionRecapSheet
import com.personal.cleandeck.ui.media.MediaCleanerScreen
import com.personal.cleandeck.ui.media.MediaViewModel
import com.personal.cleandeck.ui.navigation.TopTab
import com.personal.cleandeck.ui.permissions.PermissionsScreen
import com.personal.cleandeck.ui.settings.SettingsScreen
import com.personal.cleandeck.ui.settings.SettingsViewModel
import com.personal.cleandeck.ui.whatsapp.WhatsAppCleanerScreen
import com.personal.cleandeck.ui.whatsapp.WhatsAppViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val initialTabState = mutableStateOf<TopTab?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        parseTargetTab(intent)?.let { initialTabState.value = it }
        setContent {
            CleanDeckRoot(
                deepLinkTab = initialTabState.value,
                onDeepLinkConsumed = { initialTabState.value = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        parseTargetTab(intent)?.let { initialTabState.value = it }
    }

    private fun parseTargetTab(intent: Intent?): TopTab? {
        return when (intent?.getStringExtra(ReminderNotifier.EXTRA_TARGET_TAB)) {
            "whatsapp" -> TopTab.WHATSAPP
            "media" -> TopTab.MEDIA
            "settings" -> TopTab.SETTINGS
            else -> null
        }
    }
}

@Composable
fun CleanDeckRoot(
    deepLinkTab: TopTab? = null,
    onDeepLinkConsumed: () -> Unit = {}
) {
    val app = LocalContext.current.applicationContext as CleanDeckApp
    val container = app.container
    val view = LocalView.current

    val settings by container.settingsRepository.settingsFlow.collectAsStateWithLifecycle(
        initialValue = AppSettings()
    )
    val binItems by container.reviewCoordinator.queueItemsFlow.collectAsStateWithLifecycle(
        initialValue = emptyList()
    )
    val storageOverview by container.reviewCoordinator.storageOverview.collectAsStateWithLifecycle()
    val deletionProgress by container.reviewCoordinator.deletionProgress.collectAsStateWithLifecycle()
    val sessionRecap by container.reviewCoordinator.sessionRecap.collectAsStateWithLifecycle()
    val dueReminderStatuses by container.reminderEngine.dueStatusesFlow.collectAsStateWithLifecycle(
        initialValue = emptyList()
    )

    val mediaViewModel: MediaViewModel = viewModel()
    val whatsAppViewModel: WhatsAppViewModel = viewModel()
    val settingsViewModel: SettingsViewModel = viewModel()
    val mediaUiState by mediaViewModel.uiState.collectAsStateWithLifecycle()
    val whatsAppUiState by whatsAppViewModel.uiState.collectAsStateWithLifecycle()
    val settingsUiState by settingsViewModel.uiState.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(TopTab.MEDIA) }
    val tabBackStack = remember { mutableStateListOf<TopTab>() }
    var showPermissionsScreen by remember { mutableStateOf(false) }
    var showReviewBin by remember { mutableStateOf(false) }

    fun navigateToTab(next: TopTab) {
        if (next == currentTab) return
        if (next == TopTab.MEDIA) {
            tabBackStack.clear()
        } else {
            if (tabBackStack.lastOrNull() != currentTab) {
                tabBackStack.add(currentTab)
            }
        }
        currentTab = next
    }

    LaunchedEffect(deepLinkTab) {
        if (deepLinkTab != null) {
            navigateToTab(deepLinkTab)
            onDeepLinkConsumed()
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // Chunked Safe Trash batch execution state (Review Bin -> Safe Trash)
    var pendingTrashPlan by remember { mutableStateOf<TrashBatchPlan?>(null) }
    var currentTrashBatchIdx by remember { mutableIntStateOf(0) }
    var confirmedTrashedItems by remember { mutableStateOf<List<ReviewBinItem>>(emptyList()) }

    val trashLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val plan = pendingTrashPlan ?: return@rememberLauncherForActivityResult
        if (result.resultCode == Activity.RESULT_OK) {
            confirmedTrashedItems = confirmedTrashedItems + plan.batches[currentTrashBatchIdx]
        }
        val nextIdx = currentTrashBatchIdx + 1
        if (nextIdx < plan.batchPendingIntents.size) {
            currentTrashBatchIdx = nextIdx
        } else {
            val finalConfirmed = confirmedTrashedItems
            val skippedCount = plan.nonMediaStoreItems.size
            pendingTrashPlan = null
            currentTrashBatchIdx = 0
            confirmedTrashedItems = emptyList()
            scope.launch {
                if (finalConfirmed.isNotEmpty() || skippedCount > 0) {
                    container.reviewCoordinator.recordConfirmedTrash(finalConfirmed, skippedCount)
                    mediaViewModel.refreshAll()
                    whatsAppViewModel.refresh()
                    showReviewBin = false
                }
            }
        }
    }

    LaunchedEffect(pendingTrashPlan, currentTrashBatchIdx) {
        val plan = pendingTrashPlan ?: return@LaunchedEffect
        val intent = plan.batchPendingIntents.getOrNull(currentTrashBatchIdx)
        if (intent != null) {
            trashLauncher.launch(IntentSenderRequest.Builder(intent.intentSender).build())
        }
    }

    // Chunked Permanent Trash Cleaner state (Settings -> Clean Trash)
    var pendingCleanTrashPlan by remember { mutableStateOf<CleanTrashPlan?>(null) }
    var currentCleanTrashBatchIdx by remember { mutableIntStateOf(0) }
    var confirmedCleanTrashEntries by remember { mutableStateOf<List<TrashedEntry>>(emptyList()) }

    fun finalizeCleanTrash(confirmedMediaEntries: List<TrashedEntry>, directEntries: List<TrashedEntry>) {
        scope.launch {
            val (deletedCount, freedBytes) = container.reviewCoordinator.finishCleanTrash(
                confirmedMediaStoreEntries = confirmedMediaEntries,
                directEntries = directEntries
            )
            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
            val msg = if (deletedCount > 0) {
                "Trash emptied: $deletedCount ${if (deletedCount == 1) "file" else "files"} • ${FormatUtils.formatBytes(freedBytes)} freed"
            } else {
                "No trashed files were removed"
            }
            snackbarHostState.showSnackbar(msg)
        }
    }

    val cleanTrashLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val plan = pendingCleanTrashPlan ?: return@rememberLauncherForActivityResult
        if (result.resultCode == Activity.RESULT_OK) {
            confirmedCleanTrashEntries = confirmedCleanTrashEntries + plan.mediaStoreBatches[currentCleanTrashBatchIdx]
        }
        val nextIdx = currentCleanTrashBatchIdx + 1
        if (nextIdx < plan.batchPendingIntents.size) {
            currentCleanTrashBatchIdx = nextIdx
        } else {
            val finalMedia = confirmedCleanTrashEntries
            val directEntries = plan.directFileEntries
            pendingCleanTrashPlan = null
            currentCleanTrashBatchIdx = 0
            confirmedCleanTrashEntries = emptyList()
            finalizeCleanTrash(finalMedia, directEntries)
        }
    }

    LaunchedEffect(pendingCleanTrashPlan, currentCleanTrashBatchIdx) {
        val plan = pendingCleanTrashPlan ?: return@LaunchedEffect
        val intent = plan.batchPendingIntents.getOrNull(currentCleanTrashBatchIdx)
        if (intent != null) {
            cleanTrashLauncher.launch(IntentSenderRequest.Builder(intent.intentSender).build())
        }
    }

    LaunchedEffect(settingsUiState.statusMessage) {
        val msg = settingsUiState.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        settingsViewModel.clearStatusMessage()
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        mediaViewModel.onResumePermissionsCheck()
        whatsAppViewModel.onResumePermissionsCheck()
        settingsViewModel.refreshPermissions()
        scope.launch {
            container.reviewCoordinator.refreshStorageOverview()
            container.reminderEngine.evaluateAndNotify(silent = true)
        }
    }

    // Strict System Back Stack:
    // 1. Overlays/Sheets/Modals -> 2. Nested Screens -> 3. Tab Back History -> 4. Exit only on Home (Media root)
    val shouldInterceptBack = settings.onboardingCompleted && (
        sessionRecap != null ||
            showReviewBin ||
            showPermissionsScreen ||
            (currentTab == TopTab.MEDIA && (mediaUiState.activeDeckTarget != null || mediaUiState.comparisonMode != null)) ||
            (currentTab == TopTab.WHATSAPP && (
                whatsAppUiState.isDeckMode ||
                    whatsAppUiState.selectedKeys.isNotEmpty() ||
                    whatsAppUiState.activeAudioItem != null ||
                    whatsAppUiState.selectedCategory != null
                )) ||
            currentTab != TopTab.MEDIA
        )

    BackHandler(enabled = shouldInterceptBack) {
        when {
            sessionRecap != null -> container.reviewCoordinator.dismissSessionRecap()
            showReviewBin -> showReviewBin = false
            showPermissionsScreen -> showPermissionsScreen = false
            currentTab == TopTab.MEDIA && mediaUiState.activeDeckTarget != null -> mediaViewModel.closeDeck()
            currentTab == TopTab.MEDIA && mediaUiState.comparisonMode != null -> mediaViewModel.closeComparison()
            currentTab == TopTab.WHATSAPP && whatsAppUiState.isDeckMode -> whatsAppViewModel.closeSwipeDeck()
            currentTab == TopTab.WHATSAPP && whatsAppUiState.selectedKeys.isNotEmpty() -> whatsAppViewModel.clearSelection()
            currentTab == TopTab.WHATSAPP && whatsAppUiState.activeAudioItem != null -> whatsAppViewModel.stopAudio()
            currentTab == TopTab.WHATSAPP && whatsAppUiState.selectedCategory != null -> whatsAppViewModel.closeCategory()
            currentTab != TopTab.MEDIA -> {
                val prev = tabBackStack.removeLastOrNull() ?: TopTab.MEDIA
                currentTab = prev
            }
        }
    }

    val binCount = binItems.size
    val binBytes = remember(binItems) { binItems.sumOf { it.sizeBytes } }

    CleanDeckTheme(
        themeMode = settings.themeMode,
        amoledBlack = settings.amoledBlack,
        dynamicColor = settings.dynamicColor
    ) {
        if (!settings.onboardingCompleted) {
            Scaffold(
                modifier = Modifier.fillMaxSize()
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    PermissionsScreen(
                        isOnboarding = true,
                        onContinue = {
                            scope.launch {
                                container.settingsRepository.setOnboardingCompleted(true)
                                mediaViewModel.refreshAll()
                                whatsAppViewModel.refresh()
                            }
                        }
                    )
                }
            }
        } else if (showPermissionsScreen) {
            Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    PermissionsScreen(
                        isOnboarding = false,
                        onContinue = { showPermissionsScreen = false },
                        onBack = { showPermissionsScreen = false }
                    )
                }
            }
        } else {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                snackbarHost = { SnackbarHost(snackbarHostState) }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = innerPadding.calculateTopPadding())
                ) {
                    val showReminderBanner = when (currentTab) {
                        TopTab.MEDIA -> mediaUiState.activeDeckTarget == null && mediaUiState.comparisonMode == null
                        TopTab.WHATSAPP -> !whatsAppUiState.isDeckMode && whatsAppUiState.selectedCategory == null
                        TopTab.SETTINGS -> false
                    }

                    Column(modifier = Modifier.fillMaxSize()) {
                        if (showReminderBanner) {
                            ReminderStatusChip(
                                dueStatuses = dueReminderStatuses,
                                onOpenTarget = { scopeTarget ->
                                    val target = if (scopeTarget == CleanupScope.WHATSAPP) {
                                        TopTab.WHATSAPP
                                    } else {
                                        TopTab.MEDIA
                                    }
                                    navigateToTab(target)
                                },
                                onMarkCleaned = { scopeTarget ->
                                    scope.launch { container.reminderEngine.markCleaned(scopeTarget) }
                                }
                            )
                        }

                        AnimatedContent(
                            targetState = currentTab,
                            transitionSpec = {
                                fadeIn(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) togetherWith
                                    fadeOut(animationSpec = spring(stiffness = Spring.StiffnessMedium))
                            },
                            label = "tabTransition",
                            modifier = Modifier.weight(1f)
                        ) { tab ->
                            when (tab) {
                                TopTab.MEDIA -> MediaCleanerScreen(
                                    uiState = mediaUiState,
                                    storageOverview = storageOverview,
                                    binCount = binCount,
                                    binBytes = binBytes,
                                    onOpenReviewBin = { showReviewBin = true },
                                    onRefresh = { mediaViewModel.refreshAll() },
                                    onOpenPermissions = { showPermissionsScreen = true },
                                    onOpenFolder = { folder, month -> mediaViewModel.openFolderDeck(folder, month) },
                                    onOpenBucket = { bucket -> mediaViewModel.openBucketDeck(bucket) },
                                    onOpenComparisonInSwipeDeck = { mode -> mediaViewModel.openComparisonInSwipeDeck(mode) },
                                    onCloseComparison = { mediaViewModel.closeComparison() },
                                    onStageAndKeepGroup = { toDelete, toKeep ->
                                        mediaViewModel.queueMultipleToReviewBin(toDelete)
                                        mediaViewModel.keepMultiple(toKeep)
                                    },
                                    onSortChange = { mediaViewModel.setSortOrder(it) },
                                    onKeep = { mediaViewModel.swipeKeep(it) },
                                    onDelete = { mediaViewModel.swipeDelete(it) },
                                    onUndo = { mediaViewModel.undoLast() },
                                    onCloseDeck = { mediaViewModel.closeDeck() }
                                )

                                TopTab.WHATSAPP -> WhatsAppCleanerScreen(
                                    uiState = whatsAppUiState,
                                    binCount = binCount,
                                    binBytes = binBytes,
                                    onOpenReviewBin = { showReviewBin = true },
                                    onRefresh = { whatsAppViewModel.refresh() },
                                    onOpenPermissions = { showPermissionsScreen = true },
                                    onSelectFlavor = whatsAppViewModel::selectFlavor,
                                    onOpenCategory = whatsAppViewModel::openCategory,
                                    onCloseCategory = whatsAppViewModel::closeCategory,
                                    onFilterChange = whatsAppViewModel::setFilter,
                                    onSortChange = whatsAppViewModel::setSort,
                                    onToggleGridView = whatsAppViewModel::toggleGridView,
                                    onToggleSelection = whatsAppViewModel::toggleSelection,
                                    onSelectAll = whatsAppViewModel::selectAllVisible,
                                    onSelectFlaggedJunk = whatsAppViewModel::selectFlaggedJunk,
                                    onSelectGalleryDuplicates = whatsAppViewModel::selectAllGalleryDuplicates,
                                    onStageAllGalleryDuplicatesAcrossCategories = {
                                        whatsAppViewModel.stageAllGalleryDuplicatesAcrossCategories()
                                        scope.launch {
                                            snackbarHostState.showSnackbar("Gallery duplicates staged in Review Bin")
                                        }
                                    },
                                    onSelectOlder30d = whatsAppViewModel::selectOlderThan30Days,
                                    onClearSelection = whatsAppViewModel::clearSelection,
                                    onUnlockBackup = whatsAppViewModel::unlockBackup,
                                    onAddSelectedToBin = whatsAppViewModel::addSelectedToReviewBin,
                                    onOpenSwipeDeck = whatsAppViewModel::openSwipeDeck,
                                    onCloseSwipeDeck = whatsAppViewModel::closeSwipeDeck,
                                    onSwipeKeep = whatsAppViewModel::swipeKeep,
                                    onSwipeDelete = whatsAppViewModel::swipeDelete,
                                    onUndo = whatsAppViewModel::undoLast,
                                    onPlayAudio = whatsAppViewModel::playAudio,
                                    onStopAudio = whatsAppViewModel::stopAudio,
                                    onManageByChat = whatsAppViewModel::launchWhatsAppManageStorage,
                                    onShowMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                                )

                                TopTab.SETTINGS -> SettingsScreen(
                                    uiState = settingsUiState,
                                    discoveredFolders = mediaUiState.discoveredFolders,
                                    binCount = binCount,
                                    binBytes = binBytes,
                                    onOpenReviewBin = { showReviewBin = true },
                                    onRefreshTrash = settingsViewModel::refreshTrash,
                                    onCleanTrashConfirmed = {
                                        scope.launch {
                                            val plan = container.reviewCoordinator.prepareCleanTrashPlan()
                                            if (plan.batchPendingIntents.isEmpty()) {
                                                finalizeCleanTrash(emptyList(), plan.directFileEntries)
                                            } else {
                                                confirmedCleanTrashEntries = emptyList()
                                                currentCleanTrashBatchIdx = 0
                                                pendingCleanTrashPlan = plan
                                            }
                                        }
                                    },
                                    onRefreshMediaScan = { mediaViewModel.refreshAll() },
                                    onOpenPermissions = { showPermissionsScreen = true },
                                    onThemeModeChange = settingsViewModel::setThemeMode,
                                    onAmoledChange = settingsViewModel::setAmoledBlack,
                                    onDynamicColorChange = settingsViewModel::setDynamicColor,
                                    onInvertSwipeChange = settingsViewModel::setInvertSwipeDirection,
                                    onDeletionModeChange = settingsViewModel::setDeletionMode,
                                    onLargeVideoThresholdChange = settingsViewModel::setLargeVideoThresholdMb,
                                    onBlurSensitivityChange = settingsViewModel::setBlurSensitivity,
                                    onToggleExcludedFolder = settingsViewModel::toggleExcludedFolder,
                                    onClearHashCache = settingsViewModel::clearHashCache,
                                    onResetReviewHistory = settingsViewModel::resetReviewHistory,
                                    onRefreshPermissions = settingsViewModel::refreshPermissions,
                                    onSelectReminderScope = settingsViewModel::selectReminderScope,
                                    onSaveReminderConfig = settingsViewModel::saveReminderConfig,
                                    onMarkReminderCleaned = settingsViewModel::markReminderCleaned,
                                    onSnoozeReminderOneDay = settingsViewModel::snoozeReminderOneDay
                                )
                            }
                        }
                    }

                    // Sleek Floating Bottom Pill Navigation Bar (zero overlap with Review Bin or Deck actions)
                    FloatingNavPill(
                        currentTab = currentTab,
                        onSelectTab = ::navigateToTab,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = 14.dp)
                    )
                }
            }
        }

        if (showReviewBin) {
            ReviewBinBottomSheet(
                items = binItems,
                deletionMode = settings.deletionMode,
                deletionProgress = deletionProgress,
                onRestoreItem = { key ->
                    scope.launch { container.reviewCoordinator.restoreFromBin(key) }
                },
                onClearBin = {
                    scope.launch {
                        container.reviewCoordinator.clearBin()
                        showReviewBin = false
                    }
                },
                onConfirmClean = { selected ->
                    scope.launch {
                        if (settings.deletionMode == DeletionMode.PERMANENT) {
                            container.reviewCoordinator.executePermanentDelete(selected)
                            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                            mediaViewModel.refreshAll()
                            whatsAppViewModel.refresh()
                            showReviewBin = false
                        } else {
                            val plan = container.reviewCoordinator.prepareTrashPlan(selected)
                            if (plan.batchPendingIntents.isEmpty()) {
                                snackbarHostState.showSnackbar(
                                    "Safe Trash requires MediaStore-indexed files on Android 11+. Switch to Permanent Delete in Settings for hidden/database files."
                                )
                            } else {
                                confirmedTrashedItems = emptyList()
                                currentTrashBatchIdx = 0
                                pendingTrashPlan = plan
                            }
                        }
                    }
                },
                onDismiss = { showReviewBin = false }
            )
        }

        sessionRecap?.let { recap ->
            SessionRecapSheet(
                result = recap,
                lifetimeFreedBytes = storageOverview.lifetimeFreedBytes,
                lifetimeFilesDeleted = storageOverview.lifetimeFilesDeleted,
                onDismiss = { container.reviewCoordinator.dismissSessionRecap() }
            )
        }
    }
}
