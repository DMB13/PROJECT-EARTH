package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.example.character.CharacterAppearance
import com.example.character.CharacterCatalog
import com.example.character.LightingPreset
import com.example.character.PlayerCharacter
import com.example.core.PerformanceProfile
import com.example.geo.AircraftState
import com.example.geo.BuildingCategory
import com.example.geo.EnuCoord
import com.example.geo.Geodesy
import com.example.geo.GeodeticCoord
import com.example.geo.GlobalNpc
import com.example.geo.KayangaDataset
import com.example.geo.MapTileCache
import com.example.geo.OpenWorldMission
import com.example.geo.OsmDynamicBuilding
import com.example.geo.RealMapLayer
import com.example.geo.RoadNode
import com.example.geo.WebMercator
import com.example.geo.WorldVehicle
import com.example.simulation.ResidentAgent
import com.example.simulation.WeatherCondition
import com.example.simulation.WeatherState
import com.example.simulation.WorldClockState
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun EarthSimulationCanvas(
    cameraCoord: GeodeticCoord,
    cameraZoom: Float,
    mapLayer: RealMapLayer,
    player: PlayerCharacter?,
    residents: List<ResidentAgent>,
    vehicles: List<WorldVehicle>,
    globalNpcs: List<GlobalNpc> = emptyList(),
    osmBuildings: List<OsmDynamicBuilding>,
    activeRoute: List<RoadNode>,
    activeMission: OpenWorldMission?,
    walkPathHistory: List<GeodeticCoord>,
    clock: WorldClockState,
    weather: WeatherState,
    performanceProfile: PerformanceProfile,
    isFirstPerson: Boolean,
    selectedCoord: GeodeticCoord?,
    aircraft: AircraftState = AircraftState(),
    isJumping: Boolean = false,
    onPanDelta: (Double, Double) -> Unit,
    onZoomDelta: (Float) -> Unit,
    onTapCoordinate: (GeodeticCoord) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tileCache = remember(context) { MapTileCache(context.applicationContext) }
    val tileRevision by tileCache.tileUpdates.collectAsState()

    val sunFactor = ((clock.sunElevationFactor() + 1.0) / 2.0).toFloat().coerceIn(0.22f, 1.0f)
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary

    val tileIntZoom = floor(cameraZoom).toInt().coerceIn(2, 18)
    val tileSizePx = (384f * 2f.pow(cameraZoom - tileIntZoom)).coerceIn(192f, 768f)

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(cameraZoom, cameraCoord.latitude) {
                detectTransformGestures { _, pan, zoom, _ ->
                    if (zoom != 1f) {
                        val zoomStep = (kotlin.math.ln(zoom.toDouble()) / kotlin.math.ln(2.0)).toFloat()
                        if (kotlin.math.abs(zoomStep) > 0.01f) {
                            onZoomDelta(zoomStep)
                        }
                    }
                    if (pan != Offset.Zero) {
                        val mPerPx = WebMercator.metersPerPixelAtLat(cameraCoord.latitude, tileIntZoom.toDouble()) * (256.0 / tileSizePx)
                        onPanDelta(-pan.x * mPerPx, pan.y * mPerPx)
                    }
                }
            }
            .pointerInput(cameraCoord, cameraZoom) {
                detectTapGestures { offset ->
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val camTx = WebMercator.lonToFractionalTileX(cameraCoord.longitude, tileIntZoom)
                    val camTy = WebMercator.latToFractionalTileY(cameraCoord.latitude, tileIntZoom)
                    val tx = camTx + (offset.x - cx) / tileSizePx
                    val ty = camTy + (offset.y - cy) / tileSizePx
                    val tapped = WebMercator.fractionalTileToLatLon(tx, ty, tileIntZoom)
                    onTapCoordinate(tapped)
                }
            }
    ) {
        // Trigger recomposition on tile download completion
        @Suppress("UNUSED_EXPRESSION")
        tileRevision

        // Deep oceanic / cartographic backdrop behind loading tiles
        drawRect(
            brush = Brush.verticalGradient(
                if (mapLayer == RealMapLayer.SATELLITE) listOf(Color(0xFF071A26), Color(0xFF040F18))
                else listOf(Color(0xFF102A3A), Color(0xFF0B1C28))
            )
        )

        val cx = size.width / 2f
        val cy = size.height / 2f
        val camTx = WebMercator.lonToFractionalTileX(cameraCoord.longitude, tileIntZoom)
        val camTy = WebMercator.latToFractionalTileY(cameraCoord.latitude, tileIntZoom)

        // 1. Render real OpenStreetMap / Satellite / Topo Slippy Tiles
        val minTx = floor(camTx - cx / tileSizePx).toInt()
        val maxTx = ceil(camTx + cx / tileSizePx).toInt()
        val maxIdx = (1 shl tileIntZoom) - 1
        val minTy = floor(camTy - cy / tileSizePx).toInt().coerceIn(0, maxIdx)
        val maxTy = ceil(camTy + cy / tileSizePx).toInt().coerceIn(0, maxIdx)

        for (tx in minTx..maxTx) {
            for (ty in minTy..maxTy) {
                val left = (cx + (tx - camTx) * tileSizePx).roundToInt()
                val top = (cy + (ty - camTy) * tileSizePx).roundToInt()
                val right = (cx + (tx + 1 - camTx) * tileSizePx).roundToInt()
                val bottom = (cy + (ty + 1 - camTy) * tileSizePx).roundToInt()
                val wPx = (right - left).coerceAtLeast(1)
                val hPx = (bottom - top).coerceAtLeast(1)

                val bmp = tileCache.getOrRequestTile(mapLayer, tileIntZoom, tx, ty, scope)
                if (bmp != null) {
                    drawImage(
                        image = bmp,
                        dstOffset = IntOffset(left, top),
                        dstSize = IntSize(wPx, hPx)
                    )
                } else {
                    // Subtle grid cell placeholder while network tile downloads
                    drawRect(
                        color = Color(0x2238BDF8),
                        topLeft = Offset(left.toFloat(), top.toFloat()),
                        size = Size(wPx.toFloat(), hPx.toFloat()),
                        style = Stroke(width = 1f)
                    )
                }
            }
        }

        // Helper mapping WGS84 GeodeticCoord -> Screen Offset locked pixel-for-pixel to tiles
        fun geoToScreen(coord: GeodeticCoord): Offset {
            val tx = WebMercator.lonToFractionalTileX(coord.longitude, tileIntZoom)
            val ty = WebMercator.latToFractionalTileY(coord.latitude, tileIntZoom)
            return Offset(
                cx + ((tx - camTx) * tileSizePx).toFloat(),
                cy + ((ty - camTy) * tileSizePx).toFloat()
            )
        }

        fun enuToScreen(eastM: Double, northM: Double): Offset =
            geoToScreen(Geodesy.enuToGeodetic(EnuCoord(eastM, northM, 0.0), KayangaDataset.KAYANGA_ORIGIN))

        val pxPerM = (tileSizePx / (256.0 * WebMercator.metersPerPixelAtLat(cameraCoord.latitude, tileIntZoom.toDouble()))).toFloat()

        // 2. Global Gazetteer Beacons when zoomed out (< z12)
        if (cameraZoom < 12.5f) {
            KayangaDataset.gazetteerPlaces.forEach { place ->
                val p = geoToScreen(place.coord)
                if (p.x in -40f..size.width + 40f && p.y in -40f..size.height + 40f) {
                    drawCircle(color = primaryColor.copy(alpha = 0.28f), radius = 16f, center = p)
                    drawCircle(color = primaryColor, radius = 7f, center = p)
                    drawCircle(color = Color.White, radius = 7f, center = p, style = Stroke(width = 2f))
                }
            }
        }

        // 3. Kayanga Simulation Overlay (when looking near Kayanga at neighbourhood/street zoom)
        val distToKayanga = Geodesy.haversineMeters(cameraCoord, KayangaDataset.KAYANGA_ORIGIN)
        if (cameraZoom >= 12.2f && distToKayanga < 5000.0) {
            // Landuse highlight rings
            KayangaDataset.landuseZones.forEach { zone ->
                val center = enuToScreen(zone.centerEastM, zone.centerNorthM)
                val zColor = when (zone.kind) {
                    "FARM" -> Color(0x302FA86E)
                    "WATER" -> Color(0x350EA5E9)
                    "PLAZA" -> Color(0x30D97706)
                    else -> Color(0x28166534)
                }
                drawCircle(color = zColor, radius = (zone.radiusM * pxPerM).toFloat().coerceAtLeast(8f), center = center)
            }

            // OSM Road Graph
            KayangaDataset.roadSegments.forEach { seg ->
                val a = KayangaDataset.roadNodes.firstOrNull { it.id == seg.fromNodeId } ?: return@forEach
                val b = KayangaDataset.roadNodes.firstOrNull { it.id == seg.toNodeId } ?: return@forEach
                val p1 = enuToScreen(a.eastM, a.northM)
                val p2 = enuToScreen(b.eastM, b.northM)
                drawLine(
                    color = Color(0xAA1E293B),
                    start = p1,
                    end = p2,
                    strokeWidth = (seg.roadClass.widthM * pxPerM).coerceIn(3f, 22f)
                )
                drawLine(
                    color = Color(0xCCFACC15).copy(alpha = 0.45f),
                    start = p1,
                    end = p2,
                    strokeWidth = 1.5f
                )
            }

            // A* Active GPS Route
            if (activeRoute.size >= 2) {
                for (i in 0 until activeRoute.size - 1) {
                    drawLine(
                        color = Color(0xFFFACC15),
                        start = enuToScreen(activeRoute[i].eastM, activeRoute[i].northM),
                        end = enuToScreen(activeRoute[i + 1].eastM, activeRoute[i + 1].northM),
                        strokeWidth = 6f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 10f), 0f)
                    )
                }
            }

            // 2.5D Extruded Kayanga Buildings (Enterable vs Visual-Only)
            if (cameraZoom >= 14.0f) {
                KayangaDataset.buildings.forEach { bld ->
                    val tl = enuToScreen(bld.centerEastM - bld.halfWidthM, bld.centerNorthM + bld.halfDepthM)
                    val w = (bld.halfWidthM * 2.0 * pxPerM).toFloat().coerceAtLeast(8f)
                    val h = (bld.halfDepthM * 2.0 * pxPerM).toFloat().coerceAtLeast(8f)
                    val extrude = (bld.heightMeters * 0.65 * pxPerM).toFloat().coerceIn(3f, 26f)

                    val baseColor = when {
                        !bld.isEnterable -> Color(0xFF475569)
                        bld.category == BuildingCategory.POLICE_STATION -> Color(0xFF2563EB)
                        bld.category == BuildingCategory.COURT -> Color(0xFF7C3AED)
                        bld.category == BuildingCategory.CLINIC -> Color(0xFFDC2626)
                        bld.category == BuildingCategory.MARKET -> primaryColor
                        bld.category == BuildingCategory.HOME -> secondaryColor
                        else -> Color(0xFFD97706)
                    }
                    drawRoundRect(
                        color = Color(0x55000000),
                        topLeft = Offset(tl.x + 4f, tl.y + 4f),
                        size = Size(w, h),
                        cornerRadius = CornerRadius(4f, 4f)
                    )
                    drawRoundRect(
                        color = baseColor.copy(alpha = 0.85f),
                        topLeft = tl,
                        size = Size(w, h),
                        cornerRadius = CornerRadius(4f, 4f)
                    )
                    drawRoundRect(
                        color = baseColor,
                        topLeft = Offset(tl.x - extrude * 0.25f, tl.y - extrude * 0.45f),
                        size = Size(w, h),
                        cornerRadius = CornerRadius(4f, 4f)
                    )
                    drawRoundRect(
                        color = if (bld.isEnterable) Color.White.copy(alpha = 0.85f) else Color(0xFF94A3B8),
                        topLeft = Offset(tl.x - extrude * 0.25f, tl.y - extrude * 0.45f),
                        size = Size(w, h),
                        cornerRadius = CornerRadius(4f, 4f),
                        style = Stroke(width = if (bld.isEnterable) 2.2f else 1.2f)
                    )
                }

                // Autonomous AI Residents
                residents.forEach { res ->
                    val pos = enuToScreen(res.eastM, res.northM)
                    drawCircle(color = Color(0xFF06B6D4), radius = 7.5f, center = pos)
                    drawCircle(color = Color.White, radius = 7.5f, center = pos, style = Stroke(width = 2f))
                }
            }
        }

        if (cameraZoom >= 12.2f) {
            vehicles.forEach { veh ->
                val pos = geoToScreen(veh.resolvedPosition())
                rotate(degrees = veh.headingDeg.toFloat(), pivot = pos) {
                    drawRoundRect(
                        color = if (veh.kind == "BODA_BODA") Color(0xFF38BDF8) else Color(0xFFF59E0B),
                        topLeft = Offset(pos.x - 10f, pos.y - 6f),
                        size = Size(20f, 12f),
                        cornerRadius = CornerRadius(4f, 4f)
                    )
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(pos.x - 10f, pos.y - 6f),
                        size = Size(20f, 12f),
                        cornerRadius = CornerRadius(4f, 4f),
                        style = Stroke(width = 1.6f)
                    )
                }
            }
            globalNpcs.forEach { npc ->
                val pos = geoToScreen(npc.position)
                drawCircle(color = Color(0xFF22C55E), radius = 8f, center = pos)
                drawCircle(color = Color.White, radius = 8f, center = pos, style = Stroke(width = 2f))
                val heading = Math.toRadians(npc.headingDeg)
                drawLine(
                    color = Color(0xFF064E3B),
                    start = pos,
                    end = Offset(
                        pos.x + kotlin.math.sin(heading).toFloat() * 12f,
                        pos.y - kotlin.math.cos(heading).toFloat() * 12f
                    ),
                    strokeWidth = 2f
                )
            }
        }

        // 4. Dynamic Real-World OSM Landmarks anywhere on Earth
        if (cameraZoom >= 13.5f && osmBuildings.isNotEmpty() && distToKayanga >= 1000.0) {
            osmBuildings.forEach { bld ->
                val p = geoToScreen(bld.coord)
                val w = (bld.halfWidthM * 2.0 * pxPerM).toFloat().coerceIn(10f, 42f)
                val h = (bld.halfDepthM * 2.0 * pxPerM).toFloat().coerceIn(10f, 42f)
                drawRoundRect(
                    color = secondaryColor.copy(alpha = 0.82f),
                    topLeft = Offset(p.x - w / 2f, p.y - h / 2f),
                    size = Size(w, h),
                    cornerRadius = CornerRadius(4f, 4f)
                )
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(p.x - w / 2f, p.y - h / 2f),
                    size = Size(w, h),
                    cornerRadius = CornerRadius(4f, 4f),
                    style = Stroke(width = 1.6f)
                )
            }
        }

        // 5. Player GPS Walk Path Trail
        if (walkPathHistory.size >= 2 && cameraZoom >= 13.0f) {
            for (i in 0 until walkPathHistory.size - 1) {
                drawLine(
                    color = primaryColor.copy(alpha = 0.65f),
                    start = geoToScreen(walkPathHistory[i]),
                    end = geoToScreen(walkPathHistory[i + 1]),
                    strokeWidth = 3.5f
                )
            }
        }

        // 6. Active Mission GPS Beacon
        if (activeMission != null && !activeMission.completed) {
            val mPos = geoToScreen(activeMission.targetCoord)
            drawCircle(color = Color(0x44FACC15), radius = 24f, center = mPos)
            drawCircle(color = Color(0xFFFACC15), radius = 10f, center = mPos)
            drawCircle(color = Color(0xFF0F172A), radius = 10f, center = mPos, style = Stroke(width = 2.5f))
        }

        // 7. Player Open-World Avatar Marker OR Airborne Aircraft over WGS84
        if (aircraft.isActive) {
            if (aircraft.flightPath.size >= 2) {
                for (i in 0 until aircraft.flightPath.size - 1) {
                    drawLine(
                        color = Color(0xCC38BDF8),
                        start = geoToScreen(aircraft.flightPath[i]),
                        end = geoToScreen(aircraft.flightPath[i + 1]),
                        strokeWidth = 3.5f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                    )
                }
            }
            val aPos = geoToScreen(aircraft.position)
            val shadowPos = Offset(aPos.x + 18f, aPos.y + 22f)
            drawCircle(color = Color(0x55000000), radius = 12f, center = shadowPos)

            val hdgRad = Math.toRadians(aircraft.headingDeg)
            val noseVec = Offset(
                (sin(hdgRad) * 54.0).toFloat(),
                (-cos(hdgRad) * 54.0).toFloat()
            )
            drawLine(
                color = Color(0xAA38BDF8),
                start = aPos,
                end = aPos + noseVec,
                strokeWidth = 2.5f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
            )
            rotate(degrees = aircraft.headingDeg.toFloat(), pivot = aPos) {
                val wingTilt = (aircraft.bankAngleDeg / 35.0).toFloat().coerceIn(-1f, 1f) * 5f
                val planePath = Path().apply {
                    moveTo(aPos.x, aPos.y - 18f)
                    lineTo(aPos.x + 4f, aPos.y - 5f)
                    lineTo(aPos.x + 18f, aPos.y + 2f - wingTilt)
                    lineTo(aPos.x + 18f, aPos.y + 6f - wingTilt)
                    lineTo(aPos.x + 4f, aPos.y + 4f)
                    lineTo(aPos.x + 3f, aPos.y + 13f)
                    lineTo(aPos.x + 8f, aPos.y + 17f)
                    lineTo(aPos.x - 8f, aPos.y + 17f)
                    lineTo(aPos.x - 3f, aPos.y + 13f)
                    lineTo(aPos.x - 4f, aPos.y + 4f)
                    lineTo(aPos.x - 18f, aPos.y + 6f + wingTilt)
                    lineTo(aPos.x - 18f, aPos.y + 2f + wingTilt)
                    lineTo(aPos.x - 4f, aPos.y - 5f)
                    close()
                }
                drawPath(path = planePath, color = Color(0xFFFACC15))
                drawPath(path = planePath, color = Color(0xFF0F172A), style = Stroke(width = 2f))
            }
        } else if (player != null) {
            val pPos = geoToScreen(player.position)
            if (isJumping) {
                drawCircle(color = Color(0xAA38BDF8), radius = 26f, center = pPos, style = Stroke(width = 3f))
            }
            val markerCenter = if (isJumping) Offset(pPos.x, pPos.y - 7f) else pPos
            drawCircle(color = primaryColor.copy(alpha = 0.34f), radius = 22f, center = markerCenter)
            drawCircle(color = primaryColor, radius = 10f, center = markerCenter)
            drawCircle(color = Color.White, radius = 10f, center = markerCenter, style = Stroke(width = 2.6f))
            if (isFirstPerson) {
                drawArc(
                    color = tertiaryColor.copy(alpha = 0.32f),
                    startAngle = -125f,
                    sweepAngle = 70f,
                    useCenter = true,
                    topLeft = Offset(markerCenter.x - 62f, markerCenter.y - 62f),
                    size = Size(124f, 124f)
                )
            }
        }

        // 8. Selected Map Pin Reticle
        if (selectedCoord != null) {
            val sPos = geoToScreen(selectedCoord)
            drawCircle(color = Color(0xFFFACC15), radius = 14f, center = sPos, style = Stroke(width = 2.8f))
            drawCircle(color = Color(0xFFFACC15), radius = 4f, center = sPos)
        }

        // 9. Diurnal Lighting Tint & Rain/Storm Weather FX
        if (sunFactor < 0.45f) {
            drawRect(color = Color(0x3D020617))
        }
        if (weather.condition == WeatherCondition.RAIN || weather.condition == WeatherCondition.STORM) {
            val count = performanceProfile.weatherParticles
            val streakLen = if (weather.condition == WeatherCondition.STORM) 28f else 16f
            val phase = (clock.epochMinutes % 17) * 19f
            for (i in 0 until count) {
                val x = ((i * 97f + phase) % size.width)
                val y = ((i * 61f + phase * 1.7f) % size.height)
                drawLine(
                    color = Color(0x7793C5FD),
                    start = Offset(x, y),
                    end = Offset(x - 6f, y + streakLen),
                    strokeWidth = 1.6f
                )
            }
        }
    }
}

