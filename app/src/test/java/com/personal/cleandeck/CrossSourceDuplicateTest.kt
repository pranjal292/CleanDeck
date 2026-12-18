package com.personal.cleandeck

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.personal.cleandeck.data.scanner.CrossSourceCandidate
import com.personal.cleandeck.data.scanner.CrossSourceMatchReason
import com.personal.cleandeck.data.scanner.ImageAnalysisMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
class CrossSourceDuplicateTest {

    private fun computeBitmapDHash(bitmap: Bitmap): Long {
        val scaled = Bitmap.createScaledBitmap(bitmap, 9, 8, true)
        val pixels = IntArray(9 * 8)
        scaled.getPixels(pixels, 0, 9, 0, 0, 9, 8)
        if (scaled !== bitmap) scaled.recycle()
        return ImageAnalysisMath.computeDHashFrom9x8Pixels(pixels)
    }

    @Test
    fun resizedRecompressedJpegMatchesGalleryOriginalAndPrioritizesGallery() {
        // Create a rich synthetic 800x600 natural-style "Gallery Camera Original" bitmap
        // with smooth gradients and distinct photographic regions
        val original = Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(800 * 600)
        for (y in 0 until 600) {
            for (x in 0 until 800) {
                val r = ((255 * (800 - x)) / 800).coerceIn(0, 255)
                val g = ((220 * (600 - y)) / 600).coerceIn(0, 255)
                val b = ((180 * x) / 800 + (60 * y) / 600).coerceIn(0, 255)
                pixels[y * 800 + x] = Color.rgb(r, g, b)
            }
        }
        original.setPixels(pixels, 0, 800, 0, 0, 800, 600)
        val canvas = Canvas(original)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = Color.WHITE
        canvas.drawCircle(200f, 180f, 110f, paint)
        paint.color = Color.rgb(18, 28, 65)
        canvas.drawRect(440f, 300f, 740f, 560f, paint)

        // Simulate WhatsApp compression: resize down to 576x432 + JPEG quality 65 re-compression
        val resized = Bitmap.createScaledBitmap(original, 576, 432, true)
        val baos = ByteArrayOutputStream()
        resized.compress(Bitmap.CompressFormat.JPEG, 65, baos)
        val jpegBytes = baos.toByteArray()
        val whatsappDecoded = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size)

        val galleryHash = computeBitmapDHash(original)
        val whatsappHash = computeBitmapDHash(whatsappDecoded)

        val dist = ImageAnalysisMath.hammingDistance(galleryHash, whatsappHash)
        assertTrue("Expected perceptual Hamming distance <= 8 after resize/JPEG, got $dist", dist <= 8)

        val galleryCandidates = listOf(
            CrossSourceCandidate(
                fileKey = "/storage/emulated/0/DCIM/Camera/IMG_20261218.jpg",
                sizeBytes = 3_400_000L,
                md5 = "gallery_md5_abc",
                dHash = galleryHash,
                width = original.width,
                height = original.height,
                durationMs = 0L,
                isVideo = false
            )
        )
        val whatsappCandidates = listOf(
            CrossSourceCandidate(
                fileKey = "/storage/emulated/0/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/Sent/IMG-20261218-WA0001.jpg",
                sizeBytes = jpegBytes.size.toLong(),
                md5 = "wa_recompressed_md5_xyz", // different MD5!
                dHash = whatsappHash,
                width = whatsappDecoded.width,
                height = whatsappDecoded.height,
                durationMs = 0L,
                isVideo = false
            )
        )

        val matches = ImageAnalysisMath.matchCrossSourceDuplicates(galleryCandidates, whatsappCandidates)
        assertEquals(1, matches.size)
        val match = matches.first()
        assertEquals("/storage/emulated/0/DCIM/Camera/IMG_20261218.jpg", match.galleryFileKey)
        assertEquals(
            "/storage/emulated/0/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/Sent/IMG-20261218-WA0001.jpg",
            match.whatsappFileKey
        )
        assertEquals(CrossSourceMatchReason.PERCEPTUAL_IMAGE, match.reason)

        original.recycle()
        resized.recycle()
        whatsappDecoded.recycle()
    }

    @Test
    fun aspectRatioGuardAndVideoKeyframeDurationMatchingWorkAccurately() {
        // 16:9 vs 1:1 cropped aspect ratio must be rejected
        assertFalse(ImageAnalysisMath.aspectRatiosMatch(1600, 900, 1000, 1000))
        // 4:3 (800x600) vs 4:3 (576x432) passes within 6%
        assertTrue(ImageAnalysisMath.aspectRatiosMatch(800, 600, 576, 432))

        // Video match within ±1500ms and keyframe dHash distance <= 10
        val galVid = CrossSourceCandidate(
            fileKey = "/DCIM/Camera/VID_1.mp4",
            sizeBytes = 25_000_000L,
            md5 = null,
            dHash = 0b1010101010101010L,
            width = 1920,
            height = 1080,
            durationMs = 12_000L,
            isVideo = true
        )
        val waVidMatch = CrossSourceCandidate(
            fileKey = "/WhatsApp Video/Sent/VID-WA01.mp4",
            sizeBytes = 4_200_000L,
            md5 = null,
            dHash = 0b1010101010101011L, // distance 1
            width = 848,
            height = 480,
            durationMs = 12_800L, // +800ms within ±1500ms
            isVideo = true
        )
        val waVidDurationMismatch = waVidMatch.copy(
            fileKey = "/WhatsApp Video/Sent/VID-WA02.mp4",
            durationMs = 18_000L // +6000ms outside ±1500ms
        )

        val matches = ImageAnalysisMath.matchCrossSourceDuplicates(
            galleryCandidates = listOf(galVid),
            whatsappCandidates = listOf(waVidMatch, waVidDurationMismatch)
        )
        assertEquals(1, matches.size)
        assertEquals("/DCIM/Camera/VID_1.mp4", matches.first().galleryFileKey)
        assertEquals("/WhatsApp Video/Sent/VID-WA01.mp4", matches.first().whatsappFileKey)
        assertEquals(CrossSourceMatchReason.PERCEPTUAL_VIDEO, matches.first().reason)
    }
}
