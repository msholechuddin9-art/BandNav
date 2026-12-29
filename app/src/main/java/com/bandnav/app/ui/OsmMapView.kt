package com.bandnav.app.ui

import android.graphics.Color as AndroidColor
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.bandnav.app.core.LatLng
import com.bandnav.app.core.NavRoute
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline

@Composable
fun OsmMapView(
    center: LatLng,
    currentLocation: LatLng?,
    destination: LatLng?,
    route: NavRoute?,
    nightMode: Boolean,
    followTrigger: Int,
    onMapLongPress: (LatLng) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val nightMatrix = remember {
        ColorMatrixColorFilter(
            ColorMatrix(
                floatArrayOf(
                    -0.88f, 0f, 0f, 0f, 232f,
                    0f, -0.88f, 0f, 0f, 236f,
                    0f, 0f, -0.80f, 0f, 245f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
    }

    val mapView = remember {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            controller.setZoom(15.0)
            controller.setCenter(GeoPoint(center.latitude, center.longitude))
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDetach()
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { mapView },
        update = { map ->
            map.overlayManager.tilesOverlay.setColorFilter(if (nightMode) nightMatrix else null)

            // Rebuild overlays cleanly to match current state
            map.overlays.clear()

            val eventsReceiver = object : MapEventsReceiver {
                override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean = false
                override fun longPressHelper(p: GeoPoint?): Boolean {
                    p ?: return false
                    onMapLongPress(LatLng(p.latitude, p.longitude))
                    return true
                }
            }
            map.overlays.add(MapEventsOverlay(eventsReceiver))

            if (route != null && route.geometry.size >= 2) {
                val poly = Polyline(map).apply {
                    setPoints(route.geometry.map { GeoPoint(it.latitude, it.longitude) })
                    outlinePaint.color = AndroidColor.parseColor("#22D3EE")
                    outlinePaint.strokeWidth = 12f
                    outlinePaint.strokeCap = android.graphics.Paint.Cap.ROUND
                    outlinePaint.strokeJoin = android.graphics.Paint.Join.ROUND
                }
                map.overlays.add(poly)
            }

            if (destination != null) {
                val marker = Marker(map).apply {
                    position = GeoPoint(destination.latitude, destination.longitude)
                    title = route?.destinationName ?: "Tujuan"
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                }
                map.overlays.add(marker)
            }

            if (currentLocation != null) {
                val userMarker = Marker(map).apply {
                    position = GeoPoint(currentLocation.latitude, currentLocation.longitude)
                    title = "Posisi saya"
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                }
                map.overlays.add(userMarker)
            }

            val lastTag = map.tag as? Int ?: -1
            if (followTrigger != lastTag) {
                map.tag = followTrigger
                if (route != null && route.geometry.size >= 2 && currentLocation == null) {
                    val box = BoundingBox.fromGeoPointsSafe(
                        route.geometry.map { GeoPoint(it.latitude, it.longitude) }
                    )
                    map.post {
                        runCatching { map.zoomToBoundingBox(box, true, 120) }
                    }
                } else {
                    map.controller.animateTo(GeoPoint(center.latitude, center.longitude))
                    map.controller.setZoom(16.0)
                }
            }

            map.invalidate()
        }
    )
}
