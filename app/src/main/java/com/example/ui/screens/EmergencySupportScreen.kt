package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.ShareLocation
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.model.GeoPoint
import com.example.model.UserSettings
import com.example.ui.components.AccessibleActionButton
import com.example.ui.components.RaahCard
import com.example.ui.components.RaahTopBar
import com.example.ui.components.SafetyNoticeBanner
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.UrgentCrimson

@Composable
fun EmergencySupportScreen(
    settings: UserSettings,
    userLocation: GeoPoint?,
    currentAddress: String,
    onBack: () -> Unit,
    onSaveContact: (String, String, String) -> Unit,
    onSpeak: (String) -> Unit
) {
    val context = LocalContext.current
    var name by rememberSaveable(settings.emergencyContactName) { mutableStateOf(settings.emergencyContactName) }
    var phone by rememberSaveable(settings.emergencyContactPhone) { mutableStateOf(settings.emergencyContactPhone) }
    var relation by rememberSaveable(settings.emergencyContactRelation) { mutableStateOf(settings.emergencyContactRelation) }

    var showCallConfirm by remember { mutableStateOf(false) }
    var showShareConfirm by remember { mutableStateOf(false) }
    var isLocationSharingActive by rememberSaveable { mutableStateOf(false) }

    val coordsString = userLocation?.let {
        "${"%.6f".format(it.latitude)}, ${"%.6f".format(it.longitude)}"
    }

    if (showCallConfirm) {
        AlertDialog(
            onDismissRequest = { showCallConfirm = false },
            title = { Text("Confirm Emergency Call") },
            text = {
                Text("Open your phone dialer to call ${name.ifBlank { "your emergency contact" }} ($phone)? RaahSaathi AI never calls automatically without your confirmation.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCallConfirm = false
                        val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(phone)}"))
                        runCatching { context.startActivity(dialIntent) }
                            .onFailure { onSpeak("Unable to open phone dialer on this device.") }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = UrgentCrimson),
                    modifier = Modifier.testTag("emergency_confirm_call_button")
                ) {
                    Text("Open Dialer")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCallConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showShareConfirm) {
        AlertDialog(
            onDismissRequest = { showShareConfirm = false },
            title = { Text("Confirm Location Sharing") },
            text = {
                Text(
                    "Share your current GPS coordinates ($coordsString — $currentAddress) via your chosen messaging app?"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showShareConfirm = false
                        isLocationSharingActive = true
                        val mapLink = userLocation?.let {
                            "https://www.openstreetmap.org/?mlat=${it.latitude}&mlon=${it.longitude}#map=18/${it.latitude}/${it.longitude}"
                        }.orEmpty()
                        val body = "RaahSaathi AI Location Share: I am currently near $currentAddress. Coordinates: $coordsString. Map: $mapLink"
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, body)
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(shareIntent, "Share Current Location"))
                            onSpeak("Location sharing sheet opened. Your location coordinates are ready to send.")
                        }.onFailure {
                            onSpeak("Unable to open sharing menu on this device.")
                        }
                    },
                    modifier = Modifier.testTag("emergency_confirm_share_button")
                ) {
                    Text("Share Now")
                }
            },
            dismissButton = {
                TextButton(onClick = { showShareConfirm = false }) { Text("Cancel") }
            }
        )
    }

    Scaffold(
        topBar = {
            RaahTopBar(
                title = "Emergency Support",
                onBack = onBack,
                onSpeakSummary = {
                    onSpeak("Emergency Support. You can save an emergency contact, open the dialer with confirmation, share your GPS location, or copy coordinates.")
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("emergency_support_screen"),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (isLocationSharingActive) {
                item {
                    SafetyNoticeBanner(
                        text = "Location Sharing Active — you recently shared your coordinates ($coordsString). Tap below if you want to clear this indicator.",
                        urgent = true
                    )
                }
            }

            // Quick Emergency Actions (Strictly Consent-Gated)
            item {
                RaahCard {
                    Text(
                        text = "Quick Emergency Actions",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics { heading() }
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "No call or location share ever happens automatically—every action asks for your explicit confirmation.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    AccessibleActionButton(
                        label = if (phone.isNotBlank()) "Call ${name.ifBlank { "Emergency Contact" }}" else "Add Emergency Contact First",
                        subtitle = if (phone.isNotBlank()) phone else "Enter a phone number below to enable calling",
                        icon = Icons.Default.Call,
                        containerColor = UrgentCrimson,
                        contentColor = Color.White,
                        enabled = phone.isNotBlank(),
                        onClick = { showCallConfirm = true },
                        tag = "emergency_call_button"
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    AccessibleActionButton(
                        label = "Share Current Location",
                        subtitle = coordsString ?: "Waiting for GPS coordinates…",
                        icon = Icons.Default.ShareLocation,
                        containerColor = ElectricBlue,
                        contentColor = Color.White,
                        enabled = coordsString != null,
                        onClick = { showShareConfirm = true },
                        tag = "emergency_share_location_button"
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    AccessibleActionButton(
                        label = "Copy GPS Coordinates",
                        subtitle = currentAddress,
                        icon = Icons.Default.ContentCopy,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        enabled = coordsString != null,
                        onClick = {
                            if (coordsString != null) {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("GPS Coordinates", "$coordsString ($currentAddress)"))
                                onSpeak("Location coordinates copied to clipboard.")
                            }
                        },
                        tag = "emergency_copy_coords_button"
                    )
                }
            }

            // Emergency Contact Form (Stored Locally)
            item {
                RaahCard {
                    Text(
                        text = "Emergency Contact (Stored Locally)",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() }
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Contact Name") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("emergency_name_input")
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = relation,
                        onValueChange = { relation = it },
                        label = { Text("Relationship (e.g., Family, Friend)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("emergency_relation_input")
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("Phone Number") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("emergency_phone_input")
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    AccessibleActionButton(
                        label = "Save Emergency Contact",
                        icon = Icons.Default.Save,
                        containerColor = SafeEmerald,
                        contentColor = Color.Black,
                        onClick = {
                            onSaveContact(name.trim(), phone.trim(), relation.trim())
                            onSpeak("Emergency contact saved locally on this device.")
                        },
                        tag = "emergency_save_contact_button"
                    )
                }
            }

            // Emergency Instructions
            item {
                RaahCard(
                    onClick = {
                        onSpeak(
                            "Emergency safety steps. First, step onto a safe footpath or away from moving traffic. Second, call your emergency contact or dial 112 for national emergency services in India. Third, share your GPS coordinates or nearby landmark."
                        )
                    }
                ) {
                    Text(
                        text = "Emergency Instructions (Tap to Hear)",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "1. Pause walking and move to a safe edge away from traffic using your mobility aid.\n" +
                            "2. Tap Call Emergency Contact, or dial 112 (India National Emergency Helpline) / local emergency services.\n" +
                            "3. Tap Share Current Location or Copy GPS Coordinates to give responders your exact position.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }
}
