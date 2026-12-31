package com.lopa.app.ui.progress

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SmoothTest {
  @Test
  fun aStraightLineStaysStraight() {
    assertEquals(listOf(2f, 2f, 2f), slopes(floatArrayOf(0f, 1f, 3f), floatArrayOf(0f, 2f, 6f)).toList())
  }

  @Test
  fun theLineIsFlatAtATopAndAtABottom() {
    val slopes = slopes(floatArrayOf(0f, 1f, 2f, 3f), floatArrayOf(5f, 1f, 4f, 0f))

    assertEquals(0f, slopes[1], 0f)
    assertEquals(0f, slopes[2], 0f)
  }

  @Test
  fun theLineNeverGoesPastItsPoints() {
    val x = floatArrayOf(0f, 1f, 2f, 6f, 7f)
    val y = floatArrayOf(0f, .1f, 9f, 9.2f, 30f)
    val slopes = slopes(x, y)

    for (i in 0 until x.lastIndex) {
      val third = (x[i + 1] - x[i]) / 3
      val low = minOf(y[i], y[i + 1]) - .001f
      val high = maxOf(y[i], y[i + 1]) + .001f
      assertTrue("$i", y[i] + slopes[i] * third in low..high)
      assertTrue("$i", y[i + 1] - slopes[i + 1] * third in low..high)
    }
  }
}
