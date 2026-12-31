package com.lopa.app.route

import com.lopa.app.data.PointEntity
import com.lopa.app.record.distanceM
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplayTest {

  @Test
  fun timeRunsEvenlyAndThePlaceFollows() {
    // A hundred metres in twenty seconds, then a hundred in eighty.
    val replay = Replay(points(0 to 0, 20 to 100, 100 to 200), 200.0, 100_000)!!
    val half = replay.at(.2f)
    assertEquals(20_000L, half.movingMs)
    assertEquals(100.0, half.distanceM, .5)
    val later = replay.at(.6f)
    assertEquals(150.0, later.distanceM, .5)
    val there = at(0, 150, 0)
    assertTrue(distanceM(later.spot.lat, later.spot.lon, there.lat, there.lon) < 1.0)
  }

  @Test
  fun theEndIsWhatWasRecorded() {
    val replay = Replay(points(0 to 0, 20 to 100, 100 to 200), 207.0, 103_000)!!
    val end = replay.at(1f)
    assertEquals(207.0, end.distanceM, .001)
    assertEquals(103_000L, end.movingMs)
  }

  @Test
  fun theWaySoFarEndsAtTheSpot() {
    val replay = Replay(points(0 to 0, 20 to 100, 100 to 200), 200.0, 100_000)!!
    val moment = replay.at(.6f)
    assertEquals(moment.spot, replay.routeUntil(moment).last())
    assertEquals(3, replay.routeUntil(moment).size)
  }

  @Test
  fun aPauseIsJumpedOver() {
    val points = points(0 to 0, 20 to 100) + points(20 to 500, 40 to 600).map { it.copy(segment = 1) }
    val replay = Replay(points, 200.0, 40_000)!!
    assertEquals(100.0, replay.at(.5f).distanceM, .5)
    assertEquals(150.0, replay.at(.75f).distanceM, .5)
  }

  @Test
  fun withoutARouteThereIsNothingToReplay() {
    assertEquals(null, Replay(emptyList(), 100.0, 1_000))
    assertEquals(null, Replay(points(0 to 0), 100.0, 1_000))
  }

  private fun points(vararg seconds: Pair<Int, Int>) =
    seconds.map { (second, north) ->
      val spot = at(0, north, 0)
      PointEntity(0, "r", 0, second * 1000L, 0, spot.lat, spot.lon, null, 4f, null)
    }
}
