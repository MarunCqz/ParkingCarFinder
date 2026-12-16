package com.parkingcarfinder.app.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.parkingcarfinder.app.data.ParkingLocation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import kotlin.coroutines.resume

/** Uses Android's own GPS/network providers; it has no Google Play dependency. */
object ParkingLocationProvider {
    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    suspend fun currentLocation(context: Context): Result<ParkingLocation> =
        withContext(Dispatchers.IO) {
            runCatching {
                val fineGranted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_FINE_LOCATION,
                ) == PackageManager.PERMISSION_GRANTED
                val coarseGranted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ) == PackageManager.PERMISSION_GRANTED
                if (!fineGranted && !coarseGranted) throw SecurityException("缺少定位权限")
                val manager = context.getSystemService(LocationManager::class.java)
                val now = System.currentTimeMillis()
                val allProviders = listOf(
                    LocationManager.GPS_PROVIDER,
                    LocationManager.NETWORK_PROVIDER,
                    LocationManager.PASSIVE_PROVIDER,
                )
                val enabledProviders = allProviders
                    .filter { it != LocationManager.PASSIVE_PROVIDER && manager.isProviderEnabled(it) }
                val lastKnown = allProviders.mapNotNull { provider ->
                    runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
                }.filter { isFresh(it, now) }

                // GPS can stall indoors. Request enabled providers together and use the
                // first fresh fix; a stale cached coordinate is worse than no coordinate.
                val current = if (enabledProviders.isEmpty()) {
                    null
                } else {
                    coroutineScope {
                        val results = Channel<Location?>(enabledProviders.size)
                        val jobs = enabledProviders.map { provider ->
                            launch {
                                results.send(requestCurrent(context, manager, provider))
                            }
                        }
                        var found: Location? = null
                        val deadline = SystemClock.elapsedRealtime() + 10_000L
                        for (index in jobs.indices) {
                            val remaining = deadline - SystemClock.elapsedRealtime()
                            if (remaining <= 0L) break
                            val candidate = withTimeoutOrNull(remaining) { results.receive() }
                            if (candidate != null && isFresh(candidate, now)) {
                                found = candidate
                                break
                            }
                        }
                        jobs.forEach { it.cancel() }
                        jobs.forEach { it.join() }
                        found
                    }
                }
                val location = current ?: lastKnown.maxByOrNull { it.time }
                if (location == null) {
                    throw IOException("暂时没有新的定位结果，请到窗边或地面后重试")
                }
                ParkingLocation(
                    latitude = location.latitude,
                    longitude = location.longitude,
                    accuracyMeters = if (location.hasAccuracy()) location.accuracy else 0f,
                    capturedAt = System.currentTimeMillis(),
                )
            }
        }

    private fun isFresh(location: Location, now: Long): Boolean {
        val age = now - location.time
        return age in -60_000L..600_000L
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestCurrent(
        context: Context,
        manager: LocationManager,
        provider: String,
    ): Location? = withTimeoutOrNull(12_000L) {
        suspendCancellableCoroutine { continuation ->
            val cancellation = CancellationSignal()
            continuation.invokeOnCancellation { cancellation.cancel() }
            LocationManagerCompat.getCurrentLocation(
                manager,
                provider,
                cancellation,
                ContextCompat.getMainExecutor(context),
            ) { location ->
                if (continuation.isActive) continuation.resume(location)
            }
        }
    }
}
