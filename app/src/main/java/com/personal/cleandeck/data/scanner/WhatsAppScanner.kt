package com.personal.cleandeck.data.scanner

import android.os.Environment
import com.personal.cleandeck.core.util.FormatUtils
import com.personal.cleandeck.data.local.CleanSource
import com.personal.cleandeck.data.local.FileHashCacheDao
import com.personal.cleandeck.data.local.FileHashCacheEntity
import com.personal.cleandeck.domain.MediaItem
import com.personal.cleandeck.domain.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

enum class WhatsAppFlavor(val label: String, val packageName: String) {
    STANDARD("WhatsApp", "com.whatsapp"),
    BUSINESS("WhatsApp Business", "com.whatsapp.w4b")
}

enum class WhatsAppCategory(
    val title: String,
    val relativePath: String,
    val isVisualDeckSupported: Boolean
) {
    IMAGES("Images", "Media/WhatsApp Images", true),
    VIDEOS("Videos", "Media/WhatsApp Video", true),
    STICKERS("Stickers", "Media/WhatsApp Stickers", true),
    VOICE_NOTES("Voice Notes", "Media/WhatsApp Voice Notes", false),
    AUDIO("Audio", "Media/WhatsApp Audio", false),
    DOCUMENTS("Documents", "Media/WhatsApp Documents", false),
    GIFS("GIFs", "Media/WhatsApp Animated Gifs", true),
    STATUSES("Status Cache", "Media/.Statuses", true),
    DATABASES("Local Backups", "Databases", false)
}

enum class WhatsAppOrigin {
    RECEIVED,
    SENT,
    BACKUP,
    STATUS
}

data class WhatsAppFileItem(
    val fileKey: String,
    val filePath: String,
    val displayName: String,
    val folderPath: String,
    val category: WhatsAppCategory,
    val origin: WhatsAppOrigin,
    val sizeBytes: Long,
    val lastModifiedMillis: Long,
    val monthKey: String,
    val extension: String,
    val isSentDuplicate: Boolean = false,
    val isGalleryDuplicate: Boolean = false,
    val galleryOriginalName: String? = null,
    val galleryOriginalFolder: String? = null,
    val crossSourceMatchLabel: String? = null,
    val duplicateGroupId: String? = null,
    val isLockedBackup: Boolean = false,
    val clusterId: String? = null,
    val clusterLabel: String? = null
) {
    fun toMediaItem(): MediaItem {
        val mediaType = if (extension in setOf("mp4", "3gp", "mkv", "webm", "mov")) {
            MediaType.VIDEO
        } else {
            MediaType.IMAGE
        }
        return MediaItem(
            fileKey = fileKey,
            contentUri = null,
            filePath = filePath,
            displayName = displayName,
            folderPath = folderPath,
            folderName = category.title,
            sizeBytes = sizeBytes,
            dateModifiedMillis = lastModifiedMillis,
            monthKey = monthKey,
            mediaType = mediaType,
            width = 0,
            height = 0,
            source = CleanSource.WHATSAPP,
            duplicateGroupId = duplicateGroupId
        )
    }
}

data class WhatsAppCategorySummary(
    val category: WhatsAppCategory,
    val fileCount: Int,
    val totalBytes: Long,
    val junkBytes: Long,
    val junkCount: Int
)

data class WhatsAppInstallation(
    val flavor: WhatsAppFlavor,
    val rootPath: String,
    val totalBytes: Long,
    val categories: List<WhatsAppCategorySummary>,
    val filesByCategory: Map<WhatsAppCategory, List<WhatsAppFileItem>>
)

