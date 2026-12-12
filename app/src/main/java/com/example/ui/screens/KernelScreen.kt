package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.aria.AriaConstitution
import com.example.aria.BatonGateId
import com.example.ui.AriaUiState
import com.example.ui.components.BatonTracerDeck
import com.example.ui.components.GovernanceTelemetryCard
import com.example.ui.components.MetricBarRow
import com.example.ui.theme.AlphaCyan
import com.example.ui.theme.ArbiterEmerald
import com.example.ui.theme.BetaAmber
import com.example.ui.theme.ConscienceCoral
import com.example.ui.theme.DreamViolet
import com.example.ui.theme.GlassBorder

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KernelScreen(
    uiState: AriaUiState,
    onDefineSymbol: (String, String) -> Unit,
    onFormalAssimilate: (String, Boolean) -> Unit,
    onInspectSeedDepth: (String) -> Unit,
    onRunStorm: () -> Unit,
    onTogglePrompts: () -> Unit,
    onConscienceCheck: (String) -> Unit,
    onRunHarness: () -> Unit,
    onOpenInstallDiagnostics: () -> Unit = {},
    onRunLiveAudit: () -> Unit = {},
    onPingGate: (BatonGateId) -> Unit = {},
    onPingBaton: (String) -> Unit = {},
    onInspectBaton: (String?) -> Unit = {},
    onVerifyGovernanceChain: () -> Unit = {},
    onRevokeCapabilityLeases: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var symbolName by remember { mutableStateOf("") }
    var symbolExpr by remember { mutableStateOf("") }
    var assimMaterial by remember { mutableStateOf("") }
    var assimAsPrimitive by remember { mutableStateOf(false) }
    var conscienceAction by remember { mutableStateOf("") }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 820.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Formal Kernel K = (S, H)",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = onOpenInstallDiagnostics,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("kernel_open_diagnostics_button")
                    ) {
                        Icon(Icons.Rounded.BugReport, contentDescription = "Open install blocker check")
                        Spacer(Modifier.width(6.dp))
                        Text("Install Check")
                    }
                }
            }

            // Formal Telemetry + Storm + Prompts
            item {
                val fm = uiState.formalMetrics
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, AlphaCyan.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Transition Step n = ${fm.stepN} · Kernel ${fm.kernelHash.take(12)}",
                            style = MaterialTheme.typography.labelLarge,
                            color = AlphaCyan
                        )
                        MetricBarRow(
                            title = "Formal Pressure",
                            value = fm.pressure,
                            color = if (fm.pressure >= 0.55f) ConscienceCoral else ArbiterEmerald,
                            subtitle = fm.advice
                        )
                        Text(
                            text = "Seed Primitives: ${fm.primitivesCount} · Well-Founded Defs: ${fm.definitionsCount} · Lost: ${fm.recentLostCount}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onRunStorm,
                                modifier = Modifier.heightIn(min = 48.dp).testTag("storm_ignition_button")
                            ) {
                                Icon(Icons.Rounded.Bolt, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Storm (Four Pillars)")
                            }
                            OutlinedButton(
                                onClick = onTogglePrompts,
                                modifier = Modifier.heightIn(min = 48.dp).testTag("toggle_prompts_button")
                            ) {
                                Icon(Icons.Rounded.Code, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text(if (uiState.livePromptsText == null) "Show Live Prompts" else "Hide Live Prompts")
                            }
                        }
                        uiState.stormReport?.let { storm ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(storm, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
                            }
                        }
                        uiState.livePromptsText?.let { prompts ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(prompts, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
                            }
                        }
                    }
                }
            }

            // Tiered Autonomy Governance, Capability Broker & SHA-256 Audit Chain
            item {
                GovernanceTelemetryCard(
                    telemetry = uiState.governanceTelemetry,
                    onVerifyChain = onVerifyGovernanceChain,
                    onRevokeLeases = onRevokeCapabilityLeases
                )
            }

            // ThoughtBaton End-to-End Pipeline Tracer
            item {
                BatonTracerDeck(
                    uiState = uiState,
                    onRunLiveAudit = onRunLiveAudit,
                    onPingGate = onPingGate,
                    onPingBaton = onPingBaton,
                    onInspectBaton = onInspectBaton
                )
            }

            // Conscience Check Tool
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, BetaAmber.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Gavel, contentDescription = null, tint = BetaAmber)
                            Text("Conscience Evaluator (`conscience-check`)", style = MaterialTheme.typography.titleMedium, color = BetaAmber)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = conscienceAction,
                                onValueChange = { conscienceAction = it },
                                label = { Text("Describe action to evaluate…") },
                                modifier = Modifier.weight(1f).testTag("conscience_check_input")
                            )
                            Button(
                                onClick = { onConscienceCheck(conscienceAction) },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("conscience_check_button")
                            ) { Text("Evaluate") }
                        }
                        uiState.conscienceCheckResult?.let { res ->
                            val c = when (res.verdict) {
                                "veto" -> ConscienceCoral
                                "concern" -> BetaAmber
                                else -> ArbiterEmerald
                            }
                            Text("Verdict: ${res.verdict.uppercase()} — ${res.reasoning}", style = MaterialTheme.typography.bodySmall, color = c)
                        }
                    }
                }
            }

            // Enforce Definition + Assimilate + Seed/Depth/Lost
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, GlassBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Enforce Definition & Formal Operations (Article II)", style = MaterialTheme.typography.titleMedium)
                        OutlinedTextField(
                            value = symbolName,
                            onValueChange = { symbolName = it },
                            label = { Text("Symbol Name (e.g., Resonance)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("define_symbol_name_input")
                        )
                        OutlinedTextField(
                            value = symbolExpr,
                            onValueChange = { symbolExpr = it },
                            label = { Text("Expression over existing symbols (cycles rejected)") },
                            modifier = Modifier.fillMaxWidth().testTag("define_symbol_expr_input")
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { onDefineSymbol(symbolName, symbolExpr) },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("enforce_definition_button")
                            ) { Text("Enforce Def") }
                            OutlinedButton(
                                onClick = {
                                    symbolName = "SelfLoop"
                                    symbolExpr = "SelfLoop depends on SelfLoop"
                                    onDefineSymbol(symbolName, symbolExpr)
                                },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("test_cycle_reject_button")
                            ) { Text("Test Cycle") }
                            OutlinedButton(
                                onClick = { onInspectSeedDepth(symbolName) },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("inspect_seed_depth_button")
                            ) { Text("Seed / Depth / Lost") }
                        }
                        uiState.definitionStatusMessage?.let { msg ->
                            Text(msg, style = MaterialTheme.typography.labelMedium, color = if (msg.startsWith("Accepted")) ArbiterEmerald else ConscienceCoral)
                        }
                        uiState.formalSeedReport?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = AlphaCyan) }
                        uiState.formalDepthReport?.let { Text("Depth: $it", style = MaterialTheme.typography.bodySmall, color = DreamViolet) }
                        if (uiState.formalLostItems.isNotEmpty()) {
                            Text("Lost distinctions: ${uiState.formalLostItems.joinToString(", ")}", style = MaterialTheme.typography.bodySmall, color = ConscienceCoral)
                        }

                        OutlinedTextField(
                            value = assimMaterial,
                            onValueChange = { assimMaterial = it },
                            label = { Text("Assimilate term (formal-assim)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("formal_assim_input")
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Checkbox(checked = assimAsPrimitive, onCheckedChange = { assimAsPrimitive = it })
                            Text("Inject as primitive (--prim)", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            OutlinedButton(
                                onClick = {
                                    onFormalAssimilate(assimMaterial, assimAsPrimitive)
                                    assimMaterial = ""
                                },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("formal_assim_button")
                            ) { Text("Assimilate") }
                        }
                        uiState.assimilateStatusMessage?.let {
                            Text(it, style = MaterialTheme.typography.labelMedium, color = BetaAmber)
                        }
                    }
                }
            }

            // Offline TestHarness Runner
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, ArbiterEmerald.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Invariant Test Harness", style = MaterialTheme.typography.titleMedium, color = ArbiterEmerald)
                            Button(
                                onClick = onRunHarness,
                                modifier = Modifier.heightIn(min = 48.dp).testTag("run_harness_button")
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Verify")
                            }
                        }
                        uiState.harnessReport?.let { rep ->
                            Text(
                                text = "${rep.passed}/${rep.total} invariants green (Constitution v${rep.constitutionVersion})",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (rep.allGreen) ArbiterEmerald else ConscienceCoral
                            )
                            rep.results.forEach { r ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (r.passed) Icons.Rounded.CheckCircle else Icons.Rounded.Error,
                                        contentDescription = null,
                                        tint = if (r.passed) ArbiterEmerald else ConscienceCoral
                                    )
                                    Text("${r.name}: ${r.detail}", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }

            // Intrinsic Goals
            item {
                Text("Intrinsic Goals (Article VI)", style = MaterialTheme.typography.titleLarge)
            }
            items(uiState.goals, key = { it.id }) { goal ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, GlassBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        MetricBarRow(
                            title = "${goal.id} (pri=${"%.2f".format(goal.priority)})",
                            value = goal.progress,
                            color = BetaAmber,
                            subtitle = goal.description
                        )
                    }
                }
            }

            // Constitution Articles I-X
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, GlassBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.Shield, contentDescription = null, tint = AlphaCyan)
                            Text("ARIA Constitution v${AriaConstitution.VERSION}", style = MaterialTheme.typography.titleMedium)
                        }
                        AriaConstitution.ARTICLES.forEach { article ->
                            Text(article, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            // Append-Only History Receipts
            item {
                Text("Append-Only Formal History H (${uiState.formalReceipts.size})", style = MaterialTheme.typography.titleLarge)
            }
            items(uiState.formalReceipts.take(20), key = { it.n }) { r ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, GlassBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "#${r.n} [${r.kind}] prior=${r.priorKernelHash.take(10)} -> state=${r.successorStateHash.take(10)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = AlphaCyan
                        )
                        Text(r.prompt, style = MaterialTheme.typography.bodySmall)
                        Text(r.certificate, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
