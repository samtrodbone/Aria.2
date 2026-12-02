package com.example.ui.screens

import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.ai.RecognizedObjectItem
import com.example.data.VisionOperatingMode
import com.example.data.WebDiscoveryEntity
import com.example.sensors.CameraFrameAnalyzer
import com.example.ui.AriaUiState
import com.example.ui.InferenceState
import com.example.ui.components.AriaResonanceOrb
import com.example.ui.components.InferenceStatusBanner
import com.example.ui.components.LanguageSelectorPill
import com.example.ui.components.MissingPermissionStrip
import com.example.ui.components.QuickFilterChipRow
import com.example.ui.components.SensorControlPill
import com.example.ui.components.WhileYouWereAwayBriefingCard
import com.example.ui.theme.AlphaCyan
import com.example.ui.theme.ArbiterEmerald
import com.example.ui.theme.BetaAmber
import com.example.ui.theme.DreamViolet
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.ObsidianCanvas
import com.example.web.WebCuriosityOrchestrator
import java.util.concurrent.Executors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LiveScreen(
    uiState: AriaUiState,
    cameraAnalyzer: CameraFrameAnalyzer,
    onToggleCamera: (Boolean) -> Unit,
    onFlipCamera: () -> Unit,
    onCameraError: (String?) -> Unit,
    onToggleMic: (Boolean) -> Unit,
    onToggleVoice: (Boolean) -> Unit,
    onSelectLanguage: (String) -> Unit,
    onSelectMode: (VisionOperatingMode) -> Unit,
    onSnapAnalyze: () -> Unit,
    onSendPrompt: (String, Boolean) -> Unit,
    onLaunchVoicePrompt: () -> Unit,
    onRestartListening: () -> Unit,
    onRequestCameraPermission: () -> Unit,
    onRequestMicPermission: () -> Unit,
    onOpenPermissionsDialog: () -> Unit,
    onOpenAiSetup: () -> Unit = {},
    onOpenSalon: () -> Unit = {},
    onOpenWebArchive: () -> Unit = {},
    onJoinThoughtFromDiscovery: (WebDiscoveryEntity) -> Unit = {},
    onDismissWebBriefing: () -> Unit = {},
    onDismissError: () -> Unit,
    onRecoverAiBackend: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var promptText by remember { mutableStateOf("") }
    val showLiveCamera = uiState.continuousVisionEnabled && uiState.hasCameraPermission

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianCanvas)
    ) {
        // Background Layer: Real CameraX Viewfinder OR Ambient ARIA Observatory Orb
        if (showLiveCamera) {
            CameraPreviewSurface(
                cameraAnalyzer = cameraAnalyzer,
                useFrontCamera = uiState.useFrontCamera,
                onCameraError = onCameraError,
                modifier = Modifier.fillMaxSize()
            )
            ObjectDetectionOverlay(
                objects = uiState.liveVision.recognizedObjects,
                mirrorHorizontal = uiState.useFrontCamera,
                modifier = Modifier.fillMaxSize()
            )
            // Subtle top & bottom gradient scrim so HUD overlays stay legible over bright scenes
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to ObsidianCanvas.copy(alpha = 0.78f),
                            0.25f to Color.Transparent,
                            0.62f to ObsidianCanvas.copy(alpha = 0.25f),
                            1.0f to ObsidianCanvas.copy(alpha = 0.92f)
                        )
                    )
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                AriaResonanceOrb(
                    isVisionActive = false,
                    isListening = uiState.speechStatus.isListening,
                    isSpeaking = uiState.isSpeaking,
                    isThinking = uiState.inferenceState is InferenceState.Running,
                    rmsDb = uiState.speechStatus.rmsDb,
                    modifier = Modifier.size(210.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "ARIA Continuous Awareness",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (!uiState.hasCameraPermission) {
                        stringResource(R.string.camera_permission_rationale)
                    } else {
                        "Camera standby. Toggle CAM above for live object recognition & translation."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (!uiState.hasCameraPermission) {
                        Button(
                            onClick = onRequestCameraPermission,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("grant_camera_button")
                        ) {
                            Icon(Icons.Rounded.CameraAlt, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Enable Camera")
                        }
                    } else {
                        Button(
                            onClick = { onToggleCamera(true) },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("start_camera_button")
                        ) {
                            Icon(Icons.Rounded.Videocam, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Start Live Vision")
                        }
                    }
                    if (!uiState.hasMicPermission) {
                        OutlinedButton(
                            onClick = onRequestMicPermission,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("grant_mic_button")
                        ) {
                            Icon(Icons.Rounded.Mic, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Enable Mic")
                        }
                    } else if (!uiState.continuousMicEnabled) {
                        OutlinedButton(
                            onClick = { onToggleMic(true) },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("start_mic_button")
                        ) {
                            Icon(Icons.Rounded.Mic, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Start Mic")
                        }
                    }
                }
            }
        }

        // Foreground Adaptive HUD
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Controls: Sensor Pills + Language + Mode Strip
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp)
                    .align(Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SensorControlPill(
                        label = stringResource(R.string.cam_label),
                        icon = if (showLiveCamera) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                        active = showLiveCamera,
                        activeColor = AlphaCyan,
                        tagName = "toggle_cam_pill",
                        onClick = {
                            if (!uiState.hasCameraPermission) {
                                onRequestCameraPermission()
                            } else {
                                onToggleCamera(!uiState.continuousVisionEnabled)
                            }
                        }
                    )
                    SensorControlPill(
                        label = stringResource(R.string.mic_label),
                        icon = if (uiState.continuousMicEnabled && uiState.hasMicPermission) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                        active = uiState.continuousMicEnabled && uiState.hasMicPermission,
                        activeColor = ArbiterEmerald,
                        tagName = "toggle_mic_pill",
                        onClick = {
                            if (!uiState.hasMicPermission) {
                                onRequestMicPermission()
                            } else {
                                onToggleMic(!uiState.continuousMicEnabled)
                            }
                        }
                    )
                    SensorControlPill(
                        label = stringResource(R.string.voice_label),
                        icon = if (uiState.continuousVoiceEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                        active = uiState.continuousVoiceEnabled,
                        activeColor = BetaAmber,
                        tagName = "toggle_voice_pill",
                        onClick = { onToggleVoice(!uiState.continuousVoiceEnabled) }
                    )
                    LanguageSelectorPill(
                        selectedLanguage = uiState.targetLanguage,
                        onSelectLanguage = onSelectLanguage
                    )
                    SensorControlPill(
                        label = "SALON",
                        icon = Icons.Rounded.NightsStay,
                        active = uiState.webAutonomy.idleSalonActive,
                        activeColor = BetaAmber,
                        tagName = "open_salon_pill",
                        onClick = onOpenSalon
                    )
                    if (showLiveCamera) {
                        SensorControlPill(
                            label = if (uiState.useFrontCamera) "FRONT" else "BACK",
                            icon = Icons.Rounded.Cameraswitch,
                            active = true,
                            activeColor = DreamViolet,
                            tagName = "flip_camera_pill",
                            onClick = onFlipCamera
                        )
                    }
                }

                QuickFilterChipRow(
                    items = VisionOperatingMode.entries.map { mode ->
                        mode.shortLabel to (mode == uiState.visionMode)
                    },
                    onSelect = { idx -> onSelectMode(VisionOperatingMode.entries[idx]) }
                )

                if (showLiveCamera) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                        border = BorderStroke(1.dp, AlphaCyan.copy(alpha = 0.35f)),
                        modifier = Modifier.testTag("live_vision_telemetry_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (uiState.liveVision.isVisionAnalyzing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = AlphaCyan
                                )
                            }
                            Text(
                                text = if (uiState.liveVision.isVisionAnalyzing) {
                                    "VISION ANALYZING CAMERAX FRAME…"
                                } else {
                                    "VISION READY (${uiState.aiBackendMode.shortLabel}) · ${uiState.liveVision.framesAnalyzed} frames · ${uiState.liveVision.recognizedObjects.size} objects"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = AlphaCyan
                            )
                        }
                    }
                }

                uiState.cameraStatusError?.let { camErr ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.9f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = camErr,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                MissingPermissionStrip(
                    hasCamera = uiState.hasCameraPermission,
                    hasMic = uiState.hasMicPermission,
                    onOpenPermissions = onOpenPermissionsDialog
                )

                val hasCognitionReady = uiState.onboardLlm.ready ||
                    (uiState.ollamaStatus.reachable && uiState.ollamaStatus.qwenAvailable)
                if (!hasCognitionReady) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = BetaAmber.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, BetaAmber.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable(onClick = onOpenAiSetup)
                            .testTag("live_setup_ai_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = when {
                                    uiState.onboardLlm.downloading ->
                                        uiState.onboardLlm.downloadDetail.ifBlank { "Downloading Onboard Qwen…" }
                                    uiState.onboardLlm.loading ->
                                        "Loading Onboard Qwen…"
                                    else ->
                                        "Onboard Cognition Standby · Tap to load Qwen 3 0.6B"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = BetaAmber,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Setup AI",
                                style = MaterialTheme.typography.labelLarge,
                                color = AlphaCyan
                            )
                        }
                    }
                }

                InferenceStatusBanner(
                    inferenceState = uiState.inferenceState,
                    onDismissError = onDismissError,
                    errorActionLabel = "Open AI Config",
                    onErrorAction = onOpenAiSetup,
                    secondaryActionLabel = "Recover Runtime",
                    onSecondaryAction = onRecoverAiBackend
                )

                val pendingRemCount = uiState.webRevisitReminders.count {
                    it.status == WebCuriosityOrchestrator.REMINDER_PENDING
                }
                WhileYouWereAwayBriefingCard(
                    discoveries = uiState.unbriefedDiscoveries,
                    pendingRemindersCount = pendingRemCount,
                    onOpenDiscoveries = onOpenWebArchive,
                    onJoinThought = onJoinThoughtFromDiscovery,
                    onDismissAll = onDismissWebBriefing
                )
            }

            // Bottom Recognition + Translation + Speech Cards + Input Bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp)
                    .align(Alignment.CenterHorizontally)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Live Recognized Objects Chips (tap any recognized object to ask ARIA about it)
                if (uiState.liveVision.recognizedObjects.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
                        border = BorderStroke(1.dp, AlphaCyan.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth().testTag("recognized_objects_card")
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "RECOGNIZED OBJECTS (${uiState.liveVision.recognizedObjects.size})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = AlphaCyan
                                )
                                Text(
                                    text = "Tap object to inspect",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                uiState.liveVision.recognizedObjects.forEach { obj ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = AlphaCyan.copy(alpha = 0.14f),
                                        border = BorderStroke(1.dp, AlphaCyan.copy(alpha = 0.35f)),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .clickable {
                                                onSendPrompt(
                                                    "Identify and describe the ${obj.label} (${obj.category}, ${obj.positionHint}) in view.",
                                                    showLiveCamera
                                                )
                                            }
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.CenterStart,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Text(
                                                text = "${obj.label} · ${(obj.confidence * 100).toInt()}% · ${obj.positionHint}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Live Scene & Translation Card
                if (uiState.liveVision.translatedText.isNotBlank() || uiState.liveVision.sceneSummary.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                        border = BorderStroke(1.dp, BetaAmber.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth().testTag("live_translation_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "VISUAL TRANSLATION -> ${uiState.targetLanguage.uppercase()}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = BetaAmber
                                )
                                if (uiState.liveVision.sourceLanguage.isNotBlank() &&
                                    uiState.liveVision.sourceLanguage != "None"
                                ) {
                                    Text(
                                        text = "From ${uiState.liveVision.sourceLanguage}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (uiState.liveVision.detectedOriginalText.isNotBlank()) {
                                Text(
                                    text = "OCR: ${uiState.liveVision.detectedOriginalText}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (uiState.liveVision.translatedText.isNotBlank()) {
                                Text(
                                    text = uiState.liveVision.translatedText,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            if (uiState.liveVision.ariaObservation.isNotBlank()) {
                                Text(
                                    text = uiState.liveVision.ariaObservation,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ArbiterEmerald
                                )
                            }
                        }
                    }
                }

                // Live Speech Recognition & Audio Translation Card
                val speechActiveOrHasContent = uiState.speechStatus.isListening ||
                    uiState.continuousMicEnabled ||
                    uiState.speechStatus.partialTranscript.isNotBlank() ||
                    uiState.liveSpoken.translatedText.isNotBlank() ||
                    uiState.liveSpoken.arbiterReply.isNotBlank() ||
                    !uiState.speechStatus.lastError.isNullOrBlank()

                if (speechActiveOrHasContent) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                        border = BorderStroke(1.dp, ArbiterEmerald.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth().testTag("live_speech_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = when {
                                        uiState.isSpeaking -> "ARIA SPEAKING…"
                                        uiState.speechStatus.isListening -> "LISTENING CONTINUOUSLY…"
                                        uiState.continuousMicEnabled -> "MIC READY (RECONNECTING…)"
                                        else -> "SPOKEN RESPONSE"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ArbiterEmerald
                                )
                                Text(
                                    text = "Voice Prompt",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = AlphaCyan,
                                    modifier = Modifier
                                        .clickable { onLaunchVoicePrompt() }
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                        .testTag("live_voice_prompt_fallback")
                                )
                            }
                            if (uiState.speechStatus.partialTranscript.isNotBlank()) {
                                Text(
                                    text = "Hearing: \"${uiState.speechStatus.partialTranscript}\"",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AlphaCyan
                                )
                            }
                            if (uiState.liveSpoken.originalUtterance.isNotBlank()) {
                                val summaryLine = if (
                                    uiState.liveSpoken.translatedText.isNotBlank() &&
                                    !uiState.liveSpoken.translatedText.equals(uiState.liveSpoken.arbiterReply, ignoreCase = true)
                                ) {
                                    "\"${uiState.liveSpoken.originalUtterance}\" -> ${uiState.liveSpoken.translatedText}"
                                } else {
                                    "You said: \"${uiState.liveSpoken.originalUtterance}\""
                                }
                                Text(
                                    text = summaryLine,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            if (uiState.liveSpoken.arbiterReply.isNotBlank()) {
                                Text(
                                    text = "ARIA: ${uiState.liveSpoken.arbiterReply}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DreamViolet
                                )
                            }
                            uiState.speechStatus.lastError?.let { err ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = err,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "Retry",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = ArbiterEmerald,
                                        modifier = Modifier
                                            .clickable { onRestartListening() }
                                            .padding(start = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Bottom Action & Prompt Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (showLiveCamera) {
                        FilledTonalButton(
                            onClick = onSnapAnalyze,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                            modifier = Modifier.heightIn(min = 52.dp).testTag("snap_analyze_button"),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = AlphaCyan.copy(alpha = 0.22f),
                                contentColor = AlphaCyan
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CenterFocusStrong,
                                contentDescription = stringResource(R.string.snap_analyze)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Snap", style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    val micActiveNow = uiState.continuousMicEnabled && uiState.hasMicPermission
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = if (micActiveNow) {
                            ArbiterEmerald.copy(alpha = 0.22f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (micActiveNow) ArbiterEmerald else GlassBorder
                        ),
                        modifier = Modifier.size(52.dp)
                    ) {
                        IconButton(
                            onClick = {
                                if (!uiState.hasMicPermission) {
                                    onRequestMicPermission()
                                } else if (!uiState.speechStatus.isAvailable) {
                                    onLaunchVoicePrompt()
                                } else if (!uiState.continuousMicEnabled) {
                                    onToggleMic(true)
                                } else if (!uiState.speechStatus.isListening) {
                                    onRestartListening()
                                } else {
                                    onToggleMic(false)
                                }
                            },
                            modifier = Modifier.fillMaxSize().testTag("live_mic_action_button")
                        ) {
                            Icon(
                                imageVector = if (micActiveNow) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                                contentDescription = if (micActiveNow) "Microphone listening" else "Speak prompt",
                                tint = if (micActiveNow) ArbiterEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    OutlinedTextField(
                        value = promptText,
                        onValueChange = { promptText = it },
                        placeholder = { Text("Ask ARIA about what she sees or hears…") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("live_prompt_input"),
                        shape = RoundedCornerShape(24.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AlphaCyan,
                            unfocusedBorderColor = GlassBorder,
                            focusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                        )
                    )

                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = AlphaCyan,
                        modifier = Modifier.size(52.dp)
                    ) {
                        IconButton(
                            onClick = {
                                if (promptText.isNotBlank()) {
                                    onSendPrompt(promptText, showLiveCamera)
                                    promptText = ""
                                }
                            },
                            modifier = Modifier.fillMaxSize().testTag("live_send_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Send to ARIA",
                                tint = ObsidianCanvas
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ObjectDetectionOverlay(
    objects: List<RecognizedObjectItem>,
    mirrorHorizontal: Boolean,
    modifier: Modifier = Modifier
) {
    val boxed = objects.filter {
        it.boxXMin != null && it.boxYMin != null && it.boxXMax != null && it.boxYMax != null
    }
    if (boxed.isEmpty()) return

    BoxWithConstraints(modifier = modifier) {
        val wPx = constraints.maxWidth.toFloat()
        val hPx = constraints.maxHeight.toFloat()

        Canvas(modifier = Modifier.fillMaxSize()) {
            boxed.forEach { obj ->
                val rawX1 = obj.boxXMin ?: 0f
                val rawX2 = obj.boxXMax ?: 0f
                val x1 = (if (mirrorHorizontal) 1f - rawX2 else rawX1).coerceIn(0f, 1f) * size.width
                val x2 = (if (mirrorHorizontal) 1f - rawX1 else rawX2).coerceIn(0f, 1f) * size.width
                val y1 = (obj.boxYMin ?: 0f).coerceIn(0f, 1f) * size.height
                val y2 = (obj.boxYMax ?: 0f).coerceIn(0f, 1f) * size.height
                drawRect(
                    color = AlphaCyan.copy(alpha = 0.85f),
                    topLeft = Offset(x1, y1),
                    size = Size((x2 - x1).coerceAtLeast(16f), (y2 - y1).coerceAtLeast(16f)),
                    style = Stroke(width = 2.5.dp.toPx())
                )
            }
        }

        boxed.forEach { obj ->
            val normLeft = if (mirrorHorizontal) 1f - (obj.boxXMax ?: 0f) else (obj.boxXMin ?: 0f)
            val xPx = (normLeft.coerceIn(0f, 1f) * wPx).toInt().coerceIn(8, (wPx - 140f).toInt().coerceAtLeast(8))
            val yPx = ((obj.boxYMin ?: 0f).coerceIn(0f, 1f) * hPx).toInt().coerceIn(8, (hPx - 48f).toInt().coerceAtLeast(8))
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = ObsidianCanvas.copy(alpha = 0.82f),
                border = BorderStroke(1.dp, AlphaCyan),
                modifier = Modifier.offset { IntOffset(xPx, yPx) }
            ) {
                Text(
                    text = "${obj.label} ${(obj.confidence * 100).toInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = AlphaCyan,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun CameraPreviewSurface(
    cameraAnalyzer: CameraFrameAnalyzer,
    useFrontCamera: Boolean,
    onCameraError: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }

    DisposableEffect(lifecycleOwner, previewView, useFrontCamera) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        val mainExecutor = ContextCompat.getMainExecutor(context)
        val listener = Runnable {
            try {
                val cameraProvider = cameraProviderFuture.get()
                val preferred = if (useFrontCamera) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }
                val fallback = if (useFrontCamera) {
                    CameraSelector.DEFAULT_BACK_CAMERA
                } else {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                }
                val selector = when {
                    cameraProvider.hasCamera(preferred) -> preferred
                    cameraProvider.hasCamera(fallback) -> fallback
                    else -> {
                        onCameraError("No available CameraX lens detected on this device.")
                        return@Runnable
                    }
                }

                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val imageAnalysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .build()
                    .also { analysis ->
                        analysis.setAnalyzer(analysisExecutor, cameraAnalyzer)
                    }
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    selector,
                    preview,
                    imageAnalysis
                )
                onCameraError(null)
            } catch (e: Exception) {
                onCameraError(e.localizedMessage ?: "CameraX failed to start preview.")
            }
        }
        cameraProviderFuture.addListener(listener, mainExecutor)

        onDispose {
            try {
                if (cameraProviderFuture.isDone) {
                    cameraProviderFuture.get().unbindAll()
                }
            } catch (_: Exception) {
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            analysisExecutor.shutdown()
        }
    }

    AndroidView(
        factory = { previewView },
        modifier = modifier.testTag("camerax_preview")
    )
}
