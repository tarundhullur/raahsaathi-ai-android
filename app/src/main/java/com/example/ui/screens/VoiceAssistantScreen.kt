package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.model.AppLanguage
import com.example.ui.components.RaahCard
import com.example.ui.components.RaahTopBar
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.UrgentCrimson
import com.example.viewmodel.VoiceAssistantState

@Composable
fun VoiceAssistantScreen(
    voiceState: VoiceAssistantState,
    language: AppLanguage,
    isListening: Boolean,
    partialTranscript: String = "",
    speechAvailable: Boolean,
    onBack: () -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onStartListening: () -> Unit,
    onStopListening: () -> Unit,
    onSendCommand: (String) -> Unit,
    onSpeak: (String) -> Unit
) {
    val context = LocalContext.current
    var textCommand by rememberSaveable { mutableStateOf("") }

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onStartListening()
        else onSpeak("Microphone permission denied. You can still type your command below.")
    }

    val quickCommands = if (language == AppLanguage.HINDI) {
        listOf(
            "नज़दीकी रेलवे स्टेशन ले चलो",
            "नज़दीकी अस्पताल ले चलो",
            "बस स्टॉप खोजो",
            "दवाई की दुकान खोजो",
            "मेरे आसपास क्या है",
            "आवाज़ तेज़ करो",
            "आवाज़ धीमी करो",
            "Switch to English",
            "दोहराओ"
        )
    } else {
        listOf(
            "I would like to go near by railway station",
            "Give me near railway station",
            "Take me to the nearest hospital",
            "Find the nearest bus stop",
            "Find a nearby pharmacy",
            "Describe my surroundings",
            "Repeat the last instruction",
            "Increase voice speed",
            "Decrease voice speed",
            "Switch to Hindi",
            "Start navigation",
            "Stop navigation"
        )
    }

    Scaffold(
        topBar = {
            RaahTopBar(
                title = "Voice Assistant",
                onBack = onBack,
                onSpeakSummary = {
                    onSpeak("Voice Assistant in ${language.displayName}. Tap the microphone to speak a command, choose a suggested phrase, or type below.")
                }
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Prominent Tap-to-Speak Microphone Button
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = textCommand,
                            onValueChange = { textCommand = it },
                            placeholder = {
                                Text(
                                    if (language == AppLanguage.HINDI) "आदेश टाइप करें…"
                                    else "Type a command or question…"
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("voice_text_fallback_input")
                        )

                        Button(
                            onClick = {
                                if (textCommand.isNotBlank()) {
                                    onSendCommand(textCommand)
                                    textCommand = ""
                                }
                            },
                            shape = RoundedCornerShape(16.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp),
                            modifier = Modifier
                                .heightIn(min = 54.dp)
                                .testTag("voice_send_text_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send text command")
                        }

                        Button(
                            onClick = {
                                if (isListening) {
                                    onStopListening()
                                } else {
                                    val hasMic = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (hasMic) onStartListening()
                                    else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isListening) UrgentCrimson else ElectricBlue,
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier
                                .size(58.dp)
                                .testTag("voice_mic_button")
                                .semantics {
                                    contentDescription = if (isListening) "Stop listening" else "Speak voice command"
                                }
                        ) {
                            Icon(
                                imageVector = if (isListening) Icons.Default.Stop else Icons.Default.Mic,
                                contentDescription = null
                            )
                        }
                    }

                    if (isListening) {
                        Text(
                            text = if (partialTranscript.isNotBlank()) "Listening: \"$partialTranscript\"" else "Listening… speak naturally",
                            style = MaterialTheme.typography.labelLarge,
                            color = SafeEmerald
                        )
                    }

                    if (!speechAvailable) {
                        Text(
                            text = "Device speech recognition service unavailable — text input fallback is ready above.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("voice_assistant_screen")
        ) {
            // Language selector row (English & Hindi; architecture prepared for more Indian languages)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                AppLanguage.entries.forEach { lang ->
                    FilterChip(
                        selected = language == lang,
                        onClick = { onSelectLanguage(lang) },
                        label = { Text("${lang.displayName} (${lang.nativeName})") },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("voice_lang_${lang.code}")
                    )
                }
            }

            // Quick Command Suggestions
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(quickCommands) { cmd ->
                    AssistChip(
                        onClick = { onSendCommand(cmd) },
                        label = { Text(cmd) },
                        modifier = Modifier.heightIn(min = 44.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Conversation Feed
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(voiceState.messages, key = { it.id }) { msg ->
                    Row(
                        horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        RaahCard(
                            onClick = { if (!msg.isUser) onSpeak(msg.text) },
                            containerColor = if (msg.isUser) ElectricBlueContainer else MaterialTheme.colorScheme.surface,
                            borderColor = if (msg.isUser) ElectricBlue else null,
                            modifier = Modifier.fillMaxWidth(0.88f)
                        ) {
                            Text(
                                text = if (msg.isUser) "You" else "RaahSaathi AI",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (msg.isUser) ElectricBlue else SafeEmerald
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = msg.text,
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                }

                if (voiceState.isProcessing) {
                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Text("Thinking with RaahSaathi AI…", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}
