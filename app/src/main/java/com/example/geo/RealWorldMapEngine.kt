package com.example.geo

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Collections
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sinh
import kotlin.math.tan

enum class TravelMode(val label: String) {
    ON_FOOT("Foot"),
    VEHICLE("Car"),
    AIRCRAFT("Plane")
}

data class GlobalNpc(
    val id: String,
    val name: String,
    val position: GeodeticCoord,
    val homeCoord: GeodeticCoord,
    val headingDeg: Double,
    val speedMps: Double
)

object GlobalPlayTestSpawner {
    private val nextId = AtomicLong(1L)

    fun spawnVehiclesAround(center: GeodeticCoord): List<WorldVehicle> =
        listOf(
            createVehicle(center, "Explorer SUV", "PICKUP_CAR", 18.0, 0.0, 22.0),
            createVehicle(center, "City Motorbike", "BODA_BODA", 25.0, 2.2, 8.0)
        )

    fun spawnNpcsAround(center: GeodeticCoord, count: Int = 6): List<GlobalNpc> =
        (0 until count.coerceIn(1, 24)).map { index ->
            val angle = index * (360.0 / count.coerceIn(1, 24))
            val distance = 10.0 + (index % 3) * 5.0
            val position = Geodesy.enuToGeodetic(
                EnuCoord(
                    eastMeters = kotlin.math.cos(Math.toRadians(angle)) * distance,
                    northMeters = kotlin.math.sin(Math.toRadians(angle)) * distance,
                    upMeters = 0.0
                ),
                center
            )
            GlobalNpc(
                id = "world_npc_${nextId.getAndIncrement()}",
                name = listOf("Asha", "Musa", "Nia", "Juma", "Zuri", "Kito")[index % 6],
                position = position,
                homeCoord = center,
                headingDeg = (angle + 90.0) % 360.0,
                speedMps = 0.8 + (index % 4) * 0.2
            )
        }

