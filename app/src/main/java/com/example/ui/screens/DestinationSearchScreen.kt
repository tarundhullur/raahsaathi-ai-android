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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.model.AppLanguage
import com.example.model.GeoPoint
import com.example.model.PlaceItem
import com.example.model.SearchCategory
import com.example.services.maps.GeoMath
import com.example.ui.components.RaahCard
import com.example.ui.components.RaahTopBar
import com.example.ui.components.SafetyNoticeBanner
import com.example.ui.theme.SafeEmerald
import com.example.viewmodel.SearchUiState

@Composable
fun DestinationSearchScreen(
    searchState: SearchUiState,
    selectedCategory: SearchCategory?,
    userLocation: GeoPoint?,
    language: AppLanguage,
    isListening: Boolean,
    partialTranscript: String = "",
    savedPlaces: List<PlaceItem>,
    recentPlaces: List<PlaceItem>,
    onBack: () -> Unit,
    onSearch: (String) -> Unit,
    onSelectCategory: (SearchCategory) -> Unit,
    onVoiceSearchTap: () -> Unit,
    onRequestLocationPermission: () -> Unit,
    onSelectPlace: (PlaceItem) -> Unit,
    onToggleSave: (PlaceItem) -> Unit,
    onSpeak: (String) -> Unit
) {
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onVoiceSearchTap() else onSpeak("Microphone permission is needed for voice search.")
    }

    val locLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { onRequestLocationPermission() }

    Scaffold(
        topBar = {
            RaahTopBar(
                title = "Find Destination",
                onBack = onBack,
                onSpeakSummary = {
                    onSpeak("Destination Search. Type a place name, tap the microphone to search by voice, or choose a nearby category such as Hospitals, Bus Stops, or Pharmacies.")
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("destination_search_screen"),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Search Bar + Voice Search
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Search address, landmark, area…") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        trailingIcon = {
                            IconButton(
                                onClick = { onSearch(query) },
                                modifier = Modifier.testTag("search_submit_icon")
                            ) {
                                Icon(Icons.Default.Search, contentDescription = "Run search")
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("destination_search_input")
                    )

                    Button(
                        onClick = {
                            val hasMic = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (hasMic) onVoiceSearchTap()
                            else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        modifier = Modifier
                            .heightIn(min = 56.dp)
                            .testTag("search_voice_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = if (isListening) "Listening for destination" else "Voice destination search"
                        )
                    }
                }
                if (isListening) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (partialTranscript.isNotBlank()) "Listening: \"$partialTranscript\"" else "Listening… say e.g. \"nearby railway station\"",
                        style = MaterialTheme.typography.labelLarge,
                        color = SafeEmerald
                    )
                }
            }

            // GPS notice if location unavailable for Nearby search
            if (userLocation == null) {
                item {
                    RaahCard(
                        onClick = {
                            locLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        },
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("search_enable_gps_card")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Default.LocationOn, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                text = "Tap to grant GPS access for accurate nearby category results and distances.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }

            // 9 Nearby Categories (Real OpenStreetMap queries)
            item {
                Text(
                    text = "Explore Nearby Categories",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics { heading() }
                )
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(SearchCategory.entries) { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { onSelectCategory(cat) },
                            label = {
                                Text(
                                    text = if (language == AppLanguage.HINDI) cat.hindiLabel else cat.label,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("category_chip_${cat.name.lowercase()}")
                        )
                    }
                }
            }

            // Search Results Section
            when (searchState) {
                is SearchUiState.Loading -> {
                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(vertical = 12.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                            Text("Searching OpenStreetMap…", style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }

                is SearchUiState.Error -> {
                    item {
                        SafetyNoticeBanner(text = searchState.message, urgent = true)
                    }
                }

                is SearchUiState.Results -> {
                    item {
                        Text(
                            text = "OpenStreetMap Results (${searchState.items.size})",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.semantics { heading() }
                        )
                    }
                    if (searchState.items.isEmpty()) {
                        item {
                            RaahCard {
                                Text(
                                    text = "No real places matched \"${searchState.queryLabel}\". Try a broader street or area name.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        val savedIds = savedPlaces.map { it.id }.toSet()
                        items(searchState.items, key = { it.id }) { place ->
                            PlaceResultCard(
                                place = place.copy(isSaved = place.id in savedIds),
                                userLocation = userLocation,
                                language = language,
                                onSelect = { onSelectPlace(place) },
                                onToggleSave = { onToggleSave(place) }
                            )
                        }
                    }
                }

                SearchUiState.Idle -> {}
            }

            // Saved Places
            if (savedPlaces.isNotEmpty()) {
                item {
                    Text(
                        text = "Saved Locations",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() }
                    )
                }
                items(savedPlaces, key = { "saved_${it.id}" }) { place ->
                    PlaceResultCard(
                        place = place,
                        userLocation = userLocation,
                        language = language,
                        onSelect = { onSelectPlace(place) },
                        onToggleSave = { onToggleSave(place) }
                    )
                }
            }

            // Recent Places
            if (recentPlaces.isNotEmpty()) {
                item {
                    Text(
                        text = "Recent Destinations",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() }
                    )
                }
                items(recentPlaces.take(5), key = { "recent_${it.id}" }) { place ->
                    PlaceResultCard(
                        place = place,
                        userLocation = userLocation,
                        language = language,
                        onSelect = { onSelectPlace(place) },
                        onToggleSave = { onToggleSave(place) }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(20.dp)) }
        }
    }
}

@Composable
private fun PlaceResultCard(
    place: PlaceItem,
    userLocation: GeoPoint?,
    language: AppLanguage,
    onSelect: () -> Unit,
    onToggleSave: () -> Unit
) {
    val distLabel = userLocation?.let {
        GeoMath.formatDistance(
            GeoMath.distanceMeters(it, GeoPoint(place.latitude, place.longitude)),
            language
        )
    }

    RaahCard(
        onClick = onSelect,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("place_result_${place.id}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Default.DirectionsWalk,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = place.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = place.address,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = place.category,
                        style = MaterialTheme.typography.labelMedium,
                        color = SafeEmerald
                    )
                    if (distLabel != null) {
                        Text(
                            text = "• $distLabel away",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            IconButton(
                onClick = onToggleSave,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("save_place_${place.id}")
            ) {
                Icon(
                    imageVector = if (place.isSaved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                    contentDescription = if (place.isSaved) "Remove from saved places" else "Save place",
                    tint = if (place.isSaved) SafeEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
