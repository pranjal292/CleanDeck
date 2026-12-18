package com.personal.cleandeck.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cached
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.personal.cleandeck.BuildConfig
import com.personal.cleandeck.core.theme.LocalCleanDeckSemanticColors
import com.personal.cleandeck.core.util.FormatUtils
import com.personal.cleandeck.data.local.BlurSensitivity
import com.personal.cleandeck.data.local.CleanupScope
import com.personal.cleandeck.data.local.DeletionMode
import com.personal.cleandeck.data.local.ReminderFrequency
import com.personal.cleandeck.data.local.ThemeMode
import com.personal.cleandeck.ui.components.AnimatedBytesText
import com.personal.cleandeck.ui.components.CleanCard
import com.personal.cleandeck.ui.components.ReviewBinHeaderPill
import com.personal.cleandeck.ui.components.springPressScale
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    discoveredFolders: List<Pair<String, String>>,
    binCount: Int,
    binBytes: Long,
    onOpenReviewBin: () -> Unit,
    onRefreshTrash: () -> Unit,
    onCleanTrashConfirmed: () -> Unit,
    onRefreshMediaScan: () -> Unit,
    onOpenPermissions: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onAmoledChange: (Boolean) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onInvertSwipeChange: (Boolean) -> Unit,
    onDeletionModeChange: (DeletionMode) -> Unit,
    onLargeVideoThresholdChange: (Int) -> Unit,
    onBlurSensitivityChange: (BlurSensitivity) -> Unit,
    onToggleExcludedFolder: (String) -> Unit,
    onClearHashCache: () -> Unit,
    onResetReviewHistory: () -> Unit,
    onRefreshPermissions: () -> Unit,
    onSelectReminderScope: (CleanupScope) -> Unit,
    onSaveReminderConfig: (
        scope: CleanupScope,
        isEnabled: Boolean,
        frequency: ReminderFrequency,
        intervalDays: Int,
        anchorDay: Int,
        hour: Int,
        minute: Int,
        minThresholdBytes: Long
    ) -> Unit,
    onMarkReminderCleaned: (CleanupScope) -> Unit,
    onSnoozeReminderOneDay: (CleanupScope) -> Unit
) {
    var showExcludedDialog by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var showCleanTrashConfirm by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    val semantic = LocalCleanDeckSemanticColors.current

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        onRefreshPermissions()
        onRefreshTrash()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 112.dp),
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
                        text = "Settings",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Appearance, gestures, trash & reminders",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                ReviewBinHeaderPill(
                    itemCount = binCount,
                    totalBytes = binBytes,
                    onClick = onOpenReviewBin
                )
            }
        }

        // Trash & Reclaimable Storage
        item {
            val trash = uiState.trashedSnapshot
            val hasTrash = trash.totalCount > 0 && trash.totalBytes > 0L
            SettingsGroup(title = "Trash & Reclaimable Storage") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Hidden Device Trash",
                            style = MaterialTheme.typography.titleMedium
                        )
                        AnimatedBytesText(
                            bytes = trash.totalBytes,
                            style = MaterialTheme.typography.displaySmall,
                            color = if (hasTrash) semantic.warning else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (trash.totalCount > 0) {
                                "${trash.totalCount} ${if (trash.totalCount == 1) "file" else "files"} waiting in .trashed"
                            } else {
                                "Trash is empty — 0 B recoverable"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onRefreshTrash) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Scan Trash")
                    }
                }

                if (uiState.isRefreshingTrash) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { showCleanTrashConfirm = true },
                    enabled = trash.totalCount > 0 && !uiState.isRefreshingTrash,
                    modifier = Modifier
                        .fillMaxWidth()
                        .springPressScale(),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = semantic.delete,
                        contentColor = semantic.onDelete
                    )
                ) {
                    Icon(Icons.Rounded.DeleteForever, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (trash.totalCount > 0) {
                            "Clean Trash (${FormatUtils.formatBytes(trash.totalBytes)})"
                        } else {
                            "Trash Empty"
                        },
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Appearance
        item {
            SettingsGroup(title = "Appearance") {
                Text(
                    text = "Theme",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(Modifier.height(8.dp))
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    ThemeMode.entries.forEachIndexed { index, mode ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(index, ThemeMode.entries.size),
                            onClick = { onThemeModeChange(mode) },
                            selected = uiState.settings.themeMode == mode
                        ) {
                            Text(mode.name.lowercase().replaceFirstChar { it.uppercase() })
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                SettingsToggleRow(
                    title = "Pure Black (AMOLED)",
                    subtitle = "Pitch-black background surface in Dark theme",
                    checked = uiState.settings.amoledBlack,
                    onCheckedChange = onAmoledChange
                )
                Spacer(Modifier.height(8.dp))
                SettingsToggleRow(
                    title = "Dynamic Color",
                    subtitle = "Match wallpaper palette on Android 12+",
                    checked = uiState.settings.dynamicColor,
                    onCheckedChange = onDynamicColorChange
                )
            }
        }

        // Gestures & Deletion Mode
        item {
            SettingsGroup(title = "Gestures & Deletion") {
                SettingsToggleRow(
                    title = "Swap Swipe Direction",
                    subtitle = if (uiState.settings.invertSwipeDirection) {
                        "Current: Left = Delete, Right = Keep"
                    } else {
                        "Default: Left = Keep, Right = Delete"
                    },
                    checked = uiState.settings.invertSwipeDirection,
                    onCheckedChange = onInvertSwipeChange,
                    icon = Icons.Rounded.SwapHoriz
                )

                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Deletion Mode",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(Modifier.height(8.dp))
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    val modes = listOf(
                        DeletionMode.TRASH to "Safe Trash (30d)",
                        DeletionMode.PERMANENT to "Permanent"
                    )
                    modes.forEachIndexed { index, (mode, label) ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(index, modes.size),
                            onClick = { onDeletionModeChange(mode) },
                            selected = uiState.settings.deletionMode == mode
                        ) {
                            Text(label)
                        }
                    }
                }
            }
        }

        // Scanner Rules
        item {
            SettingsGroup(title = "Scanner Rules") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Large Video Threshold", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${uiState.settings.largeVideoThresholdMb} MB",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Slider(
                    value = uiState.settings.largeVideoThresholdMb.toFloat(),
                    onValueChange = { onLargeVideoThresholdChange((it / 5f).roundToInt() * 5) },
                    valueRange = 25f..500f
                )

                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Blur & Dark Photo Sensitivity",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(Modifier.height(8.dp))
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    BlurSensitivity.entries.forEachIndexed { index, sens ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(index, BlurSensitivity.entries.size),
                            onClick = { onBlurSensitivityChange(sens) },
                            selected = uiState.settings.blurSensitivity == sens
                        ) {
                            Text(sens.name.lowercase().replaceFirstChar { it.uppercase() })
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilledTonalButton(
                        onClick = { showExcludedDialog = true },
                        modifier = Modifier.weight(1f),
                        shape = CircleShape
                    ) {
                        Icon(Icons.Rounded.FolderOff, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Excluded (${uiState.settings.excludedFolders.size})")
                    }
                    FilledTonalButton(
                        onClick = {
                            onClearHashCache()
                            onRefreshMediaScan()
                        },
                        modifier = Modifier.weight(1f),
                        shape = CircleShape
                    ) {
                        Icon(Icons.Rounded.Cached, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Force Rescan")
                    }
                }
            }
        }

        // Cleanup Reminders
        item {
            val cfg = uiState.activeReminderConfig
            SettingsGroup(title = "Cleanup Reminders") {
                Text(
                    text = "Target Scope",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(Modifier.height(8.dp))
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    val scopes = listOf(
                        CleanupScope.BOTH to "Both",
                        CleanupScope.MEDIA to "Media",
                        CleanupScope.WHATSAPP to "WhatsApp"
                    )
                    scopes.forEachIndexed { idx, (sc, label) ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(idx, scopes.size),
                            onClick = { onSelectReminderScope(sc) },
                            selected = uiState.selectedReminderScope == sc
                        ) {
                            Text(label)
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                SettingsToggleRow(
                    title = "Enable Persistent Reminder",
                    subtitle = "All-day ongoing alert when cycle is due or overdue",
                    checked = cfg.isEnabled,
                    onCheckedChange = { enabled ->
                        onSaveReminderConfig(
                            cfg.scope,
                            enabled,
                            cfg.frequency,
                            cfg.intervalDays,
                            cfg.anchorDay,
                            cfg.hour,
                            cfg.minute,
                            cfg.minThresholdBytes
                        )
                    },
                    icon = Icons.Rounded.NotificationsActive
                )

                Spacer(Modifier.height(12.dp))
                Text("Frequency", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val freqs = listOf(
                        ReminderFrequency.DAILY to "Daily",
                        ReminderFrequency.WEEKLY to "Weekly",
                        ReminderFrequency.BIWEEKLY to "Bi-weekly",
                        ReminderFrequency.MONTHLY to "Monthly",
                        ReminderFrequency.CUSTOM to "Custom"
                    )
                    freqs.forEach { (freq, label) ->
                        FilterChip(
                            selected = cfg.frequency == freq,
                            onClick = {
                                val nextAnchor = when (freq) {
                                    ReminderFrequency.WEEKLY, ReminderFrequency.BIWEEKLY ->
                                        cfg.anchorDay.coerceIn(1, 7)
                                    ReminderFrequency.MONTHLY -> cfg.anchorDay.coerceIn(1, 31)
                                    else -> cfg.anchorDay
                                }
                                onSaveReminderConfig(
                                    cfg.scope,
                                    cfg.isEnabled,
                                    freq,
                                    cfg.intervalDays,
                                    nextAnchor,
                                    cfg.hour,
                                    cfg.minute,
                                    cfg.minThresholdBytes
                                )
                            },
                            label = { Text(label) }
                        )
                    }
                }

                if (cfg.frequency == ReminderFrequency.CUSTOM) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Custom Interval", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Every ${cfg.intervalDays} ${if (cfg.intervalDays == 1) "day" else "days"}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = cfg.intervalDays.toFloat(),
                        onValueChange = { days ->
                            onSaveReminderConfig(
                                cfg.scope,
                                cfg.isEnabled,
                                cfg.frequency,
                                days.roundToInt().coerceIn(1, 60),
                                cfg.anchorDay,
                                cfg.hour,
                                cfg.minute,
                                cfg.minThresholdBytes
                            )
                        },
                        valueRange = 1f..30f
                    )
                }

                if (cfg.frequency == ReminderFrequency.WEEKLY || cfg.frequency == ReminderFrequency.BIWEEKLY) {
                    Spacer(Modifier.height(10.dp))
                    Text("Anchor Day of Week", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    val days = listOf(1 to "Mon", 2 to "Tue", 3 to "Wed", 4 to "Thu", 5 to "Fri", 6 to "Sat", 7 to "Sun")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        days.forEach { (d, name) ->
                            FilterChip(
                                selected = cfg.anchorDay == d,
                                onClick = {
                                    onSaveReminderConfig(
                                        cfg.scope,
                                        cfg.isEnabled,
                                        cfg.frequency,
                                        cfg.intervalDays,
                                        d,
                                        cfg.hour,
                                        cfg.minute,
                                        cfg.minThresholdBytes
                                    )
                                },
                                label = { Text(name) }
                            )
                        }
                    }
                }

                if (cfg.frequency == ReminderFrequency.MONTHLY) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Day of Month (clamped safely)", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Day ${cfg.anchorDay.coerceIn(1, 31)}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = cfg.anchorDay.coerceIn(1, 31).toFloat(),
                        onValueChange = { d ->
                            onSaveReminderConfig(
                                cfg.scope,
                                cfg.isEnabled,
                                cfg.frequency,
                                cfg.intervalDays,
                                d.roundToInt().coerceIn(1, 31),
                                cfg.hour,
                                cfg.minute,
                                cfg.minThresholdBytes
                            )
                        },
                        valueRange = 1f..31f
                    )
                }

                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Start Time", style = MaterialTheme.typography.titleMedium)
                        Text(
                            String.format(Locale.getDefault(), "%02d:%02d", cfg.hour, cfg.minute),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    FilledTonalButton(onClick = { showTimePicker = true }, shape = CircleShape) {
                        Icon(Icons.Rounded.Schedule, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Set Time")
                    }
                }

                Spacer(Modifier.height(10.dp))
                Text("Smart Minimum Threshold", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                val thresholds = listOf(
                    0L to "Always",
                    250L * 1024L * 1024L to "250 MB",
                    500L * 1024L * 1024L to "500 MB",
                    1024L * 1024L * 1024L to "1 GB",
                    2048L * 1024L * 1024L to "2 GB"
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    thresholds.forEach { (bytes, label) ->
                        FilterChip(
                            selected = cfg.minThresholdBytes == bytes,
                            onClick = {
                                onSaveReminderConfig(
                                    cfg.scope,
                                    cfg.isEnabled,
                                    cfg.frequency,
                                    cfg.intervalDays,
                                    cfg.anchorDay,
                                    cfg.hour,
                                    cfg.minute,
                                    bytes
                                )
                            },
                            label = { Text(label) }
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "Next due: ${FormatUtils.formatDateTime(cfg.nextDueAt)}",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Text(
                            text = cfg.lastCleanedAt?.let {
                                "Last cleaned: ${FormatUtils.formatDateTime(it)}"
                            } ?: "No completed cycle recorded yet",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (cfg.isEnabled) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { onMarkReminderCleaned(cfg.scope) },
                            modifier = Modifier.weight(1f),
                            shape = CircleShape
                        ) {
                            Icon(Icons.Rounded.CheckCircle, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Mark Cleaned")
                        }
                        FilledTonalButton(
                            onClick = { onSnoozeReminderOneDay(cfg.scope) },
                            modifier = Modifier.weight(1f),
                            shape = CircleShape
                        ) {
                            Icon(Icons.Rounded.Snooze, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Snooze 1d")
                        }
                    }
                }
            }
        }

        // Permissions Health Check
        item {
            SettingsGroup(title = "Permissions & Reliability") {
                val h = uiState.permissionHealth
                HealthRow("All Files Access", h.hasAllFilesAccess)
                HealthRow("Notifications", h.hasNotifications)
                HealthRow("Exact Alarms", h.canScheduleExactAlarms)
                HealthRow("Battery Unrestricted", h.isIgnoringBatteryOptimizations)
                Spacer(Modifier.height(10.dp))
                FilledTonalButton(
                    onClick = onOpenPermissions,
                    modifier = Modifier.fillMaxWidth(),
                    shape = CircleShape
                ) {
                    Icon(Icons.Rounded.Security, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Manage Permissions")
                }
            }
        }

        // About & Stats Reset
        item {
            SettingsGroup(title = "About & Stats") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("CleanDeck Version", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        BuildConfig.VERSION_NAME,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Lifetime Reclaimed", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "${FormatUtils.formatBytes(uiState.lifetimeFreedBytes)} (${uiState.lifetimeFilesDeleted} files)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(Modifier.height(12.dp))
                FilledTonalButton(
                    onClick = { showResetConfirm = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = CircleShape
                ) {
                    Icon(Icons.Rounded.History, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Reset Review Progress History")
                }
            }
        }
    }

    if (showExcludedDialog) {
        AlertDialog(
            onDismissRequest = {
                showExcludedDialog = false
                onRefreshMediaScan()
            },
            title = { Text("Excluded Folders") },
            text = {
                if (discoveredFolders.isEmpty()) {
                    Text("No media folders discovered yet. Run a scan from the Media tab first.")
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                        items(discoveredFolders, key = { it.first }) { (path, name) ->
                            val excluded = path in uiState.settings.excludedFolders
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onToggleExcludedFolder(path) }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = excluded,
                                    onCheckedChange = { onToggleExcludedFolder(path) }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(path, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showExcludedDialog = false
                    onRefreshMediaScan()
                }) {
                    Text("Done")
                }
            }
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Reset Review History?") },
            text = { Text("This clears which photos/videos you previously marked Keep so folders can be reviewed again from scratch. Lifetime reclaimed stats are preserved.") },
            confirmButton = {
                TextButton(onClick = {
                    showResetConfirm = false
                    onResetReviewHistory()
                }) {
                    Text("Reset")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showCleanTrashConfirm) {
        val trash = uiState.trashedSnapshot
        AlertDialog(
            onDismissRequest = { showCleanTrashConfirm = false },
            title = { Text("Clean Trash Permanently?") },
            text = {
                Text(
                    "This will permanently erase ${trash.totalCount} trashed ${if (trash.totalCount == 1) "file" else "files"} (${FormatUtils.formatBytes(trash.totalBytes)}) from Android's Trash. This cannot be undone."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showCleanTrashConfirm = false
                    onCleanTrashConfirmed()
                }) {
                    Text(
                        "Clean Trash",
                        color = semantic.delete,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showCleanTrashConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showTimePicker) {
        val cfg = uiState.activeReminderConfig
        val timeState = rememberTimePickerState(
            initialHour = cfg.hour,
            initialMinute = cfg.minute,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Reminder Start Time") },
            text = { TimePicker(state = timeState) },
            confirmButton = {
                TextButton(onClick = {
                    showTimePicker = false
                    onSaveReminderConfig(
                        cfg.scope,
                        cfg.isEnabled,
                        cfg.frequency,
                        cfg.intervalDays,
                        cfg.anchorDay,
                        timeState.hour,
                        timeState.minute,
                        cfg.minThresholdBytes
                    )
                }) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SettingsGroup(
    title: String,
    content: @Composable () -> Unit
) {
    CleanCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            if (icon != null) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(12.dp))
            }
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun HealthRow(label: String, granted: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = if (granted) "Granted" else "Missing",
                style = MaterialTheme.typography.labelLarge,
                color = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
            )
        }
    }
}
