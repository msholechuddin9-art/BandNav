package com.bandnav.app.core

import org.json.JSONArray
import org.json.JSONObject

object NominatimParser {

    fun parseSearchResults(jsonBody: String): List<PlaceResult> {
        val arr = JSONArray(jsonBody)
        val out = mutableListOf<PlaceResult>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val lat = obj.optString("lat").toDoubleOrNull() ?: continue
            val lon = obj.optString("lon").toDoubleOrNull() ?: continue
            val display = obj.optString("display_name", "").trim()
            val name = obj.optString("name", "").trim()
                .ifBlank { display.substringBefore(",").trim() }
                .ifBlank { "Lokasi" }
            val subtitle = display.substringAfter(",", "").trim()
                .take(80)
            val id = obj.optString("place_id", "$lat,$lon")
            val category = obj.optString("type", "")
            out.add(
                PlaceResult(
                    id = id,
                    name = name,
                    subtitle = subtitle,
                    location = LatLng(lat, lon),
                    category = category
                )
            )
        }
        return out
    }

    fun parseOverpassPois(jsonBody: String, fallbackLabel: String): List<PlaceResult> {
        val root = JSONObject(jsonBody)
        val elements = root.optJSONArray("elements") ?: return emptyList()
        val out = mutableListOf<PlaceResult>()
        for (i in 0 until elements.length()) {
            val el = elements.getJSONObject(i)
            val lat = when {
                el.has("lat") -> el.optDouble("lat")
                el.has("center") -> el.getJSONObject("center").optDouble("lat")
                else -> continue
            }
            val lon = when {
                el.has("lon") -> el.optDouble("lon")
                el.has("center") -> el.getJSONObject("center").optDouble("lon")
                else -> continue
            }
            val tags = el.optJSONObject("tags")
            val name = tags?.optString("name", "")?.trim()
                ?.ifBlank { tags.optString("brand", "").trim() }
                ?.ifBlank { fallbackLabel }
                ?: fallbackLabel
            val street = tags?.optString("addr:street", "")?.trim().orEmpty()
            val amenity = tags?.optString("amenity", "")?.trim().orEmpty()
            val subtitle = listOf(street, amenity).filter { it.isNotBlank() }.joinToString(" • ")
                .ifBlank { String.format("%.4f, %.4f", lat, lon) }
            out.add(
                PlaceResult(
                    id = "poi_${el.optLong("id", i.toLong())}",
                    name = name,
                    subtitle = subtitle,
                    location = LatLng(lat, lon),
                    category = amenity
                )
            )
        }
        return out
    }
}
