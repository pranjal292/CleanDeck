package com.personal.cleandeck.data.scanner

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import com.personal.cleandeck.data.local.FileHashCacheDao
import com.personal.cleandeck.data.local.FileHashCacheEntity
import com.personal.cleandeck.domain.MediaItem
import com.personal.cleandeck.domain.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File

data class CrossSourceDuplicatePair(
    val galleryOriginal: MediaItem,
    val whatsappCopy: MediaItem,
    val whatsappFileItem: WhatsAppFileItem,
    val reason: CrossSourceMatchReason,
    val hammingDistance: Int
)

data class CrossSourceMatchReport(
    val pairs: List<CrossSourceDuplicatePair> = emptyList(),
    val matchesByWhatsappKey: Map<String, CrossSourceDuplicatePair> = emptyMap()
)

class CrossSourceDuplicateEngine(
    private val fileHashCacheDao: FileHashCacheDao
) {
    private val _latestGalleryItems = MutableStateFlow<List<MediaItem>>(emptyList())
    private val _latestWhatsAppItems = MutableStateFlow<List<WhatsAppFileItem>>(emptyList())

    private val _whatsappVisualMedia = MutableStateFlow<List<MediaItem>>(emptyList())
    val whatsappVisualMedia: StateFlow<List<MediaItem>> = _whatsappVisualMedia.asStateFlow()

    private val _report = MutableStateFlow(CrossSourceMatchReport())
    val report: StateFlow<CrossSourceMatchReport> = _report.asStateFlow()

    suspend fun updateGalleryItems(items: List<MediaItem>) {
        _latestGalleryItems.value = items
        recomputeIfReady()
    }

    suspend fun updateWhatsAppInstallations(installations: List<WhatsAppInstallation>) {
        val allVisualCategories = setOf(
            WhatsAppCategory.IMAGES,
            WhatsAppCategory.VIDEOS,
            WhatsAppCategory.GIFS,
            WhatsAppCategory.STATUSES
        )
        _whatsappVisualMedia.value = installations.flatMap { inst ->
            allVisualCategories.flatMap { cat ->
                inst.filesByCategory[cat].orEmpty().map { it.toMediaItem() }
            }
        }

        val mediaCategories = setOf(
            WhatsAppCategory.IMAGES,
            WhatsAppCategory.VIDEOS,
            WhatsAppCategory.GIFS
        )
        val waItems = installations.flatMap { inst ->
            mediaCategories.flatMap { cat -> inst.filesByCategory[cat].orEmpty() }
        }
        _latestWhatsAppItems.value = waItems
        recomputeIfReady()
    }

    private suspend fun recomputeIfReady() {
        val gal = _latestGalleryItems.value
        val wa = _latestWhatsAppItems.value
        if (gal.isEmpty() || wa.isEmpty()) {
            _report.value = CrossSourceMatchReport()
            return
        }
        _report.value = match(gal, wa)
    }

    suspend fun match(
        galleryItems: List<MediaItem>,
        whatsappItems: List<WhatsAppFileItem>
    ): CrossSourceMatchReport = withContext(Dispatchers.IO) {
        if (galleryItems.isEmpty() || whatsappItems.isEmpty()) {
            return@withContext CrossSourceMatchReport()
        }

        val cacheMap = fileHashCacheDao.getAll().associateBy { it.fileKey }.toMutableMap()
        val newEntries = mutableListOf<FileHashCacheEntity>()

        // 1. Tier 1: size-matched MD5 across Gallery + WhatsApp
        val allSizePairs = buildList {
            galleryItems.forEach { add(it.fileKey to it.sizeBytes) }
            whatsappItems.forEach { add(it.fileKey to it.sizeBytes) }
        }
        val duplicateSizes = allSizePairs
            .groupBy { it.second }
            .filter { (size, list) -> size > 0L && list.size > 1 }
            .keys

        suspend fun resolveMd5(fileKey: String, path: String, sizeBytes: Long, modified: Long): String? {
            if (sizeBytes !in duplicateSizes) return cacheMap[fileKey]?.md5
            val cached = cacheMap[fileKey]
            if (cached != null &&
                cached.sizeBytes == sizeBytes &&
                cached.lastModified == modified &&
                !cached.md5.isNullOrBlank()
            ) {
                return cached.md5
            }
            val computed = WhatsAppScanner.computeMd5(File(path)) ?: return null
            val updated = FileHashCacheEntity(
                fileKey = fileKey,
                sizeBytes = sizeBytes,
                lastModified = modified,
                md5 = computed,
                dHash = cached?.dHash,
                blurScore = cached?.blurScore,
                brightness = cached?.brightness
            )
            cacheMap[fileKey] = updated
            newEntries.add(updated)
            return computed
        }

        // 2. Resolve dHash + dimensions/duration for Gallery & WhatsApp candidates
        val galleryCandidates = mutableListOf<CrossSourceCandidate>()
        for (item in galleryItems) {
            currentCoroutineContext().ensureActive()
            val isVideo = item.mediaType == MediaType.VIDEO
            val md5 = resolveMd5(item.fileKey, item.filePath, item.sizeBytes, item.dateModifiedMillis)
            val cached = cacheMap[item.fileKey]

            var dHash = if (cached != null && cached.sizeBytes == item.sizeBytes && cached.lastModified == item.dateModifiedMillis) {
                cached.dHash
            } else null
            var durationMs = item.durationMs

            if (dHash == null) {
                if (!isVideo) {
                    val imgInfo = computeImageDHashAndSize(File(item.filePath))
                    if (imgInfo != null) {
                        dHash = imgInfo.dHash
                        val updated = FileHashCacheEntity(
                            fileKey = item.fileKey,
                            sizeBytes = item.sizeBytes,
                            lastModified = item.dateModifiedMillis,
                            md5 = md5 ?: cached?.md5,
                            dHash = dHash,
                            blurScore = cached?.blurScore,
                            brightness = cached?.brightness
                        )
                        cacheMap[item.fileKey] = updated
                        newEntries.add(updated)
                    }
                } else {
                    val vidInfo = computeVideoKeyframeDHash(item.filePath, durationMs)
                    if (vidInfo != null) {
                        dHash = vidInfo.first
                        if (durationMs <= 0L) durationMs = vidInfo.second
                        val updated = FileHashCacheEntity(
                            fileKey = item.fileKey,
                            sizeBytes = item.sizeBytes,
                            lastModified = item.dateModifiedMillis,
                            md5 = md5 ?: cached?.md5,
                            dHash = dHash,
                            blurScore = cached?.blurScore,
                            brightness = cached?.brightness
                        )
                        cacheMap[item.fileKey] = updated
                        newEntries.add(updated)
                    }
                }
            }

            galleryCandidates.add(
                CrossSourceCandidate(
                    fileKey = item.fileKey,
                    sizeBytes = item.sizeBytes,
                    md5 = md5,
                    dHash = dHash,
                    width = item.width,
                    height = item.height,
                    durationMs = durationMs,
                    isVideo = isVideo
                )
            )
        }

        val whatsappCandidates = mutableListOf<CrossSourceCandidate>()
        val waMediaByKey = mutableMapOf<String, MediaItem>()

        for (wa in whatsappItems) {
            currentCoroutineContext().ensureActive()
            val isVideo = wa.category == WhatsAppCategory.VIDEOS ||
                wa.extension in setOf("mp4", "3gp", "mkv", "webm", "mov")
            val md5 = resolveMd5(wa.fileKey, wa.filePath, wa.sizeBytes, wa.lastModifiedMillis)
            val cached = cacheMap[wa.fileKey]

            var dHash = if (cached != null && cached.sizeBytes == wa.sizeBytes && cached.lastModified == wa.lastModifiedMillis) {
                cached.dHash
            } else null
            var w = 0
            var h = 0
            var durationMs = 0L

            if (!isVideo) {
                val imgInfo = computeImageDHashAndSize(File(wa.filePath), skipDHash = dHash != null)
                if (imgInfo != null) {
                    w = imgInfo.width
                    h = imgInfo.height
                    if (dHash == null && imgInfo.dHash != null) {
                        dHash = imgInfo.dHash
                        val updated = FileHashCacheEntity(
                            fileKey = wa.fileKey,
                            sizeBytes = wa.sizeBytes,
                            lastModified = wa.lastModifiedMillis,
                            md5 = md5 ?: cached?.md5,
                            dHash = dHash,
                            blurScore = cached?.blurScore,
                            brightness = cached?.brightness
                        )
                        cacheMap[wa.fileKey] = updated
                        newEntries.add(updated)
                    }
                }
            } else {
                val vidInfo = computeVideoKeyframeDHash(wa.filePath, 0L, skipDHash = dHash != null)
                if (vidInfo != null) {
                    if (dHash == null) {
                        dHash = vidInfo.first
                        val updated = FileHashCacheEntity(
                            fileKey = wa.fileKey,
                            sizeBytes = wa.sizeBytes,
                            lastModified = wa.lastModifiedMillis,
                            md5 = md5 ?: cached?.md5,
                            dHash = dHash,
                            blurScore = cached?.blurScore,
                            brightness = cached?.brightness
                        )
                        cacheMap[wa.fileKey] = updated
                        newEntries.add(updated)
                    }
                    durationMs = vidInfo.second
                }
            }

            waMediaByKey[wa.fileKey] = wa.toMediaItem().copy(
                width = w,
                height = h,
                durationMs = durationMs
            )
            whatsappCandidates.add(
                CrossSourceCandidate(
                    fileKey = wa.fileKey,
                    sizeBytes = wa.sizeBytes,
                    md5 = md5,
                    dHash = dHash,
                    width = w,
                    height = h,
                    durationMs = durationMs,
                    isVideo = isVideo
                )
            )
        }

        if (newEntries.isNotEmpty()) {
            fileHashCacheDao.upsertAll(newEntries)
        }

        val rawMatches = ImageAnalysisMath.matchCrossSourceDuplicates(
            galleryCandidates = galleryCandidates,
            whatsappCandidates = whatsappCandidates
        )

        val galleryMap = galleryItems.associateBy { it.fileKey }
        val waMap = whatsappItems.associateBy { it.fileKey }

        val pairs = rawMatches.mapNotNull { m ->
            val gal = galleryMap[m.galleryFileKey] ?: return@mapNotNull null
            val wa = waMap[m.whatsappFileKey] ?: return@mapNotNull null
            val waMedia = waMediaByKey[m.whatsappFileKey] ?: wa.toMediaItem()
            CrossSourceDuplicatePair(
                galleryOriginal = gal,
                whatsappCopy = waMedia,
                whatsappFileItem = wa,
                reason = m.reason,
                hammingDistance = m.hammingDistance
            )
        }.sortedByDescending { it.whatsappFileItem.sizeBytes }

        CrossSourceMatchReport(
            pairs = pairs,
            matchesByWhatsappKey = pairs.associateBy { it.whatsappFileItem.fileKey }
        )
    }

    private data class DecodedImageInfo(
        val width: Int,
        val height: Int,
        val dHash: Long?
    )

    private fun computeImageDHashAndSize(file: File, skipDHash: Boolean = false): DecodedImageInfo? {
        if (!file.exists() || !file.isFile) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val origW = bounds.outWidth
            val origH = bounds.outHeight
            if (origW <= 0 || origH <= 0) return@runCatching null
            if (skipDHash) {
                return@runCatching DecodedImageInfo(origW, origH, null)
            }

            var sampleSize = 1
            while (origW / sampleSize > 256) {
                sampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeFile(file.absolutePath, opts)
                ?: return@runCatching DecodedImageInfo(origW, origH, null)
            try {
                val scaled9x8 = Bitmap.createScaledBitmap(decoded, 9, 8, true)
                val pixels9x8 = IntArray(9 * 8)
                scaled9x8.getPixels(pixels9x8, 0, 9, 0, 0, 9, 8)
                val dHash = ImageAnalysisMath.computeDHashFrom9x8Pixels(pixels9x8)
                scaled9x8.recycle()
                DecodedImageInfo(origW, origH, dHash)
            } finally {
                decoded.recycle()
            }
        }.getOrNull()
    }

    private fun computeVideoKeyframeDHash(
        filePath: String,
        knownDurationMs: Long,
        skipDHash: Boolean = false
    ): Pair<Long, Long>? {
        val file = File(filePath)
        if (!file.exists() || !file.isFile) return null
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(filePath)
            val durStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            val durationMs = durStr?.toLongOrNull()?.takeIf { it > 0L } ?: knownDurationMs
            if (skipDHash) {
                return null
            }
            val sampleUs = if (durationMs > 2000L) {
                (durationMs * 200L) // 20% in microseconds (ms * 1000 * 0.2)
            } else {
                1_000_000L.coerceAtMost(durationMs * 500L)
            }
            val frame = retriever.getFrameAtTime(sampleUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: return null
            try {
                val scaled9x8 = Bitmap.createScaledBitmap(frame, 9, 8, true)
                val pixels9x8 = IntArray(9 * 8)
                scaled9x8.getPixels(pixels9x8, 0, 9, 0, 0, 9, 8)
                val dHash = ImageAnalysisMath.computeDHashFrom9x8Pixels(pixels9x8)
                scaled9x8.recycle()
                dHash to durationMs
            } finally {
                frame.recycle()
            }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }
}
