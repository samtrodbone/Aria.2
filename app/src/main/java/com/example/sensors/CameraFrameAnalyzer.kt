package com.example.sensors

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.max

/**
 * Converts CameraX ImageProxy frames (RGBA_8888 via OUTPUT_IMAGE_FORMAT_RGBA_8888)
 * into upright, downscaled Bitmaps only when needed (manual snap, continuous interval,
 * or 1.2s latest-preview refresh), avoiding per-frame 30fps Bitmap allocation overhead.
 */
class CameraFrameAnalyzer(
    private val intervalMsProvider: () -> Long = { 5_000L },
    private val maxDimension: Int = 384,
    private val isContinuousActive: () -> Boolean,
    private val isBusy: () -> Boolean,
    private val onLatestFrameAvailable: (Bitmap) -> Unit,
    private val onContinuousFrameReady: (Bitmap, Boolean) -> Unit
) : ImageAnalysis.Analyzer {

    private val lastAnalyzedAt = AtomicLong(0L)
    private val lastPreviewSnapshotAt = AtomicLong(0L)
    private val snapRequested = AtomicBoolean(false)

    fun requestImmediateSnap() {
        snapRequested.set(true)
    }

    override fun analyze(imageProxy: ImageProxy) {
        try {
            val now = System.currentTimeMillis()
            val busy = isBusy()
            val isSnap = !busy && snapRequested.getAndSet(false)
            val intervalMs = intervalMsProvider().coerceAtLeast(3_000L)
            val continuousDue = !busy && isContinuousActive() && (now - lastAnalyzedAt.get() >= intervalMs)
            val previewDue = (now - lastPreviewSnapshotAt.get()) >= 1_200L

            if (!isSnap && !continuousDue && !previewDue) {
                return
            }

            val rawBitmap = imageProxy.toBitmap()
            val rotated = rotateAndScale(rawBitmap, imageProxy.imageInfo.rotationDegrees)
            if (rotated !== rawBitmap) {
                rawBitmap.recycle()
            }

            val retainedForPreview = previewDue || isSnap
            if (retainedForPreview) {
                lastPreviewSnapshotAt.set(now)
                onLatestFrameAvailable(rotated)
            }

            if (isSnap || continuousDue) {
                lastAnalyzedAt.set(now)
                val copy = rotated.copy(Bitmap.Config.ARGB_8888, false)
                if (!retainedForPreview && !rotated.isRecycled) {
                    rotated.recycle()
                }
                onContinuousFrameReady(copy, isSnap)
            } else if (!retainedForPreview && !rotated.isRecycled) {
                rotated.recycle()
            }
        } catch (_: Exception) {
            // Skip malformed frame without crashing camera pipeline
        } finally {
            imageProxy.close()
        }
    }

    private fun rotateAndScale(source: Bitmap, rotationDegrees: Int): Bitmap {
        val maxSide = max(source.width, source.height)
        val scale = if (maxSide > maxDimension) maxDimension.toFloat() / maxSide.toFloat() else 1f
        if (rotationDegrees == 0 && scale == 1f) return source

        val matrix = Matrix().apply {
            if (rotationDegrees != 0) postRotate(rotationDegrees.toFloat())
            if (scale < 1f) postScale(scale, scale)
        }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }
}
