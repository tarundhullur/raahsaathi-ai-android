package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Emergency
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.remote.AuthenticatedProfile
import com.example.model.AccessibilityMode
import com.example.model.AppLanguage
import com.example.model.CameraAiMode
import com.example.model.UserSettings
import com.example.ui.components.RaahCard
import com.example.ui.components.RaahTopBar
import com.example.ui.components.SafetyNoticeBanner
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.UrgentCrimson

@Composable
fun SettingsScreen(
    settings: UserSettings,
    userProfile: AuthenticatedProfile,
    onBack: () -> Unit,
    onUpdateSettings: ((UserSettings) -> UserSettings) -> Unit,
    onSaveHomeHere: () -> Boolean,
    onOpenEmergency: () -> Unit,
    onTestVibration: () -> Unit,
    onClearAllLocalData: () -> Unit,
    onSignOut: () -> Unit,
    onSpeak: (String) -> Unit
) {
    var showClearDialog by remember { mutableStateOf(false) }
    var showSignOutDialog by remember { mutableStateOf(false) }

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            title = { Text("Sign Out of RaahSaathi AI?") },
            text = {
                Text("You will be returned to the Google Sign-In screen. Your cloud-synced saved places and preferences will restore automatically when you sign back in.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutDialog = false
                        onSignOut()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = UrgentCrimson),
                    modifier = Modifier.testTag("settings_confirm_sign_out_button")
                ) {
                    Text("Sign Out")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Delete All Local Data?") },
            text = {
                Text("This permanently clears your saved destinations, recent places, community obstacle reports, home location, and emergency contact stored on this device.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearDialog = false
                        onClearAllLocalData()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = UrgentCrimson),
                    modifier = Modifier.testTag("settings_confirm_clear_button")
                ) {
                    Text("Delete Everything")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("Cancel") }
            }
        )
    }

    Scaffold(
        topBar = {
            RaahTopBar(
                title = "Settings",
                onBack = onBack,
                onSpeakSummary = {
                    onSpeak("Settings. Current mode: ${settings.accessibilityMode.title}, language ${settings.language.displayName}, voice speed ${"%.1f".format(settings.voiceSpeed)}.")
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("settings_screen"),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Account & Authorization
            item {
                RaahCard(modifier = Modifier.testTag("settings_account_card")) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccountCircle,
                                contentDescription = null,
                                tint = ElectricBlue
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = userProfile.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.semantics { heading() }
                                )
                                if (userProfile.email.isNotBlank()) {
                                    Text(
                                        text = userProfile.email,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        Surface(
                            color = (if (userProfile.isAdmin) SafeEmerald else ElectricBlue).copy(alpha = 0.18f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.VerifiedUser,
                                    contentDescription = null,
                                    tint = if (userProfile.isAdmin) SafeEmerald else ElectricBlue
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = userProfile.role.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (userProfile.isAdmin) SafeEmerald else ElectricBlue
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = if (userProfile.isAdmin) {
                            "Administrator permissions active: you can verify community obstacle reports, reopen resolved hazards, and manage moderation alongside your private saved places."
                        } else {
                            "Member permissions active: your saved destinations and profile are privately scoped to your account. You can submit obstacle reports, delete your own reports, and mark open community hazards as resolved or outdated."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = { showSignOutDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("settings_sign_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Logout,
                            contentDescription = null,
                            tint = UrgentCrimson
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Sign Out", color = UrgentCrimson, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // Accessibility Mode
            item {
                RaahCard {
                    Text("Accessibility Mode", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        AccessibilityMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.accessibilityMode == mode,
                                onClick = {
                                    onUpdateSettings {
                                        it.copy(
                                            accessibilityMode = mode,
                                            highContrast = mode != AccessibilityMode.STANDARD,
                                            largeText = mode == AccessibilityMode.LOW_VISION
                                        )
                                    }
                                    onSpeak(mode.spokenSummary)
                                },
                                label = { Text(mode.title.removeSuffix(" Mode")) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_mode_${mode.name.lowercase()}")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    SettingsToggleRow(
                        title = "High Contrast",
                        subtitle = "Pure black backgrounds with bright borders",
                        checked = settings.highContrast,
                        tag = "settings_high_contrast_switch",
                        onCheckedChange = { v -> onUpdateSettings { it.copy(highContrast = v) } }
                    )
                    SettingsToggleRow(
                        title = "Large Text",
                        subtitle = "Enlarge typography across every screen",
                        checked = settings.largeText,
                        tag = "settings_large_text_switch",
                        onCheckedChange = { v -> onUpdateSettings { it.copy(largeText = v) } }
                    )
                    SettingsToggleRow(
                        title = "Reduced Motion",
                        subtitle = "Minimize animations and transitions",
                        checked = settings.reducedMotion,
                        tag = "settings_reduced_motion_switch",
                        onCheckedChange = { v -> onUpdateSettings { it.copy(reducedMotion = v) } }
                    )
                }
            }

            // Language & Speech
            item {
                RaahCard {
                    Text("Language & Voice Guidance", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = settings.language == lang,
                                onClick = {
                                    onUpdateSettings { it.copy(language = lang) }
                                    onSpeak(
                                        if (lang == AppLanguage.HINDI) "भाषा हिन्दी में सेट की गई।"
                                        else "Language set to English."
                                    )
                                },
                                label = { Text("${lang.displayName} (${lang.nativeName})") },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_lang_${lang.code}")
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Extensible language architecture ready for additional Indian regional languages.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(14.dp))
                    Text("Voice Speed: ${"%.1f".format(settings.voiceSpeed)}x", style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = settings.voiceSpeed,
                        onValueChange = { v -> onUpdateSettings { it.copy(voiceSpeed = v) } },
                        valueRange = 0.6f..1.8f,
                        modifier = Modifier.testTag("settings_voice_speed_slider")
                    )

                    Text("Voice Volume: ${(settings.voiceVolume * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = settings.voiceVolume,
                        onValueChange = { v -> onUpdateSettings { it.copy(voiceVolume = v) } },
                        valueRange = 0.2f..1.0f,
                        modifier = Modifier.testTag("settings_voice_volume_slider")
                    )

                    OutlinedButton(
                        onClick = { onSpeak("RaahSaathi AI voice preview at current speed and volume.") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("settings_test_voice_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Test Voice Output")
                    }
                }
            }

            // Vibration & Camera & Map
            item {
                RaahCard {
                    Text("Haptics, Camera & Map", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                    Spacer(modifier = Modifier.height(8.dp))
                    SettingsToggleRow(
                        title = "Vibration Alerts",
                        subtitle = "Tactile pulses for left/right turns, off-route & obstacles",
                        checked = settings.vibrationEnabled,
                        tag = "settings_vibration_switch",
                        onCheckedChange = { v -> onUpdateSettings { it.copy(vibrationEnabled = v) } }
                    )
                    OutlinedButton(
                        onClick = onTestVibration,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("settings_test_vibration_button")
                    ) {
                        Icon(Icons.Default.Vibration, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Test Haptic Cue")
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Default Camera Assistance Mode", style = MaterialTheme.typography.labelLarge)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        CameraAiMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.cameraAiMode == mode,
                                onClick = { onUpdateSettings { it.copy(cameraAiMode = mode) } },
                                label = {
                                    Text(
                                        when (mode) {
                                            CameraAiMode.REAL_AI -> "Real AI"
                                            CameraAiMode.DEMO -> "Demo"
                                            CameraAiMode.CAMERA_ONLY -> "Cam Only"
                                        }
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            )
                        }
                    }

                    SettingsToggleRow(
                        title = "AI Single-Frame Upload Consent",
                        subtitle = "Required before Real AI analyzes a captured camera photo",
                        checked = settings.cameraUploadConsentGranted,
                        tag = "settings_camera_consent_switch",
                        onCheckedChange = { v -> onUpdateSettings { it.copy(cameraUploadConsentGranted = v) } }
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Default Map Zoom Level: ${settings.mapZoomDefault}", style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = settings.mapZoomDefault.toFloat(),
                        onValueChange = { v -> onUpdateSettings { it.copy(mapZoomDefault = v.toInt()) } },
                        valueRange = 13f..18f,
                        steps = 4,
                        modifier = Modifier.testTag("settings_map_zoom_slider")
                    )
                }
            }

            // Saved Home & Emergency Contact
            item {
                RaahCard {
                    Text("Saved Home & Emergency", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (settings.savedHomeLat != null) "Home: ${settings.savedHomeName}" else "No home location saved yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            val ok = onSaveHomeHere()
                            onSpeak(
                                if (ok) "Current GPS location saved as your Home destination."
                                else "Unable to save Home yet — wait for a GPS fix first."
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("settings_save_home_button")
                    ) {
                        Icon(Icons.Default.Home, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Set Current GPS Location as Home")
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onOpenEmergency,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("settings_open_emergency_button")
                    ) {
                        Icon(Icons.Default.Emergency, contentDescription = null, tint = UrgentCrimson)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Manage Emergency Contact")
                    }
                }
            }

            // Privacy & Delete Local Data
            item {
                RaahCard {
                    Text("Privacy & Data Control", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "All preferences, saved destinations, obstacle reports, and emergency contacts stay on your device. Camera frames are never continuously uploaded.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = { showClearDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = UrgentCrimson, contentColor = Color.White),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("settings_clear_data_button")
                    ) {
                        Icon(Icons.Default.DeleteForever, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Delete All Locally Stored Data")
                    }
                }
            }

            // About RaahSaathi AI
            item {
                RaahCard {
                    Text("About RaahSaathi AI", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "RaahSaathi AI — Your Eyes-Free Companion. Your Path to Independence.\nMaps & geocoding powered by OpenStreetMap & Nominatim. Pedestrian routing powered by OSRM. On-demand Vision & Voice AI powered by Firebase AI Logic.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    SafetyNoticeBanner(text = stringResource(R.string.safety_mobility_disclaimer))
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    tag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag)
        )
    }
}
