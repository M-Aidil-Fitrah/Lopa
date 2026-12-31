package com.lopa.app.training

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WarmUpTest {

  @Test
  fun sixMovesTakeFiveMinutes() {
    assertEquals(6, WarmUpMove.entries.size)
    assertEquals(300_000, WarmUpMove.entries.sumOf { it.ms })
  }

  @Test
  fun theClockGoesThroughTheMoves() {
    val now = warmUpAt(80_000)!!
    assertEquals(1, now.index)
    assertEquals(20_000, now.leftMs)
    assertEquals(.6f, now.share, .001f)
    assertEquals(4, now.minutesLeft)
    assertNull(warmUpAt(300_000))
  }

  @Test
  fun skippingGoesToTheStartOfTheNextMove() {
    assertEquals(100_000L, warmUpAt(80_000)!!.nextAtMs)
    assertTrue(warmUpAt(100_000)!!.index == 2)
  }
}
