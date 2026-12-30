package com.lopa.app.route

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HeadingTest {
  private fun path(vararg spots: Pair<Double, Double>) =
    spots.map { (lat, lon) -> RoutePoint(0, lat, lon) }

  @Test
  fun pointsWhereTheRunnerGoes() {
    assertEquals(0f, headingOf(path(-6.2000 to 106.8, -6.1998 to 106.8))!!, .5f)
    assertEquals(90f, headingOf(path(-6.2 to 106.8000, -6.2 to 106.8002))!!, .5f)
    assertEquals(180f, headingOf(path(-6.1998 to 106.8, -6.2000 to 106.8))!!, .5f)
    assertEquals(270f, headingOf(path(-6.2 to 106.8002, -6.2 to 106.8000))!!, .5f)
  }

  @Test
  fun standingStillHasNoHeading() {
    assertNull(headingOf(path(-6.2 to 106.8, -6.200001 to 106.8)))
    assertNull(headingOf(path(-6.2 to 106.8)))
    assertNull(headingOf(emptyList()))
  }

  @Test
  fun looksBackFarEnoughToIgnoreWobble() {
    val wobble = path(-6.2010 to 106.8, -6.2002 to 106.8, -6.20001 to 106.80002, -6.2000 to 106.8)
    assertEquals(0f, headingOf(wobble)!!, 1f)
  }
}
