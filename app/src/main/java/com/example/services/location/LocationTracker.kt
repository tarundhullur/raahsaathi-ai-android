package com.example.services.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.model.GeoPoint
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class LocationSnapshot(
    val point: GeoPoint? = null,
    val accuracyMeters: Float? = null,
    val bearingDegrees: Float? = null,
    val hasPermission: Boolean = false,
    val isTracking: Boolean = false,
    val statusMessage: String = "Location permission not yet granted",
    val updatedAtMillis: Long = 0L
)

class LocationTracker(private val context: Context) {

    companion object {
        private const val TAG = "LocationTracker"
    }

    private val fusedClient: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(context)

    private val _snapshot = MutableStateFlow(LocationSnapshot(hasPermission = hasLocationPermission()))
    val snapshot: StateFlow<LocationSnapshot> = _snapshot.asStateFlow()

    private var callback: LocationCallback? = null

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun refreshPermissionState() {
        val granted = hasLocationPermission()
        _snapshot.value = _snapshot.value.copy(
            hasPermission = granted,
            statusMessage = if (granted) {
                if (_snapshot.value.point != null) "GPS active" else "Waiting for GPS signal…"
            } else {
                "Location permission required for live GPS guidance"
            }
        )
        if (granted && !_snapshot.value.isTracking) {
            startTracking()
        }
    }

    @SuppressLint("MissingPermission")
    fun startTracking() {
        if (!hasLocationPermission()) {
            _snapshot.value = _snapshot.value.copy(
                hasPermission = false,
                isTracking = false,
                statusMessage = "Location permission denied"
            )
            return
        }
        if (callback != null) return

        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        val gpsOn = locationManager?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true ||
            locationManager?.isProviderEnabled(LocationManager.NETWORK_PROVIDER) == true

        _snapshot.value = _snapshot.value.copy(
            hasPermission = true,
            isTracking = true,
            statusMessage = if (gpsOn) "Acquiring GPS signal…" else "Device GPS is turned off — enable Location in Android settings"
        )

        // Attempt immediate last known fix
        fusedClient.lastLocation
            .addOnSuccessListener { loc ->
                if (loc != null) publishLocation(loc)
            }
            .addOnFailureListener { e ->
                Log.w(TAG, "Failed to read lastLocation: ${e.message}")
            }

        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 3000L)
            .setMinUpdateIntervalMillis(1500L)
            .setMinUpdateDistanceMeters(2f)
            .build()

        val cb = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.lastLocation?.let { publishLocation(it) }
            }
        }
        callback = cb

        try {
            fusedClient.requestLocationUpdates(request, cb, Looper.getMainLooper())
        } catch (e: Exception) {
            Log.e(TAG, "Error requesting GPS updates", e)
            _snapshot.value = _snapshot.value.copy(
                isTracking = false,
                statusMessage = "Unable to start GPS updates: ${e.localizedMessage}"
            )
        }
    }

    private fun publishLocation(location: Location) {
        _snapshot.value = LocationSnapshot(
            point = GeoPoint(location.latitude, location.longitude),
            accuracyMeters = if (location.hasAccuracy()) location.accuracy else null,
            bearingDegrees = if (location.hasBearing()) location.bearing else null,
            hasPermission = true,
            isTracking = true,
            statusMessage = "GPS locked (±${location.accuracy.toInt()}m)",
            updatedAtMillis = System.currentTimeMillis()
        )
    }

    fun stopTracking() {
        callback?.let {
            fusedClient.removeLocationUpdates(it)
        }
        callback = null
        _snapshot.value = _snapshot.value.copy(isTracking = false)
    }
}
