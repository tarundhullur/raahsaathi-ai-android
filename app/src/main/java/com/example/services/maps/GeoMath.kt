package com.example.services.maps

import com.example.model.AppLanguage
import com.example.model.GeoPoint
import kotlin.math.*

object GeoMath {
    private const val EARTH_RADIUS_METERS = 6_371_000.0

    fun distanceMeters(a: GeoPoint, b: GeoPoint): Double {
        val dLat = Math.toRadians(b.latitude - a.latitude)
        val dLon = Math.toRadians(b.longitude - a.longitude)
        val lat1 = Math.toRadians(a.latitude)
        val lat2 = Math.toRadians(b.latitude)
        val sinDLat = sin(dLat / 2.0)
        val sinDLon = sin(dLon / 2.0)
        val h = sinDLat * sinDLat + cos(lat1) * cos(lat2) * sinDLon * sinDLon
        return 2.0 * EARTH_RADIUS_METERS * asin(min(1.0, sqrt(h)))
    }

    /**
     * Computes minimum distance (in meters) from a GPS point to a polyline for route deviation detection.
     */
    fun distanceToPolylineMeters(point: GeoPoint, polyline: List<GeoPoint>): Double {
        if (polyline.isEmpty()) return 0.0
        if (polyline.size == 1) return distanceMeters(point, polyline.first())
        var minDist = Double.MAX_VALUE
        for (i in 0 until polyline.lastIndex) {
            val d = pointToSegmentDistanceMeters(point, polyline[i], polyline[i + 1])
            if (d < minDist) minDist = d
        }
        return minDist
    }

    private fun pointToSegmentDistanceMeters(p: GeoPoint, a: GeoPoint, b: GeoPoint): Double {
        val cosLat = cos(Math.toRadians(p.latitude))
        val ax = (a.longitude - p.longitude) * cosLat
        val ay = a.latitude - p.latitude
        val bx = (b.longitude - p.longitude) * cosLat
        val by = b.latitude - p.latitude
        val dx = bx - ax
        val dy = by - ay
        val lenSq = dx * dx + dy * dy
        val t = if (lenSq < 1e-12) 0.0 else (-(ax * dx + ay * dy) / lenSq).coerceIn(0.0, 1.0)
        val projLat = a.latitude + t * (b.latitude - a.latitude)
        val projLng = a.longitude + t * (b.longitude - a.longitude)
        return distanceMeters(p, GeoPoint(projLat, projLng))
    }

    fun latLonToTileDouble(lat: Double, lon: Double, zoom: Int): Pair<Double, Double> {
        val clampedLat = lat.coerceIn(-85.0511, 85.0511)
        val n = 2.0.pow(zoom)
        val x = (lon + 180.0) / 360.0 * n
        val latRad = Math.toRadians(clampedLat)
        val y = (1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n
        return x to y
    }

    fun formatDistance(meters: Double, language: AppLanguage = AppLanguage.ENGLISH): String {
        val m = max(0.0, meters)
        return if (language == AppLanguage.HINDI) {
            if (m < 1000.0) "${m.roundToInt()} मीटर"
            else String.format("%.1f किमी", m / 1000.0)
        } else {
            if (m < 1000.0) "${m.roundToInt()} m"
            else String.format("%.1f km", m / 1000.0)
        }
    }

    fun formatDuration(seconds: Double, language: AppLanguage = AppLanguage.ENGLISH): String {
        val mins = max(1, (seconds / 60.0).roundToInt())
        return if (language == AppLanguage.HINDI) {
            if (mins < 60) "$mins मिनट"
            else "${mins / 60} घंटे ${mins % 60} मिनट"
        } else {
            if (mins < 60) "$mins min"
            else "${mins / 60} hr ${mins % 60} min"
        }
    }
}
