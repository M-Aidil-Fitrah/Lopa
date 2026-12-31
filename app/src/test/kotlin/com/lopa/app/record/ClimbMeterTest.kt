package com.lopa.app.record

import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Test

class ClimbMeterTest {
  private val random = Random(7)

  /** A point every second, with the noise that GPS has. */
  private fun climbOf(seconds: Int, noiseM: Double = 1.5, heightM: (Double) -> Double): Climb {
    val meter = ClimbMeter()
    for (s in 0..seconds) {
      meter.add(s * 1_000L, 40 + heightM(s.toDouble()) + random.nextDouble(-noiseM, noiseM))
    }
    return meter.climb
  }

  @Test
  fun aFlatWayHasNoClimb() {
    assertEquals(Climb(0, 0), climbOf(1_800) { 0.0 })
    assertEquals(Climb(0, 0), climbOf(1_800) { 1.5 * sin(it / 60 * PI) })
  }

  @Test
  fun hillsAreCountedOneByOne() {
    val climb = climbOf(1_200) { 10 - 10 * kotlin.math.cos(it / 300 * PI) }
    assertEquals(2, climb.hills)
    assertEquals(40.0, climb.meters.toDouble(), 5.0)
  }

  @Test
  fun aSlopeStillGoingUpCounts() {
    val climb = climbOf(600) { it / 600 * 30 }
    assertEquals(1, climb.hills)
    assertEquals(30.0, climb.meters.toDouble(), 4.0)
  }
}
