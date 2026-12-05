package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.aria.BatonGateId
import com.example.aria.BatonHopStatus
import com.example.aria.BatonVerdict
import com.example.aria.ClaimedTraitStatus
import com.example.aria.GatePingReport
import com.example.aria.ThoughtBaton
import com.example.ui.AriaUiState
import com.example.ui.theme.AlphaCyan
import com.example.ui.theme.ArbiterEmerald
import com.example.ui.theme.BetaAmber
import com.example.ui.theme.ConscienceCoral
import com.example.ui.theme.DreamViolet
import com.example.ui.theme.GlassBorder

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BatonTracerDeck(
    uiState: AriaUiState,
    onRunLiveAudit: () -> Unit,
    onPingGate: (BatonGateId) -> Unit,
    onPingBaton: (String) -> Unit,
    onInspectBaton: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    var batonQuery by remember { mutableStateOf("") }
    val traits = uiState.claimedTraitStatuses
    val provenCount = traits.count { it.verdict == BatonVerdict.PROVEN || it.verdict == BatonVerdict.VETOED }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, DreamViolet.copy(alpha = 0.55f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AccountTree,
                        contentDescription = "Thought Baton Tracer",
                        tint = DreamViolet
                    )
                    Column {
                        Text(
                            text = "ThoughtBaton Pipeline Tracer",
                            style = MaterialTheme.typography.titleMedium,
                            color = DreamViolet
                        )
                        Text(
                            text = "$provenCount/${traits.size} claimed traits empirically verified",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Button(
                    onClick = onRunLiveAudit,
                    enabled = !uiState.isRunningLiveAudit,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("run_full_live_audit_button")
                ) {
                    if (uiState.isRunningLiveAudit) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Audit all branches"
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(if (uiState.isRunningLiveAudit) "Auditing…" else "Audit All")
                }
            }

            uiState.liveAuditSummary?.let { summary ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, GlassBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("live_audit_summary_banner")
                ) {
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            // Claimed Traits Scorecard
            if (traits.isNotEmpty()) {
                Text(
                    text = "Claimed Trait Verification Matrix",
                    style = MaterialTheme.typography.titleSmall,
                    color = AlphaCyan
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    traits.forEach { trait ->
                        TraitClaimVerificationCard(
                            trait = trait,
                            onPingMarker = { marker ->
                                batonQuery = marker
                                onPingBaton(marker)
                            }
                        )
                    }
                }
            }

            // Junction Ping Chips
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Radar,
                    contentDescription = "Junction Gate Ping",
                    tint = AlphaCyan,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Ping Architecture Junction",
                    style = MaterialTheme.typography.titleSmall,
                    color = AlphaCyan
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                BatonGateId.entries.forEach { gate ->
                    val pingCount = uiState.gatePings.firstOrNull { it.gate == gate }?.totalHandOffs ?: 0
                    val selected = uiState.selectedPingReport?.gate == gate
                    FilterChip(
                        selected = selected,
                        onClick = { onPingGate(gate) },
                        label = {
                            Text(
                                text = "${gate.label} ($pingCount)",
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("gate_chip_${gate.name}"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AlphaCyan.copy(alpha = 0.22f),
                            selectedLabelColor = AlphaCyan
                        )
                    )
                }
            }

            uiState.selectedPingReport?.let { ping ->
                GatePingReportCard(ping)
            }

            // Baton Marker Code Lookup
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = batonQuery,
                    onValueChange = { batonQuery = it },
                    label = { Text("Marker code (e.g., BTN-A1B2)") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("baton_ping_input")
                )
                OutlinedButton(
                    onClick = { onPingBaton(batonQuery) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("baton_ping_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Ping marker code"
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Ping")
                }
            }

            uiState.inspectedBaton?.let { inspected ->
                BatonHopTraceCard(
                    baton = inspected,
                    expanded = true,
                    onToggleExpand = { onInspectBaton(null) }
                )
            }

            // Recent Batons
            if (uiState.recentBatons.isNotEmpty()) {
                Text(
                    text = "Recent Marker Handoffs (${uiState.recentBatons.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = BetaAmber
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    uiState.recentBatons.take(10).forEach { baton ->
                        val isInspected = uiState.inspectedBaton?.batonId == baton.batonId
                        if (!isInspected) {
                            BatonHopTraceCard(
                                baton = baton,
                                expanded = false,
                                onToggleExpand = { onInspectBaton(baton.batonId) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TraitClaimVerificationCard(
    trait: ClaimedTraitStatus,
    onPingMarker: (String) -> Unit
) {
    val badgeColor = verdictColor(trait.verdict)
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(enabled = !trait.lastMarkerCode.isNullOrBlank()) {
                trait.lastMarkerCode?.let(onPingMarker)
            }
            .testTag("trait_status_card_${trait.traitId}")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = trait.branch.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = AlphaCyan,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = badgeColor.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.65f))
                ) {
                    Text(
                        text = "${trait.verdict.name} ${trait.passedGatesCount}/${trait.totalRequiredCount}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Text(
                text = trait.claimStatement,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = trait.detail,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun GatePingReportCard(ping: GatePingReport) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = AlphaCyan.copy(alpha = 0.09f),
        border = BorderStroke(1.dp, AlphaCyan.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("selected_gate_ping_card")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "${ping.gate.label} · ${ping.gate.moduleName}",
                style = MaterialTheme.typography.titleSmall,
                color = AlphaCyan
            )
            Text(
                text = "Hand-offs: ${ping.totalHandOffs} · Passed: ${ping.passedCount} · Repaired: ${ping.repairedCount} · Vetoed: ${ping.vetoedCount} · Failed: ${ping.failedCount}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            ping.lastMarkerCode?.let { code ->
                Text(
                    text = "Last marker: $code — ${ping.lastDeltaNote.orEmpty()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun BatonHopTraceCard(
    baton: ThoughtBaton,
    expanded: Boolean,
    onToggleExpand: () -> Unit
) {
    val badgeColor = verdictColor(baton.verdict)
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.6f)),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onToggleExpand)
            .testTag("baton_trace_card_${baton.batonId}")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = when (baton.verdict) {
                            BatonVerdict.PROVEN -> Icons.Rounded.CheckCircle
                            BatonVerdict.VETOED -> Icons.Rounded.Gavel
                            else -> Icons.Rounded.Error
                        },
                        contentDescription = baton.verdict.name,
                        tint = badgeColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "${baton.markerCode} · ${baton.branch.label}",
                        style = MaterialTheme.typography.labelLarge,
                        color = badgeColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "${baton.satisfiedRequiredCount()}/${baton.requiredGateCount()} gates",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = baton.triggerSummary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (expanded) {
                if (baton.missingRequiredGates.isNotEmpty()) {
                    Text(
                        text = "Missing gates: ${baton.missingRequiredGates.joinToString(", ") { it.label }}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ConscienceCoral
                    )
                }
                baton.hops.forEach { hop ->
                    val hopColor = hopStatusColor(hop.status)
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, GlassBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "#${hop.seq} ${hop.gate.label}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = hopColor
                                )
                                Text(
                                    text = hop.status.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = hopColor
                                )
                            }
                            Text(
                                text = hop.moduleName,
                                style = MaterialTheme.typography.labelSmall,
                                color = AlphaCyan
                            )
                            Text(
                                text = hop.deltaNote,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "in=${hop.inputDigest} -> out=${hop.outputDigest}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun verdictColor(verdict: BatonVerdict): Color = when (verdict) {
    BatonVerdict.PROVEN -> ArbiterEmerald
    BatonVerdict.VETOED -> BetaAmber
    BatonVerdict.PARTIAL -> BetaAmber
    BatonVerdict.IN_FLIGHT -> AlphaCyan
    BatonVerdict.BROKEN_WIRE -> ConscienceCoral
}

private fun hopStatusColor(status: BatonHopStatus): Color = when (status) {
    BatonHopStatus.PASSED -> ArbiterEmerald
    BatonHopStatus.REPAIRED -> BetaAmber
    BatonHopStatus.VETOED -> BetaAmber
    BatonHopStatus.BYPASSED -> AlphaCyan
    BatonHopStatus.FAILED -> ConscienceCoral
}
