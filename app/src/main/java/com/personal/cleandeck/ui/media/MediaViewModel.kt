package com.personal.cleandeck.ui.media

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.personal.cleandeck.CleanDeckApp
import com.personal.cleandeck.core.permissions.PermissionManager
import com.personal.cleandeck.core.util.FormatUtils
import com.personal.cleandeck.data.local.AppSettings
import com.personal.cleandeck.data.local.ReviewProgressEntity
import com.personal.cleandeck.data.local.ReviewQueueEntity
import com.personal.cleandeck.data.local.ReviewStatus
import com.personal.cleandeck.data.local.UndoStep
import com.personal.cleandeck.data.scanner.BurstClusterGroup
import com.personal.cleandeck.data.scanner.CrossSourceDuplicatePair
import com.personal.cleandeck.data.scanner.CrossSourceMatchReport
import com.personal.cleandeck.data.scanner.ExactDuplicateGroup
import com.personal.cleandeck.data.scanner.MediaScanner
import com.personal.cleandeck.domain.DeckSortOrder
import com.personal.cleandeck.domain.MediaFolder
import com.personal.cleandeck.domain.MediaItem
import com.personal.cleandeck.domain.MediaType
import com.personal.cleandeck.domain.QuickCleanBucket
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DeckTarget(
    val title: String,
    val folderPath: String? = null,
    val monthKey: String? = null,
    val bucket: QuickCleanBucket = QuickCleanBucket.ALL
)

enum class ComparisonMode {
    EXACT_DUPLICATES,
    NEAR_DUPLICATE_BURSTS
}

data class MediaUiState(
    val isScanning: Boolean = false,
    val isSmartAnalyzing: Boolean = false,
    val smartAnalysisProgress: Float = 0f,
    val hasStorageAccess: Boolean = false,
    val folders: List<MediaFolder> = emptyList(),
    val discoveredFolders: List<Pair<String, String>> = emptyList(),
    val totalMediaCount: Int = 0,
    val totalMediaBytes: Long = 0L,
    val screenshotsCount: Int = 0,
    val recordingsCount: Int = 0,
    val largeVideosCount: Int = 0,
    val blurryDarkCount: Int = 0,
    val exactDupesCount: Int = 0,
    val burstsCount: Int = 0,
    val exactDuplicateGroups: List<ExactDuplicateGroup> = emptyList(),
    val crossSourceDuplicates: List<CrossSourceDuplicatePair> = emptyList(),
    val burstClusters: List<BurstClusterGroup> = emptyList(),
    val comparisonMode: ComparisonMode? = null,
    val activeDeckTarget: DeckTarget? = null,
    val deckItems: List<MediaItem> = emptyList(),
    val sortOrder: DeckSortOrder = DeckSortOrder.NEWEST,
    val undoCount: Int = 0,
    val lastUndoWasKeep: Boolean = false,
    val settings: AppSettings = AppSettings()
)

class MediaViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as CleanDeckApp).container
    private val mediaScanner = container.mediaScanner
    private val smartAnalyzer = container.smartMediaAnalyzer
    private val reviewProgressDao = container.database.reviewProgressDao()
    private val reviewQueueDao = container.database.reviewQueueDao()
    private val settingsRepository = container.settingsRepository
    private val reviewCoordinator = container.reviewCoordinator

    private val isScanning = MutableStateFlow(false)
    private val isSmartAnalyzing = MutableStateFlow(false)
    private val smartAnalysisProgress = MutableStateFlow(0f)
    private val hasStorageAccess = MutableStateFlow(PermissionManager.hasStorageAccess(application))
    private val rawItems = MutableStateFlow<List<MediaItem>>(emptyList())
    private val rawDuplicateGroups = MutableStateFlow<List<ExactDuplicateGroup>>(emptyList())
    private val rawBurstClusters = MutableStateFlow<List<BurstClusterGroup>>(emptyList())
    private val discoveredFolders = MutableStateFlow<List<Pair<String, String>>>(emptyList())
    private val activeDeckTarget = MutableStateFlow<DeckTarget?>(null)
    private val comparisonMode = MutableStateFlow<ComparisonMode?>(null)
    private val sortOrder = MutableStateFlow(DeckSortOrder.NEWEST)

    private var scanJob: Job? = null

    val uiState: StateFlow<MediaUiState> = combine(
        isScanning,
        isSmartAnalyzing,
        smartAnalysisProgress,
        hasStorageAccess,
        rawItems,
        rawDuplicateGroups,
        rawBurstClusters,
        discoveredFolders,
        reviewProgressDao.observeAll(),
        reviewQueueDao.observeAll(),
        activeDeckTarget,
        comparisonMode,
        sortOrder,
        settingsRepository.settingsFlow,
        settingsRepository.undoStackFlow,
        container.crossSourceDuplicateEngine.report,
        container.crossSourceDuplicateEngine.whatsappVisualMedia
    ) { values ->
        val scanning = values[0] as Boolean
        val smartAnalyzing = values[1] as Boolean
        val smartProg = values[2] as Float
        val hasAccess = values[3] as Boolean
        @Suppress("UNCHECKED_CAST")
        val items = values[4] as List<MediaItem>
        @Suppress("UNCHECKED_CAST")
        val dupeGroups = values[5] as List<ExactDuplicateGroup>
        @Suppress("UNCHECKED_CAST")
        val burstClusters = values[6] as List<BurstClusterGroup>
        @Suppress("UNCHECKED_CAST")
        val discovered = values[7] as List<Pair<String, String>>
        @Suppress("UNCHECKED_CAST")
        val progressList = values[8] as List<ReviewProgressEntity>
        @Suppress("UNCHECKED_CAST")
        val queueList = values[9] as List<ReviewQueueEntity>
        val target = values[10] as DeckTarget?
        val compMode = values[11] as ComparisonMode?
        val sort = values[12] as DeckSortOrder
        val settings = values[13] as AppSettings
        @Suppress("UNCHECKED_CAST")
        val undoStack = values[14] as List<UndoStep>
        val crossReport = values[15] as CrossSourceMatchReport
        @Suppress("UNCHECKED_CAST")
        val waVisualItems = values[16] as List<MediaItem>

        val queuedKeys = queueList.map { it.fileKey }.toSet()

        val progressMap = progressList.associateBy { it.fileKey }
        val activeItems = items
            .filter { item ->
                val st = progressMap[item.fileKey]?.status
                st != ReviewStatus.DELETED
            }
            .map { item ->
                val blur = item.blurScore
                val bright = item.brightness
                val flagged = if (item.mediaType == MediaType.IMAGE && blur != null && bright != null) {
                    blur < settings.blurSensitivity.blurThreshold ||
                        bright < settings.blurSensitivity.darkThreshold
                } else {
                    false
                }
                item.copy(isFlaggedBlurOrDark = flagged)
            }

        val activeWaItems = waVisualItems.filter { item ->
            progressMap[item.fileKey]?.status != ReviewStatus.DELETED
        }
        val allSourceItems = (activeItems + activeWaItems).distinctBy { it.fileKey }

        val deviceFolders = mediaScanner.buildFolders(activeItems, progressMap)
        val allMediaFolder = mediaScanner.buildAllMediaFolder(allSourceItems, progressMap)
        val folders = listOfNotNull(allMediaFolder) + deviceFolders

        val largeThresholdBytes = settings.largeVideoThresholdMb.toLong() * 1024L * 1024L
        val unreviewedItems = activeItems.filter { progressMap[it.fileKey] == null }
        val unreviewedAllSourceItems = allSourceItems.filter { progressMap[it.fileKey] == null }
        val unreviewedKeys = unreviewedItems.map { it.fileKey }.toSet()

        val liveDupeGroups = dupeGroups.mapNotNull { group ->
            val remaining = group.items.filter { it.fileKey in unreviewedKeys }
            if (remaining.size > 1) group.copy(items = remaining) else null
        }

        val liveBurstClusters = burstClusters.mapNotNull { cluster ->
            val remaining = cluster.items.filter { it.fileKey in unreviewedKeys }
            if (remaining.size > 1) {
                val sharpest = remaining.maxByOrNull { it.blurScore ?: 0f }?.fileKey ?: cluster.sharpestFileKey
                cluster.copy(items = remaining, sharpestFileKey = sharpest)
            } else null
        }

        val liveCrossSource = crossReport.pairs.filter { pair ->
            pair.whatsappCopy.fileKey !in queuedKeys &&
                progressMap[pair.whatsappCopy.fileKey]?.status != ReviewStatus.DELETED &&
                progressMap[pair.galleryOriginal.fileKey]?.status != ReviewStatus.DELETED
        }

        val screenshotsCount = unreviewedItems.count { MediaScanner.isScreenshot(it) }
        val recordingsCount = unreviewedItems.count { MediaScanner.isScreenRecording(it) }
        val largeVideosCount = unreviewedItems.count {
            it.mediaType == MediaType.VIDEO && it.sizeBytes >= largeThresholdBytes
        }
        val blurryDarkCount = unreviewedItems.count { it.isFlaggedBlurOrDark }
        val exactDupesCount = liveDupeGroups.sumOf { it.items.size } + liveCrossSource.size
        val burstsCount = liveBurstClusters.sumOf { it.items.size }

        val deck = if (target == null) {
            emptyList()
        } else {
            val isAllMediaFolder = target.folderPath == MediaScanner.ALL_MEDIA_FOLDER_PATH
            val sourcePool = if (isAllMediaFolder) unreviewedAllSourceItems else unreviewedItems
            val baseFiltered = sourcePool.filter { item ->
                val matchesFolder = target.folderPath == null ||
                    isAllMediaFolder ||
                    item.folderPath == target.folderPath
                val matchesMonth = target.monthKey == null || item.monthKey == target.monthKey
                val matchesBucket = when (target.bucket) {
                    QuickCleanBucket.ALL -> true
                    QuickCleanBucket.SCREENSHOTS -> MediaScanner.isScreenshot(item)
                    QuickCleanBucket.SCREEN_RECORDINGS -> MediaScanner.isScreenRecording(item)
                    QuickCleanBucket.LARGE_VIDEOS ->
                        item.mediaType == MediaType.VIDEO && item.sizeBytes >= largeThresholdBytes
                    QuickCleanBucket.BLURRY_OR_DARK -> item.isFlaggedBlurOrDark
                    QuickCleanBucket.EXACT_DUPLICATES -> item.duplicateGroupId != null
                    QuickCleanBucket.NEAR_DUPLICATES -> item.burstGroupId != null
                }
                matchesFolder && matchesMonth && matchesBucket
            }
            when (sort) {
                DeckSortOrder.NEWEST -> baseFiltered.sortedByDescending { it.dateModifiedMillis }
                DeckSortOrder.OLDEST -> baseFiltered.sortedBy { it.dateModifiedMillis }
                DeckSortOrder.LARGEST -> baseFiltered.sortedByDescending { it.sizeBytes }
                DeckSortOrder.SMALLEST -> baseFiltered.sortedBy { it.sizeBytes }
            }
        }

        MediaUiState(
            isScanning = scanning,
            isSmartAnalyzing = smartAnalyzing,
            smartAnalysisProgress = smartProg,
            hasStorageAccess = hasAccess,
            folders = folders,
            discoveredFolders = discovered,
            totalMediaCount = activeItems.size,
            totalMediaBytes = activeItems.sumOf { it.sizeBytes },
            screenshotsCount = screenshotsCount,
            recordingsCount = recordingsCount,
            largeVideosCount = largeVideosCount,
            blurryDarkCount = blurryDarkCount,
            exactDupesCount = exactDupesCount,
            burstsCount = burstsCount,
            exactDuplicateGroups = liveDupeGroups,
            crossSourceDuplicates = liveCrossSource,
            burstClusters = liveBurstClusters,
            comparisonMode = compMode,
            activeDeckTarget = target,
            deckItems = deck,
            sortOrder = sort,
            undoCount = undoStack.size,
            lastUndoWasKeep = undoStack.firstOrNull()?.wasQueuedForDelete == false,
            settings = settings
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = MediaUiState()
    )

    init {
        refreshAll()
    }

    fun refreshAll() {
        val granted = PermissionManager.hasStorageAccess(getApplication())
        hasStorageAccess.value = granted
        if (!granted) return

        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            isScanning.value = true
            isSmartAnalyzing.value = false
            smartAnalysisProgress.value = 0f

            val settings = uiState.value.settings
            val snapshot = runCatching {
                mediaScanner.scanDeviceMedia(settings.excludedFolders)
            }.getOrNull()

            isScanning.value = false
            if (snapshot == null) return@launch

            rawItems.value = snapshot.allItems
            discoveredFolders.value = snapshot.discoveredFolderPaths
            reviewCoordinator.refreshStorageOverview()
            container.reminderEngine.updateCachedPendingBytes(
                mediaBytes = snapshot.allItems.sumOf { it.sizeBytes }
            )

            isSmartAnalyzing.value = true
            runCatching {
                val analysis = smartAnalyzer.analyze(
                    items = snapshot.allItems,
                    sensitivity = settings.blurSensitivity
                ) { done, total ->
                    smartAnalysisProgress.value =
                        if (total > 0) (done.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 1f
                }
                rawItems.value = analysis.enrichedItems
                rawDuplicateGroups.value = analysis.exactDuplicates
                rawBurstClusters.value = analysis.burstClusters
                container.crossSourceDuplicateEngine.updateGalleryItems(analysis.enrichedItems)
            }
            isSmartAnalyzing.value = false
        }
    }

    fun onResumePermissionsCheck() {
        val granted = PermissionManager.hasStorageAccess(getApplication())
        val changed = granted != hasStorageAccess.value
        hasStorageAccess.value = granted
        if (granted && (changed || rawItems.value.isEmpty())) {
            refreshAll()
        }
    }

    fun openFolderDeck(folder: MediaFolder, monthKey: String? = null) {
        val title = if (monthKey != null) {
            "${folder.folderName} • ${FormatUtils.formatMonthKey(monthKey)}"
        } else {
            folder.folderName
        }
        comparisonMode.value = null
        activeDeckTarget.value = DeckTarget(
            title = title,
            folderPath = folder.folderPath,
            monthKey = monthKey,
            bucket = QuickCleanBucket.ALL
        )
    }

    fun openBucketDeck(bucket: QuickCleanBucket) {
        when (bucket) {
            QuickCleanBucket.EXACT_DUPLICATES -> {
                activeDeckTarget.value = null
                comparisonMode.value = ComparisonMode.EXACT_DUPLICATES
            }
            QuickCleanBucket.NEAR_DUPLICATES -> {
                activeDeckTarget.value = null
                comparisonMode.value = ComparisonMode.NEAR_DUPLICATE_BURSTS
            }
            else -> {
                comparisonMode.value = null
                activeDeckTarget.value = DeckTarget(
                    title = bucket.label,
                    bucket = bucket
                )
            }
        }
    }

    fun openComparisonInSwipeDeck(mode: ComparisonMode) {
        comparisonMode.value = null
        val bucket = if (mode == ComparisonMode.EXACT_DUPLICATES) {
            QuickCleanBucket.EXACT_DUPLICATES
        } else {
            QuickCleanBucket.NEAR_DUPLICATES
        }
        activeDeckTarget.value = DeckTarget(
            title = bucket.label,
            bucket = bucket
        )
    }

    fun closeComparison() {
        comparisonMode.value = null
    }

    fun closeDeck() {
        activeDeckTarget.value = null
    }

    fun setSortOrder(order: DeckSortOrder) {
        sortOrder.value = order
    }

    fun swipeKeep(item: MediaItem) {
        viewModelScope.launch {
            reviewCoordinator.recordKeep(item)
        }
    }

    fun swipeDelete(item: MediaItem) {
        viewModelScope.launch {
            reviewCoordinator.recordQueueForDelete(item)
        }
    }

    fun queueMultipleToReviewBin(items: List<MediaItem>) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            reviewCoordinator.enqueueMultiple(items)
        }
    }

    fun keepMultiple(items: List<MediaItem>) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            items.forEach { reviewCoordinator.recordKeep(it) }
        }
    }

    fun undoLast() {
        viewModelScope.launch {
            reviewCoordinator.undoLastStep()
        }
    }
}
