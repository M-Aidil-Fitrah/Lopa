package com.lopa.app.record

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import kotlinx.coroutines.flow.Flow

/** How hard the phone shakes, once a second. It answers sooner than GPS speed and step sensors. */
class MotionSource(context: Context) {
  private val manager = context.getSystemService(SensorManager::class.java)
  private val sensor = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

  fun motion(): Flow<Motion> {
    val meter = ShakeMeter()
    return manager.readings(sensor, EVERY_MICROS) { event, elapsedMs ->
      val (x, y, z) = event.values
      meter.add(elapsedMs, x, y, z)
    }
  }

  private companion object {
    const val EVERY_MICROS = 50_000
  }
}
