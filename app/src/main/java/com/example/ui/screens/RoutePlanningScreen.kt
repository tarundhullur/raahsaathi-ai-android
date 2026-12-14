package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.TurnLeft
import androidx.compose.material.icons.filled.TurnRight
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Straight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AppLanguage
import com.example.model.GeoPoint
import com.example.model.ObstacleReport
import com.example.model.PlaceItem
import com.example.model.WalkingRoute
import com.example.services.maps.GeoMath
import com.example.ui.components.AccessibleActionButton
import com.example.ui.components.OsmMapView
import com.example.ui.components.RaahCard
import com.example.ui.components.RaahTopBar
import com.example.ui.components.SafetyNoticeBanner
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.SafeEmerald
import com.example.viewmodel.RouteUiState

@Composable
fun RoutePlanningScreen(
    routeState: RouteUiState,
    userLocation: GeoPoint?,
    obstacles: List<ObstacleReport>,
    savedPlaceIds: Set<String>,
    language: AppLanguage,
    onBack: () -> Unit,
    onRetry: (PlaceItem) -> Unit,
    onToggleSave: (PlaceItem) -> Unit,
    onStartNavigation: (WalkingRoute) -> Unit,
    onSpeak: (String) -> Unit
) {
    Scaffold(
        topBar = {
            RaahTopBar(
                title = "Route Planning",
                onBack = onBack,
                onSpeakSummary = {
                    when (routeState) {
                        is RouteUiState.Ready -> {
                            val r = routeState.route
                            onSpeak(
                                "Walking route to ${r.destination.name}. Total distance ${GeoMath.formatDistance(r.totalDistanceMeters, language)}, estimated time ${GeoMath.formatDuration(r.totalDurationSeconds, language)}. ${r.steps.size} steps. Tap Start Navigation to begin."
                            )
                        }
                        is RouteUiState.Error -> onSpeak(routeState.message)
                        else -> onSpeak("Calculating walking route.")
                    }
                },
                actions = {
                    val dest = (routeState as? RouteUiState.Ready)?.route?.destination
                    if (dest != null) {
                        val isSaved = dest.id in savedPlaceIds
                        IconButton(
                            onClick = { onToggleSave(dest) },
                            modifier = Modifier
                                .size(52.dp)
                                .testTag("route_save_place_button")
                        ) {
                            Icon(
                                imageVector = if (isSaved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                contentDescription = if (isSaved) "Remove saved destination" else "Save destination",
                                tint = if (isSaved) SafeEmerald else MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        when (routeState) {
            is RouteUiState.Idle -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Select a destination first to calculate a pedestrian route.")
                }
            }

            is RouteUiState.Loading -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(24.dp)
                        .testTag("route_planning_loading"),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(color = ElectricBlue)
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Calculating pedestrian route to ${routeState.destination.name}…",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }

            is RouteUiState.Error -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(20.dp)
                        .testTag("route_planning_error"),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    SafetyNoticeBanner(text = routeState.message, urgent = true)
                    if (routeState.destination != null) {
                        AccessibleActionButton(
                            label = "Retry Route Calculation",
                            icon = Icons.Default.Refresh,
                            onClick = { onRetry(routeState.destination) },
                            tag = "route_retry_button"
                        )
                    }
                }
            }

            is RouteUiState.Ready -> {
                val route = routeState.route
                val midPoint = route.geometry.getOrNull(route.geometry.size / 2) ?: route.origin

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .testTag("route_planning_ready"),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Interactive OpenStreetMap Preview
                    item {
                        OsmMapView(
                            center = midPoint,
                            userLocation = userLocation ?: route.origin,
                            destination = GeoPoint(route.destination.latitude, route.destination.longitude),
                            routePolyline = route.geometry,
                            obstacles = obstacles,
                            initialZoom = 15,
                            followCenter = false,
                            showControls = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(250.dp)
                                .clip(RoundedCornerShape(22.dp))
                        )
                    }

                    // Route Summary Metrics Card
                    item {
                        RaahCard {
                            Text(
                                text = route.destination.name,
                                style = MaterialTheme.typography.headlineSmall,
                                modifier = Modifier.semantics { heading() }
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = route.destination.address,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Distance", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        text = GeoMath.formatDistance(route.totalDistanceMeters, language),
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = ElectricBlue,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Walking Time", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        text = GeoMath.formatDuration(route.totalDurationSeconds, language),
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = SafeEmerald,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Routing provider: ${route.providerName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Mandatory Sidewalk & Crossing Safety Notice
                    item {
                        SafetyNoticeBanner(
                            text = stringResource(R.string.safety_route_disclaimer)
                        )
                    }

                    // Large Primary Start Navigation CTA
                    item {
                        AccessibleActionButton(
                            label = "START NAVIGATION",
                            subtitle = "Launch live GPS map, voice guidance & rear-camera panel",
                            icon = Icons.Default.Navigation,
                            containerColor = SafeEmerald,
                            contentColor = Color.Black,
                            onClick = { onStartNavigation(route) },
                            tag = "route_start_navigation_button"
                        )
                    }

                    // Turn-by-Turn Steps
                    item {
                        Text(
                            text = "Turn-by-Turn Walking Directions (${route.steps.size})",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.semantics { heading() }
                        )
                    }

                    items(route.steps, key = { it.index }) { step ->
                        val icon = when {
                            step.maneuverType == "arrive" -> Icons.Default.Flag
                            step.modifier.contains("left", true) -> Icons.Default.TurnLeft
                            step.modifier.contains("right", true) -> Icons.Default.TurnRight
                            else -> Icons.Default.Straight
                        }
                        RaahCard(
                            onClick = { onSpeak(step.instruction) },
                            contentPadding = PaddingValues(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = ElectricBlue,
                                    modifier = Modifier.size(26.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = step.instruction,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium
                                    )
                                    if (step.distanceMeters > 0) {
                                        Text(
                                            text = GeoMath.formatDistance(step.distanceMeters, language),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item { Spacer(modifier = Modifier.height(24.dp)) }
                }
            }
        }
    }
}
