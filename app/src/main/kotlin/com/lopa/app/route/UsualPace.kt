package com.lopa.app.route

import com.lopa.app.data.ActivityType
import kotlin.math.roundToInt

/** The pace of the last four weeks in seconds per kilometre, or an ordinary one for a beginner. */
fun usualPace(tracks: List<Track>, activity: ActivityType, nowMs: Long): Int {
  val recent = tracks.filter { it.activity == activity && it.startedAtMs > nowMs - LATELY_MS }
  val meters = recent.sumOf { it.distanceM }
  if (meters < ENOUGH_M) return if (activity == ActivityType.RUN) ORDINARY_RUN else ORDINARY_WALK
  return (recent.sumOf { it.movingMs } / meters).roundToInt()
}

private const val LATELY_MS = 28 * 86_400_000L
private const val ENOUGH_M = 1_000.0
private const val ORDINARY_RUN = 390
private const val ORDINARY_WALK = 720
