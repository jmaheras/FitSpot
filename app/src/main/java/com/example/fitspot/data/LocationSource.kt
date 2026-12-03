package com.example.fitspot.data

import android.annotation.SuppressLint
import android.content.Context
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/** A plain latitude/longitude pair, independent of any Android or Google Play types. */
data class GeoPoint(val latitude: Double, val longitude: Double)

/** Supplies the device's current position, or null if it can't be determined. */
fun interface LocationSource {
    suspend fun current(): GeoPoint?
}

/**
 * Reads the position from Google Play services. If a fresh GPS fix isn't available within
 * [FIX_TIMEOUT_MS] (GPS off, indoors, no signal), it falls back to the last known position,
 * so the caller is never left waiting on a missing signal.
 *
 * The caller must hold a location permission.
 */
class FusedLocationSource(context: Context) : LocationSource {
    private val appContext = context.applicationContext

    @SuppressLint("MissingPermission")
    override suspend fun current(): GeoPoint? {
        val client = LocationServices.getFusedLocationProviderClient(appContext)
        val fresh = withTimeoutOrNull(FIX_TIMEOUT_MS) {
            client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null).await()
        }
        val location = fresh ?: client.lastLocation.await()
        return location?.let { GeoPoint(it.latitude, it.longitude) }
    }

    companion object {
        const val FIX_TIMEOUT_MS = 8_000L
    }
}
