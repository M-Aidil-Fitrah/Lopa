package com.lopa.app.record

import com.lopa.app.data.ActivityType
import com.lopa.app.data.Checkpoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RunTrackerTest {

  private val tracker = RunTracker(ActivityType.RUN)

  @Test
  fun movingTimeExcludesPause() {
    tracker.start(0)
    tracker.pause(60_000)
    assertEquals(60_000, tracker.state(75_000).movingMs)
    tracker.resume(90_000)
    assertEquals(90_000, tracker.state(120_000).movingMs)
  }

  @Test
  fun statusFollowsTheCommands() {
    assertEquals(RunStatus.IDLE, tracker.state(0).status)
    tracker.start(0)
    assertEquals(RunStatus.RECORDING, tracker.state(1_000).status)
    tracker.pause(2_000)
    assertEquals(RunStatus.PAUSED, tracker.state(3_000).status)
    tracker.resume(4_000)
    assertEquals(RunStatus.RECORDING, tracker.state(5_000).status)
  }

  @Test
  fun distanceWhilePausedIsIgnored() {
    tracker.start(0)
    assertTrue(tracker.onPoint(point(0.0, second = 1)))
    assertTrue(tracker.onPoint(point(30.0, second = 11)))
    tracker.pause(12_000)
    assertFalse(tracker.onPoint(point(230.0, second = 60)))
    tracker.resume(61_000)
    tracker.onPoint(point(230.0, second = 62))
    tracker.onPoint(point(240.0, second = 65))

    assertEquals(40.0, tracker.state(66_000).distanceM, 0.1)
  }

  @Test
  fun pointFromBeforeResumingIsIgnored() {
    tracker.start(0)
    tracker.pause(10_000)
    tracker.resume(20_000)
    assertFalse(tracker.onPoint(point(0.0, second = 15)))
    assertEquals(0, tracker.state(21_000).pointCount)
  }

  @Test
  fun resumeFromCheckpoint() {
    val restored = RunTracker(ActivityType.RUN, Checkpoint(4630.0, 1_500_000, 1_400, 3_000))
    restored.start(5_000)

    val state = restored.state(15_000)
    assertEquals(1_510_000, state.movingMs)
    assertEquals(4630.0, state.distanceM, 0.0)
    assertEquals(1_400, state.pointCount)
    assertEquals(3_000, state.longestGapMs)
  }

  @Test
  fun doubleStartIsIgnored() {
    tracker.start(0)
    tracker.start(30_000)
    assertEquals(60_000, tracker.state(60_000).movingMs)
  }

  @Test
  fun pausingTwiceKeepsTheFirstPause() {
    tracker.start(0)
    tracker.pause(10_000)
    tracker.pause(50_000)
    assertEquals(10_000, tracker.state(60_000).movingMs)
  }

  @Test
  fun signalStates() {
    tracker.start(0)
    assertEquals(GpsSignal.SEARCHING, tracker.state(20_000).signal)
    assertNull(tracker.state(20_000).accuracyM)
    tracker.onPoint(point(0.0, second = 20, accuracy = 4f))
    assertEquals(GpsSignal.GOOD, tracker.state(21_000).signal)
    assertEquals(4f, tracker.state(21_000).accuracyM)
    tracker.onPoint(point(0.0, second = 22, accuracy = 38f))
    assertEquals(GpsSignal.WEAK, tracker.state(23_000).signal)
    assertEquals(GpsSignal.LOST, tracker.state(32_000).signal)
  }

  @Test
  fun longestGapCountsOnlyRecording() {
    tracker.start(0)
    for (second in 1..10) tracker.onPoint(point(0.0, second))
    for (second in 17..20) tracker.onPoint(point(0.0, second))
    tracker.pause(20_000)
    tracker.resume(80_000)
    for (second in 81..85) tracker.onPoint(point(0.0, second))

    assertEquals(7_000, tracker.state(85_000).longestGapMs)
  }

  @Test
  fun gapStillGoingOnIsCounted() {
    tracker.start(0)
    tracker.onPoint(point(0.0, second = 1))
    assertEquals(29_000, tracker.state(30_000).longestGapMs)
    tracker.pause(40_000)
    assertEquals(39_000, tracker.checkpoint(90_000).longestGapMs)
  }

  @Test
  fun averagePaceUsesMovingTime() {
    val restored = RunTracker(ActivityType.RUN, Checkpoint(3460.0, 1_136_000, 0, 0))
    assertEquals(328, restored.state(0).avgPaceSecPerKm)
    assertNull(tracker.state(0).avgPaceSecPerKm)
  }

  @Test
  fun stepsAreKeptByTheMinuteOfMoving() {
    val walk = RunTracker(ActivityType.WALK, Checkpoint(80.0, 61_000, 0, 0, rhythm = listOf(111, 2)))
    walk.start(1_000_000)
    walk.onStep(1_001_000)
    walk.pause(1_010_000)
    walk.onStep(1_015_000)
    walk.resume(2_000_000)
    walk.onStep(2_050_000)
    walk.onStep(2_170_000)
    assertEquals(listOf(111, 3, 1, 0, 1), walk.checkpoint(2_171_000).rhythm)
  }
}
