package com.lopa.app.imports

import com.lopa.app.data.ActivityType
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MeasureTest {

  private fun point(second: Int, northM: Double, segment: Int = 0, distanceM: Double? = null, cadence: Int? = null) =
    ForeignPoint(segment, START_MS + second * 1_000L, north(northM), 106.8, 10.0, distanceM, cadence)

  private fun measured(points: List<ForeignPoint>, sport: Sport? = Sport.RUN) = measure(ForeignRun(null, sport, points))!!

  @Test
  fun distanceTimeAndKilometres() {
    val run = measured((0..900).map { point(it, it * 2.5) })
    assertEquals(ActivityType.RUN, run.activity)
    assertEquals(START_MS, run.startedAtMs)
    assertEquals(START_MS + 900_000, run.endedAtMs)
    assertEquals(2_250.0, run.totals.distanceM, 5.0)
    assertEquals(900_000, run.totals.movingMs)
    assertEquals(listOf(1, 2), run.totals.splits.map { it.km })
    run.totals.splits.forEach { assertEquals(400_000.0, it.movingMs.toDouble(), 2_000.0) }
    assertEquals(901, run.totals.pointCount)
    assertEquals(901, run.points.size)
    assertEquals(1_000, run.totals.longestGapMs)
    assertEquals(900_000, run.points.last().movingMs)
    assertEquals(0, run.totals.steps)
  }

  /** What the watch measured is better than what can be measured again from its points. */
  @Test
  fun theDistanceOfTheWatchCounts() {
    val run = measured((0..600).map { point(it, it * 2.5, distanceM = it * 2.6) })
    assertEquals(1_560.0, run.totals.distanceM, .1)
    val holes = measured((0..600).map { point(it, it * 2.5, distanceM = if (it % 3 == 1) null else it * 2.6) })
    assertEquals(1_560.0, holes.totals.distanceM, .1)
  }

  /** Strava leaves out the pauses of a watch, so all that is seen is somebody who stays in one spot. */
  @Test
  fun standingStillDoesNotCount() {
    val sway = Random(1)
    val points =
      (0..300).map { point(it, it * 2.5) } +
        (301..420).map { point(it, 750 + sway.nextDouble(-1.5, 1.5)) } +
        (421..720).map { point(it, 750 + (it - 420) * 2.5) }
    val run = measured(points)
    assertEquals(600_000.0, run.totals.movingMs.toDouble(), 6_000.0)
    assertEquals(1_500.0, run.totals.distanceM, 10.0)
    assertEquals(2, run.points.map { it.segment }.distinct().size)
    assertTrue(run.points.size < 650)
  }

  @Test
  fun aPauseWithoutPointsDoesNotCount() {
    val points = (0..100).map { point(it, it * 2.5) } + (400..500).map { point(it, 250 + (it - 400) * 2.5) }
    val run = measured(points)
    assertEquals(200_000, run.totals.movingMs)
    assertEquals(500.0, run.totals.distanceM, 5.0)
    assertEquals(1_000, run.totals.longestGapMs)
  }

  /** The way that was covered while the watch was paused, such as by car. */
  @Test
  fun whatHappensInAPauseDoesNotCount() {
    val points =
      (0..100).map { point(it, it * 2.5, distanceM = it * 2.5) } +
        (200..300).map { point(it, 5_000 + (it - 200) * 2.5, segment = 1, distanceM = 250 + (it - 200) * 2.5) }
    val run = measured(points)
    assertEquals(200_000, run.totals.movingMs)
    assertEquals(500.0, run.totals.distanceM, .1)
  }

  /** Some watches only write a point when something changes. */
  @Test
  fun fewPointsAreEnough() {
    val run = measured((0..900 step 15).map { point(it, it * 2.5) })
    assertEquals(900_000, run.totals.movingMs)
    assertEquals(2_250.0, run.totals.distanceM, 5.0)
    assertEquals(15_000, run.totals.longestGapMs)
  }

  @Test
  fun aSlowWalkIsNotStandingStill() {
    val run = measured((0..600).map { point(it, it * .8) }, Sport.WALK)
    assertEquals(ActivityType.WALK, run.activity)
    assertEquals(600_000, run.totals.movingMs)
  }

  @Test
  fun stepsComeFromTheRhythm() {
    // Watches count one leg.
    val run = measured((0..600).map { point(it, it * 2.5, cadence = 85) })
    assertEquals(1_700.0, run.totals.steps.toDouble(), 5.0)
    assertEquals(10, run.totals.rhythm.size)
    run.totals.rhythm.forEach { assertEquals(170.0, it.toDouble(), 2.0) }
    assertEquals(1_133.0, run.totals.splits.single().steps!!.toDouble(), 10.0)
    assertEquals(1_700.0, measured((0..600).map { point(it, it * 2.5, cadence = 170) }).totals.steps.toDouble(), 5.0)
    assertNull(measured((0..600).map { point(it, it * 2.5) }).totals.splits.single().steps)
  }

  @Test
  fun anUnknownSportIsGuessedFromTheSpeed() {
    assertEquals(ActivityType.WALK, measured((0..600).map { point(it, it * 1.4) }, sport = null).activity)
    assertEquals(ActivityType.RUN, measured((0..600).map { point(it, it * 2.8) }, sport = null).activity)
    val bicycle = ForeignRun(null, null, (0..600).map { point(it, it * 7.0) })
    assertNull(measure(bicycle)!!.activity)
  }

  /** On a treadmill there is a distance, but no way. */
  @Test
  fun aRunWithoutGps() {
    val run =
      measured((0..600).map { ForeignPoint(0, START_MS + it * 1_000L, distanceM = it * 2.5) })
    assertEquals(1_500.0, run.totals.distanceM, .1)
    assertEquals(600_000, run.totals.movingMs)
    assertEquals(0, run.points.size)
    assertEquals(0, run.totals.pointCount)
  }

  @Test
  fun timesThatRunBackAreLeftOut() {
    val points = (0..100).map { point(it, it * 2.5) }
    val run = measured(points.take(50) + points.drop(40))
    assertEquals(100_000, run.totals.movingMs)
    assertEquals(250.0, run.totals.distanceM, 5.0)
  }

  @Test
  fun nothingToMeasure() {
    assertNull(measure(ForeignRun(null, Sport.RUN, emptyList())))
    assertNull(measure(ForeignRun(null, Sport.RUN, listOf(point(0, 0.0)))))
    assertNull(measure(ForeignRun(null, Sport.RUN, (0..60).map { point(it, 0.0) })))
  }
}
