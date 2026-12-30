package com.lopa.app.record

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import kotlin.math.abs
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow

private const val MAX_DELAY_MS = 10_000

/** Everything [read] makes of the sensor. Stays silent when the phone does not have [sensor]. */
internal fun <T : Any> SensorManager.readings(
  sensor: Sensor?,
  everyMicros: Int,
  read: (event: SensorEvent, elapsedMs: Long) -> T?,
): Flow<T> =
  callbackFlow {
      val listener =
        object : SensorEventListener {
          override fun onSensorChanged(event: SensorEvent) {
            read(event, event.elapsedMs())?.let { trySend(it) }
          }

          override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
      if (sensor != null) registerListener(listener, sensor, everyMicros)
      awaitClose { unregisterListener(listener) }
    }
    .buffer(Channel.UNLIMITED)

/** Some phones stamp sensor events with another clock, which would put them in the past. */
private fun SensorEvent.elapsedMs(): Long {
  val now = SystemClock.elapsedRealtime()
  val stamped = timestamp / 1_000_000
  return if (abs(now - stamped) <= MAX_DELAY_MS) stamped else now
}
