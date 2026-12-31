package com.lopa.app.training

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator

/** Shakes the phone when a workout goes on to something else, also while it is silent. */
class Buzzer(context: Context) {
  private val vibrator = context.getSystemService(Vibrator::class.java)

  fun buzz(buzz: Buzz) {
    val effect = VibrationEffect.createWaveform(buzz.pattern, NO_REPEAT)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val alarm = VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM)
      vibrator.vibrate(effect, alarm)
    } else {
      val alarm = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
      @Suppress("DEPRECATION") vibrator.vibrate(effect, alarm)
    }
  }

  /** Milliseconds of rest and shaking in turns. */
  private val Buzz.pattern: LongArray
    get() =
      when (this) {
        Buzz.GO -> longArrayOf(0, 180, 120, 180, 120, 420)
        Buzz.REST -> longArrayOf(0, 520)
        Buzz.SOON -> longArrayOf(0, 90, 110, 90)
        Buzz.DONE -> longArrayOf(0, 180, 120, 180, 120, 180, 120, 600)
      }

  private companion object {
    const val NO_REPEAT = -1
  }
}
