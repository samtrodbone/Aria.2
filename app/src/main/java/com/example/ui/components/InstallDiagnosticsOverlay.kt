package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.diag.DiagnosticSeverity
import com.example.diag.InstallBlockerCheck
import com.example.diag.InstallDiagnosticsReport
import com.example.diag.InstallDiagnosticsUtility
import com.example.diag.TargetApkComparison
import com.example.ui.theme.AlphaCyan
import com.example.ui.theme.ArbiterEmerald
import com.example.ui.theme.BetaAmber
import com.example.ui.theme.ConscienceCoral
import com.example.ui.theme.DeepSlateSurface
import com.example.ui.theme.DreamViolet
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.ObsidianCanvas
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InstallDiagnosticsOverlay(
    report: InstallDiagnosticsReport?,
    isRunning: Boolean,
    onRefresh: () -> Unit,
    onInspectTargetApk: (Uri) -> Unit,
    onClearTargetApk: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onClose: () -> Unit
) {
    BackHandler(enabled = true) { onClose() }

    val context = LocalContext.current
    var copiedFeedback by remember { mutableStateOf(false) }
    LaunchedEffect(copiedFeedback) {
        if (copiedFeedback) {
            delay(2200L)
            copiedFeedback = false
        }
    }

    val apkPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onInspectTargetApk(uri)
        }
    }

    val overallSeverity = report?.overallStatus ?: DiagnosticSeverity.INFO
    val overallAccent = severityColor(overallSeverity)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianCanvas.copy(alpha = 0.96f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(12.dp)
            .testTag("install_diagnostics_overlay")
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = DeepSlateSurface,
            border = BorderStroke(1.dp, overallAccent.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 860.dp)
                .align(Alignment.Center)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // ── Debug Overlay Header ───────────────────────────────────────
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BugReport,
                            contentDescription = "Install diagnostics debug overlay",
                            tint = overallAccent
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "APK Install Blocker Diagnostics",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                SeverityPill(severity = overallSeverity)
                            }
                            Text(
                                text = if (report != null) {
                                    "${report.packageName} · v${report.versionName} (${report.versionCode})"
                                } else {
                                    "Scanning package, certificates, storage & ABIs…"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            report?.signingFingerprints?.firstOrNull()?.let { fp ->
                                Text(
                                    text = "Cert SHA-256: ${fp.sha256.take(26)}…",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = AlphaCyan,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("diagnostics_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close install diagnostics overlay",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // ── Action Row ────────────────────────────────────────────────
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = onRefresh,
                        enabled = !isRunning,
                        colors = ButtonDefaults.buttonColors(containerColor = AlphaCyan),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("diagnostics_refresh_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (isRunning) "Scanning…" else "Re-Scan")
                    }

                    OutlinedButton(
                        onClick = {
                            apkPicker.launch(
                                arrayOf(
                                    "application/vnd.android.package-archive",
                                    "application/octet-stream",
                                    "*/*"
                                )
                            )
                        },
                        enabled = !isRunning,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("diagnostics_pick_apk_button")
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = DreamViolet)
                        Spacer(Modifier.width(6.dp))
                        Text("Inspect Target .apk")
                    }

                    OutlinedButton(
                        onClick = {
                            report?.let {
                                copyTextToClipboard(context, it.formattedPlainReport())
                                copiedFeedback = true
                            }
                        },
                        enabled = report != null,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("diagnostics_copy_button")
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (copiedFeedback) "Copied" else "Copy Report")
                    }

                    OutlinedButton(
                        onClick = onOpenAppSettings,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("diagnostics_app_info_button")
                    ) {
                        Icon(Icons.Rounded.Settings, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("App Info")
                    }
                }

                if (isRunning) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp),
                        color = AlphaCyan
                    )
                }

                if (report != null) {
                    // ── Quick Telemetry Strip ─────────────────────────────────
                    val certType = report.signingFingerprints.firstOrNull()?.let {
                        if (it.isDebugCertificate) "Debug Key" else "Release Key"
                    } ?: "Unknown"
                    val abiSummary = report.apkBundledAbis
                        .ifEmpty { report.deviceAbis }
                        .joinToString(", ")
                        .ifBlank { "universal" }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        TelemetryMiniTile(
                            label = "Storage Free",
                            value = InstallDiagnosticsUtility.formatBytes(report.freeInternalBytes),
                            accent = if (report.freeInternalBytes < 250L * 1024L * 1024L) ConscienceCoral else ArbiterEmerald
                        )
                        TelemetryMiniTile(
                            label = "Signing Cert",
                            value = certType,
                            accent = if (certType == "Debug Key") BetaAmber else ArbiterEmerald
                        )
                        TelemetryMiniTile(
                            label = "ABIs (API ${report.deviceSdkInt})",
                            value = abiSummary,
                            accent = AlphaCyan
                        )
                        TelemetryMiniTile(
                            label = "User Profiles",
                            value = if (report.userProfileCount > 1) "${report.userProfileCount} (Multi)" else "1 (Primary)",
                            accent = if (report.userProfileCount > 1) BetaAmber else ArbiterEmerald
                        )
                    }

                    // ── Scrollable Diagnostic Checks & Target APK Comparison ──
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        report.targetApkComparison?.let { comparison ->
                            item(key = "target_apk_comparison") {
                                TargetApkComparisonCard(
                                    comparison = comparison,
                                    onClear = onClearTargetApk
                                )
                            }
                        }

                        items(report.checks, key = { it.id }) { check ->
                            DiagnosticCheckCard(check = check)
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Collecting device, certificate, storage, and package diagnostics…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryMiniTile(
    label: String,
    value: String,
    accent: Color
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontFamily = FontFamily.Monospace,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TargetApkComparisonCard(
    comparison: TargetApkComparison,
    onClear: () -> Unit
) {
    val accent = severityColor(comparison.verdictSeverity)
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.5.dp, accent.copy(alpha = 0.75f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("target_apk_comparison_card")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    SeverityPill(severity = comparison.verdictSeverity)
                    Text(
                        text = "Target APK: ${comparison.fileName}",
                        style = MaterialTheme.typography.titleSmall,
                        color = accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                TextButton(
                    onClick = onClear,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("diagnostics_clear_apk_button")
                ) {
                    Text("Clear")
                }
            }

            Text(
                text = comparison.verdictSummary,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Text(
                text = "Pkg: ${comparison.packageName} · v${comparison.versionName} (${comparison.versionCode}) · " +
                    "SDK ${comparison.minSdk}..${comparison.targetSdk} · " +
                    "ABIs: ${comparison.nativeAbisDetected.ifEmpty { listOf("universal/none") }.joinToString(", ")}",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (comparison.certSha256List.isNotEmpty()) {
                Text(
                    text = "APK Cert SHA-256: ${comparison.certSha256List.first().take(32)}…",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = AlphaCyan
                )
            }

            comparison.blockerReasons.forEach { reason ->
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = accent.copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "• $reason",
                        style = MaterialTheme.typography.bodySmall,
                        color = accent,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DiagnosticCheckCard(check: InstallBlockerCheck) {
    val accent = severityColor(check.severity)
    val icon = when (check.severity) {
        DiagnosticSeverity.BLOCKER -> Icons.Rounded.Error
        DiagnosticSeverity.WARN -> Icons.Rounded.Warning
        DiagnosticSeverity.INFO -> Icons.Rounded.Info
        DiagnosticSeverity.PASS -> Icons.Rounded.CheckCircle
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, accent.copy(alpha = if (check.severity == DiagnosticSeverity.PASS) 0.35f else 0.7f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("diag_check_${check.id}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = check.severity.label,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = check.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = check.category,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                SeverityPill(severity = check.severity)
            }

            Text(
                text = check.summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (check.detail.isNotBlank()) {
                Text(
                    text = check.detail,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (check.remediation.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = accent.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Fix: ${check.remediation}",
                        style = MaterialTheme.typography.bodySmall,
                        color = accent,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SeverityPill(severity: DiagnosticSeverity) {
    val accent = severityColor(severity)
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = accent.copy(alpha = 0.18f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.7f))
    ) {
        Text(
            text = severity.label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = accent,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

private fun severityColor(severity: DiagnosticSeverity): Color = when (severity) {
    DiagnosticSeverity.BLOCKER -> ConscienceCoral
    DiagnosticSeverity.WARN -> BetaAmber
    DiagnosticSeverity.INFO -> AlphaCyan
    DiagnosticSeverity.PASS -> ArbiterEmerald
}

private fun copyTextToClipboard(context: Context, text: String) {
    runCatching {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.setPrimaryClip(ClipData.newPlainText("ARIA Install Diagnostics", text))
    }
}
