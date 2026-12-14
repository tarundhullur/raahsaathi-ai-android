package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.AccessibilityMode
import com.example.ui.components.AccessibleActionButton
import com.example.ui.components.RaahCard
import com.example.ui.components.RaahTopBar
import com.example.ui.theme.SafeEmerald

@Composable
fun AccessibilitySetupScreen(
    initialMode: AccessibilityMode,
    onSpeak: (String) -> Unit,
    onConfirmMode: (AccessibilityMode) -> Unit
) {
    var selectedMode by rememberSaveable { mutableStateOf(initialMode) }

    LaunchedEffect(Unit) {
        onSpeak(
            "Accessibility Setup. Choose Blind Mode for voice-first guidance, Low Vision Mode for enlarged high-contrast controls, or Standard Mode. Tap any option to hear its description."
        )
    }

    Scaffold(
        topBar = {
            RaahTopBar(
                title = "Accessibility Setup",
                onSpeakSummary = {
                    onSpeak("Selected ${selectedMode.title}. ${selectedMode.spokenSummary}")
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding)
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .verticalScroll(rememberScrollState())
                .testTag("accessibility_setup_screen"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Choose how RaahSaathi AI guides you",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground
            )

            Text(
                text = "Your selection is saved automatically and can be switched anytime in Settings.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            ModeChoiceCard(
                mode = AccessibilityMode.BLIND,
                icon = Icons.Default.VisibilityOff,
                isSelected = selectedMode == AccessibilityMode.BLIND,
                onSelect = {
                    selectedMode = AccessibilityMode.BLIND
                    onSpeak(AccessibilityMode.BLIND.spokenSummary)
                }
            )

            ModeChoiceCard(
                mode = AccessibilityMode.LOW_VISION,
                icon = Icons.Default.Contrast,
                isSelected = selectedMode == AccessibilityMode.LOW_VISION,
                onSelect = {
                    selectedMode = AccessibilityMode.LOW_VISION
                    onSpeak(AccessibilityMode.LOW_VISION.spokenSummary)
                }
            )

            ModeChoiceCard(
                mode = AccessibilityMode.STANDARD,
                icon = Icons.Default.Visibility,
                isSelected = selectedMode == AccessibilityMode.STANDARD,
                onSelect = {
                    selectedMode = AccessibilityMode.STANDARD
                    onSpeak(AccessibilityMode.STANDARD.spokenSummary)
                }
            )

            Spacer(modifier = Modifier.height(6.dp))

            // Transparent privacy & just-in-time permissions info card
            RaahCard(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Text(
                    text = "Privacy-First Permissions",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "We only ask for permissions when you actually use a feature—never upfront or unnecessarily.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                PermissionExplainRow(Icons.Default.LocationOn, "Location", "Used for GPS walking routes & nearby search.")
                PermissionExplainRow(Icons.Default.CameraAlt, "Camera", "Used only when you open rear-camera assistance.")
                PermissionExplainRow(Icons.Default.Mic, "Microphone", "Used only when you tap to speak commands.")
                PermissionExplainRow(Icons.Default.Notifications, "Notifications", "Optional alerts if enabled on Android 13+.")
            }

            Spacer(modifier = Modifier.height(8.dp))

            AccessibleActionButton(
                label = "Continue with ${selectedMode.title}",
                icon = Icons.Default.CheckCircle,
                onClick = {
                    onSpeak("Continuing in ${selectedMode.title}. Welcome to RaahSaathi AI.")
                    onConfirmMode(selectedMode)
                },
                tag = "accessibility_continue_button"
            )

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ModeChoiceCard(
    mode: AccessibilityMode,
    icon: ImageVector,
    isSelected: Boolean,
    onSelect: () -> Unit
) {
    RaahCard(
        onClick = onSelect,
        containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surface,
        borderColor = if (isSelected) MaterialTheme.colorScheme.primary else null,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("mode_card_${mode.name.lowercase()}")
            .semantics {
                role = Role.RadioButton
                selected = isSelected
                contentDescription = "${mode.title}. ${mode.spokenSummary}. ${if (isSelected) "Selected" else "Not selected"}"
            }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(32.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = mode.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = mode.spokenSummary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (isSelected) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "Selected",
                    tint = SafeEmerald,
                    modifier = Modifier.size(28.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = "Tap to select and hear description",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

@Composable
private fun PermissionExplainRow(icon: ImageVector, title: String, desc: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(vertical = 4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = "$title: $desc",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
