package com.lopa.app.route

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutePlanTest {
  private val a = at(0, 0, 0)
  private val b = at(0, 1_000, 0)
  private val c = at(0, 1_000, 500)

  @Test
  fun aStraightPlanGoesFromStopToStop() {
    val plan = RoutePlan(listOf(a, b, c), onRoads = false)
    assertEquals(listOf(a, b, c), plan.route)
    assertEquals(1_500.0, plan.distanceM, 5.0)
    assertEquals(emptyList<Leg>(), plan.unknown)
  }

  @Test
  fun aLoopGoesBackToTheStart() {
    val plan = RoutePlan(listOf(a, b, c), onRoads = false, loop = true)
    assertEquals(listOf(a, b, c, a), plan.route)
  }

  @Test
  fun oneStopIsNoLoopYet() {
    val plan = RoutePlan(listOf(a), loop = true)
    assertEquals(emptyList<Leg>(), plan.legs)
    assertEquals(0.0, plan.distanceM, 0.0)
  }

  @Test
  fun legsAreStraightUntilTheirRoadIsKnown() {
    val plan = RoutePlan(listOf(a, b, c))
    assertEquals(listOf(Leg(a, b), Leg(b, c)), plan.unknown)
    val detour = listOf(a, at(0, 500, 300), b)
    val known = plan.with(Leg(a, b), detour)
    assertEquals(listOf(Leg(b, c)), known.unknown)
    assertEquals(detour + c, known.route)
    assertFalse(known.isPartlyStraight)
  }

  @Test
  fun aLegWithoutARoadStaysStraightAndIsNotAskedAgain() {
    val plan = RoutePlan(listOf(a, b)).with(Leg(a, b), null)
    assertEquals(emptyList<Leg>(), plan.unknown)
    assertEquals(listOf(a, b), plan.route)
    assertTrue(plan.isPartlyStraight)
    assertFalse(plan.copy(onRoads = false).isPartlyStraight)
  }

  @Test
  fun undoTakesTheLastStop() {
    val plan = RoutePlan(listOf(a, b, c)).undo()
    assertEquals(listOf(a, b), plan.stops)
    assertEquals(emptyList<RoutePoint>(), plan.undo().undo().undo().stops)
  }

  @Test
  fun aMeasuredStraightFitsAnInterval() {
    assertEquals(400, intervalLength(402.6))
    assertEquals(50, intervalLength(12.0))
    assertEquals(5_000, intervalLength(8_000.0))
  }

  @Test
  fun aRoadThatWasNotFoundCanBeAskedForAgain() {
    val detour = listOf(b, at(0, 1_200, 200), c)
    val plan = RoutePlan(listOf(a, b, c)).with(Leg(a, b), null).with(Leg(b, c), detour)
    assertEquals(listOf(Leg(a, b)), plan.retry().unknown)
  }

  @Test
  fun aSnappedStopTakesThePlaceOfTheTappedOne() {
    val onRoad = at(0, 1_000, 480)
    val plan = RoutePlan(listOf(a, b, c)).move(c, onRoad)
    assertEquals(listOf(a, b, onRoad), plan.stops)
    // Undone meanwhile.
    assertEquals(listOf(a, b), RoutePlan(listOf(a, b)).move(c, onRoad).stops)
  }

  @Test
  fun aPlanSurvivesAsText() {
    val plan = RoutePlan(listOf(a, b, c), loop = true).with(Leg(a, b), null)
    val back = routePlanOf(plan.toJson())!!
    assertEquals(3, back.stops.size)
    assertTrue(back.loop && back.onRoads && back.isPartlyStraight)
    assertEquals(emptyList<RoutePoint>(), routePlanOf(RoutePlan().toJson())!!.stops)
    assertEquals(null, routePlanOf("bukan json"))
  }
}
