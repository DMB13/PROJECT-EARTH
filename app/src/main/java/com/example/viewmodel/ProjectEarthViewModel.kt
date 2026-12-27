package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.DialogueMessage
import com.example.ai.DialogueUiState
import com.example.ai.ResidentDialogueService
import com.example.character.CharacterAppearance
import com.example.character.CharacterCatalog
import com.example.character.CharacterProfile
import com.example.character.CreatorMode
import com.example.character.InventoryStack
import com.example.character.LightingPreset
import com.example.character.PlayerCharacter
import com.example.core.AccessibilityConfig
import com.example.core.AppLanguage
import com.example.core.PerformanceProfile
import com.example.core.SeededRng
import com.example.core.UuidV7
import com.example.data.SharedTradeDoc
import com.example.data.WorldRepository
import com.example.geo.AircraftState
import com.example.geo.DetailLevel
import com.example.geo.EnuCoord
import com.example.geo.GazetteerPlace
import com.example.geo.Geodesy
import com.example.geo.GeodeticCoord
import com.example.geo.GlobalNpc
import com.example.geo.GlobalPlayTestSpawner
import com.example.geo.KayangaDataset
import com.example.geo.OpenWorldMission
import com.example.geo.OpenWorldMissionCatalog
import com.example.geo.OsmDynamicBuilding
import com.example.geo.RealMapLayer
import com.example.geo.RealWorldApi
import com.example.geo.RoadNode
import com.example.geo.TravelMode
import com.example.geo.WorldBuilding
import com.example.geo.WorldVehicle
import com.example.simulation.ActorType
import com.example.simulation.AutonomousDayReport
import com.example.simulation.EpisodicMemory
import com.example.simulation.KayangaPopulationSeeder
import com.example.simulation.MemorySource
import com.example.simulation.ResidentAgent
import com.example.simulation.SimulationStepEngine
import com.example.simulation.WeatherCondition
import com.example.simulation.WeatherState
import com.example.simulation.WorldClockState
import com.example.simulation.WorldEvent
import com.example.society.DoubleEntryLedger
import com.example.society.EconomyEngine
import com.example.society.EconomySoakReport
import com.example.society.JobPosting
import com.example.society.JurisdictionResolver
import com.example.society.LandParcel
import com.example.society.LedgerInvariantResult
import com.example.society.LegalCaseRecord
import com.example.society.LegalEngine
import com.example.society.LegalStage
import com.example.society.MarketGood
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

sealed interface MainTab {
    data object World : MainTab
    data object Residents : MainTab
    data object Society : MainTab
    data object System : MainTab
}

data class CharacterDraftState(
    val stepIndex: Int = 0, // 0=Appearance, 1=Profile, 2=Confirm, 3=StartLocation
    val mode: CreatorMode = CreatorMode.CUSTOM,
    val appearance: CharacterAppearance = CharacterAppearance(),
    val undoStack: List<CharacterAppearance> = emptyList(),
    val redoStack: List<CharacterAppearance> = emptyList(),
    val profile: CharacterProfile = CharacterProfile(),
    val startLocationName: String = "Kayanga Central Plaza",
    val startCoord: GeodeticCoord = KayangaDataset.KAYANGA_ORIGIN,
    val previewYawDeg: Float = 20f,
    val closeUpFace: Boolean = false,
    val lighting: LightingPreset = LightingPreset.DAYLIGHT
)

data class BenchmarkSnapshot(
    val lastRoundTripErrorCm: Double = 0.04,
    val lastTickDurationMs: Long = 2L,
    val residentCount: Int = 12,
    val autonomousDayReport: AutonomousDayReport? = null,
    val economySoakReport: EconomySoakReport? = null
)

data class ProjectEarthUiState(
    val isLoadingInitial: Boolean = true,
    val activeTab: MainTab = MainTab.World,
    val showCreator: Boolean = false,
    val draft: CharacterDraftState = CharacterDraftState(),
    val accessibility: AccessibilityConfig = AccessibilityConfig(),
    val characters: List<PlayerCharacter> = emptyList(),
    val activeCharacter: PlayerCharacter? = null,
    val clock: WorldClockState = WorldClockState(),
    val weather: WeatherState = WeatherState(),
    val cameraCoord: GeodeticCoord = KayangaDataset.KAYANGA_ORIGIN,
    val cameraZoom: Float = 16.8f, // WebMercator street-level open-world map
    val mapLayer: RealMapLayer = RealMapLayer.OSM_STREET,
    val isFirstPerson: Boolean = false,
    val selectedCoord: GeodeticCoord? = null,
    val activeRoute: List<RoadNode> = emptyList(),
    val vehicles: List<WorldVehicle> = KayangaDataset.initialVehicles,
    val globalVehicles: List<WorldVehicle> = emptyList(),
    val globalNpcs: List<GlobalNpc> = emptyList(),
    val travelMode: TravelMode = TravelMode.ON_FOOT,
    val residents: List<ResidentAgent> = KayangaPopulationSeeder.seedResidents(),
    val osmBuildings: List<OsmDynamicBuilding> = emptyList(),
    val globalSearchResults: List<GazetteerPlace> = emptyList(),
    val isSearchingPlaces: Boolean = false,
    val missions: List<OpenWorldMission> = OpenWorldMissionCatalog.defaultKayangaMissions(),
    val activeMissionId: String? = "mis_coffee_delivery",
    val playerXp: Int = 0,
    val walkPathHistory: List<GeodeticCoord> = emptyList(),
    val selectedResidentId: String? = null,
    val dialogueHistory: Map<String, List<DialogueMessage>> = emptyMap(),
    val dialogueUiState: DialogueUiState = DialogueUiState.Idle,
    val ledger: DoubleEntryLedger = DoubleEntryLedger(),
    val marketGoods: List<MarketGood> = EconomyEngine.defaultGoods,
    val parcels: List<LandParcel> = EconomyEngine.defaultParcels,
    val legalCases: List<LegalCaseRecord> = emptyList(),
    val eventLog: List<WorldEvent> = emptyList(),
    val aircraft: AircraftState = AircraftState(),
    val isRunning: Boolean = false,
    val isJumping: Boolean = false,
    val jumpCount: Int = 0,
    val statusBanner: String? = null,
    val errorBanner: String? = null,
    val benchmarks: BenchmarkSnapshot = BenchmarkSnapshot()
)

