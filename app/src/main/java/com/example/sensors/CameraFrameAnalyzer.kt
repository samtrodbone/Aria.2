package com.example.sensors

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.max

enum class FrameBackpressureAction {
    CAPTURE_MANUAL_SNAP,
    CAPTURE_CONTINUOUS,
    HOLD_BACKPRESSURE,
    WAIT_INTERVAL,
    SKIP_INACTIVE
}

data class CameraBackpressureDecision(
    val action: FrameBackpressureAction,
    val reason: String = "",
    val countAsHeldFrame: Boolean = false
)

/**
 * Pure, zero-allocation backpressure gate between CameraX frames and ARIA's spoken voice / cognition.
 * Ensures camera frames are never queued or decoded faster than ARIA can articulate or process them.
 */
object CameraBackpressurePolicy {

    const val MIN_VISION_INTERVAL_MS = 3_000L
    const val DEFAULT_VOICE_SETTLE_MS = 2_800L

    fun evaluate(
        nowMs: Long,
        lastAnalyzedAtMs: Long,
        intervalMs: Long,
        continuousActive: Boolean,
        manualSnapRequested: Boolean,
        visionBusy: Boolean,
        llmBusy: Boolean,
        foregroundActive: Boolean,
        isSpeaking: Boolean,
        voiceCooldownUntilMs: Long,
        voicePacingUntilMs: Long
    ): CameraBackpressureDecision {
        if (visionBusy) {
            return CameraBackpressureDecision(
                action = FrameBackpressureAction.HOLD_BACKPRESSURE,
                reason = "Vision frame in flight",
                countAsHeldFrame = manualSnapRequested || continuousActive
            )
        }

        // Explicit user "Snap" tap preempts continuous voice pacing once no frame is currently in flight.
        if (manualSnapRequested) {
            return CameraBackpressureDecision(
                action = FrameBackpressureAction.CAPTURE_MANUAL_SNAP,
                reason = ""
            )
        }

        if (!continuousActive) {
            return CameraBackpressureDecision(
                action = FrameBackpressureAction.SKIP_INACTIVE,
                reason = ""
            )
        }

        if (isSpeaking) {
            return CameraBackpressureDecision(
                action = FrameBackpressureAction.HOLD_BACKPRESSURE,
                reason = "Speaking — camera yielded",
                countAsHeldFrame = true
            )
        }

        if (nowMs < voiceCooldownUntilMs) {
            return CameraBackpressureDecision(
                action = FrameBackpressureAction.HOLD_BACKPRESSURE,
                reason = "Cooling after voice",
                countAsHeldFrame = true
            )
        }

        if (foregroundActive) {
            return CameraBackpressureDecision(
                action = FrameBackpressureAction.HOLD_BACKPRESSURE,
                reason = "Foreground dialogue active",
                countAsHeldFrame = true
            )
        }

        if (llmBusy) {
            return CameraBackpressureDecision(
                action = FrameBackpressureAction.HOLD_BACKPRESSURE,
                reason = "Cognition engine busy",
                countAsHeldFrame = true
            )
        }

        val effectiveIntervalMs = intervalMs.coerceAtLeast(MIN_VISION_INTERVAL_MS)
        val intervalElapsed = (nowMs - lastAnalyzedAtMs) >= effectiveIntervalMs
        if (nowMs < voicePacingUntilMs && intervalElapsed) {
            return CameraBackpressureDecision(
                action = FrameBackpressureAction.HOLD_BACKPRESSURE,
                reason = "Voice-paced interval",
                countAsHeldFrame = true
            )
        }

        if (!intervalElapsed) {
            return CameraBackpressureDecision(
                action = FrameBackpressureAction.WAIT_INTERVAL,
                reason = ""
            )
        }

        return CameraBackpressureDecision(
            action = FrameBackpressureAction.CAPTURE_CONTINUOUS,
            reason = ""
        )
    }
}

/**
 * Headless CameraX ImageAnalysis consumer with strict camera-to-voice backpressure.
 * Drops and immediately closes unneeded ImageProxy frames before any Bitmap conversion,
 * preventing frame queues from building up faster than ARIA can speak or think.
 */
