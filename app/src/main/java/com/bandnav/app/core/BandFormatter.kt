package com.bandnav.app.core

/**
 * Formats turn-by-turn instructions specifically for the 1.47" rectangular AMOLED
 * display of Huawei Band 8 & Huawei Band 9 (194 x 368 px).
 *
 * Uses crisp Unicode directional arrows that render natively in Huawei Health
 * notification cards without needing custom watch apps or bitmaps.
 */
object BandFormatter {
    private const val MAX_STREET_LENGTH = 26

    fun formatTurn(
        step: RouteStep,
        distanceToTurnMeters: Double,
        remainingDistanceMeters: Double,
        etaClockText: String,
        displayMode: BandDisplayMode,
        shouldVibrate: Boolean,
        alertTag: String,
        destinationName: String = ""
    ): BandNotificationPayload {
        val isArrival = step.maneuver == ManeuverType.ARRIVE ||
            (step.maneuver == ManeuverType.ARRIVE && distanceToTurnMeters <= 35.0)
        val distText = if (isArrival) "Tiba" else GeoMath.formatDistance(distanceToTurnMeters)
        val streetClean = cleanStreetName(
            if (isArrival && destinationName.isNotBlank()) destinationName else step.streetName
        )

        val arrow = step.maneuver.arrow
        val actionLabel = if (step.maneuver == ManeuverType.ROUNDABOUT && step.roundaboutExit != null) {
            "Keluar ke-${step.roundaboutExit}"
        } else {
            step.maneuver.shortLabel
        }

        val title = if (isArrival) {
            "$arrow Tiba di tujuan"
        } else {
            "$arrow $distText • $actionLabel"
        }

        val body = when (displayMode) {
            BandDisplayMode.COMPACT -> {
                if (isArrival) {
                    streetClean.ifBlank { "Perjalanan selesai" }
                } else {
                    val left = GeoMath.formatDistance(remainingDistanceMeters)
                    if (streetClean.isNotBlank()) "$streetClean" else "Sisa $left • Tiba $etaClockText"
                }
            }
            BandDisplayMode.DETAILED -> {
                if (isArrival) {
                    "Tujuan: ${streetClean.ifBlank { "Selesai" }}"
                } else {
                    val line1 = if (streetClean.isNotBlank()) streetClean else step.instruction
                    val left = GeoMath.formatDistance(remainingDistanceMeters)
                    val meta = if (etaClockText.isNotBlank()) {
                        "Sisa $left • Tiba $etaClockText"
                    } else {
                        "Sisa $left"
                    }
                    "$line1\n$meta"
                }
            }
        }

        return BandNotificationPayload(
            title = title,
            body = body,
            arrow = arrow,
            distanceText = distText,
            streetText = streetClean.ifBlank { actionLabel },
            etaText = etaClockText,
            shouldVibrate = shouldVibrate,
            alertTag = alertTag,
            isArrival = isArrival
        )
    }

    fun formatRerouting(): BandNotificationPayload = BandNotificationPayload(
        title = "⟳ Hitung ulang rute",
        body = "Anda keluar jalur, mencari rute baru...",
        arrow = "⟳",
        distanceText = "...",
        streetText = "Mencari rute baru",
        etaText = "",
        shouldVibrate = true,
        alertTag = "reroute"
    )

    fun formatTestCard(displayMode: BandDisplayMode): BandNotificationPayload {
        val sampleStep = RouteStep(
            index = 1,
            maneuver = ManeuverType.TURN_RIGHT,
            location = LatLng(-6.1754, 106.8272),
            streetName = "Jl. M.H. Thamrin",
            distanceMeters = 200.0,
            durationSeconds = 30.0,
            instruction = "Belok kanan ke Jl. M.H. Thamrin"
        )
        return formatTurn(
            step = sampleStep,
            distanceToTurnMeters = 200.0,
            remainingDistanceMeters = 2_400.0,
            etaClockText = "14:35",
            displayMode = displayMode,
            shouldVibrate = true,
            alertTag = "test_${System.currentTimeMillis()}"
        )
    }

    fun formatExternalTurn(
        maneuver: ManeuverType,
        distanceText: String,
        streetOrBody: String,
        sourceAppLabel: String,
        displayMode: BandDisplayMode
    ): BandNotificationPayload {
        val isArrival = maneuver == ManeuverType.ARRIVE
        val cleanStreet = cleanStreetName(streetOrBody)
        val title = if (isArrival) {
            "${maneuver.arrow} Tiba di tujuan"
        } else if (distanceText.isNotBlank()) {
            "${maneuver.arrow} $distanceText • ${maneuver.shortLabel}"
        } else {
            "${maneuver.arrow} ${maneuver.shortLabel}"
        }
        val body = when (displayMode) {
            BandDisplayMode.COMPACT -> cleanStreet.ifBlank { sourceAppLabel }
            BandDisplayMode.DETAILED -> {
                if (cleanStreet.isNotBlank()) "$cleanStreet\nVia $sourceAppLabel" else "Via $sourceAppLabel"
            }
        }
        return BandNotificationPayload(
            title = title,
            body = body,
            arrow = maneuver.arrow,
            distanceText = distanceText.ifBlank { maneuver.shortLabel },
            streetText = cleanStreet.ifBlank { sourceAppLabel },
            etaText = "",
            shouldVibrate = true,
            alertTag = "ext_${maneuver.name}_${distanceText}_${cleanStreet.take(12)}",
            isArrival = isArrival
        )
    }

    fun formatIncomingCall(appName: String, callerName: String): BandNotificationPayload {
        val caller = callerName.trim().ifBlank { "Pemanggil tidak dikenal" }.take(32)
        return BandNotificationPayload(
            title = "📞 Panggilan $appName",
            body = caller,
            arrow = "📞",
            distanceText = appName,
            streetText = caller,
            etaText = "",
            shouldVibrate = true,
            alertTag = "call_${appName}_$caller",
            isCall = true
        )
    }

    fun formatSpeechInstruction(step: RouteStep, distanceMeters: Double): String {
        if (step.maneuver == ManeuverType.ARRIVE) {
            return "Anda telah tiba di tujuan."
        }
        val prefix = when {
            distanceMeters <= 30.0 -> "Sekarang, "
            distanceMeters < 1000.0 -> "Dalam ${GeoMath.formatDistance(distanceMeters)}, "
            else -> "Dalam ${GeoMath.formatDistance(distanceMeters)}, "
        }
        val action = if (step.maneuver == ManeuverType.ROUNDABOUT && step.roundaboutExit != null) {
            "di bundaran ambil jalan keluar ke ${step.roundaboutExit}"
        } else {
            step.maneuver.speechPrefix.lowercase()
        }
        val street = step.streetName.trim()
        return if (street.isNotBlank() && street.lowercase() != "jalan tanpa nama") {
            "$prefix$action ke $street"
        } else {
            "$prefix$action"
        }
    }

    fun cleanStreetName(raw: String): String {
        val normalized = raw
            .replace(Regex("\\s+"), " ")
            .trim()
            .removePrefix("ke ")
            .removePrefix("menuju ")
        return if (normalized.length <= MAX_STREET_LENGTH) {
            normalized
        } else {
            normalized.take(MAX_STREET_LENGTH - 1).trimEnd() + "…"
        }
    }
}
