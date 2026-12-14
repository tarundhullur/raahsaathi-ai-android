package com.example

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.model.Routes
import com.example.services.ai.configureAppCheck
import com.example.services.auth.AuthManager
import com.example.services.auth.authStateFlow
import com.example.ui.screens.AccessibilitySetupScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CameraAssistanceScreen
import com.example.ui.screens.CommunityReportsScreen
import com.example.ui.screens.DestinationSearchScreen
import com.example.ui.screens.EmergencySupportScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.LiveNavigationScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.RoutePlanningScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.VoiceAssistantScreen
import com.example.ui.theme.RaahSaathiTheme
import com.example.viewmodel.RaahSaathiViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1 (MANDATORY): Configure Firebase App Check with launch intent before UI/ViewModels
        configureAppCheck(this, intent)

        // STEP 2: Edge-to-edge layout
        enableEdgeToEdge()

        setContent {
            RaahSaathiRoot()
        }
    }
}

/**
 * Root authentication gate:
 * - Shows the branded Splash screen first.
 * - While signed out (`currentUser == null`), displays [AuthScreen] and NEVER instantiates
 *   authenticated feature ViewModels or Firestore snapshot listeners.
 * - Once signed in, scopes [AuthenticatedRaahSaathiApp] and [RaahSaathiViewModel] to `user.uid`
 *   using `key(user.uid)` and `viewModel(key = user.uid, ...)` so sign-out or account switches
 *   immediately cancel all Firestore listeners and prevent cross-account data leaks.
 */
@Composable
fun RaahSaathiRoot() {
    val authFlow = remember { Firebase.auth.authStateFlow() }
    val currentUser by authFlow.collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)
    var splashCompleted by rememberSaveable { mutableStateOf(false) }

    if (!splashCompleted) {
        RaahSaathiTheme {
            Surface(modifier = Modifier.fillMaxSize()) {
                SplashScreen(
                    onboardingCompleted = false,
                    onFinished = { splashCompleted = true }
                )
            }
        }
        return
    }

    val user = currentUser
    if (user == null) {
        RaahSaathiTheme {
            Surface(modifier = Modifier.fillMaxSize()) {
                AuthScreen()
            }
        }
    } else {
        key(user.uid) {
            AuthenticatedRaahSaathiApp(user = user)
        }
    }
}

