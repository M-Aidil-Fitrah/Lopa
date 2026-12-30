package com.lopa.app.route

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MapFrameTest {
  private val route =
    listOf(RoutePoint(0, -6.2180, 106.8010), RoutePoint(0, -6.2230, 106.8040), RoutePoint(1, -6.2200, 106.8060))

  @Test
  fun theWholeRouteFitsInsideThePadding() {
    val frame = frameOf(route, 372f, 404f, Padding(top = 100f, side = 30f, bottom = 40f))

    val spots = route.map { frame.place(it.lat, it.lon) }
    assertTrue(spots.all { it.x in 29.9f..342.1f && it.y in 99.9f..364.1f })
    val tall = spots.maxOf { it.y } - spots.minOf { it.y }
    val wide = spots.maxOf { it.x } - spots.minOf { it.x }
    assertTrue("$wide by $tall", tall > 263f || wide > 311f)
  }

  @Test
  fun northIsUpAndEastIsRight() {
    val frame = frameOf(route, 300f, 300f, Padding())
    val (first, second) = route.map { frame.place(it.lat, it.lon) }

    assertTrue(first.y < second.y)
    assertTrue(first.x < second.x)
  }

  @Test
  fun keepsItsShape() {
    // One hundredth of a degree is as far north to south as east to west, right on the equator.
    val square = listOf(RoutePoint(0, -.005, 100.0), RoutePoint(0, .005, 100.01))
    val frame = frameOf(square, 400f, 200f, Padding())
    val (a, b) = square.map { frame.place(it.lat, it.lon) }

    assertEquals(b.x - a.x, a.y - b.y, .1f)
  }

  @Test
  fun aSingleSpotIsNotBlownUp() {
    val spot = listOf(RoutePoint(0, -6.2, 106.8))
    val frame = frameOf(spot, 300f, 200f, Padding(top = 60f, side = 10f, bottom = 20f))
    val at = frame.place(-6.2, 106.8)

    assertEquals(17.0, frame.zoom, 0.0)
    assertEquals(150f, at.x, .1f)
    assertEquals(120f, at.y, .1f)
  }

  @Test
  fun theCentreOfTheMapIsTheMiddleOfThePicture() {
    val frame = frameOf(route, 372f, 404f, Padding(top = 100f, side = 30f, bottom = 40f))
    val at = frame.place(frame.centreLat, frame.centreLon)

    assertEquals(186f, at.x, .01f)
    assertEquals(202f, at.y, .01f)
  }

  @Test
  fun aPauseSplitsTheLine() {
    assertEquals(listOf(2, 1), route.lines().map { it.size })
  }
}
