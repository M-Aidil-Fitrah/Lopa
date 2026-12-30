package com.lopa.app.record

import com.lopa.app.data.Split
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SplitComparisonTest {
  private val splits = listOf(Split(1, 340_400), Split(2, 332_000), Split(3, 332_300), Split(4, 345_000))

  @Test
  fun comparesWithTheKilometreBefore() {
    assertNull(secondsFaster(splits, km = 1))
    assertEquals(8, secondsFaster(splits, km = 2))
    assertEquals(0, secondsFaster(splits, km = 3))
    assertEquals(-13, secondsFaster(splits, km = 4))
  }

  @Test
  fun theLatestIsFastestOnlyWhenItBeatsTheOthers() {
    assertFalse(latestIsFastest(emptyList()))
    assertFalse(latestIsFastest(splits.take(1)))
    assertTrue(latestIsFastest(splits.take(2)))
    assertFalse(latestIsFastest(splits.take(3)))
    assertFalse(latestIsFastest(splits))
  }
}
