package com.personal.cleandeck.data.scanner

import kotlin.math.abs
import kotlin.math.max

data class ImageQualityMetrics(
    val laplacianVariance: Float,
    val averageLuminance: Float
)

data class CrossSourceCandidate(
    val fileKey: String,
    val sizeBytes: Long,
    val md5: String?,
    val dHash: Long?,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val isVideo: Boolean
)

enum class CrossSourceMatchReason(val label: String) {
    EXACT_MD5("Exact Match"),
    PERCEPTUAL_IMAGE("Visual Match"),
    PERCEPTUAL_VIDEO("Video Keyframe Match")
}

data class CrossSourceCandidateMatch(
    val galleryFileKey: String,
    val whatsappFileKey: String,
    val reason: CrossSourceMatchReason,
    val hammingDistance: Int
)

object ImageAnalysisMath {

    /**
     * Computes 64-bit horizontal difference hash (dHash) from a 9x8 ARGB pixel array.
     * For each of the 8 rows, compares adjacent pixels (x vs x+1) across 8 pairs = 64 bits.
     */
    fun computeDHashFrom9x8Pixels(pixels9x8: IntArray): Long {
        require(pixels9x8.size >= 9 * 8) { "Expected at least 72 pixels for 9x8 dHash" }
        var hash = 0L
        var bitIndex = 0
        for (y in 0 until 8) {
            val rowOffset = y * 9
            var prevLum = luminance(pixels9x8[rowOffset])
            for (x in 0 until 8) {
                val nextLum = luminance(pixels9x8[rowOffset + x + 1])
                if (prevLum > nextLum) {
                    hash = hash or (1L shl bitIndex)
                }
                prevLum = nextLum
                bitIndex++
            }
        }
        return hash
    }

    fun hammingDistance(a: Long, b: Long): Int {
        return java.lang.Long.bitCount(a xor b)
    }

    /**
     * Returns true if both dimensions are known and their aspect ratios agree within [maxRelativeDiff] (default 6%).
     * If dimensions are unavailable for either side, returns true so dHash decides.
     */
    fun aspectRatiosMatch(
        w1: Int,
        h1: Int,
        w2: Int,
        h2: Int,
        maxRelativeDiff: Float = 0.06f
    ): Boolean {
        if (w1 <= 0 || h1 <= 0 || w2 <= 0 || h2 <= 0) return true
        val r1 = w1.toFloat() / h1.toFloat()
        val r2 = w2.toFloat() / h2.toFloat()
        val denom = max(r1, r2).coerceAtLeast(0.001f)
        return abs(r1 - r2) / denom <= maxRelativeDiff
    }

    /**
     * Two-tier cross-source matcher:
     * Tier 1: Exact sizeBytes + md5 match.
     * Tier 2 (Images): dHash Hamming distance <= [maxImageHamming] AND aspect ratio within 6%.
     * Tier 2 (Videos): duration within [maxVideoDurationDiffMs] AND keyframe dHash <= [maxVideoHamming].
     * Always designates the highest-resolution Gallery item as the Original (Keep).
     */
    fun matchCrossSourceDuplicates(
        galleryCandidates: List<CrossSourceCandidate>,
        whatsappCandidates: List<CrossSourceCandidate>,
        maxImageHamming: Int = 8,
        maxVideoHamming: Int = 10,
        maxVideoDurationDiffMs: Long = 1500L
    ): List<CrossSourceCandidateMatch> {
        if (galleryCandidates.isEmpty() || whatsappCandidates.isEmpty()) return emptyList()

        val matches = mutableListOf<CrossSourceCandidateMatch>()
        val matchedWhatsappKeys = mutableSetOf<String>()

        // Index Gallery candidates by (sizeBytes, md5) for O(1) Tier 1 lookup, preferring highest resolution
        val gallerySortedByRes = galleryCandidates.sortedByDescending { it.width.toLong() * it.height.toLong() }
        val galleryBySizeAndMd5 = gallerySortedByRes
            .filter { !it.md5.isNullOrBlank() }
            .groupBy { it.sizeBytes to it.md5!! }

        for (wa in whatsappCandidates) {
            val md5 = wa.md5
            if (!md5.isNullOrBlank()) {
                val exactGallery = galleryBySizeAndMd5[wa.sizeBytes to md5]?.firstOrNull()
                if (exactGallery != null) {
                    matches.add(
                        CrossSourceCandidateMatch(
                            galleryFileKey = exactGallery.fileKey,
                            whatsappFileKey = wa.fileKey,
                            reason = CrossSourceMatchReason.EXACT_MD5,
                            hammingDistance = 0
                        )
                    )
                    matchedWhatsappKeys.add(wa.fileKey)
                    continue
                }
            }
        }

        val galleryImages = gallerySortedByRes.filter { !it.isVideo && it.dHash != null }
        val galleryVideos = gallerySortedByRes.filter { it.isVideo && it.dHash != null }

        for (wa in whatsappCandidates) {
            if (wa.fileKey in matchedWhatsappKeys) continue
            val waHash = wa.dHash ?: continue

            if (!wa.isVideo) {
                var bestGallery: CrossSourceCandidate? = null
                var bestDist = Int.MAX_VALUE
                for (gal in galleryImages) {
                    val galHash = gal.dHash ?: continue
                    val dist = hammingDistance(waHash, galHash)
                    if (dist <= maxImageHamming &&
                        aspectRatiosMatch(wa.width, wa.height, gal.width, gal.height)
                    ) {
                        if (dist < bestDist ||
                            (dist == bestDist &&
                                (gal.width.toLong() * gal.height) > ((bestGallery?.width?.toLong() ?: 0L) * (bestGallery?.height ?: 0)))
                        ) {
                            bestDist = dist
                            bestGallery = gal
                        }
                    }
                }
                if (bestGallery != null) {
                    matches.add(
                        CrossSourceCandidateMatch(
                            galleryFileKey = bestGallery.fileKey,
                            whatsappFileKey = wa.fileKey,
                            reason = CrossSourceMatchReason.PERCEPTUAL_IMAGE,
                            hammingDistance = bestDist
                        )
                    )
                    matchedWhatsappKeys.add(wa.fileKey)
                }
            } else {
                var bestGallery: CrossSourceCandidate? = null
                var bestDist = Int.MAX_VALUE
                for (gal in galleryVideos) {
                    val galHash = gal.dHash ?: continue
                    val durOk = wa.durationMs <= 0L || gal.durationMs <= 0L ||
                        abs(wa.durationMs - gal.durationMs) <= maxVideoDurationDiffMs
                    if (!durOk) continue
                    val dist = hammingDistance(waHash, galHash)
                    if (dist <= maxVideoHamming && dist < bestDist) {
                        bestDist = dist
                        bestGallery = gal
                    }
                }
                if (bestGallery != null) {
                    matches.add(
                        CrossSourceCandidateMatch(
                            galleryFileKey = bestGallery.fileKey,
                            whatsappFileKey = wa.fileKey,
                            reason = CrossSourceMatchReason.PERCEPTUAL_VIDEO,
                            hammingDistance = bestDist
                        )
                    )
                    matchedWhatsappKeys.add(wa.fileKey)
                }
            }
        }

        return matches
    }

