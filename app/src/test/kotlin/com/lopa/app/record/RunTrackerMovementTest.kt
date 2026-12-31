package com.lopa.app.record

import com.lopa.app.data.ActivityType
import com.lopa.app.data.Checkpoint
import com.lopa.app.data.Split
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Auto-pause, steps and splits working together, one second at a time. */
class RunTrackerMovementTest {

  private var tracker = RunTracker(ActivityType.RUN).apply { start(0) }
  private var second = 0
  private var northM = 0.0

  @Test
  fun standingStillCutsTheWaitFromTheTime() {
    run(seconds = 60)
    stand(seconds = 5)
    assertEquals(RunStatus.RECORDING, now().status)
    stand(seconds = 30)
    assertEquals(RunStatus.AUTO_PAUSED, now().status)
    assertEquals(60_000, now().movingMs)
    assertEquals(180.0, now().distanceM, PART_M)
  }

  @Test
  fun movingAgainContinuesByItself() {
    run(seconds = 60)
    stand(seconds = 40)
    run(seconds = 60)
    assertEquals(RunStatus.RECORDING, now().status)
    assertEquals(119_000, now().movingMs)
    assertEquals(360.0, now().distanceM, 2 * PART_M)
  }

  @Test
  fun driftWhileStandingIsNotDistance() {
    run(seconds = 60)
    stand(seconds = 10)
    val before = now().distanceM
    northM += 20
    stand(seconds = 60)
    run(seconds = 10)
    assertEquals(before + 30, now().distanceM, PART_M)
  }

  @Test
  fun manualPauseStaysPaused() {
    run(seconds = 60)
    stand(seconds = 10)
    tracker.pause(second * 1000L)
    run(seconds = 30)
    assertEquals(RunStatus.PAUSED, now().status)
    assertEquals(60_000, now().movingMs)
  }

  @Test
  fun theWaitIsCountedFromWhenTheRunnerStopped() {
    run(seconds = 60)
    assertEquals(0, now().stoppedMs)
    stand(seconds = 35)
    assertEquals(35_000, now().stoppedMs)
    tracker.pause(second * 1000L)
    stand(seconds = 5)
    assertEquals(40_000, now().stoppedMs)
    tracker.resume(second * 1000L)
    assertEquals(0, now().stoppedMs)
    run(seconds = 5)
    tracker.pause(second * 1000L)
    run(seconds = 7)
    assertEquals(7_000, now().stoppedMs)
  }

  @Test
  fun autoPauseCanBeOverruled() {
    run(seconds = 60)
    stand(seconds = 10)
    tracker.resume(second * 1000L)
    assertEquals(RunStatus.RECORDING, now().status)
    stand(seconds = 3)
    assertEquals(63_000, now().movingMs)
  }

  /** Seen on a POCO X7 Pro indoors: GPS says 0 m/s and nine steps arrive at once, six seconds late. */
  @Test
  fun continuingSurvivesAStepSensorThatWakesUpLate() {
    run(seconds = 60, stepsPerSecond = 2)
    stand(seconds = 10)
    tracker.resume(second * 1000L)
    stand(seconds = 6)
    step(9)
    repeat(10) {
      stand(seconds = 1)
      step(2)
    }
    assertEquals(RunStatus.RECORDING, now().status)
    assertEquals(76_000, now().movingMs)
    assertEquals(120 + 29, now().steps)
  }

  /** Seen on a POCO X7 Pro: a slow walk at 0.4 m/s, while the step sensor stays silent. */
  @Test
  fun slowWalkIsMeasured() {
    repeat(60) {
      second++
      northM += 0.4
      tracker.onPoint(point(northM, second, accuracy = 1.5f, speed = 0.4f))
      tracker.onMotion(Motion(second * 1000L, strength = 1.0))
      tracker.pauseIfStill(second * 1000L)
    }
    assertEquals(RunStatus.RECORDING, now().status)
    assertEquals(60_000, now().movingMs)
    assertEquals(24.0, now().distanceM, 4.1)
  }

  @Test
  fun bodyMovementEndsAnAutoPause() {
    run(seconds = 60)
    stand(seconds = 10)
    repeat(2) {
      second++
      tracker.onMotion(Motion(second * 1000L, strength = 1.0))
    }
    assertEquals(RunStatus.RECORDING, now().status)
  }

