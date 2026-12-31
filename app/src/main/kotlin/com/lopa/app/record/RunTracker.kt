package com.lopa.app.record

import com.lopa.app.data.ActivityType
import com.lopa.app.data.Checkpoint
import com.lopa.app.data.Lap
import com.lopa.app.data.LapKind
import com.lopa.app.data.Split
import com.lopa.app.format.paceSecPerKm
import com.lopa.app.training.CurrentLap
import com.lopa.app.training.LapTracker
import com.lopa.app.training.Workout
import com.lopa.app.training.parts

enum class RunStatus {
  IDLE,
  RECORDING,
  AUTO_PAUSED,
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
  /** How long the runner has been standing or paused. */
  val stoppedMs: Long = 0,
  val avgPaceSecPerKm: Int? = null,
  val accuracyM: Float? = null,
  val signal: GpsSignal = GpsSignal.SEARCHING,
  val pointCount: Int = 0,
  val longestGapMs: Long = 0,
  val steps: Int = 0,
  val splits: List<Split> = emptyList(),
  val kilometre: CurrentKilometre = CurrentKilometre(),
  val distanceFromSteps: Boolean = false,
  /** What was planned, or null for a plain run or walk. */
  val workout: Workout? = null,
  /** Finished laps, and the one that goes on. */
  val laps: List<Lap> = emptyList(),
  val lap: CurrentLap = CurrentLap(),
  val climb: Climb = Climb(),
)

/**
 * Counts time, distance, steps and splits for one recording. All times are milliseconds since boot,
 * which keep running evenly when the clock of the phone changes.
 */
