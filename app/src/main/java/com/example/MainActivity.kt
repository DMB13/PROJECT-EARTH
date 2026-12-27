package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.ResidentDialogueService
import com.example.core.AppLanguage
import com.example.core.Strings
import com.example.core.configureAppCheck
import com.example.data.WorldRepository
import com.example.data.attemptAutoSignIn
import com.example.data.signOut
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CharacterCreatorScreen
import com.example.ui.screens.ResidentsScreen
import com.example.ui.screens.SocietyScreen
import com.example.ui.screens.SystemScreen
import com.example.ui.screens.WorldScreen
import com.example.ui.theme.ProjectEarthTheme
import com.example.viewmodel.MainTab
import com.example.viewmodel.ProjectEarthViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // STEP 1: Configure App Check with launch intent before any UI, ViewModels, or Firebase operations
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            AppRoot()
        }
    }
}

@Composable
fun AppRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var preAuthLanguage by remember { mutableStateOf(AppLanguage.EN) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = { currentUser = Firebase.auth.currentUser },
            onUnauthenticated = {},
            scope = scope
        )
    }

    val user = currentUser
    if (user == null) {
        ProjectEarthTheme {
            Surface(modifier = Modifier.fillMaxSize()) {
                AuthScreen(
                    language = preAuthLanguage,
                    onLanguageChange = { preAuthLanguage = it },
                    onAuthSuccess = { currentUser = Firebase.auth.currentUser }
                )
            }
        }
    } else {
        key(user.uid) {
            AuthenticatedProjectEarth(
                currentUserId = user.uid,
                onSignOutRequested = {
                    signOut(credentialManager, scope) {
                        currentUser = null
                    }
                }
            )
        }
    }
}

