package com.example.geo

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class GazetteerPlace(
    val id: String,
    val name: String,
    val country: String,
    val region: String,
    val coord: GeodeticCoord,
    val supportedForPlay: Boolean,
    val defaultZoom: Float,
    val summary: String
)

enum class BuildingCategory {
    HOME, SHOP, MARKET, CLINIC, SCHOOL, OFFICE, POLICE_STATION, COURT, PLACE_OF_WORSHIP, WAREHOUSE
}

data class WorldBuilding(
    val id: String,
    val name: String,
    val category: BuildingCategory,
    val centerEastM: Double,
    val centerNorthM: Double,
    val halfWidthM: Double,
    val halfDepthM: Double,
    val heightMeters: Double,
    val isEnterable: Boolean, // Hard Rule A4: visual geometry != simulation enterability
    val interiorTitle: String,
    val interactables: List<String>,
    val parcelId: String,
    val priceTzs: Long
) {
    fun containsEnu(east: Double, north: Double, marginM: Double = 1.0): Boolean =
        abs(east - centerEastM) <= (halfWidthM + marginM) &&
            abs(north - centerNorthM) <= (halfDepthM + marginM)
}

data class RoadNode(
    val id: String,
    val eastM: Double,
    val northM: Double
)

enum class RoadClass(val widthM: Float, val speedMultiplier: Double) {
    PRIMARY(8.5f, 1.0),
    SECONDARY(6.5f, 0.85),
    RESIDENTIAL(4.8f, 0.7),
    FOOTWAY(2.2f, 0.45)
}

data class RoadSegment(
    val id: String,
    val name: String,
    val roadClass: RoadClass,
    val fromNodeId: String,
    val toNodeId: String
)

data class LanduseZone(
    val id: String,
    val label: String,
    val kind: String, // FARM, PLAZA, WATER, FOREST
    val centerEastM: Double,
    val centerNorthM: Double,
    val radiusM: Double
)

data class WorldVehicle(
    val id: String,
    val label: String,
    val kind: String, // BODA_BODA, PICKUP_CAR
    val eastM: Double,
    val northM: Double,
    val headingDeg: Double,
    val fuelPercent: Int,
    val maxSpeedMps: Double,
    val ownerId: String,
    val worldCoord: GeodeticCoord? = null,
    val speedMps: Double = 0.0,
    val distanceMeters: Double = 0.0
) {
    fun resolvedPosition(): GeodeticCoord =
        worldCoord ?: Geodesy.enuToGeodetic(EnuCoord(eastM, northM, 0.0), KayangaDataset.KAYANGA_ORIGIN)
}

object KayangaDataset {
    // Verified Kayanga, Karagwe District, Kagera Region, Tanzania coordinates (1.1.2)
    val KAYANGA_ORIGIN = GeodeticCoord(
        latitude = -1.5236,
        longitude = 31.1408,
        elevationMeters = 1624.0
    )

    val gazetteerPlaces = listOf(
        GazetteerPlace(
            id = "kayanga",
            name = "Kayanga (Karagwe)",
            country = "Tanzania",
            region = "Kagera",
            coord = KAYANGA_ORIGIN,
            supportedForPlay = true,
            defaultZoom = 16.8f,
            summary = "Karagwe district headquarters at 1,624m elevation. Full living simulation active."
        ),
        GazetteerPlace(
            id = "nyakahanga",
            name = "Nyakahanga Ridge",
            country = "Tanzania",
            region = "Kagera",
            coord = Geodesy.enuToGeodetic(EnuCoord(-220.0, 180.0, 12.0), KAYANGA_ORIGIN),
            supportedForPlay = true,
            defaultZoom = 16.5f,
            summary = "Agricultural hillside & clinic corridor inside Kayanga z15 chunk."
        ),
        GazetteerPlace(
            id = "tanzania_center",
            name = "Tanzania",
            country = "Tanzania",
            region = "National",
            coord = GeodeticCoord(-6.3690, 34.8888, 1100.0),
            supportedForPlay = true,
            defaultZoom = 6.0f,
            summary = "National real-world map view across Tanzania."
        ),
        GazetteerPlace(
            id = "dar_es_salaam",
            name = "Dar es Salaam",
            country = "Tanzania",
            region = "Dar es Salaam",
            coord = GeodeticCoord(-6.7924, 39.2083, 18.0),
            supportedForPlay = true,
            defaultZoom = 15.2f,
            summary = "Indian Ocean port city open for real-world map free roam."
        ),
        GazetteerPlace(
            id = "nairobi",
            name = "Nairobi",
            country = "Kenya",
            region = "Nairobi",
            coord = GeodeticCoord(-1.2921, 36.8219, 1795.0),
            supportedForPlay = true,
            defaultZoom = 15.2f,
            summary = "Regional East Africa hub on real-world map."
        ),
        GazetteerPlace(
            id = "tokyo",
            name = "Tokyo",
            country = "Japan",
            region = "Kanto",
            coord = GeodeticCoord(35.6762, 139.6503, 40.0),
            supportedForPlay = true,
            defaultZoom = 15.0f,
            summary = "Global metropolitan open-world map zone."
        ),
        GazetteerPlace(
            id = "berlin",
            name = "Berlin",
            country = "Germany",
            region = "Berlin",
            coord = GeodeticCoord(52.5200, 13.4050, 34.0),
            supportedForPlay = true,
            defaultZoom = 15.0f,
            summary = "European real-world map zone."
        ),
        GazetteerPlace(
            id = "sao_paulo",
            name = "São Paulo",
            country = "Brazil",
            region = "SP",
            coord = GeodeticCoord(-23.5505, -46.6333, 760.0),
            supportedForPlay = true,
            defaultZoom = 15.0f,
            summary = "South American real-world map zone."
        )
    )

