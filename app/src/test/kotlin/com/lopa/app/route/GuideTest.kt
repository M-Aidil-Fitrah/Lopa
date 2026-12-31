package com.lopa.app.route

import org.junit.Assert.assertEquals
import org.junit.Test

class GuideTest {
  private val guide = Guide(listOf(at(0, 0, 0), at(0, 1_000, 0)))

  @Test
  fun onTheRouteThereIsNothingToSay() {
    assertEquals(List(5) { false }, (0..4).map { guide.see(at(0, it * 10, 12)) })
  }

  @Test
  fun leavingTheRouteIsNoticedAfterAMoment() {
    guide.see(at(0, 100, 0))
    assertEquals(listOf(false, false, true, true), (0..3).map { guide.see(at(0, 100, 60 + it * 5)) })
  }

  @Test
  fun oneWildPointIsNotLeaving() {
    guide.see(at(0, 100, 0))
    assertEquals(false, guide.see(at(0, 100, 90)))
    assertEquals(false, guide.see(at(0, 105, 0)))
    assertEquals(false, guide.see(at(0, 110, 90)))
  }

  @Test
  fun comingBackNeedsToBeClose() {
    guide.see(at(0, 100, 0))
    repeat(3) { guide.see(at(0, 100, 80)) }
    assertEquals(true, guide.see(at(0, 100, 35)))
    assertEquals(false, guide.see(at(0, 100, 20)))
  }

  @Test
  fun theWayToTheStartIsNotOffTheRoute() {
    assertEquals(List(10) { false }, (0..9).map { guide.see(at(0, -500 + it * 10, 0)) })
  }
}