    fun stepNpcs(npcs: List<GlobalNpc>, seconds: Double): List<GlobalNpc> {
        val dt = seconds.coerceIn(0.0, 2.0)
        return npcs.mapIndexed { index, npc ->
            val distanceFromHome = Geodesy.haversineMeters(npc.position, npc.homeCoord)
            val heading = if (distanceFromHome > 45.0) {
                val offset = Geodesy.geodeticToEnu(npc.position, npc.homeCoord)
                (Math.toDegrees(kotlin.math.atan2(-offset.eastMeters, -offset.northMeters)) + 360.0) % 360.0
            } else {
                val turn = when (index % 3) {
                    0 -> 9.0
                    1 -> -6.0
                    else -> 3.0
                }
                (npc.headingDeg + turn * dt + 360.0) % 360.0
            }
            val radians = Math.toRadians(heading)
            val moved = Geodesy.enuToGeodetic(
                EnuCoord(
                    eastMeters = kotlin.math.sin(radians) * npc.speedMps * dt,
                    northMeters = kotlin.math.cos(radians) * npc.speedMps * dt,
                    upMeters = 0.0
                ),
                npc.position
            )
            npc.copy(position = moved, headingDeg = heading)
        }

    private fun createVehicle(
        center: GeodeticCoord,
        label: String,
        kind: String,
        distanceM: Double,
        headingDeg: Double,
        maxSpeedMps: Double
    ): WorldVehicle {
        val radians = Math.toRadians(headingDeg)
        val position = Geodesy.enuToGeodetic(
            EnuCoord(
                eastMeters = kotlin.math.sin(radians) * distanceM,
                northMeters = kotlin.math.cos(radians) * distanceM,
                upMeters = 0.0
            ),
            center
        )
        return WorldVehicle(
            id = "world_vehicle_${nextId.getAndIncrement()}",
            label = label,
            kind = kind,
            eastM = 0.0,
            northM = 0.0,
            headingDeg = headingDeg,
            fuelPercent = 100,
            maxSpeedMps = maxSpeedMps,
            ownerId = "world_test",
            worldCoord = position
        )
    }
}

enum class RealMapLayer(val label: String, val attribution: String) {
    OSM_STREET("Street Map", "© OpenStreetMap contributors"),
    SATELLITE("Satellite", "© Esri World Imagery • OpenStreetMap"),
    TOPO("Topographic", "© OpenTopoMap • SRTM • OSM")
}

data class OsmDynamicBuilding(
    val id: String,
    val name: String,
    val category: BuildingCategory,
    val coord: GeodeticCoord,
    val halfWidthM: Double,
    val halfDepthM: Double,
    val heightMeters: Double
)

data class OpenWorldMission(
    val id: String,
    val title: String,
    val description: String,
    val targetName: String,
    val targetCoord: GeodeticCoord,
    val rewardTzs: Long,
    val rewardXp: Int,
    val completed: Boolean = false
)

/**
 * Milestone §16 / §7.2: Controllable aircraft moving through real WGS84 geographic coordinates.
 */
data class AircraftState(
    val isActive: Boolean = false,
    val callsign: String = "KAG-01 Cessna 172",
    val position: GeodeticCoord = KayangaDataset.KAYANGA_ORIGIN.copy(elevationMeters = 2050.0),
    val headingDeg: Double = 90.0,
    val airspeedMps: Double = 58.0, // ~209 km/h cruise
    val verticalSpeedMps: Double = 0.0,
    val flightPath: List<GeodeticCoord> = emptyList(),
    val bankAngleDeg: Double = 0.0,
    val distanceKm: Double = 0.0,
    val groundElevationMeters: Double? = null
) {
    fun stepFlight(seconds: Double, windSpeedKmh: Double = 8.0, windDirDeg: Double = 110.0): AircraftState {
        if (!isActive) return this
        val hdgRad = Math.toRadians(headingDeg)
        val windRad = Math.toRadians(windDirDeg)
        val windMps = windSpeedKmh / 3.6
        val dEast = (kotlin.math.sin(hdgRad) * airspeedMps + kotlin.math.sin(windRad) * windMps * 0.2) * seconds
        val dNorth = (kotlin.math.cos(hdgRad) * airspeedMps + kotlin.math.cos(windRad) * windMps * 0.2) * seconds
        val nextGeo = Geodesy.enuToGeodetic(EnuCoord(dEast, dNorth, 0.0), position)
        val groundElev = groundElevationMeters ?: KayangaDataset.sampleElevationMeters(position)
        val nextAlt = (position.elevationMeters + verticalSpeedMps * seconds)
            .coerceIn(groundElev + 35.0, 12_500.0)
        val finalPos = nextGeo.copy(
            latitude = nextGeo.latitude.coerceIn(-84.0, 84.0),
            elevationMeters = nextAlt
        )
        return copy(
            position = finalPos,
            flightPath = (flightPath + finalPos).takeLast(90),
            bankAngleDeg = bankAngleDeg * (1.0 - (seconds.coerceAtLeast(0.0) * 0.7).coerceIn(0.0, 1.0)),
            distanceKm = distanceKm + Geodesy.haversineMeters(position, finalPos) / 1000.0
        )
    }

    fun groundAglMeters(): Double =
        (position.elevationMeters - (groundElevationMeters ?: KayangaDataset.sampleElevationMeters(position))).coerceAtLeast(0.0)
}

object WebMercator {
    fun latToFractionalTileY(lat: Double, zoom: Int): Double {
        val clamped = lat.coerceIn(-85.05112878, 85.05112878)
        val latRad = clamped * PI / 180.0
        val n = (1 shl zoom).toDouble()
        return (1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n
    }

    fun lonToFractionalTileX(lon: Double, zoom: Int): Double {
        val n = (1 shl zoom).toDouble()
        return (lon + 180.0) / 360.0 * n
    }

    fun fractionalTileToLatLon(tileX: Double, tileY: Double, zoom: Int): GeodeticCoord {
        val n = (1 shl zoom).toDouble()
        val lon = tileX / n * 360.0 - 180.0
        val latRad = atan(sinh(PI * (1.0 - 2.0 * tileY / n)))
        val lat = (latRad * 180.0 / PI).coerceIn(-85.0511, 85.0511)
        return GeodeticCoord(lat, lon.coerceIn(-180.0, 180.0), 0.0)
    }

    fun metersPerPixelAtLat(lat: Double, zoom: Double): Double {
        val latRad = (lat.coerceIn(-85.0, 85.0)) * PI / 180.0
        return 156543.03392 * cos(latRad) / 2.0.pow(zoom)
    }
}

/**
 * Fetches and caches real OpenStreetMap / Esri Satellite / OpenTopoMap Slippy tiles with LRU + disk cache.
 */
class MapTileCache(context: Context? = null) {
    private val cacheDir: File? = context?.cacheDir?.let { File(it, "osm_tiles").apply { mkdirs() } }
    private val memoryCache = object : LruCache<String, ImageBitmap>(110) {}
    private val inFlight = Collections.synchronizedSet(mutableSetOf<String>())
    private val failedRecently = Collections.synchronizedSet(mutableSetOf<String>())