    val landuseZones = listOf(
        LanduseZone("zone_market_plaza", "Kayanga Central Plaza", "PLAZA", 0.0, 0.0, 55.0),
        LanduseZone("zone_shamba_west", "Nyakahanga Banana & Coffee Shamba", "FARM", -165.0, 110.0, 95.0),
        LanduseZone("zone_shamba_east", "Bugene Ridge Coffee Plots", "FARM", 175.0, -85.0, 90.0),
        LanduseZone("zone_stream", "Nyakahanga Seasonal Stream", "WATER", -190.0, -140.0, 65.0),
        LanduseZone("zone_grove", "Karagwe Acacia Grove", "FOREST", 140.0, 155.0, 70.0)
    )

    val buildings = listOf(
        WorldBuilding(
            id = "bld_market_01",
            name = "Soko Kuu la Kayanga (Central Market)",
            category = BuildingCategory.MARKET,
            centerEastM = 18.0,
            centerNorthM = 28.0,
            halfWidthM = 18.0,
            halfDepthM = 13.0,
            heightMeters = 6.0,
            isEnterable = true,
            interiorTitle = "Market Stalls & Produce Counters",
            interactables = listOf("Produce Stall", "Coffee Broker Counter", "Community Notice Board"),
            parcelId = "PRC-KAR-001",
            priceTzs = 4_500_000L
        ),
        WorldBuilding(
            id = "bld_shop_01",
            name = "Kagera General Store",
            category = BuildingCategory.SHOP,
            centerEastM = -42.0,
            centerNorthM = 24.0,
            halfWidthM = 11.0,
            halfDepthM = 9.0,
            heightMeters = 5.0,
            isEnterable = true,
            interiorTitle = "Retail Counter & KageraPay Terminal",
            interactables = listOf("Checkout Counter", "Goods Shelf", "KageraPay Kiosk"),
            parcelId = "PRC-KAR-002",
            priceTzs = 2_800_000L
        ),
        WorldBuilding(
            id = "bld_police_01",
            name = "Kayanga District Police Post",
            category = BuildingCategory.POLICE_STATION,
            centerEastM = 62.0,
            centerNorthM = -36.0,
            halfWidthM = 13.0,
            halfDepthM = 10.0,
            heightMeters = 6.5,
            isEnterable = true,
            interiorTitle = "Report Desk & Evidence Room",
            interactables = listOf("Incident Report Desk", "Evidence Locker", "Officer Duty Roster"),
            parcelId = "PRC-KAR-003",
            priceTzs = 0L
        ),
        WorldBuilding(
            id = "bld_court_01",
            name = "Karagwe Primary Court (Sim)",
            category = BuildingCategory.COURT,
            centerEastM = 102.0,
            centerNorthM = -38.0,
            halfWidthM = 14.0,
            halfDepthM = 11.0,
            heightMeters = 7.5,
            isEnterable = true,
            interiorTitle = "Magistrate Chamber & Public Gallery",
            interactables = listOf("Court Docket", "Defence Counsel Bench", "Witness Stand"),
            parcelId = "PRC-KAR-004",
            priceTzs = 0L
        ),
        WorldBuilding(
            id = "bld_clinic_01",
            name = "Nyakahanga Community Clinic",
            category = BuildingCategory.CLINIC,
            centerEastM = -112.0,
            centerNorthM = 74.0,
            halfWidthM = 14.0,
            halfDepthM = 10.0,
            heightMeters = 5.5,
            isEnterable = true,
            interiorTitle = "Triage & Pharmacy Dispensary",
            interactables = listOf("Triage Desk", "Pharmacy Counter"),
            parcelId = "PRC-KAR-005",
            priceTzs = 0L
        ),
        WorldBuilding(
            id = "bld_school_01",
            name = "Kayanga Secondary & Skills Hall",
            category = BuildingCategory.SCHOOL,
            centerEastM = -92.0,
            centerNorthM = -62.0,
            halfWidthM = 17.0,
            halfDepthM = 12.0,
            heightMeters = 6.5,
            isEnterable = true,
            interiorTitle = "Classroom & Vocational Workshop",
            interactables = listOf("Skill Certification Desk", "Library Terminal"),
            parcelId = "PRC-KAR-006",
            priceTzs = 0L
        ),
        WorldBuilding(
            id = "bld_home_01",
            name = "Mlimani Courtyard House",
            category = BuildingCategory.HOME,
            centerEastM = -58.0,
            centerNorthM = -28.0,
            halfWidthM = 9.0,
            halfDepthM = 8.0,
            heightMeters = 4.2,
            isEnterable = true,
            interiorTitle = "Residential Living Room",
            interactables = listOf("Rest Cot", "Water Filter", "Personal Ledger"),
            parcelId = "PRC-KAR-007",
            priceTzs = 1_250_000L
        ),
        WorldBuilding(
            id = "bld_home_02",
            name = "Plot 14 Homestead",
            category = BuildingCategory.HOME,
            centerEastM = 88.0,
            centerNorthM = 72.0,
            halfWidthM = 9.5,
            halfDepthM = 8.0,
            heightMeters = 4.2,
            isEnterable = true,
            interiorTitle = "Homestead Interior",
            interactables = listOf("Rest Cot", "Storage Chest"),
            parcelId = "PRC-KAR-008",
            priceTzs = 1_100_000L
        ),
        WorldBuilding(
            id = "bld_worship_01",
            name = "Kayanga Interfaith Chapel",
            category = BuildingCategory.PLACE_OF_WORSHIP,
            centerEastM = 46.0,
            centerNorthM = 92.0,
            halfWidthM = 11.0,
            halfDepthM = 14.0,
            heightMeters = 8.5,
            isEnterable = true,
            interiorTitle = "Community Gathering Hall",
            interactables = listOf("Community Gathering Bench"),
            parcelId = "PRC-KAR-009",
            priceTzs = 0L
        ),
        WorldBuilding(
            id = "bld_office_01",
            name = "Karagwe Cooperative Bank & Jobs Office",
            category = BuildingCategory.OFFICE,
            centerEastM = -18.0,
            centerNorthM = -42.0,
            halfWidthM = 12.0,
            halfDepthM = 9.0,
            heightMeters = 6.0,
            isEnterable = true,
            interiorTitle = "KageraPay Teller & Employment Desk",
            interactables = listOf("KageraPay Teller", "Job Registry Board", "Land Parcel Deeds"),
            parcelId = "PRC-KAR-010",
            priceTzs = 3_400_000L
        ),
        // Non-enterable visual-only structure enforcing Hard Rule A4 (§8.4)
        WorldBuilding(
            id = "bld_silo_locked",
            name = "Coffee Hulling Depot (Visual Only)",
            category = BuildingCategory.WAREHOUSE,
            centerEastM = 136.0,
            centerNorthM = 18.0,
            halfWidthM = 13.0,
            halfDepthM = 10.0,
            heightMeters = 7.0,
            isEnterable = false,
            interiorTitle = "",
            interactables = emptyList(),
            parcelId = "PRC-KAR-011",
            priceTzs = 2_100_000L
        )
    )

