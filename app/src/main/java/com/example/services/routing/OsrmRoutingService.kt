package com.example.services.routing

import android.util.Log
import com.example.model.AppLanguage
import com.example.model.GeoPoint
import com.example.model.PlaceItem
import com.example.model.RouteStep
import com.example.model.WalkingRoute
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

interface WalkingRoutingProvider {
    suspend fun calculateWalkingRoute(
        origin: GeoPoint,
        destination: PlaceItem,
        language: AppLanguage = AppLanguage.ENGLISH
    ): Result<WalkingRoute>
}

/**
 * Real OSRM pedestrian walking-route provider.
 * Uses the OpenStreetMap pedestrian routing backend (routed-foot) with fallback to public OSRM foot endpoint.
 * Never fabricates routes if routing fails or device is offline.
 */
class OsrmWalkingRoutingService(
    private val primaryBaseUrl: String = "https://routing.openstreetmap.de/routed-foot/route/v1/foot",
    private val secondaryBaseUrl: String = "https://router.project-osrm.org/route/v1/foot"
) : WalkingRoutingProvider {

    companion object {
        private const val TAG = "OsrmRoutingService"
        private const val USER_AGENT = "RaahSaathiAI-Android/1.0 (Accessible Walking Navigation)"
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .build()

    override suspend fun calculateWalkingRoute(
        origin: GeoPoint,
        destination: PlaceItem,
        language: AppLanguage
    ): Result<WalkingRoute> = withContext(Dispatchers.IO) {
        val coords = "${origin.longitude},${origin.latitude};${destination.longitude},${destination.latitude}"
        val query = "overview=full&geometries=geojson&steps=true"

        val endpoints = listOf(
            "$primaryBaseUrl/$coords?$query",
            "$secondaryBaseUrl/$coords?$query"
        )

        var lastError: Throwable? = null
        for (url in endpoints) {
            try {
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "application/json")
                    .get()
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("Routing service HTTP ${response.code}")
                    }
                    val body = response.body?.string() ?: throw IOException("Empty routing response")
                    val route = parseOsrmResponse(body, origin, destination, language)
                    return@withContext Result.success(route)
                }
            } catch (e: Exception) {
                Log.w(TAG, "OSRM endpoint failed ($url): ${e.message}")
                lastError = e
            }
        }
        Result.failure(lastError ?: IOException("Unable to reach walking route server."))
    }

    private fun parseOsrmResponse(
        jsonBody: String,
        origin: GeoPoint,
        destination: PlaceItem,
        language: AppLanguage
    ): WalkingRoute {
        val root = JSONObject(jsonBody)
        if (root.optString("code") != "Ok") {
            throw IOException(root.optString("message", "No walking route found between these points."))
        }
        val routes = root.getJSONArray("routes")
        if (routes.length() == 0) {
            throw IOException("No pedestrian route available for this destination.")
        }
        val firstRoute = routes.getJSONObject(0)
        val totalDistance = firstRoute.optDouble("distance", 0.0)
        val totalDuration = firstRoute.optDouble("duration", totalDistance / 1.25)

        val geometryPoints = mutableListOf<GeoPoint>()
        val coordsArray = firstRoute.getJSONObject("geometry").getJSONArray("coordinates")
        for (i in 0 until coordsArray.length()) {
            val pair = coordsArray.getJSONArray(i)
            geometryPoints.add(GeoPoint(latitude = pair.getDouble(1), longitude = pair.getDouble(0)))
        }

        val stepsList = mutableListOf<RouteStep>()
        val legs = firstRoute.optJSONArray("legs")
        if (legs != null && legs.length() > 0) {
            val stepsJson = legs.getJSONObject(0).optJSONArray("steps")
            if (stepsJson != null) {
                for (i in 0 until stepsJson.length()) {
                    val stepObj = stepsJson.getJSONObject(i)
                    val maneuver = stepObj.getJSONObject("maneuver")
                    val type = maneuver.optString("type", "continue")
                    val modifier = maneuver.optString("modifier", "straight")
                    val street = stepObj.optString("name", "").trim()
                    val stepDist = stepObj.optDouble("distance", 0.0)
                    val stepDur = stepObj.optDouble("duration", 0.0)
                    val locArr = maneuver.getJSONArray("location")
                    val loc = GeoPoint(latitude = locArr.getDouble(1), longitude = locArr.getDouble(0))

                    val instruction = buildNaturalInstruction(
                        type = type,
                        modifier = modifier,
                        street = street,
                        destinationName = destination.name,
                        language = language
                    )
                    stepsList.add(
                        RouteStep(
                            index = i,
                            instruction = instruction,
                            maneuverType = type,
                            modifier = modifier,
                            streetName = street,
                            distanceMeters = stepDist,
                            durationSeconds = stepDur,
                            location = loc
                        )
                    )
                }
            }
        }

        return WalkingRoute(
            destination = destination,
            origin = origin,
            geometry = geometryPoints,
            steps = stepsList,
            totalDistanceMeters = totalDistance,
            totalDurationSeconds = totalDuration,
            providerName = "OpenStreetMap / OSRM Pedestrian"
        )
    }

    private fun buildNaturalInstruction(
        type: String,
        modifier: String,
        street: String,
        destinationName: String,
        language: AppLanguage
    ): String {
        val ontoStreetEn = if (street.isNotBlank()) " onto $street" else ""
        val ontoStreetHi = if (street.isNotBlank()) " $street पर" else ""

        if (language == AppLanguage.HINDI) {
            return when (type) {
                "depart" -> "सीधे चलना शुरू करें$ontoStreetHi।"
                "arrive" -> "आप अपने गंतव्य $destinationName के पास पहुँच रहे हैं।"
                "roundabout", "rotary" -> "गोलचक्कर से बाहर निकलें$ontoStreetHi।"
                else -> when (modifier) {
                    "left", "sharp left" -> "आगे बाएँ मुड़ें$ontoStreetHi।"
                    "slight left" -> "हल्का बाएँ चलें$ontoStreetHi।"
                    "right", "sharp right" -> "आगे दाएँ मुड़ें$ontoStreetHi।"
                    "slight right" -> "हल्का दाएँ चलें$ontoStreetHi।"
                    "uturn" -> "आगे से यू-टर्न लें$ontoStreetHi।"
                    else -> "सीधे चलते रहें$ontoStreetHi।"
                }
            }
        }

        return when (type) {
            "depart" -> "Head out$ontoStreetEn and continue straight."
            "arrive" -> "You are approaching $destinationName."
            "roundabout", "rotary" -> "Take the roundabout exit$ontoStreetEn."
            else -> when (modifier) {
                "left", "sharp left" -> "Turn left ahead$ontoStreetEn."
                "slight left" -> "Keep slightly left$ontoStreetEn."
                "right", "sharp right" -> "Turn right ahead$ontoStreetEn."
                "slight right" -> "Keep slightly right$ontoStreetEn."
                "uturn" -> "Make a safe U-turn ahead$ontoStreetEn."
                else -> "Continue straight$ontoStreetEn."
            }
        }
    }
}
