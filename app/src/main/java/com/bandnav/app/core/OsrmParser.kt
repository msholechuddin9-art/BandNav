package com.bandnav.app.core

import org.json.JSONObject

object OsrmParser {

    fun parseRoute(
        jsonBody: String,
        mode: TravelMode,
        destinationName: String,
        destination: LatLng
    ): NavRoute {
        val root = JSONObject(jsonBody)
        val code = root.optString("code", "")
        if (code != "Ok") {
            throw IllegalStateException(root.optString("message", "Rute tidak ditemukan ($code)"))
        }

        val routes = root.getJSONArray("routes")
        if (routes.length() == 0) {
            throw IllegalStateException("Tidak ada rute yang tersedia")
        }

        val routeObj = routes.getJSONObject(0)
        val rawDistance = routeObj.optDouble("distance", 0.0)
        val rawDuration = routeObj.optDouble("duration", 0.0)
        val adjustedDuration = rawDuration * mode.speedFactor

        val geometryPoints = mutableListOf<LatLng>()
        val coords = routeObj.getJSONObject("geometry").getJSONArray("coordinates")
        for (i in 0 until coords.length()) {
            val pair = coords.getJSONArray(i)
            val lon = pair.getDouble(0)
            val lat = pair.getDouble(1)
            geometryPoints.add(LatLng(lat, lon))
        }

        val stepsList = mutableListOf<RouteStep>()
        val legs = routeObj.getJSONArray("legs")
        var stepIdx = 0
        for (l in 0 until legs.length()) {
            val legSteps = legs.getJSONObject(l).getJSONArray("steps")
            for (s in 0 until legSteps.length()) {
                val stepObj = legSteps.getJSONObject(s)
                val maneuverObj = stepObj.getJSONObject("maneuver")
                val type = maneuverObj.optString("type", "")
                val modifier = maneuverObj.optString("modifier", "")
                val exit = if (maneuverObj.has("exit") && !maneuverObj.isNull("exit")) {
                    maneuverObj.optInt("exit")
                } else null
                val locArr = maneuverObj.getJSONArray("location")
                val loc = LatLng(locArr.getDouble(1), locArr.getDouble(0))
                val street = stepObj.optString("name", "").ifBlank {
                    stepObj.optString("ref", "")
                }.trim()
                val dist = stepObj.optDouble("distance", 0.0)
                val dur = stepObj.optDouble("duration", 0.0) * mode.speedFactor

                val maneuverType = mapManeuver(type, modifier)
                val instruction = buildIndonesianInstruction(maneuverType, street, exit)

                stepsList.add(
                    RouteStep(
                        index = stepIdx++,
                        maneuver = maneuverType,
                        location = loc,
                        streetName = street,
                        distanceMeters = dist,
                        durationSeconds = dur,
                        instruction = instruction,
                        roundaboutExit = exit
                    )
                )
            }
        }

        return NavRoute(
            mode = mode,
            destinationName = destinationName.ifBlank { "Tujuan" },
            destination = destination,
            geometry = geometryPoints,
            steps = stepsList,
            totalDistanceMeters = rawDistance,
            totalDurationSeconds = adjustedDuration
        )
    }

    internal fun mapManeuver(type: String, modifier: String): ManeuverType {
        val t = type.lowercase()
        val m = modifier.lowercase()
        return when (t) {
            "depart" -> ManeuverType.DEPART
            "arrive" -> ManeuverType.ARRIVE
            "roundabout", "rotary", "roundabout turn" -> ManeuverType.ROUNDABOUT
            "merge" -> ManeuverType.MERGE
            "fork" -> when {
                m.contains("right") -> ManeuverType.FORK_RIGHT
                m.contains("left") -> ManeuverType.FORK_LEFT
                else -> ManeuverType.STRAIGHT
            }
            "continue" -> when {
                m == "uturn" -> ManeuverType.UTURN_RIGHT
                m == "slight right" -> ManeuverType.SLIGHT_RIGHT
                m == "slight left" -> ManeuverType.SLIGHT_LEFT
                else -> ManeuverType.STRAIGHT
            }
            "turn", "end of road", "on ramp", "off ramp", "new name" -> when (m) {
                "sharp right" -> ManeuverType.SHARP_RIGHT
                "right" -> ManeuverType.TURN_RIGHT
                "slight right" -> ManeuverType.SLIGHT_RIGHT
                "sharp left" -> ManeuverType.SHARP_LEFT
                "left" -> ManeuverType.TURN_LEFT
                "slight left" -> ManeuverType.SLIGHT_LEFT
                "uturn" -> ManeuverType.UTURN_RIGHT
                else -> ManeuverType.STRAIGHT
            }
            else -> ManeuverType.STRAIGHT
        }
    }

    private fun buildIndonesianInstruction(
        maneuver: ManeuverType,
        street: String,
        exit: Int?
    ): String {
        val target = if (street.isNotBlank()) " ke $street" else ""
        return when (maneuver) {
            ManeuverType.DEPART -> "Mulai perjalanan$target"
            ManeuverType.ARRIVE -> "Tiba di tujuan"
            ManeuverType.ROUNDABOUT -> {
                if (exit != null) "Di bundaran, keluar ke-$exit$target" else "Masuk bundaran$target"
            }
            else -> "${maneuver.shortLabel}$target"
        }
    }
}