    private val _tileUpdates = MutableStateFlow(0)
    val tileUpdates: StateFlow<Int> = _tileUpdates.asStateFlow()

    fun getOrRequestTile(
        layer: RealMapLayer,
        zoom: Int,
        x: Int,
        y: Int,
        scope: CoroutineScope
    ): ImageBitmap? {
        val maxIdx = (1 shl zoom) - 1
        if (zoom !in 1..18 || y < 0 || y > maxIdx) return null
        val wrappedX = ((x % (1 shl zoom)) + (1 shl zoom)) % (1 shl zoom)
        val key = "${layer.name}_${zoom}_${wrappedX}_${y}"
        memoryCache.get(key)?.let { return it }

        if (key in failedRecently || !inFlight.add(key)) {
            return null
        }

        scope.launch(Dispatchers.IO) {
            try {
                val file = cacheDir?.let { File(it, "$key.png") }
                val bytes = if (file != null && file.exists() && file.length() > 100L) {
                    file.readBytes()
                } else {
                    val urlStr = when (layer) {
                        RealMapLayer.OSM_STREET -> "https://tile.openstreetmap.org/$zoom/$wrappedX/$y.png"
                        RealMapLayer.SATELLITE -> "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/$zoom/$y/$wrappedX"
                        RealMapLayer.TOPO -> "https://tile.opentopomap.org/$zoom/$wrappedX/$y.png"
                    }
                    val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 5000
                        readTimeout = 6000
                        setRequestProperty("User-Agent", "ProjectEarthOpenWorld/1.0 (Android Compose)")
                    }
                    val code = conn.responseCode
                    if (code in 200..299) {
                        val downloaded = conn.inputStream.use { it.readBytes() }
                        if (downloaded.size > 100 && file != null) {
                            runCatching { file.writeBytes(downloaded) }
                        }
                        downloaded
                    } else {
                        null
                    }
                }
                if (bytes != null) {
                    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    if (bmp != null) {
                        memoryCache.put(key, bmp.asImageBitmap())
                        _tileUpdates.value = _tileUpdates.value + 1
                    } else {
                        failedRecently.add(key)
                    }
                } else {
                    failedRecently.add(key)
                }
            } catch (_: Exception) {
                failedRecently.add(key)
            } finally {
                inFlight.remove(key)
            }
        }
        return null
    }
}

object RealWorldApi {
    private const val UA = "ProjectEarthOpenWorld/1.0 (Android Simulation)"

