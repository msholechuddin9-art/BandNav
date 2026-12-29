package com.bandnav.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeoMathTest {
    @Test
    fun distanceMonasToBundaranHiIsAround2Km() {
        val monas = LatLng(-6.175392, 106.827153)
        val hi = LatLng(-6.194957, 106.823020)
        val dist = GeoMath.distanceMeters(monas, hi)
        assertTrue("Expected ~2.2 km, got $dist", dist in 2000.0..2400.0)
    }

    @Test
    fun distanceToPolylineDetectsOffRoute() {
        val line = listOf(
            LatLng(-6.1750, 106.8230),
            LatLng(-6.1850, 106.8230)
        )
        val onRoute = LatLng(-6.1800, 106.8231)
        val offRoute = LatLng(-6.1800, 106.8245) // ~165 m east
        assertTrue(GeoMath.distanceToPolylineMeters(onRoute, line) < 20.0)
        assertTrue(GeoMath.distanceToPolylineMeters(offRoute, line) > 120.0)
    }

    @Test
    fun samplePolylineProducesDenserPoints() {
        val route = listOf(
            LatLng(-6.1750, 106.8230),
            LatLng(-6.1800, 106.8230)
        )
        val sampled = GeoMath.samplePolyline(route, stepMeters = 50.0)
        assertTrue("Expected > 8 points, got ${sampled.size}", sampled.size > 8)
        assertEquals(route.first(), sampled.first())
        assertEquals(route.last(), sampled.last())
    }

    @Test
    fun formatDistanceAndDurationIndonesian() {
        assertEquals("Sekarang", GeoMath.formatDistance(10.0))
        assertEquals("45 m", GeoMath.formatDistance(46.0))
        assertEquals("250 m", GeoMath.formatDistance(248.0))
        assertEquals("1,5 km", GeoMath.formatDistance(1520.0))
        assertEquals("12 km", GeoMath.formatDistance(12340.0))
        assertEquals("1 mnt", GeoMath.formatDuration(20.0))
        assertEquals("1 j 15 m", GeoMath.formatDuration(4500.0))
    }
}
