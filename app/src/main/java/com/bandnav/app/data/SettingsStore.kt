package com.bandnav.app.data

import android.content.Context
import com.bandnav.app.core.AppSettings
import com.bandnav.app.core.BandDisplayMode
import com.bandnav.app.core.LatLng
import com.bandnav.app.core.PlaceResult
import org.json.JSONArray
import org.json.JSONObject

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadSettings(): AppSettings {
        val modeName = prefs.getString(KEY_DISPLAY_MODE, BandDisplayMode.COMPACT.name)
        val displayMode = runCatching {
            BandDisplayMode.valueOf(modeName ?: BandDisplayMode.COMPACT.name)
        }.getOrDefault(BandDisplayMode.COMPACT)

        return AppSettings(
            bandDisplayMode = displayMode,
            voiceGuidanceEnabled = prefs.getBoolean(KEY_VOICE, true),
            nightMapMode = prefs.getBoolean(KEY_NIGHT_MAP, true),
            forwardExternalMaps = prefs.getBoolean(KEY_FORWARD_MAPS, true),
            forwardIncomingCalls = prefs.getBoolean(KEY_FORWARD_CALLS, false),
            autoDismissPreviousCard = prefs.getBoolean(KEY_AUTO_DISMISS, true),
            alertAt500m = prefs.getBoolean(KEY_ALERT_500, true),
            alertAt200m = prefs.getBoolean(KEY_ALERT_200, true),
            alertAt50m = prefs.getBoolean(KEY_ALERT_50, true)
        )
    }

    fun saveSettings(settings: AppSettings) {
        prefs.edit()
            .putString(KEY_DISPLAY_MODE, settings.bandDisplayMode.name)
            .putBoolean(KEY_VOICE, settings.voiceGuidanceEnabled)
            .putBoolean(KEY_NIGHT_MAP, settings.nightMapMode)
            .putBoolean(KEY_FORWARD_MAPS, settings.forwardExternalMaps)
            .putBoolean(KEY_FORWARD_CALLS, settings.forwardIncomingCalls)
            .putBoolean(KEY_AUTO_DISMISS, settings.autoDismissPreviousCard)
            .putBoolean(KEY_ALERT_500, settings.alertAt500m)
            .putBoolean(KEY_ALERT_200, settings.alertAt200m)
            .putBoolean(KEY_ALERT_50, settings.alertAt50m)
            .apply()
    }

    fun loadSavedPlaces(): List<PlaceResult> = loadPlaceList(KEY_SAVED_PLACES)

    fun toggleSavedPlace(place: PlaceResult): List<PlaceResult> {
        val current = loadSavedPlaces().toMutableList()
        val existingIdx = current.indexOfFirst { it.id == place.id || it.name == place.name }
        if (existingIdx >= 0) {
            current.removeAt(existingIdx)
        } else {
            current.add(0, place)
        }
        val trimmed = current.take(20)
        savePlaceList(KEY_SAVED_PLACES, trimmed)
        return trimmed
    }

    fun loadRecentSearches(): List<PlaceResult> = loadPlaceList(KEY_RECENT_SEARCHES)

    fun addRecentSearch(place: PlaceResult): List<PlaceResult> {
        val current = loadRecentSearches().toMutableList()
        current.removeAll { it.id == place.id || it.name == place.name }
        current.add(0, place)
        val trimmed = current.take(10)
        savePlaceList(KEY_RECENT_SEARCHES, trimmed)
        return trimmed
    }

    fun clearRecentSearches() {
        prefs.edit().remove(KEY_RECENT_SEARCHES).apply()
    }

    private fun loadPlaceList(key: String): List<PlaceResult> {
        val raw = prefs.getString(key, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        PlaceResult(
                            id = o.optString("id"),
                            name = o.optString("name"),
                            subtitle = o.optString("subtitle"),
                            location = LatLng(o.getDouble("lat"), o.getDouble("lon")),
                            category = o.optString("category")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun savePlaceList(key: String, list: List<PlaceResult>) {
        val arr = JSONArray()
        list.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("subtitle", p.subtitle)
                    put("lat", p.location.latitude)
                    put("lon", p.location.longitude)
                    put("category", p.category)
                }
            )
        }
        prefs.edit().putString(key, arr.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "bandnav_prefs"
        private const val KEY_DISPLAY_MODE = "display_mode"
        private const val KEY_VOICE = "voice_enabled"
        private const val KEY_NIGHT_MAP = "night_map"
        private const val KEY_FORWARD_MAPS = "forward_maps"
        private const val KEY_FORWARD_CALLS = "forward_calls"
        private const val KEY_AUTO_DISMISS = "auto_dismiss"
        private const val KEY_ALERT_500 = "alert_500"
        private const val KEY_ALERT_200 = "alert_200"
        private const val KEY_ALERT_50 = "alert_50"
        private const val KEY_SAVED_PLACES = "saved_places"
        private const val KEY_RECENT_SEARCHES = "recent_searches"
    }
}
