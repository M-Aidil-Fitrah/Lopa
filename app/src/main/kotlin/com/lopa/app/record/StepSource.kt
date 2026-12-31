package com.lopa.app.record

import android.Manifest.permission.ACTIVITY_RECOGNITION
import android.content.Context
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.hardware.Sensor
import android.hardware.SensorManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.transform

/** Steps from the sensors in the phone, as milliseconds since boot. */
class StepSource(private val context: Context) {
  private val manager = context.getSystemService(SensorManager::class.java)
  private val sensor = manager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)
  private val accelerometer = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

  val isAvailable: Boolean = sensor != null

  /** Stays silent when counting steps is not allowed. */
  fun steps(): Flow<Long> = flow {
    if (isAvailable && !isAllowed()) return@flow
    val counter = StepCounter()
    val meter = StepMeter()
    val fromSensor =
      manager.readings(sensor, SensorManager.SENSOR_DELAY_NORMAL) { _, elapsedMs ->
        Seen(listOf(elapsedMs), bySensor = true)
      }
    val fromMeter =
      manager.readings(accelerometer, EVERY_MICROS) { event, elapsedMs ->
        val (x, y, z) = event.values
        meter.add(elapsedMs, x, y, z).ifEmpty { null }?.let { Seen(it, bySensor = false) }
      }
    emitAll(
      merge(fromSensor, fromMeter).transform { seen ->
        for (ms in seen.atMs) {
          repeat(if (seen.bySensor) counter.onSensor(ms) else counter.onMeter(ms)) { emit(ms) }
        }
      }
    )
  }

  private fun isAllowed() =
    context.checkSelfPermission(ACTIVITY_RECOGNITION) == PERMISSION_GRANTED

  private class Seen(val atMs: List<Long>, val bySensor: Boolean)

  private companion object {
    const val EVERY_MICROS = 50_000
  }
}
