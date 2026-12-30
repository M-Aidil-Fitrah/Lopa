package com.lopa.app.record

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShakeMeterTest {

  private val meter = ShakeMeter()

  @Test
  fun phoneAtRestHasNoStrength() {
    val motion = feed(from = 0) { 0f }
    assertEquals(1, motion.size)
    assertEquals(0.0, motion[0].strength, 0.01)
    assertEquals(1_000, motion[0].elapsedMs)
  }

  @Test
  fun strengthIsHowFarReadingsSwing() {
    val motion = feed(from = 0) { i -> if (i % 2 == 0) 1.5f else -1.5f }
    assertEquals(1.5, motion.single().strength, 0.1)
  }

  @Test
  fun everySecondStandsOnItsOwn() {
    feed(from = 0) { i -> if (i % 2 == 0) 3f else -3f }
    val calm = feed(from = 1_050) { 0f }
    assertEquals(0.0, calm.single().strength, 0.5)
  }

  @Test
  fun aSensorThatWasSilentStartsOver() {
    assertNull(meter.add(0, 0f, 0f, 9.8f))
    assertNull(meter.add(60_000, 0f, 0f, 9.8f))
  }

  /** One second of readings, twenty a second, with [swing] added to gravity. */
  private fun feed(from: Long, swing: (Int) -> Float): List<Motion> =
    (0..20).mapNotNull { i -> meter.add(from + i * 50L, 0f, 0f, 9.8f + swing(i)) }
}