@Composable
fun AuthenticatedProjectEarth(
    currentUserId: String,
    onSignOutRequested: () -> Unit
) {
    val viewModel: ProjectEarthViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) { "APPLICATION_KEY missing" }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                ProjectEarthViewModel(
                    repository = WorldRepository(db),
                    dialogueService = ResidentDialogueService(),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val sharedTrades by viewModel.sharedTradesState.collectAsStateWithLifecycle()
    val lang = state.accessibility.language

    ProjectEarthTheme(accessibility = state.accessibility) {
        if (state.isLoadingInitial) {
            Surface(modifier = Modifier.fillMaxSize()) {
                Box(contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            return@ProjectEarthTheme
        }

        if (state.showCreator) {
            Scaffold(contentWindowInsets = WindowInsets.safeDrawing) { innerPadding ->
                Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                    CharacterCreatorScreen(
                        draft = state.draft,
                        language = lang,
                        canCancel = state.characters.isNotEmpty(),
                        onCancel = { viewModel.cancelCreatorIfCharacterExists() },
                        onStepChange = { viewModel.updateDraftStep(it) },
                        onModeChange = { viewModel.setCreatorMode(it) },
                        onAppearanceUpdate = { viewModel.updateDraftAppearance(it) },
                        onUndo = { viewModel.undoAppearance() },
                        onRedo = { viewModel.redoAppearance() },
                        onRandomize = { viewModel.randomizeDraftAppearance() },
                        onApplyPreset = { viewModel.applyPreset(it) },
                        onApplyGuided = { c, s, t -> viewModel.applyGuidedAppearance(c, s, t) },
                        onProfileUpdate = { viewModel.updateDraftProfile(it) },
                        onPreviewControl = { y, cu, l -> viewModel.updateDraftPreviewControls(y, cu, l) },
                        onStartLocationSelected = { name, coord -> viewModel.setDraftStartLocation(name, coord) },
                        onConfirmEnterWorld = { viewModel.confirmAndEnterWorld() }
                    )
                }
            }
            return@ProjectEarthTheme
        }

        val navItems = listOf(
            Triple(MainTab.World, Strings.get(lang, "nav_world"), Icons.Filled.Public),
            Triple(MainTab.Residents, Strings.get(lang, "nav_residents"), Icons.Filled.Groups),
            Triple(MainTab.Society, Strings.get(lang, "nav_society"), Icons.Filled.AccountBalance),
            Triple(MainTab.System, Strings.get(lang, "nav_system"), Icons.Filled.Settings)
        )

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    if (!useRail) {
                        NavigationBar {
                            navItems.forEach { (tab, label, icon) ->
                                NavigationBarItem(
                                    selected = state.activeTab == tab,
                                    onClick = { viewModel.selectTab(tab) },
                                    icon = { Icon(icon, contentDescription = label) },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("nav_${label.lowercase()}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail {
                            navItems.forEach { (tab, label, icon) ->
                                NavigationRailItem(
                                    selected = state.activeTab == tab,
                                    onClick = { viewModel.selectTab(tab) },
                                    icon = { Icon(icon, contentDescription = label) },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("rail_${label.lowercase()}")
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                        when (state.activeTab) {
                            MainTab.World -> WorldScreen(
                                state = state,
                                onFlyToPlace = { coord, z, lbl -> viewModel.flyToPlace(coord, z, lbl) },
                                onTeleportPlayer = { coord, lbl, z -> viewModel.teleportPlayerTo(coord, lbl, z) },
                                onSearchPlaces = { viewModel.searchRealWorldPlaces(it) },
                                onCycleMapLayer = { viewModel.cycleMapLayer() },
                                onCenterOnPlayer = { viewModel.centerOnPlayer() },
                                onAdjustZoom = { viewModel.adjustZoom(it) },
                                onPanDelta = { e, n -> viewModel.panCameraEnu(e, n) },
                                onTapCoordinate = { viewModel.selectCoordinateOnMap(it) },
                                onMovePlayer = { e, n -> viewModel.movePlayer(e, n) },
                                onToggleFirstPerson = { viewModel.toggleFirstPerson() },
                                onToggleClockPaused = { viewModel.toggleClockPaused() },
                                onCycleClockScale = { viewModel.cycleClockScale() },
                                onEnterOrExitBuilding = { viewModel.enterOrExitNearestBuilding() },
                                onToggleVehicle = { viewModel.toggleNearestVehicle() },
                                onToggleAircraft = { viewModel.toggleAircraftFlight() },
                                onSetTravelMode = { viewModel.setTravelMode(it) },
                                onSpawnTestEntities = { viewModel.spawnLocalTestEntities() },
                                onAdjustFlight = { hdg, spd, vs -> viewModel.adjustAircraftFlight(hdg, spd, vs) },
                                onToggleSprint = { viewModel.toggleSprint() },
                                onTriggerJump = { viewModel.triggerJump() },
                                onComputeRoute = { viewModel.computeRouteToBuilding(it) },
                                onSelectMission = { viewModel.selectMission(it) },
                                onTalkToResident = { resId ->
                                    viewModel.selectResident(resId)
                                    viewModel.selectTab(MainTab.Residents)
                                }
                            )
                            MainTab.Residents -> ResidentsScreen(
                                state = state,
                                onSelectResident = { viewModel.selectResident(it) },
                                onSendDialogue = { id, msg, offline -> viewModel.sendDialogueToResident(id, msg, offline) },
                                onRun24hDay = { viewModel.run24HourAutonomousDay() }
                            )
                            MainTab.Society -> SocietyScreen(
                                state = state,
                                onBuyGood = { viewModel.buyMarketGood(it) },
                                onSellGood = { viewModel.sellMarketGood(it) },
                                onWorkJob = { viewModel.workJobShift(it) },
                                onBuyOrBuildParcel = { viewModel.buyOrBuildParcel(it) },
                                onFileIncident = { susId, stmt -> viewModel.filePlayerIncidentReport(susId, stmt) },
                                onAdvanceCase = { viewModel.advanceLegalCaseStage(it) },
                                onRunLegalE2E = { viewModel.runEndToEndLegalScenario() },
                                onRunEconomySoak = { viewModel.run1000DayEconomySoak() }
                            )
                            MainTab.System -> SystemScreen(
                                state = state,
                                currentUserId = currentUserId,
                                sharedTrades = sharedTrades,
                                onSwitchCharacter = { viewModel.switchActiveCharacter(it) },
                                onCreateNewCharacter = { viewModel.openNewCharacterCreator() },
                                onSendSharedTrade = { uid, item, qty, price, msg -> viewModel.createSharedTradeOffer(uid, item, qty, price, msg) },
                                onRespondSharedTrade = { id, status -> viewModel.respondToSharedTrade(id, status) },
                                onVerifyGeodesy = { viewModel.verifyGeodeticAccuracyBenchmark() },
                                onUpdateAccessibility = { viewModel.updateAccessibility(it) },
                                onSignOut = onSignOutRequested
                            )
                        }

                        // Status / Error Banner Overlay
                        val banner = state.errorBanner ?: state.statusBanner
                        if (banner != null) {
                            val isErr = state.errorBanner != null
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isErr) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondaryContainer
                                ),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .padding(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = banner,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (isErr) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(onClick = { viewModel.clearBanners() }) {
                                        Text("OK", color = if (isErr) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onSecondaryContainer)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
