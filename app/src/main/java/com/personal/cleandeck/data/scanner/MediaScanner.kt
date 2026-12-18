package com.personal.cleandeck.data.scanner

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import com.personal.cleandeck.core.util.FormatUtils
import com.personal.cleandeck.data.local.CleanSource
import com.personal.cleandeck.data.local.ReviewProgressEntity
import com.personal.cleandeck.data.local.ReviewStatus
import com.personal.cleandeck.domain.MediaFolder
import com.personal.cleandeck.domain.MediaItem
import com.personal.cleandeck.domain.MediaType
import com.personal.cleandeck.domain.MonthProgress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class MediaScanner(private val context: Context) {

    data class ScanSnapshot(
        val allItems: List<MediaItem>,
        val discoveredFolderPaths: List<Pair<String, String>>
    )

    suspend fun scanDeviceMedia(excludedFolders: Set<String>): ScanSnapshot = withContext(Dispatchers.IO) {
        val items = mutableListOf<MediaItem>()
        val folderNames = linkedMapOf<String, String>()

        queryMediaStore(
            uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            mediaType = MediaType.IMAGE,
            isVideo = false,
            outItems = items,
            outFolders = folderNames
        )
        queryMediaStore(
            uri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            mediaType = MediaType.VIDEO,
            isVideo = true,
            outItems = items,
            outFolders = folderNames
        )

        val discovered = folderNames.entries
            .map { it.key to it.value }
            .sortedBy { it.second.lowercase() }

        val filtered = items.filterNot { item ->
            excludedFolders.any { excluded ->
                item.folderPath.equals(excluded, ignoreCase = true) ||
                    item.folderPath.startsWith("$excluded/", ignoreCase = true)
            }
        }.sortedByDescending { it.dateModifiedMillis }

        ScanSnapshot(
            allItems = filtered,
            discoveredFolderPaths = discovered
        )
    }

    private fun queryMediaStore(
        uri: Uri,
        mediaType: MediaType,
        isVideo: Boolean,
        outItems: MutableList<MediaItem>,
        outFolders: MutableMap<String, String>
    ) {
        val projection = buildList {
            add(MediaStore.MediaColumns._ID)
            add(MediaStore.MediaColumns.DISPLAY_NAME)
            add(MediaStore.MediaColumns.DATA)
            add(MediaStore.MediaColumns.SIZE)
            add(MediaStore.MediaColumns.DATE_MODIFIED)
            add(MediaStore.MediaColumns.WIDTH)
            add(MediaStore.MediaColumns.HEIGHT)
            add(MediaStore.MediaColumns.MIME_TYPE)
            add(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
            if (isVideo) {
                add(MediaStore.Video.VideoColumns.DURATION)
            }
        }.toTypedArray()

        val sortOrder = "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"

        runCatching {
            context.contentResolver.query(uri, projection, null, null, sortOrder)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val dataCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATA)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
                val widthCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.WIDTH)
                val heightCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.HEIGHT)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
                val bucketCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
                val durationCol = if (isVideo) cursor.getColumnIndex(MediaStore.Video.VideoColumns.DURATION) else -1

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val path = cursor.getString(dataCol)?.takeIf { it.isNotBlank() } ?: continue
                    if (isDisallowedOrHidden(path)) continue

                    val file = File(path)
                    if (!file.exists() || !file.isFile) continue

                    val sizeBytes = cursor.getLong(sizeCol).let { if (it > 0L) it else file.length() }
                    if (sizeBytes <= 0L) continue

                    val displayName = cursor.getString(nameCol)?.takeIf { it.isNotBlank() } ?: file.name
                    val folderPath = file.parent ?: continue
                    val folderName = cursor.getString(bucketCol)?.takeIf { it.isNotBlank() } ?: file.parentFile?.name ?: "Folder"
                    val dateModifiedSec = cursor.getLong(dateCol)
                    val dateModifiedMillis = if (dateModifiedSec > 0L) dateModifiedSec * 1000L else file.lastModified()
                    val width = cursor.getInt(widthCol).coerceAtLeast(0)
                    val height = cursor.getInt(heightCol).coerceAtLeast(0)
                    val mimeType = cursor.getString(mimeCol).orEmpty()
                    val durationMs = if (durationCol >= 0) cursor.getLong(durationCol).coerceAtLeast(0L) else 0L
                    val contentUri = ContentUris.withAppendedId(uri, id)
                    val canonicalKey = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)

                    outFolders.putIfAbsent(folderPath, folderName)

                    outItems.add(
                        MediaItem(
                            fileKey = canonicalKey,
                            contentUri = contentUri,
                            filePath = file.absolutePath,
                            displayName = displayName,
                            folderPath = folderPath,
                            folderName = folderName,
                            sizeBytes = sizeBytes,
                            dateModifiedMillis = dateModifiedMillis,
                            monthKey = FormatUtils.monthKeyFromEpochMillis(dateModifiedMillis),
                            mediaType = mediaType,
                            width = width,
                            height = height,
                            durationMs = durationMs,
                            mimeType = mimeType,
                            source = CleanSource.MEDIA
                        )
                    )
                }
            }
        }
    }

    private fun isDisallowedOrHidden(path: String): Boolean {
        val lower = path.lowercase().replace('\\', '/')
        return lower.contains("/android/data/") ||
            lower.contains("/.trashed") ||
            lower.contains("/.statuses/") ||
            lower.contains("/.thumbnails/") ||
            lower.contains("/android/media/com.whatsapp/") ||
            lower.contains("/android/media/com.whatsapp.w4b/") ||
            lower.contains("/whatsapp/media/") ||
            lower.contains("/whatsapp business/media/")
    }

    fun buildFolders(
        items: List<MediaItem>,
        progressMap: Map<String, ReviewProgressEntity>
    ): List<MediaFolder> {
        return items
            .groupBy { it.folderPath }
            .map { (folderPath, folderItems) ->
                buildSingleFolder(
                    folderPath = folderPath,
                    folderName = folderItems.first().folderName,
                    items = folderItems,
                    progressMap = progressMap
                )
            }
            .sortedByDescending { it.totalBytes }
    }

    fun buildAllMediaFolder(
        allSourceItems: List<MediaItem>,
        progressMap: Map<String, ReviewProgressEntity>
    ): MediaFolder? {
        if (allSourceItems.isEmpty()) return null
        return buildSingleFolder(
            folderPath = ALL_MEDIA_FOLDER_PATH,
            folderName = "All",
            items = allSourceItems,
            progressMap = progressMap
        )
    }

    private fun buildSingleFolder(
        folderPath: String,
        folderName: String,
        items: List<MediaItem>,
        progressMap: Map<String, ReviewProgressEntity>
    ): MediaFolder {
        val sorted = items.sortedByDescending { it.dateModifiedMillis }
        val first = sorted.first()
        val totalBytes = sorted.sumOf { it.sizeBytes }
        val unreviewed = sorted.count { item ->
            progressMap[item.fileKey]?.status == null
        }

        val months = sorted
            .groupBy { it.monthKey }
            .entries
            .sortedByDescending { it.key }
            .map { (monthKey, monthItems) ->
                val reviewed = monthItems.count { item ->
                    val status = progressMap[item.fileKey]?.status
                    status == ReviewStatus.KEPT || status == ReviewStatus.QUEUED || status == ReviewStatus.DELETED
                }
                MonthProgress(
                    monthKey = monthKey,
                    displayLabel = FormatUtils.formatMonthKey(monthKey),
                    reviewedCount = reviewed,
                    totalCount = monthItems.size
                )
            }

        return MediaFolder(
            folderPath = folderPath,
            folderName = folderName,
            thumbnailUri = first.contentUri,
            thumbnailPath = first.filePath,
            totalCount = sorted.size,
            unreviewedCount = unreviewed,
            totalBytes = totalBytes,
            monthProgress = months
        )
    }

    fun findMediaStoreUriForPath(path: String): Uri? {
        val projection = arrayOf(MediaStore.Files.FileColumns._ID, MediaStore.Files.FileColumns.MEDIA_TYPE)
        val selection = "${MediaStore.Files.FileColumns.DATA} = ?"
        val args = arrayOf(path)
        return runCatching {
            context.contentResolver.query(
                MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL),
                projection,
                selection,
                args,
                null
            )?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                val id = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID))
                val type = cursor.getInt(cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MEDIA_TYPE))
                val baseUri = when (type) {
                    MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                    MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                    MediaStore.Files.FileColumns.MEDIA_TYPE_AUDIO -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                    else -> MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
                }
                ContentUris.withAppendedId(baseUri, id)
            }
        }.getOrNull()
    }

    companion object {
        const val ALL_MEDIA_FOLDER_PATH = "__ALL_MEDIA__"

        fun isScreenshot(item: MediaItem): Boolean {
            val f = item.folderPath.lowercase()
            val n = item.displayName.lowercase()
            return f.contains("screenshot") || n.startsWith("screenshot")
        }

        fun isScreenRecording(item: MediaItem): Boolean {
            if (item.mediaType != MediaType.VIDEO) return false
            val f = item.folderPath.lowercase()
            val n = item.displayName.lowercase()
            return f.contains("screenrecord") ||
                f.contains("screen_record") ||
                f.contains("screen record") ||
                f.contains("recordings") ||
                n.contains("screenrecord") ||
                n.contains("screen_recording") ||
                n.contains("screen-recording")
        }
    }
}
