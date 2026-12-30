package com.lopa.app.format

import kotlin.math.roundToInt

private const val MIN_PACE_DISTANCE_M = 50.0

fun formatDistanceKm(meters: Double): String {
  val hundredths = (meters / 10).toLong()
  return "${hundredths / 100},${twoDigits(hundredths % 100)}"
}

fun formatDuration(ms: Long): String {
  val totalSeconds = ms / 1000
  val hours = totalSeconds / 3600
  val minutes = totalSeconds / 60 % 60
  val seconds = twoDigits(totalSeconds % 60)
  return if (hours > 0) "$hours:${twoDigits(minutes)}:$seconds" else "$minutes:$seconds"
}

fun paceSecPerKm(meters: Double, ms: Long): Int? =
  if (meters < MIN_PACE_DISTANCE_M) null else (ms / meters).roundToInt()

fun formatPace(secPerKm: Int?): String =
  if (secPerKm == null) "--:--" else "${secPerKm / 60}:${twoDigits((secPerKm % 60).toLong())}"

fun kilometreInProgress(meters: Double): Int = (meters / 1000).toInt() + 1

private fun twoDigits(value: Long): String = value.toString().padStart(2, '0')
