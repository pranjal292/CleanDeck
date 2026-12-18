package com.personal.cleandeck.core.util

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class TrashedEntry(
    val key: String,
    val contentUri: Uri?,
    val filePath: String?,
    val sizeBytes: Long
)

data class TrashedSnapshot(
    val entries: List<TrashedEntry> = emptyList(),
    val totalCount: Int = 0,
    val totalBytes: Long = 0L
)

object TrashInspector {

    suspend fun scanTrashedStorage(context: Context): TrashedSnapshot = withContext(Dispatchers.IO) {
        val byKey = linkedMapOf<String, TrashedEntry>()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val bundle = Bundle().apply {
                    putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY)
                }
                val baseFilesUri = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
                val projection = arrayOf(
                    MediaStore.Files.FileColumns._ID,
                    MediaStore.Files.FileColumns.DATA,
                    MediaStore.Files.FileColumns.SIZE,
                    MediaStore.Files.FileColumns.MEDIA_TYPE
                )
                context.contentResolver.query(baseFilesUri, projection, bundle, null)?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
                    val dataCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.DATA)
                    val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.SIZE)
                    val typeCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.MEDIA_TYPE)

                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idCol)
                        val rawPath = if (dataCol >= 0) cursor.getString(dataCol) else null
                        val file = rawPath?.takeIf { it.isNotBlank() }?.let { File(it) }
                        val canonical = file?.let {
                            runCatching { it.canonicalPath }.getOrDefault(it.absolutePath)
                        }
                        val mediaType = if (typeCol >= 0) {
                            cursor.getInt(typeCol)
                        } else {
                            MediaStore.Files.FileColumns.MEDIA_TYPE_NONE
                        }
                        val itemBaseUri = when (mediaType) {
                            MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                            MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                            MediaStore.Files.FileColumns.MEDIA_TYPE_AUDIO -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                            else -> baseFilesUri
                        }
                        val contentUri = ContentUris.withAppendedId(itemBaseUri, id)
                        val size = cursor.getLong(sizeCol).let { s ->
                            if (s > 0L) s else (file?.length() ?: 0L)
                        }.coerceAtLeast(0L)

                        val dedupKey = canonical ?: contentUri.toString()
                        byKey[dedupKey] = TrashedEntry(
                            key = dedupKey,
                            contentUri = contentUri,
                            filePath = file?.absolutePath,
                            sizeBytes = size
                        )
                    }
                }
            }
        }

        // Also scan accessible external storage for any .trashed-* files (deduplicated by canonical path)
        runCatching {
            val root = Environment.getExternalStorageDirectory()
            if (root.exists() && root.isDirectory) {
                walkForTrashedFiles(root, byKey)
            }
        }

        val list = byKey.values.toList()
        TrashedSnapshot(
            entries = list,
            totalCount = list.size,
            totalBytes = list.sumOf { it.sizeBytes }
        )
    }

    private fun walkForTrashedFiles(
        dir: File,
        outMap: MutableMap<String, TrashedEntry>
    ) {
        val children = dir.listFiles() ?: return
        for (child in children) {
            if (child.isDirectory) {
                val lower = child.absolutePath.lowercase().replace('\\', '/')
                if (lower.endsWith("/android/data") || lower.endsWith("/android/obb")) {
                    continue
                }
                walkForTrashedFiles(child, outMap)
            } else if (child.isFile && child.name.startsWith(".trashed")) {
                val canonical = runCatching { child.canonicalPath }.getOrDefault(child.absolutePath)
                if (!outMap.containsKey(canonical)) {
                    outMap[canonical] = TrashedEntry(
                        key = canonical,
                        contentUri = null,
                        filePath = child.absolutePath,
                        sizeBytes = child.length().coerceAtLeast(0L)
                    )
                }
            }
        }
    }
}
