package com.quikoseva.quikosevapartner.core.location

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
import com.quikoseva.quikosevapartner.domain.LocationQuality
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull

internal fun Context.hasPreciseLocation() =
    ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

internal fun Context.locationEnabled() =
    getSystemService(LocationManager::class.java)?.let { LocationManagerCompat.isLocationEnabled(it) } == true

/** One foreground fix. A disabled or unavailable provider must not prevent the others from responding. */
@SuppressLint("MissingPermission")
internal suspend fun Context.partnerLocation(): Location? {
    if (!hasPreciseLocation()) return null
    val manager = getSystemService(LocationManager::class.java) ?: return null
    val replies = Channel<Location?>(Channel.UNLIMITED)
    val signals = mutableListOf<CancellationSignal>()
    try {
        for (provider in listOf("fused", LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
            try {
                if (!manager.isProviderEnabled(provider)) continue
                val signal = CancellationSignal()
                LocationManagerCompat.getCurrentLocation(manager, provider, signal,
                    ContextCompat.getMainExecutor(this)) { replies.trySend(it) }
                signals.add(signal)
            } catch (_: RuntimeException) {
                // A provider may disappear or permission can be revoked while registering.
            }
        }
        return withTimeoutOrNull(20_000L) {
            repeat(signals.size) {
                val fix = replies.receive() ?: return@repeat
                val age = (SystemClock.elapsedRealtimeNanos() - fix.elapsedRealtimeNanos) / 1_000_000L
                if (fix.hasAccuracy() && LocationQuality.usable(fix.latitude, fix.longitude, age, fix.accuracy)) {
                    return@withTimeoutOrNull fix
                }
            }
            null
        }
    } finally {
        signals.forEach { it.cancel() }
        replies.close()
    }
}
