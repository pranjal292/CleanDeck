package com.personal.cleandeck.ui.media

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.personal.cleandeck.core.theme.LocalCleanDeckSemanticColors
import com.personal.cleandeck.core.util.FormatUtils
import com.personal.cleandeck.data.scanner.BurstClusterGroup
import com.personal.cleandeck.data.scanner.CrossSourceDuplicatePair
import com.personal.cleandeck.data.scanner.ExactDuplicateGroup
import com.personal.cleandeck.data.scanner.WhatsAppOrigin
import com.personal.cleandeck.domain.MediaItem
import com.personal.cleandeck.ui.components.CleanCard
import com.personal.cleandeck.ui.components.ReviewBinHeaderPill
import com.personal.cleandeck.ui.components.springPressScale
import java.io.File
import kotlin.math.roundToInt

@Composable
fun DuplicatesAndBurstsScreen(
    mode: ComparisonMode,
    exactDuplicates: List<ExactDuplicateGroup>,
    crossSourceDuplicates: List<CrossSourceDuplicatePair>,
    burstClusters: List<BurstClusterGroup>,
    binCount: Int,
    binBytes: Long,
    onOpenReviewBin: () -> Unit,
    onBack: () -> Unit,
    onOpenSwipeDeck: () -> Unit,
    onStageAndKeepGroup: (toDelete: List<MediaItem>, toKeep: List<MediaItem>) -> Unit
) {
    val isBursts = mode == ComparisonMode.NEAR_DUPLICATE_BURSTS
    val semantic = LocalCleanDeckSemanticColors.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(bottom = 84.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalIconButton(
                onClick = onBack,
                modifier = Modifier.springPressScale()
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isBursts) "Near-Duplicate Bursts" else "Duplicates",
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (isBursts) {
                        "${burstClusters.size} burst groups • Sharpest marked"
                    } else {
                        "${crossSourceDuplicates.size} Gallery↔WhatsApp • ${exactDuplicates.size} exact"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isBursts || exactDuplicates.isNotEmpty()) {
                FilledTonalIconButton(
                    onClick = onOpenSwipeDeck,
                    modifier = Modifier.springPressScale()
                ) {
                    Icon(Icons.Rounded.Swipe, contentDescription = "Swipe mode")
                }
            }

            ReviewBinHeaderPill(
                itemCount = binCount,
                totalBytes = binBytes,
                onClick = onOpenReviewBin
            )
        }

        val isEmpty = if (isBursts) {
            burstClusters.isEmpty()
        } else {
            exactDuplicates.isEmpty() && crossSourceDuplicates.isEmpty()
        }

        if (isEmpty) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                CleanCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (isBursts) "No Near-Duplicate Bursts" else "No Duplicates Found",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (isBursts) {
                                "Your camera roll has no burst clusters right now."
                            } else {
                                "No exact duplicates or WhatsApp copies of Gallery originals were detected."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (isBursts) {
                    items(burstClusters, key = { it.clusterId }) { cluster ->
                        BurstComparisonCard(
                            cluster = cluster,
                            onApplySelection = { keepSet ->
                                val toKeep = cluster.items.filter { it.fileKey in keepSet }
                                val toDelete = cluster.items.filterNot { it.fileKey in keepSet }
                                onStageAndKeepGroup(toDelete, toKeep)
                            }
                        )
                    }
                } else {
                    if (crossSourceDuplicates.isNotEmpty()) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Gallery Originals vs WhatsApp Copies",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${crossSourceDuplicates.size} WhatsApp files matched to Gallery originals",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                val totalWaBytes = crossSourceDuplicates.sumOf { it.whatsappCopy.sizeBytes }
                                FilledTonalButton(
                                    onClick = {
                                        onStageAndKeepGroup(
                                            crossSourceDuplicates.map { it.whatsappCopy },
                                            crossSourceDuplicates.map { it.galleryOriginal }.distinctBy { it.fileKey }
                                        )
                                    },
                                    shape = CircleShape,
                                    modifier = Modifier.springPressScale()
                                ) {
                                    Text("Bin All (${FormatUtils.formatBytes(totalWaBytes)})")
                                }
                            }
                        }

                        items(
                            crossSourceDuplicates,
                            key = { "cross_${it.whatsappCopy.fileKey}" }
                        ) { pair ->
                            CrossSourcePairCard(
                                pair = pair,
                                onKeepOriginalAndBinCopy = {
                                    onStageAndKeepGroup(
                                        listOf(pair.whatsappCopy),
                                        listOf(pair.galleryOriginal)
                                    )
                                }
                            )
                        }
                    }

                    if (exactDuplicates.isNotEmpty()) {
                        item {
                            Text(
                                text = "Exact Byte-Identical Duplicates",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        items(exactDuplicates, key = { it.md5 }) { group ->
                            ExactDuplicateCard(
                                group = group,
                                onApplySelection = { keepKey ->
                                    val toKeep = group.items.filter { it.fileKey == keepKey }
                                    val toDelete = group.items.filterNot { it.fileKey == keepKey }
                                    onStageAndKeepGroup(toDelete, toKeep)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CrossSourcePairCard(
    pair: CrossSourceDuplicatePair,
    onKeepOriginalAndBinCopy: () -> Unit
) {
    val semantic = LocalCleanDeckSemanticColors.current
    val gal = pair.galleryOriginal
    val wa = pair.whatsappCopy
    val waSourceLabel = when (pair.whatsappFileItem.origin) {
        WhatsAppOrigin.SENT -> "WhatsApp Sent"
        WhatsAppOrigin.RECEIVED -> "WhatsApp ${pair.whatsappFileItem.category.title}"
        else -> pair.whatsappFileItem.category.title
    }

    CleanCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = semantic.warningContainer,
                    border = BorderStroke(1.dp, semantic.warning.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = pair.reason.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = semantic.onWarningContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = "Save ${FormatUtils.formatBytes(wa.sizeBytes)}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = semantic.delete
                )
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Gallery Original (KEEP)
                CrossSourceSideTile(
                    item = gal,
                    badgeText = "ORIGINAL • KEEP",
                    sourceLabel = gal.folderName,
                    isKeep = true,
                    modifier = Modifier.weight(1f)
                )
                // WhatsApp Copy (BIN)
                CrossSourceSideTile(
                    item = wa,
                    badgeText = "WHATSAPP COPY",
                    sourceLabel = waSourceLabel,
                    isKeep = false,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(12.dp))

            Button(
                onClick = onKeepOriginalAndBinCopy,
                modifier = Modifier
                    .fillMaxWidth()
                    .springPressScale(),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = semantic.delete,
                    contentColor = semantic.onDelete
                )
            ) {
                Icon(Icons.Rounded.DeleteSweep, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Keep Gallery Original, Bin Copy (${FormatUtils.formatBytes(wa.sizeBytes)})")
            }
        }
    }
}

@Composable
private fun CrossSourceSideTile(
    item: MediaItem,
    badgeText: String,
    sourceLabel: String,
    isKeep: Boolean,
    modifier: Modifier = Modifier
) {
    val semantic = LocalCleanDeckSemanticColors.current
    val accent = if (isKeep) semantic.keep else semantic.delete
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .border(
                width = 2.dp,
                color = accent.copy(alpha = 0.7f),
                shape = RoundedCornerShape(16.dp)
            )
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(6.dp)
    ) {
        AsyncImage(
            model = item.contentUri ?: File(item.filePath),
            contentDescription = item.displayName,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(12.dp))
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = badgeText,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Black,
            color = accent,
            maxLines = 1
        )
        Text(
            text = sourceLabel,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        val res = if (item.width > 0 && item.height > 0) "${item.width}×${item.height} • " else ""
        Text(
            text = "$res${FormatUtils.formatBytes(item.sizeBytes)}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun BurstComparisonCard(
    cluster: BurstClusterGroup,
    onApplySelection: (keepKeys: Set<String>) -> Unit
) {
    val semantic = LocalCleanDeckSemanticColors.current
    var keptKeys by remember(cluster.clusterId, cluster.sharpestFileKey) {
        mutableStateOf(setOf(cluster.sharpestFileKey))
    }
    val deleteItems = cluster.items.filterNot { it.fileKey in keptKeys }
    val reclaimBytes = deleteItems.sumOf { it.sizeBytes }

    CleanCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${cluster.items.size} similar shots",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "Tap shots to Keep",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(10.dp))

            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(cluster.items, key = { it.fileKey }) { item ->
                    val isKept = item.fileKey in keptKeys
                    val isSharpest = item.fileKey == cluster.sharpestFileKey
                    val borderCol = if (isKept) semantic.keep else semantic.hairline
                    Column(
                        modifier = Modifier
                            .width(156.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .border(
                                width = if (isKept) 2.5.dp else 1.dp,
                                color = borderCol,
                                shape = RoundedCornerShape(18.dp)
                            )
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable {
                                keptKeys = if (isKept && keptKeys.size > 1) {
                                    keptKeys - item.fileKey
                                } else {
                                    keptKeys + item.fileKey
                                }
                            }
                            .padding(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(12.dp))
                        ) {
                            AsyncImage(
                                model = item.contentUri ?: File(item.filePath),
                                contentDescription = item.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )

                            if (isSharpest) {
                                Surface(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(6.dp),
                                    shape = CircleShape,
                                    color = semantic.keepContainer
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(12.dp), tint = semantic.keep)
                                        Spacer(Modifier.width(3.dp))
                                        Text(
                                            "Sharpest",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = semantic.onKeepContainer
                                        )
                                    }
                                }
                            }

                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = if (isKept) "Keep" else "Stage Delete",
                                tint = if (isKept) semantic.keep else Color.White.copy(alpha = 0.7f),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .size(22.dp)
                            )
                        }

                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (isKept) "KEEP" else "BIN",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Black,
                            color = if (isKept) semantic.keep else semantic.delete
                        )
                        Text(
                            text = "Sharp ${(item.blurScore ?: 0f).roundToInt()} • ${FormatUtils.formatBytes(item.sizeBytes)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (deleteItems.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { onApplySelection(keptKeys) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .springPressScale(),
                    shape = CircleShape
                ) {
                    Icon(Icons.Rounded.DeleteSweep, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Keep ${keptKeys.size}, Bin ${deleteItems.size} (${FormatUtils.formatBytes(reclaimBytes)})")
                }
            }
        }
    }
}

@Composable
private fun ExactDuplicateCard(
    group: ExactDuplicateGroup,
    onApplySelection: (keepKey: String) -> Unit
) {
    val semantic = LocalCleanDeckSemanticColors.current
    var keepKey by remember(group.md5) {
        mutableStateOf(group.items.firstOrNull()?.fileKey.orEmpty())
    }
    val deleteCount = (group.items.size - 1).coerceAtLeast(0)
    val reclaimBytes = group.sizeBytes * deleteCount

    CleanCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = "${group.items.size} identical files • ${FormatUtils.formatBytes(group.sizeBytes)} each",
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                group.items.forEach { item ->
                    val isKept = item.fileKey == keepKey
                    Column(
                        modifier = Modifier
                            .width(136.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .border(
                                width = if (isKept) 2.5.dp else 1.dp,
                                color = if (isKept) semantic.keep else semantic.hairline,
                                shape = RoundedCornerShape(16.dp)
                            )
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable { keepKey = item.fileKey }
                            .padding(6.dp)
                    ) {
                        AsyncImage(
                            model = item.contentUri ?: File(item.filePath),
                            contentDescription = item.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(10.dp))
                        )
                        Spacer(Modifier.height(5.dp))
                        Text(
                            text = if (isKept) "KEEPING" else "DUPLICATE",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Black,
                            color = if (isKept) semantic.keep else semantic.delete
                        )
                        Text(
                            text = item.folderName,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (deleteCount > 0) {
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { onApplySelection(keepKey) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .springPressScale(),
                    shape = CircleShape
                ) {
                    Icon(Icons.Rounded.DeleteSweep, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Keep Selected, Bin $deleteCount (${FormatUtils.formatBytes(reclaimBytes)})")
                }
            }
        }
    }
}
