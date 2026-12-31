package com.lopa.app.share

import com.lopa.app.record.distanceM
import com.lopa.app.route.RoutePoint
import com.lopa.app.route.at
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HideStartTest {
  private val home = at(0, 0, 0)

  private fun List<RoutePoint>.closestToHome() = minOf { distanceM(home.lat, home.lon, it.lat, it.lon) }

  @Test
  fun theFirstTwoHundredMetresAreLeftOut() {
    val hidden = (0..100).map { at(0, it * 10, 0) }.withoutStart()
    assertTrue(hidden.closestToHome() >= 200)
    assertEquals(at(0, 200, 0), hidden.first())
    assertEquals(at(0, 1_000, 0), hidden.last())
  }

  @Test
  fun aRunThatEndsAtHomeDoesNotShowIt() {
    val there = (0..100).map { at(0, it * 10, 0) }
    val hidden = (there + there.reversed()).withoutStart()
    assertTrue(hidden.closestToHome() >= 200)
    assertEquals(at(0, 1_000, 0), hidden.maxBy { it.lat })
  }

  /** Going around the block first leads back to the door. */
  @Test
  fun theWayStartsOutsideTheCircleAroundTheStart() {
    val block = listOf(at(0, 0, 0), at(0, 100, 0), at(0, 100, 100), at(0, 0, 100), at(0, 0, 0))
    val away = (1..50).map { at(0, 0, -it * 10) }
    assertTrue((block + away).withoutStart().closestToHome() >= 200)
  }

  @Test
  fun passingByAgainInTheMiddleIsKept() {
    val lap = (0..40).map { at(0, it * 10, 0) }
    val route = lap + lap.reversed() + lap
    val hidden = route.withoutStart()
    assertEquals(route.size - 20, hidden.size)
  }

  @Test
  fun lapsOnASmallTrackKeepTheirMiddle() {
    val track = (0..160).map { at(0, 60 - (60 * cos(it * PI / 20)).toInt(), (60 * sin(it * PI / 20)).toInt()) }
    val hidden = track.withoutStart()
    assertTrue(hidden.size in 110..118)
    assertEquals(track.subList(track.indexOf(hidden.first()), 60), hidden.take(60 - track.indexOf(hidden.first())))
  }

  @Test
  fun aPauseIsNotADistance() {
    val route = listOf(at(0, 0, 0), at(0, 50, 0), at(1, 500, 0), at(1, 550, 0))
    assertEquals(route.drop(2), route.withoutStart())
  }

  @Test
  fun nothingIsLeftOfAShortWalk() {
    assertEquals(emptyList<RoutePoint>(), (0..19).map { at(0, it * 10, 0) }.withoutStart())
    assertEquals(emptyList<RoutePoint>(), emptyList<RoutePoint>().withoutStart())
  }
}
