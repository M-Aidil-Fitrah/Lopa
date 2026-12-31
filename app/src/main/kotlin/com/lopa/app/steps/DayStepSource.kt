package com.lopa.app.steps

import android.Manifest.permission.ACTIVITY_RECOGNITION
import android.content.Context
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.hardware.Sensor
import android.hardware.SensorManager
import android.provider.Settings
import com.lopa.app.record.readings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/** The counter in the phone, which goes on while no app looks at it. */
class DayStepSource(private val context: Context, private val phone: String) {
  private val manager = context.getSystemService(SensorManager::class.java)
  private val sensor = manager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)

  val isAvailable: Boolean = sensor != null

  fun isAllowed() = context.checkSelfPermission(ACTIVITY_RECOGNITION) == PERMISSION_GRANTED

  /** Starts with where the counter is now. Stays silent when counting steps is not allowed. */
  fun readings(): Flow<StepReading> {
    if (!isAvailable || !isAllowed()) return emptyFlow()
    val boot = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
    return manager.readings(sensor, SensorManager.SENSOR_DELAY_NORMAL) { event, _ ->
      StepReading(phone, boot, event.values[0].toLong(), System.currentTimeMillis())
    }
  }
}