    /**
     * Computes Laplacian variance (sharpness) and mean luminance (0..255) on an ARGB pixel buffer.
     * Higher Laplacian variance = sharper edges; low variance = blurry/flat image.
     */
    fun computeQualityMetrics(pixels: IntArray, width: Int, height: Int): ImageQualityMetrics {
        if (width < 3 || height < 3 || pixels.size < width * height) {
            return ImageQualityMetrics(laplacianVariance = 0f, averageLuminance = 0f)
        }

        val total = width * height
        val lum = FloatArray(total)
        var lumSum = 0.0
        for (i in 0 until total) {
            val l = luminance(pixels[i])
            lum[i] = l
            lumSum += l
        }
        val avgLum = (lumSum / total).toFloat()

        val interiorCount = (width - 2) * (height - 2)
        val laplacianValues = FloatArray(interiorCount)
        var lapSum = 0.0
        var idx = 0
        for (y in 1 until height - 1) {
            val row = y * width
            for (x in 1 until width - 1) {
                val center = lum[row + x]
                val lap = -4f * center +
                    lum[row + x - 1] +
                    lum[row + x + 1] +
                    lum[row - width + x] +
                    lum[row + width + x]
                laplacianValues[idx++] = lap
                lapSum += lap
            }
        }

        val meanLap = lapSum / interiorCount
        var varSum = 0.0
        for (i in 0 until interiorCount) {
            val d = laplacianValues[i] - meanLap
            varSum += d * d
        }
        val variance = (varSum / interiorCount).toFloat()

        return ImageQualityMetrics(
            laplacianVariance = variance,
            averageLuminance = avgLum
        )
    }

    /**
     * Groups size-matched keys before hashing so unique-size files are never hashed.
     */
    fun <T> findSizeDuplicateCandidates(
        items: List<T>,
        sizeSelector: (T) -> Long
    ): Map<Long, List<T>> {
        return items
            .groupBy(sizeSelector)
            .filter { (size, group) -> size > 0L && group.size > 1 }
    }

    /**
     * Clusters items by dHash Hamming distance <= maxDistance (connected components).
     */
    fun <T> clusterByDHash(
        items: List<T>,
        dHashSelector: (T) -> Long?,
        maxDistance: Int = 8
    ): List<List<T>> {
        val withHash = items.mapNotNull { item ->
            val h = dHashSelector(item) ?: return@mapNotNull null
            item to h
        }
        if (withHash.size < 2) return emptyList()

        val visited = BooleanArray(withHash.size)
        val clusters = mutableListOf<List<T>>()

        for (i in withHash.indices) {
            if (visited[i]) continue
            visited[i] = true
            val queue = ArrayDeque<Int>()
            queue.add(i)
            val component = mutableListOf(withHash[i].first)

            while (queue.isNotEmpty()) {
                val curr = queue.removeFirst()
                val currHash = withHash[curr].second
                for (j in withHash.indices) {
                    if (!visited[j]) {
                        val dist = hammingDistance(currHash, withHash[j].second)
                        if (dist <= maxDistance) {
                            visited[j] = true
                            queue.add(j)
                            component.add(withHash[j].first)
                        }
                    }
                }
            }

            if (component.size > 1) {
                clusters.add(component)
            }
        }
        return clusters
    }

    private fun luminance(argb: Int): Float {
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        return 0.299f * r + 0.587f * g + 0.114f * b
    }
}
