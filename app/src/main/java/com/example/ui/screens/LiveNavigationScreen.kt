package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.TurnLeft
import androidx.compose.material.icons.filled.TurnRight
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RemoveRedEye
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Straight
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.model.AppLanguage
import com.example.model.CameraAiMode
import com.example.model.GeoPoint
import com.example.model.ObstacleReport
import com.example.model.UserSettings
import com.example.services.maps.GeoMath
import com.example.ui.components.CameraCaptureHandle
import com.example.ui.components.OsmMapView
import com.example.ui.components.RearCameraPreview
import com.example.ui.theme.CautionAmber
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NavyCanvas
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.UrgentCrimson
import com.example.viewmodel.CameraAiState
import com.example.viewmodel.LiveNavigationState
import kotlin.math.roundToInt

/**
 * SCREEN 7: LIVE NAVIGATION — Central Experience combining real GPS tracking,
 * live OpenStreetMap walking route, movable/expandable rear-camera preview,
 * spoken turn-by-turn guidance, and haptic alerts.
 */
@Composable
fun LiveNavigationScreen(
    navState: LiveNavigationState,
    cameraAiState: CameraAiState,
    settings: UserSettings,
    userLocation: GeoPoint?,
    obstacles: List<ObstacleReport>,
    onPauseNav: () -> Unit,
    onResumeNav: () -> Unit,
    onStopNav: () -> Unit,
    onRepeatInstruction: () -> Unit,
    onOpenVoiceAssistant: () -> Unit,
    onToggleCameraPaused: () -> Unit,
    onToggleCameraExpanded: () -> Unit,
    onAnalyzeLiveFrame: (Bitmap) -> Unit,
    onRunDemoDetection: () -> Unit,
    onSpeak: (String) -> Unit
) {
    val context = LocalContext.current
    val route = navState.route

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (!granted) {
            onSpeak("Camera permission denied. Live GPS navigation continues without camera preview.")
        } else {
            onSpeak("Rear camera preview enabled alongside live navigation.")
        }
    }

    val captureHandle = remember { CameraCaptureHandle() }
    var panelOffsetX by remember { mutableFloatStateOf(0f) }
    var panelOffsetY by remember { mutableFloatStateOf(0f) }

    val activeStep = route?.steps?.getOrNull(navState.currentStepIndex)
    val currentInstruction = activeStep?.instruction
        ?: if (settings.language == AppLanguage.HINDI) "सीधे चलते रहें।" else "Continue straight."
    val maneuverIcon = when {
        navState.arrived || activeStep?.maneuverType == "arrive" -> Icons.Default.Flag
        activeStep?.modifier?.contains("left", true) == true -> Icons.Default.TurnLeft
        activeStep?.modifier?.contains("right", true) == true -> Icons.Default.TurnRight
        else -> Icons.Default.Straight
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NavyCanvas)
            .testTag("live_navigation_screen")
    ) {
        // 1. Full-Bleed Live OpenStreetMap with Route & Markers
        val mapCenter = userLocation
            ?: route?.origin
            ?: GeoPoint(28.6139, 77.2090)

        OsmMapView(
            center = mapCenter,
            userLocation = userLocation,
            destination = route?.destination?.let { GeoPoint(it.latitude, it.longitude) },
            routePolyline = route?.geometry.orEmpty(),
            obstacles = obstacles,
            initialZoom = settings.mapZoomDefault,
            followCenter = true,
            showControls = true,
            modifier = Modifier.fillMaxSize()
        )

        // 2. Top High-Contrast Guidance Banner
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                color = if (navState.isOffRoute) UrgentCrimson else NavyCanvas.copy(alpha = 0.94f),
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(
                    width = 2.dp,
                    color = if (navState.isOffRoute) Color.White else ElectricBlue
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("live_nav_guidance_banner")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(14.dp)
                ) {
                    Icon(
                        imageVector = if (navState.isOffRoute) Icons.Default.Warning else maneuverIcon,
                        contentDescription = null,
                        tint = if (navState.isOffRoute) Color.White else SafeEmerald,
                        modifier = Modifier.size(40.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (navState.isOffRoute) {
                                "Off planned route — recalculating…"
                            } else if (navState.isPaused) {
                                "Navigation Paused"
                            } else {
                                currentInstruction
                            },
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            Text(
                                text = "Remaining: ${GeoMath.formatDistance(navState.remainingDistanceMeters, settings.language)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.9f)
                            )
                            Text(
                                text = "ETA: ${GeoMath.formatDuration(navState.remainingDurationSeconds, settings.language)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = SafeEmerald
                            )
                        }
                    }
                    IconButton(
                        onClick = onRepeatInstruction,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("live_nav_repeat_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = "Repeat current direction",
                            tint = Color.White
                        )
                    }
                }
            }

            // Safety reminder pill (Never replace white cane / guide dog / screen-free walking)
            Surface(
                color = NavyCanvas.copy(alpha = 0.85f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, CautionAmber.copy(alpha = 0.6f))
            ) {
                Text(
                    text = "Listen to voice guidance — keep using your white cane or mobility aid. Do not rely on the screen while walking.",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }

        // 3. Movable, Expandable Live Rear-Camera Panel Overlay
        val panelWidth = if (navState.cameraPanelExpanded) 310.dp else 172.dp
        val panelHeight = if (navState.cameraPanelExpanded) 280.dp else 188.dp

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = NavyCanvas.copy(alpha = 0.95f),
            border = BorderStroke(2.dp, ElectricBlue),
            shadowElevation = 10.dp,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 12.dp, bottom = 148.dp)
                .offset { IntOffset(panelOffsetX.roundToInt(), panelOffsetY.roundToInt()) }
                .size(width = panelWidth, height = panelHeight)
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        panelOffsetX = (panelOffsetX + dragAmount.x).coerceIn(-60f, 360f)
                        panelOffsetY = (panelOffsetY + dragAmount.y).coerceIn(-420f, 120f)
                    }
                }
                .testTag("live_nav_camera_panel")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Camera Panel Header Bar (Drag handle + Pause + Expand/Minimize)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF101C33))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (navState.cameraPanelPaused) "Cam Paused" else "Rear Cam",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (navState.cameraPanelPaused) CautionAmber else SafeEmerald,
                        maxLines = 1
                    )
                    Row {
                        IconButton(
                            onClick = onToggleCameraPaused,
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("live_camera_pause_button")
                        ) {
                            Icon(
                                imageVector = if (navState.cameraPanelPaused) Icons.Default.CameraAlt else Icons.Default.VideocamOff,
                                contentDescription = if (navState.cameraPanelPaused) "Resume camera preview" else "Pause camera preview",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = onToggleCameraExpanded,
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("live_camera_expand_button")
                        ) {
                            Icon(
                                imageVector = if (navState.cameraPanelExpanded) Icons.Default.CloseFullscreen else Icons.Default.OpenInFull,
                                contentDescription = if (navState.cameraPanelExpanded) "Minimize camera panel" else "Expand camera panel",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // Live Rear Camera Feed or Permission Prompt
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    if (hasCameraPermission) {
                        RearCameraPreview(
                            isActive = true,
                            isPaused = navState.cameraPanelPaused,
                            captureHandle = captureHandle,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(8.dp)
                        ) {
                            Text(
                                text = "Camera off",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Button(
                                onClick = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("live_camera_grant_button")
                            ) {
                                Text("Enable Cam", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }

                // On-demand Quick Obstacle Check footer (respects Real AI consent / Demo / Camera-Only)
                if (hasCameraPermission && !navState.cameraPanelPaused && settings.cameraAiMode != CameraAiMode.CAMERA_ONLY) {
                    Button(
                        onClick = {
                            if (settings.cameraAiMode == CameraAiMode.DEMO) {
                                onRunDemoDetection()
                            } else {
                                captureHandle.captureSingleFrame(
                                    executor = ContextCompat.getMainExecutor(context),
                                    onCaptured = onAnalyzeLiveFrame,
                                    onError = { err -> onSpeak(err) }
                                )
                            }
                        },
                        enabled = !cameraAiState.isAnalyzing,
                        shape = RoundedCornerShape(0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricBlue,
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(38.dp)
                            .testTag("live_camera_analyze_button")
                    ) {
                        Icon(Icons.Default.RemoveRedEye, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = when {
                                cameraAiState.isAnalyzing -> "Analyzing…"
                                settings.cameraAiMode == CameraAiMode.DEMO -> "Demo Check"
                                else -> "Analyze Ahead"
                            },
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
        }

        // 4. Bottom Navigation Control Dock
        Surface(
            color = NavyCanvas.copy(alpha = 0.96f),
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = { if (navState.isPaused) onResumeNav() else onPauseNav() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .testTag("live_nav_pause_resume_button")
                    ) {
                        Icon(
                            imageVector = if (navState.isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (navState.isPaused) "Resume" else "Pause")
                    }

                    Button(
                        onClick = onOpenVoiceAssistant,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricBlue,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .testTag("live_nav_voice_button")
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Voice")
                    }
                }

                // Large Unmistakable STOP NAVIGATION button
                Button(
                    onClick = onStopNav,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = UrgentCrimson,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 58.dp)
                        .testTag("live_nav_stop_button")
                        .semantics { contentDescription = "Stop Navigation" }
                ) {
                    Icon(Icons.Default.Stop, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "STOP NAVIGATION",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
