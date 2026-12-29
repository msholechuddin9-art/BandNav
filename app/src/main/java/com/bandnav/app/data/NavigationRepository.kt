package com.bandnav.app.data

import com.bandnav.app.core.LatLng
import com.bandnav.app.core.NavRoute
import com.bandnav.app.core.NominatimParser
import com.bandnav.app.core.OsrmParser
import com.bandnav.app.core.PlaceResult
import com.bandnav.app.core.PoiCategory
import com.bandnav.app.core.TravelMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit

class NavigationRepository {
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .build()

    suspend fun searchPlaces(query: String, biasLocation: LatLng? = null): Result<List<PlaceResult>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val encoded = URLEncoder.encode(query.trim(), Charsets.UTF_8.name())
                val viewBoxParam = biasLocation?.let {
                    val d = 0.25
                    String.format(
                        Locale.US,
                        "&viewbox=%.4f,%.4f,%.4f,%.4f",
                        it.longitude - d,
                        it.latitude + d,
                        it.longitude + d,
                        it.latitude - d
                    )
                }.orEmpty()
                val url =
                    "https://nominatim.openstreetmap.org/search?format=jsonv2&addressdetails=1&limit=8&accept-language=id&q=$encoded$viewBoxParam"
                val body = executeGet(url)
                NominatimParser.parseSearchResults(body)
            }
        }

    suspend fun fetchNearbyPois(center: LatLng, category: PoiCategory): Result<List<PlaceResult>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val query = String.format(
                    Locale.US,
                    """[out:json][timeout:15];(node["amenity"="%s"](around:2500,%.5f,%.5f);way["amenity"="%s"](around:2500,%.5f,%.5f););out center 12;""",
                    category.amenityQuery,
                    center.latitude,
                    center.longitude,
                    category.amenityQuery,
                    center.latitude,
                    center.longitude
                )
                val encoded = URLEncoder.encode(query, Charsets.UTF_8.name())
                val url = "https://overpass-api.de/api/interpreter?data=$encoded"
                val body = executeGet(url)
                NominatimParser.parseOverpassPois(body, category.label)
            }
        }

    suspend fun calculateRoute(
        origin: LatLng,
        destination: LatLng,
        mode: TravelMode,
        destinationName: String
    ): Result<NavRoute> = withContext(Dispatchers.IO) {
        runCatching {
            val coords = String.format(
                Locale.US,
                "%.6f,%.6f;%.6f,%.6f",
                origin.longitude,
                origin.latitude,
                destination.longitude,
                destination.latitude
            )
            val url =
                "https://router.project-osrm.org/route/v1/${mode.osrmProfile}/$coords?overview=full&geometries=geojson&steps=true"
            val body = executeGet(url)
            OsrmParser.parseRoute(body, mode, destinationName, destination)
        }
    }

    private fun executeGet(url: String): String {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .build()
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("Server gagal (HTTP ${response.code})")
            }
            return body
        }
    }

    companion object {
        const val USER_AGENT = "BandNav-Android/1.0 (Huawei Band 8/9 Navigation Companion)"
    }
}
