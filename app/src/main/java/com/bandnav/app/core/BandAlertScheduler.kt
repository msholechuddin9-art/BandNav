package com.bandnav.app.core

/**
 * Decides when to buzz the Huawei Band 8/9 so the user receives timely turn
 * notifications without wrist vibration spam every GPS tick.
 */
class BandAlertScheduler {
    enum class AlertBucket(val maxMeters: Double, val label: String) {
        NOW(30.0, "now"),
        M50(75.0, "50m"),
        M200(240.0, "200m"),
        M500(560.0, "500m"),
        FAR(Double.MAX_VALUE, "far")
    }

    private var lastStepIndex: Int = -1
    private var lastBucket: AlertBucket? = null
    private var lastAlertTimeMs: Long = 0L
    private var arrivalAlertSent: Boolean = false

    fun reset() {
        lastStepIndex = -1
        lastBucket = null
        lastAlertTimeMs = 0L
        arrivalAlertSent = false
    }

    /**
     * Returns a non-null alert tag if the Band 8/9 should vibrate now, or null if
     * only the silent persistent phone notification should be updated.
     */
    fun shouldBuzz(
        step: RouteStep,
        distanceToTurnMeters: Double,
        settings: AppSettings,
        nowMs: Long
    ): String? {
        if (step.maneuver == ManeuverType.ARRIVE && distanceToTurnMeters <= 35.0) {
            if (arrivalAlertSent) return null
            arrivalAlertSent = true
            lastStepIndex = step.index
            lastAlertTimeMs = nowMs
            return "arrive_${step.index}"
        }

        val bucket = resolveBucket(distanceToTurnMeters, settings)

        // New step always triggers once (subject to small debounce)
        val isNewStep = step.index != lastStepIndex
        if (isNewStep) {
            val elapsed = nowMs - lastAlertTimeMs
            if (lastAlertTimeMs != 0L && elapsed < 1_500L && bucket == AlertBucket.FAR) {
                return null
            }
            lastStepIndex = step.index
            lastBucket = bucket
            lastAlertTimeMs = nowMs
            return "step_${step.index}_${bucket.label}"
        }

        // Same step: only buzz when entering a closer enabled milestone bucket
        val prev = lastBucket ?: AlertBucket.FAR
        if (bucket.ordinal >= prev.ordinal) {
            return null
        }

        // Respect minimum interval unless it's the immediate turn alert
        val elapsed = nowMs - lastAlertTimeMs
        if (bucket != AlertBucket.NOW && elapsed < settings.minAlertIntervalMs) {
            return null
        }

        lastBucket = bucket
        lastAlertTimeMs = nowMs
        return "step_${step.index}_${bucket.label}"
    }

    private fun resolveBucket(distanceMeters: Double, settings: AppSettings): AlertBucket {
        return when {
            distanceMeters <= AlertBucket.NOW.maxMeters -> AlertBucket.NOW
            settings.alertAt50m && distanceMeters <= AlertBucket.M50.maxMeters -> AlertBucket.M50
            settings.alertAt200m && distanceMeters <= AlertBucket.M200.maxMeters -> AlertBucket.M200
            settings.alertAt500m && distanceMeters <= AlertBucket.M500.maxMeters -> AlertBucket.M500
            else -> AlertBucket.FAR
        }
    }
}