class CameraFrameAnalyzer(
    private val intervalMsProvider: () -> Long = { 5_000L },
    private val maxDimension: Int = 384,
    private val isContinuousActive: () -> Boolean,
    private val isVisionBusy: () -> Boolean,
    private val isLlmBusy: () -> Boolean = { false },
    private val isForegroundActive: () -> Boolean = { false },
    private val isSpeaking: () -> Boolean = { false },
    private val voiceCooldownUntilMsProvider: () -> Long = { 0L },
    private val voicePacingUntilMsProvider: () -> Long = { 0L },
    private val onBackpressureChanged: (String, Int) -> Unit = { _, _ -> },
    private val onLatestFrameAvailable: (Bitmap) -> Unit,
    private val onContinuousFrameReady: (Bitmap, Boolean) -> Unit
) : ImageAnalysis.Analyzer {

    private val lastAnalyzedAt = AtomicLong(0L)
    private val lastSnapshotAt = AtomicLong(0L)
    private val lastBackpressureNotifyAt = AtomicLong(0L)
    private val lastReportedReason = AtomicReference("")
    private val heldFramesCounter = AtomicInteger(0)
    private val snapRequested = AtomicBoolean(false)

    fun requestImmediateSnap() {
        snapRequested.set(true)
    }

    fun resetBackpressureCounters() {
        heldFramesCounter.set(0)
        lastReportedReason.set("")
        onBackpressureChanged("", 0)
    }

    override fun analyze(imageProxy: ImageProxy) {
        try {
            val now = System.currentTimeMillis()
            val visionBusyNow = isVisionBusy()
            val snapDue = !visionBusyNow && snapRequested.getAndSet(false)
            val intervalMs = intervalMsProvider().coerceAtLeast(CameraBackpressurePolicy.MIN_VISION_INTERVAL_MS)

            val decision = CameraBackpressurePolicy.evaluate(
                nowMs = now,
                lastAnalyzedAtMs = lastAnalyzedAt.get(),
                intervalMs = intervalMs,
                continuousActive = isContinuousActive(),
                manualSnapRequested = snapDue,
                visionBusy = visionBusyNow,
                llmBusy = isLlmBusy(),
                foregroundActive = isForegroundActive(),
                isSpeaking = isSpeaking(),
                voiceCooldownUntilMs = voiceCooldownUntilMsProvider(),
                voicePacingUntilMs = voicePacingUntilMsProvider()
            )

            // Only count a held continuous trigger once per ~1s (not 30x/sec camera ticks) so telemetry stays meaningful.
            val prevReason = lastReportedReason.get()
            if (decision.action == FrameBackpressureAction.HOLD_BACKPRESSURE && decision.countAsHeldFrame) {
                val shouldTick = prevReason != decision.reason || (now - lastBackpressureNotifyAt.get()) >= 1_000L
                if (shouldTick) {
                    lastBackpressureNotifyAt.set(now)
                    lastReportedReason.set(decision.reason)
                    val totalHeld = heldFramesCounter.incrementAndGet()
                    onBackpressureChanged(decision.reason, totalHeld)
                }
                return
            } else if (prevReason.isNotEmpty() &&
                (decision.action == FrameBackpressureAction.CAPTURE_CONTINUOUS ||
                    decision.action == FrameBackpressureAction.CAPTURE_MANUAL_SNAP ||
                    decision.action == FrameBackpressureAction.SKIP_INACTIVE)
            ) {
                lastReportedReason.set("")
                lastBackpressureNotifyAt.set(now)
                onBackpressureChanged("", heldFramesCounter.get())
            }

            val captureContinuous = decision.action == FrameBackpressureAction.CAPTURE_CONTINUOUS
            val captureManual = decision.action == FrameBackpressureAction.CAPTURE_MANUAL_SNAP

            // Refresh latest frame gently every 3s only when completely clear of voice/inference backpressure
            // so user prompts/Snap always have a recent frame without wasting 30fps Bitmap conversions.
            val idleSnapshotDue = decision.action == FrameBackpressureAction.WAIT_INTERVAL &&
                (now - lastSnapshotAt.get()) >= 3_000L

            if (!captureManual && !captureContinuous && !idleSnapshotDue) {
                return
            }

            val rawBitmap = imageProxy.toBitmap()
            val rotated = rotateAndScale(rawBitmap, imageProxy.imageInfo.rotationDegrees)
            if (rotated !== rawBitmap) {
                rawBitmap.recycle()
            }

            val retainedSnapshot = idleSnapshotDue || captureManual || captureContinuous
            if (retainedSnapshot) {
                lastSnapshotAt.set(now)
                onLatestFrameAvailable(rotated)
            }

            if (captureManual || captureContinuous) {
                lastAnalyzedAt.set(now)
                val copy = rotated.copy(Bitmap.Config.ARGB_8888, false)
                onContinuousFrameReady(copy, captureManual)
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
