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
    val jitter = (1..60).map { north(random.nextDouble(-3.0, 3.0), it) }
    assertEquals(0.0, add(listOf(north(0.0, 0)) + jitter), 0.0)
  }

  @Test
  fun poorAccuracyIsIgnored() {
    assertEquals(0.0, add(listOf(north(0.0, 0), north(50.0, 10, accuracy = 26f))), 0.0)
  }

  @Test
  fun accuracyAtTheLimitIsUsed() {
    assertEquals(50.0, add(listOf(north(0.0, 0), north(50.0, 10, accuracy = 25f))), 0.1)
  }

  @Test
  fun singleJumpIsIgnored() {
    val run = steadyRun(0..300 step 3).toMutableList()
    run[50] = north(450.0, 50)
    assertEquals(300.0, add(run), 4.0)
  }

  @Test
  fun jumpAfterStandingStillIsIgnored() {
    val standing = (0..60).map { north(0.0, it) }
    assertEquals(0.0, add(standing + north(300.0, 61) + north(0.0, 62)), 0.0)
  }

  @Test
  fun movesAnchorAfterThreeRejects() {
    val relocated = (1..3).map { north(5000.0, it) }
    val onward = (1..30).map { north(5000.0 + 3 * it, 3 + it) }
    assertEquals(90.0, add(listOf(north(0.0, 0)) + relocated + onward), 8.0)
  }

  @Test
  fun gapThenContinue() {
    assertEquals(500.0, add(listOf(north(0.0, 0), north(500.0, 120))), 1.0)
  }

  @Test
  fun olderPointIsIgnored() {
    assertEquals(0.0, add(listOf(north(0.0, 100), north(50.0, 90), north(50.0, 100))), 0.0)
  }

  @Test
  fun resetAnchorDropsPausedDistance() {
    filter.add(north(0.0, 0))
    filter.resetAnchor()
    assertEquals(0.0, filter.add(north(200.0, 60)), 0.0)
    assertEquals(10.0, filter.add(north(210.0, 63)), 0.1)
  }

  private fun add(points: List<GpsPoint>): Double = points.sumOf { filter.add(it) }

  private fun steadyRun(meters: IntProgression): List<GpsPoint> =
    meters.mapIndexed { second, m -> north(m.toDouble(), second) }

  private fun north(meters: Double, second: Int, accuracy: Float = 4f) =
    GpsPoint(
      elapsedMs = second * 1000L,
      wallMs = 1_700_000_000_000 + second * 1000L,
      lat = -6.2 + meters * DEGREES_PER_METER,
      lon = 106.8,
      altM = null,
      accuracyM = accuracy,
      speedMps = null,
    )

  private companion object {
    const val DEGREES_PER_METER = 9.0426357e-6
  }
}
