package com.personal.cleandeck

import com.personal.cleandeck.data.scanner.ImageAnalysisMath
import com.personal.cleandeck.data.scanner.WhatsAppScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SmartAnalyzerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun sizeGroupingSkipsUniqueSizesAndGroupsIdenticalMd5() {
        val fileA = tempFolder.newFile("a.bin").apply { writeBytes(byteArrayOf(1, 2, 3, 4, 5)) }
        val fileB = tempFolder.newFile("b.bin").apply { writeBytes(byteArrayOf(1, 2, 3, 4, 5)) }
        val fileC = tempFolder.newFile("c.bin").apply { writeBytes(byteArrayOf(9, 8, 7, 6, 5)) }
        val fileUnique = tempFolder.newFile("unique.bin").apply { writeBytes(byteArrayOf(1, 2, 3)) }

        val allFiles = listOf(fileA, fileB, fileC, fileUnique)
        val candidates = ImageAnalysisMath.findSizeDuplicateCandidates(allFiles) { it.length() }

        // Only the 5-byte group should be present; the 3-byte file is never hashed
        assertEquals(1, candidates.size)
        val fiveByteFiles = candidates[5L].orEmpty()
        assertEquals(3, fiveByteFiles.size)
        assertTrue(fiveByteFiles.none { it.name == "unique.bin" })

        val md5A = WhatsAppScanner.computeMd5(fileA)
        val md5B = WhatsAppScanner.computeMd5(fileB)
        val md5C = WhatsAppScanner.computeMd5(fileC)

        assertEquals(md5A, md5B)
        assertNotEquals(md5A, md5C)
    }

    @Test
    fun dHashAndHammingDistanceClusterNearDuplicates() {
        // Horizontal bright-to-dark gradient (9x8)
        val grad1 = IntArray(9 * 8) { idx ->
            val x = idx % 9
            val v = (255 - x * 28).coerceIn(0, 255)
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        // Nearly identical gradient (tiny perturbation in one pixel)
        val grad2 = grad1.copyOf().apply {
            this[9 * 3 + 4] = (0xFF shl 24) or (200 shl 16) or (200 shl 8) or 200
        }
        // Opposite dark-to-bright gradient
        val inverted = IntArray(9 * 8) { idx ->
            val x = idx % 9
            val v = (x * 28).coerceIn(0, 255)
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }

        val h1 = ImageAnalysisMath.computeDHashFrom9x8Pixels(grad1)
        val h2 = ImageAnalysisMath.computeDHashFrom9x8Pixels(grad2)
        val hInv = ImageAnalysisMath.computeDHashFrom9x8Pixels(inverted)

        val nearDist = ImageAnalysisMath.hammingDistance(h1, h2)
        val farDist = ImageAnalysisMath.hammingDistance(h1, hInv)

        assertTrue("Expected near distance <= 4, got $nearDist", nearDist <= 4)
        assertTrue("Expected far distance >= 40, got $farDist", farDist >= 40)

        val entries = listOf(
            "shot1" to h1,
            "shot2" to h2,
            "other" to hInv
        )
        val clusters = ImageAnalysisMath.clusterByDHash(entries, { it.second }, maxDistance = 8)
        assertEquals(1, clusters.size)
        assertEquals(setOf("shot1", "shot2"), clusters.first().map { it.first }.toSet())
    }

    @Test
    fun laplacianVarianceAndLuminanceDetectBlurAndDarkness() {
        val w = 32
        val h = 32

        // Flat dark image (luminance = 10)
        val darkFlat = IntArray(w * h) { (0xFF shl 24) or (10 shl 16) or (10 shl 8) or 10 }
        // Flat bright image (luminance = 220)
        val brightFlat = IntArray(w * h) { (0xFF shl 24) or (220 shl 16) or (220 shl 8) or 220 }
        // Sharp checkerboard image (alternating 0 and 255)
        val sharpChecker = IntArray(w * h) { idx ->
            val x = idx % w
            val y = idx / w
            val v = if ((x + y) % 2 == 0) 255 else 0
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }

        val darkMetrics = ImageAnalysisMath.computeQualityMetrics(darkFlat, w, h)
        val brightMetrics = ImageAnalysisMath.computeQualityMetrics(brightFlat, w, h)
        val sharpMetrics = ImageAnalysisMath.computeQualityMetrics(sharpChecker, w, h)

        assertEquals(0f, darkMetrics.laplacianVariance, 0.01f)
        assertTrue("Dark luminance should be ~10", darkMetrics.averageLuminance < 15f)
        assertTrue("Bright luminance should be ~220", brightMetrics.averageLuminance > 200f)
        assertTrue(
            "Sharp checkerboard variance (${sharpMetrics.laplacianVariance}) must dwarf flat (${brightMetrics.laplacianVariance})",
            sharpMetrics.laplacianVariance > 1000f
        )
    }
}
