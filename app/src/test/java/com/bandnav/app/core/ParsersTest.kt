package com.bandnav.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ParsersTest {
    @Test
    fun parsesOsrmRouteWithMotorbikeFactor() {
        val sampleJson = """
            {
              "code": "Ok",
              "routes": [{
                "distance": 1200.5,
                "duration": 100.0,
                "geometry": {
                  "type": "LineString",
                  "coordinates": [[106.827, -6.175], [106.823, -6.175], [106.823, -6.185]]
                },
                "legs": [{
                  "steps": [
                    {
                      "name": "Jl. Medan Merdeka",
                      "distance": 450.0,
                      "duration": 40.0,
                      "maneuver": {"type": "depart", "modifier": "left", "location": [106.827, -6.175]}
                    },
                    {
                      "name": "Jl. M.H. Thamrin",
                      "distance": 750.5,
                      "duration": 60.0,
                      "maneuver": {"type": "turn", "modifier": "left", "location": [106.823, -6.175]}
                    },
                    {
                      "name": "",
                      "distance": 0.0,
                      "duration": 0.0,
                      "maneuver": {"type": "arrive", "location": [106.823, -6.185]}
                    }
                  ]
                }]
              }]
            }
        """.trimIndent()

        val route = OsrmParser.parseRoute(
            jsonBody = sampleJson,
            mode = TravelMode.MOTORBIKE,
            destinationName = "Sarinah",
            destination = LatLng(-6.185, 106.823)
        )
        assertEquals(3, route.geometry.size)
        assertEquals(3, route.steps.size)
        assertEquals(ManeuverType.TURN_LEFT, route.steps[1].maneuver)
        assertEquals("Belok kiri ke Jl. M.H. Thamrin", route.steps[1].instruction)
        assertEquals(108.0, route.totalDurationSeconds, 0.1)
    }

    @Test
    fun parsesNominatimAndOverpassPois() {
        val nomJson = """
            [{"place_id":"1","lat":"-6.1754","lon":"106.8272","name":"Monas","display_name":"Monas, Gambir, Jakarta Pusat"}]
        """.trimIndent()
        val places = NominatimParser.parseSearchResults(nomJson)
        assertEquals(1, places.size)
        assertEquals("Monas", places[0].name)

        val ovpJson = """
            {"elements":[{"id":99,"center":{"lat":-6.18,"lon":106.82},"tags":{"name":"SPBU Pertamina","amenity":"fuel","addr:street":"Jl. Thamrin"}}]}
        """.trimIndent()
        val pois = NominatimParser.parseOverpassPois(ovpJson, "SPBU")
        assertEquals(1, pois.size)
        assertEquals("SPBU Pertamina", pois[0].name)
        assertTrue(pois[0].subtitle.contains("Jl. Thamrin"))
    }

    @Test
    fun parsesIndonesianAndEnglishExternalMapsNotifications() {
        val gmapsId = ExternalNotificationParser.parseNavigation(
            packageName = "com.google.android.apps.maps",
            title = "250 m",
            text = "Belok kanan ke Jl. Sudirman"
        )
        assertEquals("↱", gmapsId?.arrow)
        assertEquals("250 m", gmapsId?.distanceText)
        assertTrue(gmapsId?.body?.contains("Jl. Sudirman") == true)

        val petalEn = ExternalNotificationParser.parseNavigation(
            packageName = "com.huawei.maps.app",
            title = "1.2 km • Turn left",
            text = "Turn left onto Jl. Gatot Subroto"
        )
        assertEquals("↰", petalEn?.arrow)
        assertEquals("1.2 km", petalEn?.distanceText)

        val waCall = ExternalNotificationParser.parseIncomingCall(
            packageName = "com.whatsapp",
            title = "Budi Santoso",
            text = "Panggilan suara masuk",
            isCallCategory = true
        )
        assertEquals("📞 Panggilan WhatsApp", waCall?.title)
        assertEquals("Budi Santoso", waCall?.body)

        val waChat = ExternalNotificationParser.parseIncomingCall(
            packageName = "com.whatsapp",
            title = "Budi Santoso",
            text = "Halo, di mana?",
            isCallCategory = false
        )
        assertEquals(null, waChat)
    }
}
