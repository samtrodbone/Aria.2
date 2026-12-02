package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.sensors.AriaVoiceManager
import com.example.ui.InferenceState
import com.example.ui.theme.AlphaCyan
import com.example.ui.theme.ArbiterEmerald
import com.example.ui.theme.BetaAmber
import com.example.ui.theme.ConscienceCoral
import com.example.ui.theme.DreamViolet
import com.example.ui.theme.GlassBorder

@Composable
fun AriaResonanceOrb(
    isVisionActive: Boolean,
    isListening: Boolean,
    isSpeaking: Boolean,
    isThinking: Boolean,
    rmsDb: Float,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "aria_orb")
    val pulse by transition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isThinking) 900 else 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_pulse"
    )
    val sweep by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isThinking) 3600 else 9000),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_sweep"
    )

    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val baseRadius = size.minDimension * 0.32f
        val audioBoost = if (isListening) (rmsDb / 12f) * 14.dp.toPx() else 0f
        val radius = baseRadius * pulse + audioBoost

        // Outer ambient halo
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    (if (isSpeaking) ArbiterEmerald else if (isListening) AlphaCyan else DreamViolet).copy(alpha = 0.28f),
                    Color.Transparent
                ),
                center = center,
                radius = radius * 1.75f
            ),
            radius = radius * 1.75f,
            center = center
        )

        // Alpha Cyan arc
        drawArc(
            color = AlphaCyan.copy(alpha = if (isVisionActive || isListening) 0.95f else 0.65f),
            startAngle = sweep,
            sweepAngle = 140f,
            useCenter = false,
            topLeft = Offset(center.x - radius, center.y - radius),
            size = Size(radius * 2f, radius * 2f),
            style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
        )

        // Beta Amber counter-arc
        drawArc(
            color = BetaAmber.copy(alpha = if (isThinking || isSpeaking) 0.95f else 0.65f),
            startAngle = sweep + 180f,
            sweepAngle = 140f,
            useCenter = false,
            topLeft = Offset(center.x - radius * 0.84f, center.y - radius * 0.84f),
            size = Size(radius * 1.68f, radius * 1.68f),
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
        )

        // Central Arbiter Emerald iris
        drawCircle(
            color = ArbiterEmerald.copy(alpha = if (isSpeaking) 0.95f else 0.72f),
            radius = radius * 0.38f,
            center = center
        )
        drawCircle(
            color = Color(0xFF080C12),
            radius = radius * 0.16f,
            center = center
        )
    }
}