    val roadNodes = listOf(
        RoadNode("n_center", 0.0, 0.0),
        RoadNode("n_west", -75.0, 0.0),
        RoadNode("n_far_west", -145.0, 45.0),
        RoadNode("n_east", 85.0, 0.0),
        RoadNode("n_far_east", 160.0, 0.0),
        RoadNode("n_north", 0.0, 70.0),
        RoadNode("n_south", 0.0, -60.0),
        RoadNode("n_court", 85.0, -55.0),
        RoadNode("n_school", -75.0, -60.0)
    )

    val roadSegments = listOf(
        RoadSegment("rd_b182_w", "B182 Kayanga–Nyakahanga Rd", RoadClass.PRIMARY, "n_west", "n_center"),
        RoadSegment("rd_b182_e", "B182 Kayanga–Bukoba Rd", RoadClass.PRIMARY, "n_center", "n_east"),
        RoadSegment("rd_b182_fe", "B182 East Highway", RoadClass.PRIMARY, "n_east", "n_far_east"),
        RoadSegment("rd_nyaka", "Nyakahanga Clinic Rd", RoadClass.SECONDARY, "n_west", "n_far_west"),
        RoadSegment("rd_market_n", "Soko Kuu Avenue", RoadClass.SECONDARY, "n_center", "n_north"),
        RoadSegment("rd_admin_s", "Civic & Bank Street", RoadClass.RESIDENTIAL, "n_center", "n_south"),
        RoadSegment("rd_court_e", "Magistrate Lane", RoadClass.RESIDENTIAL, "n_east", "n_court"),
        RoadSegment("rd_court_s", "Civic Link", RoadClass.RESIDENTIAL, "n_south", "n_court"),
        RoadSegment("rd_school", "Mlimani School Path", RoadClass.FOOTWAY, "n_west", "n_school"),
        RoadSegment("rd_school_s", "South Footpath", RoadClass.FOOTWAY, "n_school", "n_south")
    )

