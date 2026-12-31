package com.lopa.app.progress

import com.lopa.app.data.RaceDistance
import com.lopa.app.data.RaceDistance.FIVE_KM
import com.lopa.app.data.RaceDistance.HALF_MARATHON
import com.lopa.app.data.RaceDistance.ONE_KM
import com.lopa.app.data.RaceDistance.TEN_KM
import com.lopa.app.data.Split
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BestEffortsTest {

  @Test
  fun anEvenRunHasTheSamePaceEverywhere() {
    val best = bestOf { run(10_020.0, 3_006) }
    assertSeconds(300, best[ONE_KM])
    assertSeconds(1_500, best[FIVE_KM])
    assertSeconds(3_000, best[TEN_KM])
    assertNull(best[HALF_MARATHON])
  }

  @Test
  fun aHalfMarathonIsFound() {
    assertSeconds(6_600, bestOf { run(21_110.0, 6_604) }[HALF_MARATHON])
  }

  @Test
  fun theFastestPartIsFoundInTheMiddle() {
    val best = bestOf {
      run(1_460.0, 526)
      run(5_000.0, 1_560)
      run(1_560.0, 562)
    }
    assertSeconds(1_560, best[FIVE_KM])
  }

  @Test
  fun aFastKilometreInsideASlowRunIsFound() {
    val best = bestOf {
      run(2_300.0, 828)
      run(1_000.0, 270)
      run(1_700.0, 612)
    }
    assertSeconds(270, best[ONE_KM])
  }

  /** The detail screen shows both next to each other. */
  @Test
  fun nothingIsSlowerThanTheFastestSplit() {
    val run = TrackedRun().apply {
      run(1_000.0, 330)
      run(1_005.0, 301)
      run(1_020.0, 350)
    }
    val best = bestEfforts(run.points, run.totals).getValue(ONE_KM)
    assertTrue("$best", best <= run.totals.splits.minOf { it.movingMs })
  }

  @Test
  fun aRunThatJustReachesTheDistanceCounts() {
    val run = TrackedRun().apply { run(5_010.0, 1_563) }
    val four = run.totals.splits.take(4)
    val short = run.totals.copy(distanceM = 4_990.0, splits = four)
    val whole = short.copy(distanceM = 5_000.0, splits = four + Split(5, 1_563_000 - four.sumOf { it.movingMs }))
    // The last step is too short to count as moving, so the end is known less exactly.
    assertEquals(1_563_000.0, bestEfforts(run.points, whole).getValue(FIVE_KM).toDouble(), 2_000.0)
    assertNull(bestEfforts(run.points, short)[FIVE_KM])
  }

  @Test
  fun waitingAtACrossingIsNotCounted() {
    val best = bestOf {
      run(2_500.0, 780)
      rest(87)
      run(2_520.0, 786)
    }
    assertSeconds(1_560, best[FIVE_KM])
  }

  @Test
  fun aRunFullOfRestsIsNoRecord() {
    val best = bestOf {
      repeat(6) {
        run(1_000.0, 240)
        rest(90)
      }
    }
    assertNull(best[FIVE_KM])
    assertSeconds(240, best[ONE_KM])
  }

  @Test
  fun aShortLossOfGpsChangesNothing() {
    val best = bestOf {
      run(2_000.0, 600)
      runWithoutGps(100.0, 30)
      run(3_000.0, 900)
    }
    assertSeconds(300, best[ONE_KM])
    assertSeconds(1_500, best[FIVE_KM])
  }

  /** Steps count too little here, so the tracker adds 400 metres at once when GPS is back. */
  @Test
  fun aJumpWhenGpsReturnsIsNoRecord() {
    val best = bestOf {
      run(2_600.0, 780)
      runWithoutGps(800.0, 240, strideM = 2.0)
      run(6_800.0, 2_040)
    }
    assertSeconds(300, best[ONE_KM])
    assertSeconds(3_000, best[TEN_KM])
  }

  @Test
  fun turningBackWithoutGpsIsNoRecord() {
    val best = bestOf {
      run(2_100.0, 630)
      runWithoutGps(800.0, 240, netM = 0.0)
      run(3_000.0, 900)
    }
    assertSeconds(300, best[ONE_KM])
  }

  @Test
  fun distanceThatIsMostlyGuessedIsNoRecord() {
    val best = bestOf {
      run(400.0, 160)
      runWithoutGps(3_000.0, 700)
      run(400.0, 160)
    }
    assertEquals(emptyMap<RaceDistance, Long>(), best)
  }

  @Test
  fun aRideIsNoRun() {
    val best = bestOf {
      run(3_000.0, 1_000)
      run(3_000.0, 300)
      run(1_000.0, 330)
    }
    assertEquals(emptyMap<RaceDistance, Long>(), best)
  }

  @Test
  fun withoutPointsThereIsNothing() {
    assertEquals(emptyMap<RaceDistance, Long>(), bestEfforts(emptyList(), TrackedRun().totals))
    assertEquals(emptyMap<RaceDistance, Long>(), bestOf { run(900.0, 300) })
  }

  private fun bestOf(run: TrackedRun.() -> Unit) = TrackedRun().apply(run).let { bestEfforts(it.points, it.totals) }

  private fun assertSeconds(expected: Int, actual: Long?) = assertEquals(expected * 1000.0, actual!!.toDouble(), 1_000.0)
}
