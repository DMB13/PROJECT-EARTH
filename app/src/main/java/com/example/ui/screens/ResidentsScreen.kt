package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ai.DialogueUiState
import com.example.core.Strings
import com.example.simulation.ResidentAgent
import com.example.ui.viewmodel.NeedBarRow
import com.example.viewmodel.ProjectEarthUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResidentsScreen(
    state: ProjectEarthUiState,
    onSelectResident: (String?) -> Unit,
    onSendDialogue: (String, String, Boolean) -> Unit,
    onRun24hDay: () -> Unit
) {
    val lang = state.accessibility.language
    val selectedResident = state.residents.firstOrNull { it.id == state.selectedResidentId }
    var useOfflineScript by remember { mutableStateOf(false) }
    var messageInput by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Kayanga AI Residents (${state.residents.size})", style = MaterialTheme.typography.headlineMedium)
                Text("Utility AI + Behavior Trees + Subjective Episodic Memory", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Button(onClick = onRun24hDay, modifier = Modifier.minimumInteractiveComponentSize().testTag("run_24h_ai_btn")) {
                Icon(Icons.Filled.Analytics, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("24h Soak")
            }
        }

        state.benchmarks.autonomousDayReport?.let { rep ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f))) {
                Text(
                    text = "${rep.summary} Memories=${rep.totalMemoriesFormed}",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(state.residents, key = { it.id }) { res ->
                ResidentCard(
                    resident = res,
                    talkLabel = Strings.get(lang, "talk_resident"),
                    onClick = { onSelectResident(res.id) }
                )
            }
        }
    }

    if (selectedResident != null) {
        ModalBottomSheet(onDismissRequest = { onSelectResident(null) }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("${selectedResident.fullName} (${selectedResident.age})", style = MaterialTheme.typography.titleLarge)
                Text("${selectedResident.occupation} • Speaks ${selectedResident.language.displayName} • LOD ${selectedResident.lodTier.name}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.tertiary)
                Text("Long-Term Goal: ${selectedResident.longTermGoal}", style = MaterialTheme.typography.bodyMedium)

                // Resident Inspector: Needs & Utility AI Breakdown (4.7.1)
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.Psychology, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Utility AI Inspector (\"Why are they doing this?\")", style = MaterialTheme.typography.titleMedium)
                        }
                        NeedBarRow("Hunger", selectedResident.needs.hunger)
                        NeedBarRow("Thirst", selectedResident.needs.thirst)
                        NeedBarRow("Rest", selectedResident.needs.rest)
                        NeedBarRow("Social", selectedResident.needs.social)
                        NeedBarRow("Purpose", selectedResident.needs.purpose)
                        Spacer(Modifier.height(4.dp))
                        selectedResident.utilityBreakdown.take(3).forEach { score ->
                            Text(
                                text = "• ${score.action}: %.2f (%s)".format(score.score, score.rationale),
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }

                // Episodic Memories & Social Relationships (4.4, §8.1)
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Social Relationships & Standing", style = MaterialTheme.typography.titleMedium)
                        val playerStanding = selectedResident.relationships["player"] ?: 20
                        Text("• Your Standing: $playerStanding / 100", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                        selectedResident.relationships.entries
                            .filter { it.key != "player" }
                            .sortedByDescending { it.value }
                            .take(4)
                            .forEach { (otherId, score) ->
                                val otherName = state.residents.firstOrNull { it.id == otherId }?.fullName ?: otherId
                                Text("• $otherName: $score / 100", style = MaterialTheme.typography.labelMedium)
                            }
                    }
                }

                // Episodic Memories (4.4)
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Episodic Memories (Subjective)", style = MaterialTheme.typography.titleMedium)
                        selectedResident.memories.take(4).forEach { mem ->
                            Text(
                                text = "[${mem.source.name} • ${(mem.confidence * 100).toInt()}%] ${mem.what} (${mem.wherePlace})",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }

                // Live Gemini AI Logic Dialogue (4.5)
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Dialogue (${selectedResident.language.code})", style = MaterialTheme.typography.titleMedium)
                            FilterChip(
                                selected = useOfflineScript,
                                onClick = { useOfflineScript = !useOfflineScript },
                                label = { Text(if (useOfflineScript) "Scripted Fallback" else "Gemini AI Logic") }
                            )
                        }

                        val history = state.dialogueHistory[selectedResident.id].orEmpty()
                        history.forEach { msg ->
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = if (msg.isPlayer) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                    else MaterialTheme.colorScheme.surfaceVariant
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(10.dp)) {
                                    Text("${msg.speaker} • ${msg.speechAct} (${msg.sourceLabel})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                                    Text(msg.text, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }

                        when (val ds = state.dialogueUiState) {
                            is DialogueUiState.Loading -> {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    Text("Thinking via Firebase AI Logic...", style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                            is DialogueUiState.Streaming -> {
                                Text("Streaming response...", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
                            }
                            is DialogueUiState.Error -> {
                                Text(ds.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                            }
                            else -> Unit
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = messageInput,
                                onValueChange = { messageInput = it },
                                label = { Text("Ask about market, news, or work...") },
                                modifier = Modifier.weight(1f).testTag("dialogue_input")
                            )
                            Spacer(Modifier.width(8.dp))
                            IconButton(
                                onClick = {
                                    val txt = messageInput
                                    messageInput = ""
                                    onSendDialogue(selectedResident.id, txt, useOfflineScript)
                                },
                                enabled = messageInput.isNotBlank() && state.dialogueUiState !is DialogueUiState.Loading,
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("dialogue_send_btn")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send Dialogue")
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun ResidentCard(
    resident: ResidentAgent,
    talkLabel: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("resident_card_${resident.id}")
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("${resident.fullName} • ${resident.occupation}", style = MaterialTheme.typography.titleMedium)
                    Text("Action: ${resident.currentAction}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.tertiary)
                }
                AssistChip(
                    onClick = onClick,
                    label = { Text(talkLabel) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
            }
            Text(
                text = "Memories: ${resident.memories.size} • Lang: ${resident.language.code} • LOD: ${resident.lodTier.name}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
