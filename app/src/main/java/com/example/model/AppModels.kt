package com.example.model

enum class AccessibilityMode(val title: String, val spokenSummary: String) {
    BLIND(
        title = "Blind Mode",
        spokenSummary = "Blind Mode is voice-first with automatic spoken guidance, extra-large full-width controls, and clear screen-reader focus."
    ),
    LOW_VISION(
        title = "Low Vision Mode",
        spokenSummary = "Low Vision Mode enlarges all text, increases border contrast, and provides oversized buttons for easier visual scanning."
    ),
    STANDARD(
        title = "Standard Mode",
        spokenSummary = "Standard Mode provides the complete visual navigation layout with voice, haptic, and camera accessibility options ready anytime."
    )
}

enum class AppLanguage(val code: String, val displayName: String, val nativeName: String) {
    ENGLISH("en", "English", "English"),
    HINDI("hi", "Hindi", "हिन्दी")
}

enum class CameraAiMode(val label: String, val description: String) {
    REAL_AI(
        label = "Real AI (Gemini Vision)",
        description = "Explicit on-demand camera frame analysis using Gemini Vision with user consent."
    ),
    DEMO(
        label = "Demo Simulation",
        description = "Preview spoken and haptic directional alerts safely without uploading images."
    ),
    CAMERA_ONLY(
        label = "Camera Only",
        description = "Live rear-camera preview with zero AI processing or network upload."
    )
}

data class UserSettings(
    val onboardingCompleted: Boolean = false,
    val accessibilityMode: AccessibilityMode = AccessibilityMode.STANDARD,
    val language: AppLanguage = AppLanguage.ENGLISH,
    val voiceSpeed: Float = 1.0f,
    val voiceVolume: Float = 1.0f,
    val vibrationEnabled: Boolean = true,
    val cameraAiMode: CameraAiMode = CameraAiMode.DEMO,
    val cameraUploadConsentGranted: Boolean = false,
    val highContrast: Boolean = false,
    val largeText: Boolean = false,
    val reducedMotion: Boolean = false,
    val mapZoomDefault: Int = 16,
    val savedHomeName: String = "",
    val savedHomeLat: Double? = null,
    val savedHomeLng: Double? = null,
    val emergencyContactName: String = "",
    val emergencyContactPhone: String = "",
    val emergencyContactRelation: String = ""
)

data class GeoPoint(
    val latitude: Double,
    val longitude: Double
)

enum class SearchCategory(val label: String, val hindiLabel: String, val nominatimQuery: String) {
    HOSPITAL("Hospitals", "अस्पताल", "hospital"),
    BUS_STOP("Bus Stops", "बस स्टॉप", "bus stop"),
    RAILWAY("Railway Stations", "रेलवे स्टेशन", "railway station"),
    METRO("Metro Stations", "मेट्रो स्टेशन", "metro station"),
    COLLEGE("Colleges", "कॉलेज", "college"),
    ATM("ATMs", "एटीएम", "atm"),
    RESTAURANT("Restaurants", "रेस्तरां", "restaurant"),
    PHARMACY("Pharmacies", "दवाई की दुकान", "pharmacy"),
    PUBLIC_PLACE("Public Places", "सार्वजनिक स्थान", "park")
}

data class PlaceItem(
    val id: String,
    val name: String,
    val address: String,
    val latitude: Double,
    val longitude: Double,
    val category: String = "Place",
    val isSaved: Boolean = false,
    val lastVisitedMillis: Long = System.currentTimeMillis()
)

data class RouteStep(
    val index: Int,
    val instruction: String,
    val maneuverType: String,
    val modifier: String,
    val streetName: String,
    val distanceMeters: Double,
    val durationSeconds: Double,
    val location: GeoPoint
)

data class WalkingRoute(
    val destination: PlaceItem,
    val origin: GeoPoint,
    val geometry: List<GeoPoint>,
    val steps: List<RouteStep>,
    val totalDistanceMeters: Double,
    val totalDurationSeconds: Double,
    val providerName: String = "OSRM Walking"
)

enum class ObstacleCategory(val label: String) {
    ROAD_CONSTRUCTION("Road construction"),
    BROKEN_FOOTPATH("Broken footpath"),
    OPEN_MANHOLE("Open manhole"),
    PARKED_VEHICLE("Parked vehicle"),
    BLOCKED_SIDEWALK("Blocked sidewalk"),
    FALLEN_TREE("Fallen tree"),
    UNSAFE_CROSSING("Unsafe crossing"),
    OTHER("Other")
}

enum class ReportStatus(val label: String) {
    REPORTED_UNVERIFIED("Reported (Unverified)"),
    VERIFIED("Verified (Admin)"),
    RESOLVED("Marked Resolved"),
    OUTDATED("Marked Outdated")
}

data class ObstacleReport(
    val id: Long = 0,
    val cloudId: String = "",
    val reporterId: String = "",
    val reporterName: String = "",
    val category: ObstacleCategory,
    val latitude: Double,
    val longitude: Double,
    val timestampMillis: Long = System.currentTimeMillis(),
    val description: String = "",
    val photoUri: String? = null,
    val status: ReportStatus = ReportStatus.REPORTED_UNVERIFIED
)

enum class ObstacleDirection(val label: String) {
    LEFT("Left"),
    CENTRE("Centre"),
    RIGHT("Right")
}

data class DetectedObstacle(
    val category: String,
    val direction: ObstacleDirection,
    val note: String
)

data class DetectionRecord(
    val id: String,
    val timestampMillis: Long,
    val sourceMode: CameraAiMode,
    val summary: String,
    val cautionLevel: String, // SAFE, CAUTION, URGENT
    val obstacles: List<DetectedObstacle>
)

data class VoiceMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val timestampMillis: Long = System.currentTimeMillis()
)

object Routes {
    const val SPLASH = "splash"
    const val ONBOARDING = "onboarding"
    const val ACCESSIBILITY_SETUP = "accessibility_setup"
    const val DASHBOARD = "dashboard"
    const val SEARCH = "search"
    const val ROUTE_PLANNING = "route_planning"
    const val LIVE_NAVIGATION = "live_navigation"
    const val CAMERA_ASSISTANCE = "camera_assistance"
    const val VOICE_ASSISTANT = "voice_assistant"
    const val COMMUNITY_REPORTS = "community_reports"
    const val SETTINGS = "settings"
    const val EMERGENCY = "emergency"
}