    suspend fun searchGlobalPlaces(query: String): List<GazetteerPlace> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext emptyList()
        return@withContext try {
            val encoded = URLEncoder.encode(trimmed, "UTF-8")
            val url = URL("https://nominatim.openstreetmap.org/search?format=jsonv2&limit=6&q=$encoded")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 6000
                setRequestProperty("User-Agent", UA)
            }
            if (conn.responseCode !in 200..299) return@withContext emptyList()
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val arr = JSONArray(body)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val lat = obj.optString("lat").toDoubleOrNull() ?: return@mapNotNull null
                val lon = obj.optString("lon").toDoubleOrNull() ?: return@mapNotNull null
                val disp = obj.optString("display_name", "Unknown Place")
                val shortName = disp.split(",").take(2).joinToString(", ").trim()
                val placeType = obj.optString("type", "place")
                val defaultZoom = when (placeType) {
                    "country" -> 5.5f
                    "state", "region", "administrative" -> 9.0f
                    "city", "town" -> 14.5f
                    else -> 16.5f
                }
                GazetteerPlace(
                    id = "osm_${obj.optLong("place_id", i.toLong())}",
                    name = shortName,
                    country = disp.split(",").lastOrNull()?.trim() ?: "Earth",
                    region = placeType.replaceFirstChar { it.uppercase() },
                    coord = GeodeticCoord(lat, lon, 150.0),
                    supportedForPlay = true,
                    defaultZoom = defaultZoom,
                    summary = disp
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun fetchNearbyOsmBuildings(center: GeodeticCoord): List<OsmDynamicBuilding> = withContext(Dispatchers.IO) {
        return@withContext try {
            val query = "[out:json][timeout:8];(node[\"name\"](around:450,${center.latitude},${center.longitude});way[\"building\"](around:450,${center.latitude},${center.longitude}););out center 45;"
            val encoded = URLEncoder.encode(query, "UTF-8")
            val url = URL("https://overpass-api.de/api/interpreter?data=$encoded")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 6500
                setRequestProperty("User-Agent", UA)
            }
            if (conn.responseCode !in 200..299) return@withContext emptyList()
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val elements = JSONObject(body).optJSONArray("elements") ?: return@withContext emptyList()
            (0 until elements.length()).mapNotNull { idx ->
                val el = elements.optJSONObject(idx) ?: return@mapNotNull null
                val tags = el.optJSONObject("tags") ?: return@mapNotNull null
                val isBuilding = el.optString("type") == "way" && tags.has("building")
                val name = tags.optString("name").takeIf { it.isNotBlank() }
                    ?: if (isBuilding) tags.optString("building", "Building").replaceFirstChar { it.uppercase() }
                    else return@mapNotNull null
                val position = el.optJSONObject("center") ?: el
                val lat = position.optDouble("lat", Double.NaN)
                val lon = position.optDouble("lon", Double.NaN)
                if (lat.isNaN() || lon.isNaN()) return@mapNotNull null
                val amenity = tags.optString("amenity", tags.optString("shop", ""))
                val cat = when {
                    amenity.contains("hospital") || amenity.contains("clinic") || amenity.contains("pharmacy") -> BuildingCategory.CLINIC
                    amenity.contains("school") || amenity.contains("university") -> BuildingCategory.SCHOOL
                    amenity.contains("police") -> BuildingCategory.POLICE_STATION
                    amenity.contains("court") -> BuildingCategory.COURT
                    amenity.contains("market") -> BuildingCategory.MARKET
                    amenity.contains("bank") || amenity.contains("office") -> BuildingCategory.OFFICE
                    isBuilding -> BuildingCategory.HOME
                    else -> BuildingCategory.SHOP
                }
                val heightTag = tags.optString("height").filter { it.isDigit() || it == '.' }.toDoubleOrNull()
                val levels = tags.optString("building:levels").toDoubleOrNull()
                val width = tags.optString("building:width").toDoubleOrNull()
                val depth = tags.optString("building:depth").toDoubleOrNull()
                OsmDynamicBuilding(
                    id = "osm_${el.optString("type", "node")}_${el.optLong("id", idx.toLong())}",
                    name = name,
                    category = cat,
                    coord = GeodeticCoord(lat, lon, center.elevationMeters),
                    halfWidthM = ((width ?: 12.0) / 2.0).coerceIn(2.0, 40.0),
                    halfDepthM = ((depth ?: 10.0) / 2.0).coerceIn(2.0, 40.0),
                    heightMeters = (heightTag ?: levels?.times(3.0) ?: if (isBuilding) 6.0 else 6.0).coerceIn(3.0, 120.0)
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}

object OpenWorldMissionCatalog {
    fun defaultKayangaMissions(): List<OpenWorldMission> = listOf(
        OpenWorldMission(
            id = "mis_coffee_delivery",
            title = "Market Espresso Run",
            description = "Pick up Kagera coffee at Soko Kuu and deliver it across town to Nyakahanga Clinic.",
            targetName = "Nyakahanga Community Clinic",
            targetCoord = Geodesy.enuToGeodetic(EnuCoord(-112.0, 74.0, 0.0), KayangaDataset.KAYANGA_ORIGIN),
            rewardTzs = 15_000L,
            rewardXp = 120
        ),
        OpenWorldMission(
            id = "mis_boda_dispatch",
            title = "B182 Highway Rider",
            description = "Reach Karagwe Primary Court via B182 Highway (use Boda-Boda TXZ-402 for 3.4x speed!).",
            targetName = "Karagwe Primary Court (Sim)",
            targetCoord = Geodesy.enuToGeodetic(EnuCoord(102.0, -38.0, 0.0), KayangaDataset.KAYANGA_ORIGIN),
            rewardTzs = 12_500L,
            rewardXp = 100
        ),
        OpenWorldMission(
            id = "mis_coop_audit",
            title = "District Commerce Check",
            description = "Visit the Karagwe Cooperative Bank & Jobs Office to inspect KageraPay settlement.",
            targetName = "Karagwe Cooperative Bank & Jobs Office",
            targetCoord = Geodesy.enuToGeodetic(EnuCoord(-18.0, -42.0, 0.0), KayangaDataset.KAYANGA_ORIGIN),
            rewardTzs = 10_000L,
            rewardXp = 85
        )
    )
}