    val initialVehicles = listOf(
        WorldVehicle("veh_boda_01", "Boda-Boda TXZ-402", "BODA_BODA", -8.0, 6.0, 90.0, 88, 13.5, "res_03"),
        WorldVehicle("veh_car_01", "Karagwe Pickup TXZ-118", "PICKUP_CAR", 42.0, -6.0, 270.0, 74, 18.0, "coop_pool")
    )

    /**
     * Uses the local Kayanga terrain model only in its coverage area. Outside it, preserve the
     * elevation supplied by the world coordinate until a global elevation provider is available.
     */
    fun sampleElevationMeters(coord: GeodeticCoord): Double {
        if (Geodesy.haversineMeters(coord, KAYANGA_ORIGIN) >= 50_000.0) {
            return coord.elevationMeters
        }
        val enu = Geodesy.geodeticToEnu(coord, KAYANGA_ORIGIN)
        val ridge = 14.0 * sin(enu.eastMeters / 120.0) + 18.0 * cos(enu.northMeters / 150.0)
        return KAYANGA_ORIGIN.elevationMeters + ridge
    }

    /**
     * A* routing over Kayanga OSM road graph (3.7.3).
     */
    fun findRoute(startEast: Double, startNorth: Double, goalEast: Double, goalNorth: Double): List<RoadNode> {
        val startNode = roadNodes.minByOrNull { hypot(it.eastM - startEast, it.northM - startNorth) } ?: return emptyList()
        val goalNode = roadNodes.minByOrNull { hypot(it.eastM - goalEast, it.northM - goalNorth) } ?: return emptyList()
        if (startNode.id == goalNode.id) return listOf(startNode)

        val adj = mutableMapOf<String, MutableList<Pair<String, Double>>>()
        roadSegments.forEach { seg ->
            val a = roadNodes.first { it.id == seg.fromNodeId }
            val b = roadNodes.first { it.id == seg.toNodeId }
            val dist = hypot(a.eastM - b.eastM, a.northM - b.northM) / seg.roadClass.speedMultiplier
            adj.getOrPut(a.id) { mutableListOf() }.add(b.id to dist)
            adj.getOrPut(b.id) { mutableListOf() }.add(a.id to dist)
        }

        val open = mutableSetOf(startNode.id)
        val cameFrom = mutableMapOf<String, String>()
        val gScore = mutableMapOf(startNode.id to 0.0).withDefault { Double.POSITIVE_INFINITY }
        val fScore = mutableMapOf(
            startNode.id to hypot(startNode.eastM - goalNode.eastM, startNode.northM - goalNode.northM)
        ).withDefault { Double.POSITIVE_INFINITY }

        while (open.isNotEmpty()) {
            val current = open.minByOrNull { fScore.getValue(it) } ?: break
            if (current == goalNode.id) {
                val path = mutableListOf<RoadNode>()
                var cur: String? = current
                while (cur != null) {
                    path.add(0, roadNodes.first { it.id == cur })
                    cur = cameFrom[cur]
                }
                return path
            }
            open.remove(current)
            for ((neighbor, cost) in adj[current].orEmpty()) {
                val tentativeG = gScore.getValue(current) + cost
                if (tentativeG < gScore.getValue(neighbor)) {
                    cameFrom[neighbor] = current
                    gScore[neighbor] = tentativeG
                    val nObj = roadNodes.first { it.id == neighbor }
                    fScore[neighbor] = tentativeG + hypot(nObj.eastM - goalNode.eastM, nObj.northM - goalNode.northM)
                    open.add(neighbor)
                }
            }
        }
        return listOf(startNode, goalNode)
    }

    private fun hypot(dx: Double, dy: Double): Double = sqrt(dx.pow(2) + dy.pow(2))

    fun nearestBuilding(east: Double, north: Double, maxDistanceM: Double = 24.0): WorldBuilding? {
        return buildings
            .map { it to hypot(it.centerEastM - east, it.centerNorthM - north) }
            .filter { it.second <= maxDistanceM }
            .minByOrNull { it.second }
            ?.first
    }

    fun collidesWithAnyBuilding(east: Double, north: Double, insideBuildingId: String?): WorldBuilding? {
        if (insideBuildingId != null) return null
        return buildings.firstOrNull { it.containsEnu(east, north, marginM = 0.8) }
    }
}