@Composable
fun CharacterAvatarCanvas(
    appearance: CharacterAppearance,
    yawDeg: Float,
    closeUpFace: Boolean,
    lighting: LightingPreset,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val bgColors = when (lighting) {
            LightingPreset.DAYLIGHT -> listOf(Color(0xFF1A3A4F), Color(0xFF0E1B24))
            LightingPreset.DUSK -> listOf(Color(0xFF4A2535), Color(0xFF131320))
            LightingPreset.STUDIO -> listOf(Color(0xFF26323E), Color(0xFF111820))
        }
        drawRect(brush = Brush.verticalGradient(bgColors))

        val skinColor = Color(CharacterCatalog.skinTonePalette[appearance.skinToneIndex.coerceIn(0, 7)])
        val clothColor = when (appearance.clothingStyle) {
            "Kitenge" -> Color(0xFFE87A3D)
            "Kanga" -> Color(0xFF2FA86E)
            "Kanzu" -> Color(0xFFF8FAFC)
            "Formal" -> Color(0xFF334155)
            "Work" -> Color(0xFFB45309)
            "School Uniform" -> Color(0xFF2563EB)
            else -> Color(0xFF475569)
        }
        val buildWidthFactor = when (appearance.build) {
            "Slim" -> 0.85f
            "Broad" -> 1.22f
            "Athletic" -> 1.05f
            else -> 1.0f
        }
        val yawRad = Math.toRadians(yawDeg.toDouble())
        val yawOffset = (sin(yawRad) * 14f).toFloat()
        val heightScale = ((appearance.heightCm - 145) / 60f * 0.18f + 0.9f)
        val cx = size.width / 2f
        val scale = if (closeUpFace) 1.85f else 1.0f * heightScale
        val headY = if (closeUpFace) size.height * 0.52f else size.height * 0.28f
        val headRadius = 28f * scale

        if (!closeUpFace) {
            val torsoW = 68f * buildWidthFactor * scale
            val torsoH = 92f * scale
            drawRoundRect(
                color = clothColor,
                topLeft = Offset(cx - torsoW / 2f, headY + headRadius + 6f),
                size = Size(torsoW, torsoH),
                cornerRadius = CornerRadius(18f, 18f)
            )
            if (appearance.clothingStyle == "Kitenge" || appearance.clothingStyle == "Kanga") {
                drawLine(
                    color = Color(0xFFFACC15),
                    start = Offset(cx - torsoW / 2f + 6f, headY + headRadius + 30f),
                    end = Offset(cx + torsoW / 2f - 6f, headY + headRadius + 30f),
                    strokeWidth = 4f
                )
            }
            drawRoundRect(
                color = Color(0xFF1E293B),
                topLeft = Offset(cx - 24f * buildWidthFactor, headY + headRadius + torsoH - 4f),
                size = Size(20f * buildWidthFactor, 65f * scale),
                cornerRadius = CornerRadius(8f, 8f)
            )
            drawRoundRect(
                color = Color(0xFF1E293B),
                topLeft = Offset(cx + 4f * buildWidthFactor, headY + headRadius + torsoH - 4f),
                size = Size(20f * buildWidthFactor, 65f * scale),
                cornerRadius = CornerRadius(8f, 8f)
            )
        }

        drawRect(
            color = skinColor,
            topLeft = Offset(cx - 10f * scale, headY + headRadius - 4f),
            size = Size(20f * scale, 16f * scale)
        )
        drawCircle(
            color = skinColor,
            radius = headRadius,
            center = Offset(cx, headY)
        )

        val hairColor = Color(0xFF1B1410)
        when (appearance.hairStyle) {
            "Bald" -> Unit
            "Headwrap" -> {
                drawArc(
                    color = Color(0xFFE87A3D),
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = true,
                    topLeft = Offset(cx - headRadius * 1.08f, headY - headRadius * 1.15f),
                    size = Size(headRadius * 2.16f, headRadius * 1.5f)
                )
            }
            "Short Locs", "Braids", "Twists" -> {
                for (i in -3..3) {
                    val xOff = i * (headRadius * 0.28f) + yawOffset * 0.25f
                    drawLine(
                        color = hairColor,
                        start = Offset(cx + xOff, headY - headRadius * 0.95f),
                        end = Offset(cx + xOff * 1.15f, headY - headRadius * 0.1f),
                        strokeWidth = 5f * scale
                    )
                }
            }
            else -> {
                drawArc(
                    color = hairColor,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = true,
                    topLeft = Offset(cx - headRadius * 1.05f, headY - headRadius * 1.12f),
                    size = Size(headRadius * 2.1f, headRadius * 1.3f)
                )
            }
        }

        val frontVisible = cos(yawRad) > -0.35
        if (frontVisible) {
            val eyeY = headY - 4f * scale
            drawCircle(Color(0xFF0F172A), radius = 3.2f * scale, center = Offset(cx - 9f * scale + yawOffset, eyeY))
            drawCircle(Color(0xFF0F172A), radius = 3.2f * scale, center = Offset(cx + 9f * scale + yawOffset, eyeY))
            drawLine(
                color = Color(0xFF3E1F16),
                start = Offset(cx - 6f * scale + yawOffset, headY + 12f * scale),
                end = Offset(cx + 6f * scale + yawOffset, headY + 12f * scale),
                strokeWidth = 2.4f * scale
            )
            if (appearance.accessory == "Reading Glasses") {
                drawCircle(Color(0xFFE2E8F0), radius = 6.5f * scale, center = Offset(cx - 9f * scale + yawOffset, eyeY), style = Stroke(1.8f))
                drawCircle(Color(0xFFE2E8F0), radius = 6.5f * scale, center = Offset(cx + 9f * scale + yawOffset, eyeY), style = Stroke(1.8f))
            }
        }
    }
}
