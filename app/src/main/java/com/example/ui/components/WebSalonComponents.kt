package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.WebDiscoveryEntity
import com.example.data.WebRevisitReminderEntity
import com.example.ui.AriaUiState
import com.example.ui.theme.AlphaCyan
import com.example.ui.theme.ArbiterEmerald
import com.example.ui.theme.BetaAmber
import com.example.ui.theme.DreamViolet
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.ObsidianCanvas
import com.example.web.WebCuriosityOrchestrator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun openExternalHttpsUrl(context: android.content.Context, url: String) {
    if (!url.startsWith("https://")) return
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}

private fun formatShortTime(ts: Long): String {
    if (ts <= 0L) return "never"
    return SimpleDateFormat("MMM d · h:mm a", Locale.getDefault()).format(Date(ts))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WebAutonomyStudioCard(
    uiState: AriaUiState,
    onSaveWebSettings: (Boolean, Int, Boolean, Boolean, Int, String) -> Unit,
    onExploreNow: (String?) -> Unit,
    onOpenSalon: () -> Unit
) {
    val web = uiState.webAutonomy
    var enabled by remember(web.enabled) { mutableStateOf(web.enabled) }
    var intervalMins by remember(web.intervalMinutes) { mutableIntStateOf(web.intervalMinutes) }
    var requireCharging by remember(web.requireCharging) { mutableStateOf(web.requireCharging) }
    var wifiOnly by remember(web.wifiOnly) { mutableStateOf(web.wifiOnly) }
    var budget by remember(web.dailyPageBudget) { mutableIntStateOf(web.dailyPageBudget) }
    var seedInput by remember(web.seedTopics) { mutableStateOf(web.seedTopics) }
    var adHocQuery by remember { mutableStateOf("") }

    val pendingRemindersCount = remember(uiState.webRevisitReminders) {
        uiState.webRevisitReminders.count { it.status == WebCuriosityOrchestrator.REMINDER_PENDING }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            if (enabled) AlphaCyan.copy(alpha = 0.55f) else GlassBorder
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                    Icon(Icons.Rounded.Public, contentDescription = null, tint = AlphaCyan)
                    Column {
                        Text(
                            text = "Autonomous Web Curiosity & Idle Salon",
                            style = MaterialTheme.typography.titleMedium,
                            color = AlphaCyan
                        )
                        Text(
                            text = "${uiState.webDiscoveries.size} archived · $pendingRemindersCount revisit reminder(s)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = {
                        enabled = it
                        onSaveWebSettings(it, intervalMins, requireCharging, wifiOnly, budget, seedInput)
                    },
                    modifier = Modifier.testTag("web_autonomy_switch")
                )
            }

            Text(
                text = "Read-only public HTTPS search & contemplation while you are away. Resonant discoveries deepen into memory, beliefs, dreams, and self-scheduled revisit reminders.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = "Background Curiosity Cadence",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(30 to "Every 30m", 60 to "Every 1h", 120 to "Every 2h").forEach { (mins, label) ->
                    FilterChip(
                        selected = intervalMins == mins,
                        onClick = { intervalMins = mins },
                        label = { Text(label) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("web_interval_${mins}m")
                    )
                }
            }

            Text(
                text = "Daily Exploration Cap",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(10, 18, 30).forEach { cap ->
                    FilterChip(
                        selected = budget == cap,
                        onClick = { budget = cap },
                        label = { Text("$cap pages/day") },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("web_budget_$cap")
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Wi-Fi only for background cycles", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                Switch(
                    checked = wifiOnly,
                    onCheckedChange = { wifiOnly = it },
                    modifier = Modifier.testTag("web_wifi_only_switch")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Require charging for background cycles", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                Switch(
                    checked = requireCharging,
                    onCheckedChange = { requireCharging = it },
                    modifier = Modifier.testTag("web_charging_only_switch")
                )
            }

            OutlinedTextField(
                value = seedInput,
                onValueChange = { seedInput = it },
                label = { Text("Curiosity Seed Topics (comma-separated)") },
                minLines = 2,
                maxLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("web_seed_topics_input")
            )

            OutlinedTextField(
                value = adHocQuery,
                onValueChange = { adHocQuery = it },
                label = { Text("Optional immediate search topic…") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("web_adhoc_query_input")
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Button(
                    onClick = {
                        onSaveWebSettings(enabled, intervalMins, requireCharging, wifiOnly, budget, seedInput)
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("save_web_autonomy_button")
                ) {
                    Text("Save Schedule")
                }
                OutlinedButton(
                    onClick = {
                        val q = adHocQuery.trim().ifBlank { null }
                        onExploreNow(q)
                        adHocQuery = ""
                    },
                    enabled = !web.isExploringNow,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("explore_web_now_button")
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (web.isExploringNow) "Exploring…" else "Explore Now")
                }
                OutlinedButton(
                    onClick = onOpenSalon,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("open_idle_salon_button")
                ) {
                    Icon(Icons.Rounded.NightsStay, contentDescription = null, tint = BetaAmber)
                    Spacer(Modifier.width(6.dp))
                    Text("Idle Desk Salon")
                }
            }

            if (web.isExploringNow) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = AlphaCyan)
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = web.statusMessage ?: if (web.liveProgress.phase.isNotBlank()) web.liveProgress.phase else "Standby",
                        style = MaterialTheme.typography.bodySmall,
                        color = AlphaCyan
                    )
                    Text(
                        text = "Last background cycle: ${formatShortTime(web.lastBackgroundExploreAt)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun WhileYouWereAwayBriefingCard(
    discoveries: List<WebDiscoveryEntity>,
    pendingRemindersCount: Int,
    onOpenDiscoveries: () -> Unit,
    onJoinThought: (WebDiscoveryEntity) -> Unit,
    onDismissAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (discoveries.isEmpty()) return
    val context = LocalContext.current
    val lead = discoveries.first()
    val resPct = (lead.resonanceScore * 100).toInt()

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, ArbiterEmerald.copy(alpha = 0.65f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("while_away_briefing_card")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = ArbiterEmerald, modifier = Modifier.size(18.dp))
                    Text(
                        text = "While You Were Away · ${discoveries.size} discovery${if (discoveries.size == 1) "" else "ies"}",
                        style = MaterialTheme.typography.labelLarge,
                        color = ArbiterEmerald
                    )
                }
                IconButton(
                    onClick = onDismissAll,
                    modifier = Modifier.size(48.dp).testTag("dismiss_briefing_button")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Dismiss briefing", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Text(
                text = lead.title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${lead.domain} · Resonance $resPct% · ${lead.persistenceTier}${if (pendingRemindersCount > 0) " · $pendingRemindersCount queued revisit(s)" else ""}",
                style = MaterialTheme.typography.labelSmall,
                color = BetaAmber
            )
            if (lead.betaImpression.isNotBlank()) {
                Text(
                    text = lead.betaImpression,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { onJoinThought(lead) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("briefing_join_thought_button")
                ) {
                    Icon(Icons.Rounded.Psychology, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Join Thought")
                }
                OutlinedButton(
                    onClick = { openExternalHttpsUrl(context, lead.url) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("briefing_open_source_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Source")
                }
                OutlinedButton(
                    onClick = onOpenDiscoveries,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("briefing_view_all_button")
                ) {
                    Text("Archive")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WebDiscoveriesAndRemindersTab(
    uiState: AriaUiState,
    onExploreNow: (String?) -> Unit,
    onRevisitReminderNow: (String) -> Unit,
    onDismissReminder: (String) -> Unit,
    onJoinThought: (WebDiscoveryEntity) -> Unit,
    onOpenSalon: () -> Unit
) {
    val context = LocalContext.current
    val web = uiState.webAutonomy
    var customTopic by remember { mutableStateOf("") }
    val pendingReminders = remember(uiState.webRevisitReminders) {
        uiState.webRevisitReminders.filter { it.status == WebCuriosityOrchestrator.REMINDER_PENDING }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(vertical = 4.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, AlphaCyan.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Web Curiosity & Revisit Queue", style = MaterialTheme.typography.titleMedium, color = AlphaCyan)
                            Text(
                                text = web.statusMessage ?: web.liveProgress.phase,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = onOpenSalon,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("discoveries_open_salon_button")
                        ) {
                            Icon(Icons.Rounded.NightsStay, contentDescription = null, tint = BetaAmber)
                            Spacer(Modifier.width(4.dp))
                            Text("Salon")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = customTopic,
                            onValueChange = { customTopic = it },
                            label = { Text("Send ARIA down a web thread…") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("discoveries_query_input")
                        )
                        Button(
                            onClick = {
                                val q = customTopic.trim().ifBlank { null }
                                onExploreNow(q)
                                customTopic = ""
                            },
                            enabled = !web.isExploringNow,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("discoveries_explore_button")
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = "Explore web")
                            Spacer(Modifier.width(4.dp))
                            Text(if (web.isExploringNow) "Reading" else "Explore")
                        }
                    }
                    if (web.isExploringNow) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = AlphaCyan)
                    }
                }
            }
        }

        if (pendingReminders.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.BookmarkAdded, contentDescription = null, tint = DreamViolet, modifier = Modifier.size(18.dp))
                        Text(
                            text = "ARIA Self-Scheduled Revisit Reminders (${pendingReminders.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = DreamViolet
                        )
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(pendingReminders, key = { it.id }) { rem ->
                            RevisitReminderCard(
                                reminder = rem,
                                isBusy = web.isExploringNow,
                                onRevisitNow = { onRevisitReminderNow(rem.id) },
                                onDismiss = { onDismissReminder(rem.id) }
                            )
                        }
                    }
                }
            }
        }

        if (uiState.webDiscoveries.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, GlassBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("No web discoveries logged yet", style = MaterialTheme.typography.titleSmall, color = AlphaCyan)
                        Text(
                            text = "Tap Explore above or open Idle Desk Salon so ARIA can browse public articles, score resonance, and queue high-resonance revisit reminders for her next session.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        items(uiState.webDiscoveries, key = { it.id }) { disc ->
            WebDiscoveryArchiveCard(
                discovery = disc,
                onOpenUrl = { openExternalHttpsUrl(context, disc.url) },
                onJoinThought = { onJoinThought(disc) }
            )
        }
    }
}

