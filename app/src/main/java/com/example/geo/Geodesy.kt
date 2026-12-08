package com.example.geo

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * WGS84 is the sole persisted geodetic datum (Spec §8.4, Roadmap 1.2.1).
 */
data class GeodeticCoord(
    val latitude: Double,
    val longitude: Double,
    val elevationMeters: Double = 0.0
)

data class EcefCoord(
    val x: Double,
    val y: Double,
    val z: Double
)

data class EnuCoord(
    val eastMeters: Double,
    val northMeters: Double,
    val upMeters: Double
)

data class SlippyTileId(
    val zoom: Int,
    val x: Int,
    val y: Int
) {
    fun key(): String = "z$zoom/$x/$y"
}

enum class DetailLevel(val level: Int, val label: String, val maxZoomRange: ClosedFloatingPointRange<Float>) {
    PLANETARY(1, "L1 Planetary", 0f..3.8f),
    CONTINENTAL(2, "L2 Continental", 3.8f..5.8f),
    COUNTRY_REGIONAL(3, "L3 Country/Regional", 5.8f..9.0f),
    CITY_NEIGHBOURHOOD(4, "L4 Neighbourhood", 9.0f..12.2f),
    STREET_BUILDING(5, "L5 Street & Building", 12.2f..13.99f),
    INTERACTIVE_OBJECT(6, "L6 Street Open-World", 14.0f..24.0f);

    companion object {
        fun fromZoom(zoomFactor: Float): DetailLevel =
            entries.firstOrNull { zoomFactor in it.maxZoomRange }
                ?: if (zoomFactor >= 14.0f) INTERACTIVE_OBJECT else PLANETARY
    }
}

object Geodesy {
    // WGS84 ellipsoid constants
    const val A = 6378137.0
    const val INV_F = 298.257223563
    const val F = 1.0 / INV_F
    val E2 = F * (2.0 - F)
    const val EARTH_RADIUS_M = 6371000.0

    fun toRadians(deg: Double): Double = deg * PI / 180.0
    fun toDegrees(rad: Double): Double = rad * 180.0 / PI

    fun geodeticToEcef(coord: GeodeticCoord): EcefCoord {
        val latRad = toRadians(coord.latitude)
        val lonRad = toRadians(coord.longitude)
        val sinLat = sin(latRad)
        val cosLat = cos(latRad)
        val sinLon = sin(lonRad)
        val cosLon = cos(lonRad)
        val n = A / sqrt(1.0 - E2 * sinLat * sinLat)
        val x = (n + coord.elevationMeters) * cosLat * cosLon
        val y = (n + coord.elevationMeters) * cosLat * sinLon
        val z = (n * (1.0 - E2) + coord.elevationMeters) * sinLat
        return EcefCoord(x, y, z)
    }

    /**
     * Bowring's iterative-free/single-refinement ECEF -> WGS84 conversion (< 1mm accuracy).
     */
    fun ecefToGeodetic(ecef: EcefCoord): GeodeticCoord {
        val b = A * (1.0 - F)
        val ep2 = (A * A - b * b) / (b * b)
        val p = sqrt(ecef.x * ecef.x + ecef.y * ecef.y)
        if (p < 1e-12) {
            val lat = if (ecef.z >= 0) 90.0 else -90.0
            val alt = kotlin.math.abs(ecef.z) - b
            return GeodeticCoord(lat, 0.0, alt)
        }
        val theta = atan2(ecef.z * A, p * b)
        val sinTheta = sin(theta)
        val cosTheta = cos(theta)
        val latRad = atan2(
            ecef.z + ep2 * b * sinTheta * sinTheta * sinTheta,
            p - E2 * A * cosTheta * cosTheta * cosTheta
        )
        val lonRad = atan2(ecef.y, ecef.x)
        val sinLat = sin(latRad)
        val n = A / sqrt(1.0 - E2 * sinLat * sinLat)
        val alt = p / cos(latRad) - n
        return GeodeticCoord(toDegrees(latRad), toDegrees(lonRad), alt)
    }

