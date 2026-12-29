package com.bandnav.app.core

/**
 * Built-in demo route (Monas -> Bundaran HI, Central Jakarta) so users can test
 * live map movement, TTS voice, and real Huawei Band 8/9 vibration alerts indoors
 * before heading out on the road.
 */
object DemoRouteProvider {
    fun jakartaDemoRoute(mode: TravelMode = TravelMode.MOTORBIKE): NavRoute {
        val p0 = LatLng(-6.175392, 106.827153) // Monas
        val p1 = LatLng(-6.175392, 106.823500) // West along Medan Merdeka
        val p2 = LatLng(-6.179500, 106.823200) // South onto Jl. M.H. Thamrin
        val p3 = LatLng(-6.186900, 106.823100) // Sarinah
        val p4 = LatLng(-6.191200, 106.823000) // Approach Bundaran HI
        val p5 = LatLng(-6.194957, 106.823020) // Bundaran HI
        val p6 = LatLng(-6.195100, 106.824450) // Turn east to Jl. Imam Bonjol

        val geometry = listOf(p0, p1, p2, p3, p4, p5, p6)
        val steps = listOf(
            RouteStep(
                index = 0,
                maneuver = ManeuverType.DEPART,
                location = p0,
                streetName = "Jl. Medan Merdeka Selatan",
                distanceMeters = 400.0,
                durationSeconds = 55.0,
                instruction = "Mulai perjalanan ke Jl. Medan Merdeka Selatan"
            ),
            RouteStep(
                index = 1,
                maneuver = ManeuverType.TURN_LEFT,
                location = p1,
                streetName = "Jl. M.H. Thamrin",
                distanceMeters = 460.0,
                durationSeconds = 60.0,
                instruction = "Belok kiri ke Jl. M.H. Thamrin"
            ),
            RouteStep(
                index = 2,
                maneuver = ManeuverType.STRAIGHT,
                location = p2,
                streetName = "Jl. M.H. Thamrin",
                distanceMeters = 820.0,
                durationSeconds = 95.0,
                instruction = "Lurus terus melewati Sarinah"
            ),
            RouteStep(
                index = 3,
                maneuver = ManeuverType.ROUNDABOUT,
                location = p4,
                streetName = "Bundaran HI",
                distanceMeters = 420.0,
                durationSeconds = 50.0,
                instruction = "Di bundaran, keluar ke-2 ke Jl. Imam Bonjol",
                roundaboutExit = 2
            ),
            RouteStep(
                index = 4,
                maneuver = ManeuverType.TURN_LEFT,
                location = p5,
                streetName = "Jl. Imam Bonjol",
                distanceMeters = 160.0,
                durationSeconds = 25.0,
                instruction = "Belok kiri ke Jl. Imam Bonjol"
            ),
            RouteStep(
                index = 5,
                maneuver = ManeuverType.ARRIVE,
                location = p6,
                streetName = "Bundaran HI (Simulasi)",
                distanceMeters = 0.0,
                durationSeconds = 0.0,
                instruction = "Tiba di tujuan"
            )
        )

        val totalDist = steps.sumOf { it.distanceMeters }
        val totalDur = steps.sumOf { it.durationSeconds } * mode.speedFactor

        return NavRoute(
            mode = mode,
            destinationName = "Bundaran HI (Simulasi)",
            destination = p6,
            geometry = geometry,
            steps = steps,
            totalDistanceMeters = totalDist,
            totalDurationSeconds = totalDur,
            isDemo = true
        )
    }
}
