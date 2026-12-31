package com.lopa.app.record

import com.lopa.app.data.ActivityType
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Seen on a POCO X7 Pro during a slow walk in a yard: GPS says it knows the place within 2 m, but
 * stays on one spot at 0 m/s for more than a minute while the steps go on.
 */
class FrozenGpsTest {
  private var tracker = RunTracker(ActivityType.WALK).apply { start(0) }
  private var second = 0
  private var northM = 0.0

  @Test
  fun aWalkGoesOnWhileGpsIsFrozen() {
    walk(seconds = 10)
    val before = now().distanceM
    frozen(seconds = 70)
    assertEquals(before + 70 * .7, now().distanceM, 5.0)
  }

  @Test
  fun theFirstMetresShowSoon() {
    frozen(seconds = 15)
    assertTrue("only ${now().distanceM} m", now().distanceM >= 10)
  }

  /** The stretch in between is only counted once when GPS wakes up further on. */
  @Test
  fun gpsThatCatchesUpDoesNotCountTheStepsAgain() {
    walk(seconds = 30)
    frozen(seconds = 30)
    northM += 21
    walk(seconds = 30)
    assertEquals(21.0 + 21 + 21, now().distanceM, 8.0)
  }

  @Test
  fun aWalkWithGoodGpsIsMeasuredByGps() {
    // Short steps: 0.5 m each, while 0.7 m is the usual guess.
    repeat(600) { move(meters = 1.0, steps = 2) }
    assertEquals(600.0, now().distanceM, 5.0)
  }

  @Test
  fun goodGpsThatWobblesIsNotMixedWithSteps() {
    val random = Random(5)
    val filter = PointFilter()
    var byGps = 0.0
    repeat(600) {
      second++
      northM += 1.2
      val p = point(northM + random.nextDouble(-1.5, 1.5), second, accuracy = 3f, speed = 1.2f)
      byGps += filter.add(p)
      tracker.onPoint(p)
      repeat(2) { tracker.onStep(second * 1000L) }
    }
    assertEquals(byGps, now().distanceM, byGps * .01)
  }

  /** Steps at a red light may not make a run longer, or its pace and records faster. */
  @Test
  fun joggingOnTheSpotAddsNothingToARun() {
    tracker = RunTracker(ActivityType.RUN).apply { start(0) }
    repeat(60) { move(meters = 3.0, steps = 3) }
    val before = now().distanceM
    repeat(40) { move(meters = 0.0, steps = 3) }
    assertEquals(before, now().distanceM, 4.0)
  }

  @Test
  fun stepsOnTheSpotDoNotShortenTheLearnedStride() {
    tracker = RunTracker(ActivityType.RUN).apply { start(0) }
    repeat(100) { move(meters = 3.0, steps = 2) }
    repeat(60) { move(meters = 0.0, steps = 3) }
    repeat(10) { move(meters = 3.0, steps = 2) }
    val before = now().distanceM
    repeat(60) {
      second++
      repeat(2) { tracker.onStep(second * 1000L) }
    }
    assertEquals(before + 180, now().distanceM, 10.0)
  }

  private fun now() = tracker.state(second * 1000L)

  private fun walk(seconds: Int) = repeat(seconds) { move(meters = .7, steps = 1) }

  private fun frozen(seconds: Int) = repeat(seconds) { move(meters = 0.0, steps = 1) }

  private fun move(meters: Double, steps: Int) {
    second++
    northM += meters
    val speed = if (meters < .8) 0f else meters.toFloat()
    tracker.onPoint(point(northM, second, accuracy = 1.9f, speed = speed))
    repeat(steps) { tracker.onStep(second * 1000L) }
    tracker.pauseIfStill(second * 1000L)
  }
}