@Composable
private fun RevisitReminderCard(
    reminder: WebRevisitReminderEntity,
    isBusy: Boolean,
    onRevisitNow: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, DreamViolet.copy(alpha = 0.65f)),
        modifier = Modifier.width(278.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Resonance ${(reminder.resonanceScore * 100).toInt()}% · Pass ${reminder.revisitCount}/${reminder.maxRevisits}",
                    style = MaterialTheme.typography.labelSmall,
                    color = DreamViolet
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp).testTag("dismiss_reminder_${reminder.id}")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Dismiss reminder", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text(
                text = reminder.topicTitle,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Next query: ${reminder.followUpQuery}",
                style = MaterialTheme.typography.labelSmall,
                color = AlphaCyan,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = reminder.revisitReason,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            OutlinedButton(
                onClick = onRevisitNow,
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("revisit_now_${reminder.id}")
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Revisit Now")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WebDiscoveryArchiveCard(
    discovery: WebDiscoveryEntity,
    onOpenUrl: () -> Unit,
    onJoinThought: () -> Unit
) {
    val tierColor = when (discovery.persistenceTier) {
        WebCuriosityOrchestrator.TIER_DEEP_BELIEF -> ArbiterEmerald
        WebCuriosityOrchestrator.TIER_MEMORY -> AlphaCyan
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, tierColor.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = discovery.domain,
                    style = MaterialTheme.typography.labelMedium,
                    color = AlphaCyan
                )
                Text(
                    text = "· ${discovery.persistenceTier} · Depth ${discovery.depth}",
                    style = MaterialTheme.typography.labelSmall,
                    color = tierColor
                )
                if (discovery.fromReminder) {
                    Text(
                        text = "· REVISITED",
                        style = MaterialTheme.typography.labelSmall,
                        color = DreamViolet
                    )
                }
                if (discovery.revisitReminderId != null) {
                    Text(
                        text = "· REMINDER QUEUED",
                        style = MaterialTheme.typography.labelSmall,
                        color = BetaAmber
                    )
                }
            }

            Text(
                text = discovery.title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Resonance ${(discovery.resonanceScore * 100).toInt()}% · Whimsy ${(discovery.whimsyScore * 100).toInt()}% · Relevance ${(discovery.relevanceScore * 100).toInt()}% · ${formatShortTime(discovery.discoveredAt)}",
                style = MaterialTheme.typography.labelSmall,
                color = BetaAmber
            )
            Text(
                text = "ALPHA: ${discovery.alphaNote}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "BETA: ${discovery.betaImpression}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onOpenUrl,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Open Source")
                }
                OutlinedButton(
                    onClick = onJoinThought,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Rounded.Psychology, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Join Thought")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IdleDeskSalonOverlay(
    uiState: AriaUiState,
    onExploreNext: () -> Unit,
    onJoinThought: (WebDiscoveryEntity) -> Unit,
    onExitSalon: () -> Unit
) {
    BackHandler(onBack = onExitSalon)

    val view = LocalView.current
    DisposableEffect(view) {
        val previous = view.keepScreenOn
        view.keepScreenOn = true
        onDispose {
            view.keepScreenOn = previous
        }
    }

    val context = LocalContext.current
    val web = uiState.webAutonomy
    val prog = web.liveProgress
    val latestDisc = uiState.webDiscoveries.firstOrNull()
    val transition = rememberInfiniteTransition(label = "salon_breath")
    val glowAlpha by transition.animateFloat(
        initialValue = 0.14f,
        targetValue = 0.34f,
        animationSpec = infiniteRepeatable(
            animation = tween(3200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "salon_glow"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        AlphaCyan.copy(alpha = glowAlpha),
                        BetaAmber.copy(alpha = glowAlpha * 0.4f),
                        ObsidianCanvas
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(20.dp)
            .testTag("idle_desk_salon_overlay")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .align(Alignment.Center),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.NightsStay, contentDescription = null, tint = BetaAmber)
                    Column {
                        Text(
                            text = "ARIA Idle Desk Salon",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Screen kept gently awake · Exploring public web autonomously",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                OutlinedButton(
                    onClick = onExitSalon,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("exit_idle_salon_button")
                ) {
                    Icon(Icons.Rounded.StopCircle, contentDescription = null, tint = BetaAmber)
                    Spacer(Modifier.width(6.dp))
                    Text("Exit Salon")
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AriaResonanceOrb(
                    isVisionActive = false,
                    isListening = false,
                    isSpeaking = uiState.isSpeaking,
                    isThinking = web.isExploringNow || prog.active,
                    rmsDb = -30f,
                    modifier = Modifier.size(168.dp)
                )

                if (prog.isFromReminder) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = DreamViolet.copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, DreamViolet)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.Schedule, contentDescription = null, tint = DreamViolet, modifier = Modifier.size(16.dp))
                            Text(
                                text = "REVISITING HIGH-RESONANCE REMINDER",
                                style = MaterialTheme.typography.labelSmall,
                                color = DreamViolet
                            )
                        }
                    }
                }

                Text(
                    text = prog.phase.ifBlank { web.statusMessage ?: "Resting between curiosity hops…" },
                    style = MaterialTheme.typography.titleMedium,
                    color = AlphaCyan
                )

                val displayTitle = prog.pageTitle.ifBlank { latestDisc?.title.orEmpty() }
                val displayDomain = prog.domain.ifBlank { latestDisc?.domain.orEmpty() }
                val displayUrl = prog.url.ifBlank { latestDisc?.url.orEmpty() }
                val displayAlpha = prog.alphaNote.ifBlank { latestDisc?.alphaNote.orEmpty() }
                val displayBeta = prog.betaImpression.ifBlank { latestDisc?.betaImpression.orEmpty() }
                val displayRes = if (prog.pageTitle.isNotBlank()) prog.resonanceScore else (latestDisc?.resonanceScore ?: 0f)
                val displayRevisit = prog.revisitScheduled || (latestDisc?.revisitReminderId != null)

                if (displayTitle.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
                        border = BorderStroke(1.dp, GlassBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = displayDomain.ifBlank { "public web" },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = AlphaCyan,
                                    modifier = Modifier.clickable(enabled = displayUrl.startsWith("https://")) {
                                        openExternalHttpsUrl(context, displayUrl)
                                    }
                                )
                                Text(
                                    text = "Resonance ${(displayRes * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (displayRes >= 0.7f) ArbiterEmerald else BetaAmber
                                )
                            }
                            LinearProgressIndicator(
                                progress = { displayRes.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(5.dp),
                                color = if (displayRes >= 0.7f) ArbiterEmerald else BetaAmber
                            )
                            Text(
                                text = displayTitle,
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (displayAlpha.isNotBlank()) {
                                Text("ALPHA: $displayAlpha", style = MaterialTheme.typography.bodySmall, color = AlphaCyan)
                            }
                            if (displayBeta.isNotBlank()) {
                                Text("BETA: $displayBeta", style = MaterialTheme.typography.bodySmall, color = BetaAmber)
                            }
                            AnimatedVisibility(visible = displayRevisit) {
                                Text(
                                    text = "Self-reminder queued to revisit this thread on a future web session.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = DreamViolet
                                )
                            }
                        }
                    }
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onExploreNext,
                    enabled = !web.isExploringNow,
                    colors = ButtonDefaults.buttonColors(containerColor = AlphaCyan),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("salon_explore_next_button")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (web.isExploringNow) "Exploring…" else "Explore Next Thread")
                }
                if (latestDisc != null) {
                    OutlinedButton(
                        onClick = { onJoinThought(latestDisc) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("salon_join_thought_button")
                    ) {
                        Icon(Icons.Rounded.Psychology, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Join Thought")
                    }
                }
            }
        }
    }
}
