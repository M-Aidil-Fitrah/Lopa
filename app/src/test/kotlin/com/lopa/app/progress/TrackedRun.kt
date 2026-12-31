package com.lopa.app.progress

import com.lopa.app.data.ActivityType
import com.lopa.app.data.Checkpoint
import com.lopa.app.data.PointEntity
import com.lopa.app.record.RunTracker
import com.lopa.app.record.point

/** A run through the real tracker, kept the way the recorder keeps it. */
class TrackedRun {
  private val tracker = RunTracker(ActivityType.RUN).apply { start(0) }
  private var second = 0
  private var northM = 0.0
  private var segment = 0
  val points = mutableListOf<PointEntity>()
  val totals: Checkpoint
    get() = tracker.checkpoint(second * 1000L)

  init {
    see()
  }

  fun run(meters: Double, seconds: Int) = move(meters, seconds) { see() }

  /** Runs on without GPS, counting [meters] in steps of [strideM]. The path may turn back. */
  fun runWithoutGps(meters: Double, seconds: Int, strideM: Double = 1.0, netM: Double = meters) {
    val from = second
    val steps = (meters / strideM).toInt()
    repeat(steps) { tracker.onStep(from * 1000L + (it + 1L) * seconds * 1000 / (steps + 1)) }
    second += seconds
    northM += netM
    see()
  }

  /** Stands still with the recording paused. */
  fun rest(seconds: Int) {
    tracker.pause(second * 1000L)
    second += seconds
    tracker.resume(second * 1000L)
    segment++
    see()
  }

  private fun move(meters: Double, seconds: Int, each: () -> Unit) {
    val from = northM
    repeat(seconds) {
      second++
      northM = from + meters * (it + 1) / seconds
      each()
    }
  }

  private fun see() {
    val p = point(northM, second)
    if (!tracker.onPoint(p)) return
    points +=
      PointEntity(
        recordingId = "run",
        segment = segment,
        movingMs = tracker.movingAt(p.elapsedMs),
        wallMs = p.wallMs,
        lat = p.lat,
        lon = p.lon,
        altM = null,
        accuracyM = p.accuracyM,
        speedMps = null,
      )
  }
}
