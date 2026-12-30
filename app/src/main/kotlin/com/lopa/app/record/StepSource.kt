package com.lopa.app.record

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import kotlinx.coroutines.flow.Flow

/** Steps from the sensor in the phone, as milliseconds since boot. */
class StepSource(context: Context) {
  private val manager = context.getSystemService(SensorManager::class.java)
  private val sensor = manager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)

  val isAvailable: Boolean = sensor != null

  /** Stays silent when the phone has no step sensor or counting steps is not allowed. */
  fun steps(): Flow<Long> =
    manager.readings(sensor, SensorManager.SENSOR_DELAY_NORMAL) { _, elapsedMs -> elapsedMs }
}
