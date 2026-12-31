package com.lopa.app.route

import com.lopa.app.record.distanceM
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LineTest {

  @Test
  fun aLineComesBackFromItsText() {
    val route = listOf(at(0, 0, 0), at(0, 120, 35), at(0, 80, -60), at(1, 500, 500), at(1, 510, 500))
    val back = routeOf(route.toText())
    assertEquals(listOf(0, 0, 0, 1, 1), back.map { it.segment })
    route.zip(back).forEach { (a, b) -> assertTrue(distanceM(a.lat, a.lon, b.lat, b.lon) < 1.0) }
  }

  @Test
  fun nothingIsAnEmptyText() {
    assertEquals("", emptyList<RoutePoint>().toText())
    assertEquals(emptyList<RoutePoint>(), routeOf(""))
  }

  @Test
  fun brokenTextGivesNoWrongPlaces() {
    assertEquals(emptyList<RoutePoint>(), routeOf("bukan garis"))
    assertEquals(emptyList<RoutePoint>(), routeOf("~~~~~~~~~~~~~~"))
  }

  @Test
  fun aStraightLineNeedsOnlyItsEnds() {
    val route = (0..100).map { at(0, it * 3, 0) }
    assertEquals(listOf(route.first(), route.last()), route.thin(5.0))
  }

  @Test
  fun cornersAndPausesStay() {
    val route = listOf(at(0, 0, 0), at(0, 50, 1), at(0, 100, 0), at(0, 100, 100), at(1, 100, 104), at(1, 0, 104))
    assertEquals(route - route[1], route.thin(5.0))
  }

  @Test
  fun aThinnedCurveStaysWithinTheTolerance() {
    val circle = (0..720).map { val a = it * Math.PI / 360; at(0, 0, 0, 300 * cos(a), 300 * sin(a)) }
    val thin = circle.thin(5.0)
    assertTrue("${thin.size}", thin.size in 10..40)
    circle.forEach { assertTrue(awayFrom(thin, it) <= 5.1) }
  }

  @Test
  fun theDistanceDoesNotJumpAcrossAPause() {
    val route = listOf(at(0, 0, 0), at(0, 100, 0), at(1, 900, 0), at(1, 900, 50))
    assertEquals(150.0, route.lengthM(), .5)
  }
}
