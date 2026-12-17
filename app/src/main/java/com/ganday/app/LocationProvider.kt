package com.ganday.app

import android.annotation.SuppressLint
import android.content.Context
import android.location.LocationManager
import android.os.Looper
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlin.coroutines.resume
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

data class LatLng(val lat: Double, val lon: Double)

object LocationProvider {
    fun isGpsOn(context: Context): Boolean {
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        return runCatching {
            manager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }.getOrDefault(false)
    }

    /** Last cached fix, for biasing a search before the location flow delivers one. */
    @SuppressLint("MissingPermission")
    suspend fun quickLocation(context: Context): LatLng? {
        val appContext = context.applicationContext
        val fused = suspendCancellableCoroutine<LatLng?> { cont ->
            runCatching {
                LocationServices.getFusedLocationProviderClient(appContext).lastLocation
                    .addOnSuccessListener { loc ->
                        if (cont.isActive) cont.resume(loc?.let { LatLng(it.latitude, it.longitude) })
                    }
                    .addOnFailureListener {
                        if (cont.isActive) cont.resume(null)
                    }
            }.onFailure {
                if (cont.isActive) cont.resume(null)
            }
        }
        if (fused != null) return fused
        val manager = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        return runCatching {
            listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
                .mapNotNull { provider -> runCatching { manager.getLastKnownLocation(provider) }.getOrNull() }
                .maxByOrNull { it.time }
                ?.let { LatLng(it.latitude, it.longitude) }
        }.getOrNull()
    }

    /**
     * Ask the fused provider for one fresh high-accuracy current location.
     * Times out instead of silently returning an old cached fix.
     */
    @SuppressLint("MissingPermission")
    suspend fun freshLocation(
        context: Context,
        timeoutMs: Long = 12_000L,
    ): LatLng? {
        val appContext = context.applicationContext
        val client = LocationServices.getFusedLocationProviderClient(appContext)
        return withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine<LatLng?> { cont ->
                val cts = CancellationTokenSource()
                cont.invokeOnCancellation { cts.cancel() }
                runCatching {
                    client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token)
                        .addOnSuccessListener { loc ->
                            if (cont.isActive) {
                                cont.resume(loc?.let { LatLng(it.latitude, it.longitude) })
                            }
                        }
                        .addOnFailureListener {
                            if (cont.isActive) cont.resume(null)
                        }
                }.onFailure {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun updates(context: Context): Flow<LatLng?> = callbackFlow {
        val client = LocationServices.getFusedLocationProviderClient(context.applicationContext)

        runCatching {
            client.lastLocation.addOnSuccessListener { loc ->
                if (loc != null) trySend(LatLng(loc.latitude, loc.longitude))
            }
        }

        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 3000L)
            .setMinUpdateDistanceMeters(5f)
            .build()

        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.lastLocation?.let { trySend(LatLng(it.latitude, it.longitude)) }
            }
        }

        runCatching { client.requestLocationUpdates(request, callback, Looper.getMainLooper()) }

        awaitClose {
            runCatching { client.removeLocationUpdates(callback) }
        }
    }
}
