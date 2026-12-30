package com.lopa.app.record

import org.junit.Assert.assertEquals
import org.junit.Test

class GeoTest {

  @Test
  fun northSouthDistance() {
    assertEquals(110.587, distanceM(-6.2, 106.8, -6.199, 106.8), 0.05)
    assertEquals(110.574, distanceM(0.0, 100.0, 0.001, 100.0), 0.05)
  }

  @Test
  fun eastWestDistance() {
    assertEquals(110.673, distanceM(-6.2, 106.8, -6.2, 106.801), 0.05)
  }

  @Test
  fun diagonalDistanceIsTheSameBothWays() {
    assertEquals(78.227, distanceM(-6.2, 106.8, -6.1995, 106.8005), 0.05)
    assertEquals(78.227, distanceM(-6.1995, 106.8005, -6.2, 106.8), 0.05)
  }

  @Test
  fun samePointIsZero() {
    assertEquals(0.0, distanceM(-6.2, 106.8, -6.2, 106.8), 0.0)
  }
}
