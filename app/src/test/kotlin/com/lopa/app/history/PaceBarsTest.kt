package com.lopa.app.history

import com.lopa.app.data.Split
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PaceBarsTest {

  @Test
  fun fasterKilometresAreLonger() {
    val bars = paceBars(listOf(Split(1, 340_000), Split(2, 300_000), Split(3, 320_000)), 3_000.0, 960_000)
    assertEquals(listOf(1, 2, 3), bars.map { it.km })
    assertEquals(listOf(340, 300, 320), bars.map { it.paceSecPerKm })
    assertEquals(1f, bars[1].fill, 0.001f)
    assertTrue(bars[2].fill in bars[0].fill..bars[1].fill)
    assertTrue(bars[0].fill > 0.2f)
  }

  @Test
  fun aFewSecondsDoNotLookLikeALot() {
    val bars = paceBars(listOf(Split(1, 320_000), Split(2, 322_000)), 2_000.0, 642_000)
    assertTrue(bars[1].fill > 0.9f)
  }

  @Test
  fun theRestIsMeasuredToo() {
    val rest = paceBars(listOf(Split(1, 340_000)), 1_460.0, 478_000).last()
    assertNull(rest.km)
    assertEquals(460.0, rest.meters, 0.001)
    assertEquals(300, rest.paceSecPerKm)
  }

  @Test
  fun aRestTooShortForAPaceIsLeftOut() {
    assertEquals(1, paceBars(listOf(Split(1, 340_000)), 1_049.0, 355_000).size)
    assertEquals(emptyList<PaceBar>(), paceBars(emptyList(), 4.4, 41_000))
  }

  @Test
  fun shortRunsHaveOneBar() {
    val bar = paceBars(emptyList(), 460.0, 138_000).single()
    assertNull(bar.km)
    assertEquals(1f, bar.fill, 0f)
  }
}
