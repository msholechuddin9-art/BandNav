package com.bandnav.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BandFormatterTest {
    private val sampleStep = RouteStep(
        index = 1,
        maneuver = ManeuverType.TURN_RIGHT,
        location = LatLng(-6.175, 106.827),
        streetName = "Jalan Jenderal Sudirman Kavling Panjang Sekali",
        distanceMeters = 200.0,
        durationSeconds = 25.0,
        instruction = "Belok kanan ke Jl. Jenderal Sudirman"
    )

    @Test
    fun compactModeTruncatesLongStreetNameForBandScreen() {
        val payload = BandFormatter.formatTurn(
            step = sampleStep,
            distanceToTurnMeters = 200.0,
            remainingDistanceMeters = 1800.0,
            etaClockText = "10:15",
            displayMode = BandDisplayMode.COMPACT,
            shouldVibrate = true,
            alertTag = "t1"
        )
        assertEquals("↱ 200 m • Belok kanan", payload.title)
        assertTrue("Street must be truncated for Band 8/9 width", payload.body.length <= 26)
        assertTrue(payload.body.endsWith("…"))
    }

    @Test
    fun detailedModeIncludesEtaAndRemainingDistance() {
        val payload = BandFormatter.formatTurn(
            step = sampleStep,
            distanceToTurnMeters = 150.0,
            remainingDistanceMeters = 2400.0,
            etaClockText = "14:40",
            displayMode = BandDisplayMode.DETAILED,
            shouldVibrate = true,
            alertTag = "t2"
        )
        assertTrue(payload.body.contains("Sisa 2,4 km"))
        assertTrue(payload.body.contains("Tiba 14:40"))
    }

    @Test
    fun roundaboutIncludesExitNumber() {
        val step = sampleStep.copy(
            maneuver = ManeuverType.ROUNDABOUT,
            roundaboutExit = 2,
            streetName = "Jl. Imam Bonjol"
        )
        val payload = BandFormatter.formatTurn(
            step = step,
            distanceToTurnMeters = 100.0,
            remainingDistanceMeters = 500.0,
            etaClockText = "11:00",
            displayMode = BandDisplayMode.COMPACT,
            shouldVibrate = true,
            alertTag = "r1"
        )
        assertTrue(payload.title.contains("Keluar ke-2"))
        assertEquals("⟳", payload.arrow)
    }

    @Test
    fun speechInstructionSoundsNaturalInIndonesian() {
        val speech = BandFormatter.formatSpeechInstruction(
            step = sampleStep.copy(streetName = "Jl. Thamrin"),
            distanceMeters = 200.0
        )
        assertEquals("Dalam 200 m, belok kanan ke Jl. Thamrin", speech)
    }
}