@Composable
fun AuthenticatedRaahSaathiApp(user: FirebaseUser) {
    val context = LocalContext.current
    val application = context.applicationContext as Application
    val scope = rememberCoroutineScope()

    val vm: RaahSaathiViewModel = viewModel(
        key = user.uid,
        factory = viewModelFactory {
            initializer {
                RaahSaathiViewModel(
                    application = application,
                    currentUser = user
                )
            }
        }
    )

    val settings by vm.settings.collectAsStateWithLifecycle()
    val userProfile by vm.userProfile.collectAsStateWithLifecycle()
    val cloudSyncError by vm.cloudSyncError.collectAsStateWithLifecycle()
    val locationSnapshot by vm.locationSnapshot.collectAsStateWithLifecycle()
    val currentAddress by vm.currentAddress.collectAsStateWithLifecycle()
    val savedPlaces by vm.savedPlaces.collectAsStateWithLifecycle()
    val recentPlaces by vm.recentPlaces.collectAsStateWithLifecycle()
    val obstacleReports by vm.obstacleReports.collectAsStateWithLifecycle()
    val searchState by vm.searchState.collectAsStateWithLifecycle()
    val selectedCategory by vm.selectedCategory.collectAsStateWithLifecycle()
    val routeState by vm.routeState.collectAsStateWithLifecycle()
    val liveNav by vm.liveNav.collectAsStateWithLifecycle()
    val cameraAi by vm.cameraAi.collectAsStateWithLifecycle()
    val voiceState by vm.voiceState.collectAsStateWithLifecycle()
    val isListening by vm.voiceInput.isListening.collectAsStateWithLifecycle()
    val partialTranscript by vm.voiceInput.partialTranscript.collectAsStateWithLifecycle()
    val pendingNavRoute by vm.pendingNavRoute.collectAsStateWithLifecycle()

    val navController = rememberNavController()
    val startRoute = remember(settings.onboardingCompleted) {
        if (settings.onboardingCompleted) Routes.DASHBOARD else Routes.ONBOARDING
    }

    LaunchedEffect(pendingNavRoute) {
        val target = pendingNavRoute ?: return@LaunchedEffect
        navController.navigate(target) {
            launchSingleTop = true
        }
        vm.consumePendingRoute()
    }

    RaahSaathiTheme(
        accessibilityMode = settings.accessibilityMode,
        highContrast = settings.highContrast,
        largeText = settings.largeText,
        reducedMotion = settings.reducedMotion
    ) {
        Surface(modifier = Modifier.fillMaxSize()) {
            NavHost(
                navController = navController,
                startDestination = startRoute
            ) {
                // SCREEN 2: ONBOARDING
                composable(Routes.ONBOARDING) {
                    OnboardingScreen(
                        onSpeak = { vm.speak(it) },
                        onComplete = {
                            navController.navigate(Routes.ACCESSIBILITY_SETUP) {
                                popUpTo(Routes.ONBOARDING) { inclusive = true }
                            }
                        }
                    )
                }

                // SCREEN 3: ACCESSIBILITY SETUP
                composable(Routes.ACCESSIBILITY_SETUP) {
                    AccessibilitySetupScreen(
                        initialMode = settings.accessibilityMode,
                        onSpeak = { vm.speak(it) },
                        onConfirmMode = { mode ->
                            vm.completeOnboarding(mode)
                            navController.navigate(Routes.DASHBOARD) {
                                popUpTo(Routes.ACCESSIBILITY_SETUP) { inclusive = true }
                            }
                        }
                    )
                }

                // SCREEN 4: HOME DASHBOARD
                composable(Routes.DASHBOARD) {
                    LaunchedEffect(Unit) {
                        if (vm.locationTracker.hasLocationPermission()) {
                            vm.locationTracker.startTracking()
                        }
                    }
                    HomeDashboardScreen(
                        settings = settings,
                        userProfile = userProfile,
                        cloudSyncError = cloudSyncError,
                        locationSnapshot = locationSnapshot,
                        currentAddress = currentAddress,
                        isListeningVoice = isListening,
                        partialTranscript = partialTranscript,
                        hasActiveNavigation = liveNav.isActive,
                        savedPlaces = savedPlaces,
                        recentPlaces = recentPlaces,
                        onRequestLocationPermission = { vm.locationTracker.refreshPermissionState() },
                        onVoiceDestinationTap = {
                            if (isListening) {
                                vm.voiceInput.stopListening()
                            } else {
                                vm.startVoiceListening { spoken ->
                                    vm.handleVoiceDestinationInput(spoken, fromDashboard = true)
                                }
                            }
                        },
                        onQuickSearchSubmit = { query ->
                            vm.handleVoiceDestinationInput(query, fromDashboard = true)
                        },
                        onStartNavigationClick = {
                            if (liveNav.isActive) {
                                navController.navigate(Routes.LIVE_NAVIGATION)
                            } else {
                                navController.navigate(Routes.SEARCH)
                            }
                        },
                        onExploreNearbyClick = { navController.navigate(Routes.SEARCH) },
                        onCameraAssistanceClick = { navController.navigate(Routes.CAMERA_ASSISTANCE) },
                        onVoiceAssistantClick = { navController.navigate(Routes.VOICE_ASSISTANT) },
                        onReportObstacleClick = { navController.navigate(Routes.COMMUNITY_REPORTS) },
                        onEmergencyClick = { navController.navigate(Routes.EMERGENCY) },
                        onSettingsClick = { navController.navigate(Routes.SETTINGS) },
                        onSelectPlace = { place ->
                            vm.planRouteTo(place)
                            navController.navigate(Routes.ROUTE_PLANNING)
                        },
                        onSpeak = { vm.speak(it) }
                    )
                }

                // SCREEN 5: DESTINATION SEARCH
                composable(Routes.SEARCH) {
                    DestinationSearchScreen(
                        searchState = searchState,
                        selectedCategory = selectedCategory,
                        userLocation = locationSnapshot.point,
                        language = settings.language,
                        isListening = isListening,
                        partialTranscript = partialTranscript,
                        savedPlaces = savedPlaces,
                        recentPlaces = recentPlaces,
                        onBack = { navController.popBackStack() },
                        onSearch = { vm.searchDestinations(it) },
                        onSelectCategory = { vm.searchNearbyCategory(it) },
                        onVoiceSearchTap = {
                            if (isListening) {
                                vm.voiceInput.stopListening()
                            } else {
                                vm.startVoiceListening { spoken ->
                                    vm.handleVoiceDestinationInput(spoken, fromDashboard = false)
                                }
                            }
                        },
                        onRequestLocationPermission = { vm.locationTracker.refreshPermissionState() },
                        onSelectPlace = { place ->
                            vm.planRouteTo(place)
                            navController.navigate(Routes.ROUTE_PLANNING)
                        },
                        onToggleSave = { vm.toggleSavedPlace(it) },
                        onSpeak = { vm.speak(it) }
                    )
                }

                // SCREEN 6: ROUTE PLANNING
                composable(Routes.ROUTE_PLANNING) {
                    RoutePlanningScreen(
                        routeState = routeState,
                        userLocation = locationSnapshot.point,
                        obstacles = obstacleReports,
                        savedPlaceIds = savedPlaces.map { it.id }.toSet(),
                        language = settings.language,
                        onBack = { navController.popBackStack() },
                        onRetry = { vm.planRouteTo(it) },
                        onToggleSave = { vm.toggleSavedPlace(it) },
                        onStartNavigation = { route ->
                            vm.startLiveNavigation(route)
                            navController.navigate(Routes.LIVE_NAVIGATION)
                        },
                        onSpeak = { vm.speak(it) }
                    )
                }

                // SCREEN 7: LIVE NAVIGATION (MAP + MOVABLE CAMERA + VOICE + HAPTICS)
                composable(Routes.LIVE_NAVIGATION) {
                    LiveNavigationScreen(
                        navState = liveNav,
                        cameraAiState = cameraAi,
                        settings = settings,
                        userLocation = locationSnapshot.point,
                        obstacles = obstacleReports,
                        onPauseNav = { vm.pauseNavigation() },
                        onResumeNav = { vm.resumeNavigation() },
                        onStopNav = {
                            vm.stopNavigation()
                            navController.popBackStack(Routes.DASHBOARD, inclusive = false)
                        },
                        onRepeatInstruction = { vm.speechEngine.repeatLast() },
                        onOpenVoiceAssistant = { navController.navigate(Routes.VOICE_ASSISTANT) },
                        onToggleCameraPaused = { vm.toggleLiveCameraPaused() },
                        onToggleCameraExpanded = { vm.toggleLiveCameraExpanded() },
                        onAnalyzeLiveFrame = { bmp -> vm.analyzeCapturedFrameWithGemini(bmp) },
                        onRunDemoDetection = { vm.runDemoCameraDetection() },
                        onSpeak = { vm.speak(it) }
                    )
                }

                // SCREEN 8: AI CAMERA ASSISTANCE
                composable(Routes.CAMERA_ASSISTANCE) {
                    CameraAssistanceScreen(
                        cameraState = cameraAi,
                        settings = settings,
                        onBack = { navController.popBackStack() },
                        onSetCameraActive = { vm.setCameraActive(it) },
                        onSetCameraPaused = { vm.setCameraPaused(it) },
                        onSelectMode = { vm.setCameraAiMode(it) },
                        onGrantUploadConsent = { vm.grantCameraUploadConsent(it) },
                        onAnalyzeFrame = { bmp -> vm.analyzeCapturedFrameWithGemini(bmp) },
                        onRunDemoDetection = { vm.runDemoCameraDetection() },
                        onSpeak = { vm.speak(it) }
                    )
                }

                // SCREEN 9: VOICE ASSISTANT
                composable(Routes.VOICE_ASSISTANT) {
                    VoiceAssistantScreen(
                        voiceState = voiceState,
                        language = settings.language,
                        isListening = isListening,
                        partialTranscript = partialTranscript,
                        speechAvailable = vm.voiceInput.isAvailable,
                        onBack = { navController.popBackStack() },
                        onSelectLanguage = { lang ->
                            vm.updateSettings { it.copy(language = lang) }
                        },
                        onStartListening = {
                            vm.startVoiceListening { spoken -> vm.processVoiceCommand(spoken) }
                        },
                        onStopListening = { vm.voiceInput.stopListening() },
                        onSendCommand = { vm.processVoiceCommand(it) },
                        onSpeak = { vm.speak(it) }
                    )
                }

                // SCREEN 10: COMMUNITY OBSTACLE REPORTS
                composable(Routes.COMMUNITY_REPORTS) {
                    CommunityReportsScreen(
                        reports = obstacleReports,
                        userProfile = userProfile,
                        cloudSyncError = cloudSyncError,
                        userLocation = locationSnapshot.point,
                        currentAddress = currentAddress,
                        onBack = { navController.popBackStack() },
                        onRequestLocation = { vm.locationTracker.refreshPermissionState() },
                        onSubmitReport = { cat, desc, uri, consent ->
                            vm.submitObstacleReport(cat, desc, uri, consent)
                        },
                        onUpdateStatus = { report, status -> vm.updateReportStatus(report, status) },
                        onDeleteReport = { vm.deleteObstacleReport(it) },
                        onSpeak = { vm.speak(it) }
                    )
                }

                // SCREEN 11: SETTINGS
                composable(Routes.SETTINGS) {
                    SettingsScreen(
                        settings = settings,
                        userProfile = userProfile,
                        onBack = { navController.popBackStack() },
                        onUpdateSettings = { vm.updateSettings(it) },
                        onSaveHomeHere = { vm.setHomeToCurrentLocation() },
                        onOpenEmergency = { navController.navigate(Routes.EMERGENCY) },
                        onTestVibration = { vm.haptics.vibrateRightTurn() },
                        onClearAllLocalData = { vm.clearAllLocalData() },
                        onSignOut = {
                            scope.launch {
                                AuthManager.signOut(context)
                            }
                        },
                        onSpeak = { vm.speak(it) }
                    )
                }

                // SCREEN 12: EMERGENCY SUPPORT
                composable(Routes.EMERGENCY) {
                    EmergencySupportScreen(
                        settings = settings,
                        userLocation = locationSnapshot.point,
                        currentAddress = currentAddress,
                        onBack = { navController.popBackStack() },
                        onSaveContact = { n, p, r ->
                            vm.updateSettings {
                                it.copy(
                                    emergencyContactName = n,
                                    emergencyContactPhone = p,
                                    emergencyContactRelation = r
                                )
                            }
                        },
                        onSpeak = { vm.speak(it) }
                    )
                }
            }
        }
    }
}