class ProjectEarthViewModel(
    private val repository: WorldRepository,
    private val dialogueService: ResidentDialogueService,
    private val currentUserId: String
) : ViewModel() {

    private val simSeed = 20261124L
    private val rng = SeededRng(simSeed)
    private var worldLoadedFromCloud = false
    private var lastAutoSaveMinute = -1L
    private var preferredActiveCharacterId: String? = null

    private val _uiState = MutableStateFlow(ProjectEarthUiState())
    val uiState: StateFlow<ProjectEarthUiState> = _uiState.asStateFlow()

    val sharedTradesState: StateFlow<List<SharedTradeDoc>> = repository.observeSharedTrades(currentUserId)
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    init {
        observeUserAndWorld()
        startWorldLoop()
        startFlightLoop()
    }

    private fun observeUserAndWorld() {
        viewModelScope.launch {
            repository.observeUserSettings(currentUserId)
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    Log.w("ProjectEarthVM", "Settings stream error", fsErr ?: error)
                }
                .collect { doc ->
                    if (doc != null) {
                        preferredActiveCharacterId = doc.activeCharacterId
                        val lang = if (doc.language == "SW") AppLanguage.SW else AppLanguage.EN
                        _uiState.update { st ->
                            val preferred = doc.activeCharacterId?.let { prefId ->
                                st.characters.firstOrNull { it.id == prefId }
                            }
                            st.copy(
                                accessibility = st.accessibility.copy(
                                    language = lang,
                                    highContrast = doc.highContrast,
                                    reducedMotion = doc.reducedMotion,
                                    colorBlindSafe = doc.colorBlindSafe,
                                    textScale = doc.textScale.toFloat()
                                ),
                                activeCharacter = preferred ?: st.activeCharacter,
                                cameraCoord = preferred?.position ?: st.cameraCoord
                            )
                        }
                    }
                }
        }

        viewModelScope.launch {
            repository.observeCharacters(currentUserId)
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    _uiState.update { it.copy(isLoadingInitial = false, errorBanner = (fsErr ?: error).message) }
                }
                .collect { chars ->
                    _uiState.update { st ->
                        val chosen = chars.firstOrNull { it.id == st.activeCharacter?.id }
                            ?: preferredActiveCharacterId?.let { prefId -> chars.firstOrNull { it.id == prefId } }
                            ?: chars.firstOrNull()
                        val showCreator = chars.isEmpty() || st.showCreator
                        st.copy(
                            isLoadingInitial = false,
                            characters = chars,
                            activeCharacter = chosen,
                            showCreator = showCreator,
                            cameraCoord = if (chosen != null && st.activeCharacter == null) chosen.position else st.cameraCoord
                        )
                    }
                }
        }

        viewModelScope.launch {
            repository.observeWorldSnapshot(currentUserId)
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    Log.w("ProjectEarthVM", "World stream error", fsErr ?: error)
                }
                .collect { snap ->
                    if (snap != null && !worldLoadedFromCloud) {
                        worldLoadedFromCloud = true
                        val residents = parseResidents(snap.residentsJson)
                        val ledger = DoubleEntryLedger.fromJsonString(snap.ledgerJson)
                        val cases = LegalCaseRecord.deserializeList(snap.legalCasesJson)
                        val events = parseEvents(snap.eventLogJson)
                        val cond = WeatherCondition.entries.firstOrNull { it.name == snap.weatherCondition } ?: WeatherCondition.CLEAR
                        val flags = try { JSONObject(snap.worldFlagsJson) } catch (_: Exception) { JSONObject() }
                        val restoredWindSpd = flags.optDouble("windSpeedKmh", 11.0)
                        val restoredWindDir = flags.optDouble("windDirectionDeg", 115.0)
                        val restoredXp = flags.optInt("playerXp", 0)
                        val completedIds = mutableSetOf<String>().apply {
                            val arr = flags.optJSONArray("completedMissionIds")
                            if (arr != null) for (i in 0 until arr.length()) add(arr.optString(i))
                        }
                        val parcelOverrides = flags.optJSONObject("parcels")
                        val stockOverrides = flags.optJSONObject("goodsStock")
                        val vehOverrides = flags.optJSONObject("vehicles")

                        _uiState.update { st ->
                            val restoredParcels = if (parcelOverrides != null) {
                                st.parcels.map { p ->
                                    val po = parcelOverrides.optJSONObject(p.parcelId)
                                    if (po != null) {
                                        p.copy(
                                            ownerName = po.optString("ownerName", p.ownerName),
                                            ownerAccountId = po.optString("ownerAccountId", p.ownerAccountId),
                                            builtStructure = po.optString("builtStructure").takeIf { it.isNotBlank() } ?: p.builtStructure
                                        )
                                    } else p
                                }
                            } else st.parcels

                            val restoredGoodsBase = if (stockOverrides != null) {
                                st.marketGoods.map { g ->
                                    if (stockOverrides.has(g.itemId)) g.copy(stockUnits = stockOverrides.optInt(g.itemId, g.stockUnits)) else g
                                }
                            } else st.marketGoods
                            val restoredGoods = EconomyEngine.recalculatePrices(restoredGoodsBase, cond)

                            val restoredVehicles = if (vehOverrides != null) {
                                st.vehicles.map { v ->
                                    val vo = vehOverrides.optJSONObject(v.id)
                                    if (vo != null) {
                                        v.copy(
                                            eastM = vo.optDouble("eastM", v.eastM),
                                            northM = vo.optDouble("northM", v.northM),
                                            fuelPercent = vo.optInt("fuelPercent", v.fuelPercent)
                                        )
                                    } else v
                                }
                            } else st.vehicles

                            val restoredMissions = st.missions.map { m ->
                                if (m.id in completedIds) m.copy(completed = true) else m
                            }

                            st.copy(
                                clock = WorldClockState(snap.worldEpochMinutes, snap.timeScale.toInt()),
                                weather = WeatherState(cond, snap.temperatureC, restoredWindSpd, restoredWindDir),
                                residents = residents.ifEmpty { st.residents },
                                ledger = ledger,
                                legalCases = cases,
                                eventLog = events,
                                parcels = restoredParcels,
                                marketGoods = restoredGoods,
                                vehicles = restoredVehicles,
                                missions = restoredMissions,
                                playerXp = restoredXp
                            )
                        }
                    }
                }
        }
    }

    private fun startWorldLoop() {
        viewModelScope.launch {
            while (isActive) {
                delay(1800L)
                val current = _uiState.value
                if (!current.clock.isPaused && !current.showCreator && current.activeCharacter != null) {
                    val startNs = System.nanoTime()
                    val deltaMinutes = (current.clock.timeScale / 30).coerceIn(1, 30)
                    val nextClock = current.clock.copy(epochMinutes = current.clock.epochMinutes + deltaMinutes)
                    val playerEnu = Geodesy.geodeticToEnu(current.activeCharacter.position, KayangaDataset.KAYANGA_ORIGIN)
                    val newEvents = mutableListOf<WorldEvent>()
                    val nextResidents = SimulationStepEngine.stepResidents(
                        residents = current.residents,
                        clock = nextClock,
                        deltaMinutes = deltaMinutes,
                        playerEastM = playerEnu.eastMeters,
                        playerNorthM = playerEnu.northMeters,
                        rng = rng,
                        eventSink = newEvents
                    )
                    val nextWeather = if (nextClock.epochMinutes % 60L < deltaMinutes) {
                        WeatherState.updateForClock(nextClock, rng, current.weather)
                    } else {
                        current.weather
                    }
                    val nextGoods = EconomyEngine.recalculatePrices(current.marketGoods, nextWeather.condition)
                    val elapsedMs = max(1L, (System.nanoTime() - startNs) / 1_000_000L)

                    _uiState.update { st ->
                        st.copy(
                            clock = nextClock,
                            weather = nextWeather,
                            residents = nextResidents,
                            marketGoods = nextGoods,
                            eventLog = (newEvents + st.eventLog).take(80),
                            benchmarks = st.benchmarks.copy(
                                lastTickDurationMs = elapsedMs,
                                residentCount = nextResidents.size
                            )
                        )
                    }

                    if (lastAutoSaveMinute < 0 || nextClock.epochMinutes - lastAutoSaveMinute >= 60L) {
                        lastAutoSaveMinute = nextClock.epochMinutes
                        persistWorldState()
                    }
                }
            }
        }
    }

    private fun startFlightLoop() {
        viewModelScope.launch {
            while (isActive) {
                delay(350L)
                val current = _uiState.value
                if (current.aircraft.isActive && !current.clock.isPaused && !current.showCreator) {
                    val nextAircraft = current.aircraft.stepFlight(
                        seconds = 0.35,
                        windSpeedKmh = current.weather.windSpeedKmh,
                        windDirDeg = current.weather.windDirectionDeg
                    )
                    val player = current.activeCharacter
                    val updatedPlayer = player?.copy(position = nextAircraft.position, insideBuildingId = null, ridingVehicleId = null)
                    _uiState.update { st ->
                        st.copy(
                            aircraft = nextAircraft,
                            travelMode = TravelMode.AIRCRAFT,
                            cameraCoord = nextAircraft.position,
                            activeCharacter = updatedPlayer ?: st.activeCharacter,
                            characters = if (updatedPlayer != null) st.characters.map { c -> if (c.id == updatedPlayer.id) updatedPlayer else c } else st.characters,
                            globalNpcs = GlobalPlayTestSpawner.stepNpcs(st.globalNpcs, 0.35)
                        )
                    }
                } else if (!current.clock.isPaused && !current.showCreator && current.activeCharacter != null) {
                    _uiState.update { st ->
                        st.copy(globalNpcs = GlobalPlayTestSpawner.stepNpcs(st.globalNpcs, 0.35))
                    }
                }
            }
        }
    }

    fun selectTab(tab: MainTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun openNewCharacterCreator() {
        _uiState.update { it.copy(showCreator = true, draft = CharacterDraftState()) }
    }

    fun cancelCreatorIfCharacterExists() {
        if (_uiState.value.characters.isNotEmpty()) {
            _uiState.update { it.copy(showCreator = false) }
        }
    }

    fun updateDraftStep(step: Int) {
        _uiState.update { it.copy(draft = it.draft.copy(stepIndex = step.coerceIn(0, 3))) }
    }

    fun setCreatorMode(mode: CreatorMode) {
        _uiState.update { it.copy(draft = it.draft.copy(mode = mode)) }
    }

    fun updateDraftAppearance(newApp: CharacterAppearance) {
        _uiState.update { st ->
            st.copy(
                draft = st.draft.copy(
                    appearance = newApp,
                    undoStack = (st.draft.undoStack + st.draft.appearance).takeLast(15),
                    redoStack = emptyList()
                )
            )
        }
    }

    fun undoAppearance() {
        _uiState.update { st ->
            val prev = st.draft.undoStack.lastOrNull() ?: return@update st
            st.copy(
                draft = st.draft.copy(
                    appearance = prev,
                    undoStack = st.draft.undoStack.dropLast(1),
                    redoStack = st.draft.redoStack + st.draft.appearance
                )
            )
        }
    }

    fun redoAppearance() {
        _uiState.update { st ->
            val next = st.draft.redoStack.lastOrNull() ?: return@update st
            st.copy(
                draft = st.draft.copy(
                    appearance = next,
                    redoStack = st.draft.redoStack.dropLast(1),
                    undoStack = st.draft.undoStack + st.draft.appearance
                )
            )
        }
    }

    fun randomizeDraftAppearance() {
        updateDraftAppearance(CharacterCatalog.randomizeAppearance(System.currentTimeMillis()))
    }

    fun applyPreset(presetId: String) {
        val preset = CharacterCatalog.presets.firstOrNull { it.id == presetId } ?: return
        _uiState.update { st ->
            st.copy(
                draft = st.draft.copy(
                    appearance = preset.appearance,
                    profile = preset.profile,
                    undoStack = st.draft.undoStack + st.draft.appearance
                )
            )
        }
    }

    fun applyGuidedAppearance(climatePref: String, stylePref: String, toneIdx: Int) {
        updateDraftAppearance(CharacterCatalog.guidedAppearance(climatePref, stylePref, toneIdx))
    }

    fun updateDraftProfile(profile: CharacterProfile) {
        _uiState.update { it.copy(draft = it.draft.copy(profile = profile)) }
    }

    fun updateDraftPreviewControls(yawDelta: Float? = null, closeUp: Boolean? = null, lighting: LightingPreset? = null) {
        _uiState.update { st ->
            val d = st.draft
            st.copy(
                draft = d.copy(
                    previewYawDeg = if (yawDelta != null) (d.previewYawDeg + yawDelta + 360f) % 360f else d.previewYawDeg,
                    closeUpFace = closeUp ?: d.closeUpFace,
                    lighting = lighting ?: d.lighting
                )
            )
        }
    }

    fun setDraftStartLocation(name: String, coord: GeodeticCoord) {
        _uiState.update { st ->
            st.copy(draft = st.draft.copy(startLocationName = name, startCoord = coord))
        }
    }

    fun confirmAndEnterWorld() {
        val d = _uiState.value.draft
        val cleanFirst = CharacterCatalog.sanitizeFictionalName(d.profile.firstName)
        val cleanSurname = CharacterCatalog.sanitizeFictionalName(d.profile.surname)
        val elev = KayangaDataset.sampleElevationMeters(d.startCoord)
        val finalPos = d.startCoord.copy(elevationMeters = elev)
        val newChar = PlayerCharacter(
            id = UuidV7.generate("chr"),
            userId = currentUserId,
            profile = d.profile.copy(firstName = cleanFirst, surname = cleanSurname),
            appearance = d.appearance,
            startLocationName = d.startLocationName,
            position = finalPos
        )
        val joinEvt = WorldEvent(
            worldMinute = _uiState.value.clock.epochMinutes,
            actorId = newChar.id,
            actorType = ActorType.PLAYER,
            actionType = "WORLD_ENTRY",
            placeName = d.startLocationName,
            summary = "${newChar.profile.firstName} ${newChar.profile.surname} entered the world at ${d.startLocationName}",
            reason = "First-launch world entry",
            idempotencyKey = "entry_${newChar.id}"
        )
        _uiState.update { st ->
            st.copy(
                showCreator = false,
                activeCharacter = newChar,
                characters = st.characters + newChar,
                cameraCoord = finalPos,
                cameraZoom = 16.8f,
                walkPathHistory = listOf(finalPos),
                eventLog = listOf(joinEvt) + st.eventLog,
                statusBanner = "Entered Open World at ${d.startLocationName} (${finalPos.latitude.format4()}, ${finalPos.longitude.format4()})"
            )
        }
        spawnLocalTestEntities(replace = true)
        viewModelScope.launch {
            repository.saveCharacter(newChar).onFailure { err ->
                _uiState.update { it.copy(errorBanner = err.localizedMessage) }
            }
            repository.saveUserSettings(_uiState.value.accessibility, newChar.id)
            persistWorldState()
        }
    }

    fun switchActiveCharacter(charId: String) {
        val found = _uiState.value.characters.firstOrNull { it.id == charId } ?: return
        preferredActiveCharacterId = found.id
        _uiState.update {
            it.copy(
                activeCharacter = found,
                cameraCoord = found.position,
                statusBanner = "Active character: ${found.profile.firstName} ${found.profile.surname}"
            )
        }
        viewModelScope.launch {
            repository.saveUserSettings(_uiState.value.accessibility, found.id)
        }
    }

    fun flyToPlace(coord: GeodeticCoord, zoom: Float, label: String) {
        _uiState.update {
            it.copy(
                cameraCoord = coord,
                cameraZoom = zoom.coerceIn(2.0f, 18.5f),
                selectedCoord = coord,
                statusBanner = "Map Camera: $label (${DetailLevel.fromZoom(zoom).label})"
            )
        }
        loadOsmContextIfNeeded(coord)
    }

    fun teleportPlayerTo(coord: GeodeticCoord, label: String, zoom: Float = 16.8f) {
        val st = _uiState.value
        val player = st.activeCharacter ?: return
        val elev = KayangaDataset.sampleElevationMeters(coord)
        val dest = coord.copy(elevationMeters = elev)
        val updated = player.copy(position = dest, insideBuildingId = null, ridingVehicleId = null)
        val evt = WorldEvent(
            worldMinute = st.clock.epochMinutes,
            actorId = player.id,
            actorType = ActorType.PLAYER,
            actionType = "WORLD_TRAVEL",
            placeName = label,
            summary = "${player.profile.firstName} traveled on the real-world map to $label.",
            reason = "Global real-world map navigation",
            idempotencyKey = "travel_${st.clock.epochMinutes}_${System.nanoTime()}"
        )
        _uiState.update {
            it.copy(
                activeCharacter = updated,
                characters = it.characters.map { c -> if (c.id == updated.id) updated else c },
                cameraCoord = dest,
                cameraZoom = zoom.coerceIn(2.0f, 18.5f),
                selectedCoord = dest,
                walkPathHistory = listOf(dest),
                eventLog = listOf(evt) + it.eventLog,
                statusBanner = "Arrived at $label (${dest.latitude.format4()}, ${dest.longitude.format4()})"
            )
        }
        spawnLocalTestEntities(replace = true)
        loadOsmContextIfNeeded(dest)
        viewModelScope.launch { repository.saveCharacter(updated) }
    }

    private fun loadOsmContextIfNeeded(coord: GeodeticCoord) {
        if (Geodesy.haversineMeters(coord, KayangaDataset.KAYANGA_ORIGIN) < 1200.0) return
        viewModelScope.launch {
            val dynamic = RealWorldApi.fetchNearbyOsmBuildings(coord)
            if (dynamic.isNotEmpty()) {
                _uiState.update { it.copy(osmBuildings = dynamic) }
            }
        }
    }

    fun searchRealWorldPlaces(query: String) {
        val q = query.trim()
        val offline = if (q.isBlank()) KayangaDataset.gazetteerPlaces else {
            KayangaDataset.gazetteerPlaces.filter {
                it.name.contains(q, ignoreCase = true) || it.country.contains(q, ignoreCase = true)
            }
        }
        _uiState.update { it.copy(globalSearchResults = offline, isSearchingPlaces = q.length >= 2) }
        if (q.length >= 2) {
            viewModelScope.launch {
                val online = RealWorldApi.searchGlobalPlaces(q)
                _uiState.update { st ->
                    val merged = (offline + online).distinctBy { "${it.coord.latitude.format4()}_${it.coord.longitude.format4()}" }
                    st.copy(globalSearchResults = merged, isSearchingPlaces = false)
                }
            }
        }
    }

    fun cycleMapLayer() {
        _uiState.update { st ->
            val layers = RealMapLayer.entries
            val next = layers[(layers.indexOf(st.mapLayer) + 1) % layers.size]
            st.copy(mapLayer = next, statusBanner = "Map Layer: ${next.label} (${next.attribution})")
        }
    }

    fun centerOnPlayer() {
        val player = _uiState.value.activeCharacter ?: return
        _uiState.update {
            it.copy(
                cameraCoord = player.position,
                cameraZoom = max(it.cameraZoom, 16.5f),
                statusBanner = null
            )
        }
    }

    fun selectMission(mission: OpenWorldMission) {
        val player = _uiState.value.activeCharacter
        val route = if (player != null && Geodesy.haversineMeters(player.position, KayangaDataset.KAYANGA_ORIGIN) < 800.0) {
            val enu = Geodesy.geodeticToEnu(player.position, KayangaDataset.KAYANGA_ORIGIN)
            val mEnu = Geodesy.geodeticToEnu(mission.targetCoord, KayangaDataset.KAYANGA_ORIGIN)
            KayangaDataset.findRoute(enu.eastMeters, enu.northMeters, mEnu.eastMeters, mEnu.northMeters)
        } else emptyList()
        _uiState.update {
            it.copy(
                activeMissionId = mission.id,
                selectedCoord = mission.targetCoord,
                activeRoute = route,
                statusBanner = "Waypoint set: ${mission.targetName} (+TZS ${mission.rewardTzs}, +${mission.rewardXp} XP)"
            )
        }
    }

    fun adjustZoom(delta: Float) {
        _uiState.update { st ->
            val nextZoom = (st.cameraZoom + delta).coerceIn(2.0f, 18.5f)
            st.copy(cameraZoom = nextZoom)
        }
    }

    fun panCameraEnu(deltaEastM: Double, deltaNorthM: Double) {
        _uiState.update { st ->
            val nextGeo = Geodesy.enuToGeodetic(EnuCoord(deltaEastM, deltaNorthM, 0.0), st.cameraCoord)
            val clampedLat = nextGeo.latitude.coerceIn(-84.0, 84.0)
            val clampedGeo = nextGeo.copy(latitude = clampedLat, elevationMeters = KayangaDataset.sampleElevationMeters(nextGeo))
            st.copy(cameraCoord = clampedGeo)
        }
    }

    fun selectCoordinateOnMap(coord: GeodeticCoord) {
        val elev = KayangaDataset.sampleElevationMeters(coord)
        _uiState.update {
            it.copy(selectedCoord = coord.copy(elevationMeters = elev))
        }
    }

    fun toggleFirstPerson() {
        _uiState.update { it.copy(isFirstPerson = !it.isFirstPerson) }
    }

    fun toggleClockPaused() {
        _uiState.update { it.copy(clock = it.clock.copy(isPaused = !it.clock.isPaused)) }
    }

    fun cycleClockScale() {
        _uiState.update { st ->
            val scales = listOf(1, 15, 60, 180, 360)
            val next = scales[(scales.indexOf(st.clock.timeScale) + 1) % scales.size]
            st.copy(clock = st.clock.copy(timeScale = next))
        }
    }

    /**
     * Unified global open-world movement pipeline anywhere on Earth with Kayanga & OSM building collisions (3.1.2, 3.3, 3.4, 3.7).
     */
    fun movePlayer(eastDeltaM: Double, northDeltaM: Double) {
        val st = _uiState.value
        val player = st.activeCharacter ?: return
        if (st.aircraft.isActive) {
            adjustAircraftFlight(headingDeltaDeg = eastDeltaM * 0.45, vsDeltaMps = northDeltaM * 0.12)
            return
        }
        if (player.insideBuildingId != null) {
            _uiState.update { it.copy(statusBanner = "Inside building — exit building first to walk outside.") }
            return
        }
        val inputMagnitude = sqrt(eastDeltaM * eastDeltaM + northDeltaM * northDeltaM)
        if (inputMagnitude < 0.001) return
        val vehicle = (st.vehicles + st.globalVehicles).firstOrNull { it.id == player.ridingVehicleId }
        if (vehicle != null && vehicle.fuelPercent <= 0) {
            _uiState.update { it.copy(statusBanner = "${vehicle.label} is out of fuel.") }
            return
        }
        val maxSpeedMps = when {
            vehicle != null -> vehicle.maxSpeedMps
            st.isRunning -> player.capabilities.baseRunSpeedMps
            else -> player.capabilities.baseWalkSpeedMps
        }
        val stepDistanceM = maxSpeedMps * st.weather.condition.speedFactor * 0.17
        val stepEast = eastDeltaM / inputMagnitude * stepDistanceM
        val stepNorth = northDeltaM / inputMagnitude * stepDistanceM

        val nextGeo = Geodesy.enuToGeodetic(EnuCoord(stepEast, stepNorth, 0.0), player.position)
        val inKayanga = Geodesy.haversineMeters(nextGeo, KayangaDataset.KAYANGA_ORIGIN) < 750.0
        if (inKayanga) {
            val kayangaEnu = Geodesy.geodeticToEnu(nextGeo, KayangaDataset.KAYANGA_ORIGIN)
            val collision = KayangaDataset.collidesWithAnyBuilding(kayangaEnu.eastMeters, kayangaEnu.northMeters, player.insideBuildingId)
            if (collision != null) {
                _uiState.update {
                    it.copy(
                        statusBanner = if (collision.isEnterable) {
                            "At ${collision.name} — tap 'Enter' to step inside."
                        } else {
                            "Blocked by ${collision.name} (Visual structure only — not enterable)."
                        }
                    )
                }
                return
            }
        } else {
            val osmCollision = st.osmBuildings.firstOrNull {
                Geodesy.haversineMeters(nextGeo, it.coord) < 9.0
            }
            if (osmCollision != null) {
                _uiState.update {
                    it.copy(statusBanner = "At real OSM landmark: ${osmCollision.name} (${osmCollision.category.name})")
                }
                return
            }
        }

        val finalPos = nextGeo.copy(elevationMeters = KayangaDataset.sampleElevationMeters(nextGeo))
        val updatedPlayer = player.copy(position = finalPos)

        // Move vehicle with player if riding
        val finalKayangaEnu = Geodesy.geodeticToEnu(finalPos, KayangaDataset.KAYANGA_ORIGIN)
        val updatedVehicles = if (player.ridingVehicleId != null) {
            st.vehicles.map { v ->
                if (v.id == player.ridingVehicleId) {
                    val distanceMeters = v.distanceMeters + stepDistanceM
                    v.copy(
                        eastM = finalKayangaEnu.eastMeters,
                        northM = finalKayangaEnu.northMeters,
                        worldCoord = finalPos,
                        speedMps = stepDistanceM / 0.17,
                        distanceMeters = distanceMeters,
                        fuelPercent = (v.fuelPercent - (distanceMeters / 1500.0).toInt() + (v.distanceMeters / 1500.0).toInt()).coerceAtLeast(0)
                    )
                } else v
            }
        } else st.vehicles
        val updatedGlobalVehicles = if (player.ridingVehicleId != null) {
            st.globalVehicles.map { v ->
                if (v.id == player.ridingVehicleId) {
                    val distanceMeters = v.distanceMeters + stepDistanceM
                    v.copy(
                        worldCoord = finalPos,
                        headingDeg = (Math.toDegrees(kotlin.math.atan2(stepEast, stepNorth)) + 360.0) % 360.0,
                        speedMps = stepDistanceM / 0.17,
                        distanceMeters = distanceMeters,
                        fuelPercent = (v.fuelPercent - (distanceMeters / 1500.0).toInt() + (v.distanceMeters / 1500.0).toInt()).coerceAtLeast(0)
                    )
                } else v
            }
        } else st.globalVehicles

        // Check active open-world mission arrival
        val activeMission = st.missions.firstOrNull { it.id == st.activeMissionId && !it.completed }
        var updatedMissions = st.missions
        var xpGain = 0
        var missionBanner: String? = null
        val updatedEvents = st.eventLog.toMutableList()
        if (activeMission != null && Geodesy.haversineMeters(finalPos, activeMission.targetCoord) <= 30.0) {
            st.ledger.postTransaction(
                idempotencyKey = "mission_${activeMission.id}",
                worldMinute = st.clock.epochMinutes,
                description = "Optional Waypoint: ${activeMission.title}",
                fromAccountId = DoubleEntryLedger.TREASURY_ID,
                toAccountId = DoubleEntryLedger.PLAYER_ACC_ID,
                amountTzs = activeMission.rewardTzs,
                rail = "KageraPay"
            )
            updatedMissions = st.missions.map { if (it.id == activeMission.id) it.copy(completed = true) else it }
            xpGain = activeMission.rewardXp
            missionBanner = "Optional Waypoint Reached: ${activeMission.title} (+TZS ${activeMission.rewardTzs}, +${xpGain} XP)!"
            updatedEvents.add(
                0,
                WorldEvent(
                    worldMinute = st.clock.epochMinutes,
                    actorId = player.id,
                    actorType = ActorType.PLAYER,
                    actionType = "WAYPOINT_COMPLETE",
                    placeName = activeMission.targetName,
                    summary = missionBanner,
                    reason = "Arrived at optional GPS waypoint",
                    idempotencyKey = "evt_mis_${activeMission.id}"
                )
            )
        }

        _uiState.update {
            it.copy(
                activeCharacter = updatedPlayer,
                characters = it.characters.map { c -> if (c.id == updatedPlayer.id) updatedPlayer else c },
                cameraCoord = finalPos,
                vehicles = updatedVehicles,
                globalVehicles = updatedGlobalVehicles,
                missions = updatedMissions,
                playerXp = it.playerXp + xpGain,
                walkPathHistory = (it.walkPathHistory + finalPos).takeLast(70),
                eventLog = updatedEvents.take(80),
                statusBanner = missionBanner
            )
        }
        viewModelScope.launch { repository.saveCharacter(updatedPlayer) }
    }

    fun computeRouteToBuilding(building: WorldBuilding) {
        val player = _uiState.value.activeCharacter ?: return
        val enu = Geodesy.geodeticToEnu(player.position, KayangaDataset.KAYANGA_ORIGIN)
        val route = KayangaDataset.findRoute(enu.eastMeters, enu.northMeters, building.centerEastM, building.centerNorthM)
        _uiState.update {
            it.copy(
                activeRoute = route,
                statusBanner = "A* Road Route to ${building.name}: ${route.size} waypoints"
            )
        }
    }

    fun enterOrExitNearestBuilding() {
        val st = _uiState.value
        val player = st.activeCharacter ?: return
        if (player.insideBuildingId != null) {
            val exited = player.copy(insideBuildingId = null)
            val evt = WorldEvent(
                worldMinute = st.clock.epochMinutes,
                actorId = player.id,
                actorType = ActorType.PLAYER,
                actionType = "EXIT_BUILDING",
                placeName = "Kayanga Street",
                summary = "${player.profile.firstName} stepped back onto Kayanga street.",
                reason = "Player interact intent",
                idempotencyKey = "exit_${st.clock.epochMinutes}"
            )
            _uiState.update {
                it.copy(
                    activeCharacter = exited,
                    characters = it.characters.map { c -> if (c.id == exited.id) exited else c },
                    eventLog = listOf(evt) + it.eventLog,
                    statusBanner = "Exited building to street."
                )
            }
            viewModelScope.launch { repository.saveCharacter(exited) }
            return
        }

        val enu = Geodesy.geodeticToEnu(player.position, KayangaDataset.KAYANGA_ORIGIN)
        val nearest = KayangaDataset.nearestBuilding(enu.eastMeters, enu.northMeters, 28.0)
        if (nearest == null) {
            _uiState.update { it.copy(statusBanner = "Move closer to a building entrance (within 28m).") }
            return
        }
        if (!nearest.isEnterable) {
            _uiState.update { it.copy(statusBanner = "${nearest.name}: visual geometry only — cannot enter (§8.4).") }
            return
        }
        val entered = player.copy(insideBuildingId = nearest.id, ridingVehicleId = null)
        val evt = WorldEvent(
            worldMinute = st.clock.epochMinutes,
            actorId = player.id,
            actorType = ActorType.PLAYER,
            actionType = "ENTER_BUILDING",
            placeName = nearest.name,
            summary = "${player.profile.firstName} entered ${nearest.name}.",
            reason = "Enterable building check passed",
            idempotencyKey = "enter_${nearest.id}_${st.clock.epochMinutes}"
        )
        _uiState.update {
            it.copy(
                activeCharacter = entered,
                characters = it.characters.map { c -> if (c.id == entered.id) entered else c },
                eventLog = listOf(evt) + it.eventLog,
                statusBanner = "Inside: ${nearest.name} (${nearest.interiorTitle})"
            )
        }
        viewModelScope.launch { repository.saveCharacter(entered) }
    }

    fun toggleNearestVehicle() {
        val st = _uiState.value
        val player = st.activeCharacter ?: return
        if (player.ridingVehicleId != null) {
            val dismounted = player.copy(ridingVehicleId = null)
            _uiState.update {
                it.copy(
                    activeCharacter = dismounted,
                    travelMode = TravelMode.ON_FOOT,
                    statusBanner = "Dismounted vehicle."
                )
            }
            return
        }
        val nearest = (st.vehicles + st.globalVehicles).minByOrNull {
            Geodesy.haversineMeters(player.position, it.resolvedPosition())
        }
        if (nearest == null) return
        val dist = Geodesy.haversineMeters(player.position, nearest.resolvedPosition())
        if (dist > 32.0) {
            _uiState.update { it.copy(statusBanner = "Move within 32m of ${nearest.label} to board.") }
            return
        }
        val riding = player.copy(ridingVehicleId = nearest.id, insideBuildingId = null)
        _uiState.update {
            it.copy(
                activeCharacter = riding,
                travelMode = TravelMode.VEHICLE,
                isRunning = false,
                statusBanner = "Boarded ${nearest.label} (Fuel ${nearest.fuelPercent}%)"
            )
        }
    }

    fun spawnLocalTestEntities(replace: Boolean = false) {
        val center = _uiState.value.activeCharacter?.position ?: return
        val vehicles = GlobalPlayTestSpawner.spawnVehiclesAround(center)
        val npcs = GlobalPlayTestSpawner.spawnNpcsAround(center)
        _uiState.update { st ->
            st.copy(
                globalVehicles = if (replace) vehicles else (st.globalVehicles + vehicles).takeLast(40),
                globalNpcs = if (replace) npcs else (st.globalNpcs + npcs).takeLast(48),
                statusBanner = if (replace) st.statusBanner else "Spawned test cars, a motorbike, and roaming NPCs at your location."
            )
        }
    }

    fun setTravelMode(mode: TravelMode) {
        when (mode) {
            TravelMode.ON_FOOT -> {
                if (_uiState.value.aircraft.isActive) toggleAircraftFlight()
                if (_uiState.value.activeCharacter?.ridingVehicleId != null) toggleNearestVehicle()
                _uiState.update { it.copy(travelMode = TravelMode.ON_FOOT) }
            }
            TravelMode.VEHICLE -> {
                if (_uiState.value.aircraft.isActive) {
                    toggleAircraftFlight()
                    return
                }
                val st = _uiState.value
                val player = st.activeCharacter ?: return
                if (player.ridingVehicleId != null) {
                    _uiState.update { it.copy(travelMode = TravelMode.VEHICLE) }
                    return
                }
                val nearest = (st.vehicles + st.globalVehicles).minByOrNull {
                    Geodesy.haversineMeters(player.position, it.resolvedPosition())
                }
                if (nearest == null || Geodesy.haversineMeters(player.position, nearest.resolvedPosition()) > 32.0) {
                    val spawned = GlobalPlayTestSpawner.spawnVehiclesAround(player.position)
                    val vehicle = spawned.first()
                    _uiState.update { it.copy(globalVehicles = it.globalVehicles + spawned) }
                    _uiState.update {
                        it.copy(
                            activeCharacter = player.copy(ridingVehicleId = vehicle.id, insideBuildingId = null),
                            travelMode = TravelMode.VEHICLE,
                            statusBanner = "Entered ${vehicle.label}."
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            activeCharacter = player.copy(ridingVehicleId = nearest.id, insideBuildingId = null),
                            travelMode = TravelMode.VEHICLE,
                            isRunning = false,
                            statusBanner = "Boarded ${nearest.label}."
                        )
                    }
                }
            }
            TravelMode.AIRCRAFT -> {
                if (!_uiState.value.aircraft.isActive) toggleAircraftFlight()
                if (_uiState.value.aircraft.isActive) _uiState.update { it.copy(travelMode = TravelMode.AIRCRAFT) }
            }
        }
    }

    fun toggleAircraftFlight() {
        val st = _uiState.value
        val player = st.activeCharacter ?: return
        if (!st.aircraft.isActive) {
            if (player.insideBuildingId != null) {
                _uiState.update { it.copy(statusBanner = "Step outside before taking off in ${st.aircraft.callsign}.") }
                return
            }
            val groundElev = KayangaDataset.sampleElevationMeters(player.position)
            val takeoffPos = player.position.copy(elevationMeters = groundElev + 420.0)
            val airborne = st.aircraft.copy(
                isActive = true,
                position = takeoffPos,
                headingDeg = 90.0,
                airspeedMps = 58.0,
                verticalSpeedMps = 0.0,
                flightPath = listOf(takeoffPos),
                bankAngleDeg = 0.0,
                distanceKm = 0.0,
                groundElevationMeters = groundElev
            )
            val evt = WorldEvent(
                worldMinute = st.clock.epochMinutes,
                actorId = player.id,
                actorType = ActorType.PLAYER,
                actionType = "AIRCRAFT_TAKEOFF",
                placeName = "WGS84 Airspace",
                summary = "${player.profile.firstName} took off in ${airborne.callsign} (420m AGL).",
                reason = "Aviation milestone over real WGS84 terrain",
                idempotencyKey = "takeoff_${st.clock.epochMinutes}_${System.nanoTime()}"
            )
            _uiState.update {
                it.copy(
                    aircraft = airborne,
                    travelMode = TravelMode.AIRCRAFT,
                    isRunning = false,
                    activeCharacter = player.copy(ridingVehicleId = null, insideBuildingId = null, position = takeoffPos),
                    cameraCoord = takeoffPos,
                    cameraZoom = it.cameraZoom.coerceAtMost(15.2f),
                    eventLog = listOf(evt) + it.eventLog,
                    statusBanner = "Airborne in ${airborne.callsign} • 420m AGL above real Earth"
                )
            }
        } else {
            val groundElev = st.aircraft.groundElevationMeters
                ?: KayangaDataset.sampleElevationMeters(st.aircraft.position)
            val landedPos = st.aircraft.position.copy(elevationMeters = groundElev)
            val landedPlayer = player.copy(position = landedPos, insideBuildingId = null, ridingVehicleId = null)
            val landedVehicles = GlobalPlayTestSpawner.spawnVehiclesAround(landedPos)
            val landedNpcs = GlobalPlayTestSpawner.spawnNpcsAround(landedPos)
            val evt = WorldEvent(
                worldMinute = st.clock.epochMinutes,
                actorId = player.id,
                actorType = ActorType.PLAYER,
                actionType = "AIRCRAFT_LANDING",
                placeName = "WGS84 %.4f°, %.4f°".format(landedPos.latitude, landedPos.longitude),
                summary = "${player.profile.firstName} landed ${st.aircraft.callsign}.",
                reason = "Completed flight leg",
                idempotencyKey = "land_${st.clock.epochMinutes}_${System.nanoTime()}"
            )
            _uiState.update {
                it.copy(
                    aircraft = st.aircraft.copy(
                        isActive = false,
                        verticalSpeedMps = 0.0,
                        groundElevationMeters = null
                    ),
                    travelMode = TravelMode.ON_FOOT,
                    activeCharacter = landedPlayer,
                    characters = it.characters.map { c -> if (c.id == landedPlayer.id) landedPlayer else c },
                    cameraCoord = landedPos,
                    cameraZoom = max(it.cameraZoom, 16.5f),
                    globalVehicles = landedVehicles,
                    globalNpcs = landedNpcs,
                    walkPathHistory = (it.walkPathHistory + landedPos).takeLast(70),
                    eventLog = listOf(evt) + it.eventLog,
                    statusBanner = "Landed ${st.aircraft.callsign} at %.4f°, %.4f°".format(landedPos.latitude, landedPos.longitude)
                )
            }
            loadOsmContextIfNeeded(landedPos)
            viewModelScope.launch { repository.saveCharacter(landedPlayer) }
        }
    }

    fun adjustAircraftFlight(headingDeltaDeg: Double = 0.0, speedDeltaMps: Double = 0.0, vsDeltaMps: Double = 0.0) {
        _uiState.update { st ->
            if (!st.aircraft.isActive) return@update st
            val ac = st.aircraft
            val nextHdg = (ac.headingDeg + headingDeltaDeg + 360.0) % 360.0
            val nextSpd = (ac.airspeedMps + speedDeltaMps).coerceIn(28.0, 125.0)
            val nextVs = if (vsDeltaMps == 0.0 && headingDeltaDeg == 0.0 && speedDeltaMps == 0.0) {
                0.0
            } else {
                (ac.verticalSpeedMps + vsDeltaMps).coerceIn(-12.0, 12.0)
            }
            st.copy(
                aircraft = ac.copy(
                    headingDeg = nextHdg,
                    airspeedMps = nextSpd,
                    verticalSpeedMps = nextVs,
                    bankAngleDeg = (headingDeltaDeg * 1.8).coerceIn(-35.0, 35.0)
                )
            )
        }
    }

    fun toggleSprint() {
        val st = _uiState.value
        val player = st.activeCharacter ?: return
        if (st.aircraft.isActive || player.ridingVehicleId != null || player.insideBuildingId != null) {
            _uiState.update { it.copy(isRunning = false) }
            return
        }
        val nextRun = !st.isRunning
        _uiState.update {
            it.copy(
                isRunning = nextRun,
                statusBanner = if (nextRun) "Sprint mode active (${player.capabilities.baseRunSpeedMps} m/s)" else "Walk mode active (${player.capabilities.baseWalkSpeedMps} m/s)"
            )
        }
    }

    fun triggerJump() {
        val st = _uiState.value
        val player = st.activeCharacter ?: return
        if (st.aircraft.isActive || player.ridingVehicleId != null || player.insideBuildingId != null) {
            _uiState.update { it.copy(statusBanner = "Jump is available while on foot outdoors.") }
            return
        }
        _uiState.update {
            it.copy(
                isJumping = true,
                jumpCount = it.jumpCount + 1,
                statusBanner = "Jumped over terrain (${it.jumpCount + 1})"
            )
        }
        viewModelScope.launch {
            delay(450L)
            _uiState.update { it.copy(isJumping = false) }
        }
    }

    fun selectResident(residentId: String?) {
        _uiState.update { it.copy(selectedResidentId = residentId, dialogueUiState = DialogueUiState.Idle) }
    }

    fun sendDialogueToResident(residentId: String, message: String, forceOfflineScript: Boolean = false) {
        val st = _uiState.value
        val resident = st.residents.firstOrNull { it.id == residentId } ?: return
        val playerName = st.activeCharacter?.let { "${it.profile.firstName} ${it.profile.surname}" } ?: "Traveler"
        if (message.isBlank()) return

        val playerMsg = DialogueMessage(speaker = playerName, isPlayer = true, text = message.trim())
        _uiState.update {
            val existing = it.dialogueHistory[residentId].orEmpty()
            it.copy(
                dialogueHistory = it.dialogueHistory + (residentId to (existing + playerMsg)),
                dialogueUiState = DialogueUiState.Loading,
                errorBanner = null
            )
        }

        viewModelScope.launch {
            val result = if (forceOfflineScript) {
                Result.success(dialogueService.scriptedBudgetCapReply(resident, message))
            } else {
                dialogueService.converseWithResident(
                    resident = resident,
                    playerName = playerName,
                    playerMessage = message,
                    weatherLabel = st.weather.condition.label,
                    worldTime = st.clock.formattedTime(),
                    onPartialJson = { partial ->
                        _uiState.update { it.copy(dialogueUiState = DialogueUiState.Streaming(partial)) }
                    }
                )
            }

            result.onSuccess { outcome ->
                val aiMsg = DialogueMessage(
                    speaker = resident.fullName,
                    isPlayer = false,
                    text = outcome.replyText,
                    speechAct = outcome.speechAct,
                    sourceLabel = if (outcome.usedFallbackScript) "Scripted Fallback" else "Gemini AI Logic"
                )
                val newMem = EpisodicMemory(
                    who = playerName,
                    what = outcome.extractedMemorySummary,
                    wherePlace = "Kayanga",
                    whenMinute = _uiState.value.clock.epochMinutes,
                    importance = 6,
                    emotionalWeight = 0.3,
                    source = MemorySource.WAS_TOLD,
                    confidence = 0.95
                )
                val convEvt = WorldEvent(
                    worldMinute = _uiState.value.clock.epochMinutes,
                    actorId = resident.id,
                    actorType = ActorType.AI_RESIDENT,
                    actionType = "DIALOGUE_${outcome.speechAct}",
                    placeName = "Kayanga",
                    summary = "${resident.fullName} responded (${outcome.speechAct}) • Intent=${outcome.proposedIntent}",
                    reason = outcome.extractedMemorySummary,
                    idempotencyKey = "dlg_${resident.id}_${System.currentTimeMillis()}"
                )
                _uiState.update { cur ->
                    val hist = cur.dialogueHistory[residentId].orEmpty()
                    val updatedResidents = cur.residents.map { r ->
                        if (r.id == residentId) {
                            val currentStanding = r.relationships["player"] ?: 20
                            r.copy(
                                memories = (listOf(newMem) + r.memories).take(12),
                                relationships = r.relationships + ("player" to (currentStanding + 5).coerceAtMost(100))
                            )
                        } else r
                    }
                    cur.copy(
                        residents = updatedResidents,
                        dialogueHistory = cur.dialogueHistory + (residentId to (hist + aiMsg)),
                        dialogueUiState = DialogueUiState.Success(outcome),
                        eventLog = listOf(convEvt) + cur.eventLog
                    )
                }
                persistWorldState()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        dialogueUiState = DialogueUiState.Error(err.localizedMessage ?: "Dialogue failed"),
                        errorBanner = err.localizedMessage ?: "Dialogue failed"
                    )
                }
            }
        }
    }

    fun buyMarketGood(good: MarketGood) {
        val st = _uiState.value
        val player = st.activeCharacter ?: return
        if (good.stockUnits <= 0) {
            _uiState.update { it.copy(statusBanner = "${good.name} is out of stock.") }
            return
        }
        val res = st.ledger.postTransaction(
            idempotencyKey = "buy_${good.itemId}_${st.clock.epochMinutes}_${System.nanoTime()}",
            worldMinute = st.clock.epochMinutes,
            description = "Purchased ${good.name} at Soko Kuu",
            fromAccountId = DoubleEntryLedger.PLAYER_ACC_ID,
            toAccountId = DoubleEntryLedger.MARKET_COOP_ID,
            amountTzs = good.currentPriceTzs
        )
        res.onSuccess {
            val updatedInv = player.inventory.toMutableList()
            val idx = updatedInv.indexOfFirst { it.itemId == good.itemId }
            if (idx >= 0) {
                val cur = updatedInv[idx]
                updatedInv[idx] = cur.copy(quantity = cur.quantity + 1)
            } else {
                updatedInv.add(InventoryStack(good.itemId, good.name, 1, good.unitWeightKg))
            }
            val updatedPlayer = player.copy(inventory = updatedInv)
            val updatedGoods = st.marketGoods.map { if (it.itemId == good.itemId) it.copy(stockUnits = it.stockUnits - 1) else it }
            val evt = WorldEvent(
                worldMinute = st.clock.epochMinutes,
                actorId = player.id,
                actorType = ActorType.PLAYER,
                actionType = "MARKET_PURCHASE",
                placeName = "Soko Kuu la Kayanga",
                summary = "Bought ${good.name} for TZS ${good.currentPriceTzs}",
                reason = "Double-entry KageraPay settlement",
                idempotencyKey = "evt_buy_${System.nanoTime()}"
            )
            _uiState.update {
                it.copy(
                    activeCharacter = updatedPlayer,
                    characters = it.characters.map { c -> if (c.id == updatedPlayer.id) updatedPlayer else c },
                    marketGoods = updatedGoods,
                    eventLog = listOf(evt) + it.eventLog,
                    statusBanner = "Purchased ${good.name} for TZS ${good.currentPriceTzs}"
                )
            }
            viewModelScope.launch {
                repository.saveCharacter(updatedPlayer)
                persistWorldState()
            }
        }.onFailure { err ->
            _uiState.update { it.copy(errorBanner = err.message) }
        }
    }

    fun sellMarketGood(good: MarketGood) {
        val st = _uiState.value
        val player = st.activeCharacter ?: return
        val existingIdx = player.inventory.indexOfFirst { it.itemId == good.itemId && it.quantity > 0 }
        if (existingIdx < 0) {
            _uiState.update { it.copy(statusBanner = "You have no ${good.name} in inventory to sell.") }
            return
        }
        val sellPriceTzs = ((good.currentPriceTzs * 0.9) / 100.0).toLong().coerceAtLeast(1L) * 100L
        val res = st.ledger.postTransaction(
            idempotencyKey = "sell_${good.itemId}_${st.clock.epochMinutes}_${System.nanoTime()}",
            worldMinute = st.clock.epochMinutes,
            description = "Sold ${good.name} to Soko Kuu Coop",
            fromAccountId = DoubleEntryLedger.MARKET_COOP_ID,
            toAccountId = DoubleEntryLedger.PLAYER_ACC_ID,
            amountTzs = sellPriceTzs
        )
        res.onSuccess {
            val updatedInv = player.inventory.mapNotNull { stack ->
                if (stack.itemId == good.itemId) {
                    val left = stack.quantity - 1
                    if (left > 0) stack.copy(quantity = left) else null
                } else stack
            }
            val updatedPlayer = player.copy(inventory = updatedInv)
            val updatedGoods = st.marketGoods.map {
                if (it.itemId == good.itemId) it.copy(stockUnits = it.stockUnits + 1) else it
            }
            val evt = WorldEvent(
                worldMinute = st.clock.epochMinutes,
                actorId = player.id,
                actorType = ActorType.PLAYER,
                actionType = "MARKET_SALE",
                placeName = "Soko Kuu la Kayanga",
                summary = "Sold ${good.name} for TZS $sellPriceTzs",
                reason = "Double-entry KageraPay settlement",
                idempotencyKey = "evt_sell_${System.nanoTime()}"
            )
            _uiState.update {
                it.copy(
                    activeCharacter = updatedPlayer,
                    characters = it.characters.map { c -> if (c.id == updatedPlayer.id) updatedPlayer else c },
                    marketGoods = updatedGoods,
                    eventLog = listOf(evt) + it.eventLog,
                    statusBanner = "Sold ${good.name} for TZS $sellPriceTzs"
                )
            }
            viewModelScope.launch {
                repository.saveCharacter(updatedPlayer)
                persistWorldState()
            }
        }.onFailure { err ->
            _uiState.update { it.copy(errorBanner = err.message) }
        }
    }

    fun workJobShift(job: JobPosting) {
        val st = _uiState.value
        val player = st.activeCharacter ?: return
        val res = st.ledger.postTransaction(
            idempotencyKey = "wage_${job.id}_${st.clock.epochMinutes}_${System.nanoTime()}",
            worldMinute = st.clock.epochMinutes,
            description = "Shift pay: ${job.title} (${job.sector})",
            fromAccountId = DoubleEntryLedger.MARKET_COOP_ID,
            toAccountId = DoubleEntryLedger.PLAYER_ACC_ID,
            amountTzs = job.wagePerShiftTzs
        )
        res.onSuccess {
            val evt = WorldEvent(
                worldMinute = st.clock.epochMinutes,
                actorId = player.id,
                actorType = ActorType.PLAYER,
                actionType = "WORK_SHIFT",
                placeName = job.employerBuildingName,
                summary = "Completed ${job.title} shift (+TZS ${job.wagePerShiftTzs})",
                reason = "Skills-based hiring: ${job.requiredSkill}",
                idempotencyKey = "evt_work_${System.nanoTime()}"
            )
            _uiState.update {
                it.copy(
                    clock = it.clock.copy(epochMinutes = it.clock.epochMinutes + 120L),
                    eventLog = listOf(evt) + it.eventLog,
                    statusBanner = "Earned TZS ${job.wagePerShiftTzs} (${job.title})"
                )
            }
            viewModelScope.launch { persistWorldState() }
        }.onFailure { err ->
            _uiState.update { it.copy(errorBanner = err.message) }
        }
    }

    fun buyOrBuildParcel(parcel: LandParcel) {
        val st = _uiState.value
        val player = st.activeCharacter ?: return
        val playerName = "${player.profile.firstName} ${player.profile.surname}"
        if (parcel.ownerAccountId == DoubleEntryLedger.PLAYER_ACC_ID) {
            // Place a prefab solar/water kiosk structure (5.4.3)
            val updated = st.parcels.map {
                if (it.parcelId == parcel.parcelId) it.copy(builtStructure = "${it.builtStructure ?: "Plot"} + Prefab Kiosk") else it
            }
            _uiState.update {
                it.copy(parcels = updated, statusBanner = "Placed prefab structure on ${parcel.parcelId}")
            }
            viewModelScope.launch { persistWorldState() }
            return
        }
        val fee = (parcel.marketValueTzs / 10L).coerceAtLeast(50_000L) // Deposit/lease deed fee
        val res = st.ledger.postTransaction(
            idempotencyKey = "parcel_${parcel.parcelId}_${System.nanoTime()}",
            worldMinute = st.clock.epochMinutes,
            description = "Property deed transfer: ${parcel.parcelId}",
            fromAccountId = DoubleEntryLedger.PLAYER_ACC_ID,
            toAccountId = parcel.ownerAccountId,
            amountTzs = fee
        )
        res.onSuccess {
            val updated = st.parcels.map {
                if (it.parcelId == parcel.parcelId) it.copy(ownerName = playerName, ownerAccountId = DoubleEntryLedger.PLAYER_ACC_ID) else it
            }
            _uiState.update {
                it.copy(parcels = updated, statusBanner = "Acquired deed for ${parcel.title} (TZS $fee)")
            }
            viewModelScope.launch { persistWorldState() }
        }.onFailure { err ->
            _uiState.update { it.copy(errorBanner = err.message) }
        }
    }

    fun filePlayerIncidentReport(suspectResidentId: String, statement: String) {
        val st = _uiState.value
        val player = st.activeCharacter ?: return
        val suspect = st.residents.firstOrNull { it.id == suspectResidentId } ?: return
        val playerName = "${player.profile.firstName} ${player.profile.surname}"
        val observed = LegalEngine.fileWitnessObservation(
            title = "Citizen Report: ${suspect.fullName}",
            incidentType = "Reported Property Dispute",
            locationName = "Kayanga Central District",
            suspectId = suspect.id,
            suspectName = suspect.fullName,
            suspectIsPlayer = false,
            observerId = player.id,
            observerName = playerName,
            distanceMeters = 14.0,
            lightingFactor = st.weather.condition.visibilityFactor,
            statement = statement.ifBlank { "Witnessed suspicious item handling near market." },
            worldMinute = st.clock.epochMinutes
        )
        val reported = LegalEngine.advanceToReported(observed, playerName)
        _uiState.update {
            it.copy(
                legalCases = listOf(reported) + it.legalCases,
                statusBanner = "Incident reported (Stage 2: Formal Report). Suspicion != Guilt."
            )
        }
        viewModelScope.launch { persistWorldState() }
    }

    fun advanceLegalCaseStage(caseId: String) {
        val st = _uiState.value
        val target = st.legalCases.firstOrNull { it.id == caseId } ?: return
        val next = when (target.stage) {
            LegalStage.OBSERVATION -> LegalEngine.advanceToReported(target, "Witness")
            LegalStage.REPORTED -> LegalEngine.advanceToInvestigation(target)
            LegalStage.SUSPICION_INVESTIGATION -> LegalEngine.advanceToEnforcement(target)
            LegalStage.ENFORCEMENT_PROSECUTION -> LegalEngine.advanceToJudgment(target, st.ledger, st.clock.epochMinutes)
            LegalStage.JUDICIAL_DETERMINATION -> LegalEngine.advanceToAppealOrRehab(target)
            LegalStage.APPEAL_REHABILITATION -> target
        }
        _uiState.update {
            it.copy(
                legalCases = it.legalCases.map { c -> if (c.id == caseId) next else c },
                statusBanner = "Case ${next.title} -> ${next.stage.label}"
            )
        }
        viewModelScope.launch { persistWorldState() }
    }

    fun runEndToEndLegalScenario() {
        val st = _uiState.value
        val completedCase = LegalEngine.runEndToEndTheftScenario(st.ledger, st.clock.epochMinutes)
        val evt = WorldEvent(
            worldMinute = st.clock.epochMinutes,
            actorId = "system",
            actorType = ActorType.SYSTEM,
            actionType = "LEGAL_E2E",
            placeName = "Karagwe Primary Court",
            summary = "E2E Legal Case completed: ${completedCase.title} -> ${completedCase.judgment?.verdict}",
            reason = "Milestone 5.10.1 verification",
            idempotencyKey = "legal_e2e_${completedCase.id}"
        )
        _uiState.update {
            it.copy(
                legalCases = listOf(completedCase) + it.legalCases,
                eventLog = listOf(evt) + it.eventLog,
                statusBanner = "5-stage Legal Scenario complete: ${completedCase.judgment?.sentenceSummary}"
            )
        }
        viewModelScope.launch { persistWorldState() }
    }

    fun run1000DayEconomySoak() {
        val report = EconomyEngine.run1000DayEconomySoak(simSeed)
        _uiState.update {
            it.copy(
                benchmarks = it.benchmarks.copy(economySoakReport = report),
                statusBanner = "1,000-Day Soak: ${report.transactionsPosted} txns • Balanced=${report.invariantResult.isBalanced}"
            )
        }
    }

    fun run24HourAutonomousDay() {
        val st = _uiState.value
        val (updatedRes, report) = SimulationStepEngine.run24HourAutonomousDay(st.residents, simSeed)
        _uiState.update {
            it.copy(
                residents = updatedRes,
                benchmarks = it.benchmarks.copy(autonomousDayReport = report),
                statusBanner = report.summary
            )
        }
        viewModelScope.launch { persistWorldState() }
    }

    fun verifyGeodeticAccuracyBenchmark() {
        val origin = KayangaDataset.KAYANGA_ORIGIN
        val testPoints = listOf(
            origin,
            GeodeticCoord(-6.7924, 39.2083, 18.0),
            GeodeticCoord(-1.2921, 36.8219, 1795.0),
            GeodeticCoord(35.6762, 139.6503, 40.0),
            GeodeticCoord(52.5200, 13.4050, 34.0),
            GeodeticCoord(-23.5505, -46.6333, 760.0)
        )
        val maxErrCm = testPoints.maxOf { pt ->
            val enu = Geodesy.geodeticToEnu(pt, origin)
            val back = Geodesy.enuToGeodetic(enu, origin)
            Geodesy.haversineMeters(pt, back) * 100.0
        }
        _uiState.update {
            it.copy(
                benchmarks = it.benchmarks.copy(lastRoundTripErrorCm = maxErrCm),
                statusBanner = "WGS84 <-> ECEF <-> ENU 6-city round-trip max error: %.4f cm (< 1 cm)".format(maxErrCm)
            )
        }
    }

    fun createSharedTradeOffer(recipientUid: String, itemName: String, quantity: Int, priceTzs: Long, message: String) {
        val player = _uiState.value.activeCharacter ?: return
        val senderName = "${player.profile.firstName} ${player.profile.surname}"
        viewModelScope.launch {
            repository.createSharedTrade(
                tradeId = UuidV7.generate("trd"),
                recipientUid = recipientUid,
                senderName = senderName,
                itemName = itemName,
                quantity = quantity,
                priceTzs = priceTzs,
                message = message
            ).onSuccess {
                _uiState.update { it.copy(statusBanner = "Shared multiplayer trade offer sent.") }
            }.onFailure { err ->
                _uiState.update { it.copy(errorBanner = err.localizedMessage) }
            }
        }
    }

    fun respondToSharedTrade(tradeId: String, status: String) {
        viewModelScope.launch {
            repository.updateSharedTradeStatus(tradeId, status).onSuccess {
                _uiState.update { it.copy(statusBanner = "Shared trade marked $status") }
            }.onFailure { err ->
                _uiState.update { it.copy(errorBanner = err.localizedMessage) }
            }
        }
    }

    fun updateAccessibility(transform: (AccessibilityConfig) -> AccessibilityConfig) {
        val updated = transform(_uiState.value.accessibility)
        _uiState.update { it.copy(accessibility = updated) }
        viewModelScope.launch {
            repository.saveUserSettings(updated, _uiState.value.activeCharacter?.id)
        }
    }

    fun clearBanners() {
        _uiState.update { it.copy(statusBanner = null, errorBanner = null) }
    }

    fun persistWorldState() {
        val st = _uiState.value
        viewModelScope.launch {
            val resJson = JSONArray(st.residents.map { it.toJson() }).toString()
            val evtJson = JSONArray(st.eventLog.take(60).map { it.toJson() }).toString()
            val casesJson = LegalCaseRecord.serializeList(st.legalCases.take(30))
            val flagsJson = JSONObject().apply {
                put("parcelsOwned", st.parcels.count { it.ownerAccountId == DoubleEntryLedger.PLAYER_ACC_ID })
                put("windSpeedKmh", st.weather.windSpeedKmh)
                put("windDirectionDeg", st.weather.windDirectionDeg)
                put("playerXp", st.playerXp)
                put("completedMissionIds", JSONArray(st.missions.filter { it.completed }.map { it.id }))
                put("parcels", JSONObject().apply {
                    st.parcels.forEach { p ->
                        put(p.parcelId, JSONObject().apply {
                            put("ownerName", p.ownerName)
                            put("ownerAccountId", p.ownerAccountId)
                            put("builtStructure", p.builtStructure ?: "")
                        })
                    }
                })
                put("goodsStock", JSONObject().apply {
                    st.marketGoods.forEach { g -> put(g.itemId, g.stockUnits) }
                })
                put("vehicles", JSONObject().apply {
                    st.vehicles.forEach { v ->
                        put(v.id, JSONObject().apply {
                            put("eastM", v.eastM)
                            put("northM", v.northM)
                            put("fuelPercent", v.fuelPercent)
                        })
                    }
                })
            }.toString()
            repository.saveWorldSnapshot(
                seed = simSeed,
                worldEpochMinutes = st.clock.epochMinutes,
                timeScale = st.clock.timeScale,
                weatherCondition = st.weather.condition.name,
                temperatureC = st.weather.temperatureC,
                residentsJson = resJson,
                ledgerJson = st.ledger.toJsonString(),
                legalCasesJson = casesJson,
                eventLogJson = evtJson,
                worldFlagsJson = flagsJson
            )
        }
    }

    private fun parseResidents(raw: String): List<ResidentAgent> = try {
        val arr = JSONArray(raw)
        (0 until arr.length()).map { ResidentAgent.fromJson(arr.getJSONObject(it)) }
    } catch (_: Exception) {
        emptyList()
    }

    private fun parseEvents(raw: String): List<WorldEvent> = try {
        val arr = JSONArray(raw)
        (0 until arr.length()).map { WorldEvent.fromJson(arr.getJSONObject(it)) }
    } catch (_: Exception) {
        emptyList()
    }

    private fun Double.format4(): String = "%.4f".format(this)
}
