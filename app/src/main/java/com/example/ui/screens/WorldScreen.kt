package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoorFront
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.FlightLand
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.AppLanguage
import com.example.core.Strings
import com.example.geo.DetailLevel
import com.example.geo.EnuCoord
import com.example.geo.Geodesy
import com.example.geo.GeodeticCoord
import com.example.geo.TravelMode
import com.example.geo.KayangaDataset
import com.example.geo.OpenWorldMission
import com.example.geo.WorldBuilding
import com.example.society.DoubleEntryLedger
import com.example.ui.components.Earth3DWorldView
import com.example.viewmodel.ProjectEarthUiState
import kotlinx.coroutines.delay
import kotlin.math.hypot

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun WorldScreen(
    state: ProjectEarthUiState,
    onFlyToPlace: (GeodeticCoord, Float, String) -> Unit,
    onTeleportPlayer: (GeodeticCoord, String, Float) -> Unit,
    onSearchPlaces: (String) -> Unit,
    onCycleMapLayer: () -> Unit,
    onCenterOnPlayer: () -> Unit,
    onAdjustZoom: (Float) -> Unit,
    onPanDelta: (Double, Double) -> Unit,
    onTapCoordinate: (GeodeticCoord) -> Unit,
    onMovePlayer: (Double, Double) -> Unit,
    onToggleFirstPerson: () -> Unit,
    onToggleClockPaused: () -> Unit,
    onCycleClockScale: () -> Unit,
    onEnterOrExitBuilding: () -> Unit,
    onToggleVehicle: () -> Unit,
    onToggleAircraft: () -> Unit,
    onSetTravelMode: (TravelMode) -> Unit,
    onSpawnTestEntities: () -> Unit,
    onAdjustFlight: (Double, Double, Double) -> Unit,
    onToggleSprint: () -> Unit,
    onTriggerJump: () -> Unit,
    onComputeRoute: (WorldBuilding) -> Unit,
    onSelectMission: (OpenWorldMission) -> Unit,
    onTalkToResident: (String) -> Unit
) {
    val lang = state.accessibility.language
    var showSearchSheet by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showInventorySheet by remember { mutableStateOf(false) }
    var showMissionAndRouteSheet by remember { mutableStateOf(false) }
    var dismissedPinCoord by remember { mutableStateOf<GeodeticCoord?>(null) }
    var mapTileError by remember { mutableStateOf<String?>(null) }

    val player = state.activeCharacter
    val playerCoord = player?.position ?: state.cameraCoord
    val lod = DetailLevel.fromZoom(state.cameraZoom)
    val inKayanga = Geodesy.haversineMeters(playerCoord, KayangaDataset.KAYANGA_ORIGIN) < 800.0
    val playerEnu = Geodesy.geodeticToEnu(playerCoord, KayangaDataset.KAYANGA_ORIGIN)
    val nearestBld = if (inKayanga) KayangaDataset.nearestBuilding(playerEnu.eastMeters, playerEnu.northMeters, 28.0) else null
    val nearestOsm = if (!inKayanga) state.osmBuildings.minByOrNull { Geodesy.haversineMeters(playerCoord, it.coord) }
        ?.takeIf { Geodesy.haversineMeters(playerCoord, it.coord) < 35.0 } else null
    val insideBld = player?.insideBuildingId?.let { id -> KayangaDataset.buildings.firstOrNull { it.id == id } }
    val nearestResident = if (inKayanga) {
        state.residents.minByOrNull {
            hypot(it.eastM - playerEnu.eastMeters, it.northM - playerEnu.northMeters)
        }?.takeIf {
            hypot(it.eastM - playerEnu.eastMeters, it.northM - playerEnu.northMeters) <= 36.0
        }
    } else null

    val activeMission = state.missions.firstOrNull { it.id == state.activeMissionId && !it.completed }
    val playerTzs = state.ledger.balanceOf(DoubleEntryLedger.PLAYER_ACC_ID)

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Native OpenGL 3D world with real map tiles as the ground texture
        Earth3DWorldView(
            cameraCoord = state.cameraCoord,
            cameraZoom = state.cameraZoom,
            mapLayer = state.mapLayer,
            player = player,
            residents = state.residents,
            vehicles = state.vehicles + state.globalVehicles,
            globalNpcs = state.globalNpcs,
            osmBuildings = state.osmBuildings,
            activeRoute = state.activeRoute,
            mission = activeMission,
            selectedCoord = state.selectedCoord,
            walkPath = state.walkPathHistory,
            aircraft = state.aircraft,
            isFirstPerson = state.isFirstPerson,
            isJumping = state.isJumping,
            onPanDelta = onPanDelta,
            onZoomDelta = onAdjustZoom,
            onTileError = { mapTileError = it },
            onTapCoordinate = { coord ->
                dismissedPinCoord = null
                onTapCoordinate(coord)
            }
        )
        mapTileError?.let { message ->
            Surface(
                color = Color(0xE6B91C1C),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 82.dp, start = 12.dp, end = 12.dp)
            ) {
                Text(
                    text = message,
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }

        // 2. Top Floating Open-World Game HUD
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // World Search & Fast-Travel Button
                Surface(
                    color = Color(0xD90B141B),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .clickable {
                            onSearchPlaces(searchQuery)
                            showSearchSheet = true
                        }
                        .testTag("open_world_search_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Search, contentDescription = "Search World Map", tint = MaterialTheme.colorScheme.primary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Explore Earth • 3D ${state.mapLayer.label}",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White
                            )
                            Text(
                                text = "WGS84 %.4f°, %.4f° • %s (z%.1f)".format(
                                    state.cameraCoord.latitude,
                                    state.cameraCoord.longitude,
                                    lod.label,
                                    state.cameraZoom
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF94A3B8)
                            )
                        }
                    }
                }

                // Wallet, Clock & XP Compact HUD Card
                Surface(
                    color = Color(0xD90B141B),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(
                            text = "TZS $playerTzs • ${state.playerXp} XP",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFFFACC15)
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Filled.WbSunny, contentDescription = null, modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.primary)
                            Text(
                                text = "${state.clock.formattedTime()} • ${state.weather.temperatureC}°C • ${state.weather.windSpeedKmh.toInt()} km/h",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFCBD5E1)
                            )
                        }
                    }
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                TravelMode.entries.forEach { mode ->
                    FilterChip(
                        selected = state.travelMode == mode,
                        onClick = { onSetTravelMode(mode) },
                        label = { Text(mode.label) },
                        modifier = Modifier.testTag("travel_mode_${mode.name.lowercase()}")
                    )
                }
                AssistChip(
                    onClick = onSpawnTestEntities,
                    label = { Text("NPCs ${state.globalNpcs.size}") },
                    modifier = Modifier.testTag("spawn_test_entities_btn")
                )
                if (state.travelMode == TravelMode.VEHICLE) {
                    val vehicle = (state.vehicles + state.globalVehicles)
                        .firstOrNull { it.id == player?.ridingVehicleId }
                    Text(
                        text = "${((vehicle?.speedMps ?: 0.0) * 3.6).toInt()} km/h • Fuel ${vehicle?.fuelPercent ?: 0}%",
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1
                    )
                }
            }

            // Optional Waypoint + Clock Quick Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (activeMission != null) {
                    val distM = Geodesy.haversineMeters(playerCoord, activeMission.targetCoord).toInt()
                    Surface(
                        color = Color(0xCC13222E),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { showMissionAndRouteSheet = true }
                            .testTag("active_mission_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Filled.Flag, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color(0xFFFACC15))
                            Text(
                                text = "Optional: ${activeMission.title} • ${distM}m",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                maxLines = 1
                            )
                        }
                    }
                } else {
                    Spacer(Modifier.weight(1f))
                }

                Spacer(Modifier.width(6.dp))
                Surface(color = Color(0xCC0B141B), shape = RoundedCornerShape(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onToggleClockPaused,
                            modifier = Modifier.size(36.dp).testTag("clock_pause_btn")
                        ) {
                            Icon(
                                imageVector = if (state.clock.isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                                contentDescription = "Pause/Resume Clock",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Text(
                            text = "${state.clock.timeScale}x",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier
                                .clickable { onCycleClockScale() }
                                .padding(end = 10.dp)
                                .testTag("clock_scale_chip")
                        )
                    }
                }
            }
        }

        // 3. Right Floating Map Tools (Layer, MyLocation, Zoom, Camera Mode)
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            MapToolIconButton(Icons.Filled.Layers, "Switch Map Layer (${state.mapLayer.label})", onClick = onCycleMapLayer, tag = "map_layer_btn")
            MapToolIconButton(Icons.Filled.MyLocation, "Center on Player", onClick = onCenterOnPlayer, tag = "center_player_btn")
            MapToolIconButton(Icons.Filled.Add, "Zoom In", onClick = { onAdjustZoom(1.1f) }, tag = "zoom_in_btn")
            MapToolIconButton(Icons.Filled.Remove, "Zoom Out", onClick = { onAdjustZoom(-1.1f) }, tag = "zoom_out_btn")
            MapToolIconButton(
                icon = Icons.Filled.Visibility,
                desc = "Toggle 1st/3rd Person",
                tint = if (state.isFirstPerson) MaterialTheme.colorScheme.primary else Color.White,
                onClick = onToggleFirstPerson,
                tag = "toggle_fpv_btn"
            )
            MapToolIconButton(
                icon = Icons.Filled.Flight,
                desc = if (state.aircraft.isActive) "Land Cessna KAG-01" else "Fly Cessna KAG-01",
                tint = if (state.aircraft.isActive) Color(0xFFFACC15) else Color.White,
                onClick = onToggleAircraft,
                tag = "aircraft_toggle_btn"
            )
        }

        // 4. Bottom HUD: Proximity Context + Touch Analog Joystick + Game Actions
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Inside Building Interior Card
            if (insideBld != null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xE6142634)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Interior: ${insideBld.name}", style = MaterialTheme.typography.titleMedium, color = Color.White)
                        Text(insideBld.interiorTitle, style = MaterialTheme.typography.bodyMedium, color = Color(0xFFCBD5E1))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            insideBld.interactables.forEach { item ->
                                AssistChip(onClick = {}, label = { Text(item) })
                            }
                        }
                        Button(onClick = onEnterOrExitBuilding, modifier = Modifier.testTag("exit_building_btn")) {
                            Icon(Icons.Filled.MeetingRoom, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(Strings.get(lang, "exit_building"))
                        }
                    }
                }
            } else if (state.selectedCoord != null && state.selectedCoord != dismissedPinCoord && Geodesy.haversineMeters(state.selectedCoord, playerCoord) > 25.0) {
                // Tapped Real-World Map Pin Card
                val distMeters = Geodesy.haversineMeters(playerCoord, state.selectedCoord)
                Surface(color = Color(0xE60D1922), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Map Pin (%.4f°, %.4f°)".format(state.selectedCoord.latitude, state.selectedCoord.longitude),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFFACC15)
                            )
                            Text(
                                text = if (distMeters < 1000) "${distMeters.toInt()}m away" else "%.1f km away".format(distMeters / 1000.0),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFCBD5E1)
                            )
                        }
                        Button(
                            onClick = { onTeleportPlayer(state.selectedCoord, "Pinned Map Spot", state.cameraZoom.coerceAtLeast(16.5f)) },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("teleport_pin_btn")
                        ) {
                            Icon(Icons.Filled.Explore, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Travel Here")
                        }
                        IconButton(onClick = { dismissedPinCoord = state.selectedCoord }) {
                            Icon(Icons.Filled.Close, contentDescription = "Dismiss Pin", tint = Color(0xFF94A3B8))
                        }
                    }
                }
            } else if (nearestResident != null || nearestBld != null || nearestOsm != null) {
                // Proximity Action Prompt
                Surface(color = Color(0xDD0D1922), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            val title = nearestBld?.name ?: nearestOsm?.name ?: nearestResident?.fullName ?: "Nearby"
                            val sub = when {
                                nearestBld != null -> if (nearestBld.isEnterable) "Enterable • Tap Enter" else Strings.get(lang, "non_enterable")
                                nearestOsm != null -> "Real OSM Landmark (${nearestOsm.category.name})"
                                nearestResident != null -> "${nearestResident.occupation} • ${nearestResident.currentAction}"
                                else -> ""
                            }
                            Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 1)
                            Text(sub, style = MaterialTheme.typography.labelSmall, color = Color(0xFFCBD5E1), maxLines = 1)
                        }
                        if (nearestResident != null) {
                            FilledTonalButton(
                                onClick = { onTalkToResident(nearestResident.id) },
                                modifier = Modifier.testTag("talk_nearby_resident_btn")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(Strings.get(lang, "talk_resident"))
                            }
                        }
                    }
                }
            }

            // Bottom Control Deck: Aircraft Flight Deck OR Ground Joystick + Action Cluster
            if (state.aircraft.isActive) {
                val ac = state.aircraft
                val aglM = ac.groundAglMeters().toInt()
                val speedKmh = (ac.airspeedMps * 3.6).toInt()
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xE60B1822)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().testTag("aircraft_flight_deck")
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Filled.FlightTakeoff, contentDescription = null, tint = Color(0xFFFACC15), modifier = Modifier.size(18.dp))
                                Text(ac.callsign, style = MaterialTheme.typography.titleMedium, color = Color.White)
                            }
                            Text(
                                text = "HDG %03d° • %dm AGL • %d km/h".format(ac.headingDeg.toInt(), aglM, speedKmh),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFF38BDF8)
                            )
                        }
                        Text(
                            text = "MSL %.0fm • V/S %+.1f m/s • Bank %+.0f° • Flown %.2f km • Wind %.0f km/h".format(
                                ac.position.elevationMeters,
                                ac.verticalSpeedMps,
                                ac.bankAngleDeg,
                                ac.distanceKm,
                                state.weather.windSpeedKmh
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFCBD5E1)
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilledTonalButton(onClick = { onAdjustFlight(-15.0, 0.0, 0.0) }, modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("flight_left_btn")) {
                                Text("HDG -15°", maxLines = 1)
                            }
                            FilledTonalButton(onClick = { onAdjustFlight(15.0, 0.0, 0.0) }, modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("flight_right_btn")) {
                                Text("HDG +15°", maxLines = 1)
                            }
                            FilledTonalButton(onClick = { onAdjustFlight(0.0, 12.0, 0.0) }, modifier = Modifier.weight(1f).minimumInteractiveComponentSize()) {
                                Text("Thr +", maxLines = 1)
                            }
                            FilledTonalButton(onClick = { onAdjustFlight(0.0, -12.0, 0.0) }, modifier = Modifier.weight(1f).minimumInteractiveComponentSize()) {
                                Text("Thr -", maxLines = 1)
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(onClick = { onAdjustFlight(0.0, 0.0, 3.0) }, modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("flight_climb_btn")) {
                                Text("Climb")
                            }
                            OutlinedButton(onClick = { onAdjustFlight(0.0, 0.0, 0.0) }, modifier = Modifier.weight(1f).minimumInteractiveComponentSize()) {
                                Text("Level")
                            }
                            OutlinedButton(onClick = { onAdjustFlight(0.0, 0.0, -3.0) }, modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("flight_descend_btn")) {
                                Text("Descend")
                            }
                            Button(onClick = onToggleAircraft, modifier = Modifier.weight(1.2f).minimumInteractiveComponentSize().testTag("flight_land_btn")) {
                                Icon(Icons.Filled.FlightLand, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Land")
                            }
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    OpenWorldAnalogJoystick(
                        isVehicle = player?.ridingVehicleId != null,
                        onMoveStep = onMovePlayer,
                        modifier = Modifier.testTag("open_world_joystick")
                    )

                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        horizontalAlignment = Alignment.End,
                        modifier = Modifier.width(184.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = state.isRunning,
                                onClick = onToggleSprint,
                                enabled = player?.ridingVehicleId == null && insideBld == null,
                                label = { Text(if (state.isRunning) "Sprint" else "Walk") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (state.isRunning) Icons.AutoMirrored.Filled.DirectionsRun else Icons.AutoMirrored.Filled.DirectionsWalk,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier.testTag("sprint_toggle_btn")
                            )
                            OutlinedButton(
                                onClick = onTriggerJump,
                                enabled = player?.ridingVehicleId == null && insideBld == null,
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("jump_btn")
                            ) {
                                Text("Jump", maxLines = 1)
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(color = Color(0xD90B141B), shape = RoundedCornerShape(12.dp)) {
                                IconButton(
                                    onClick = { showInventorySheet = true },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("open_inventory_btn")
                                ) {
                                    Icon(Icons.Filled.Inventory2, contentDescription = "Backpack", tint = Color.White)
                                }
                            }
                            FilledTonalButton(
                                onClick = { showMissionAndRouteSheet = true },
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("route_planner_btn")
                            ) {
                                Icon(Icons.Filled.Route, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Waypoints", maxLines = 1)
                            }
                        }

                        FilledTonalButton(
                            onClick = onToggleVehicle,
                            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("vehicle_toggle_btn")
                        ) {
                            Icon(
                                imageVector = if (player?.ridingVehicleId != null) Icons.AutoMirrored.Filled.DirectionsWalk else Icons.AutoMirrored.Filled.DirectionsBike,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (player?.ridingVehicleId != null) Strings.get(lang, "exit_vehicle") else Strings.get(lang, "board_vehicle"))
                        }

                        Button(
                            onClick = onEnterOrExitBuilding,
                            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("enter_building_btn")
                        ) {
                            Icon(Icons.Filled.DoorFront, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (insideBld != null) Strings.get(lang, "exit_building") else Strings.get(lang, "enter_building"))
                        }
                    }
                }
            }

            // Attribution bar
            Surface(color = Color(0xAA070E14), shape = RoundedCornerShape(8.dp)) {
                Text(
                    text = "${state.mapLayer.attribution} • WGS84 • 3D World",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF94A3B8),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
    }

    // Search Any Real-World Location Sheet (Nominatim + Offline Gazetteer)
    if (showSearchSheet) {
        ModalBottomSheet(onDismissRequest = { showSearchSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Explore Real World Map", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = {
                        searchQuery = it
                        onSearchPlaces(it)
                    },
                    label = { Text("Search any city, town, street, or landmark on Earth") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("gazetteer_search_input")
                )
                if (state.isSearchingPlaces) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("Searching OpenStreetMap Nominatim...", style = MaterialTheme.typography.labelMedium)
                    }
                }
                val places = if (state.globalSearchResults.isEmpty()) KayangaDataset.gazetteerPlaces else state.globalSearchResults
                places.forEach { place ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("${place.name} (${place.country})", style = MaterialTheme.typography.titleMedium)
                            Text(place.summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = {
                                    onFlyToPlace(place.coord, place.defaultZoom, place.name)
                                    showSearchSheet = false
                                }, modifier = Modifier.testTag("flyto_${place.id}")) {
                                    Text("Preview Map")
                                }
                                Button(onClick = {
                                    onTeleportPlayer(place.coord, place.name, place.defaultZoom.coerceAtLeast(15.5f))
                                    showSearchSheet = false
                                }, modifier = Modifier.testTag("travel_${place.id}")) {
                                    Text("Play Here")
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    // Inventory Bottom Sheet
    if (showInventorySheet && player != null) {
        ModalBottomSheet(onDismissRequest = { showInventorySheet = false }) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Backpack Inventory (Max ${player.capabilities.baseCarryCapacityKg} kg)", style = MaterialTheme.typography.titleLarge)
                val totalKg = player.inventory.sumOf { it.totalWeightKg }
                Text("Current Load: %.1f kg".format(totalKg), style = MaterialTheme.typography.labelMedium)
                player.inventory.forEach { stack ->
                    Card(Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${stack.name} ×${stack.quantity}")
                            Text("%.1f kg".format(stack.totalWeightKg), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    // Optional Waypoints & Kayanga A* GPS Routes Sheet
    if (showMissionAndRouteSheet) {
        ModalBottomSheet(onDismissRequest = { showMissionAndRouteSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Optional World Waypoints & Routes", style = MaterialTheme.typography.titleLarge)
                Text(Strings.get(lang, "no_compulsory_mission"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                state.missions.forEach { m ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${m.title} (+TZS ${m.rewardTzs})", style = MaterialTheme.typography.titleMedium)
                                Text(m.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (m.completed) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = "Completed", tint = MaterialTheme.colorScheme.secondary)
                            } else {
                                Button(onClick = {
                                    onSelectMission(m)
                                    showMissionAndRouteSheet = false
                                }) {
                                    Text("Track")
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))
                Text("Kayanga Buildings (OSM A* Navigation)", style = MaterialTheme.typography.titleLarge)
                KayangaDataset.buildings.forEach { bld ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onComputeRoute(bld)
                                val bGeo = Geodesy.enuToGeodetic(EnuCoord(bld.centerEastM, bld.centerNorthM, 0.0), KayangaDataset.KAYANGA_ORIGIN)
                                onFlyToPlace(bGeo, 17.0f, bld.name)
                                showMissionAndRouteSheet = false
                            }
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text(bld.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (bld.isEnterable) "Enterable • ${bld.category.name}" else "Visual structure only",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun MapToolIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    desc: String,
    tint: Color = Color.White,
    tag: String,
    onClick: () -> Unit
) {
    Surface(color = Color(0xD90B141B), shape = RoundedCornerShape(12.dp)) {
        IconButton(
            onClick = onClick,
            modifier = Modifier.minimumInteractiveComponentSize().testTag(tag)
        ) {
            Icon(icon, contentDescription = desc, tint = tint)
        }
    }
}

@Composable
private fun OpenWorldAnalogJoystick(
    isVehicle: Boolean,
    onMoveStep: (Double, Double) -> Unit,
    modifier: Modifier = Modifier
) {
    var knobOffset by remember { mutableStateOf(Offset.Zero) }
    val maxRadiusPx = 56f
    val accent = MaterialTheme.colorScheme.primary

    LaunchedEffect(knobOffset) {
        while (knobOffset.getDistance() > 8f) {
            val normX = (knobOffset.x / maxRadiusPx).coerceIn(-1f, 1f)
            val normY = (-knobOffset.y / maxRadiusPx).coerceIn(-1f, 1f)
            val baseStep = if (isVehicle) 14.0 else 9.0
            onMoveStep(normX * baseStep, normY * baseStep)
            delay(170L)
        }
    }

    Surface(
        color = Color(0xBB09131A),
        shape = CircleShape,
        modifier = modifier.size(132.dp)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragEnd = { knobOffset = Offset.Zero },
                        onDragCancel = { knobOffset = Offset.Zero },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val next = knobOffset + dragAmount
                            val dist = next.getDistance()
                            knobOffset = if (dist > maxRadiusPx) {
                                Offset(next.x / dist * maxRadiusPx, next.y / dist * maxRadiusPx)
                            } else {
                                next
                            }
                        }
                    )
                }
        ) {
            val center = Offset(size.width / 2f, size.height / 2f)
            drawCircle(color = Color(0x44CBD5E1), radius = size.minDimension * 0.44f, center = center, style = Stroke(2f))
            drawCircle(color = Color(0x22FFFFFF), radius = size.minDimension * 0.22f, center = center)
            drawCircle(color = accent.copy(alpha = 0.92f), radius = 24f, center = center + knobOffset)
            drawCircle(color = Color.White, radius = 24f, center = center + knobOffset, style = Stroke(2.2f))
        }
    }
}
