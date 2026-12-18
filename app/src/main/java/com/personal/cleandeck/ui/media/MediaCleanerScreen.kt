package com.personal.cleandeck.ui.media

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.BurstMode
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.personal.cleandeck.core.theme.LocalCleanDeckSemanticColors
import com.personal.cleandeck.core.util.FormatUtils
import com.personal.cleandeck.domain.DeckSortOrder
import com.personal.cleandeck.domain.MediaFolder
import com.personal.cleandeck.domain.MediaItem
import com.personal.cleandeck.domain.MonthProgress
import com.personal.cleandeck.domain.QuickCleanBucket
import com.personal.cleandeck.domain.StorageOverview
import com.personal.cleandeck.ui.components.AnimatedBytesText
import com.personal.cleandeck.ui.components.CleanCard
import com.personal.cleandeck.ui.components.ReviewBinHeaderPill
import com.personal.cleandeck.ui.components.ShimmerBox
import com.personal.cleandeck.ui.components.springPressScale
import java.io.File

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MediaCleanerScreen(
    uiState: MediaUiState,
    storageOverview: StorageOverview,
    binCount: Int,
    binBytes: Long,
    onOpenReviewBin: () -> Unit,
    onRefresh: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenFolder: (MediaFolder, String?) -> Unit,
    onOpenBucket: (QuickCleanBucket) -> Unit,
    onOpenComparisonInSwipeDeck: (ComparisonMode) -> Unit,
    onCloseComparison: () -> Unit,
    onStageAndKeepGroup: (toDelete: List<MediaItem>, toKeep: List<MediaItem>) -> Unit,
    onSortChange: (DeckSortOrder) -> Unit,
    onKeep: (MediaItem) -> Unit,
    onDelete: (MediaItem) -> Unit,
    onUndo: () -> Unit,
    onCloseDeck: () -> Unit
) {
    val activeTarget = uiState.activeDeckTarget
    if (activeTarget != null) {
        SwipeDeckView(
            title = activeTarget.title,
            items = uiState.deckItems,
            sortOrder = uiState.sortOrder,
            invertSwipeDirection = uiState.settings.invertSwipeDirection,
            undoCount = uiState.undoCount,
            binCount = binCount,
            binBytes = binBytes,
            onOpenReviewBin = onOpenReviewBin,
            onSortChange = onSortChange,
            onKeep = onKeep,
            onDelete = onDelete,
            onUndo = onUndo,
            onClose = onCloseDeck
        )
        return
    }

    val compMode = uiState.comparisonMode
    if (compMode != null) {
        DuplicatesAndBurstsScreen(
            mode = compMode,
            exactDuplicates = uiState.exactDuplicateGroups,
            crossSourceDuplicates = uiState.crossSourceDuplicates,
            burstClusters = uiState.burstClusters,
            binCount = binCount,
            binBytes = binBytes,
            onOpenReviewBin = onOpenReviewBin,
            onBack = onCloseComparison,
            onOpenSwipeDeck = { onOpenComparisonInSwipeDeck(compMode) },
            onStageAndKeepGroup = onStageAndKeepGroup
        )
        return
    }

    val semantic = LocalCleanDeckSemanticColors.current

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
                        text = "Media Cleaner",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Swipe folders or quick-clean buckets",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Rescan media")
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
                CleanCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = semantic.warningContainer,
                    borderColor = semantic.warning.copy(alpha = 0.35f)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            text = "Storage Permission Needed",
                            style = MaterialTheme.typography.titleLarge,
                            color = semantic.onWarningContainer
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Grant All Files Access so CleanDeck can scan device folders and reclaim space.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = semantic.onWarningContainer
                        )
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = onOpenPermissions,
                            shape = CircleShape,
                            modifier = Modifier.springPressScale()
                        ) {
                            Text("Open Permissions Setup")
                        }
                    }
                }
            }
        }

        // Storage & .trashed Hero Card
        item {
            CleanCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Device Free Space",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(2.dp))
                            AnimatedBytesText(
                                bytes = storageOverview.freeBytes,
                                style = MaterialTheme.typography.displayMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "${uiState.totalMediaCount} items indexed (${FormatUtils.formatBytes(uiState.totalMediaBytes)})",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (storageOverview.lifetimeFreedBytes > 0L) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = semantic.keepContainer,
                                border = BorderStroke(1.dp, semantic.keep.copy(alpha = 0.35f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalAlignment = Alignment.End
                                ) {
                                    Text(
                                        text = "Reclaimed",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = semantic.onKeepContainer
                                    )
                                    AnimatedBytesText(
                                        bytes = storageOverview.lifetimeFreedBytes,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = semantic.keep
                                    )
                                }
                            }
                        }
                    }

                    if (storageOverview.trashedBytes > 0L) {
                        Spacer(Modifier.height(12.dp))
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = semantic.warningContainer,
                            border = BorderStroke(1.dp, semantic.warning.copy(alpha = 0.35f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = semantic.warning,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "${FormatUtils.formatBytes(storageOverview.trashedBytes)} in hidden Trash (${storageOverview.trashedCount} files) — clean in Settings",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = semantic.onWarningContainer
                                )
                            }
                        }
                    }

                    if (uiState.isScanning) {
                        Spacer(Modifier.height(14.dp))
                        LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
                    } else if (uiState.isSmartAnalyzing) {
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = "Scanning duplicates, bursts & sharpness…",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                        LinearWavyProgressIndicator(
                            progress = { uiState.smartAnalysisProgress },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        // Quick-Clean Buckets
        item {
            Text(
                text = "Quick-Clean Buckets",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = false,
                    onClick = { onOpenBucket(QuickCleanBucket.EXACT_DUPLICATES) },
                    label = { Text("Duplicates (${uiState.exactDupesCount})") },
                    leadingIcon = { Icon(Icons.Rounded.ContentCopy, null, Modifier.size(18.dp)) }
                )
                FilterChip(
                    selected = false,
                    onClick = { onOpenBucket(QuickCleanBucket.NEAR_DUPLICATES) },
                    label = { Text("Bursts (${uiState.burstsCount})") },
                    leadingIcon = { Icon(Icons.Rounded.BurstMode, null, Modifier.size(18.dp)) }
                )
                FilterChip(
                    selected = false,
                    onClick = { onOpenBucket(QuickCleanBucket.BLURRY_OR_DARK) },
                    label = { Text("Blurry / Dark (${uiState.blurryDarkCount})") },
                    leadingIcon = { Icon(Icons.Rounded.BlurOn, null, Modifier.size(18.dp)) }
                )
                FilterChip(
                    selected = false,
                    onClick = { onOpenBucket(QuickCleanBucket.SCREENSHOTS) },
                    label = { Text("Screenshots (${uiState.screenshotsCount})") },
                    leadingIcon = { Icon(Icons.Rounded.Screenshot, null, Modifier.size(18.dp)) }
                )
                FilterChip(
                    selected = false,
                    onClick = { onOpenBucket(QuickCleanBucket.SCREEN_RECORDINGS) },
                    label = { Text("Recordings (${uiState.recordingsCount})") },
                    leadingIcon = { Icon(Icons.Rounded.Videocam, null, Modifier.size(18.dp)) }
                )
                FilterChip(
                    selected = false,
                    onClick = { onOpenBucket(QuickCleanBucket.LARGE_VIDEOS) },
                    label = { Text("Large Videos ≥${uiState.settings.largeVideoThresholdMb}MB (${uiState.largeVideosCount})") },
                    leadingIcon = { Icon(Icons.Rounded.Movie, null, Modifier.size(18.dp)) }
                )
            }
        }

        // Folders Header
        item {
            Text(
                text = "Device Folders",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        if (uiState.isScanning && uiState.folders.isEmpty()) {
            items(3) {
                ShimmerBox(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(104.dp),
                    cornerRadius = 24.dp
                )
            }
        } else if (uiState.folders.isEmpty() && uiState.hasStorageAccess) {
            item {
                CleanCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhotoLibrary,
                            contentDescription = null,
                            modifier = Modifier.size(40.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "No unexcluded media folders found.",
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
            }
        }

        items(uiState.folders, key = { it.folderPath }) { folder ->
            FolderOverviewCard(
                folder = folder,
                onOpenFolder = { onOpenFolder(folder, null) },
                onOpenMonth = { month -> onOpenFolder(folder, month.monthKey) }
            )
        }
    }
}

@Composable
private fun FolderOverviewCard(
    folder: MediaFolder,
    onOpenFolder: () -> Unit,
    onOpenMonth: (MonthProgress) -> Unit
) {
    val semantic = LocalCleanDeckSemanticColors.current
    CleanCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onOpenFolder
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(62.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center
                ) {
                    val thumb = folder.thumbnailUri ?: folder.thumbnailPath?.let { File(it) }
                    if (thumb != null) {
                        AsyncImage(
                            model = thumb,
                            contentDescription = folder.folderName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(Icons.Rounded.Folder, contentDescription = null)
                    }
                }

                Spacer(Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = folder.folderName,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (folder.folderPath == com.personal.cleandeck.data.scanner.MediaScanner.ALL_MEDIA_FOLDER_PATH) {
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = "All Sources",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = "${folder.unreviewedCount} to review • ${folder.totalCount} total",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    border = BorderStroke(1.dp, semantic.hairline)
                ) {
                    Text(
                        text = FormatUtils.formatBytes(folder.totalBytes),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            if (folder.monthProgress.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(folder.monthProgress, key = { it.monthKey }) { month ->
                        Surface(
                            onClick = { onOpenMonth(month) },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, semantic.hairline)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(
                                    progress = { month.fraction },
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.5.dp,
                                    color = if (month.fraction >= 1f) semantic.keep else MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "${month.displayLabel} — ${month.reviewedCount}/${month.totalCount}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
