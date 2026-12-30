package com.lopa.app.record

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import androidx.core.location.LocationListenerCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.location.LocationRequestCompat
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow

/** GPS points straight from the phone, about one a second. */
class LocationSource(context: Context) {
  private val manager = context.getSystemService(LocationManager::class.java)

  fun isGpsOn(): Boolean = manager.isProviderEnabled(LocationManager.GPS_PROVIDER)

  /** Where the phone was last, if it still knows and may tell. Good enough to open the map there. */
  @SuppressLint("MissingPermission")
  fun lastKnown(): GpsPoint? =
    try {
      manager.allProviders
        .mapNotNull { manager.getLastKnownLocation(it) }
        .maxByOrNull { it.elapsedRealtimeNanos }
        ?.toGpsPoint()
    } catch (_: SecurityException) {
      null
    }

  /** Fails with a SecurityException while precise location is not allowed. */
  @SuppressLint("MissingPermission")
  fun points(): Flow<GpsPoint> =
    callbackFlow {
        val listener = LocationListenerCompat { trySend(it.toGpsPoint()) }
        val request =
          LocationRequestCompat.Builder(INTERVAL_MS)
            .setQuality(LocationRequestCompat.QUALITY_HIGH_ACCURACY)
            .build()
        LocationManagerCompat.requestLocationUpdates(
          manager,
          LocationManager.GPS_PROVIDER,
          request,
          listener,
          Looper.getMainLooper(),
        )
        awaitClose { manager.removeUpdates(listener) }
      }
      .buffer(Channel.UNLIMITED)

  private fun Location.toGpsPoint() =
    GpsPoint(
      elapsedMs = elapsedRealtimeNanos / 1_000_000,
      wallMs = time,
      lat = latitude,
      lon = longitude,
      altM = if (hasAltitude()) altitude else null,
      accuracyM = if (hasAccuracy()) accuracy else Float.MAX_VALUE,
      speedMps = if (hasSpeed()) speed else null,
    )

  private companion object {
    const val INTERVAL_MS = 1_000L
  }
}