class WhatsAppScanner(
    private val fileHashCacheDao: FileHashCacheDao
) {

    suspend fun scanInstallations(excludedKeys: Set<String> = emptySet()): List<WhatsAppInstallation> =
        withContext(Dispatchers.IO) {
            val base = Environment.getExternalStorageDirectory().absolutePath
            val results = mutableListOf<WhatsAppInstallation>()

            val standardRoot = resolveExistingRoot(
                "$base/Android/media/com.whatsapp/WhatsApp",
                "$base/WhatsApp"
            )
            if (standardRoot != null) {
                results.add(scanRoot(WhatsAppFlavor.STANDARD, standardRoot, excludedKeys))
            }

            val businessRoot = resolveExistingRoot(
                "$base/Android/media/com.whatsapp.w4b/WhatsApp Business",
                "$base/WhatsApp Business"
            )
            if (businessRoot != null) {
                results.add(scanRoot(WhatsAppFlavor.BUSINESS, businessRoot, excludedKeys))
            }

            results
        }

    private fun resolveExistingRoot(primary: String, legacy: String): String? {
        val p = File(primary)
        if (p.exists() && p.isDirectory) return p.absolutePath
        val l = File(legacy)
        if (l.exists() && l.isDirectory) return l.absolutePath
        return null
    }

    private suspend fun scanRoot(
        flavor: WhatsAppFlavor,
        rootPath: String,
        excludedKeys: Set<String>
    ): WhatsAppInstallation {
        val existingCache = fileHashCacheDao.getAll().associateBy { it.fileKey }
        val newCacheEntries = mutableListOf<FileHashCacheEntity>()
        val filesByCategory = linkedMapOf<WhatsAppCategory, List<WhatsAppFileItem>>()
        val summaries = mutableListOf<WhatsAppCategorySummary>()

        for (category in WhatsAppCategory.entries) {
            val dir = File(rootPath, category.relativePath)
            if (!dir.exists() || !dir.isDirectory) {
                filesByCategory[category] = emptyList()
                summaries.add(WhatsAppCategorySummary(category, 0, 0L, 0L, 0))
                continue
            }

            val rawItems = mutableListOf<WhatsAppFileItem>()
            dir.walkTopDown().forEach { file ->
                if (!file.isFile) return@forEach
                val name = file.name
                if (name == ".nomedia" || name.startsWith(".trashed")) return@forEach
                val canonical = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
                if (canonical in excludedKeys) return@forEach

                val size = file.length()
                if (size <= 0L) return@forEach

                val modified = file.lastModified()
                val parentPath = file.parent.orEmpty()
                val isSent = parentPath.split(File.separatorChar).any {
                    it.equals("Sent", ignoreCase = true)
                }
                val origin = when (category) {
                    WhatsAppCategory.DATABASES -> WhatsAppOrigin.BACKUP
                    WhatsAppCategory.STATUSES -> WhatsAppOrigin.STATUS
                    else -> if (isSent) WhatsAppOrigin.SENT else WhatsAppOrigin.RECEIVED
                }

                rawItems.add(
                    WhatsAppFileItem(
                        fileKey = canonical,
                        filePath = file.absolutePath,
                        displayName = name,
                        folderPath = parentPath,
                        category = category,
                        origin = origin,
                        sizeBytes = size,
                        lastModifiedMillis = modified,
                        monthKey = FormatUtils.monthKeyFromEpochMillis(modified),
                        extension = file.extension.lowercase()
                    )
                )
            }

            val enriched = when (category) {
                WhatsAppCategory.DATABASES -> markLockedBackup(rawItems)
                else -> markSentDuplicatesAndClusters(rawItems, existingCache, newCacheEntries)
            }

            filesByCategory[category] = enriched
            val junkItems = enriched.filter {
                it.isSentDuplicate || (category == WhatsAppCategory.DATABASES && !it.isLockedBackup)
            }
            summaries.add(
                WhatsAppCategorySummary(
                    category = category,
                    fileCount = enriched.size,
                    totalBytes = enriched.sumOf { it.sizeBytes },
                    junkBytes = junkItems.sumOf { it.sizeBytes },
                    junkCount = junkItems.size
                )
            )
        }

        if (newCacheEntries.isNotEmpty()) {
            fileHashCacheDao.upsertAll(newCacheEntries)
        }

        return WhatsAppInstallation(
            flavor = flavor,
            rootPath = rootPath,
            totalBytes = summaries.sumOf { it.totalBytes },
            categories = summaries,
            filesByCategory = filesByCategory
        )
    }

    private fun markLockedBackup(items: List<WhatsAppFileItem>): List<WhatsAppFileItem> {
        val candidates = items.map {
            WhatsAppBackupFile(
                fileKey = it.fileKey,
                fileName = it.displayName,
                lastModifiedMillis = it.lastModifiedMillis,
                sizeBytes = it.sizeBytes
            )
        }
        val lockedKey = WhatsAppBackupRules.findMostRecentBackupKey(candidates)
        return items.map { item ->
            item.copy(isLockedBackup = item.fileKey == lockedKey)
        }.sortedByDescending { it.lastModifiedMillis }
    }

    private fun markSentDuplicatesAndClusters(
        items: List<WhatsAppFileItem>,
        cache: Map<String, FileHashCacheEntity>,
        newCacheEntries: MutableList<FileHashCacheEntity>
    ): List<WhatsAppFileItem> {
        // Size-first grouping across items in this category
        val sizeGroups = items.groupBy { it.sizeBytes }.filterValues { it.size > 1 }
        val md5ByKey = mutableMapOf<String, String>()

        for ((_, group) in sizeGroups) {
            val hasSent = group.any { it.origin == WhatsAppOrigin.SENT }
            if (!hasSent) continue
            for (item in group) {
                val cached = cache[item.fileKey]
                val md5 = if (cached != null &&
                    cached.sizeBytes == item.sizeBytes &&
                    cached.lastModified == item.lastModifiedMillis &&
                    !cached.md5.isNullOrBlank()
                ) {
                    cached.md5
                } else {
                    computeMd5(File(item.filePath))?.also { computed ->
                        newCacheEntries.add(
                            FileHashCacheEntity(
                                fileKey = item.fileKey,
                                sizeBytes = item.sizeBytes,
                                lastModified = item.lastModifiedMillis,
                                md5 = computed,
                                dHash = cached?.dHash,
                                blurScore = cached?.blurScore,
                                brightness = cached?.brightness
                            )
                        )
                    }
                }
                if (md5 != null) {
                    md5ByKey[item.fileKey] = md5
                }
            }
        }

        // Flag Sent/ items that share an MD5 with a Received item OR are extra Sent copies
        val receivedMd5Set = items
            .filter { it.origin != WhatsAppOrigin.SENT }
            .mapNotNull { md5ByKey[it.fileKey] }
            .toSet()

        val seenSentMd5 = mutableSetOf<String>()
        val withDupes = items.map { item ->
            val md5 = md5ByKey[item.fileKey]
            val isSentDupe = if (item.origin == WhatsAppOrigin.SENT && md5 != null) {
                if (md5 in receivedMd5Set) {
                    true
                } else if (!seenSentMd5.add(md5)) {
                    true
                } else {
                    false
                }
            } else {
                false
            }
            item.copy(
                isSentDuplicate = isSentDupe,
                duplicateGroupId = md5
            )
        }

        // Build Date Clusters (bursts within 15 minutes with >= 3 files)
        val sortedAsc = withDupes.sortedBy { it.lastModifiedMillis }
        val clusterMap = mutableMapOf<String, Pair<String, String>>()
        val clusterWindowMs = 15 * 60 * 1000L
        var currentBatch = mutableListOf<WhatsAppFileItem>()

        fun flushBatch() {
            if (currentBatch.size >= 3) {
                val first = currentBatch.first()
                val id = "cluster_${first.lastModifiedMillis}"
                val label = "${FormatUtils.formatDateTime(first.lastModifiedMillis)} (${currentBatch.size} files)"
                currentBatch.forEach { clusterMap[it.fileKey] = id to label }
            }
            currentBatch = mutableListOf()
        }

        for (item in sortedAsc) {
            val prev = currentBatch.lastOrNull()
            if (prev == null || (item.lastModifiedMillis - prev.lastModifiedMillis) <= clusterWindowMs) {
                currentBatch.add(item)
            } else {
                flushBatch()
                currentBatch.add(item)
            }
        }
        flushBatch()

        return withDupes.map { item ->
            val cluster = clusterMap[item.fileKey]
            item.copy(
                clusterId = cluster?.first,
                clusterLabel = cluster?.second
            )
        }
    }

    companion object {
        fun computeMd5(file: File): String? {
            return runCatching {
                val md = MessageDigest.getInstance("MD5")
                val buffer = ByteArray(16 * 1024)
                file.inputStream().use { input ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        md.update(buffer, 0, read)
                    }
                }
                md.digest().joinToString("") { "%02x".format(it) }
            }.getOrNull()
        }
    }
}