class RunTracker(
  private val activity: ActivityType,
  resumeFrom: Checkpoint? = null,
  private val workout: Workout? = null,
) {
  private val filter = PointFilter()
  private val movement = MovementDetector()
  private val stride = Stride(activity)
  private val splits = SplitTracker(resumeFrom?.splits.orEmpty())
  private val laps = LapTracker(workout.parts, resumeFrom?.laps.orEmpty())
  private val climb = ClimbMeter()
  private val rhythm = RhythmMeter(resumeFrom?.rhythm.orEmpty())
  private var distanceM = resumeFrom?.distanceM ?: 0.0
  private var pointCount = resumeFrom?.pointCount ?: 0
  private var longestGapMs = resumeFrom?.longestGapMs ?: 0
  private var steps = resumeFrom?.steps ?: 0
  private var stepsSinceGoodPoint = 0
  private var stepsSinceMovedOn = 0
  private var lastAddedMs = 0L
  private var movingBeforeMs = resumeFrom?.movingMs ?: 0
  private var movingSinceMs = 0L
  private var stoppedAtMs: Long? = null
  private var lastPointInSegmentMs: Long? = null
  private var lastSeen: GpsPoint? = null

  var status = RunStatus.IDLE
    private set

  fun start(nowMs: Long) {
    if (status == RunStatus.IDLE) beginSegment(nowMs)
  }

  fun pause(nowMs: Long) {
    if (status == RunStatus.RECORDING) endSegment(nowMs, nowMs)
    if (status != RunStatus.IDLE) status = RunStatus.PAUSED
  }

  fun resume(nowMs: Long) {
    if (status == RunStatus.PAUSED || status == RunStatus.AUTO_PAUSED) beginSegment(nowMs)
  }

  /** Pauses when the runner has stood still for a while. Returns whether it just did. */
  fun pauseIfStill(nowMs: Long): Boolean {
    if (status != RunStatus.RECORDING) return false
    if (laps.current(distanceM, movingAt(nowMs)).part?.kind == LapKind.REST) {
      // Standing still is what a rest is for, and does not count against the runner after it.
      movement.reset(nowMs)
      return false
    }
    val stoppedMs = movement.stillSince(nowMs) ?: return false
    endSegment(nowMs, maxOf(stoppedMs, movingSinceMs))
    status = RunStatus.AUTO_PAUSED
    movement.reset(nowMs)
    return true
  }

  /** Ends the lap here. */
  fun markLap(nowMs: Long) {
    if (status == RunStatus.RECORDING) laps.mark(distanceM, movingAt(nowMs))
  }

  /** Returns whether the point belongs to the recording. */
  fun onPoint(p: GpsPoint): Boolean {
    val previous = lastSeen
    lastSeen = p
    movement.onPoint(p)
    if (status == RunStatus.AUTO_PAUSED) resumeIfMoving(previous)
    if (status != RunStatus.RECORDING || p.elapsedMs < movingSinceMs) return false

    longestGapMs = longestGapAt(p.elapsedMs)
    lastPointInSegmentMs = p.elapsedMs
    pointCount++
    if (p.accuracyM <= MAX_ACCURACY_M) {
      stepsSinceGoodPoint = 0
      p.altM?.let { climb.add(p.elapsedMs, it) }
    }
    val wasBridging = filter.isBridging
    val before = filter.movedOnAtMs
    val meters = filter.add(p)
    if (filter.movedOnAtMs != before) {
      val steady = before != null && p.elapsedMs - before <= STEADY_MS
      if (steady && !wasBridging) stride.learn(meters, stepsSinceMovedOn)
      stepsSinceMovedOn = 0
    }
    addDistance(meters, p.elapsedMs)
    return true
  }

  fun onStep(elapsedMs: Long) {
    movement.onStep(elapsedMs)
    if (status == RunStatus.AUTO_PAUSED) resumeIfMoving(lastSeen)
    if (status != RunStatus.RECORDING || elapsedMs < movingSinceMs) return

    steps++
    rhythm.step(movingAt(elapsedMs))
    stepsSinceGoodPoint++
    stepsSinceMovedOn++
    val uncounted =
      when {
        signalAt(elapsedMs) != GpsSignal.GOOD -> stepsSinceGoodPoint
        gpsIsFrozen(elapsedMs) -> stepsSinceMovedOn
        else -> return
      }
    val meters = uncounted * stride.meters
    stepsSinceGoodPoint = 0
    stepsSinceMovedOn = 0
    filter.bridge(meters)
    addDistance(meters, elapsedMs)
  }

  fun onMotion(motion: Motion) {
    movement.onMotion(motion)
    if (status == RunStatus.AUTO_PAUSED) resumeIfMoving(lastSeen)
  }

  fun state(nowMs: Long): RunState {
    val movingMs = movingAt(nowMs)
    laps.tick(distanceM, movingMs)
    val signal = signalAt(nowMs)
    return RunState(
      status = status,
      activity = activity,
      distanceM = distanceM,
      movingMs = movingMs,
      stoppedMs = stoppedAtMs?.let { nowMs - it } ?: 0,
      avgPaceSecPerKm = paceSecPerKm(distanceM, movingMs),
      accuracyM = lastSeen?.accuracyM,
      signal = signal,
      pointCount = pointCount,
      longestGapMs = longestGapAt(nowMs),
      steps = steps,
      splits = splits.splits,
      kilometre = splits.current(distanceM, movingMs),
      distanceFromSteps = signal != GpsSignal.GOOD && filter.isBridging,
      workout = workout,
      laps = laps.laps,
      lap = laps.current(distanceM, movingMs),
      climb = climb.climb,
    )
  }

  fun checkpoint(nowMs: Long) =
    Checkpoint(
      distanceM,
      movingAt(nowMs),
      pointCount,
      longestGapAt(nowMs),
      steps,
      splits.splits,
      laps.laps,
      rhythm.minutes,
    )

  fun movingAt(nowMs: Long): Long =
    if (status == RunStatus.RECORDING) movingBeforeMs + nowMs - movingSinceMs else movingBeforeMs

  private fun beginSegment(nowMs: Long, moving: Boolean = false) {
    status = RunStatus.RECORDING
    movingSinceMs = nowMs
    stoppedAtMs = null
    lastPointInSegmentMs = null
    stepsSinceGoodPoint = 0
    stepsSinceMovedOn = 0
    filter.resetAnchor()
    movement.reset(nowMs, moving)
  }

  private fun endSegment(nowMs: Long, stoppedAtMs: Long) {
    longestGapMs = longestGapAt(nowMs)
    movingBeforeMs = movingAt(stoppedAtMs)
    this.stoppedAtMs = stoppedAtMs
    splits.update(distanceM, movingBeforeMs, steps)
  }

  /** Continues from the first sign of moving, measuring from where the runner was then. */
  private fun resumeIfMoving(before: GpsPoint?) {
    val sinceMs = movement.movingAgainSince() ?: return
    beginSegment(sinceMs, moving = true)
    if (before != null && before.elapsedMs >= sinceMs) filter.add(before)
  }

  private fun addDistance(meters: Double, atMs: Long) {
    if (meters <= 0) return
    distanceM += meters
    // Steps may be reported a few seconds late.
    lastAddedMs = maxOf(lastAddedMs, atMs)
    splits.update(distanceM, movingAt(lastAddedMs), steps)
    laps.update(distanceM, movingAt(lastAddedMs))
  }

  /**
   * On a slow walk some phones keep reporting the same spot with a good accuracy. Runners are left
   * out: their GPS does not freeze, and jogging on the spot should not make a run longer.
   */
  private fun gpsIsFrozen(nowMs: Long): Boolean {
    val movedOnAtMs = filter.movedOnAtMs
    if (activity != ActivityType.WALK || movedOnAtMs == null) return false
    val walkedM = filter.bridgedM + stepsSinceMovedOn * stride.meters
    return nowMs - movedOnAtMs >= FROZEN_AFTER_MS && filter.reachM < walkedM / 2
  }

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
    const val FROZEN_AFTER_MS = 6_000

    /** Stretches that take longer than this have a rest in them and say nothing about the stride. */
    const val STEADY_MS = 10_000
  }
}
