package com.bandnav.app.core

/**
 * Parses turn-by-turn notifications posted by Google Maps, Petal Maps, and Waze
 * (in Indonesian or English) and reformats them for Huawei Band 8 & Band 9.
 * Also supports optional read-only incoming call notifications from messaging apps.
 */
object ExternalNotificationParser {

    val SUPPORTED_NAV_PACKAGES = mapOf(
        "com.google.android.apps.maps" to "Google Maps",
        "com.huawei.maps.app" to "Petal Maps",
        "com.waze" to "Waze"
    )

    val SUPPORTED_CALL_PACKAGES = mapOf(
        "com.whatsapp" to "WhatsApp",
        "org.telegram.messenger" to "Telegram",
        "com.facebook.orca" to "Messenger",
        "com.viber.voip" to "Viber",
        "com.zing.zalo" to "Zalo"
    )

    private val DISTANCE_REGEX = Regex(
        """(\d+(?:[.,]\d+)?\s*(?:km|m|meter|mnt))""",
        RegexOption.IGNORE_CASE
    )

    fun parseNavigation(
        packageName: String,
        title: String,
        text: String,
        subText: String = "",
        displayMode: BandDisplayMode = BandDisplayMode.COMPACT
    ): BandNotificationPayload? {
        val sourceLabel = SUPPORTED_NAV_PACKAGES[packageName] ?: return null
        val combined = "$title $text".replace(Regex("\\s+"), " ").trim()
        if (combined.length < 3) return null

        // Ignore generic idle notifications like "Maps is running"
        val lower = combined.lowercase()
        if (lower.contains("navigasi dihentikan") || lower.contains("navigation stopped")) {
            return null
        }

        val distanceMatch = DISTANCE_REGEX.find(title) ?: DISTANCE_REGEX.find(text)
        val distanceText = distanceMatch?.value
            ?.replace(Regex("\\s+"), " ")
            ?.trim()
            .orEmpty()

        val maneuver = detectManeuver(lower)

        val cleanedStreet = extractStreet(title, text, distanceText, subText)
        return BandFormatter.formatExternalTurn(
            maneuver = maneuver,
            distanceText = distanceText,
            streetOrBody = cleanedStreet,
            sourceAppLabel = sourceLabel,
            displayMode = displayMode
        )
    }

    fun parseIncomingCall(
        packageName: String,
        title: String,
        text: String,
        isCallCategory: Boolean
    ): BandNotificationPayload? {
        val appName = SUPPORTED_CALL_PACKAGES[packageName] ?: return null
        val lower = "$title $text".lowercase()
        val looksLikeCall = isCallCategory ||
            lower.contains("panggilan masuk") ||
            lower.contains("incoming call") ||
            lower.contains("menelepon") ||
            lower.contains("is calling") ||
            lower.contains("voice call") ||
            lower.contains("video call") ||
            lower.contains("panggilan suara") ||
            lower.contains("panggilan video")
        if (!looksLikeCall) return null
        val caller = title.trim().ifBlank { text.trim() }
        return BandFormatter.formatIncomingCall(appName, caller)
    }

    internal fun detectManeuver(lowerText: String): ManeuverType {
        return when {
            lowerText.contains("tiba") || lowerText.contains("sampai") ||
                lowerText.contains("arrived") || lowerText.contains("destination") ->
                ManeuverType.ARRIVE
            lowerText.contains("putar balik") || lowerText.contains("u-turn") ||
                lowerText.contains("uturn") ->
                ManeuverType.UTURN_RIGHT
            lowerText.contains("bundaran") || lowerText.contains("roundabout") ->
                ManeuverType.ROUNDABOUT
            lowerText.contains("tajam kanan") || lowerText.contains("sharp right") ->
                ManeuverType.SHARP_RIGHT
            lowerText.contains("tajam kiri") || lowerText.contains("sharp left") ->
                ManeuverType.SHARP_LEFT
            lowerText.contains("serong kanan") || lowerText.contains("slight right") ||
                lowerText.contains("keep right") || lowerText.contains("tetap di kanan") ->
                ManeuverType.SLIGHT_RIGHT
            lowerText.contains("serong kiri") || lowerText.contains("slight left") ||
                lowerText.contains("keep left") || lowerText.contains("tetap di kiri") ->
                ManeuverType.SLIGHT_LEFT
            lowerText.contains("belok kanan") || lowerText.contains("turn right") ||
                lowerText.contains(" ke kanan") || lowerText.startsWith("kanan") ->
                ManeuverType.TURN_RIGHT
            lowerText.contains("belok kiri") || lowerText.contains("turn left") ||
                lowerText.contains(" ke kiri") || lowerText.startsWith("kiri") ->
                ManeuverType.TURN_LEFT
            lowerText.contains("gabung") || lowerText.contains("merge") ->
                ManeuverType.MERGE
            else -> ManeuverType.STRAIGHT
        }
    }

    private fun extractStreet(
        title: String,
        text: String,
        distanceText: String,
        subText: String
    ): String {
        val candidate = if (text.isNotBlank()) text else title.replace(distanceText, "").trim()
        val stripped = candidate
            .replace(Regex("^(Turn|Head|Continue|Belok|Lurus|Menuju|Ke)\\s+", RegexOption.IGNORE_CASE), "")
            .replace(Regex("^(right|left|kanan|kiri)\\s+(onto|ke|menuju)\\s+", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s*-\\s*.*$"), "")
            .trim()
        return stripped.ifBlank { subText.trim() }
    }
}
