package com.personal.cleandeck.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "cleandeck_settings")

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

enum class BlurSensitivity(val blurThreshold: Float, val darkThreshold: Float) {
    STRICT(blurThreshold = 140f, darkThreshold = 52f),
    BALANCED(blurThreshold = 85f, darkThreshold = 36f),
    LOOSE(blurThreshold = 45f, darkThreshold = 22f)
}

data class UndoStep(
    val fileKey: String,
    val folderPath: String,
    val monthKey: String,
    val source: CleanSource,
    val sizeBytes: Long,
    val wasQueuedForDelete: Boolean,
    val timestamp: Long
) {
    fun encode(): String = listOf(
        fileKey.replace("|", "%7C"),
        folderPath.replace("|", "%7C"),
        monthKey,
        source.name,
        sizeBytes.toString(),
        wasQueuedForDelete.toString(),
        timestamp.toString()
    ).joinToString("|")

    companion object {
        fun decode(raw: String): UndoStep? {
            val parts = raw.split("|")
            if (parts.size != 7) return null
            return runCatching {
                UndoStep(
                    fileKey = parts[0].replace("%7C", "|"),
                    folderPath = parts[1].replace("%7C", "|"),
                    monthKey = parts[2],
                    source = CleanSource.valueOf(parts[3]),
                    sizeBytes = parts[4].toLong(),
                    wasQueuedForDelete = parts[5].toBoolean(),
                    timestamp = parts[6].toLong()
                )
            }.getOrNull()
        }
    }
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val amoledBlack: Boolean = false,
    val dynamicColor: Boolean = true,
    val invertSwipeDirection: Boolean = false,
    val deletionMode: DeletionMode = DeletionMode.TRASH,
    val largeVideoThresholdMb: Int = 50,
    val blurSensitivity: BlurSensitivity = BlurSensitivity.BALANCED,
    val excludedFolders: Set<String> = emptySet(),
    val onboardingCompleted: Boolean = false
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val AMOLED_BLACK = booleanPreferencesKey("amoled_black")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val INVERT_SWIPE = booleanPreferencesKey("invert_swipe_direction")
        val DELETION_MODE = stringPreferencesKey("deletion_mode")
        val LARGE_VIDEO_MB = intPreferencesKey("large_video_threshold_mb")
        val BLUR_SENSITIVITY = stringPreferencesKey("blur_sensitivity")
        val EXCLUDED_FOLDERS = stringSetPreferencesKey("excluded_folders")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val UNDO_STACK = stringPreferencesKey("undo_stack_v1")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
            amoledBlack = prefs[Keys.AMOLED_BLACK] ?: false,
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: true,
            invertSwipeDirection = prefs[Keys.INVERT_SWIPE] ?: false,
            deletionMode = prefs[Keys.DELETION_MODE]?.let { runCatching { DeletionMode.valueOf(it) }.getOrNull() } ?: DeletionMode.TRASH,
            largeVideoThresholdMb = prefs[Keys.LARGE_VIDEO_MB] ?: 50,
            blurSensitivity = prefs[Keys.BLUR_SENSITIVITY]?.let { runCatching { BlurSensitivity.valueOf(it) }.getOrNull() } ?: BlurSensitivity.BALANCED,
            excludedFolders = prefs[Keys.EXCLUDED_FOLDERS] ?: emptySet(),
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false
        )
    }

    val undoStackFlow: Flow<List<UndoStep>> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.UNDO_STACK].orEmpty()
        if (raw.isBlank()) emptyList()
        else raw.lineSequence().mapNotNull { UndoStep.decode(it) }.toList()
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setAmoledBlack(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AMOLED_BLACK] = enabled }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setInvertSwipeDirection(inverted: Boolean) {
        context.dataStore.edit { it[Keys.INVERT_SWIPE] = inverted }
    }

    suspend fun setDeletionMode(mode: DeletionMode) {
        context.dataStore.edit { it[Keys.DELETION_MODE] = mode.name }
    }

    suspend fun setLargeVideoThresholdMb(mb: Int) {
        context.dataStore.edit { it[Keys.LARGE_VIDEO_MB] = mb.coerceIn(10, 1000) }
    }

    suspend fun setBlurSensitivity(sensitivity: BlurSensitivity) {
        context.dataStore.edit { it[Keys.BLUR_SENSITIVITY] = sensitivity.name }
    }

    suspend fun toggleExcludedFolder(folderPath: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.EXCLUDED_FOLDERS] ?: emptySet()
            prefs[Keys.EXCLUDED_FOLDERS] = if (folderPath in current) {
                current - folderPath
            } else {
                current + folderPath
            }
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.dataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun pushUndoStep(step: UndoStep) {
        context.dataStore.edit { prefs ->
            val existing = prefs[Keys.UNDO_STACK].orEmpty()
                .lineSequence()
                .mapNotNull { UndoStep.decode(it) }
                .filterNot { it.fileKey == step.fileKey }
                .toMutableList()
            existing.add(0, step)
            val trimmed = existing.take(20)
            prefs[Keys.UNDO_STACK] = trimmed.joinToString("\n") { it.encode() }
        }
    }

    suspend fun popUndoStep(): UndoStep? {
        var popped: UndoStep? = null
        context.dataStore.edit { prefs ->
            val existing = prefs[Keys.UNDO_STACK].orEmpty()
                .lineSequence()
                .mapNotNull { UndoStep.decode(it) }
                .toMutableList()
            if (existing.isNotEmpty()) {
                popped = existing.removeAt(0)
                prefs[Keys.UNDO_STACK] = existing.joinToString("\n") { it.encode() }
            }
        }
        return popped
    }

    suspend fun removeUndoSteps(fileKeys: Set<String>) {
        context.dataStore.edit { prefs ->
            val existing = prefs[Keys.UNDO_STACK].orEmpty()
                .lineSequence()
                .mapNotNull { UndoStep.decode(it) }
                .filterNot { it.fileKey in fileKeys }
            prefs[Keys.UNDO_STACK] = existing.joinToString("\n") { it.encode() }
        }
    }

    suspend fun clearUndoStack() {
        context.dataStore.edit { it.remove(Keys.UNDO_STACK) }
    }
}
