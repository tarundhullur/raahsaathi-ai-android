package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.RaahSaathiDatabase
import com.example.data.local.SettingsDataStore
import com.example.data.remote.AuthenticatedProfile
import com.example.data.remote.BOOTSTRAPPED_ADMIN_EMAIL
import com.example.data.remote.RaahSaathiFirestoreRepository
import com.example.data.remote.UserRole
import com.example.data.repository.LocalObstacleReportRepository
import com.example.data.repository.LocalPlaceRepository
import com.example.model.AccessibilityMode
import com.example.model.AppLanguage
import com.example.model.CameraAiMode
import com.example.model.DetectionRecord
import com.example.model.GeoPoint
import com.example.model.ObstacleCategory
import com.example.model.ObstacleReport
import com.example.model.PlaceItem
import com.example.model.ReportStatus
import com.example.model.SearchCategory
import com.example.model.UserSettings
import com.example.model.VoiceMessage
import com.example.model.WalkingRoute
import com.example.services.ai.GeminiAccessibilityService
import com.example.services.location.LocationSnapshot
import com.example.services.location.LocationTracker
import com.example.services.maps.GeoMath
import com.example.services.maps.GeocodingProvider
import com.example.services.maps.NominatimGeocodingService
import com.example.services.routing.OsrmWalkingRoutingService
import com.example.services.routing.WalkingRoutingProvider
import com.example.services.speech.ParsedVoiceIntent
import com.example.services.speech.SpeechEngine
import com.example.services.speech.VoiceCommandParser
import com.example.services.speech.VoiceInputController
import com.example.services.vibration.HapticService
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.content
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

sealed interface SearchUiState {
    data object Idle : SearchUiState
    data object Loading : SearchUiState
    data class Results(val queryLabel: String, val items: List<PlaceItem>) : SearchUiState
    data class Error(val message: String) : SearchUiState
}

sealed interface RouteUiState {
    data object Idle : RouteUiState
    data class Loading(val destination: PlaceItem) : RouteUiState
    data class Ready(val route: WalkingRoute) : RouteUiState
    data class Error(val destination: PlaceItem?, val message: String) : RouteUiState
}

data class LiveNavigationState(
    val route: WalkingRoute? = null,
    val isActive: Boolean = false,
    val isPaused: Boolean = false,
    val currentStepIndex: Int = 0,
    val remainingDistanceMeters: Double = 0.0,
    val remainingDurationSeconds: Double = 0.0,
    val distanceToNextTurnMeters: Double = 0.0,
    val isOffRoute: Boolean = false,
    val isRecalculating: Boolean = false,
    val arrived: Boolean = false,
    val cameraPanelPaused: Boolean = false,
    val cameraPanelExpanded: Boolean = false,
    val statusNote: String = ""
)

data class CameraAiState(
    val isCameraActive: Boolean = false,
    val isCameraPaused: Boolean = false,
    val isAnalyzing: Boolean = false,
    val statusText: String = "Camera ready",
    val errorMessage: String? = null,
    val latestDetection: DetectionRecord? = null,
    val history: List<DetectionRecord> = emptyList()
)

data class VoiceAssistantState(
    val messages: List<VoiceMessage> = listOf(
        VoiceMessage(
            id = "welcome",
            isUser = false,
            text = "Namaste! I am RaahSaathi AI. Ask me to find a nearby hospital, bus stop, or pharmacy, start navigation, adjust voice speed, or switch to Hindi."
        )
    ),
    val isProcessing: Boolean = false,
    val lastCommandAction: String? = null
)

