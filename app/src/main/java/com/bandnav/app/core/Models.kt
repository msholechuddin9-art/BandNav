package com.bandnav.app.core

data class LatLng(
    val latitude: Double,
    val longitude: Double
)

enum class TravelMode(
    val label: String,
    val osrmProfile: String,
    val speedFactor: Double,
    val iconSymbol: String
) {
    MOTORBIKE("Motor", "driving", 1.08, "🏍"),
    CAR("Mobil", "driving", 1.0, "🚗"),
    BICYCLE("Sepeda", "bike", 1.0, "🚲"),
    WALKING("Jalan", "foot", 1.0, "🚶")
}

enum class PoiCategory(
    val label: String,
    val amenityQuery: String,
    val symbol: String
) {
    FUEL("SPBU", "fuel", "⛽"),
    PARKING("Parkir", "parking", "🅿"),
    ATM("ATM", "atm", "💳"),
    CAFE("Kafe", "cafe", "☕"),
    HOSPITAL("RS", "hospital", "🏥"),
    PHARMACY("Apotek", "pharmacy", "💊")
}

data class PlaceResult(
    val id: String,
    val name: String,
    val subtitle: String,
    val location: LatLng,
    val category: String = ""
)

enum class ManeuverType(
    val arrow: String,
    val shortLabel: String,
    val speechPrefix: String
) {
    DEPART("↑", "Mulai", "Mulai perjalanan"),
    STRAIGHT("↑", "Lurus", "Lurus terus"),
    SLIGHT_RIGHT("↗", "Serong kanan", "Ambil serong kanan"),
    TURN_RIGHT("↱", "Belok kanan", "Belok kanan"),
    SHARP_RIGHT("⤴", "Tajam kanan", "Belok tajam ke kanan"),
    SLIGHT_LEFT("↖", "Serong kiri", "Ambil serong kiri"),
    TURN_LEFT("↰", "Belok kiri", "Belok kiri"),
    SHARP_LEFT("⤵", "Tajam kiri", "Belok tajam ke kiri"),
    UTURN_RIGHT("↻", "Putar balik", "Putar balik ke kanan"),
    UTURN_LEFT("↶", "Putar balik", "Putar balik ke kiri"),
    ROUNDABOUT("⟳", "Bundaran", "Masuk bundaran"),
    MERGE("⇡", "Gabung", "Gabung jalur"),
    FORK_RIGHT("↗", "Ambil kanan", "Tetap di jalur kanan"),
    FORK_LEFT("↖", "Ambil kiri", "Tetap di jalur kiri"),
    ARRIVE("⚑", "Tiba", "Anda telah tiba di tujuan")
}

data class RouteStep(
    val index: Int,
    val maneuver: ManeuverType,
    val location: LatLng,
    val streetName: String,
    val distanceMeters: Double,
    val durationSeconds: Double,
    val instruction: String,
    val roundaboutExit: Int? = null
)

data class NavRoute(
    val mode: TravelMode,
    val destinationName: String,
    val destination: LatLng,
    val geometry: List<LatLng>,
    val steps: List<RouteStep>,
    val totalDistanceMeters: Double,
    val totalDurationSeconds: Double,
    val isDemo: Boolean = false
)

enum class BandDisplayMode(val label: String, val description: String) {
    COMPACT("Ringkas (Band 8/9)", "2 baris besar agar tidak terpotong di layar 1,47\""),
    DETAILED("Lengkap (ETA & Jalan)", "Sertakan nama jalan, sisa jarak, dan jam tiba")
}

data class BandNotificationPayload(
    val title: String,
    val body: String,
    val arrow: String,
    val distanceText: String,
    val streetText: String,
    val etaText: String,
    val shouldVibrate: Boolean,
    val alertTag: String,
    val isArrival: Boolean = false,
    val isCall: Boolean = false
)

enum class NavStatus {
    IDLE,
    NAVIGATING,
    SIMULATING,
    REROUTING,
    ARRIVED
}

data class NavigationSnapshot(
    val status: NavStatus = NavStatus.IDLE,
    val route: NavRoute? = null,
    val currentLocation: LatLng? = null,
    val currentBearing: Float = 0f,
    val currentStepIndex: Int = 0,
    val distanceToNextTurnMeters: Double = 0.0,
    val remainingDistanceMeters: Double = 0.0,
    val remainingDurationSeconds: Double = 0.0,
    val etaClockText: String = "",
    val latestBandPayload: BandNotificationPayload? = null,
    val statusMessage: String = "",
    val isOffRoute: Boolean = false
)

data class AppSettings(
    val bandDisplayMode: BandDisplayMode = BandDisplayMode.COMPACT,
    val voiceGuidanceEnabled: Boolean = true,
    val nightMapMode: Boolean = true,
    val forwardExternalMaps: Boolean = true,
    val forwardIncomingCalls: Boolean = false,
    val autoDismissPreviousCard: Boolean = true,
    val alertAt500m: Boolean = true,
    val alertAt200m: Boolean = true,
    val alertAt50m: Boolean = true,
    val minAlertIntervalMs: Long = 6_000L
)
