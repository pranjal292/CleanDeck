package com.personal.cleandeck.ui.whatsapp

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.GifBox
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.Timelapse
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.personal.cleandeck.core.theme.LocalCleanDeckSemanticColors
import com.personal.cleandeck.core.util.FormatUtils
import com.personal.cleandeck.data.scanner.WhatsAppCategory
import com.personal.cleandeck.data.scanner.WhatsAppCategorySummary
import com.personal.cleandeck.data.scanner.WhatsAppFileItem
import com.personal.cleandeck.data.scanner.WhatsAppFlavor
import com.personal.cleandeck.data.scanner.WhatsAppInstallation
import com.personal.cleandeck.data.scanner.WhatsAppOrigin
import com.personal.cleandeck.domain.DeckSortOrder
import com.personal.cleandeck.domain.MediaItem
import com.personal.cleandeck.ui.components.AnimatedBytesText
import com.personal.cleandeck.ui.components.CleanCard
import com.personal.cleandeck.ui.components.ReviewBinHeaderPill
import com.personal.cleandeck.ui.components.springPressScale
import com.personal.cleandeck.ui.media.SwipeDeckView
import java.io.File

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
fun WhatsAppCleanerScreen(
    uiState: WhatsAppUiState,
    binCount: Int,
    binBytes: Long,
    onOpenReviewBin: () -> Unit,
    onRefresh: () -> Unit,
    onOpenPermissions: () -> Unit,
    onSelectFlavor: (WhatsAppFlavor) -> Unit,
    onOpenCategory: (WhatsAppCategory) -> Unit,
    onCloseCategory: () -> Unit,
    onFilterChange: (WhatsAppFilter) -> Unit,
    onSortChange: (WhatsAppSort) -> Unit,
    onToggleGridView: () -> Unit,
    onToggleSelection: (WhatsAppFileItem) -> Unit,
    onSelectAll: () -> Unit,
    onSelectFlaggedJunk: () -> Unit,
    onSelectGalleryDuplicates: () -> Unit,
    onStageAllGalleryDuplicatesAcrossCategories: () -> Unit,
    onSelectOlder30d: () -> Unit,
    onClearSelection: () -> Unit,
    onUnlockBackup: (String) -> Unit,
    onAddSelectedToBin: () -> Unit,
    onOpenSwipeDeck: () -> Unit,
    onCloseSwipeDeck: () -> Unit,
    onSwipeKeep: (MediaItem) -> Unit,
    onSwipeDelete: (MediaItem) -> Unit,
    onUndo: () -> Unit,
    onPlayAudio: (WhatsAppFileItem) -> Unit,
    onStopAudio: () -> Unit,
    onManageByChat: (WhatsAppFlavor) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val activeCategory = uiState.selectedCategory
    val semantic = LocalCleanDeckSemanticColors.current

    if (uiState.isDeckMode && activeCategory != null) {
        var deckSort by remember { mutableStateOf(DeckSortOrder.LARGEST) }
        val sortedDeck = remember(uiState.deckItems, deckSort) {
            when (deckSort) {
                DeckSortOrder.NEWEST -> uiState.deckItems.sortedByDescending { it.dateModifiedMillis }
                DeckSortOrder.OLDEST -> uiState.deckItems.sortedBy { it.dateModifiedMillis }
                DeckSortOrder.LARGEST -> uiState.deckItems.sortedByDescending { it.sizeBytes }
                DeckSortOrder.SMALLEST -> uiState.deckItems.sortedBy { it.sizeBytes }
            }
        }
        SwipeDeckView(
            title = "${uiState.selectedFlavor.label} • ${activeCategory.title}",
            items = sortedDeck,
            sortOrder = deckSort,
            invertSwipeDirection = uiState.settings.invertSwipeDirection,
            undoCount = uiState.undoCount,
            binCount = binCount,
            binBytes = binBytes,
            onOpenReviewBin = onOpenReviewBin,
            onSortChange = { deckSort = it },
            onKeep = onSwipeKeep,
            onDelete = onSwipeDelete,
            onUndo = onUndo,
            onClose = onCloseSwipeDeck
        )
        return
    }

    if (activeCategory != null) {
        WhatsAppCategoryDetailScreen(
            uiState = uiState,
            category = activeCategory,
            binCount = binCount,
            binBytes = binBytes,
            onOpenReviewBin = onOpenReviewBin,
            onBack = onCloseCategory,
            onFilterChange = onFilterChange,
            onSortChange = onSortChange,
            onToggleGridView = onToggleGridView,
            onToggleSelection = onToggleSelection,
            onSelectAll = onSelectAll,
            onSelectFlaggedJunk = onSelectFlaggedJunk,
            onSelectGalleryDuplicates = onSelectGalleryDuplicates,
            onSelectOlder30d = onSelectOlder30d,
            onClearSelection = onClearSelection,
            onUnlockBackup = onUnlockBackup,
            onAddSelectedToBin = onAddSelectedToBin,
            onOpenSwipeDeck = onOpenSwipeDeck,
            onPlayAudio = onPlayAudio,
            onStopAudio = onStopAudio,
            onShowMessage = onShowMessage
        )
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "WhatsApp Cleaner",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Media, Sent & Gallery dupes, Status & backups",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Rescan WhatsApp")
                    }
                    ReviewBinHeaderPill(
                        itemCount = binCount,
                        totalBytes = binBytes,
                        onClick = onOpenReviewBin
                    )
                }
            }
        }

        if (!uiState.hasStorageAccess) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            text = "All Files Access Needed",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Android requires All Files Access to read WhatsApp folders inside Android/media/.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = onOpenPermissions, shape = CircleShape) {
                            Text("Open Permissions")
                        }
                    }
                }
            }
        }

        if (uiState.installations.size > 1) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    uiState.installations.forEach { inst ->
                        FilterChip(
                            selected = inst.flavor == uiState.selectedFlavor,
                            onClick = { onSelectFlavor(inst.flavor) },
                            label = { Text("${inst.flavor.label} (${FormatUtils.formatBytes(inst.totalBytes)})") }
                        )
                    }
                }
            }
        }

        val activeInstall = uiState.activeInstallation
        if (activeInstall == null) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            text = if (uiState.isScanning) "Scanning WhatsApp storage…" else "No WhatsApp Folder Found",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Checked /Android/media/com.whatsapp/WhatsApp and WhatsApp Business.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (uiState.isScanning) {
                            Spacer(Modifier.height(12.dp))
                            LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        } else {
            item {
                WhatsAppStorageHeaderCard(
                    installation = activeInstall,
                    isScanning = uiState.isScanning,
                    onManageByChat = { onManageByChat(activeInstall.flavor) }
                )
            }

            if (uiState.galleryDuplicatesCount > 0) {
                item {
                    CleanCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = semantic.warningContainer,
                        borderColor = semantic.warning.copy(alpha = 0.4f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${uiState.galleryDuplicatesCount} Copies Already in Gallery",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = semantic.onWarningContainer
                                )
                                Text(
                                    text = "Originals stay safe in Gallery while WhatsApp copies are staged.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = semantic.onWarningContainer.copy(alpha = 0.85f)
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            FilledTonalButton(
                                onClick = onStageAllGalleryDuplicatesAcrossCategories,
                                shape = CircleShape,
                                modifier = Modifier.springPressScale()
                            ) {
                                Text("Bin Copies")
                            }
                        }
                    }
                }
            }

            items(activeInstall.categories.chunked(2)) { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    pair.forEach { summary ->
                        WhatsAppCategoryCard(
                            summary = summary,
                            onClick = { onOpenCategory(summary.category) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (pair.size == 1) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun WhatsAppStorageHeaderCard(
    installation: WhatsAppInstallation,
    isScanning: Boolean,
    onManageByChat: () -> Unit
) {
    val segmentColors = listOf(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.tertiary,
        MaterialTheme.colorScheme.secondary,
        MaterialTheme.colorScheme.error,
        MaterialTheme.colorScheme.primaryContainer
    )
    val nonEmpty = installation.categories.filter { it.totalBytes > 0L }.sortedByDescending { it.totalBytes }
    val total = installation.totalBytes.coerceAtLeast(1L)

    val semantic = LocalCleanDeckSemanticColors.current
    CleanCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column {
                    Text(
                        text = "${installation.flavor.label} Storage",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    AnimatedBytesText(
                        bytes = installation.totalBytes,
                        style = MaterialTheme.typography.displayMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                TooltipBox(
                    positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
                    tooltip = {
                        PlainTooltip {
                            Text("WhatsApp encrypts per-chat mappings locally. Opens WhatsApp storage or App Info.")
                        }
                    },
                    state = rememberTooltipState()
                ) {
                    FilledTonalButton(
                        onClick = onManageByChat,
                        shape = CircleShape
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Manage by Chat")
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "WhatsApp encrypts per-chat mappings locally",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(14.dp))

            // Segmented Storage Bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(16.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                if (nonEmpty.isNotEmpty()) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        nonEmpty.take(5).forEachIndexed { idx, summary ->
                            val weight = (summary.totalBytes.toFloat() / total.toFloat()).coerceAtLeast(0.03f)
                            Box(
                                modifier = Modifier
                                    .weight(weight)
                                    .fillMaxHeight()
                                    .background(segmentColors[idx % segmentColors.size])
                            )
                        }
                    }
                }
            }

            if (nonEmpty.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    nonEmpty.take(4).forEachIndexed { idx, summary ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(segmentColors[idx % segmentColors.size])
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = "${summary.category.title} ${FormatUtils.formatBytes(summary.totalBytes)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (isScanning) {
                Spacer(Modifier.height(12.dp))
                LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun WhatsAppCategoryCard(
    summary: WhatsAppCategorySummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val icon = categoryIcon(summary.category)
    val semantic = LocalCleanDeckSemanticColors.current
    CleanCard(
        modifier = modifier,
        onClick = onClick
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier
                            .padding(10.dp)
                            .size(20.dp)
                    )
                }
                if (summary.junkCount > 0) {
                    Surface(
                        shape = CircleShape,
                        color = semantic.deleteContainer,
                        border = BorderStroke(1.dp, semantic.delete.copy(alpha = 0.3f))
                    ) {
                        Text(
                            text = "${summary.junkCount} junk",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = semantic.onDeleteContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Text(
                text = summary.category.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = FormatUtils.formatBytes(summary.totalBytes),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "${summary.fileCount} files",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun WhatsAppCategoryDetailScreen(
    uiState: WhatsAppUiState,
    category: WhatsAppCategory,
    binCount: Int,
    binBytes: Long,
    onOpenReviewBin: () -> Unit,
    onBack: () -> Unit,
    onFilterChange: (WhatsAppFilter) -> Unit,
    onSortChange: (WhatsAppSort) -> Unit,
    onToggleGridView: () -> Unit,
    onToggleSelection: (WhatsAppFileItem) -> Unit,
    onSelectAll: () -> Unit,
    onSelectFlaggedJunk: () -> Unit,
    onSelectGalleryDuplicates: () -> Unit,
    onSelectOlder30d: () -> Unit,
    onClearSelection: () -> Unit,
    onUnlockBackup: (String) -> Unit,
    onAddSelectedToBin: () -> Unit,
    onOpenSwipeDeck: () -> Unit,
    onPlayAudio: (WhatsAppFileItem) -> Unit,
    onStopAudio: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val semantic = LocalCleanDeckSemanticColors.current
    var showSortMenu by remember { mutableStateOf(false) }
    var previewItem by remember { mutableStateOf<WhatsAppFileItem?>(null) }
    var unlockCandidate by remember { mutableStateOf<WhatsAppFileItem?>(null) }

    BackHandler(enabled = previewItem != null || unlockCandidate != null) {
        if (previewItem != null) {
            previewItem = null
        } else {
            unlockCandidate = null
        }
    }

    val selectedBytes = remember(uiState.selectedKeys, uiState.visibleItems) {
        uiState.visibleItems.filter { it.fileKey in uiState.selectedKeys }.sumOf { it.sizeBytes }
    }

    fun handleItemPreview(item: WhatsAppFileItem) {
        when (item.category) {
            WhatsAppCategory.VOICE_NOTES, WhatsAppCategory.AUDIO -> onPlayAudio(item)
            WhatsAppCategory.DOCUMENTS -> {
                if (!openDocumentWithFileProvider(context, item)) {
                    onShowMessage("No installed app can open ${item.displayName}")
                }
            }
            WhatsAppCategory.DATABASES -> {
                if (item.isLockedBackup && item.fileKey !in uiState.unlockedBackupKeys) {
                    unlockCandidate = item
                } else {
                    onToggleSelection(item)
                }
            }
            else -> previewItem = item
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(bottom = 84.dp)
    ) {
        // Top bar with integrated Review Bin Pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilledTonalIconButton(
                onClick = onBack,
                modifier = Modifier.springPressScale()
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = category.title,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${uiState.visibleItems.size} items • ${FormatUtils.formatBytes(uiState.visibleItems.sumOf { it.sizeBytes })}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (category.isVisualDeckSupported && uiState.visibleItems.isNotEmpty()) {
                IconButton(onClick = onOpenSwipeDeck) {
                    Icon(Icons.Rounded.Swipe, contentDescription = "Swipe Deck Mode")
                }
            }
            IconButton(onClick = onToggleGridView) {
                Icon(
                    imageVector = if (uiState.isGridView) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                    contentDescription = "Toggle Grid/List"
                )
            }
            Box {
                IconButton(onClick = { showSortMenu = true }) {
                    Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = "Sort")
                }
                DropdownMenu(
                    expanded = showSortMenu,
                    onDismissRequest = { showSortMenu = false }
                ) {
                    WhatsAppSort.entries.forEach { sortOption ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    sortOption.label,
                                    fontWeight = if (uiState.sort == sortOption) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            onClick = {
                                showSortMenu = false
                                onSortChange(sortOption)
                            }
                        )
                    }
                }
            }

            ReviewBinHeaderPill(
                itemCount = binCount,
                totalBytes = binBytes,
                onClick = onOpenReviewBin
            )
        }

        // Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            WhatsAppFilter.entries.forEach { f ->
                FilterChip(
                    selected = uiState.filter == f,
                    onClick = { onFilterChange(f) },
                    label = { Text(f.label) }
                )
            }
        }

        // Selection Helper Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = false,
                onClick = onSelectAll,
                label = { Text("Select All") }
            )
            FilterChip(
                selected = false,
                onClick = onSelectFlaggedJunk,
                label = { Text("Flagged Junk") }
            )
            if (uiState.visibleItems.any { it.isGalleryDuplicate }) {
                FilterChip(
                    selected = false,
                    onClick = onSelectGalleryDuplicates,
                    label = { Text("Select Gallery Dupes") }
                )
            }
            FilterChip(
                selected = false,
                onClick = onSelectOlder30d,
                label = { Text("Older 30d") }
            )
            if (uiState.selectedKeys.isNotEmpty()) {
                FilterChip(
                    selected = true,
                    onClick = onClearSelection,
                    label = { Text("Clear (${uiState.selectedKeys.size})") }
                )
            }
        }

        // Inline Audio Waveform Player
        uiState.activeAudioItem?.let { audioItem ->
            InlineAudioWaveformPlayer(
                item = audioItem,
                onClose = onStopAudio,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }

        if (uiState.visibleItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No files in this filter.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else if (uiState.isGridView && category.isVisualDeckSupported) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 112.dp),
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(uiState.visibleItems, key = { it.fileKey }) { item ->
                    val isSelected = item.fileKey in uiState.selectedKeys
                    WhatsAppGridCell(
                        item = item,
                        isSelected = isSelected,
                        onToggleSelect = { onToggleSelection(item) },
                        onPreview = { handleItemPreview(item) }
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(uiState.visibleItems, key = { it.fileKey }) { item ->
                    val isSelected = item.fileKey in uiState.selectedKeys
                    val isUnlocked = item.fileKey in uiState.unlockedBackupKeys
                    WhatsAppListRow(
                        item = item,
                        isSelected = isSelected,
                        isUnlockedBackup = isUnlocked,
                        onToggleSelect = {
                            if (item.isLockedBackup && !isUnlocked) {
                                unlockCandidate = item
                            } else {
                                onToggleSelection(item)
                            }
                        },
                        onPreview = { handleItemPreview(item) }
                    )
                }
            }
        }

        // Properly weighted bottom action bar inside Column (zero overlap with content or nav pill)
        if (uiState.selectedKeys.isNotEmpty()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                color = Color.Transparent
            ) {
                Button(
                    onClick = onAddSelectedToBin,
                    modifier = Modifier
                        .fillMaxWidth()
                        .springPressScale(),
                    shape = CircleShape,
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = semantic.delete,
                        contentColor = semantic.onDelete
                    )
                ) {
                    Icon(Icons.Rounded.DeleteSweep, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Add ${uiState.selectedKeys.size} to Review Bin (${FormatUtils.formatBytes(selectedBytes)})",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    previewItem?.let { item ->
        VisualPreviewDialog(item = item, onDismiss = { previewItem = null })
    }

    UnlockLatestBackupDialogs(
        item = unlockCandidate,
        onDismiss = { unlockCandidate = null },
        onConfirmUnlock = { item ->
            unlockCandidate = null
            onUnlockBackup(item.fileKey)
        }
    )
}

@Composable
private fun WhatsAppGridCell(
    item: WhatsAppFileItem,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onPreview: () -> Unit
) {
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(16.dp))
            .border(
                width = if (isSelected) 3.dp else 0.dp,
                color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                shape = RoundedCornerShape(16.dp)
            )
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(onClick = onPreview)
    ) {
        AsyncImage(
            model = File(item.filePath),
            contentDescription = item.displayName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        if (item.extension in setOf("mp4", "3gp", "mkv", "webm", "mov")) {
            Icon(
                imageVector = Icons.Rounded.PlayCircleOutline,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(30.dp)
            )
        }

        // Top-left selection toggle
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(6.dp)
                .clip(CircleShape)
                .background(
                    if (isSelected) MaterialTheme.colorScheme.primary
                    else Color.Black.copy(alpha = 0.45f)
                )
                .clickable(onClick = onToggleSelect)
                .padding(4.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = "Select",
                tint = if (isSelected) MaterialTheme.colorScheme.onPrimary else Color.White.copy(alpha = 0.85f),
                modifier = Modifier.size(18.dp)
            )
        }

        // Bottom badges (size + dupe / in gallery)
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.62f))
                .padding(horizontal = 6.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = FormatUtils.formatBytes(item.sizeBytes),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                maxLines = 1
            )
            if (item.isGalleryDuplicate) {
                Text(
                    text = "IN GALLERY",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Black,
                    color = Color(0xFFFFD180)
                )
            } else if (item.isSentDuplicate) {
                Text(
                    text = "DUPE",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Black,
                    color = Color(0xFFFF8A9B)
                )
            }
        }
    }
}

@Composable
private fun WhatsAppListRow(
    item: WhatsAppFileItem,
    isSelected: Boolean,
    isUnlockedBackup: Boolean,
    onToggleSelect: () -> Unit,
    onPreview: () -> Unit
) {
    val locked = item.isLockedBackup && !isUnlockedBackup
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onPreview),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (locked) {
                IconButton(onClick = onToggleSelect) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "Latest backup locked",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            } else {
                Checkbox(checked = isSelected, onCheckedChange = { onToggleSelect() })
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.size(46.dp)
            ) {
                if (item.category.isVisualDeckSupported) {
                    AsyncImage(
                        model = File(item.filePath),
                        contentDescription = item.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (item.isLockedBackup && isUnlockedBackup) Icons.Rounded.LockOpen else categoryIcon(item.category),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val originTag = when {
                    locked -> "Latest Backup (Locked)"
                    item.isLockedBackup -> "Latest Backup (Unlocked)"
                    item.isGalleryDuplicate -> "In Gallery (${item.galleryOriginalFolder ?: "Original"})"
                    item.isSentDuplicate -> "Sent Duplicate"
                    item.origin == WhatsAppOrigin.SENT -> "Sent"
                    item.origin == WhatsAppOrigin.STATUS -> "Status"
                    item.origin == WhatsAppOrigin.BACKUP -> "Old Backup"
                    else -> "Received"
                }
                Text(
                    text = "${FormatUtils.formatBytes(item.sizeBytes)} • $originTag • ${FormatUtils.formatDateShort(item.lastModifiedMillis)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = when {
                        item.isGalleryDuplicate -> LocalCleanDeckSemanticColors.current.warning
                        item.isSentDuplicate -> LocalCleanDeckSemanticColors.current.delete
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun categoryIcon(category: WhatsAppCategory): ImageVector = when (category) {
    WhatsAppCategory.IMAGES -> Icons.Rounded.Image
    WhatsAppCategory.VIDEOS -> Icons.Rounded.VideoLibrary
    WhatsAppCategory.STICKERS -> Icons.Rounded.EmojiEmotions
    WhatsAppCategory.VOICE_NOTES -> Icons.Rounded.Mic
    WhatsAppCategory.AUDIO -> Icons.Rounded.Audiotrack
    WhatsAppCategory.DOCUMENTS -> Icons.Rounded.Description
    WhatsAppCategory.GIFS -> Icons.Rounded.GifBox
    WhatsAppCategory.STATUSES -> Icons.Rounded.Timelapse
    WhatsAppCategory.DATABASES -> Icons.Rounded.Storage
}
