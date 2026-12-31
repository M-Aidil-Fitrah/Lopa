package com.lopa.app.record

import com.lopa.app.data.ActivityType
import com.lopa.app.format.formatCount
import com.lopa.app.format.formatDistanceKm
import com.lopa.app.format.formatPace

/** What the lock screen says about a recording. A run has a [pace], a walk has [steps]. */
data class RunNotice(
  val distance: String,
  val movingMs: Long,
  val pace: String?,
  val steps: String?,
  /** How much of the kilometre is done, or of the part of the workout. */
  val percent: Int,
  /** The clock runs, so the notification can count the seconds itself. */
  val ticks: Boolean,
)

fun noticeOf(run: RunState): RunNotice {
  val walks = run.activity == ActivityType.WALK
  val share = if (run.lap.part != null) run.lap.fill.toDouble() else run.kilometre.meters / 1_000
  return RunNotice(
    distance = formatDistanceKm(run.distanceM),
    movingMs = run.movingMs,
    pace =
      if (walks) null else formatPace(run.kilometre.paceSecPerKm ?: run.avgPaceSecPerKm),
    steps = if (walks) formatCount(run.steps) else null,
    percent = (share * 100 + .5).toInt().coerceIn(0, 100),
    ticks = run.status == RunStatus.RECORDING,
  )
}
