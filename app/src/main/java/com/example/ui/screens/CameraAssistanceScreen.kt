package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RemoveRedEye
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.model.CameraAiMode
import com.example.model.DetectionRecord
import com.example.model.UserSettings
import com.example.ui.components.AccessibleActionButton
import com.example.ui.components.CameraCaptureHandle
import com.example.ui.components.RaahCard
import com.example.ui.components.RaahTopBar
import com.example.ui.components.RearCameraPreview
import com.example.ui.components.SafetyNoticeBanner
import com.example.ui.theme.CautionAmber
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.UrgentCrimson
import com.example.viewmodel.CameraAiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CameraAssistanceScreen(
    cameraState: CameraAiState,
    settings: UserSettings,
    onBack: () -> Unit,
    onSetCameraActive: (Boolean) -> Unit,
    onSetCameraPaused: (Boolean) -> Unit,
    onSelectMode: (CameraAiMode) -> Unit,
    onGrantUploadConsent: (Boolean) -> Unit,
    onAnalyzeFrame: (Bitmap) -> Unit,
    onRunDemoDetection: () -> Unit,
    onSpeak: (String) -> Unit
) {
    val context = LocalContext.current
    val captureHandle = remember { CameraCaptureHandle() }
    var showConsentDialog by remember { mutableStateOf(false) }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (granted) {
            onSetCameraActive(true)
            onSpeak("Camera permission granted. Rear camera started.")
        } else {
            onSpeak("Camera permission was denied. You can still test Demo Simulation Mode safely.")
        }
    }

    if (showConsentDialog) {
        AlertDialog(
            onDismissRequest = { showConsentDialog = false },
            title = { Text("Consent for Single-Frame AI Analysis") },
            text = {
                Text(
                    "RaahSaathi AI never streams or continuously uploads camera footage. " +
                        "With your consent, only the single frame captured when you tap Analyze Surroundings " +
                        "will be sent securely via Firebase AI Logic to Gemini Vision for obstacle description."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConsentDialog = false
                        onGrantUploadConsent(true)
                        captureHandle.captureSingleFrame(
                            executor = ContextCompat.getMainExecutor(context),
                            onCaptured = onAnalyzeFrame,
                            onError = { err -> onSpeak(err) }
                        )
                    },
                    modifier = Modifier.testTag("camera_consent_allow_button")
                ) {
                    Text("Allow & Analyze")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showConsentDialog = false },
                    modifier = Modifier.testTag("camera_consent_cancel_button")
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    Scaffold(
        topBar = {
            RaahTopBar(
                title = "AI Camera Assistance",
                onBack = onBack,
                onSpeakSummary = {
                    val modeMsg = when (settings.cameraAiMode) {
                        CameraAiMode.DEMO -> "AI obstacle detection is currently in demonstration mode."
                        CameraAiMode.REAL_AI -> "Real AI mode using Gemini Vision on demand with consent."
                        CameraAiMode.CAMERA_ONLY -> "Camera only mode active."
                    }
                    onSpeak("Camera Assistance. $modeMsg ${cameraState.statusText}.")
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("camera_assistance_screen"),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Mandatory Demo Mode Banner when in Demo Mode
            if (settings.cameraAiMode == CameraAiMode.DEMO) {
                item {
                    SafetyNoticeBanner(
                        text = stringResource(R.string.demo_mode_banner) +
                            " Switch to Real AI (Gemini Vision) to analyze live rear-camera frames on demand."
                    )
                }
            }

            // Mode Switcher (Real AI / Demo / Camera-Only)
            item {
                Text(
                    text = "AI Detection Mode",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics { heading() }
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    CameraAiMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.cameraAiMode == mode,
                            onClick = { onSelectMode(mode) },
                            label = {
                                Text(
                                    text = when (mode) {
                                        CameraAiMode.REAL_AI -> "Real AI"
                                        CameraAiMode.DEMO -> "Demo"
                                        CameraAiMode.CAMERA_ONLY -> "Cam Only"
                                    },
                                    style = MaterialTheme.typography.labelLarge
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("camera_mode_${mode.name.lowercase()}")
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = settings.cameraAiMode.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Live Rear Camera Feed Box
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp)
                        .clip(RoundedCornerShape(22.dp))
                ) {
                    if (hasCameraPermission) {
                        RearCameraPreview(
                            isActive = cameraState.isCameraActive,
                            isPaused = cameraState.isCameraPaused,
                            captureHandle = captureHandle,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        RaahCard(
                            modifier = Modifier.fillMaxSize(),
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Column(
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.fillMaxSize()
                            ) {
                                Icon(
                                    Icons.Default.CameraAlt,
                                    contentDescription = null,
                                    tint = ElectricBlue,
                                    modifier = Modifier.size(44.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "Camera permission is required for live rear-camera assistance.",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                Button(
                                    onClick = { permLauncher.launch(Manifest.permission.CAMERA) },
                                    modifier = Modifier.testTag("camera_request_permission_button")
                                ) {
                                    Text("Grant Camera Permission")
                                }
                            }
                        }
                    }

                    // Status Overlay Chip
                    Surface(
                        color = Color.Black.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            if (cameraState.isAnalyzing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = ElectricBlue
                                )
                            }
                            Text(
                                text = "Perm: ${if (hasCameraPermission) "Granted" else "Denied"} • ${cameraState.statusText}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            // Start / Pause / Stop Camera Controls
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = {
                            if (!hasCameraPermission) {
                                permLauncher.launch(Manifest.permission.CAMERA)
                            } else {
                                onSetCameraActive(true)
                                onSetCameraPaused(false)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SafeEmerald, contentColor = Color.Black),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .testTag("camera_start_button")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Start")
                    }

                    Button(
                        onClick = { onSetCameraPaused(!cameraState.isCameraPaused) },
                        enabled = cameraState.isCameraActive,
                        colors = ButtonDefaults.buttonColors(containerColor = CautionAmber, contentColor = Color.Black),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .testTag("camera_pause_button")
                    ) {
                        Icon(Icons.Default.Pause, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (cameraState.isCameraPaused) "Resume" else "Pause")
                    }

                    Button(
                        onClick = { onSetCameraActive(false) },
                        enabled = cameraState.isCameraActive,
                        colors = ButtonDefaults.buttonColors(containerColor = UrgentCrimson, contentColor = Color.White),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .testTag("camera_stop_button")
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Stop")
                    }
                }
            }

            // Primary On-Demand Analyze Button
            if (settings.cameraAiMode != CameraAiMode.CAMERA_ONLY) {
                item {
                    AccessibleActionButton(
                        label = when {
                            cameraState.isAnalyzing -> "Analyzing Frame…"
                            settings.cameraAiMode == CameraAiMode.DEMO -> "Run Demo Obstacle Check"
                            else -> "Analyze Surroundings (Gemini Vision)"
                        },
                        subtitle = if (settings.cameraAiMode == CameraAiMode.REAL_AI)
                            "Sends 1 captured frame on demand — never streams video"
                        else
                            "Simulates directional obstacle alert (Left / Centre / Right)",
                        icon = Icons.Default.RemoveRedEye,
                        enabled = !cameraState.isAnalyzing,
                        onClick = {
                            if (settings.cameraAiMode == CameraAiMode.DEMO) {
                                onRunDemoDetection()
                            } else {
                                if (!hasCameraPermission) {
                                    permLauncher.launch(Manifest.permission.CAMERA)
                                } else if (!cameraState.isCameraActive || cameraState.isCameraPaused) {
                                    onSetCameraActive(true)
                                    onSetCameraPaused(false)
                                    onSpeak("Camera started. Tap Analyze again once preview appears.")
                                } else if (!settings.cameraUploadConsentGranted) {
                                    showConsentDialog = true
                                } else {
                                    captureHandle.captureSingleFrame(
                                        executor = ContextCompat.getMainExecutor(context),
                                        onCaptured = onAnalyzeFrame,
                                        onError = { err -> onSpeak(err) }
                                    )
                                }
                            }
                        },
                        tag = "camera_analyze_surroundings_button"
                    )
                }
            }

            // Error display if any
            if (cameraState.errorMessage != null) {
                item {
                    SafetyNoticeBanner(text = cameraState.errorMessage, urgent = true)
                }
            }

            // Safety Disclaimer
            item {
                SafetyNoticeBanner(text = stringResource(R.string.safety_camera_disclaimer))
            }

            // Detection History
            item {
                Text(
                    text = "Detection History (${cameraState.history.size})",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics { heading() }
                )
            }

            if (cameraState.history.isEmpty()) {
                item {
                    RaahCard {
                        Text(
                            text = "No environmental checks recorded yet. Tap Analyze Surroundings or Run Demo Obstacle Check above.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(cameraState.history, key = { it.id }) { record ->
                    DetectionHistoryCard(record = record, onReplay = { onSpeak(record.summary) })
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun DetectionHistoryCard(
    record: DetectionRecord,
    onReplay: () -> Unit
) {
    val timeFormat = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
    val badgeColor = when (record.cautionLevel) {
        "URGENT" -> UrgentCrimson
        "CAUTION" -> CautionAmber
        else -> SafeEmerald
    }

    RaahCard(
        onClick = onReplay,
        borderColor = badgeColor.copy(alpha = 0.7f),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("detection_record_${record.id}")
    ) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Surface(
                color = badgeColor.copy(alpha = 0.2f),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, badgeColor)
            ) {
                Text(
                    text = "${record.cautionLevel} • ${if (record.sourceMode == CameraAiMode.DEMO) "DEMO" else "GEMINI VISION"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = badgeColor,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = timeFormat.format(Date(record.timestampMillis)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = "Speak detection summary",
                    tint = ElectricBlue,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = record.summary,
            style = MaterialTheme.typography.bodyLarge
        )
        if (record.obstacles.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                record.obstacles.forEach { obs ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = obs.category,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                if (obs.note.isNotBlank()) {
                                    Text(
                                        text = obs.note,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Surface(
                                color = ElectricBlue.copy(alpha = 0.2f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = obs.direction.label.uppercase(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ElectricBlue,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
