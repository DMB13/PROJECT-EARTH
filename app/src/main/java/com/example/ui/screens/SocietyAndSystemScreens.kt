package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.AccessibilityConfig
import com.example.core.AppLanguage
import com.example.core.DataLicenseRegister
import com.example.core.PerformanceProfile
import com.example.core.Strings
import com.example.data.SharedTradeDoc
import com.example.society.DoubleEntryLedger
import com.example.society.EconomyEngine
import com.example.society.JobPosting
import com.example.society.JurisdictionResolver
import com.example.society.LandParcel
import com.example.society.LegalStage
import com.example.society.MarketGood
import com.example.viewmodel.ProjectEarthUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SocietyScreen(
    state: ProjectEarthUiState,
    onBuyGood: (MarketGood) -> Unit,
    onSellGood: (MarketGood) -> Unit,
    onWorkJob: (JobPosting) -> Unit,
    onBuyOrBuildParcel: (LandParcel) -> Unit,
    onFileIncident: (String, String) -> Unit,
    onAdvanceCase: (String) -> Unit,
    onRunLegalE2E: () -> Unit,
    onRunEconomySoak: () -> Unit
) {
    val lang = state.accessibility.language
    var subTab by remember { mutableIntStateOf(0) } // 0=Ledger/Market, 1=Jobs/Property, 2=Legal Engine
    val invariant = state.ledger.verifyInvariant()
    val playerBalance = state.ledger.balanceOf(DoubleEntryLedger.PLAYER_ACC_ID)
    val ruleset = JurisdictionResolver.resolve(state.activeCharacter?.position ?: com.example.geo.KayangaDataset.KAYANGA_ORIGIN)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Living Society: Economy & Law", style = MaterialTheme.typography.headlineMedium)

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = subTab == 0, onClick = { subTab = 0 }, label = { Text("KageraPay & Market") })
            FilterChip(selected = subTab == 1, onClick = { subTab = 1 }, label = { Text("Jobs & Parcels") })
            FilterChip(selected = subTab == 2, onClick = { subTab = 2 }, label = { Text("Tanzania Legal Engine") }, modifier = Modifier.testTag("legal_tab_chip"))
        }

        when (subTab) {
            0 -> {
                // Double-Entry Ledger Card (5.1)
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.AccountBalance, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("KageraPay Wallet: TZS $playerBalance", style = MaterialTheme.typography.titleLarge)
                        }
                        Text(
                            text = "${Strings.get(lang, "ledger_balanced")} • ${if (invariant.isBalanced) "VERIFIED" else "ERROR"} (Supply: TZS ${invariant.totalSystemSupplyTzs})",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (invariant.isBalanced) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
                        )
                        Button(onClick = onRunEconomySoak, modifier = Modifier.testTag("run_economy_soak_btn")) {
                            Text(Strings.get(lang, "run_economy_soak"))
                        }
                        state.benchmarks.economySoakReport?.let { soak ->
                            Text(
                                text = "Soak Result: ${soak.daysSimulated} days, ${soak.transactionsPosted} txns, Balanced=${soak.invariantResult.isBalanced}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                    }
                }

                // Dynamic Market Goods (5.2)
                Text("Soko Kuu Market (Weather-Adjusted Prices)", style = MaterialTheme.typography.titleMedium)
                val playerInv = state.activeCharacter?.inventory.orEmpty()
                state.marketGoods.forEach { good ->
                    val ownedQty = playerInv.firstOrNull { it.itemId == good.itemId }?.quantity ?: 0
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(if (lang == AppLanguage.SW) good.swName else good.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "TZS ${good.currentPriceTzs} • Stock ${good.stockUnits}" + if (ownedQty > 0) " • Bag: $ownedQty" else "",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (ownedQty > 0) {
                                    OutlinedButton(
                                        onClick = { onSellGood(good) },
                                        modifier = Modifier.minimumInteractiveComponentSize().testTag("sell_${good.itemId}")
                                    ) {
                                        Text("Sell")
                                    }
                                }
                                Button(
                                    onClick = { onBuyGood(good) },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("buy_${good.itemId}")
                                ) {
                                    Text("Buy")
                                }
                            }
                        }
                    }
                }

                // Recent Journal Entries
                Text("Double-Entry Journal (${state.ledger.entries.size})", style = MaterialTheme.typography.titleMedium)
                state.ledger.entries.take(6).forEach { entry ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(10.dp)) {
                            Text(entry.description, style = MaterialTheme.typography.bodyMedium)
                            Text("${entry.rail} • TZS ${entry.lines.sumOf { it.debitTzs }} • Key=${entry.idempotencyKey.take(16)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            1 -> {
                // Skills-only Employment (5.3, Hard Rule A4)
                Text("Employment Board (Skills-Only Hiring)", style = MaterialTheme.typography.titleMedium)
                EconomyEngine.jobPostings.forEach { job ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${job.title} (${job.sector})", style = MaterialTheme.typography.titleMedium)
                                Text("${job.employerBuildingName} • Skill: ${job.requiredSkill} • TZS ${job.wagePerShiftTzs}/shift", style = MaterialTheme.typography.bodyMedium)
                            }
                            Button(onClick = { onWorkJob(job) }, modifier = Modifier.minimumInteractiveComponentSize().testTag("work_${job.id}")) {
                                Text("Work")
                            }
                        }
                    }
                }

                // Property Registry & Prefab Construction (5.4)
                Text("Karagwe Land Parcels & Construction", style = MaterialTheme.typography.titleMedium)
                state.parcels.forEach { parcel ->
                    val ownedByPlayer = parcel.ownerAccountId == DoubleEntryLedger.PLAYER_ACC_ID
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${parcel.parcelId}: ${parcel.title}", style = MaterialTheme.typography.titleMedium)
                                Text("Owner: ${parcel.ownerName} • ${parcel.builtStructure ?: "Plot"}", style = MaterialTheme.typography.bodyMedium)
                            }
                            Button(onClick = { onBuyOrBuildParcel(parcel) }, modifier = Modifier.minimumInteractiveComponentSize()) {
                                Text(if (ownedByPlayer) "Build Kiosk" else "Lease")
                            }
                        }
                    }
                }
            }

            2 -> {
                // Tanzania Legal Engine (5.6, 5.7, 5.8)
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f))
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.Gavel, contentDescription = null)
                            Text("Jurisdiction: ${ruleset.country} / ${ruleset.region} / ${ruleset.district} (${ruleset.code})", style = MaterialTheme.typography.titleMedium)
                        }
                        Text(Strings.get(lang, "legal_disclaimer"), style = MaterialTheme.typography.labelMedium)
                        Text(Strings.get(lang, "suspicion_not_guilt"), style = MaterialTheme.typography.bodyMedium)
                        Text("Citation: ${ruleset.theftCitation} • ${ruleset.reviewStatus}", style = MaterialTheme.typography.labelSmall)
                    }
                }

                Button(
                    onClick = onRunLegalE2E,
                    modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("run_legal_e2e_btn")
                ) {
                    Text(Strings.get(lang, "run_legal_scenario"))
                }

                // File new witness observation
                var statement by remember { mutableStateOf("") }
                var suspectId by remember { mutableStateOf("res_03") }
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Report Observed Incident to Police Post", style = MaterialTheme.typography.titleMedium)
                        OutlinedTextField(
                            value = statement,
                            onValueChange = { statement = it },
                            label = { Text("Witness observation statement") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(onClick = {
                            onFileIncident(suspectId, statement)
                            statement = ""
                        }) {
                            Text("Submit Witness Report (Stage 2)")
                        }
                    }
                }

                // Distinct 5-stage Legal Case Records
                state.legalCases.forEach { c ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("${c.title} • ${c.stage.label}", style = MaterialTheme.typography.titleMedium)
                            Text("1. Observation (${c.observation.observerName}, ${(c.observation.perceivedConfidence * 100).toInt()}% conf): ${c.observation.statement}", style = MaterialTheme.typography.bodyMedium)
                            c.reportedBy?.let { Text("2. Reported By: $it", style = MaterialTheme.typography.labelMedium) }
                            c.investigation?.let { Text("3. Investigation (${it.officerName}): Grounds=${it.reasonableGroundsMet} (${(it.suspicionScore * 100).toInt()}%) • ${it.physicalEvidence.joinToString()}", style = MaterialTheme.typography.bodyMedium) }
                            c.enforcement?.let { Text("4. Enforcement: ${it.arrestingOfficer} • Defence Counsel: ${it.defenceLawyerName} • Plea: ${it.plea}", style = MaterialTheme.typography.bodyMedium) }
                            c.judgment?.let { Text("5. Judgment (${it.magistrateName}): ${it.verdict} — ${it.sentenceSummary}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary) }
                            c.appealOutcome?.let { Text("6. Appeal / Rehab: $it", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary) }
                            if (c.stage != LegalStage.APPEAL_REHABILITATION) {
                                OutlinedButton(onClick = { onAdvanceCase(c.id) }) {
                                    Text(
                                        if (c.stage == LegalStage.JUDICIAL_DETERMINATION) {
                                            "File Appeal / Complete Rehab (Stage 6)"
                                        } else {
                                            "Advance to Next Legal Stage"
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SystemScreen(
    state: ProjectEarthUiState,
    currentUserId: String,
    sharedTrades: List<SharedTradeDoc>,
    onSwitchCharacter: (String) -> Unit,
    onCreateNewCharacter: () -> Unit,
    onSendSharedTrade: (String, String, Int, Long, String) -> Unit,
    onRespondSharedTrade: (String, String) -> Unit,
    onVerifyGeodesy: () -> Unit,
    onUpdateAccessibility: ((AccessibilityConfig) -> AccessibilityConfig) -> Unit,
    onSignOut: () -> Unit
) {
    val lang = state.accessibility.language
    var showExportJson by remember { mutableStateOf(false) }
    var recipientUidInput by remember { mutableStateOf("") }
    var tradeItemInput by remember { mutableStateOf("Kagera Arabica Coffee (kg)") }
    var tradePriceInput by remember { mutableStateOf("18000") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("System, Multiplayer & Benchmarks", style = MaterialTheme.typography.headlineMedium)

        // Character Roster & Export (2.6.3)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Characters (${state.characters.size})", style = MaterialTheme.typography.titleMedium)
                    OutlinedButton(onClick = onCreateNewCharacter, modifier = Modifier.testTag("new_character_btn")) {
                        Icon(Icons.Filled.PersonAdd, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Create New")
                    }
                }
                state.characters.forEach { chr ->
                    val active = chr.id == state.activeCharacter?.id
                    FilterChip(
                        selected = active,
                        onClick = { onSwitchCharacter(chr.id) },
                        label = { Text("${chr.profile.firstName} ${chr.profile.surname} (${chr.profile.occupation})") }
                    )
                }
                OutlinedButton(onClick = { showExportJson = !showExportJson }) {
                    Text(if (showExportJson) "Hide Character JSON" else "Export Active Character JSON")
                }
                if (showExportJson && state.activeCharacter != null) {
                    Text(state.activeCharacter.exportJson(), style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        // Multiplayer Shared Trade Sync (Phase 6)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.Group, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                    Text("Multiplayer Shared Trade (Your UID: ${currentUserId.take(10)}...)", style = MaterialTheme.typography.titleMedium)
                }
                OutlinedTextField(
                    value = recipientUidInput,
                    onValueChange = { recipientUidInput = it },
                    label = { Text("Recipient Firebase UID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = tradeItemInput,
                        onValueChange = { tradeItemInput = it },
                        label = { Text("Item") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = tradePriceInput,
                        onValueChange = { tradePriceInput = it },
                        label = { Text("TZS") },
                        singleLine = true,
                        modifier = Modifier.width(110.dp)
                    )
                }
                Button(
                    onClick = {
                        onSendSharedTrade(recipientUidInput, tradeItemInput, 2, tradePriceInput.toLongOrNull() ?: 5000L, "Kayanga trade dispatch")
                        recipientUidInput = ""
                    },
                    enabled = recipientUidInput.isNotBlank()
                ) {
                    Text("Send Multiplayer Trade Offer")
                }
                sharedTrades.forEach { tr ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("${tr.itemName} ×${tr.quantity} • TZS ${tr.priceTzs} [${tr.status}]", style = MaterialTheme.typography.titleMedium)
                            Text("From: ${tr.senderName}", style = MaterialTheme.typography.labelSmall)
                            if (tr.status == "OPEN") {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (tr.recipientUid == currentUserId) {
                                        Button(onClick = { onRespondSharedTrade(tr.id, "ACCEPTED") }) { Text("Accept") }
                                        OutlinedButton(onClick = { onRespondSharedTrade(tr.id, "DECLINED") }) { Text("Decline") }
                                    } else {
                                        OutlinedButton(onClick = { onRespondSharedTrade(tr.id, "CANCELLED") }) { Text("Cancel") }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // KPI Tracker & Benchmarks (Part G, 1.8.1)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("KPI Tracker & Live Benchmarks", style = MaterialTheme.typography.titleMedium)
                Text("• Geodesy Round-Trip Error (6 Cities): %.4f cm (Target < 1.0 cm)".format(state.benchmarks.lastRoundTripErrorCm), style = MaterialTheme.typography.labelMedium)
                Text("• Simulation Tick Latency: ${state.benchmarks.lastTickDurationMs} ms (${state.benchmarks.residentCount} AI residents)", style = MaterialTheme.typography.labelMedium)
                Text("• Economy Double-Entry Invariant: ${if (state.ledger.verifyInvariant().isBalanced) "PASS (0 imbalance)" else "FAIL"}", style = MaterialTheme.typography.labelMedium)
                OutlinedButton(onClick = onVerifyGeodesy, modifier = Modifier.testTag("verify_geodesy_btn")) {
                    Text("Run 6-City WGS84/ECEF/ENU Accuracy Test")
                }
            }
        }

        // Append-Only World Event Log (3.1.3)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Append-Only World Event Log (${state.eventLog.size})", style = MaterialTheme.typography.titleMedium)
                state.eventLog.take(8).forEach { evt ->
                    Text("[M${evt.worldMinute} • ${evt.actorType.name}] ${evt.summary}", style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        // Language, Performance Profile & Accessibility (D12, Part F)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Language, Performance & Accessibility", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppLanguage.entries.forEach { l ->
                        FilterChip(
                            selected = lang == l,
                            onClick = { onUpdateAccessibility { it.copy(language = l) } },
                            label = { Text(l.displayName) }
                        )
                    }
                }
                Text("Performance Profile (1.1.7 / 1.6.4)")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PerformanceProfile.entries.forEach { prof ->
                        FilterChip(
                            selected = state.accessibility.performanceProfile == prof,
                            onClick = { onUpdateAccessibility { it.copy(performanceProfile = prof) } },
                            label = { Text(prof.label) }
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("High Contrast Mode")
                    Switch(checked = state.accessibility.highContrast, onCheckedChange = { onUpdateAccessibility { cfg -> cfg.copy(highContrast = it) } })
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Color-Blind Safe Palette")
                    Switch(checked = state.accessibility.colorBlindSafe, onCheckedChange = { onUpdateAccessibility { cfg -> cfg.copy(colorBlindSafe = it) } })
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Reduced Motion")
                    Switch(checked = state.accessibility.reducedMotion, onCheckedChange = { onUpdateAccessibility { cfg -> cfg.copy(reducedMotion = it) } })
                }
                Text("Text Scale: %.2fx".format(state.accessibility.textScale), style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = state.accessibility.textScale,
                    onValueChange = { v -> onUpdateAccessibility { it.copy(textScale = v) } },
                    valueRange = 0.85f..1.35f
                )
            }
        }

        // Data-Licence Register (0.4.5, D11)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                    Text("Data-Licence Register", style = MaterialTheme.typography.titleMedium)
                }
                DataLicenseRegister.records.forEach { rec ->
                    Text("• ${rec.source} (${rec.license}) — ${rec.scope}", style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        Button(
            onClick = onSignOut,
            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("sign_out_btn")
        ) {
            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(Strings.get(lang, "sign_out"))
        }
        Spacer(Modifier.height(24.dp))
    }
}
