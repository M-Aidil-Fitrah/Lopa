package com.lopa.app.record

import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StepMeterTest {
  private val meter = StepMeter()
  private val random = Random(3)
  private var ms = 0L

  @Test
  fun aWalkWithThePhoneInHand() {
    assertEquals(114.0, walk(seconds = 60, stepsPerSecond = 1.9, swing = 1.2).size.toDouble(), 4.0)
  }

  @Test
  fun aSlowWalkAroundTheHouse() {
    assertEquals(72.0, walk(seconds = 60, stepsPerSecond = 1.2, swing = 1.0).size.toDouble(), 4.0)
  }

  @Test
  fun aRun() {
    assertEquals(174.0, walk(seconds = 60, stepsPerSecond = 2.9, swing = 8.0).size.toDouble(), 5.0)
  }

  @Test
  fun aSensorThatReportsMoreOftenFindsTheSameSteps() {
    val steps = walk(seconds = 60, stepsPerSecond = 1.9, swing = 1.2, everyMs = 10)
    assertEquals(114.0, steps.size.toDouble(), 4.0)
  }

  /** The step sensor of a POCO X7 Pro waits for five to ten steps. */
  @Test
  fun theFirstStepsAreKnownWithinThreeSeconds() {
    assertTrue(walk(seconds = 3, stepsPerSecond = 1.9, swing = 1.2).size >= 4)
  }

  /** Measured on a POCO X7 Pro: a hand that holds still shakes it by 0.2 to 0.5 m/s². */
  @Test
  fun aPhoneHeldStillTakesNoSteps() {
    val steps = (0 until 60_000 / 50).flatMap { read(random.nextDouble(-.8, .8)) }
    assertEquals(emptyList<Long>(), steps)
  }

  @Test
  fun aFewKnocksAreNotSteps() {
    val knocks = listOf(1_000, 1_400, 3_900, 9_000, 9_300)
    val steps = (0 until 12_000 step 50).flatMap { read(if (it in knocks) 6.0 else .0) }
    assertEquals(emptyList<Long>(), steps)
  }

  @Test
  fun everyStepComesOnceAndInOrder() {
    val steps =
      walk(seconds = 20, stepsPerSecond = 1.9, swing = 1.2) +
        walk(seconds = 10, stepsPerSecond = 1.9, swing = 0.0) +
        walk(seconds = 20, stepsPerSecond = 1.9, swing = 1.2)
    assertEquals(steps.sorted().distinct(), steps)
    assertEquals(76.0, steps.size.toDouble(), 5.0)
  }

  /** One hard landing per step, a softer push off in between, and a hand that is never quite still. */
  private fun walk(
    seconds: Int,
    stepsPerSecond: Double,
    swing: Double,
    everyMs: Int = 50,
  ): List<Long> =
    (0 until seconds * 1000 / everyMs).flatMap {
      val turn = 2 * PI * stepsPerSecond * ms / 1000
      read(swing * (sin(turn) + .3 * sin(2 * turn + 1)) + random.nextDouble(-.2, .2), everyMs)
    }

  private fun read(extra: Double, everyMs: Int = 50): List<Long> {
    ms += everyMs
    return meter.add(ms, 1f, 2f, (9.5 + extra).toFloat())
  }
}
