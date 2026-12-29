package com.bandnav.app.core

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class BandAlertSchedulerTest {
    private val step = RouteStep(
        index = 1,
        maneuver = ManeuverType.TURN_LEFT,
        location = LatLng(-6.175, 106.827),
        streetName = "Jl. Thamrin",
        distanceMeters = 700.0,
        durationSeconds = 60.0,
        instruction = "Belok kiri"
    )

    @Test
    fun alertsOnlyAtMilestonesAndSuppressesSpam() {
        val scheduler = BandAlertScheduler()
        val settings = AppSettings(minAlertIntervalMs = 5_000L)

        // New step triggers once
        assertNotNull(scheduler.shouldBuzz(step, 700.0, settings, nowMs = 1_000L))
        // Repeated GPS tick in FAR bucket suppressed
        assertNull(scheduler.shouldBuzz(step, 650.0, settings, nowMs = 2_500L))
        // Entering 500m bucket before cooldown suppressed
        assertNull(scheduler.shouldBuzz(step, 500.0, settings, nowMs = 3_000L))
        // Entering 500m bucket after cooldown alerts
        assertNotNull(scheduler.shouldBuzz(step, 480.0, settings, nowMs = 7_000L))
        // Still inside 500m bucket suppressed
        assertNull(scheduler.shouldBuzz(step, 350.0, settings, nowMs = 15_000L))
        // 200m bucket alerts
        assertNotNull(scheduler.shouldBuzz(step, 190.0, settings, nowMs = 20_000L))
        // Immediate turn alert bypasses cooldown
        assertNotNull(scheduler.shouldBuzz(step, 20.0, settings, nowMs = 21_000L))
    }

    @Test
    fun arrivalAlertsOnlyOnce() {
        val scheduler = BandAlertScheduler()
        val settings = AppSettings()
        val arrive = step.copy(index = 5, maneuver = ManeuverType.ARRIVE)

        assertNotNull(scheduler.shouldBuzz(arrive, 15.0, settings, nowMs = 10_000L))
        assertNull(scheduler.shouldBuzz(arrive, 5.0, settings, nowMs = 12_000L))
    }
}
