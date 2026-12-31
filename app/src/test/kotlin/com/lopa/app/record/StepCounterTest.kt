package com.lopa.app.record

import org.junit.Assert.assertEquals
import org.junit.Test

class StepCounterTest {
  private val counter = StepCounter()
  private var steps = 0

  @Test
  fun stepsShowBeforeTheSensorWakesUp() {
    meter(500L..4_000L step 500)
    assertEquals(8, steps)
  }

  @Test
  fun theStepsTheSensorHeldBackAreNotCountedTwice() {
    meter(500L..5_000L step 500)
    repeat(10) { sensor(5_000) }
    assertEquals(10, steps)
    for (ms in 5_500L..20_000L step 500) {
      meter(ms..ms)
      sensor(ms)
    }
    assertEquals(40, steps)
  }

  @Test
  fun stepsOnlyTheSensorNoticedCountToo() {
    for (ms in 500L..10_000L step 500) sensor(ms)
    assertEquals(20, steps)
  }

  /** A meter that sees two steps in every step may not run away from the sensor. */
  @Test
  fun theMeterStaysCloseToTheSensor() {
    for (ms in 500L..60_000L step 500) {
      meter(ms - 250..ms step 250)
      sensor(ms)
    }
    assertEquals(120.0, steps.toDouble(), 12.0)
  }

  @Test
  fun everyWalkStartsAfresh() {
    meter(500L..3_000L step 500)
    meter(20_500L..23_000L step 500)
    assertEquals(12, steps)
    repeat(6) { sensor(23_000) }
    assertEquals(12, steps)
  }

  private fun meter(times: LongProgression) = times.forEach { steps += counter.onMeter(it) }

  private fun sensor(ms: Long) {
    steps += counter.onSensor(ms)
  }
}
