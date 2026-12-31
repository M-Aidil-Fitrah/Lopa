package com.lopa.app.training

import com.lopa.app.data.Lap
import com.lopa.app.data.LapKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LapTrackerTest {
  private val parts = Intervals(1_000, 3, 400, 290, 90, 1_000).parts

  @Test
  fun aPartEndsExactlyAtItsDistance() {
    val laps = LapTracker(parts)
    laps.update(990.0, 330_000)
    laps.update(1_010.0, 336_000)
    assertEquals(listOf(Lap(LapKind.WARM_UP, 1_000.0, 333_000)), laps.laps)
    val now = laps.current(1_010.0, 336_000)
    assertEquals(LapKind.REPEAT, now.part?.kind)
    assertEquals(10.0, now.meters, 0.001)
    assertEquals(3_000, now.ms)
    assertEquals(390.0, now.leftM!!, 0.001)
  }

  @Test
  fun aRestEndsExactlyAtItsTime() {
    val laps = LapTracker(parts, listOf(Lap(LapKind.WARM_UP, 1_000.0, 300_000), Lap(LapKind.REPEAT, 400.0, 116_000)))
    laps.update(1_430.0, 416_000 + 80_000)
    assertEquals(10_000L, laps.current(1_430.0, 416_000 + 80_000).leftMs)
    laps.update(1_440.0, 416_000 + 100_000)
    assertEquals(Lap(LapKind.REST, 35.0, 90_000), laps.laps.last())
    assertEquals(2, laps.current(1_440.0, 516_000).part?.repeat)
  }

  /** Without a new GPS point the clock still ends the rest. */
  @Test
  fun theClockEndsARestWithoutMoving() {
    val laps = LapTracker(parts, listOf(Lap(LapKind.WARM_UP, 1_000.0, 300_000), Lap(LapKind.REPEAT, 400.0, 116_000)))
    laps.update(1_400.0, 416_000)
    laps.tick(1_400.0, 506_500)
    assertEquals(Lap(LapKind.REST, 0.0, 90_000), laps.laps.last())
    laps.update(1_402.0, 506_400)
    laps.update(1_800.0, 622_000)
    assertEquals(3, laps.laps.count { it.kind != LapKind.REST } )
    assertEquals(116_000.0, laps.laps.last().movingMs.toDouble(), 500.0)
  }

  /** The clock ticks between two points and must not shift where a repeat ends. */
  @Test
  fun tickingDoesNotChangeTheCrossing() {
    val laps = LapTracker(parts)
    laps.update(990.0, 330_000)
    laps.tick(990.0, 335_500)
    laps.update(1_010.0, 336_000)
    assertEquals(333_000, laps.laps.single().movingMs)
  }

  @Test
  fun aLongGapCanFinishSeveralParts() {
    val laps = LapTracker(parts)
    laps.update(0.0, 0)
    laps.update(2_000.0, 600_000)
    assertEquals(listOf(LapKind.WARM_UP, LapKind.REPEAT, LapKind.REST), laps.laps.map { it.kind })
    assertEquals(300_000, laps.laps[0].movingMs)
    assertEquals(120_000, laps.laps[1].movingMs)
    assertEquals(90_000, laps.laps[2].movingMs)
  }

  @Test
  fun aRestoredSessionGoesOnInTheSameRepeat() {
    val before = listOf(Lap(LapKind.WARM_UP, 1_000.0, 330_000), Lap(LapKind.REPEAT, 400.0, 116_000), Lap(LapKind.REST, 60.0, 90_000))
    val laps = LapTracker(parts, before)
    val now = laps.current(1_640.0, 590_000)
    assertEquals(2, now.part?.repeat)
    assertEquals(180.0, now.meters, 0.001)
    assertEquals(54_000, now.ms)
    laps.update(1_640.0, 590_000)
    laps.update(1_870.0, 656_000)
    assertEquals(before, laps.laps.take(3))
    assertEquals(4, laps.laps.size)
  }

  @Test
  fun markingEndsThePartEarly() {
    val laps = LapTracker(parts)
    laps.update(600.0, 200_000)
    laps.mark(600.0, 201_000)
    assertEquals(Lap(LapKind.WARM_UP, 600.0, 201_000), laps.laps.single())
    assertEquals(1, laps.current(600.0, 201_000).part?.repeat)
  }

  @Test
  fun aPlainRunHasOnlyMarkedLaps() {
    val laps = LapTracker()
    laps.update(5_000.0, 1_500_000)
    assertEquals(emptyList<Lap>(), laps.laps)
    laps.mark(5_000.0, 1_500_000)
    laps.mark(5_000.0, 1_500_200)
    assertEquals("a double tap counts once", listOf(Lap(LapKind.MARKED, 5_000.0, 1_500_000)), laps.laps)
    assertNull(laps.current(5_100.0, 1_530_000).part)
  }

  @Test
  fun afterTheLastPartTheRunGoesOnFreely() {
    val laps = LapTracker(Intervals(0, 1, 400, 290, 90, 0).parts)
    laps.update(500.0, 150_000)
    val now = laps.current(500.0, 150_000)
    assertNull(now.part)
    assertEquals(100.0, now.meters, 0.001)
    laps.tick(500.0, 400_000)
    assertEquals(1, laps.laps.size)
  }
}
