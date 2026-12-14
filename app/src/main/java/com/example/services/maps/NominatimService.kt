package com.example.services.maps

import android.util.Log
import com.example.model.GeoPoint
import com.example.model.PlaceItem
import com.example.model.SearchCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

interface GeocodingProvider {
    suspend fun searchPlaces(query: String, near: GeoPoint?): Result<List<PlaceItem>>
    suspend fun searchNearbyCategory(category: SearchCategory, near: GeoPoint): Result<List<PlaceItem>>
    suspend fun reverseGeocode(point: GeoPoint): Result<String>
}

/**
 * OpenStreetMap Nominatim provider with polite rate limiting (max 1 req/sec),
 * clear application User-Agent, and in-memory result caching.
 */
class NominatimGeocodingService(
    private val baseUrl: String = "https://nominatim.openstreetmap.org"
) : GeocodingProvider {

    companion object {
        private const val TAG = "NominatimService"
        private const val USER_AGENT = "RaahSaathiAI-Android/1.0 (Accessible Navigation App)"
        private const val MIN_REQUEST_INTERVAL_MS = 1100L
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val throttleMutex = Mutex()
    private var lastRequestTimeMs = 0L

    private val searchCache = LinkedHashMap<String, List<PlaceItem>>(32, 0.75f, true)
    private val reverseCache = LinkedHashMap<String, String>(16, 0.75f, true)

    private suspend fun executePoliteGet(url: String): String = withContext(Dispatchers.IO) {
        throttleMutex.withLock {
            val elapsed = System.currentTimeMillis() - lastRequestTimeMs
            if (elapsed < MIN_REQUEST_INTERVAL_MS) {
                delay(MIN_REQUEST_INTERVAL_MS - elapsed)
            }
            lastRequestTimeMs = System.currentTimeMillis()
        }

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Geocoding service returned HTTP ${response.code}")
            }
            response.body?.string() ?: throw IOException("Empty geocoding response")
        }
    }

    override suspend fun searchPlaces(query: String, near: GeoPoint?): Result<List<PlaceItem>> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return Result.success(emptyList())

        val cacheKey = "${trimmed.lowercase()}|${near?.latitude?.let { "%.2f".format(it) }}|${near?.longitude?.let { "%.2f".format(it) }}"
        synchronized(searchCache) {
            searchCache[cacheKey]?.let { return Result.success(it) }
        }

        return runCatching {
            val urlBuilder = "$baseUrl/search".toHttpUrl().newBuilder()
                .addQueryParameter("q", trimmed)
                .addQueryParameter("format", "jsonv2")
                .addQueryParameter("addressdetails", "1")
                .addQueryParameter("limit", "10")

            if (near != null) {
                // Soft proximity bias (~15 km box) without restricting global searches
                val delta = 0.14
                val viewbox = "${near.longitude - delta},${near.latitude + delta},${near.longitude + delta},${near.latitude - delta}"
                urlBuilder.addQueryParameter("viewbox", viewbox)
            }

            val body = executePoliteGet(urlBuilder.build().toString())
            val parsed = parsePlaceArray(JSONArray(body), fallbackCategory = "Place")
            val sorted = if (near != null) {
                parsed.sortedBy { GeoMath.distanceMeters(near, GeoPoint(it.latitude, it.longitude)) }
            } else {
                parsed
            }
            synchronized(searchCache) {
                if (searchCache.size > 40) {
                    val firstKey = searchCache.keys.firstOrNull()
                    if (firstKey != null) searchCache.remove(firstKey)
                }
                searchCache[cacheKey] = sorted
            }
            sorted
        }.onFailure {
            Log.e(TAG, "Nominatim search failed for '$trimmed'", it)
        }
    }

    override suspend fun searchNearbyCategory(
        category: SearchCategory,
        near: GeoPoint
    ): Result<List<PlaceItem>> {
        val cacheKey = "cat:${category.name}|${"%.2f".format(near.latitude)}|${"%.2f".format(near.longitude)}"
        synchronized(searchCache) {
            searchCache[cacheKey]?.let { return Result.success(it) }
        }

        return runCatching {
            // Try tight radius (~9 km) first, then widen (~28 km), then proximity-biased unbounded fallback
            val searchPasses = listOf(
                0.08 to true,
                0.25 to true,
                0.50 to false
            )
            var parsed: List<PlaceItem> = emptyList()
            for ((delta, bounded) in searchPasses) {
                val viewbox = "${near.longitude - delta},${near.latitude + delta},${near.longitude + delta},${near.latitude - delta}"
                val urlBuilder = "$baseUrl/search".toHttpUrl().newBuilder()
                    .addQueryParameter("q", category.nominatimQuery)
                    .addQueryParameter("format", "jsonv2")
                    .addQueryParameter("addressdetails", "1")
                    .addQueryParameter("viewbox", viewbox)
                    .addQueryParameter("limit", "10")
                if (bounded) {
                    urlBuilder.addQueryParameter("bounded", "1")
                }
                val body = executePoliteGet(urlBuilder.build().toString())
                parsed = parsePlaceArray(JSONArray(body), fallbackCategory = category.label)
                    .sortedBy { GeoMath.distanceMeters(near, GeoPoint(it.latitude, it.longitude)) }
                if (parsed.isNotEmpty()) break
            }

            synchronized(searchCache) {
                searchCache[cacheKey] = parsed
            }
            parsed
        }.onFailure {
            Log.e(TAG, "Nearby search failed for ${category.label}", it)
        }
    }

    override suspend fun reverseGeocode(point: GeoPoint): Result<String> {
        val cacheKey = "${"%.3f".format(point.latitude)},${"%.3f".format(point.longitude)}"
        synchronized(reverseCache) {
            reverseCache[cacheKey]?.let { return Result.success(it) }
        }

        return runCatching {
            val url = "$baseUrl/reverse".toHttpUrl().newBuilder()
                .addQueryParameter("lat", point.latitude.toString())
                .addQueryParameter("lon", point.longitude.toString())
                .addQueryParameter("format", "jsonv2")
                .addQueryParameter("zoom", "16")
                .build()
                .toString()

            val body = executePoliteGet(url)
            val json = JSONObject(body)
            val addressObj = json.optJSONObject("address")
            val shortLabel = listOfNotNull(
                addressObj?.optString("road")?.takeIf { it.isNotBlank() },
                addressObj?.optString("suburb")?.takeIf { it.isNotBlank() }
                    ?: addressObj?.optString("neighbourhood")?.takeIf { it.isNotBlank() },
                addressObj?.optString("city")?.takeIf { it.isNotBlank() }
                    ?: addressObj?.optString("town")?.takeIf { it.isNotBlank() }
                    ?: addressObj?.optString("village")?.takeIf { it.isNotBlank() }
            ).joinToString(", ")

            val label = shortLabel.ifBlank {
                json.optString("display_name", "").split(",").take(3).joinToString(",").trim()
            }.ifBlank {
                "${"%.4f".format(point.latitude)}, ${"%.4f".format(point.longitude)}"
            }

            synchronized(reverseCache) {
                reverseCache[cacheKey] = label
            }
            label
        }.onFailure {
            Log.e(TAG, "Reverse geocode failed", it)
        }
    }

    private fun parsePlaceArray(array: JSONArray, fallbackCategory: String): List<PlaceItem> {
        val results = mutableListOf<PlaceItem>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val lat = obj.optString("lat").toDoubleOrNull() ?: continue
            val lon = obj.optString("lon").toDoubleOrNull() ?: continue
            val displayName = obj.optString("display_name", "").trim()
            val rawName = obj.optString("name", "").trim()
                .ifBlank { displayName.substringBefore(",").trim() }
                .ifBlank { "Unnamed Location" }
            val placeId = obj.optString("place_id", "${lat}_${lon}")
            val typeLabel = obj.optString("type", "")
                .replace('_', ' ')
                .replaceFirstChar { it.uppercase() }
                .ifBlank { fallbackCategory }

            results.add(
                PlaceItem(
                    id = "osm_$placeId",
                    name = rawName,
                    address = displayName.ifBlank { "${"%.5f".format(lat)}, ${"%.5f".format(lon)}" },
                    latitude = lat,
                    longitude = lon,
                    category = typeLabel
                )
            )
        }
        return results
    }
}
