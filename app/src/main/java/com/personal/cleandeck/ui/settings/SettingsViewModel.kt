package com.personal.cleandeck.ui.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.personal.cleandeck.CleanDeckApp
import com.personal.cleandeck.core.permissions.PermissionHealth
import com.personal.cleandeck.core.permissions.PermissionManager
import com.personal.cleandeck.core.util.TrashedSnapshot
import com.personal.cleandeck.data.local.AppSettings
import com.personal.cleandeck.data.local.BlurSensitivity
import com.personal.cleandeck.data.local.CleanupScope
import com.personal.cleandeck.data.local.DeletionMode
import com.personal.cleandeck.data.local.ReminderFrequency
import com.personal.cleandeck.data.local.ReminderStateEntity
import com.personal.cleandeck.data.local.ThemeMode
import com.personal.cleandeck.data.reminder.ReminderScheduleMath
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val permissionHealth: PermissionHealth = PermissionHealth(false, false, false, false),
    val lifetimeFreedBytes: Long = 0L,
    val lifetimeFilesDeleted: Int = 0,
    val reminderConfigs: List<ReminderStateEntity> = emptyList(),
    val selectedReminderScope: CleanupScope = CleanupScope.BOTH,
    val trashedSnapshot: TrashedSnapshot = TrashedSnapshot(),
    val isRefreshingTrash: Boolean = false,
    val statusMessage: String? = null
) {
    val activeReminderConfig: ReminderStateEntity
        get() = reminderConfigs.firstOrNull { it.scope == selectedReminderScope }
            ?: ReminderScheduleMath.defaultState(selectedReminderScope, System.currentTimeMillis())
}

class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as CleanDeckApp).container
    private val settingsRepository = container.settingsRepository
    private val db = container.database
    private val reviewCoordinator = container.reviewCoordinator
    private val reminderEngine = container.reminderEngine

    private val permissionHealth = MutableStateFlow(PermissionManager.checkHealth(application))
    private val selectedReminderScope = MutableStateFlow(CleanupScope.BOTH)
    private val isRefreshingTrash = MutableStateFlow(false)
    private val statusMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<SettingsUiState> = combine(
        settingsRepository.settingsFlow,
        permissionHealth,
        reviewCoordinator.lifetimeStatsFlow,
        reminderEngine.observeAllConfigs(),
        selectedReminderScope,
        reviewCoordinator.trashedSnapshot,
        isRefreshingTrash,
        statusMessage
    ) { values ->
        val settings = values[0] as AppSettings
        val health = values[1] as PermissionHealth
        @Suppress("UNCHECKED_CAST")
        val stats = values[2] as Pair<Long, Int>
        @Suppress("UNCHECKED_CAST")
        val configs = values[3] as List<ReminderStateEntity>
        val scope = values[4] as CleanupScope
        val trashSnap = values[5] as TrashedSnapshot
        val refreshingTrash = values[6] as Boolean
        val msg = values[7] as String?
        SettingsUiState(
            settings = settings,
            permissionHealth = health,
            lifetimeFreedBytes = stats.first,
            lifetimeFilesDeleted = stats.second,
            reminderConfigs = configs,
            selectedReminderScope = scope,
            trashedSnapshot = trashSnap,
            isRefreshingTrash = refreshingTrash,
            statusMessage = msg
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = SettingsUiState()
    )

    fun refreshPermissions() {
        permissionHealth.value = PermissionManager.checkHealth(getApplication())
    }

    fun refreshTrash() {
        viewModelScope.launch {
            isRefreshingTrash.value = true
            runCatching { reviewCoordinator.refreshStorageOverview() }
            isRefreshingTrash.value = false
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    }

    fun setAmoledBlack(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAmoledBlack(enabled) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setDynamicColor(enabled) }
    }

    fun setInvertSwipeDirection(inverted: Boolean) {
        viewModelScope.launch { settingsRepository.setInvertSwipeDirection(inverted) }
    }

    fun setDeletionMode(mode: DeletionMode) {
        viewModelScope.launch { settingsRepository.setDeletionMode(mode) }
    }

    fun setLargeVideoThresholdMb(mb: Int) {
        viewModelScope.launch { settingsRepository.setLargeVideoThresholdMb(mb) }
    }

    fun setBlurSensitivity(sensitivity: BlurSensitivity) {
        viewModelScope.launch { settingsRepository.setBlurSensitivity(sensitivity) }
    }

    fun toggleExcludedFolder(folderPath: String) {
        viewModelScope.launch { settingsRepository.toggleExcludedFolder(folderPath) }
    }

    fun clearHashCache() {
        viewModelScope.launch {
            db.fileHashCacheDao().clearAll()
            statusMessage.value = "Hash & analysis cache cleared"
        }
    }

    fun resetReviewHistory() {
        viewModelScope.launch {
            db.reviewProgressDao().clearAll()
            settingsRepository.clearUndoStack()
            statusMessage.value = "Review progress history reset"
        }
    }

    fun clearStatusMessage() {
        statusMessage.value = null
    }

    fun selectReminderScope(scope: CleanupScope) {
        selectedReminderScope.value = scope
    }

    fun saveReminderConfig(
        scope: CleanupScope,
        isEnabled: Boolean,
        frequency: ReminderFrequency,
        intervalDays: Int,
        anchorDay: Int,
        hour: Int,
        minute: Int,
        minThresholdBytes: Long
    ) {
        viewModelScope.launch {
            reminderEngine.saveConfig(
                scope = scope,
                isEnabled = isEnabled,
                frequency = frequency,
                intervalDays = intervalDays,
                anchorDay = anchorDay,
                hour = hour,
                minute = minute,
                minThresholdBytes = minThresholdBytes
            )
            statusMessage.value = if (isEnabled) {
                "Reminder schedule saved"
            } else {
                "Reminder disabled for ${scope.name.lowercase()}"
            }
        }
    }

    fun markReminderCleaned(scope: CleanupScope) {
        viewModelScope.launch {
            reminderEngine.markCleaned(scope)
            statusMessage.value = "Cycle marked cleaned"
        }
    }

    fun snoozeReminderOneDay(scope: CleanupScope) {
        viewModelScope.launch {
            reminderEngine.snoozeOneDay(scope)
            statusMessage.value = "Snoozed for 1 day"
        }
    }
}
