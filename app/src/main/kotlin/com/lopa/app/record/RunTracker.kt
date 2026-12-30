package com.lopa.app.record

import com.lopa.app.data.ActivityType
import com.lopa.app.data.Checkpoint
import com.lopa.app.format.paceSecPerKm

enum class RunStatus {
  IDLE,
  RECORDING,
  PAUSED,
}

enum class GpsSignal {
  SEARCHING,
  GOOD,
  WEAK,
  LOST,
}

data class RunState(
  val status: RunStatus = RunStatus.IDLE,
  val activity: ActivityType = ActivityType.RUN,
  val distanceM: Double = 0.0,
  val movingMs: Long = 0,
  val avgPaceSecPerKm: Int? = null,
  val accuracyM: Float? = null,
  val signal: GpsSignal = GpsSignal.SEARCHING,
  val pointCount: Int = 0,
  val longestGapMs: Long = 0,
)

/**
 * Counts time and distance for one recording. All times are milliseconds since boot, which keep
 * running evenly when the clock of the phone changes.
 */
class RunTracker(private val activity: ActivityType, resumeFrom: Checkpoint? = null) {
  private val filter = PointFilter()
  private var status = RunStatus.IDLE
  private var distanceM = resumeFrom?.distanceM ?: 0.0
  private var pointCount = resumeFrom?.pointCount ?: 0
  private var longestGapMs = resumeFrom?.longestGapMs ?: 0
  private var movingBeforeMs = resumeFrom?.movingMs ?: 0
  private var movingSinceMs = 0L
  private var lastPointInSegmentMs: Long? = null
  private var lastSeen: GpsPoint? = null

  fun start(nowMs: Long) {
    if (status == RunStatus.IDLE) beginSegment(nowMs)
  }

  fun pause(nowMs: Long) {
    if (status != RunStatus.RECORDING) return
    longestGapMs = longestGapAt(nowMs)
    movingBeforeMs = movingAt(nowMs)
    status = RunStatus.PAUSED
  }

  fun resume(nowMs: Long) {
    if (status == RunStatus.PAUSED) beginSegment(nowMs)
  }

  /** Returns whether the point belongs to the recording. */
  fun onPoint(p: GpsPoint): Boolean {
    lastSeen = p
    if (status != RunStatus.RECORDING || p.elapsedMs < movingSinceMs) return false
    longestGapMs = longestGapAt(p.elapsedMs)
    lastPointInSegmentMs = p.elapsedMs
    pointCount++
    distanceM += filter.add(p)
    return true
  }

  fun state(nowMs: Long): RunState {
    val movingMs = movingAt(nowMs)
    return RunState(
      status = status,
      activity = activity,
      distanceM = distanceM,
      movingMs = movingMs,
      avgPaceSecPerKm = paceSecPerKm(distanceM, movingMs),
      accuracyM = lastSeen?.accuracyM,
      signal = signalAt(nowMs),
      pointCount = pointCount,
      longestGapMs = longestGapAt(nowMs),
    )
  }

  fun checkpoint(nowMs: Long) =
    Checkpoint(distanceM, movingAt(nowMs), pointCount, longestGapAt(nowMs))

  private fun beginSegment(nowMs: Long) {
    status = RunStatus.RECORDING
    movingSinceMs = nowMs
    lastPointInSegmentMs = null
    filter.resetAnchor()
  }

  private fun movingAt(nowMs: Long): Long =
    if (status == RunStatus.RECORDING) movingBeforeMs + nowMs - movingSinceMs else movingBeforeMs

  private fun longestGapAt(nowMs: Long): Long {
    val last = lastPointInSegmentMs
    if (status != RunStatus.RECORDING || last == null) return longestGapMs
    return maxOf(longestGapMs, nowMs - last)
  }

  private fun signalAt(nowMs: Long): GpsSignal {
    val last = lastSeen ?: return GpsSignal.SEARCHING
    return when {
      nowMs - last.elapsedMs >= LOST_AFTER_MS -> GpsSignal.LOST
      last.accuracyM > MAX_ACCURACY_M -> GpsSignal.WEAK
      else -> GpsSignal.GOOD
    }
  }

  private companion object {
    const val LOST_AFTER_MS = 10_000
  }
}