@Composable
fun SensorControlPill(
    label: String,
    icon: ImageVector,
    active: Boolean,
    activeColor: Color,
    tagName: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag(tagName)
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(24.dp),
        color = if (active) activeColor.copy(alpha = 0.20f) else MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
        border = BorderStroke(
            width = 1.dp,
            color = if (active) activeColor else GlassBorder
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (active) activeColor else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
            )
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) activeColor else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
fun LanguageSelectorPill(
    selectedLanguage: String,
    onSelectLanguage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val isNonEnglish = !selectedLanguage.equals("English", ignoreCase = true)
    Box(modifier = modifier) {
        Surface(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("language_selector_button")
                .clip(RoundedCornerShape(24.dp))
                .clickable { expanded = true },
            shape = RoundedCornerShape(24.dp),
            color = if (isNonEnglish) {
                BetaAmber.copy(alpha = 0.22f)
            } else {
                MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
            },
            border = BorderStroke(1.dp, if (isNonEnglish) BetaAmber else GlassBorder)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Translate,
                    contentDescription = "Output language",
                    tint = BetaAmber,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = if (isNonEnglish) "Output: $selectedLanguage" else selectedLanguage,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isNonEnglish) BetaAmber else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            AriaVoiceManager.SUPPORTED_LANGUAGES.forEach { lang ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = lang,
                            fontWeight = if (lang == selectedLanguage) FontWeight.Bold else FontWeight.Normal,
                            color = if (lang == selectedLanguage) AlphaCyan else MaterialTheme.colorScheme.onSurface
                        )
                    },
                    onClick = {
                        onSelectLanguage(lang)
                        expanded = false
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InferenceStatusBanner(
    inferenceState: InferenceState,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier,
    errorActionLabel: String? = null,
    onErrorAction: (() -> Unit)? = null,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null
) {
    AnimatedVisibility(visible = inferenceState !is InferenceState.Idle, modifier = modifier) {
        when (inferenceState) {
            is InferenceState.Running -> {
                val runningSurface = AlphaCyan.copy(alpha = 0.16f)
                    .compositeOver(MaterialTheme.colorScheme.surface.copy(alpha = 0.95f))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = runningSurface,
                    border = BorderStroke(1.dp, AlphaCyan.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Text(
                            text = inferenceState.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = AlphaCyan
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(3.dp),
                            color = AlphaCyan,
                            trackColor = AlphaCyan.copy(alpha = 0.2f)
                        )
                    }
                }
            }

            is InferenceState.Error -> {
                val showAction = !errorActionLabel.isNullOrBlank() &&
                    onErrorAction != null &&
                    shouldOfferAiSetupAction(inferenceState.message)
                val errorSurface = ConscienceCoral.copy(alpha = 0.20f)
                    .compositeOver(MaterialTheme.colorScheme.surface.copy(alpha = 0.96f))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = errorSurface,
                    border = BorderStroke(1.dp, ConscienceCoral),
                    modifier = Modifier.fillMaxWidth().testTag("error_banner")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = "Error",
                                tint = ConscienceCoral,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = inferenceState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = onDismissError,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Dismiss error",
                                    tint = ConscienceCoral
                                )
                            }
                        }
                        val showSecondary = !secondaryActionLabel.isNullOrBlank() &&
                            onSecondaryAction != null &&
                            shouldOfferAiSetupAction(inferenceState.message)
                        if (showAction || showSecondary) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (showAction) {
                                    val actionLabel = errorActionLabel.orEmpty()
                                    androidx.compose.material3.OutlinedButton(
                                        onClick = {
                                            onDismissError()
                                            onErrorAction?.invoke()
                                        },
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.9f),
                                            contentColor = AlphaCyan
                                        ),
                                        border = BorderStroke(1.dp, AlphaCyan.copy(alpha = 0.65f)),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("error_banner_action_button")
                                    ) {
                                        Text(actionLabel)
                                    }
                                }
                                if (showSecondary) {
                                    val secLabel = secondaryActionLabel.orEmpty()
                                    androidx.compose.material3.OutlinedButton(
                                        onClick = {
                                            onDismissError()
                                            onSecondaryAction?.invoke()
                                        },
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.9f),
                                            contentColor = BetaAmber
                                        ),
                                        border = BorderStroke(1.dp, BetaAmber.copy(alpha = 0.65f)),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("error_banner_secondary_action_button")
                                    ) {
                                        Text(secLabel)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            InferenceState.Idle -> Unit
        }
    }
}

fun shouldOfferAiSetupAction(errorMessage: String): Boolean {
    return errorMessage.contains("Self & Config", ignoreCase = true) ||
        errorMessage.contains("Open AI Config", ignoreCase = true) ||
        errorMessage.contains(".litertlm", ignoreCase = true) ||
        errorMessage.contains("Onboard", ignoreCase = true) ||
        errorMessage.contains("Local Qwen", ignoreCase = true) ||
        errorMessage.contains("LAN Qwen", ignoreCase = true) ||
        errorMessage.contains("Ollama", ignoreCase = true) ||
        errorMessage.contains("not loaded", ignoreCase = true) ||
        errorMessage.contains("connection refused", ignoreCase = true) ||
        errorMessage.contains("failed to connect", ignoreCase = true) ||
        errorMessage.contains("unreachable", ignoreCase = true) ||
        errorMessage.contains("timed out", ignoreCase = true) ||
        errorMessage.contains("10.0.2.2", ignoreCase = true) ||
        errorMessage.contains("11434", ignoreCase = true) ||
        errorMessage.contains("empty reply", ignoreCase = true)
}

@Composable
fun MetricBarRow(
    title: String,
    value: Float,
    color: Color,
    subtitle: String? = null,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "${(value * 100).toInt()}%",
                style = MaterialTheme.typography.labelLarge,
                color = color
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = { value.coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp)),
            color = color,
            trackColor = color.copy(alpha = 0.18f)
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun QuickFilterChipRow(
    items: List<Pair<String, Boolean>>,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items.forEachIndexed { idx, (label, selected) ->
            FilterChip(
                selected = selected,
                onClick = { onSelect(idx) },
                label = { Text(label, style = MaterialTheme.typography.labelLarge) },
                modifier = Modifier.heightIn(min = 48.dp),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = AlphaCyan.copy(alpha = 0.22f),
                    selectedLabelColor = AlphaCyan
                )
            )
        }
    }
}
