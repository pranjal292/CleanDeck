package com.personal.cleandeck.ui.permissions

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.personal.cleandeck.core.permissions.PermissionHealth
import com.personal.cleandeck.core.permissions.PermissionManager
import com.personal.cleandeck.core.theme.LocalCleanDeckSemanticColors
import com.personal.cleandeck.ui.components.CleanCard
import com.personal.cleandeck.ui.components.springPressScale

@Composable
fun PermissionsScreen(
    isOnboarding: Boolean,
    onContinue: () -> Unit,
    onBack: (() -> Unit)? = null
) {
    val context = LocalContext.current
    var health by remember { mutableStateOf(PermissionManager.checkHealth(context)) }

    val legacyStorageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        health = PermissionManager.checkHealth(context)
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        health = PermissionManager.checkHealth(context)
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        health = PermissionManager.checkHealth(context)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onBack != null) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                }
                Column {
                    Text(
                        text = if (isOnboarding) "Welcome to CleanDeck" else "Permissions & Health",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Personal-use storage & reminder setup. Nothing leaves your device.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            PermissionCard(
                icon = Icons.Rounded.FolderOpen,
                title = "All Files Access",
                description = "Required to scan and delete Gallery media and WhatsApp folders under Android/media.",
                granted = health.hasAllFilesAccess,
                requiredBadge = "Required",
                actionLabel = if (health.hasAllFilesAccess) "Granted" else "Grant Storage",
                onAction = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        runCatching {
                            context.startActivity(PermissionManager.createAllFilesAccessIntent(context))
                        }
                    } else {
                        val perms = buildList {
                            add(Manifest.permission.READ_EXTERNAL_STORAGE)
                            if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.Q) {
                                add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                            }
                        }.toTypedArray()
                        legacyStorageLauncher.launch(perms)
                    }
                }
            )
        }

        item {
            PermissionCard(
                icon = Icons.Rounded.NotificationsActive,
                title = "Notifications",
                description = "Posts persistent cleanup reminders when your scheduled cycle is due or overdue.",
                granted = health.hasNotifications,
                requiredBadge = "Recommended",
                actionLabel = if (health.hasNotifications) "Granted" else "Allow Alerts",
                onAction = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        runCatching {
                            context.startActivity(PermissionManager.createAppNotificationsIntent(context))
                        }
                    }
                }
            )
        }

        item {
            PermissionCard(
                icon = Icons.Rounded.Alarm,
                title = "Exact Alarms",
                description = "Fires cleanup reminders at your chosen start time. Falls back to inexact scheduling if off.",
                granted = health.canScheduleExactAlarms,
                requiredBadge = "Optional",
                actionLabel = if (health.canScheduleExactAlarms) "Enabled" else "Open Alarm Settings",
                onAction = {
                    runCatching {
                        context.startActivity(PermissionManager.createExactAlarmSettingsIntent(context))
                    }
                }
            )
        }

        item {
            PermissionCard(
                icon = Icons.Rounded.BatteryChargingFull,
                title = "Unrestricted Background",
                description = "Helps prevent OEM battery killers from silencing all-day cleanup reminder watchdogs.",
                granted = health.isIgnoringBatteryOptimizations,
                requiredBadge = "Optional",
                actionLabel = if (health.isIgnoringBatteryOptimizations) "Unrestricted" else "Allow Exemption",
                onAction = {
                    runCatching {
                        context.startActivity(PermissionManager.createBatteryOptimizationIntent(context))
                    }
                }
            )
        }

        if (isOnboarding) {
            item {
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = onContinue,
                    enabled = health.hasEssentialStorage,
                    modifier = Modifier
                        .fillMaxWidth()
                        .springPressScale(),
                    shape = CircleShape
                ) {
                    Text(
                        text = if (health.hasEssentialStorage) "Start Cleaning" else "Grant Storage Access to Continue",
                        modifier = Modifier.padding(vertical = 6.dp),
                        fontWeight = FontWeight.Bold
                    )
                }
                if (!health.hasEssentialStorage) {
                    TextButton(
                        onClick = onContinue,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Skip for now")
                    }
                }
            }
        }
    }
}

@Composable
fun PermissionCard(
    icon: ImageVector,
    title: String,
    description: String,
    granted: Boolean,
    requiredBadge: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    val semantic = LocalCleanDeckSemanticColors.current
    CleanCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (granted) semantic.keep else semantic.warning,
                        modifier = Modifier.size(26.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = requiredBadge,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = if (granted) semantic.keepContainer else semantic.warningContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = if (granted) semantic.keep else semantic.warning,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = if (granted) "Granted" else "Missing",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (granted) semantic.onKeepContainer else semantic.onWarningContainer
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(12.dp))

            FilledTonalButton(
                onClick = onAction,
                enabled = !granted,
                shape = CircleShape
            ) {
                Text(actionLabel)
            }
        }
    }
}
