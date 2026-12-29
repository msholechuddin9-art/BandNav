package com.bandnav.app.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.PowerManager
import android.speech.tts.TextToSpeech
import androidx.core.content.ContextCompat
import com.bandnav.app.core.AppSettings
import com.bandnav.app.core.BandAlertScheduler
import com.bandnav.app.core.BandFormatter
import com.bandnav.app.core.DemoRouteProvider
import com.bandnav.app.core.GeoMath
import com.bandnav.app.core.LatLng
import com.bandnav.app.core.ManeuverType
import com.bandnav.app.core.NavRoute
import com.bandnav.app.core.NavStatus
import com.bandnav.app.core.RouteStep
import com.bandnav.app.data.NavigationRepository
import com.bandnav.app.data.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

class NavigationService : Service(), LocationListener, TextToSpeech.OnInitListener {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val alertScheduler = BandAlertScheduler()
    private val repository = NavigationRepository()

    private lateinit var settingsStore: SettingsStore
    private var locationManager: LocationManager? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    private var activeRoute: NavRoute? = null
    private var isSimulation = false
    private var simulationJob: Job? = null
    private var lastPolylineIdx = 0
    private var lastStepIdx = 0
    private var lastRerouteMs = 0L
    private var lastLocation: LatLng? = null

    override fun onCreate() {
        super.onCreate()
        settingsStore = SettingsStore(this)
        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        BandNotificationDispatcher.ensureChannels(this)
        tts = TextToSpeech(this, this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val route = NavigationSession.pendingRoute ?: return stopSafely()
                startGuidance(route, simulate = false)
            }
            ACTION_START_SIMULATION -> {
                val route = NavigationSession.pendingRoute ?: DemoRouteProvider.jakartaDemoRoute()
                startGuidance(route, simulate = true)
            }
            ACTION_STOP -> {
                stopSafely()
            }
            else -> {
                if (activeRoute == null) stopSafely()
            }
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val idRes = tts?.setLanguage(Locale("id", "ID"))
            if (idRes == TextToSpeech.LANG_MISSING_DATA || idRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts?.setLanguage(Locale.ENGLISH)
            }
            tts?.setSpeechRate(1.0f)
            ttsReady = true
        }
    }

    private fun startGuidance(route: NavRoute, simulate: Boolean) {
        simulationJob?.cancel()
        stopLocationUpdates()

        activeRoute = route
        isSimulation = simulate
        lastPolylineIdx = 0
        lastStepIdx = 0
        lastRerouteMs = 0L
        alertScheduler.reset()

        val initialPos = route.geometry.firstOrNull() ?: route.destination
        val ongoing = BandNotificationDispatcher.buildOngoingNotification(
            context = this,
            title = "Navigasi dimulai",
            body = "Menuju ${route.destinationName}",
            isSimulation = simulate
        )
        val startedFg = if (simulate && !hasLocationPermission()) {
            false
        } else {
            startForegroundSafely(ongoing)
        }
        if (!startedFg && !simulate) {
            NavigationSession.update {
                it.copy(
                    status = NavStatus.IDLE,
                    statusMessage = "Aktifkan izin Lokasi untuk menjalankan navigasi GPS di latar belakang."
                )
            }
            stopSelf()
            return
        }
        if (startedFg) {
            acquireWakeLock()
        }

        NavigationSession.update {
            it.copy(
                status = if (simulate) NavStatus.SIMULATING else NavStatus.NAVIGATING,
                route = route,
                currentLocation = initialPos,
                currentStepIndex = 0,
                remainingDistanceMeters = route.totalDistanceMeters,
                remainingDurationSeconds = route.totalDurationSeconds,
                etaClockText = GeoMath.formatEtaClock(route.totalDurationSeconds),
                isOffRoute = false,
                statusMessage = if (simulate) "Simulasi aktif — cek notifikasi di Band 8/9" else "Navigasi aktif"
            )
        }

        if (simulate) {
            startSimulationLoop(route)
        } else {
            val hasLoc = startLocationUpdates()
            if (!hasLoc) {
                NavigationSession.update {
                    it.copy(statusMessage = "Izin lokasi belum aktif. Aktifkan lokasi atau gunakan Simulasi.")
                }
            }
            processLocationUpdate(initialPos, 0f, forceInitial = true)
        }
    }

    private fun startForegroundSafely(notification: android.app.Notification): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                if (!hasLocationPermission()) return false
                startForeground(
                    BandNotificationDispatcher.ID_ONGOING,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                )
            } else {
                startForeground(BandNotificationDispatcher.ID_ONGOING, notification)
            }
            true
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalStateException) {
            false
        }
    }

    @SuppressLint("MissingPermission")
    private fun startLocationUpdates(): Boolean {
        if (!hasLocationPermission()) return false
        val lm = locationManager ?: return false
        var registered = false
        runCatching {
            if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1500L, 4f, this)
                registered = true
            }
        }
        runCatching {
            if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 3000L, 8f, this)
                registered = true
            }
        }
        runCatching {
            val last = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            if (last != null) {
                processLocationUpdate(LatLng(last.latitude, last.longitude), last.bearing)
            }
        }
        return registered
    }

    private fun stopLocationUpdates() {
        runCatching { locationManager?.removeUpdates(this) }
    }

    private fun startSimulationLoop(route: NavRoute) {
        val samples = GeoMath.samplePolyline(route.geometry, stepMeters = 55.0)
        simulationJob = scope.launch {
            for (i in samples.indices) {
                if (!isActive) break
                val pos = samples[i]
                val next = samples.getOrNull(i + 1) ?: pos
                val bearing = if (pos != next) GeoMath.bearingDegrees(pos, next) else 0f
                processLocationUpdate(pos, bearing, forceInitial = (i == 0))
                delay(1_400L)
            }
        }
    }

    override fun onLocationChanged(location: Location) {
        if (isSimulation) return
        val current = LatLng(location.latitude, location.longitude)
        val bearing = if (location.hasBearing()) {
            location.bearing
        } else {
            lastLocation?.let { GeoMath.bearingDegrees(it, current) } ?: 0f
        }
        processLocationUpdate(current, bearing)
    }

    @Deprecated("Deprecated in API 29")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

    override fun onProviderEnabled(provider: String) = Unit

    override fun onProviderDisabled(provider: String) = Unit

    private fun processLocationUpdate(pos: LatLng, bearing: Float, forceInitial: Boolean = false) {
        val route = activeRoute ?: return
        val settings = settingsStore.loadSettings()
        lastLocation = pos

        // Check off-route only in live GPS mode
        val offRouteDist = GeoMath.distanceToPolylineMeters(pos, route.geometry)
        val isOffRoute = !isSimulation && !forceInitial && offRouteDist > OFF_ROUTE_THRESHOLD_METERS
        if (isOffRoute) {
            handleOffRoute(pos, route, settings)
            return
        }

        lastPolylineIdx = GeoMath.findNearestPointIndex(pos, route.geometry, lastPolylineIdx)
        val remainingDist = GeoMath.remainingPolylineDistanceMeters(pos, route.geometry, lastPolylineIdx)
        val avgSpeedMps = if (route.totalDurationSeconds > 1.0) {
            (route.totalDistanceMeters / route.totalDurationSeconds).coerceAtLeast(1.2)
        } else 8.0
        val remainingSec = remainingDist / avgSpeedMps
        val etaClock = GeoMath.formatEtaClock(remainingSec)

        // Advance active step index cleanly
        val steps = route.steps
        if (steps.isEmpty()) return

        while (lastStepIdx < steps.lastIndex) {
            val step = steps[lastStepIdx]
            val distToThis = GeoMath.distanceMeters(pos, step.location)
            val nextStep = steps[lastStepIdx + 1]
            val distToNext = GeoMath.distanceMeters(pos, nextStep.location)
            val segLen = GeoMath.distanceMeters(step.location, nextStep.location)
            if (lastStepIdx == 0 && !forceInitial && distToThis > 20.0) {
                lastStepIdx++
                continue
            }
            val reachedTurn = distToThis <= 40.0
            val passedTurn = segLen > 30.0 && distToNext < segLen * 0.88 && distToThis > 25.0
            if (reachedTurn || passedTurn) {
                lastStepIdx++
                continue
            }
            break
        }

        val activeStep: RouteStep = steps[lastStepIdx]
        val distToTurn = GeoMath.distanceMeters(pos, activeStep.location)

        val nowMs = System.currentTimeMillis()
        val alertTag = if (forceInitial) {
            alertScheduler.shouldBuzz(activeStep, distToTurn, settings, nowMs) ?: "init"
        } else {
            alertScheduler.shouldBuzz(activeStep, distToTurn, settings, nowMs)
        }

        val bandPayload = BandFormatter.formatTurn(
            step = activeStep,
            distanceToTurnMeters = distToTurn,
            remainingDistanceMeters = remainingDist,
            etaClockText = etaClock,
            displayMode = settings.bandDisplayMode,
            shouldVibrate = alertTag != null,
            alertTag = alertTag ?: "silent",
            destinationName = route.destinationName
        )

        // Always update silent ongoing notification (no wrist spam)
        val ongoing = BandNotificationDispatcher.buildOngoingNotification(
            context = this,
            title = bandPayload.title,
            body = bandPayload.body,
            isSimulation = isSimulation
        )
        runCatching {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
            nm.notify(BandNotificationDispatcher.ID_ONGOING, ongoing)
        }

        // Only buzz Huawei Band 8/9 when hitting a milestone alert tag
        if (alertTag != null) {
            BandNotificationDispatcher.postBandAlert(
                context = this,
                payload = bandPayload,
                autoDismissPrevious = settings.autoDismissPreviousCard
            )
            if (settings.voiceGuidanceEnabled) {
                speak(BandFormatter.formatSpeechInstruction(activeStep, distToTurn))
            }
        }

        val isArrived = activeStep.maneuver == ManeuverType.ARRIVE && distToTurn <= 35.0
        NavigationSession.update {
            it.copy(
                status = when {
                    isArrived -> NavStatus.ARRIVED
                    isSimulation -> NavStatus.SIMULATING
                    else -> NavStatus.NAVIGATING
                },
                route = route,
                currentLocation = pos,
                currentBearing = bearing,
                currentStepIndex = lastStepIdx,
                distanceToNextTurnMeters = distToTurn,
                remainingDistanceMeters = remainingDist,
                remainingDurationSeconds = remainingSec,
                etaClockText = etaClock,
                latestBandPayload = bandPayload,
                isOffRoute = false,
                statusMessage = if (isArrived) "Tiba di ${route.destinationName}" else it.statusMessage
            )
        }

        if (isArrived) {
            simulationJob?.cancel()
            stopLocationUpdates()
            releaseWakeLock()
        }
    }

    private fun handleOffRoute(pos: LatLng, route: NavRoute, settings: AppSettings) {
        val now = System.currentTimeMillis()
        if (now - lastRerouteMs < REROUTE_COOLDOWN_MS) return
        lastRerouteMs = now

        val reroutePayload = BandFormatter.formatRerouting()
        BandNotificationDispatcher.postBandAlert(
            context = this,
            payload = reroutePayload,
            autoDismissPrevious = settings.autoDismissPreviousCard
        )
        if (settings.voiceGuidanceEnabled) {
            speak("Anda keluar jalur. Menghitung ulang rute.")
        }

        NavigationSession.update {
            it.copy(
                status = NavStatus.REROUTING,
                isOffRoute = true,
                currentLocation = pos,
                latestBandPayload = reroutePayload,
                statusMessage = "Keluar jalur, menghitung ulang rute..."
            )
        }

        scope.launch {
            val result = repository.calculateRoute(
                origin = pos,
                destination = route.destination,
                mode = route.mode,
                destinationName = route.destinationName
            )
            result.onSuccess { newRoute ->
                activeRoute = newRoute
                lastPolylineIdx = 0
                lastStepIdx = 0
                alertScheduler.reset()
                NavigationSession.update {
                    it.copy(
                        status = NavStatus.NAVIGATING,
                        route = newRoute,
                        isOffRoute = false,
                        statusMessage = "Rute baru siap"
                    )
                }
                processLocationUpdate(pos, 0f, forceInitial = true)
            }.onFailure { err ->
                NavigationSession.update {
                    it.copy(
                        status = NavStatus.NAVIGATING,
                        statusMessage = "Gagal hitung ulang: ${err.message}"
                    )
                }
            }
        }
    }

    private fun speak(text: String) {
        if (!ttsReady) return
        runCatching {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "bandnav_tts")
        }
    }

    private fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
        return fine == PackageManager.PERMISSION_GRANTED || coarse == PackageManager.PERMISSION_GRANTED
    }

    private fun acquireWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) return
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "BandNav::GuidanceLock").apply {
                acquire(2 * 60 * 60 * 1000L) // Max 2 hours safety timeout
            }
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
    }

    private fun stopSafely(): Int {
        simulationJob?.cancel()
        stopLocationUpdates()
        releaseWakeLock()
        BandNotificationDispatcher.clearAlertCards(this)
        activeRoute = null
        NavigationSession.reset()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        simulationJob?.cancel()
        stopLocationUpdates()
        releaseWakeLock()
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.bandnav.app.action.START"
        const val ACTION_START_SIMULATION = "com.bandnav.app.action.START_SIMULATION"
        const val ACTION_STOP = "com.bandnav.app.action.STOP"

        private const val OFF_ROUTE_THRESHOLD_METERS = 60.0
        private const val REROUTE_COOLDOWN_MS = 18_000L

        fun start(context: Context, route: NavRoute) {
            NavigationSession.pendingRoute = route
            val intent = Intent(context, NavigationService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun startSimulation(context: Context, route: NavRoute) {
            NavigationSession.pendingRoute = route
            val intent = Intent(context, NavigationService::class.java).apply {
                action = ACTION_START_SIMULATION
            }
            val hasLoc = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED

            if (hasLoc || Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ContextCompat.startForegroundService(context, intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.startService(Intent(context, NavigationService::class.java).apply {
                action = ACTION_STOP
            })
        }
    }
}
