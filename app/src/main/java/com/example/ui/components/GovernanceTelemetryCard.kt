package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.LockReset
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.aria.GovernanceTelemetrySnapshot
import com.example.ui.theme.AlphaCyan
import com.example.ui.theme.ArbiterEmerald
import com.example.ui.theme.BetaAmber
import com.example.ui.theme.ConscienceCoral
import com.example.ui.theme.GlassBorder

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GovernanceTelemetryCard(
    telemetry: GovernanceTelemetrySnapshot,
    onVerifyChain: () -> Unit,
    onRevokeLeases: () -> Unit,
    modifier: Modifier = Modifier
) {
    val chainAccent = if (telemetry.chainValid) ArbiterEmerald else ConscienceCoral
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, chainAccent.copy(alpha = 0.55f)),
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
                        imageVector = Icons.Rounded.Security,
                        contentDescription = "Autonomy Governance & Audit Chain",
                        tint = chainAccent
                    )
                    Column {
                        Text(
                            text = "Autonomy Governance & Audit Chain",
                            style = MaterialTheme.typography.titleMedium,
                            color = chainAccent
                        )
                        Text(
                            text = "${telemetry.chainEntryCount} hash-chained records · ${telemetry.autoRollbackCount} auto-rollbacks",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Icon(
                    imageVector = if (telemetry.chainValid) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                    contentDescription = if (telemetry.chainValid) "Hash chain verified" else "Hash chain integrity error",
                    tint = chainAccent,
                    modifier = Modifier.size(22.dp)
                )
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, GlassBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "SHA-256 Chain: ${telemetry.chainSummary}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = chainAccent
                    )
                    Text(
                        text = "Capability Broker: ${telemetry.activeLeaseSummary}",
                        style = MaterialTheme.typography.bodySmall,
                        color = AlphaCyan
                    )
                    Text(
                        text = "SLO Watchdog: ${telemetry.sloStatusLabel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (telemetry.autoRollbackCount > 0) BetaAmber else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Telemetry: P95=${telemetry.p95LatencyMs}ms · Err=${"%.1f".format(telemetry.crashRatePercent)}% · ${telemetry.lastAdversarialSummary}" +
                            (telemetry.lastRecoveryMs?.let { " · Recovery=${it}ms" } ?: ""),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    telemetry.lastReport?.let { rep ->
                        val repColor = if (rep.approved) ArbiterEmerald else ConscienceCoral
                        Text(
                            text = "Last Verdict: ${rep.summary}",
                            style = MaterialTheme.typography.labelMedium,
                            color = repColor
                        )
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onVerifyChain,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("verify_governance_chain_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VerifiedUser,
                        contentDescription = "Verify SHA-256 chain"
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Verify Chain")
                }
                OutlinedButton(
                    onClick = onRevokeLeases,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("revoke_leases_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LockReset,
                        contentDescription = "Revoke active capability leases"
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Revoke Leases (${telemetry.activeLeaseCount})")
                }
            }
        }
    }
}
