package com.lopa.app.record

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Test

class PointFilterTest {

  private val filter = PointFilter()

  @Test
  fun straightRun() {
    assertEquals(999.0, add(steadyRun(0..999 step 3)), 4.0)
  }

  @Test
  fun standingStillAddsNothing() {
    val random = Random(7)
    val jitter = (1..60).map { point(random.nextDouble(-3.0, 3.0), it) }
    assertEquals(0.0, add(listOf(point(0.0, 0)) + jitter), 0.0)
  }

  @Test
  fun poorAccuracyIsIgnored() {
    assertEquals(0.0, add(listOf(point(0.0, 0), point(50.0, 10, accuracy = 26f))), 0.0)
  }

  @Test
  fun accuracyAtTheLimitIsUsed() {
    assertEquals(50.0, add(listOf(point(0.0, 0), point(50.0, 10, accuracy = 25f))), 0.1)
  }

  @Test
  fun singleJumpIsIgnored() {
    val run = steadyRun(0..300 step 3).toMutableList()
    run[50] = point(450.0, 50)
    assertEquals(300.0, add(run), 4.0)
  }

  @Test
  fun jumpAfterStandingStillIsIgnored() {
    val standing = (0..60).map { point(0.0, it) }
    assertEquals(0.0, add(standing + point(300.0, 61) + point(0.0, 62)), 0.0)
  }

  @Test
  fun movesAnchorAfterThreeRejects() {
    val relocated = (1..3).map { point(5000.0, it) }
    val onward = (1..30).map { point(5000.0 + 3 * it, 3 + it) }
    assertEquals(90.0, add(listOf(point(0.0, 0)) + relocated + onward), 8.0)
  }

  @Test
  fun gapThenContinue() {
    assertEquals(500.0, add(listOf(point(0.0, 0), point(500.0, 120))), 1.0)
  }

  @Test
  fun olderPointIsIgnored() {
    assertEquals(0.0, add(listOf(point(0.0, 100), point(50.0, 90), point(50.0, 100))), 0.0)
  }

  @Test
  fun resetAnchorDropsPausedDistance() {
    filter.add(point(0.0, 0))
    filter.resetAnchor()
    assertEquals(0.0, filter.add(point(200.0, 60)), 0.0)
    assertEquals(10.0, filter.add(point(210.0, 63)), 0.1)
  }

  private fun add(points: List<GpsPoint>): Double = points.sumOf { filter.add(it) }

  private fun steadyRun(meters: IntProgression): List<GpsPoint> =
    meters.mapIndexed { second, m -> point(m.toDouble(), second) }

  @Test
  fun stepsAreNotCountedAgainWhenGpsReturns() {
    val filter = PointFilter()
    filter.add(point(0.0, second = 0))
    filter.bridge(150.0)
    assertEquals(30.0, filter.add(point(180.0, second = 60)), 0.1)
    assertEquals(6.0, filter.add(point(186.0, second = 62)), 0.1)
  }

  @Test
  fun windingRouteKeepsTheLongerStepDistance() {
    val filter = PointFilter()
    filter.add(point(0.0, second = 0))
    filter.bridge(150.0)
    assertEquals(0.0, filter.add(point(40.0, second = 60)), 0.1)
    assertEquals(6.0, filter.add(point(46.0, second = 62)), 0.1)
  }

  @Test
  fun stepsBeforeTheFirstFixDoNotEatLaterDistance() {
    val filter = PointFilter()
    filter.bridge(150.0)
    filter.add(point(0.0, second = 60))
    assertEquals(6.0, filter.add(point(6.0, second = 62)), 0.1)
  }
}
