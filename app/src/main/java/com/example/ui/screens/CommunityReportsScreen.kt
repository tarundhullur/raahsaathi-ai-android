package com.example.ui.screens

import android.Manifest
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Update
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.remote.AuthenticatedProfile
import com.example.model.GeoPoint
import com.example.model.ObstacleCategory
import com.example.model.ObstacleReport
import com.example.model.ReportStatus
import com.example.services.maps.GeoMath
import com.example.ui.components.AccessibleActionButton
import com.example.ui.components.RaahCard
import com.example.ui.components.RaahTopBar
import com.example.ui.theme.CautionAmber
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.UrgentCrimson
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CommunityReportsScreen(
    reports: List<ObstacleReport>,
    userProfile: AuthenticatedProfile,
    cloudSyncError: String?,
    userLocation: GeoPoint?,
    currentAddress: String,
    onBack: () -> Unit,
    onRequestLocation: () -> Unit,
    onSubmitReport: (ObstacleCategory, String, String?, Boolean) -> Boolean,
    onUpdateStatus: (ObstacleReport, ReportStatus) -> Unit,
    onDeleteReport: (ObstacleReport) -> Unit,
    onSpeak: (String) -> Unit
) {
    var selectedCategory by rememberSaveable { mutableStateOf(ObstacleCategory.BROKEN_FOOTPATH) }
    var description by rememberSaveable { mutableStateOf("") }
    var selectedPhotoUri by rememberSaveable { mutableStateOf<String?>(null) }
    var photoConsent by rememberSaveable { mutableStateOf(false) }

    // Zero-permission Android Photo Picker (Play Policy compliant)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            selectedPhotoUri = uri.toString()
        }
    }

    val locLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { onRequestLocation() }

    Scaffold(
        topBar = {
            RaahTopBar(
                title = "Community Obstacles",
                onBack = onBack,
                onSpeakSummary = {
                    onSpeak("Community Obstacle Reports. ${reports.size} reports stored locally on this device. Choose a category to report a footpath or road hazard.")
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("community_reports_screen"),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (cloudSyncError != null) {
                item {
                    Surface(
                        color = UrgentCrimson.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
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

            // Report Creation Card
            item {
                RaahCard {
                    Text(
                        text = "Report a Street or Footpath Obstacle",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics { heading() }
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Signed in as ${userProfile.displayName} (${userProfile.role.label}). New reports sync to the authenticated community feed as Unverified until reviewed by an Admin.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    // Category chips (all 8 categories)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(ObstacleCategory.entries) { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = cat },
                                label = { Text(cat.label) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("report_cat_${cat.name.lowercase()}")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // GPS tag status
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    Icons.Default.LocationOn,
                                    contentDescription = null,
                                    tint = if (userLocation != null) SafeEmerald else CautionAmber
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (userLocation != null) {
                                        "$currentAddress (${"%.4f".format(userLocation.latitude)}, ${"%.4f".format(userLocation.longitude)})"
                                    } else {
                                        "GPS needed to tag obstacle location"
                                    },
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            if (userLocation == null) {
                                Button(
                                    onClick = {
                                        locLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.ACCESS_FINE_LOCATION,
                                                Manifest.permission.ACCESS_COARSE_LOCATION
                                            )
                                        )
                                    },
                                    modifier = Modifier.testTag("report_enable_gps_button")
                                ) {
                                    Text("Enable GPS")
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Optional details (e.g., side of footpath)") },
                        maxLines = 3,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("report_description_input")
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Optional Photo with Explicit Consent via Zero-Permission Photo Picker
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Checkbox(
                            checked = photoConsent,
                            onCheckedChange = {
                                photoConsent = it
                                if (!it) selectedPhotoUri = null
                            },
                            modifier = Modifier.testTag("report_photo_consent_checkbox")
                        )
                        Text(
                            text = "I explicitly consent to attach a photo to this local report",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (photoConsent) {
                        OutlinedButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("report_pick_photo_button")
                        ) {
                            Icon(Icons.Default.AddPhotoAlternate, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (selectedPhotoUri != null) "Change Selected Photo" else "Attach Optional Photo")
                        }
                        if (selectedPhotoUri != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            AsyncImage(
                                model = selectedPhotoUri,
                                contentDescription = "Attached obstacle photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(140.dp)
                                    .clip(RoundedCornerShape(14.dp))
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    AccessibleActionButton(
                        label = "Submit Obstacle Report",
                        icon = Icons.Default.ReportProblem,
                        containerColor = CautionAmber,
                        contentColor = androidx.compose.ui.graphics.Color.Black,
                        onClick = {
                            val ok = onSubmitReport(
                                selectedCategory,
                                description,
                                selectedPhotoUri,
                                photoConsent
                            )
                            if (ok) {
                                description = ""
                                selectedPhotoUri = null
                                photoConsent = false
                            }
                        },
                        tag = "report_submit_button"
                    )
                }
            }

            // Community Reports List Header
            item {
                Text(
                    text = "Community Obstacle Reports (${reports.size})",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics { heading() }
                )
            }

            if (reports.isEmpty()) {
                item {
                    RaahCard {
                        Text(
                            text = "No community obstacles reported yet. Authenticated reports you or other pedestrians submit will appear here and on the walking map.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(reports, key = { it.cloudId.ifBlank { it.id.toString() } }) { report ->
                    val canDelete = report.reporterId.isBlank() ||
                        report.reporterId == userProfile.userId ||
                        userProfile.isAdmin
                    val canVerify = userProfile.isAdmin &&
                        report.status == ReportStatus.REPORTED_UNVERIFIED
                    val canChangeStatus = report.status != ReportStatus.RESOLVED || userProfile.isAdmin

                    ObstacleReportCard(
                        report = report,
                        userLocation = userLocation,
                        canDelete = canDelete,
                        canVerify = canVerify,
                        canChangeStatus = canChangeStatus,
                        onVerify = { onUpdateStatus(report, ReportStatus.VERIFIED) },
                        onMarkResolved = { onUpdateStatus(report, ReportStatus.RESOLVED) },
                        onMarkOutdated = { onUpdateStatus(report, ReportStatus.OUTDATED) },
                        onDelete = { onDeleteReport(report) }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun ObstacleReportCard(
    report: ObstacleReport,
    userLocation: GeoPoint?,
    canDelete: Boolean,
    canVerify: Boolean,
    canChangeStatus: Boolean,
    onVerify: () -> Unit,
    onMarkResolved: () -> Unit,
    onMarkOutdated: () -> Unit,
    onDelete: () -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()) }
    val distLabel = userLocation?.let {
        GeoMath.formatDistance(GeoMath.distanceMeters(it, GeoPoint(report.latitude, report.longitude)))
    }
    val statusColor = when (report.status) {
        ReportStatus.REPORTED_UNVERIFIED -> CautionAmber
        ReportStatus.VERIFIED -> ElectricBlue
        ReportStatus.RESOLVED -> SafeEmerald
        ReportStatus.OUTDATED -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    RaahCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("obstacle_report_${report.cloudId.ifBlank { report.id.toString() }}")
    ) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = report.category.label,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            if (canDelete) {
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("delete_report_${report.cloudId.ifBlank { report.id.toString() }}")
                ) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete report", tint = UrgentCrimson)
                }
            }
        }

        Surface(
            color = statusColor.copy(alpha = 0.18f),
            shape = RoundedCornerShape(8.dp)
        ) {
            Text(
                text = report.status.label,
                style = MaterialTheme.typography.labelSmall,
                color = statusColor,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = buildString {
                if (report.reporterName.isNotBlank()) {
                    append("By ${report.reporterName} • ")
                }
                append(dateFormat.format(Date(report.timestampMillis)))
                append(" • ${"%.4f".format(report.latitude)}, ${"%.4f".format(report.longitude)}")
                if (distLabel != null) append(" ($distLabel away)")
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (report.description.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(text = report.description, style = MaterialTheme.typography.bodyMedium)
        }

        if (report.photoUri != null) {
            Spacer(modifier = Modifier.height(8.dp))
            AsyncImage(
                model = report.photoUri,
                contentDescription = "Obstacle photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .clip(RoundedCornerShape(12.dp))
            )
        }

        if (canVerify) {
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = onVerify,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("verify_report_${report.cloudId.ifBlank { report.id.toString() }}")
            ) {
                Icon(Icons.Default.Verified, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Verify Report (Admin)", style = MaterialTheme.typography.labelLarge)
            }
        }

        if (canChangeStatus) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onMarkResolved,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("resolve_report_${report.cloudId.ifBlank { report.id.toString() }}")
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Resolved", style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    onClick = onMarkOutdated,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("outdated_report_${report.cloudId.ifBlank { report.id.toString() }}")
                ) {
                    Icon(Icons.Default.Update, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Outdated", style = MaterialTheme.typography.labelMedium)
                }
            }
        } else {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Resolved reports are locked. Only an administrator can reopen them.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
