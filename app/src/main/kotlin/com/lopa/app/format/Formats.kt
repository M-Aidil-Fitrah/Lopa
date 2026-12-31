package com.lopa.app.format

import java.util.Locale
import kotlin.math.roundToInt

private const val MIN_PACE_DISTANCE_M = 50.0
private const val MIN_CADENCE_MS = 10_000

fun formatDistanceKm(meters: Double): String {
  val hundredths = (meters / 10).toLong()
  return "${hundredths / 100},${twoDigits(hundredths % 100)}"
}

/** "5,4" */
fun formatShortKm(meters: Double): String {
  val tenths = (meters / 100).toLong()
  return "${tenths / 10},${tenths % 10}"
}

/** "20", or "7,5" when it is no whole kilometre. */
fun formatRoundKm(meters: Double): String {
  val tenths = (meters / 100).roundToInt()
  return if (tenths % 10 == 0) "${tenths / 10}" else "${tenths / 10},${tenths % 10}"
}

/** "7,5", or without tenths from a hundred kilometres. */
fun formatWholeKm(meters: Double): String =
  if (meters < 100_000) formatRoundKm(meters) else formatCount((meters / 1000).roundToInt())

/** "1:12" for an hour and twelve minutes. */
fun formatHours(ms: Long): String = "${ms / 3_600_000}:${twoDigits(ms / 60_000 % 60)}"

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

/** Steps per minute, or null before there is enough to tell. */
fun stepsPerMinute(steps: Int, ms: Long): Int? =
  if (ms < MIN_CADENCE_MS) null else (steps * 60_000.0 / ms).roundToInt()

/** "4.290" */
fun formatCount(count: Int): String = String.format(Locale.forLanguageTag("id"), "%,d", count)

/** "38 MB" */
fun formatSize(bytes: Long): String =
  when {
    bytes < 1_000_000 -> "${(bytes + 999) / 1_000} KB"
    bytes < 1_000_000_000 -> "${(bytes / 1e6).roundToInt()} MB"
    else -> String.format(Locale.forLanguageTag("id"), "%.1f GB", bytes / 1e9)
  }

/** Null when the runner kept the usual name, so that name can still follow the kind of activity. */
fun nameToSave(typed: String?, usual: String): String? =
  typed?.trim()?.takeIf { it.isNotEmpty() && it != usual }

fun kilometreInProgress(meters: Double): Int = (meters / 1000).toInt() + 1

private fun twoDigits(value: Long): String = value.toString().padStart(2, '0')
