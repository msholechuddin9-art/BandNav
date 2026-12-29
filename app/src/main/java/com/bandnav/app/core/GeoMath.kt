package com.bandnav.app.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

object GeoMath {
    private const val EARTH_RADIUS_METERS = 6_371_000.0

    /** Great-circle Haversine distance in meters between two WGS84 coordinates. */
    fun distanceMeters(a: LatLng, b: LatLng): Double {
        val dLat = Math.toRadians(b.latitude - a.latitude)
        val dLon = Math.toRadians(b.longitude - a.longitude)
        val lat1 = Math.toRadians(a.latitude)
        val lat2 = Math.toRadians(b.latitude)

        val sinDLat = sin(dLat / 2.0)
        val sinDLon = sin(dLon / 2.0)
        val h = sinDLat * sinDLat + cos(lat1) * cos(lat2) * sinDLon * sinDLon
        val c = 2.0 * atan2(sqrt(h), sqrt(max(0.0, 1.0 - h)))
        return EARTH_RADIUS_METERS * c
    }

    /** Forward azimuth bearing in degrees [0, 360). */
    fun bearingDegrees(from: LatLng, to: LatLng): Float {
        val lat1 = Math.toRadians(from.latitude)
        val lat2 = Math.toRadians(to.latitude)
        val dLon = Math.toRadians(to.longitude - from.longitude)
        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        val deg = Math.toDegrees(atan2(y, x))
        return ((deg + 360.0) % 360.0).toFloat()
    }

    /** Planar equirectangular distance in meters from point [p] to segment [a]-[b]. */
    fun distancePointToSegmentMeters(p: LatLng, a: LatLng, b: LatLng): Double {
        val refLatRad = Math.toRadians(p.latitude)
        val cosLat = cos(refLatRad)
        val mPerDegLat = EARTH_RADIUS_METERS * PI / 180.0
        val mPerDegLon = mPerDegLat * cosLat

        val ax = (a.longitude - p.longitude) * mPerDegLon
        val ay = (a.latitude - p.latitude) * mPerDegLat
        val bx = (b.longitude - p.longitude) * mPerDegLon
        val by = (b.latitude - p.latitude) * mPerDegLat

        val dx = bx - ax
        val dy = by - ay
        val lenSq = dx * dx + dy * dy
        if (lenSq <= 1e-6) {
            return sqrt(ax * ax + ay * ay)
        }
        val t = min(1.0, max(0.0, -(ax * dx + ay * dy) / lenSq))
        val projX = ax + t * dx
        val projY = ay + t * dy
        return sqrt(projX * projX + projY * projY)
    }

    /** Minimum distance in meters from [p] to a polyline. */
    fun distanceToPolylineMeters(p: LatLng, polyline: List<LatLng>): Double {
        if (polyline.isEmpty()) return Double.MAX_VALUE
        if (polyline.size == 1) return distanceMeters(p, polyline[0])
        var best = Double.MAX_VALUE
        for (i in 0 until polyline.size - 1) {
            val d = distancePointToSegmentMeters(p, polyline[i], polyline[i + 1])
            if (d < best) best = d
        }
        return best
    }

    /** Finds the polyline index closest to [p], searching forward first to avoid jumping backwards on loops. */
    fun findNearestPointIndex(p: LatLng, polyline: List<LatLng>, startHint: Int = 0): Int {
        if (polyline.isEmpty()) return 0
        val safeStart = startHint.coerceIn(0, polyline.lastIndex)
        var bestIdx = safeStart
        var bestDist = Double.MAX_VALUE
        for (i in safeStart until polyline.size) {
            val d = distanceMeters(p, polyline[i])
            if (d < bestDist) {
                bestDist = d
                bestIdx = i
            }
        }
        return bestIdx
    }

    /** Computes remaining distance along polyline starting from [fromIndex]. */
    fun remainingPolylineDistanceMeters(fromPos: LatLng, polyline: List<LatLng>, fromIndex: Int): Double {
        if (polyline.isEmpty()) return 0.0
        val idx = fromIndex.coerceIn(0, polyline.lastIndex)
        var total = distanceMeters(fromPos, polyline[idx])
        for (i in idx until polyline.size - 1) {
            total += distanceMeters(polyline[i], polyline[i + 1])
        }
        return total
    }

    /** Interpolates a route polyline into roughly evenly spaced points for smooth simulation. */
    fun samplePolyline(polyline: List<LatLng>, stepMeters: Double = 22.0): List<LatLng> {
        if (polyline.size < 2 || stepMeters <= 0.0) return polyline
        val out = mutableListOf(polyline.first())
        for (i in 0 until polyline.size - 1) {
            val a = polyline[i]
            val b = polyline[i + 1]
            val segLen = distanceMeters(a, b)
            if (segLen <= stepMeters) {
                out.add(b)
            } else {
                val pieces = (segLen / stepMeters).roundToInt().coerceAtLeast(1)
                for (k in 1..pieces) {
                    val f = k.toDouble() / pieces.toDouble()
                    out.add(
                        LatLng(
                            latitude = a.latitude + (b.latitude - a.latitude) * f,
                            longitude = a.longitude + (b.longitude - a.longitude) * f
                        )
                    )
                }
            }
        }
        return out
    }

    /** Human-readable Indonesian distance string optimized for narrow smartband screens. */
    fun formatDistance(meters: Double): String {
        val safe = max(0.0, meters)
        return when {
            safe < 15.0 -> "Sekarang"
            safe < 100.0 -> "${((safe / 5.0).roundToInt() * 5).coerceAtLeast(5)} m"
            safe < 1_000.0 -> "${((safe / 10.0).roundToInt() * 10)} m"
            safe < 10_000.0 -> {
                val km = safe / 1_000.0
                String.format(Locale("id", "ID"), "%.1f km", km)
            }
            else -> "${(safe / 1_000.0).roundToInt()} km"
        }
    }

    /** Compact Indonesian duration string (e.g. "12 mnt", "1 j 15 m"). */
    fun formatDuration(seconds: Double): String {
        val mins = (max(0.0, seconds) / 60.0).roundToInt().coerceAtLeast(1)
        return if (mins < 60) {
            "$mins mnt"
        } else {
            val h = mins / 60
            val m = mins % 60
            if (m == 0) "$h j" else "$h j $m m"
        }
    }

    /** Clock arrival time (HH:mm) given remaining seconds and current epoch millis. */
    fun formatEtaClock(remainingSeconds: Double, nowMillis: Long = System.currentTimeMillis()): String {
        val arrivalMillis = nowMillis + (max(0.0, remainingSeconds) * 1000.0).toLong()
        val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        return fmt.format(Date(arrivalMillis))
    }
}
