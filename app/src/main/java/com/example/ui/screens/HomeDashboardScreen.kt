package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Emergency
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.remote.AuthenticatedProfile
import com.example.model.AccessibilityMode
import com.example.model.AppLanguage
import com.example.model.PlaceItem
import com.example.model.UserSettings
import com.example.services.location.LocationSnapshot
import com.example.ui.components.AccessibleActionButton
import com.example.ui.components.RaahCard
import com.example.ui.theme.CautionAmber
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.LocalAccessibilityStyle
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.UrgentCrimson
import java.util.Calendar

@Composable
fun HomeDashboardScreen(
    settings: UserSettings,
    userProfile: AuthenticatedProfile,
    cloudSyncError: String?,
    locationSnapshot: LocationSnapshot,
    currentAddress: String,
    isListeningVoice: Boolean,
    partialTranscript: String = "",
    hasActiveNavigation: Boolean,
    savedPlaces: List<PlaceItem>,
    recentPlaces: List<PlaceItem>,
    onRequestLocationPermission: () -> Unit,
    onVoiceDestinationTap: () -> Unit,
    onQuickSearchSubmit: (String) -> Unit,
    onStartNavigationClick: () -> Unit,
    onExploreNearbyClick: () -> Unit,
    onCameraAssistanceClick: () -> Unit,
    onVoiceAssistantClick: () -> Unit,
    onReportObstacleClick: () -> Unit,
    onEmergencyClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onSelectPlace: (PlaceItem) -> Unit,
    onSpeak: (String) -> Unit
) {
    val context = LocalContext.current
    val a11y = LocalAccessibilityStyle.current
    val isBlindMode = settings.accessibilityMode == AccessibilityMode.BLIND
    val isHindi = settings.language == AppLanguage.HINDI

    var typedDestination by rememberSaveable { mutableStateOf("") }

    val locationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        onRequestLocationPermission()
    }

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onVoiceDestinationTap()
        } else {
            onSpeak("Microphone permission denied. You can type your destination below.")
        }
    }

    val greeting = rememberGreeting(isHindi)

    LaunchedEffect(isBlindMode) {
        if (isBlindMode) {
            onSpeak(
                "$greeting. RaahSaathi AI Dashboard. Current status: $currentAddress. Tap the large microphone button to say where you would like to go, or scroll down for Start Navigation, Camera Assistance, Voice Assistant, and Obstacle Reporting."
            )
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("home_dashboard_screen"),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top Header: Greeting + Mode Badge + Settings & Speak buttons
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "$greeting, ${userProfile.displayName.substringBefore(" ")}",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.semantics { heading() }
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Surface(
                            color = ElectricBlueContainer,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = "${userProfile.role.label} • ${settings.accessibilityMode.title} • ${settings.language.displayName}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(
                            onClick = {
                                onSpeak("RaahSaathi AI Dashboard. Location status: $currentAddress.")
                            },
                            modifier = Modifier
                                .size(52.dp)
                                .testTag("dashboard_read_aloud_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = "Read dashboard aloud",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = onSettingsClick,
                            modifier = Modifier
                                .size(52.dp)
                                .testTag("dashboard_settings_icon")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = "Open Settings",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                }
            }

            if (cloudSyncError != null) {
                item {
                    Surface(
                        color = CautionAmber.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, CautionAmber),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dashboard_sync_error_banner")
                    ) {
                        Text(
                            text = cloudSyncError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            // Current GPS Location Status Banner
            item {
                RaahCard(
                    onClick = {
                        if (!locationSnapshot.hasPermission) {
                            locationLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        } else {
                            onRequestLocationPermission()
                            onSpeak("Current location: $currentAddress")
                        }
                    },
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dashboard_location_card")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(
                                    if (locationSnapshot.point != null) SafeEmerald.copy(alpha = 0.2f)
                                    else CautionAmber.copy(alpha = 0.2f)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.LocationOn,
                                contentDescription = null,
                                tint = if (locationSnapshot.point != null) SafeEmerald else CautionAmber
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (locationSnapshot.point != null) "Current Location" else "Enable GPS Location",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = currentAddress,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Central Prominent Microphone Hero Card: "Where would you like to go?"
            item {
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    border = BorderStroke(
                        width = if (a11y.highContrast) 2.dp else 1.5.dp,
                        color = ElectricBlue.copy(alpha = 0.7f)
                    ),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        ElectricBlueContainer.copy(alpha = 0.85f),
                                        MaterialTheme.colorScheme.surface
                                    )
                                )
                            )
                            .padding(20.dp)
                    ) {
                        Button(
                            onClick = {
                                val hasMic = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasMic) {
                                    onVoiceDestinationTap()
                                } else {
                                    micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isListeningVoice) SafeEmerald else ElectricBlue,
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier
                                .size(if (isBlindMode) 112.dp else 94.dp)
                                .testTag("dashboard_center_mic_button")
                                .semantics {
                                    contentDescription = "Where would you like to go? Tap to speak a destination."
                                }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = null,
                                modifier = Modifier.size(44.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = when {
                                isListeningVoice && partialTranscript.isNotBlank() -> "Heard: \"$partialTranscript\""
                                isListeningVoice -> if (isHindi) "सुन रहा हूँ… बोलें" else "Listening… speak destination or command"
                                isHindi -> "आप कहाँ जाना चाहते हैं?"
                                else -> "Where would you like to go?"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = typedDestination,
                                onValueChange = { typedDestination = it },
                                placeholder = {
                                    Text(if (isHindi) "गंतव्य टाइप करें…" else "Type destination or landmark…")
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("dashboard_destination_input")
                            )
                            Button(
                                onClick = {
                                    if (typedDestination.isNotBlank()) {
                                        onQuickSearchSubmit(typedDestination)
                                    } else {
                                        onStartNavigationClick()
                                    }
                                },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .heightIn(min = 56.dp)
                                    .testTag("dashboard_search_go_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = "Search destination"
                                )
                            }
                        }
                    }
                }
            }

            // Primary CTA: START NAVIGATION (or Resume Live Navigation)
            item {
                AccessibleActionButton(
                    label = if (hasActiveNavigation) "RESUME LIVE NAVIGATION" else "START NAVIGATION",
                    subtitle = if (hasActiveNavigation) "Return to active turn-by-turn guidance" else "Search a destination & walk with voice + camera",
                    icon = Icons.Default.Navigation,
                    containerColor = if (hasActiveNavigation) SafeEmerald else ElectricBlue,
                    contentColor = Color.White,
                    onClick = onStartNavigationClick,
                    tag = "dashboard_start_navigation_button"
                )
            }

            // Core Companion Actions (Stacked full-width in Blind Mode; 2-column grid otherwise)
            item {
                if (isBlindMode) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        AccessibleActionButton(
                            label = "EXPLORE NEARBY",
                            subtitle = "Hospitals, bus stops, pharmacies, metro & more",
                            icon = Icons.Default.Explore,
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            onClick = onExploreNearbyClick,
                            tag = "dashboard_explore_nearby_button"
                        )
                        AccessibleActionButton(
                            label = "CAMERA ASSISTANCE",
                            subtitle = "Rear-camera obstacle awareness & Gemini Vision",
                            icon = Icons.Default.CameraAlt,
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            onClick = onCameraAssistanceClick,
                            tag = "dashboard_camera_assistance_button"
                        )
                        AccessibleActionButton(
                            label = "VOICE ASSISTANT",
                            subtitle = "English & Hindi spoken companion",
                            icon = Icons.Default.RecordVoiceOver,
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            onClick = onVoiceAssistantClick,
                            tag = "dashboard_voice_assistant_button"
                        )
                        AccessibleActionButton(
                            label = "REPORT AN OBSTACLE",
                            subtitle = "Log footpath or street hazards locally",
                            icon = Icons.Default.ReportProblem,
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = CautionAmber,
                            onClick = onReportObstacleClick,
                            tag = "dashboard_report_obstacle_button"
                        )
                        AccessibleActionButton(
                            label = "EMERGENCY SUPPORT",
                            subtitle = "Call emergency contact or share GPS coordinates",
                            icon = Icons.Default.Emergency,
                            containerColor = UrgentCrimson,
                            contentColor = Color.White,
                            onClick = onEmergencyClick,
                            tag = "dashboard_emergency_button"
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            DashboardTile(
                                title = "EXPLORE NEARBY",
                                subtitle = "Transit & essentials",
                                icon = Icons.Default.Explore,
                                accent = ElectricBlue,
                                onClick = onExploreNearbyClick,
                                tag = "dashboard_explore_nearby_button",
                                modifier = Modifier.weight(1f)
                            )
                            DashboardTile(
                                title = "CAMERA ASSISTANCE",
                                subtitle = "Rear-camera AI",
                                icon = Icons.Default.CameraAlt,
                                accent = SafeEmerald,
                                onClick = onCameraAssistanceClick,
                                tag = "dashboard_camera_assistance_button",
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            DashboardTile(
                                title = "VOICE ASSISTANT",
                                subtitle = "English & Hindi",
                                icon = Icons.Default.RecordVoiceOver,
                                accent = ElectricBlue,
                                onClick = onVoiceAssistantClick,
                                tag = "dashboard_voice_assistant_button",
                                modifier = Modifier.weight(1f)
                            )
                            DashboardTile(
                                title = "REPORT AN OBSTACLE",
                                subtitle = "Community alerts",
                                icon = Icons.Default.ReportProblem,
                                accent = CautionAmber,
                                onClick = onReportObstacleClick,
                                tag = "dashboard_report_obstacle_button",
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            DashboardTile(
                                title = "EMERGENCY",
                                subtitle = "SOS & location",
                                icon = Icons.Default.Emergency,
                                accent = UrgentCrimson,
                                onClick = onEmergencyClick,
                                tag = "dashboard_emergency_button",
                                modifier = Modifier.weight(1f)
                            )
                            DashboardTile(
                                title = "SETTINGS",
                                subtitle = "Voice & contrast",
                                icon = Icons.Default.Settings,
                                accent = MaterialTheme.colorScheme.onSurfaceVariant,
                                onClick = onSettingsClick,
                                tag = "dashboard_settings_button",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Saved Home Shortcut (if configured)
            if (settings.savedHomeLat != null && settings.savedHomeLng != null) {
                item {
                    RaahCard(
                        onClick = {
                            onSelectPlace(
                                PlaceItem(
                                    id = "saved_home",
                                    name = "Home",
                                    address = settings.savedHomeName.ifBlank { "Saved Home Location" },
                                    latitude = settings.savedHomeLat,
                                    longitude = settings.savedHomeLng,
                                    category = "Home",
                                    isSaved = true
                                )
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dashboard_home_shortcut")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Default.Home, contentDescription = null, tint = SafeEmerald)
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Navigate Home", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    settings.savedHomeName.ifBlank { "Saved Home Location" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Saved Destinations
            item {
                Text(
                    text = "Saved Destinations",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.semantics { heading() }
                )
                Spacer(modifier = Modifier.height(8.dp))
                if (savedPlaces.isEmpty()) {
                    Text(
                        text = "No saved destinations yet. Bookmark places during search or route planning for one-tap access.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(savedPlaces, key = { it.id }) { place ->
                            PlaceQuickChip(
                                place = place,
                                icon = Icons.Default.Bookmark,
                                onClick = { onSelectPlace(place) }
                            )
                        }
                    }
                }
            }

            // Recent Destinations
            item {
                Text(
                    text = "Recent Destinations",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.semantics { heading() }
                )
                Spacer(modifier = Modifier.height(8.dp))
                if (recentPlaces.isEmpty()) {
                    Text(
                        text = "Your recent walking routes will appear here automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        recentPlaces.take(4).forEach { place ->
                            RaahCard(
                                onClick = { onSelectPlace(place) },
                                contentPadding = PaddingValues(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("recent_place_${place.id}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.History,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = place.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = place.address,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(20.dp)) }
        }
    }
}

@Composable
private fun DashboardTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier
) {
    RaahCard(
        onClick = onClick,
        modifier = modifier
            .heightIn(min = 122.dp)
            .testTag(tag)
            .semantics { contentDescription = "$title. $subtitle" }
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(accent.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(24.dp)
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PlaceQuickChip(
    place: PlaceItem,
    icon: ImageVector,
    onClick: () -> Unit
) {
    RaahCard(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        modifier = Modifier.testTag("saved_chip_${place.id}")
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = SafeEmerald, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = place.name,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun rememberGreeting(isHindi: Boolean): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return if (isHindi) {
        when (hour) {
            in 5..11 -> "सुप्रभात"
            in 12..16 -> "नमस्कार"
            else -> "शुभ संध्या"
        }
    } else {
        when (hour) {
            in 5..11 -> "Good Morning"
            in 12..16 -> "Good Afternoon"
            else -> "Good Evening"
        }
    }
}