  @Test
  fun waitingAtTheStartIsNotCounted() {
    stand(seconds = 30)
    assertEquals(RunStatus.AUTO_PAUSED, now().status)
    assertEquals(0, now().movingMs)
    run(seconds = 60)
    assertEquals(59_000, now().movingMs)
  }

  @Test
  fun stepsMeasureTheWayWithoutGps() {
    run(seconds = 100, stepsPerSecond = 2)
    stepOnly(seconds = 60, stepsPerSecond = 2)
    assertEquals(GpsSignal.LOST, now().signal)
    assertTrue(now().distanceFromSteps)
    assertEquals(480.0, now().distanceM, 8.0)
    assertEquals(320, now().steps)

    run(seconds = 10, stepsPerSecond = 2)
    assertFalse(now().distanceFromSteps)
    assertEquals(510.0, now().distanceM, 8.0)
  }

  @Test
  fun weakGpsAlsoUsesSteps() {
    run(seconds = 100, stepsPerSecond = 2)
    run(seconds = 60, stepsPerSecond = 2, accuracy = 60f)
    assertEquals(GpsSignal.WEAK, now().signal)
    assertEquals(480.0, now().distanceM, 8.0)
  }

  @Test
  fun stepsCountBeforeTheFirstFix() {
    tracker = RunTracker(ActivityType.WALK).apply { start(0) }
    stepOnly(seconds = 50, stepsPerSecond = 2)
    assertEquals(70.0, now().distanceM, 0.1)
    assertEquals(100, now().steps)
  }

  @Test
  fun lostGpsWithoutStepsKeepsTheClockRunning() {
    run(seconds = 60)
    second += 60
    assertFalse(tracker.pauseIfStill(second * 1000L))
    assertEquals(120_000, now().movingMs)
    assertFalse(now().distanceFromSteps)
  }

  @Test
  fun stepsWhilePausedAreIgnored() {
    run(seconds = 10, stepsPerSecond = 2)
    tracker.pause(second * 1000L)
    stepOnly(seconds = 20, stepsPerSecond = 2)
    assertEquals(20, now().steps)
  }

  @Test
  fun splitsFollowTheDistance() {
    run(seconds = 900)
    assertEquals(listOf(1, 2), now().splits.map { it.km })
    assertEquals(333_333.0, now().splits[0].movingMs.toDouble(), 2_000.0)
    assertEquals(3, now().kilometre.km)
    assertEquals(333.0, now().kilometre.paceSecPerKm!!.toDouble(), 3.0)
  }

  @Test
  fun checkpointCarriesStepsAndSplits() {
    val saved = Checkpoint(1500.0, 500_000, 480, 1_000, steps = 1_200, splits = listOf(Split(1, 340_000)))
    tracker = RunTracker(ActivityType.RUN, saved).apply { start(0) }
    assertEquals(2, now().kilometre.km)
    assertEquals(500.0, now().kilometre.meters, 0.001)
    assertEquals(saved, tracker.checkpoint(0))
  }

  @Test
  fun aStepReportedLateDoesNotTurnBackTheTime() {
    val saved = Checkpoint(998.0, 500_000, 0, 0)
    tracker = RunTracker(ActivityType.WALK, saved).apply { start(0) }
    listOf(5_000L, 6_000L, 3_000L).forEach(tracker::onStep)
    second = 6
    assertEquals(506_000, now().splits.single().movingMs)
  }

  private fun now() = tracker.state(second * 1000L)

  private fun run(seconds: Int, stepsPerSecond: Int = 0, accuracy: Float = 4f) =
    repeat(seconds) {
      second++
      northM += 3
      tracker.onPoint(point(northM, second, accuracy, speed = 3f))
      step(stepsPerSecond)
      tracker.pauseIfStill(second * 1000L)
    }

  private fun stand(seconds: Int) =
    repeat(seconds) {
      second++
      tracker.onPoint(point(northM, second, speed = 0f))
      tracker.pauseIfStill(second * 1000L)
    }

  private fun stepOnly(seconds: Int, stepsPerSecond: Int) =
    repeat(seconds) {
      second++
      northM += 3
      step(stepsPerSecond)
      tracker.pauseIfStill(second * 1000L)
    }

  private fun step(times: Int) = repeat(times) { tracker.onStep(second * 1000L) }

  private companion object {
    /** One stretch may miss the first second and the last metres below the 4 m minimum. */
    const val PART_M = 6.1
  }
}