    /**
     * Floating-origin local ENU conversion for character-scale precision without globe jitter (1.2.3).
     */
    fun geodeticToEnu(target: GeodeticCoord, origin: GeodeticCoord): EnuCoord {
        val targetEcef = geodeticToEcef(target)
        val originEcef = geodeticToEcef(origin)
        val dx = targetEcef.x - originEcef.x
        val dy = targetEcef.y - originEcef.y
        val dz = targetEcef.z - originEcef.z

        val lat0 = toRadians(origin.latitude)
        val lon0 = toRadians(origin.longitude)
        val sinLat = sin(lat0)
        val cosLat = cos(lat0)
        val sinLon = sin(lon0)
        val cosLon = cos(lon0)

        val east = -sinLon * dx + cosLon * dy
        val north = -sinLat * cosLon * dx - sinLat * sinLon * dy + cosLat * dz
        val up = cosLat * cosLon * dx + cosLat * sinLon * dy + sinLat * dz
        return EnuCoord(east, north, up)
    }

    fun enuToGeodetic(enu: EnuCoord, origin: GeodeticCoord): GeodeticCoord {
        val originEcef = geodeticToEcef(origin)
        val lat0 = toRadians(origin.latitude)
        val lon0 = toRadians(origin.longitude)
        val sinLat = sin(lat0)
        val cosLat = cos(lat0)
        val sinLon = sin(lon0)
        val cosLon = cos(lon0)

        val dx = -sinLon * enu.eastMeters - sinLat * cosLon * enu.northMeters + cosLat * cosLon * enu.upMeters
        val dy = cosLon * enu.eastMeters - sinLat * sinLon * enu.northMeters + cosLat * sinLon * enu.upMeters
        val dz = cosLat * enu.northMeters + sinLat * enu.upMeters

        return ecefToGeodetic(
            EcefCoord(
                originEcef.x + dx,
                originEcef.y + dy,
                originEcef.z + dz
            )
        )
    }

    fun haversineMeters(a: GeodeticCoord, b: GeodeticCoord): Double {
        val dLat = toRadians(b.latitude - a.latitude)
        val dLon = toRadians(b.longitude - a.longitude)
        val lat1 = toRadians(a.latitude)
        val lat2 = toRadians(b.latitude)
        val h = sin(dLat / 2).pow(2) + cos(lat1) * cos(lat2) * sin(dLon / 2).pow(2)
        return 2.0 * EARTH_RADIUS_M * atan2(sqrt(h), sqrt(1.0 - h))
    }

    fun bearingDegrees(from: GeodeticCoord, to: GeodeticCoord): Double {
        val lat1 = toRadians(from.latitude)
        val lat2 = toRadians(to.latitude)
        val dLon = toRadians(to.longitude - from.longitude)
        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        return (toDegrees(atan2(y, x)) + 360.0) % 360.0
    }

    fun compassCardinal(bearingDeg: Double): String {
        val dirs = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        val idx = (((bearingDeg + 22.5) % 360.0) / 45.0).toInt()
        return dirs[idx.coerceIn(0, 7)]
    }

    /**
     * Slippy map tile IDs: Region = z12 (~10km), Chunk = z15 (~1.2km) (Decision D6, 1.2.4).
     */
    fun latLonToTile(lat: Double, lon: Double, zoom: Int): SlippyTileId {
        val n = (1 shl zoom).toDouble()
        val clampedLat = lat.coerceIn(-85.05112878, 85.05112878)
        val latRad = toRadians(clampedLat)
        val x = floor((lon + 180.0) / 360.0 * n).toInt().coerceIn(0, (1 shl zoom) - 1)
        val y = floor((1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n).toInt()
            .coerceIn(0, (1 shl zoom) - 1)
        return SlippyTileId(zoom, x, y)
    }

    fun regionId(coord: GeodeticCoord): SlippyTileId = latLonToTile(coord.latitude, coord.longitude, 12)
    fun chunkId(coord: GeodeticCoord): SlippyTileId = latLonToTile(coord.latitude, coord.longitude, 15)
}