class RaahSaathiViewModel(
    application: Application,
    private val currentUser: FirebaseUser,
    private val firestoreRepo: RaahSaathiFirestoreRepository = RaahSaathiFirestoreRepository(application)
) : ViewModel() {

    companion object {
        private const val TAG = "RaahSaathiVM"
        private const val OFF_ROUTE_THRESHOLD_METERS = 35.0
        private const val STEP_ADVANCE_THRESHOLD_METERS = 16.0
        private const val ARRIVAL_THRESHOLD_METERS = 15.0
        private const val RECALC_COOLDOWN_MS = 20_000L
    }

    private val database = RaahSaathiDatabase.getInstance(application)
    private val settingsStore = SettingsDataStore(application)
    private val placeRepository = LocalPlaceRepository(database.placeDao())
    private val reportRepository = LocalObstacleReportRepository(database.obstacleReportDao())

    private val geocoding: GeocodingProvider = NominatimGeocodingService()
    private val router: WalkingRoutingProvider = OsrmWalkingRoutingService()
    private val aiService = GeminiAccessibilityService()

    val speechEngine = SpeechEngine(application)
    val voiceInput = VoiceInputController(application)
    val haptics = HapticService(application)
    val locationTracker = LocationTracker(application)

    private val initialProfile = AuthenticatedProfile(
        userId = currentUser.uid,
        displayName = currentUser.displayName?.takeIf { it.isNotBlank() }
            ?: currentUser.email?.substringBefore("@")
            ?: "RaahSaathi Pedestrian",
        email = currentUser.email.orEmpty(),
        emailVerified = currentUser.isEmailVerified,
        photoUrl = currentUser.photoUrl?.toString(),
        role = if (currentUser.email.equals(BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true) &&
            currentUser.isEmailVerified
        ) UserRole.ADMIN else UserRole.MEMBER
    )

    private val _userProfile = MutableStateFlow(initialProfile)
    val userProfile: StateFlow<AuthenticatedProfile> = _userProfile.asStateFlow()

    private val _cloudSyncError = MutableStateFlow<String?>(null)
    val cloudSyncError: StateFlow<String?> = _cloudSyncError.asStateFlow()

    val settings: StateFlow<UserSettings> = settingsStore.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = UserSettings()
    )

    private val cloudPlacesFlow = firestoreRepo.observePlaces(currentUser.uid)
        .catch { error ->
            reportFlowError("places", error)
            emit(emptyList())
        }

    val savedPlaces: StateFlow<List<PlaceItem>> = combine(
        cloudPlacesFlow.map { list -> list.filter { it.isSaved } },
        placeRepository.savedPlaces
    ) { cloud, local ->
        if (cloud.isNotEmpty()) cloud else local
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val recentPlaces: StateFlow<List<PlaceItem>> = combine(
        cloudPlacesFlow,
        placeRepository.recentPlaces
    ) { cloud, local ->
        if (cloud.isNotEmpty()) cloud.take(12) else local
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val obstacleReports: StateFlow<List<ObstacleReport>> = firestoreRepo.observeCommunityReports()
        .catch { error ->
            reportFlowError("community reports", error)
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val locationSnapshot: StateFlow<LocationSnapshot> = locationTracker.snapshot

    private val _currentAddress = MutableStateFlow("Locating your position…")
    val currentAddress: StateFlow<String> = _currentAddress.asStateFlow()

    private val _searchState = MutableStateFlow<SearchUiState>(SearchUiState.Idle)
    val searchState: StateFlow<SearchUiState> = _searchState.asStateFlow()

    private val _selectedCategory = MutableStateFlow<SearchCategory?>(null)
    val selectedCategory: StateFlow<SearchCategory?> = _selectedCategory.asStateFlow()

    private val _routeState = MutableStateFlow<RouteUiState>(RouteUiState.Idle)
    val routeState: StateFlow<RouteUiState> = _routeState.asStateFlow()

    private val _liveNav = MutableStateFlow(LiveNavigationState())
    val liveNav: StateFlow<LiveNavigationState> = _liveNav.asStateFlow()

    private val _cameraAi = MutableStateFlow(CameraAiState())
    val cameraAi: StateFlow<CameraAiState> = _cameraAi.asStateFlow()

    private val _voiceState = MutableStateFlow(VoiceAssistantState())
    val voiceState: StateFlow<VoiceAssistantState> = _voiceState.asStateFlow()

    private val _pendingNavRoute = MutableStateFlow<String?>(null)
    val pendingNavRoute: StateFlow<String?> = _pendingNavRoute.asStateFlow()

    private val chatHistory = mutableListOf<Content>()
    private var lastReverseGeoPoint: GeoPoint? = null
    private var lastRecalcTimeMs = 0L
    private var searchJob: Job? = null

    init {
        // Ensure authenticated Firestore profile exists and observe live RBAC changes
        viewModelScope.launch {
            val currentSettings = settings.value
            firestoreRepo.ensureUserProfile(
                user = currentUser,
                accessibilityMode = currentSettings.accessibilityMode,
                language = currentSettings.language
            ).onSuccess { ensured ->
                _userProfile.value = ensured
                _cloudSyncError.value = null
            }.onFailure { err ->
                reportFlowError("profile", err)
            }

            firestoreRepo.observeUserProfile(currentUser)
                .catch { error -> reportFlowError("profile", error) }
                .collectLatest { remoteProfile ->
                    if (remoteProfile != null) {
                        _userProfile.value = remoteProfile
                    }
                }
        }

        viewModelScope.launch {
            settings.collectLatest { s ->
                speechEngine.configure(s.language, s.voiceSpeed, s.voiceVolume)
                haptics.enabled = s.vibrationEnabled
            }
        }

        viewModelScope.launch {
            locationSnapshot.collectLatest { snap ->
                val pt = snap.point
                if (pt != null) {
                    val prev = lastReverseGeoPoint
                    if (prev == null || GeoMath.distanceMeters(prev, pt) > 80.0) {
                        lastReverseGeoPoint = pt
                        geocoding.reverseGeocode(pt).onSuccess { label ->
                            _currentAddress.value = label
                        }.onFailure {
                            _currentAddress.value = "${"%.4f".format(pt.latitude)}, ${"%.4f".format(pt.longitude)}"
                        }
                    }
                    onLiveLocationUpdate(pt)
                } else {
                    _currentAddress.value = snap.statusMessage
                }
            }
        }
    }

    private fun reportFlowError(source: String, error: Throwable) {
        if (error is CancellationException) throw error
        val fsError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        val msg = if (fsError?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
            "Authorization check blocked access to $source. Please verify your signed-in account permissions."
        } else {
            "Unable to sync $source right now. Changes will retry when online."
        }
        Log.e(TAG, "Cloud sync error ($source): ${error.message}", error)
        _cloudSyncError.value = msg
    }

    fun dismissCloudSyncError() {
        _cloudSyncError.value = null
    }

    fun consumePendingRoute() {
        _pendingNavRoute.value = null
    }

    fun speakIfBlindMode(message: String, dedupeKey: String? = null) {
        if (settings.value.accessibilityMode == AccessibilityMode.BLIND) {
            speechEngine.speak(message, flush = true, dedupeKey = dedupeKey)
        }
    }

    fun speak(message: String, flush: Boolean = true, dedupeKey: String? = null) {
        speechEngine.speak(message, flush = flush, dedupeKey = dedupeKey)
    }

    // --- Settings Updates ---

    fun completeOnboarding(mode: AccessibilityMode) {
        viewModelScope.launch {
            settingsStore.updateSettings {
                it.copy(
                    onboardingCompleted = true,
                    accessibilityMode = mode,
                    highContrast = mode != AccessibilityMode.STANDARD,
                    largeText = mode == AccessibilityMode.LOW_VISION
                )
            }
            firestoreRepo.updateUserPreferences(
                userId = currentUser.uid,
                accessibilityMode = mode,
                language = settings.value.language
            )
        }
    }

    fun updateSettings(transform: (UserSettings) -> UserSettings) {
        viewModelScope.launch {
            val before = settings.value
            val updated = transform(before)
            settingsStore.updateSettings { updated }
            if (updated.accessibilityMode != before.accessibilityMode ||
                updated.language != before.language
            ) {
                firestoreRepo.updateUserPreferences(
                    userId = currentUser.uid,
                    accessibilityMode = updated.accessibilityMode,
                    language = updated.language
                )
            }
        }
    }

    fun setHomeToCurrentLocation(): Boolean {
        val pt = locationSnapshot.value.point ?: return false
        val label = _currentAddress.value
        updateSettings {
            it.copy(
                savedHomeName = label,
                savedHomeLat = pt.latitude,
                savedHomeLng = pt.longitude
            )
        }
        return true
    }

    fun clearAllLocalData() {
        viewModelScope.launch {
            placeRepository.clearAll()
            reportRepository.clearAll()
            settingsStore.clearAll()
            _cameraAi.value = CameraAiState()
            _liveNav.value = LiveNavigationState()
            _routeState.value = RouteUiState.Idle
            speak("All locally stored reports, saved destinations, and settings have been cleared.")
        }
    }

    // --- Unified Voice Listening (stops TTS first so mic never hears TTS) ---

    fun startVoiceListening(onResult: (String) -> Unit) {
        speechEngine.stopSpeaking()
        voiceInput.startListening(
            language = settings.value.language,
            onResult = onResult,
            onError = { err -> speak(err) }
        )
    }

    /**
     * Handles spoken input from Home Dashboard or Destination Search microphones.
     * Supports natural sentences ("I would like to go near by railway station",
     * "give me near railway station"), app commands, and direct place searches.
     */
    fun handleVoiceDestinationInput(rawSpoken: String, fromDashboard: Boolean) {
        val text = rawSpoken.trim()
        if (text.isEmpty()) return

        when (val intent = VoiceCommandParser.parse(text)) {
            is ParsedVoiceIntent.FindNearbyCategory -> {
                if (fromDashboard && !intent.autoPlanFirst) {
                    _pendingNavRoute.value = com.example.model.Routes.SEARCH
                }
                searchNearbyCategory(intent.category, autoPlanFirst = intent.autoPlanFirst)
            }
            is ParsedVoiceIntent.SearchSpecificPlace -> {
                if (fromDashboard && !intent.wantsRouteImmediately) {
                    _pendingNavRoute.value = com.example.model.Routes.SEARCH
                }
                searchDestinations(intent.query, autoPlanFirst = intent.wantsRouteImmediately)
            }
            is ParsedVoiceIntent.NavigateHome -> {
                navigateHomeByVoice()
            }
            is ParsedVoiceIntent.SwitchLanguage,
            is ParsedVoiceIntent.IncreaseVoiceSpeed,
            is ParsedVoiceIntent.DecreaseVoiceSpeed,
            is ParsedVoiceIntent.RepeatLast,
            is ParsedVoiceIntent.StartNavigation,
            is ParsedVoiceIntent.StopNavigation,
            is ParsedVoiceIntent.PauseNavigation,
            is ParsedVoiceIntent.ResumeNavigation,
            is ParsedVoiceIntent.PauseCamera,
            is ParsedVoiceIntent.ResumeCamera,
            is ParsedVoiceIntent.DescribeSurroundings,
            is ParsedVoiceIntent.ReportObstacle,
            is ParsedVoiceIntent.OpenEmergency,
            is ParsedVoiceIntent.OpenSettings,
            is ParsedVoiceIntent.WhereAmI -> {
                processVoiceCommand(text)
            }
            is ParsedVoiceIntent.ConversationalQuery -> {
                val cleaned = VoiceCommandParser.extractDestinationPhrase(text).ifBlank { text }
                if (fromDashboard) {
                    _pendingNavRoute.value = com.example.model.Routes.SEARCH
                }
                searchDestinations(cleaned)
            }
        }
    }

    private fun navigateHomeByVoice(): Boolean {
        val s = settings.value
        val lat = s.savedHomeLat
        val lng = s.savedHomeLng
        if (lat != null && lng != null) {
            val homePlace = PlaceItem(
                id = "saved_home",
                name = "Home",
                address = s.savedHomeName.ifBlank { "Saved Home Location" },
                latitude = lat,
                longitude = lng,
                category = "Home",
                isSaved = true
            )
            planRouteTo(homePlace)
            _pendingNavRoute.value = com.example.model.Routes.ROUTE_PLANNING
            return true
        }
        speak("No home location is saved yet. Open Settings to save your current GPS position as Home.")
        return false
    }

    // --- Destination Search (Real OpenStreetMap Nominatim) ---

    fun searchDestinations(query: String, autoPlanFirst: Boolean = false) {
        searchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            _selectedCategory.value = null
            _searchState.value = SearchUiState.Idle
            return
        }

        // Understand conversational sentences even when typed or spoken directly into search
        when (val parsed = VoiceCommandParser.parse(trimmed)) {
            is ParsedVoiceIntent.FindNearbyCategory -> {
                searchNearbyCategory(
                    category = parsed.category,
                    autoPlanFirst = autoPlanFirst || parsed.autoPlanFirst
                )
                return
            }
            is ParsedVoiceIntent.NavigateHome -> {
                navigateHomeByVoice()
                return
            }
            else -> Unit
        }

        val cleanedQuery = VoiceCommandParser.extractDestinationPhrase(trimmed).ifBlank { trimmed }
        _selectedCategory.value = null
        searchJob = viewModelScope.launch {
            _searchState.value = SearchUiState.Loading
            val near = locationSnapshot.value.point
            val res = geocoding.searchPlaces(cleanedQuery, near)
            res.onSuccess { list ->
                _searchState.value = SearchUiState.Results(cleanedQuery, list)
                if (list.isEmpty()) {
                    speak("No matching locations found for $cleanedQuery.")
                } else if (autoPlanFirst && near != null) {
                    val top = list.first()
                    speak("Found ${top.name}. Planning walking route now.")
                    planRouteTo(top)
                    _pendingNavRoute.value = com.example.model.Routes.ROUTE_PLANNING
                } else {
                    speak("Found ${list.size} places for $cleanedQuery. Top result is ${list.first().name}.")
                }
            }.onFailure { err ->
                val msg = "Unable to search OpenStreetMap right now. Check your internet connection and retry."
                _searchState.value = SearchUiState.Error(msg)
                Log.e(TAG, "Search error", err)
                speak(msg)
            }
        }
    }

    fun searchNearbyCategory(category: SearchCategory, autoPlanFirst: Boolean = false) {
        searchJob?.cancel()
        _selectedCategory.value = category
        val near = locationSnapshot.value.point

        if (near == null) {
            if (locationTracker.hasLocationPermission()) {
                locationTracker.startTracking()
            }
            // Fall back to OpenStreetMap category search instead of failing with an empty screen
            searchJob = viewModelScope.launch {
                _searchState.value = SearchUiState.Loading
                val res = geocoding.searchPlaces(category.nominatimQuery, null)
                res.onSuccess { list ->
                    _searchState.value = SearchUiState.Results(category.label, list)
                    _pendingNavRoute.value = com.example.model.Routes.SEARCH
                    if (list.isEmpty()) {
                        val msg = "Waiting for GPS to find nearby ${category.label}. Please enable location permission and GPS."
                        _searchState.value = SearchUiState.Error(msg)
                        speak(msg)
                    } else {
                        speak("G. P. S. is still locating your position. Showing ${list.size} ${category.label} results on OpenStreetMap.")
                    }
                }.onFailure {
                    val msg = "Waiting for your GPS location to search nearby ${category.label}. Please grant location permission and enable GPS."
                    _searchState.value = SearchUiState.Error(msg)
                    speak(msg)
                }
            }
            return
        }

        searchJob = viewModelScope.launch {
            _searchState.value = SearchUiState.Loading
            val res = geocoding.searchNearbyCategory(category, near)
            res.onSuccess { list ->
                _searchState.value = SearchUiState.Results(category.label, list)
                if (list.isEmpty()) {
                    _pendingNavRoute.value = com.example.model.Routes.SEARCH
                    speak("No nearby ${category.label} found within range on OpenStreetMap.")
                } else if (autoPlanFirst) {
                    val closest = list.first()
                    speak("Found nearest ${category.label}: ${closest.name}. Planning walking route now.")
                    planRouteTo(closest)
                    _pendingNavRoute.value = com.example.model.Routes.ROUTE_PLANNING
                } else {
                    _pendingNavRoute.value = com.example.model.Routes.SEARCH
                    speak("Found ${list.size} nearby ${category.label}. Closest is ${list.first().name}.")
                }
            }.onFailure { err ->
                val msg = "Could not load nearby ${category.label}. Check internet connection and try again."
                _searchState.value = SearchUiState.Error(msg)
                Log.e(TAG, "Nearby search error", err)
                speak(msg)
            }
        }
    }

    fun toggleSavedPlace(place: PlaceItem) {
        viewModelScope.launch {
            val currentlySaved = savedPlaces.value.any { it.id == place.id }
            val nextSaved = !currentlySaved
            placeRepository.toggleSaved(place)
            firestoreRepo.upsertPlace(currentUser.uid, place, saved = nextSaved).onFailure { err ->
                reportFlowError("saved places", err)
            }
            haptics.vibrateTap()
            speak(if (nextSaved) "Saved ${place.name} to your account." else "Removed ${place.name} from saved places.")
        }
    }

    // --- Route Planning (Real OSRM Foot Routing) ---

    fun planRouteTo(destination: PlaceItem) {
        viewModelScope.launch {
            placeRepository.recordRecent(destination)
            val alreadySaved = savedPlaces.value.any { it.id == destination.id }
            firestoreRepo.upsertPlace(currentUser.uid, destination, saved = alreadySaved)
            val origin = locationSnapshot.value.point
            if (origin == null) {
                val msg = if (!locationSnapshot.value.hasPermission) {
                    "Location permission is needed to calculate a walking route from your current position."
                } else {
                    "Current GPS position is unavailable. Please enable GPS outdoors and tap Retry."
                }
                _routeState.value = RouteUiState.Error(destination, msg)
                speak(msg)
                return@launch
            }

            _routeState.value = RouteUiState.Loading(destination)
            val lang = settings.value.language
            val res = router.calculateWalkingRoute(origin, destination, lang)
            res.onSuccess { route ->
                _routeState.value = RouteUiState.Ready(route)
                val distText = GeoMath.formatDistance(route.totalDistanceMeters, lang)
                val durText = GeoMath.formatDuration(route.totalDurationSeconds, lang)
                val announce = if (lang == AppLanguage.HINDI) {
                    "${destination.name} के लिए पैदल मार्ग तैयार है। दूरी $distText और अनुमानित समय $durText है। कृपया ध्यान दें कि मार्ग पर फुटपाथ या बाधा-मुक्त रास्ता सुनिश्चित नहीं है।"
                } else {
                    "Walking route to ${destination.name} ready. Distance $distText, about $durText. Remember that mapped routes do not guarantee accessible sidewalks or safe crossings."
                }
                speak(announce)
            }.onFailure { err ->
                val msg = if (lang == AppLanguage.HINDI) {
                    "पैदल मार्ग की गणना नहीं हो सकी। इंटरनेट या जीपीएस जांचें और पुनः प्रयास करें।"
                } else {
                    "Could not calculate a walking route right now. Please check your internet connection and tap Retry."
                }
                _routeState.value = RouteUiState.Error(destination, msg)
                Log.e(TAG, "Route calculation error", err)
                speak(msg)
            }
        }
    }

    // --- Live Navigation + GPS Deviation Engine ---

    fun startLiveNavigation(route: WalkingRoute) {
        val firstStep = route.steps.firstOrNull()
        _liveNav.value = LiveNavigationState(
            route = route,
            isActive = true,
            isPaused = false,
            currentStepIndex = 0,
            remainingDistanceMeters = route.totalDistanceMeters,
            remainingDurationSeconds = route.totalDurationSeconds,
            distanceToNextTurnMeters = firstStep?.distanceMeters ?: route.totalDistanceMeters,
            isOffRoute = false,
            arrived = false,
            statusNote = "Live walking guidance active"
        )
        locationTracker.startTracking()
        haptics.vibrateTap()

        val lang = settings.value.language
        val intro = firstStep?.instruction ?: if (lang == AppLanguage.HINDI) "सीधे चलना शुरू करें।" else "Continue straight."
        val startAnnouncement = if (lang == AppLanguage.HINDI) {
            "${route.destination.name} के लिए नेविगेशन शुरू। $intro"
        } else {
            "Navigation started to ${route.destination.name}. $intro"
        }
        speak(startAnnouncement, flush = true, dedupeKey = "step_0")
    }

    fun pauseNavigation() {
        val current = _liveNav.value
        if (!current.isActive) return
        _liveNav.value = current.copy(isPaused = true, statusNote = "Navigation paused")
        speak(if (settings.value.language == AppLanguage.HINDI) "नेविगेशन रोका गया।" else "Navigation paused.")
    }

    fun resumeNavigation() {
        val current = _liveNav.value
        if (!current.isActive) return
        _liveNav.value = current.copy(isPaused = false, statusNote = "Navigation resumed")
        val step = current.route?.steps?.getOrNull(current.currentStepIndex)
        speak(
            if (settings.value.language == AppLanguage.HINDI) "नेविगेशन फिर से शुरू। ${step?.instruction.orEmpty()}"
            else "Navigation resumed. ${step?.instruction.orEmpty()}"
        )
    }

    fun stopNavigation() {
        _liveNav.value = LiveNavigationState()
        haptics.vibrateTap()
        speak(if (settings.value.language == AppLanguage.HINDI) "नेविगेशन बंद कर दिया गया।" else "Navigation stopped.")
    }

    fun toggleLiveCameraPaused(paused: Boolean? = null) {
        val next = paused ?: !_liveNav.value.cameraPanelPaused
        _liveNav.value = _liveNav.value.copy(cameraPanelPaused = next)
        _cameraAi.value = _cameraAi.value.copy(isCameraPaused = next)
        speak(
            if (next) {
                if (settings.value.language == AppLanguage.HINDI) "कैमरा सहायता रोकी गई। नेविगेशन जारी है।"
                else "Camera assistance paused. Navigation continues."
            } else {
                if (settings.value.language == AppLanguage.HINDI) "कैमरा सहायता फिर से शुरू।"
                else "Camera assistance resumed."
            }
        )
    }

    fun toggleLiveCameraExpanded() {
        _liveNav.value = _liveNav.value.copy(cameraPanelExpanded = !_liveNav.value.cameraPanelExpanded)
    }

    private fun onLiveLocationUpdate(point: GeoPoint) {
        val nav = _liveNav.value
        val route = nav.route ?: return
        if (!nav.isActive || nav.isPaused || nav.arrived) return

        val destPoint = GeoPoint(route.destination.latitude, route.destination.longitude)
        val distToDest = GeoMath.distanceMeters(point, destPoint)
        val lang = settings.value.language

        // Arrival check
        if (distToDest <= ARRIVAL_THRESHOLD_METERS) {
            _liveNav.value = nav.copy(
                remainingDistanceMeters = 0.0,
                remainingDurationSeconds = 0.0,
                arrived = true,
                isOffRoute = false,
                statusNote = "Destination reached"
            )
            haptics.vibrateArrival()
            val arriveMsg = if (lang == AppLanguage.HINDI) {
                "आप अपने गंतव्य ${route.destination.name} पर पहुँच गए हैं।"
            } else {
                "You are approaching your destination, ${route.destination.name}."
            }
            speak(arriveMsg, flush = true, dedupeKey = "arrived")
            return
        }

        // Step advancement check
        var nextIndex = nav.currentStepIndex
        if (nextIndex + 1 < route.steps.size) {
            val nextManeuver = route.steps[nextIndex + 1]
            val distToNext = GeoMath.distanceMeters(point, nextManeuver.location)
            if (distToNext <= STEP_ADVANCE_THRESHOLD_METERS) {
                nextIndex += 1
                announceManeuverStep(nextManeuver)
            }
        }

        val activeStep = route.steps.getOrNull(nextIndex)
        val distToTurn = if (nextIndex + 1 < route.steps.size) {
            GeoMath.distanceMeters(point, route.steps[nextIndex + 1].location)
        } else {
            distToDest
        }

        // Route deviation detection (> 35m from polyline)
        val deviationMeters = GeoMath.distanceToPolylineMeters(point, route.geometry)
        val isOffRoute = deviationMeters > OFF_ROUTE_THRESHOLD_METERS

        if (isOffRoute && !nav.isOffRoute) {
            haptics.vibrateOffRoute()
            val offMsg = if (lang == AppLanguage.HINDI) {
                "ऐसा लगता है कि आप तय रास्ते से भटक गए हैं। नया रास्ता खोजा जा रहा है।"
            } else {
                "You appear to have moved away from the planned route. Recalculating walking directions."
            }
            speak(offMsg, flush = true, dedupeKey = "off_route")
        }

        val remainingEtaSeconds = distToDest / 1.25 // ~4.5 km/h pedestrian speed
        _liveNav.value = nav.copy(
            currentStepIndex = nextIndex,
            remainingDistanceMeters = distToDest,
            remainingDurationSeconds = remainingEtaSeconds,
            distanceToNextTurnMeters = distToTurn,
            isOffRoute = isOffRoute,
            statusNote = if (isOffRoute) "Off route — recalculating…" else (activeStep?.instruction ?: "Walking")
        )

        val now = System.currentTimeMillis()
        if (isOffRoute && !nav.isRecalculating && now - lastRecalcTimeMs > RECALC_COOLDOWN_MS) {
            lastRecalcTimeMs = now
            recalculateActiveRoute(point, route.destination)
        }
    }

    private fun announceManeuverStep(step: com.example.model.RouteStep) {
        when {
            step.modifier.contains("left", ignoreCase = true) -> haptics.vibrateLeftTurn()
            step.modifier.contains("right", ignoreCase = true) -> haptics.vibrateRightTurn()
            else -> haptics.vibrateTap()
        }
        speak(step.instruction, flush = true, dedupeKey = "step_${step.index}")
    }

    private fun recalculateActiveRoute(origin: GeoPoint, destination: PlaceItem) {
        viewModelScope.launch {
            _liveNav.value = _liveNav.value.copy(isRecalculating = true)
            val lang = settings.value.language
            router.calculateWalkingRoute(origin, destination, lang).onSuccess { newRoute ->
                _liveNav.value = _liveNav.value.copy(
                    route = newRoute,
                    currentStepIndex = 0,
                    isOffRoute = false,
                    isRecalculating = false,
                    remainingDistanceMeters = newRoute.totalDistanceMeters,
                    remainingDurationSeconds = newRoute.totalDurationSeconds,
                    statusNote = "Route updated"
                )
                val nextStep = newRoute.steps.firstOrNull()?.instruction.orEmpty()
                speak(
                    if (lang == AppLanguage.HINDI) "मार्ग अपडेट हो गया। $nextStep"
                    else "Route updated. $nextStep",
                    flush = true,
                    dedupeKey = "recalc_${System.currentTimeMillis() / 10000}"
                )
            }.onFailure {
                _liveNav.value = _liveNav.value.copy(
                    isRecalculating = false,
                    statusNote = "Off route — unable to recalculate offline"
                )
            }
        }
    }

    // --- AI Camera Assistance ---

    fun setCameraActive(active: Boolean) {
        _cameraAi.value = _cameraAi.value.copy(
            isCameraActive = active,
            isCameraPaused = if (!active) false else _cameraAi.value.isCameraPaused,
            statusText = if (active) "Rear camera live" else "Camera stopped"
        )
    }

    fun setCameraPaused(paused: Boolean) {
        _cameraAi.value = _cameraAi.value.copy(
            isCameraPaused = paused,
            statusText = if (paused) "Camera paused" else "Rear camera live"
        )
    }

    fun setCameraAiMode(mode: CameraAiMode) {
        updateSettings { it.copy(cameraAiMode = mode) }
        val announcement = when (mode) {
            CameraAiMode.REAL_AI -> "Switched to Real AI Vision mode. Camera frames are only analyzed when you explicitly tap Analyze with consent."
            CameraAiMode.DEMO -> "AI obstacle detection is currently in demonstration mode."
            CameraAiMode.CAMERA_ONLY -> "Switched to Camera Only mode. No images are sent to AI."
        }
        speak(announcement)
    }

    fun grantCameraUploadConsent(granted: Boolean) {
        updateSettings { it.copy(cameraUploadConsentGranted = granted) }
    }

    fun runDemoCameraDetection() {
        val record = aiService.runDemoSimulation(settings.value.language)
        when (record.cautionLevel) {
            "URGENT" -> haptics.vibrateUrgent()
            "CAUTION" -> haptics.vibrateCaution()
            else -> haptics.vibrateTap()
        }
        _cameraAi.value = _cameraAi.value.copy(
            latestDetection = record,
            history = listOf(record) + _cameraAi.value.history.take(19),
            statusText = "Demo simulation complete",
            errorMessage = null
        )
        speak(record.summary)
    }

    fun analyzeCapturedFrameWithGemini(bitmap: Bitmap) {
        val s = settings.value
        if (s.cameraAiMode == CameraAiMode.CAMERA_ONLY) {
            val msg = "Camera-only mode is active. Switch to Real AI or Demo mode to analyze obstacles."
            _cameraAi.value = _cameraAi.value.copy(errorMessage = msg)
            speak(msg)
            return
        }
        if (s.cameraAiMode == CameraAiMode.DEMO) {
            runDemoCameraDetection()
            return
        }
        if (!s.cameraUploadConsentGranted) {
            val msg = "Explicit consent is required before sending a camera frame to Gemini Vision."
            _cameraAi.value = _cameraAi.value.copy(errorMessage = msg)
            speak(msg)
            return
        }

        viewModelScope.launch {
            _cameraAi.value = _cameraAi.value.copy(
                isAnalyzing = true,
                statusText = "Analyzing frame with Gemini Vision…",
                errorMessage = null
            )
            try {
                val record = aiService.analyzeCameraFrame(bitmap, s.language)
                when (record.cautionLevel) {
                    "URGENT" -> haptics.vibrateUrgent()
                    "CAUTION" -> haptics.vibrateCaution()
                    else -> haptics.vibrateTap()
                }
                _cameraAi.value = _cameraAi.value.copy(
                    isAnalyzing = false,
                    latestDetection = record,
                    history = listOf(record) + _cameraAi.value.history.take(19),
                    statusText = "Gemini Vision analysis complete",
                    errorMessage = null
                )
                speak(record.summary)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini vision timed out", e)
                val msg = "AI analysis timed out. Please try again with a steady connection."
                _cameraAi.value = _cameraAi.value.copy(isAnalyzing = false, errorMessage = msg, statusText = "Analysis timed out")
                speak(msg)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini vision failed", e)
                val msg = e.localizedMessage ?: "Gemini Vision analysis failed."
                _cameraAi.value = _cameraAi.value.copy(isAnalyzing = false, errorMessage = msg, statusText = "AI error")
                speak("Unable to analyze image right now. $msg")
            }
        }
    }

    // --- Community Obstacle Reports (Authenticated Cloud Firestore + RBAC) ---

    fun submitObstacleReport(
        category: ObstacleCategory,
        description: String,
        photoUri: String?,
        photoConsentGranted: Boolean
    ): Boolean {
        val pt = locationSnapshot.value.point
        if (pt == null) {
            speak("GPS location is needed to tag the obstacle report. Please enable location access.")
            return false
        }
        viewModelScope.launch {
            val profile = _userProfile.value
            val result = firestoreRepo.submitObstacleReport(
                userId = currentUser.uid,
                reporterName = profile.displayName,
                category = category,
                description = description.trim(),
                latitude = pt.latitude,
                longitude = pt.longitude
            )
            result.onSuccess { cloudId ->
                reportRepository.submitReport(
                    ObstacleReport(
                        cloudId = cloudId,
                        reporterId = currentUser.uid,
                        reporterName = profile.displayName,
                        category = category,
                        latitude = pt.latitude,
                        longitude = pt.longitude,
                        timestampMillis = System.currentTimeMillis(),
                        description = description.trim(),
                        photoUri = if (photoConsentGranted) photoUri else null,
                        status = ReportStatus.REPORTED_UNVERIFIED
                    )
                )
                haptics.vibrateTap()
                _cloudSyncError.value = null
                speak("Obstacle report submitted as unverified: ${category.label}.")
            }.onFailure { err ->
                reportFlowError("obstacle report submission", err)
                speak("Unable to submit obstacle report. Please check your connection and account access.")
            }
        }
        return true
    }

    fun updateReportStatus(report: ObstacleReport, status: ReportStatus) {
        viewModelScope.launch {
            val profile = _userProfile.value
            if (status == ReportStatus.VERIFIED && !profile.isAdmin) {
                val msg = "Only verified administrators can mark an obstacle report as Verified."
                _cloudSyncError.value = msg
                speak(msg)
                return@launch
            }
            if (report.status == ReportStatus.RESOLVED && !profile.isAdmin) {
                val msg = "Resolved reports are locked and can only be reopened by an administrator."
                _cloudSyncError.value = msg
                speak(msg)
                return@launch
            }
            if (report.cloudId.isNotBlank()) {
                firestoreRepo.updateObstacleReportStatus(report.cloudId, status)
                    .onSuccess {
                        haptics.vibrateTap()
                        _cloudSyncError.value = null
                        speak("Report updated to ${status.label}.")
                    }
                    .onFailure { err ->
                        reportFlowError("obstacle report update", err)
                        speak("You do not have permission to change this report status.")
                    }
            } else {
                reportRepository.updateStatus(report.id, status)
                haptics.vibrateTap()
                speak("Report updated to ${status.label}.")
            }
        }
    }

    fun deleteObstacleReport(report: ObstacleReport) {
        viewModelScope.launch {
            val profile = _userProfile.value
            if (report.reporterId.isNotBlank() &&
                report.reporterId != currentUser.uid &&
                !profile.isAdmin
            ) {
                val msg = "Only the report creator or an administrator can delete this report."
                _cloudSyncError.value = msg
                speak(msg)
                return@launch
            }
            if (report.cloudId.isNotBlank()) {
                firestoreRepo.deleteObstacleReport(report.cloudId)
                    .onSuccess {
                        haptics.vibrateTap()
                        _cloudSyncError.value = null
                        speak("Obstacle report deleted.")
                    }
                    .onFailure { err ->
                        reportFlowError("obstacle report deletion", err)
                        speak("Unable to delete this report.")
                    }
            } else {
                reportRepository.deleteReport(report.id)
                haptics.vibrateTap()
            }
        }
    }

    // --- Bilingual Voice Assistant & Action Router ---

    fun processVoiceCommand(rawInput: String) {
        val text = rawInput.trim()
        if (text.isEmpty()) return

        appendVoiceMessage(isUser = true, text = text)
        val lang = settings.value.language

        // 1. Direct App Action & Navigation Intents via Natural-Language Parser
        when (val intent = VoiceCommandParser.parse(text)) {
            is ParsedVoiceIntent.SwitchLanguage -> {
                updateSettings { it.copy(language = intent.language) }
                if (intent.language == AppLanguage.HINDI) {
                    replyVoice("भाषा हिन्दी में बदल दी गई है। मैं आपकी कैसे मदद कर सकता हूँ?", "Language switched to Hindi")
                } else {
                    replyVoice("Switched language to English. How can I help you?", "Language switched to English")
                }
                return
            }
            ParsedVoiceIntent.IncreaseVoiceSpeed -> {
                val next = (settings.value.voiceSpeed + 0.2f).coerceAtMost(1.8f)
                updateSettings { it.copy(voiceSpeed = next) }
                replyVoice("Voice speed increased to ${"%.1f".format(next)}x.", "Voice speed increased")
                return
            }
            ParsedVoiceIntent.DecreaseVoiceSpeed -> {
                val next = (settings.value.voiceSpeed - 0.2f).coerceAtLeast(0.6f)
                updateSettings { it.copy(voiceSpeed = next) }
                replyVoice("Voice speed decreased to ${"%.1f".format(next)}x.", "Voice speed decreased")
                return
            }
            ParsedVoiceIntent.RepeatLast -> {
                val last = speechEngine.getLastSpoken()
                if (last.isNotBlank()) {
                    replyVoice(last, "Repeated last instruction")
                } else {
                    replyVoice("There is no previous instruction to repeat yet.", null)
                }
                return
            }
            ParsedVoiceIntent.StopNavigation -> {
                stopNavigation()
                replyVoice(
                    if (lang == AppLanguage.HINDI) "नेविगेशन बंद कर दिया गया है।" else "Navigation stopped.",
                    "Stopped navigation"
                )
                return
            }
            ParsedVoiceIntent.PauseNavigation -> {
                pauseNavigation()
                replyVoice(
                    if (lang == AppLanguage.HINDI) "नेविगेशन रोक दिया गया है।" else "Navigation paused.",
                    "Paused navigation"
                )
                return
            }
            ParsedVoiceIntent.ResumeNavigation -> {
                resumeNavigation()
                replyVoice(
                    if (lang == AppLanguage.HINDI) "नेविगेशन फिर से शुरू किया गया।" else "Navigation resumed.",
                    "Resumed navigation"
                )
                return
            }
            ParsedVoiceIntent.StartNavigation -> {
                val ready = (_routeState.value as? RouteUiState.Ready)?.route
                if (ready != null) {
                    startLiveNavigation(ready)
                    _pendingNavRoute.value = com.example.model.Routes.LIVE_NAVIGATION
                    replyVoice("Starting live walking navigation to ${ready.destination.name}.", "Started navigation")
                } else {
                    _pendingNavRoute.value = com.example.model.Routes.SEARCH
                    replyVoice("Opening destination search so you can pick where to walk.", "Opened destination search")
                }
                return
            }
            ParsedVoiceIntent.PauseCamera -> {
                toggleLiveCameraPaused(true)
                replyVoice("Camera assistance paused.", "Paused camera")
                return
            }
            ParsedVoiceIntent.ResumeCamera -> {
                toggleLiveCameraPaused(false)
                replyVoice("Camera assistance resumed.", "Resumed camera")
                return
            }
            ParsedVoiceIntent.DescribeSurroundings -> {
                _pendingNavRoute.value = com.example.model.Routes.CAMERA_ASSISTANCE
                replyVoice(
                    if (lang == AppLanguage.HINDI) "कैमरा सहायता स्क्रीन खोल रहा हूँ ताकि आप अपने आसपास की जांच कर सकें।"
                    else "Opening Camera Assistance so you can inspect your surroundings.",
                    "Opened Camera Assistance"
                )
                return
            }
            ParsedVoiceIntent.ReportObstacle -> {
                _pendingNavRoute.value = com.example.model.Routes.COMMUNITY_REPORTS
                replyVoice(
                    if (lang == AppLanguage.HINDI) "बाधा रिपोर्ट करने के लिए कम्युनिटी रिपोर्ट्स खोल रहा हूँ।"
                    else "Opening Community Obstacles so you can report a hazard.",
                    "Opened Obstacle Reports"
                )
                return
            }
            ParsedVoiceIntent.OpenEmergency -> {
                _pendingNavRoute.value = com.example.model.Routes.EMERGENCY
                replyVoice(
                    if (lang == AppLanguage.HINDI) "आपातकालीन सहायता स्क्रीन खोल रहा हूँ।"
                    else "Opening Emergency Support.",
                    "Opened Emergency Support"
                )
                return
            }
            ParsedVoiceIntent.OpenSettings -> {
                _pendingNavRoute.value = com.example.model.Routes.SETTINGS
                replyVoice("Opening Settings.", "Opened Settings")
                return
            }
            ParsedVoiceIntent.WhereAmI -> {
                val addr = _currentAddress.value
                replyVoice(
                    if (lang == AppLanguage.HINDI) "आपकी वर्तमान लोकेशन है: $addr।"
                    else "Your current location is $addr.",
                    "Current location"
                )
                return
            }
            ParsedVoiceIntent.NavigateHome -> {
                if (navigateHomeByVoice()) {
                    replyVoice("Planning walking route to your saved Home location.", "Navigating Home")
                } else {
                    replyVoice("No home location is saved yet. Open Settings to save Home.", null)
                }
                return
            }
            is ParsedVoiceIntent.FindNearbyCategory -> {
                searchNearbyCategory(intent.category, autoPlanFirst = intent.autoPlanFirst)
                val catName = if (lang == AppLanguage.HINDI) intent.category.hindiLabel else intent.category.label
                replyVoice(
                    if (lang == AppLanguage.HINDI) "आपके पास $catName खोज रहा हूँ।"
                    else "Searching OpenStreetMap for nearby $catName.",
                    "Searching nearby ${intent.category.label}"
                )
                return
            }
            is ParsedVoiceIntent.SearchSpecificPlace -> {
                searchDestinations(intent.query, autoPlanFirst = intent.wantsRouteImmediately)
                if (!intent.wantsRouteImmediately) {
                    _pendingNavRoute.value = com.example.model.Routes.SEARCH
                }
                replyVoice(
                    if (lang == AppLanguage.HINDI) "${intent.query} के लिए खोज रहा हूँ।"
                    else "Searching OpenStreetMap for ${intent.query}.",
                    "Searching ${intent.query}"
                )
                return
            }
            is ParsedVoiceIntent.ConversationalQuery -> Unit
        }

        // 2. Open-ended conversational request routed through Firebase AI Logic (Gemini)
        viewModelScope.launch {
            _voiceState.value = _voiceState.value.copy(isProcessing = true, lastCommandAction = null)
            val contextSummary = buildString {
                append("Location: ${_currentAddress.value}. ")
                append("Mode: ${settings.value.accessibilityMode.title}. ")
                val nav = _liveNav.value
                if (nav.isActive && nav.route != null) {
                    append("Navigating to ${nav.route.destination.name}, remaining ${GeoMath.formatDistance(nav.remainingDistanceMeters)}. ")
                }
            }
            try {
                val reply = aiService.askVoiceAssistant(
                    userMessage = text,
                    history = chatHistory.toList(),
                    contextSummary = contextSummary,
                    language = settings.value.language
                )
                chatHistory.add(content("user") { text(text) })
                chatHistory.add(content("model") { text(reply) })
                if (chatHistory.size > 16) {
                    chatHistory.subList(0, 2).clear()
                }
                _voiceState.value = _voiceState.value.copy(isProcessing = false)
                replyVoice(reply, "Gemini response")
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Voice assistant timed out", e)
                _voiceState.value = _voiceState.value.copy(isProcessing = false)
                replyVoice("The AI assistant timed out. Please try your question again.", null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Voice assistant failed", e)
                _voiceState.value = _voiceState.value.copy(isProcessing = false)
                replyVoice("Unable to reach the AI assistant right now: ${e.localizedMessage ?: "network error"}.", null)
            }
        }
    }

    private fun appendVoiceMessage(isUser: Boolean, text: String) {
        val msg = VoiceMessage(
            id = UUID.randomUUID().toString(),
            isUser = isUser,
            text = text
        )
        _voiceState.value = _voiceState.value.copy(
            messages = _voiceState.value.messages + msg
        )
    }

    private fun replyVoice(response: String, actionBadge: String?) {
        appendVoiceMessage(isUser = false, text = response)
        _voiceState.value = _voiceState.value.copy(lastCommandAction = actionBadge)
        speak(response)
    }

    override fun onCleared() {
        super.onCleared()
        locationTracker.stopTracking()
        voiceInput.stopListening()
        speechEngine.shutdown()
    }
}
