package com.personal.cleandeck.data.scanner

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.personal.cleandeck.data.local.BlurSensitivity
import com.personal.cleandeck.data.local.FileHashCacheDao
import com.personal.cleandeck.data.local.FileHashCacheEntity
import com.personal.cleandeck.domain.MediaItem
import com.personal.cleandeck.domain.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File

data class ExactDuplicateGroup(
    val md5: String,
    val sizeBytes: Long,
    val items: List<MediaItem>
)

data class BurstClusterGroup(
    val clusterId: String,
    val items: List<MediaItem>, // sorted sharpest-first
    val sharpestFileKey: String
)

data class SmartAnalysisResult(
    val enrichedItems: List<MediaItem>,
    val exactDuplicates: List<ExactDuplicateGroup>,
    val burstClusters: List<BurstClusterGroup>,
    val blurryOrDarkItems: List<MediaItem>
)

class SmartMediaAnalyzer(
    private val fileHashCacheDao: FileHashCacheDao
) {

    suspend fun analyze(
        items: List<MediaItem>,
        sensitivity: BlurSensitivity,
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> }
    ): SmartAnalysisResult = withContext(Dispatchers.IO) {
        if (items.isEmpty()) {
            return@withContext SmartAnalysisResult(emptyList(), emptyList(), emptyList(), emptyList())
        }

        val cacheMap = fileHashCacheDao.getAll().associateBy { it.fileKey }.toMutableMap()
        val newCacheEntries = mutableListOf<FileHashCacheEntity>()

        // Step 1: Identify size-matched candidates for MD5 exact duplicate detection
        val sizeCandidates = ImageAnalysisMath.findSizeDuplicateCandidates(items) { it.sizeBytes }
        val sizeCandidateKeys = sizeCandidates.values.flatten().map { it.fileKey }.toSet()

        val imageItems = items.filter { it.mediaType == MediaType.IMAGE }
        val totalWork = (sizeCandidateKeys.size + imageItems.size).coerceAtLeast(1)
        var doneWork = 0

        // Compute MD5 only for size-matched files (using cache when size + lastModified match)
        val md5ByKey = mutableMapOf<String, String>()
        for (item in items) {
            if (item.fileKey !in sizeCandidateKeys) continue
            currentCoroutineContext().ensureActive()

            val cached = cacheMap[item.fileKey]
            val md5 = if (cached != null &&
                cached.sizeBytes == item.sizeBytes &&
                cached.lastModified == item.dateModifiedMillis &&
                !cached.md5.isNullOrBlank()
            ) {
                cached.md5
            } else {
                WhatsAppScanner.computeMd5(File(item.filePath))?.also { computed ->
                    val updated = FileHashCacheEntity(
                        fileKey = item.fileKey,
                        sizeBytes = item.sizeBytes,
                        lastModified = item.dateModifiedMillis,
                        md5 = computed,
                        dHash = cached?.dHash,
                        blurScore = cached?.blurScore,
                        brightness = cached?.brightness
                    )
                    cacheMap[item.fileKey] = updated
                    newCacheEntries.add(updated)
                }
            }
            if (md5 != null) {
                md5ByKey[item.fileKey] = md5
            }
            doneWork++
            if (doneWork % 10 == 0 || doneWork == totalWork) {
                onProgress(doneWork, totalWork)
            }
        }

        // Step 2: Compute dHash + Laplacian blurScore + luminance for images (cached incrementally)
        val dHashByKey = mutableMapOf<String, Long>()
        val blurByKey = mutableMapOf<String, Float>()
        val brightnessByKey = mutableMapOf<String, Float>()

        for (item in imageItems) {
            currentCoroutineContext().ensureActive()
            val cached = cacheMap[item.fileKey]
            if (cached != null &&
                cached.sizeBytes == item.sizeBytes &&
                cached.lastModified == item.dateModifiedMillis &&
                cached.dHash != null &&
                cached.blurScore != null &&
                cached.brightness != null
            ) {
                dHashByKey[item.fileKey] = cached.dHash
                blurByKey[item.fileKey] = cached.blurScore
                brightnessByKey[item.fileKey] = cached.brightness
            } else {
                val analyzed = analyzeImageFile(File(item.filePath))
                if (analyzed != null) {
                    val (dHash, metrics) = analyzed
                    dHashByKey[item.fileKey] = dHash
                    blurByKey[item.fileKey] = metrics.laplacianVariance
                    brightnessByKey[item.fileKey] = metrics.averageLuminance

                    val updated = FileHashCacheEntity(
                        fileKey = item.fileKey,
                        sizeBytes = item.sizeBytes,
                        lastModified = item.dateModifiedMillis,
                        md5 = cached?.md5 ?: md5ByKey[item.fileKey],
                        dHash = dHash,
                        blurScore = metrics.laplacianVariance,
                        brightness = metrics.averageLuminance
                    )
                    cacheMap[item.fileKey] = updated
                    newCacheEntries.add(updated)
                }
            }
            doneWork++
            if (doneWork % 12 == 0 || doneWork == totalWork) {
                onProgress(doneWork, totalWork)
            }
        }

        if (newCacheEntries.isNotEmpty()) {
            fileHashCacheDao.upsertAll(newCacheEntries)
        }

        // Build exact duplicate groups
        val dupeGroupsMap = items
            .mapNotNull { item -> md5ByKey[item.fileKey]?.let { it to item } }
            .groupBy({ it.first }, { it.second })
            .filterValues { it.size > 1 }

        val dupeKeysToGroup = mutableMapOf<String, String>()
        dupeGroupsMap.forEach { (md5, group) ->
            group.forEach { dupeKeysToGroup[it.fileKey] = md5 }
        }

        // Build burst / near-duplicate clusters via dHash
        val rawClusters = ImageAnalysisMath.clusterByDHash(
            items = imageItems,
            dHashSelector = { dHashByKey[it.fileKey] },
            maxDistance = 8
        )
        val burstKeyToClusterId = mutableMapOf<String, String>()
        rawClusters.forEachIndexed { idx, cluster ->
            val id = "burst_${idx}_${cluster.first().fileKey.hashCode()}"
            cluster.forEach { burstKeyToClusterId[it.fileKey] = id }
        }

        // Enrich all items
        val enriched = items.map { item ->
            val blur = blurByKey[item.fileKey]
            val bright = brightnessByKey[item.fileKey]
            val flagged = if (item.mediaType == MediaType.IMAGE && blur != null && bright != null) {
                blur < sensitivity.blurThreshold || bright < sensitivity.darkThreshold
            } else {
                false
            }
            item.copy(
                duplicateGroupId = dupeKeysToGroup[item.fileKey],
                burstGroupId = burstKeyToClusterId[item.fileKey],
                blurScore = blur,
                brightness = bright,
                isFlaggedBlurOrDark = flagged
            )
        }

        val enrichedByKey = enriched.associateBy { it.fileKey }

        val exactDuplicates = dupeGroupsMap.entries
            .map { (md5, group) ->
                val resolved = group.mapNotNull { enrichedByKey[it.fileKey] }
                    .sortedByDescending { it.dateModifiedMillis }
                ExactDuplicateGroup(
                    md5 = md5,
                    sizeBytes = resolved.firstOrNull()?.sizeBytes ?: 0L,
                    items = resolved
                )
            }
            .sortedByDescending { it.sizeBytes * (it.items.size - 1) }

        val burstClusters = rawClusters.mapIndexedNotNull { idx, cluster ->
            val resolved = cluster.mapNotNull { enrichedByKey[it.fileKey] }
                .sortedByDescending { it.blurScore ?: 0f }
            if (resolved.size < 2) return@mapIndexedNotNull null
            val sharpest = resolved.first().fileKey
            BurstClusterGroup(
                clusterId = "burst_$idx",
                items = resolved,
                sharpestFileKey = sharpest
            )
        }

        val blurryOrDark = enriched.filter { it.isFlaggedBlurOrDark }

        onProgress(totalWork, totalWork)

        SmartAnalysisResult(
            enrichedItems = enriched,
            exactDuplicates = exactDuplicates,
            burstClusters = burstClusters,
            blurryOrDarkItems = blurryOrDark
        )
    }

    private fun analyzeImageFile(file: File): Pair<Long, ImageQualityMetrics>? {
        if (!file.exists() || !file.isFile) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

            var sampleSize = 1
            while (bounds.outWidth / sampleSize > 512) {
                sampleSize *= 2
            }

            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return@runCatching null
            try {
                // Downscale to ~256px wide for Laplacian & luminance
                val targetW = 256.coerceAtMost(decoded.width).coerceAtLeast(16)
                val targetH = ((decoded.height.toFloat() / decoded.width.toFloat()) * targetW)
                    .toInt()
                    .coerceAtLeast(16)
                val scaled256 = if (decoded.width != targetW) {
                    Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
                } else {
                    decoded
                }
                val pixels256 = IntArray(scaled256.width * scaled256.height)
                scaled256.getPixels(pixels256, 0, scaled256.width, 0, 0, scaled256.width, scaled256.height)
                val metrics = ImageAnalysisMath.computeQualityMetrics(pixels256, scaled256.width, scaled256.height)
                if (scaled256 !== decoded) scaled256.recycle()

                // Downscale to 9x8 for dHash
                val scaled9x8 = Bitmap.createScaledBitmap(decoded, 9, 8, true)
                val pixels9x8 = IntArray(9 * 8)
                scaled9x8.getPixels(pixels9x8, 0, 9, 0, 0, 9, 8)
                val dHash = ImageAnalysisMath.computeDHashFrom9x8Pixels(pixels9x8)
                scaled9x8.recycle()

                dHash to metrics
            } finally {
                decoded.recycle()
            }
        }.getOrNull()
    }
}
