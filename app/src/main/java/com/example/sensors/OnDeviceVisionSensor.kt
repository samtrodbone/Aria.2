package com.example.sensors

import android.graphics.Bitmap
import android.graphics.Color
import androidx.core.graphics.get
import com.example.ai.RecognizedObjectItem
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class OnDeviceVisualPercept(
    val objects: List<RecognizedObjectItem>,
    val detectedText: String,
    val labelsSummary: String,
    val lightingCue: String,
    val sceneBrief: String
) {
    fun toPromptContext(): String = buildString {
        appendLine("ON-DEVICE VISUAL PERCEPTION (ML Kit + Frame Telemetry):")
        appendLine("Lighting & Tone: $lightingCue")
        if (objects.isNotEmpty()) {
            appendLine(
                "Detected Objects: " + objects.joinToString("; ") {
                    "${it.label} [${it.category}, ${(it.confidence * 100).toInt()}%, ${it.positionHint}]"
                }
            )
        } else {
            appendLine("Detected Objects: none localized")
        }
        if (labelsSummary.isNotBlank()) {
            appendLine("Scene Tags: $labelsSummary")
        }
        if (detectedText.isNotBlank()) {
            appendLine("Extracted OCR Text: $detectedText")
        } else {
            appendLine("Extracted OCR Text: (none)")
        }
    }
}

/**
 * Pure on-device perception module (ML Kit Object Detection + Image Labeling + OCR + Bitmap Luminance/Warmth).
 * Lets the onboard local LLM act strictly as ARIA's cognition & language center across camera & live translation.
 */
object OnDeviceVisionSensor {

    private val objectDetector by lazy {
        val options = ObjectDetectorOptions.Builder()
            .setDetectorMode(ObjectDetectorOptions.SINGLE_IMAGE_MODE)
            .enableMultipleObjects()
            .enableClassification()
            .build()
        ObjectDetection.getClient(options)
    }

    private val imageLabeler by lazy {
        val options = ImageLabelerOptions.Builder()
            .setConfidenceThreshold(0.52f)
            .build()
        ImageLabeling.getClient(options)
    }

    private val textRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun perceive(bitmap: Bitmap): OnDeviceVisualPercept = withContext(Dispatchers.Default) {
        val w = bitmap.width.coerceAtLeast(1).toFloat()
        val h = bitmap.height.coerceAtLeast(1).toFloat()
        val input = InputImage.fromBitmap(bitmap, 0)

        coroutineScope {
            val objectsDeferred = async {
                runCatching { objectDetector.process(input).awaitResult() }.getOrDefault(emptyList())
            }
            val labelsDeferred = async {
                runCatching { imageLabeler.process(input).awaitResult() }.getOrDefault(emptyList())
            }
            val textDeferred = async {
                runCatching { textRecognizer.process(input).awaitResult().text.trim() }.getOrDefault("")
            }
            val lightingCue = computeLightingCue(bitmap)

            val rawObjects = objectsDeferred.await()
            val rawLabels = labelsDeferred.await()
            val rawText = textDeferred.await().replace(Regex("\\s+"), " ").take(280)

            val recognized = mutableListOf<RecognizedObjectItem>()
            for (obj in rawObjects.take(5)) {
                val box = obj.boundingBox
                val xMin = (box.left / w).coerceIn(0f, 1f)
                val yMin = (box.top / h).coerceIn(0f, 1f)
                val xMax = (box.right / w).coerceIn(0f, 1f)
                val yMax = (box.bottom / h).coerceIn(0f, 1f)
                val topLabel = obj.labels.maxByOrNull { it.confidence }
                val labelText = topLabel?.text?.takeIf { it.isNotBlank() } ?: "Object"
                val conf = topLabel?.confidence ?: 0.68f
                val cx = (xMin + xMax) * 0.5f
                val cy = (yMin + yMax) * 0.5f
                recognized.add(
                    RecognizedObjectItem(
                        label = labelText,
                        category = labelText,
                        confidence = conf.coerceIn(0f, 1f),
                        positionHint = spatialHint(cx, cy),
                        boxYMin = yMin,
                        boxXMin = xMin,
                        boxYMax = yMax,
                        boxXMax = xMax
                    )
                )
            }

            // Enrich with top semantic image labels if object detector had generic or fewer hits
            val existingLower = recognized.map { it.label.lowercase() }.toMutableSet()
            for (lbl in rawLabels.sortedByDescending { it.confidence }.take(5)) {
                if (recognized.size >= 5) break
                val name = lbl.text.trim()
                if (name.isNotEmpty() && existingLower.add(name.lowercase())) {
                    recognized.add(
                        RecognizedObjectItem(
                            label = name,
                            category = "Scene",
                            confidence = lbl.confidence.coerceIn(0f, 1f),
                            positionHint = "frame"
                        )
                    )
                }
            }

            val labelsSummary = rawLabels
                .sortedByDescending { it.confidence }
                .take(5)
                .joinToString(", ") { "${it.text} (${(it.confidence * 100).toInt()}%)" }

            val brief = buildString {
                if (recognized.isNotEmpty()) {
                    append("Detected ${recognized.joinToString(", ") { it.label }}")
                } else {
                    append("Visual scene captured")
                }
                append(" ($lightingCue)")
                if (rawText.isNotBlank()) {
                    append("; visible text: \"${rawText.take(90)}\"")
                }
            }

            OnDeviceVisualPercept(
                objects = recognized,
                detectedText = rawText,
                labelsSummary = labelsSummary,
                lightingCue = lightingCue,
                sceneBrief = brief
            )
        }
    }

    private fun spatialHint(cx: Float, cy: Float): String {
        val v = when {
            cy < 0.35f -> "top"
            cy > 0.65f -> "bottom"
            else -> "center"
        }
        val h = when {
            cx < 0.35f -> "left"
            cx > 0.65f -> "right"
            else -> "center"
        }
        return if (v == "center" && h == "center") "center" else "$v-$h"
    }

    private fun computeLightingCue(bitmap: Bitmap): String {
        val stepX = (bitmap.width / 16).coerceAtLeast(1)
        val stepY = (bitmap.height / 16).coerceAtLeast(1)
        var count = 0
        var sumLum = 0.0
        var sumR = 0.0
        var sumB = 0.0
        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                val px = bitmap[x, y]
                val r = Color.red(px)
                val g = Color.green(px)
                val b = Color.blue(px)
                sumLum += (0.299 * r + 0.587 * g + 0.114 * b)
                sumR += r
                sumB += b
                count++
                x += stepX
            }
            y += stepY
        }
        if (count == 0) return "neutral lighting"
        val avgLum = sumLum / count
        val brightness = when {
            avgLum < 60.0 -> "dim lighting"
            avgLum > 185.0 -> "bright lighting"
            else -> "balanced lighting"
        }
        val warmth = when {
            (sumR / count) - (sumB / count) > 22.0 -> "warm tones"
            (sumB / count) - (sumR / count) > 22.0 -> "cool tones"
            else -> "neutral tones"
        }
        return "$brightness, $warmth"
    }

    private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { result ->
            if (cont.isActive) cont.resume(result)
        }
        addOnFailureListener { e ->
            if (cont.isActive) cont.resumeWithException(e)
        }
        addOnCanceledListener {
            if (cont.isActive) cont.cancel()
        }
    }
}
