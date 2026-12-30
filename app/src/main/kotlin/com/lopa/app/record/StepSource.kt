package com.lopa.app.record

import android.content.Context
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

/** Steps from the sensor in the phone, as milliseconds since boot. */
class StepSource(context: Context) {
  private val manager = context.getSystemService(SensorManager::class.java)
  private val sensor = manager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)

  val isAvailable: Boolean = sensor != null

  /** Stays silent when the phone has no step sensor or counting steps is not allowed. */
  fun steps(): Flow<Long> =
    callbackFlow {
        val listener =
          object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
              trySend(event.elapsedMs())
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
          }
        if (sensor != null) {
          manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        }
        awaitClose { manager.unregisterListener(listener) }
      }
      .buffer(Channel.UNLIMITED)

  /** Some phones stamp sensor events with another clock, which would put steps in the past. */
  private fun SensorEvent.elapsedMs(): Long {
    val now = SystemClock.elapsedRealtime()
    val stamped = timestamp / 1_000_000
    return if (abs(now - stamped) <= MAX_DELAY_MS) stamped else now
  }

  private companion object {
    const val MAX_DELAY_MS = 10_000
  }
}
