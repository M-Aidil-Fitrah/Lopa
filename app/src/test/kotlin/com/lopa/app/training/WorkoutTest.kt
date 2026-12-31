package com.lopa.app.training

import com.lopa.app.data.LapKind.COOL_DOWN
import com.lopa.app.data.LapKind.REPEAT
import com.lopa.app.data.LapKind.REST
import com.lopa.app.data.LapKind.WARM_UP
import com.lopa.app.data.Split
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WorkoutTest {

  private val design = Intervals(1_000, 6, 400, 290, 90, 1_000)

  @Test
  fun theUsualIntervalsMatchTheDesign() {
    assertEquals(design, Intervals())
    assertEquals(4_400, design.distanceM)
    assertEquals(31, design.estimateMinutes)
    assertEquals(116_000, design.repeatMs)
  }

  /** There is a rest between repeats, and none before the cool-down. */
  @Test
  fun partsComeInOrder() {
    val kinds = design.copy(repeats = 2).parts.map { it.kind }
    assertEquals(listOf(WARM_UP, REPEAT, REST, REPEAT, COOL_DOWN), kinds)
    assertEquals(listOf(1, 2), design.copy(repeats = 2).parts.filter { it.kind == REPEAT }.map { it.repeat })
  }

  @Test
  fun partsSetToNothingAreLeftOut() {
    val bare = Intervals(warmUpM = 0, repeats = 2, repeatM = 200, restSec = 0, coolDownM = 0)
    assertEquals(listOf(REPEAT, REPEAT), bare.parts.map { it.kind })
  }

  @Test
  fun aWorkoutSurvivesBeingStored() {
    listOf(design, Chase(300, 5_000), StepGoal(4_000)).forEach {
      assertEquals(it, workoutOf(it.toJson()))
    }
    assertNull(workoutOf(null))
    assertNull(workoutOf("""{"type":"swim","laps":3}"""))
  }

  @Test
  fun kiloRunsEvenlyAndStopsAtTheFinish() {
    val chase = Chase(300, 5_000)
    assertEquals(2_323.3, chase.kiloM(697_000), 0.1)
    assertEquals(5_000.0, chase.kiloM(1_600_000), 0.0)
  }

  /** After 2,31 km in 11:37 Kilo, who runs 5:00, is 13 m ahead. */
  @Test
  fun theGapIsPositiveWhileKiloIsAhead() {
    val chase = Chase(300, 5_000)
    assertEquals(13, chase.gapM(2_310.0, 697_000))
    assertEquals(-20, chase.gapM(1_020.0, 300_000))
  }

  @Test
  fun catchingUpTakesThisPaceForTheRest() {
    val chase = Chase(300, 5_000)
    assertEquals(299, chase.catchUpPace(2_310.0, 697_000))
    assertEquals(280, chase.catchUpPace(4_000.0, 1_220_000))
    assertNull("too late", chase.catchUpPace(4_900.0, 1_510_000))
    assertNull("already there", chase.catchUpPace(5_000.0, 1_490_000))
  }

  @Test
  fun theForecastGoesOnAsBefore() {
    assertEquals(1_508_658L, Chase(300, 5_000).forecastMs(2_310.0, 697_000))
    assertNull(Chase(300, 5_000).forecastMs(20.0, 10_000))
  }

  @Test
  fun theFinishTimeIsTheSumOfTheSplits() {
    val chase = Chase(300, 3_000)
    val splits = listOf(Split(1, 300_000), Split(2, 299_000), Split(3, 295_000), Split(4, 400_000))
    assertNull(chase.finishMs(splits.take(2)))
    assertEquals(894_000L, chase.finishMs(splits))
  }
}
