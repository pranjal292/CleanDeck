package com.personal.cleandeck.ui.whatsapp

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.personal.cleandeck.CleanDeckApp
import com.personal.cleandeck.core.permissions.PermissionManager
import com.personal.cleandeck.data.local.AppSettings
import com.personal.cleandeck.data.local.ReviewProgressEntity
import com.personal.cleandeck.data.local.ReviewQueueEntity
import com.personal.cleandeck.data.local.ReviewStatus
import com.personal.cleandeck.data.local.UndoStep
import com.personal.cleandeck.data.scanner.CrossSourceMatchReport
import com.personal.cleandeck.data.scanner.WhatsAppCategory
import com.personal.cleandeck.data.scanner.WhatsAppFileItem
import com.personal.cleandeck.data.scanner.WhatsAppFlavor
import com.personal.cleandeck.data.scanner.WhatsAppInstallation
import com.personal.cleandeck.data.scanner.WhatsAppOrigin
import com.personal.cleandeck.domain.MediaItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class WhatsAppFilter(val label: String) {
    ALL("All"),
    RECEIVED("Received"),
    SENT("Sent"),
    DUPLICATES("Duplicates"),
    DATE_CLUSTERS("Date Clusters")
}

enum class WhatsAppSort(val label: String) {
    SIZE("Size"),
    DATE("Date"),
    NAME("Name")
}

data class WhatsAppUiState(
    val isScanning: Boolean = false,
    val hasStorageAccess: Boolean = false,
    val installations: List<WhatsAppInstallation> = emptyList(),
    val selectedFlavor: WhatsAppFlavor = WhatsAppFlavor.STANDARD,
    val selectedCategory: WhatsAppCategory? = null,
    val filter: WhatsAppFilter = WhatsAppFilter.ALL,
    val sort: WhatsAppSort = WhatsAppSort.SIZE,
    val isGridView: Boolean = true,
    val selectedKeys: Set<String> = emptySet(),
    val unlockedBackupKeys: Set<String> = emptySet(),
    val isDeckMode: Boolean = false,
    val visibleItems: List<WhatsAppFileItem> = emptyList(),
    val deckItems: List<MediaItem> = emptyList(),
    val galleryDuplicatesCount: Int = 0,
    val undoCount: Int = 0,
    val settings: AppSettings = AppSettings(),
    val activeAudioItem: WhatsAppFileItem? = null
) {
    val activeInstallation: WhatsAppInstallation?
        get() = installations.firstOrNull { it.flavor == selectedFlavor } ?: installations.firstOrNull()
}

class WhatsAppViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as CleanDeckApp).container
    private val whatsAppScanner = container.whatsAppScanner
    private val reviewProgressDao = container.database.reviewProgressDao()
    private val reviewQueueDao = container.database.reviewQueueDao()
    private val settingsRepository = container.settingsRepository
    private val reviewCoordinator = container.reviewCoordinator

    private val isScanning = MutableStateFlow(false)
    private val hasStorageAccess = MutableStateFlow(PermissionManager.hasStorageAccess(application))
    private val rawInstallations = MutableStateFlow<List<WhatsAppInstallation>>(emptyList())
    private val selectedFlavor = MutableStateFlow(WhatsAppFlavor.STANDARD)
    private val selectedCategory = MutableStateFlow<WhatsAppCategory?>(null)
    private val filter = MutableStateFlow(WhatsAppFilter.ALL)
    private val sort = MutableStateFlow(WhatsAppSort.SIZE)
    private val isGridView = MutableStateFlow(true)
    private val selectedKeys = MutableStateFlow<Set<String>>(emptySet())
    private val unlockedBackupKeys = MutableStateFlow<Set<String>>(emptySet())
    private val isDeckMode = MutableStateFlow(false)
    private val activeAudioItem = MutableStateFlow<WhatsAppFileItem?>(null)

    val uiState: StateFlow<WhatsAppUiState> = combine(
        isScanning,
        hasStorageAccess,
        rawInstallations,
        selectedFlavor,
        selectedCategory,
        filter,
        sort,
        isGridView,
        selectedKeys,
        unlockedBackupKeys,
        isDeckMode,
        activeAudioItem,
        reviewProgressDao.observeAll(),
        reviewQueueDao.observeAll(),
        settingsRepository.settingsFlow,
        settingsRepository.undoStackFlow,
        container.crossSourceDuplicateEngine.report
    ) { values ->
        val scanning = values[0] as Boolean
        val hasAccess = values[1] as Boolean
        @Suppress("UNCHECKED_CAST")
        val installs = values[2] as List<WhatsAppInstallation>
        val flavor = values[3] as WhatsAppFlavor
        val category = values[4] as WhatsAppCategory?
        val activeFilter = values[5] as WhatsAppFilter
        val activeSort = values[6] as WhatsAppSort
        val grid = values[7] as Boolean
        @Suppress("UNCHECKED_CAST")
        val selected = values[8] as Set<String>
        @Suppress("UNCHECKED_CAST")
        val unlocked = values[9] as Set<String>
        val deckMode = values[10] as Boolean
        val audioItem = values[11] as WhatsAppFileItem?
        @Suppress("UNCHECKED_CAST")
        val progress = values[12] as List<ReviewProgressEntity>
        @Suppress("UNCHECKED_CAST")
        val queue = values[13] as List<ReviewQueueEntity>
        val settings = values[14] as AppSettings
        @Suppress("UNCHECKED_CAST")
        val undoStack = values[15] as List<UndoStep>
        val crossReport = values[16] as CrossSourceMatchReport

        val hiddenKeys = buildSet {
            queue.forEach { add(it.fileKey) }
            progress.filter { it.status == ReviewStatus.DELETED }.forEach { add(it.fileKey) }
        }
        val keptKeys = progress.filter { it.status == ReviewStatus.KEPT }.map { it.fileKey }.toSet()

        // Filter out already queued/deleted files and apply cross-source Gallery duplicate flags
        val liveInstalls = installs.map { inst ->
            val filteredMap = inst.filesByCategory.mapValues { (_, list) ->
                list.filterNot { it.fileKey in hiddenKeys }
                    .map { item ->
                        val cross = crossReport.matchesByWhatsappKey[item.fileKey]
                        if (cross != null) {
                            item.copy(
                                isGalleryDuplicate = true,
                                galleryOriginalName = cross.galleryOriginal.displayName,
                                galleryOriginalFolder = cross.galleryOriginal.folderName,
                                crossSourceMatchLabel = cross.reason.label
                            )
                        } else {
                            item
                        }
                    }
            }
            val summaries = inst.categories.map { summary ->
                val list = filteredMap[summary.category].orEmpty()
                val junk = list.filter {
                    it.isSentDuplicate ||
                        it.isGalleryDuplicate ||
                        (summary.category == WhatsAppCategory.DATABASES && !it.isLockedBackup)
                }
                summary.copy(
                    fileCount = list.size,
                    totalBytes = list.sumOf { it.sizeBytes },
                    junkCount = junk.size,
                    junkBytes = junk.sumOf { it.sizeBytes }
                )
            }
            inst.copy(
                totalBytes = summaries.sumOf { it.totalBytes },
                categories = summaries,
                filesByCategory = filteredMap
            )
        }

        val activeInstall = liveInstalls.firstOrNull { it.flavor == flavor } ?: liveInstalls.firstOrNull()
        val rawCategoryList = if (category != null) {
            activeInstall?.filesByCategory?.get(category).orEmpty()
        } else {
            emptyList()
        }

        val filteredList = when (activeFilter) {
            WhatsAppFilter.ALL -> rawCategoryList
            WhatsAppFilter.RECEIVED -> rawCategoryList.filter { it.origin == WhatsAppOrigin.RECEIVED }
            WhatsAppFilter.SENT -> rawCategoryList.filter { it.origin == WhatsAppOrigin.SENT }
            WhatsAppFilter.DUPLICATES -> rawCategoryList.filter { it.isSentDuplicate || it.isGalleryDuplicate }
            WhatsAppFilter.DATE_CLUSTERS -> rawCategoryList.filter { it.clusterId != null }
        }

        val sortedList = when (activeSort) {
            WhatsAppSort.SIZE -> filteredList.sortedByDescending { it.sizeBytes }
            WhatsAppSort.DATE -> filteredList.sortedByDescending { it.lastModifiedMillis }
            WhatsAppSort.NAME -> filteredList.sortedBy { it.displayName.lowercase() }
        }

        val deckMedia = if (deckMode && category != null && category.isVisualDeckSupported) {
            sortedList
                .filterNot { it.fileKey in keptKeys }
                .map { it.toMediaItem() }
        } else {
            emptyList()
        }

        val galleryDupesCount = activeInstall?.filesByCategory?.values
            ?.flatten()
            ?.count { it.isGalleryDuplicate } ?: 0

        WhatsAppUiState(
            isScanning = scanning,
            hasStorageAccess = hasAccess,
            installations = liveInstalls,
            selectedFlavor = activeInstall?.flavor ?: flavor,
            selectedCategory = category,
            filter = activeFilter,
            sort = activeSort,
            isGridView = grid,
            selectedKeys = selected,
            unlockedBackupKeys = unlocked,
            isDeckMode = deckMode,
            visibleItems = sortedList,
            deckItems = deckMedia,
            galleryDuplicatesCount = galleryDupesCount,
            undoCount = undoStack.size,
            settings = settings,
            activeAudioItem = audioItem
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = WhatsAppUiState()
    )

    init {
        refresh()
    }

    fun refresh() {
        val granted = PermissionManager.hasStorageAccess(getApplication())
        hasStorageAccess.value = granted
        if (!granted) return

        viewModelScope.launch {
            isScanning.value = true
            runCatching {
                val scanned = whatsAppScanner.scanInstallations()
                rawInstallations.value = scanned
                container.reminderEngine.updateCachedPendingBytes(
                    whatsAppBytes = scanned.sumOf { it.totalBytes }
                )
                container.crossSourceDuplicateEngine.updateWhatsAppInstallations(scanned)
            }
            isScanning.value = false
        }
    }

    fun onResumePermissionsCheck() {
        val granted = PermissionManager.hasStorageAccess(getApplication())
        val changed = granted != hasStorageAccess.value
        hasStorageAccess.value = granted
        if (granted && (changed || rawInstallations.value.isEmpty())) {
            refresh()
        }
    }

    fun selectFlavor(flavor: WhatsAppFlavor) {
        selectedFlavor.value = flavor
        selectedCategory.value = null
        selectedKeys.value = emptySet()
        isDeckMode.value = false
    }

    fun openCategory(category: WhatsAppCategory) {
        selectedCategory.value = category
        selectedKeys.value = emptySet()
        filter.value = WhatsAppFilter.ALL
        isDeckMode.value = false
        isGridView.value = category.isVisualDeckSupported
    }

    fun closeCategory() {
        selectedCategory.value = null
        selectedKeys.value = emptySet()
        isDeckMode.value = false
        activeAudioItem.value = null
    }

    fun setFilter(newFilter: WhatsAppFilter) {
        filter.value = newFilter
        selectedKeys.value = emptySet()
    }

    fun setSort(newSort: WhatsAppSort) {
        sort.value = newSort
    }

    fun toggleGridView() {
        isGridView.value = !isGridView.value
    }

    fun toggleSelection(item: WhatsAppFileItem) {
        if (item.isLockedBackup && item.fileKey !in unlockedBackupKeys.value) return
        val current = selectedKeys.value
        selectedKeys.value = if (item.fileKey in current) current - item.fileKey else current + item.fileKey
    }

    fun selectAllVisible() {
        val unlocked = unlockedBackupKeys.value
        selectedKeys.value = uiState.value.visibleItems
            .filter { !it.isLockedBackup || it.fileKey in unlocked }
            .map { it.fileKey }
            .toSet()
    }

    fun clearSelection() {
        selectedKeys.value = emptySet()
    }

    fun selectFlaggedJunk() {
        val unlocked = unlockedBackupKeys.value
        selectedKeys.value = uiState.value.visibleItems
            .filter {
                (!it.isLockedBackup || it.fileKey in unlocked) &&
                    (it.isSentDuplicate || it.isGalleryDuplicate || (it.category == WhatsAppCategory.DATABASES && !it.isLockedBackup))
            }
            .map { it.fileKey }
            .toSet()
    }

    fun selectAllGalleryDuplicates() {
        selectedKeys.value = uiState.value.visibleItems
            .filter { it.isGalleryDuplicate }
            .map { it.fileKey }
            .toSet()
    }

    fun stageAllGalleryDuplicatesAcrossCategories() {
        val allGalleryDupes = uiState.value.activeInstallation
            ?.filesByCategory?.values
            ?.flatten()
            ?.filter { it.isGalleryDuplicate }
            ?.map { it.toMediaItem() }
            .orEmpty()
        if (allGalleryDupes.isEmpty()) return
        viewModelScope.launch {
            reviewCoordinator.enqueueMultiple(allGalleryDupes)
        }
    }

    fun selectOlderThan30Days() {
        val cutoff = System.currentTimeMillis() - (30L * 24L * 60L * 60L * 1000L)
        val unlocked = unlockedBackupKeys.value
        selectedKeys.value = uiState.value.visibleItems
            .filter { (!it.isLockedBackup || it.fileKey in unlocked) && it.lastModifiedMillis < cutoff }
            .map { it.fileKey }
            .toSet()
    }

    fun unlockBackup(fileKey: String) {
        unlockedBackupKeys.value = unlockedBackupKeys.value + fileKey
        selectedKeys.value = selectedKeys.value + fileKey
    }

    fun addSelectedToReviewBin() {
        val keys = selectedKeys.value
        if (keys.isEmpty()) return
        val items = uiState.value.visibleItems
            .filter { it.fileKey in keys }
            .map { it.toMediaItem() }
        viewModelScope.launch {
            reviewCoordinator.enqueueMultiple(items)
            selectedKeys.value = emptySet()
        }
    }

    fun openSwipeDeck() {
        isDeckMode.value = true
    }

    fun closeSwipeDeck() {
        isDeckMode.value = false
    }

    fun swipeKeep(item: MediaItem) {
        viewModelScope.launch { reviewCoordinator.recordKeep(item) }
    }

    fun swipeDelete(item: MediaItem) {
        viewModelScope.launch { reviewCoordinator.recordQueueForDelete(item) }
    }

    fun undoLast() {
        viewModelScope.launch { reviewCoordinator.undoLastStep() }
    }

    fun playAudio(item: WhatsAppFileItem) {
        activeAudioItem.value = item
    }

    fun stopAudio() {
        activeAudioItem.value = null
    }

    fun launchWhatsAppManageStorage(flavor: WhatsAppFlavor) {
        val ctx = getApplication<Application>()
        val pkg = flavor.packageName
        val candidateActivities = listOf(
            "com.whatsapp.settings.SettingsDataUsageActivity",
            "com.whatsapp.storage.StorageUsageActivity",
            "com.whatsapp.Main"
        )
        for (cls in candidateActivities) {
            val intent = Intent().apply {
                setClassName(pkg, cls)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val launched = runCatching {
                ctx.startActivity(intent)
                true
            }.getOrDefault(false)
            if (launched) return
        }
        val launchIntent = ctx.packageManager.getLaunchIntentForPackage(pkg)
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val ok = runCatching {
                ctx.startActivity(launchIntent)
                true
            }.getOrDefault(false)
            if (ok) return
        }
        runCatching {
            val appInfo = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:$pkg")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(appInfo)
        }
    }
}
