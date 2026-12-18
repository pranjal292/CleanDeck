package com.personal.cleandeck.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.personal.cleandeck.core.util.FormatUtils
import com.personal.cleandeck.data.local.CleanSource
import com.personal.cleandeck.data.local.DeletionMode
import com.personal.cleandeck.domain.MediaType
import com.personal.cleandeck.domain.ReviewBinItem
import java.io.File

enum class BinSourceFilter(val label: String) {
    ALL("All"),
    MEDIA("Media"),
    WHATSAPP("WhatsApp")
}

@Composable
fun ReviewBinFloatingBadge(
    itemCount: Int,
    totalBytes: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = itemCount > 0,
        modifier = modifier,
        enter = scaleIn(animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + fadeIn(),
        exit = scaleOut() + fadeOut()
    ) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
            shadowElevation = 8.dp,
            tonalElevation = 6.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteSweep,
                    contentDescription = "Review Bin",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "$itemCount ${if (itemCount == 1) "item" else "items"} • ${FormatUtils.formatBytes(totalBytes)}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ReviewBinBottomSheet(
    items: List<ReviewBinItem>,
    deletionMode: DeletionMode,
    deletionProgress: Pair<Int, Int>?,
    onRestoreItem: (String) -> Unit,
    onClearBin: () -> Unit,
    onConfirmClean: (List<ReviewBinItem>) -> Unit,
    onDismiss: () -> Unit
) {
    var sourceFilter by remember { mutableStateOf(BinSourceFilter.ALL) }
    var deselectedKeys by remember { mutableStateOf(emptySet<String>()) }

    val filteredItems = remember(items, sourceFilter) {
        when (sourceFilter) {
            BinSourceFilter.ALL -> items
            BinSourceFilter.MEDIA -> items.filter { it.source == CleanSource.MEDIA }
            BinSourceFilter.WHATSAPP -> items.filter { it.source == CleanSource.WHATSAPP }
        }
    }

    val selectedToClean = remember(filteredItems, deselectedKeys) {
        filteredItems.filterNot { it.fileKey in deselectedKeys }
    }
    val selectedBytes = remember(selectedToClean) {
        selectedToClean.sumOf { it.sizeBytes }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Review Bin",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (deletionMode == DeletionMode.TRASH) {
                            "Safe Trash mode (30-day recovery)"
                        } else {
                            "Permanent Delete mode (instant free space)"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (items.isNotEmpty() && deletionProgress == null) {
                    TextButton(onClick = onClearBin) {
                        Text("Restore All")
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BinSourceFilter.entries.forEach { filter ->
                    val count = when (filter) {
                        BinSourceFilter.ALL -> items.size
                        BinSourceFilter.MEDIA -> items.count { it.source == CleanSource.MEDIA }
                        BinSourceFilter.WHATSAPP -> items.count { it.source == CleanSource.WHATSAPP }
                    }
                    FilterChip(
                        selected = sourceFilter == filter,
                        onClick = { sourceFilter = filter },
                        label = { Text("${filter.label} ($count)") }
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            if (deletionProgress != null) {
                val (done, total) = deletionProgress
                val fraction = if (total > 0) done.toFloat() / total.toFloat() else 0f
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Cleaning $done of $total files…",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(Modifier.height(10.dp))
                        LinearWavyProgressIndicator(
                            progress = { fraction },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            if (filteredItems.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No files staged in this filter.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    items(filteredItems, key = { it.fileKey }) { item ->
                        val isChecked = item.fileKey !in deselectedKeys
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        deselectedKeys = if (isChecked) {
                                            deselectedKeys + item.fileKey
                                        } else {
                                            deselectedKeys - item.fileKey
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = { checked ->
                                        deselectedKeys = if (checked) {
                                            deselectedKeys - item.fileKey
                                        } else {
                                            deselectedKeys + item.fileKey
                                        }
                                    }
                                )
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                                    contentAlignment = Alignment.Center
                                ) {
                                    AsyncImage(
                                        model = File(item.filePath),
                                        contentDescription = item.displayName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.size(48.dp)
                                    )
                                    if (item.mediaType == MediaType.VIDEO) {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayCircleOutline,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(20.dp)
                                        )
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
                                    Text(
                                        text = "${item.source.name.lowercase().replaceFirstChar { it.uppercase() }} • ${FormatUtils.formatBytes(item.sizeBytes)}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { onRestoreItem(item.fileKey) }) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Undo,
                                        contentDescription = "Restore item"
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    shape = CircleShape
                ) {
                    Text("Keep Reviewing")
                }
                Button(
                    onClick = { onConfirmClean(selectedToClean) },
                    enabled = selectedToClean.isNotEmpty() && deletionProgress == null,
                    modifier = Modifier.weight(1.4f),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Icon(
                        imageVector = if (deletionMode == DeletionMode.TRASH) {
                            Icons.Rounded.RestoreFromTrash
                        } else {
                            Icons.Rounded.DeleteSweep
                        },
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Clean ${FormatUtils.formatBytes(selectedBytes)}",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
