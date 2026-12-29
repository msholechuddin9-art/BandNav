package com.bandnav.app

import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.location.LocationManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.bandnav.app.core.AppSettings
import com.bandnav.app.core.BandDisplayMode
import com.bandnav.app.core.BandFormatter
import com.bandnav.app.core.DemoRouteProvider
import com.bandnav.app.core.LatLng
import com.bandnav.app.core.NavRoute
import com.bandnav.app.core.NavigationSnapshot
import com.bandnav.app.core.PlaceResult
import com.bandnav.app.core.PoiCategory
import com.bandnav.app.core.TravelMode
import com.bandnav.app.data.NavigationRepository
import com.bandnav.app.data.SettingsStore
import com.bandnav.app.service.BandNotificationDispatcher
import com.bandnav.app.service.NavigationService
import com.bandnav.app.service.NavigationSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MainUiState(
    val settings: AppSettings = AppSettings(),
    val selectedMode: TravelMode = TravelMode.MOTORBIKE,
    val mapCenter: LatLng = LatLng(-6.175392, 106.827153), // Monas, Jakarta default
    val userLocation: LatLng? = null,
    val selectedPlace: PlaceResult? = null,
    val previewRoute: NavRoute? = null,
    val searchQuery: String = "",
    val searchResults: List<PlaceResult> = emptyList(),
    val savedPlaces: List<PlaceResult> = emptyList(),
    val recentSearches: List<PlaceResult> = emptyList(),
    val isLoadingSearch: Boolean = false,
    val isLoadingRoute: Boolean = false,
    val message: String? = null,
    val followTrigger: Int = 0
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val settingsStore = SettingsStore(application)
    private val repository = NavigationRepository()

    private val _uiState = MutableStateFlow(
        MainUiState(
            settings = settingsStore.loadSettings(),
            savedPlaces = settingsStore.loadSavedPlaces(),
            recentSearches = settingsStore.loadRecentSearches()
        )
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    val navSnapshot: StateFlow<NavigationSnapshot> = NavigationSession.snapshot

    @SuppressLint("MissingPermission")
    fun refreshLastKnownLocation(hasPermission: Boolean) {
        if (!hasPermission) return
        val lm = getApplication<Application>().getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val loc = runCatching {
            lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
        }.getOrNull() ?: return

        val pos = LatLng(loc.latitude, loc.longitude)
        _uiState.update {
            it.copy(
                userLocation = pos,
                mapCenter = pos,
                followTrigger = it.followTrigger + 1
            )
        }
    }

    fun recenter() {
        val target = navSnapshot.value.currentLocation ?: _uiState.value.userLocation ?: _uiState.value.mapCenter
        _uiState.update {
            it.copy(
                mapCenter = target,
                followTrigger = it.followTrigger + 1
            )
        }
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun searchPlaces() {
        val query = _uiState.value.searchQuery.trim()
        if (query.length < 2) {
            _uiState.update { it.copy(message = "Ketik minimal 2 karakter untuk mencari lokasi.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingSearch = true, message = null) }
            val result = repository.searchPlaces(query, _uiState.value.userLocation ?: _uiState.value.mapCenter)
            result.onSuccess { list ->
                _uiState.update {
                    it.copy(
                        isLoadingSearch = false,
                        searchResults = list,
                        message = if (list.isEmpty()) "Lokasi tidak ditemukan." else null
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoadingSearch = false,
                        message = "Gagal mencari: ${err.message}"
                    )
                }
            }
        }
    }

    fun searchNearbyPoi(category: PoiCategory) {
        val center = _uiState.value.userLocation ?: _uiState.value.mapCenter
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingSearch = true, message = "Mencari ${category.label} terdekat...") }
            val result = repository.fetchNearbyPois(center, category)
            result.onSuccess { list ->
                _uiState.update {
                    it.copy(
                        isLoadingSearch = false,
                        searchResults = list,
                        message = if (list.isEmpty()) "${category.label} tidak ditemukan di sekitar." else "${list.size} ${category.label} ditemukan."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoadingSearch = false,
                        message = "Gagal memuat POI: ${err.message}"
                    )
                }
            }
        }
    }

    fun selectDestination(place: PlaceResult) {
        val updatedRecents = settingsStore.addRecentSearch(place)
        _uiState.update {
            it.copy(
                selectedPlace = place,
                searchResults = emptyList(),
                recentSearches = updatedRecents,
                mapCenter = place.location,
                followTrigger = it.followTrigger + 1
            )
        }
        calculateRouteTo(place)
    }

    fun selectMapPoint(location: LatLng, label: String = "Titik Peta") {
        val place = PlaceResult(
            id = "pin_${location.latitude}_${location.longitude}",
            name = label,
            subtitle = String.format("%.4f, %.4f", location.latitude, location.longitude),
            location = location
        )
        _uiState.update {
            it.copy(
                selectedPlace = place,
                searchResults = emptyList(),
                mapCenter = location
            )
        }
        calculateRouteTo(place)
    }

    fun selectTravelMode(mode: TravelMode) {
        _uiState.update { it.copy(selectedMode = mode) }
        val dest = _uiState.value.selectedPlace
        if (dest != null) {
            calculateRouteTo(dest)
        }
    }

    private fun calculateRouteTo(place: PlaceResult) {
        val origin = _uiState.value.userLocation ?: _uiState.value.mapCenter
        val mode = _uiState.value.selectedMode
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingRoute = true, message = "Menghitung rute ${mode.label}...") }
            val res = repository.calculateRoute(origin, place.location, mode, place.name)
            res.onSuccess { route ->
                _uiState.update {
                    it.copy(
                        isLoadingRoute = false,
                        previewRoute = route,
                        followTrigger = it.followTrigger + 1,
                        message = null
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoadingRoute = false,
                        message = "Gagal hitung rute: ${err.message}. Kamu tetap bisa coba Mode Simulasi."
                    )
                }
            }
        }
    }

    fun startNavigation() {
        val route = _uiState.value.previewRoute ?: return
        NavigationService.start(getApplication(), route)
    }

    fun startSimulation() {
        val route = _uiState.value.previewRoute
            ?: DemoRouteProvider.jakartaDemoRoute(_uiState.value.selectedMode)
        _uiState.update {
            it.copy(
                previewRoute = route,
                mapCenter = route.geometry.firstOrNull() ?: it.mapCenter,
                followTrigger = it.followTrigger + 1,
                message = "Simulasi dimulai! Lihat notifikasi di Huawei Band 8/9."
            )
        }
        NavigationService.startSimulation(getApplication(), route)
    }

    fun stopNavigation() {
        NavigationService.stop(getApplication())
    }

    fun sendTestNotificationToBand() {
        val settings = _uiState.value.settings
        val payload = BandFormatter.formatTestCard(settings.bandDisplayMode)
        NavigationSession.publishBandPreview(payload)
        val sent = BandNotificationDispatcher.postBandAlert(
            context = getApplication(),
            payload = payload,
            autoDismissPrevious = settings.autoDismissPreviousCard
        )
        _uiState.update {
            it.copy(
                message = if (sent) {
                    "Notifikasi tes terkirim! Cek layar Huawei Band 8/9."
                } else {
                    "Izin notifikasi belum aktif. Aktifkan di Pengaturan."
                }
            )
        }
    }

    fun toggleSavedPlace(place: PlaceResult) {
        val updated = settingsStore.toggleSavedPlace(place)
        _uiState.update { it.copy(savedPlaces = updated) }
    }

    fun clearRecentSearches() {
        settingsStore.clearRecentSearches()
        _uiState.update { it.copy(recentSearches = emptyList(), message = "Riwayat pencarian dibersihkan.") }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val next = transform(_uiState.value.settings)
        settingsStore.saveSettings(next)
        _uiState.update { it.copy(settings = next) }
    }

    fun setBandDisplayMode(mode: BandDisplayMode) {
        updateSettings { it.copy(bandDisplayMode = mode) }
    }

    fun clearPreviewRoute() {
        _uiState.update { it.copy(previewRoute = null, selectedPlace = null, message = null) }
    }

    fun dismissMessage() {
        _uiState.update { it.copy(message = null) }
    }
}
