package com.lopa.app.record

import com.lopa.app.data.ActivityType
import org.junit.Assert.assertEquals
import org.junit.Test

class StrideTest {

  @Test
  fun typicalStrideUntilThereIsEnoughToLearnFrom() {
    val run = Stride(ActivityType.RUN)
    run.learn(meters = 199.0, steps = 150)
    assertEquals(1.0, run.meters, 0.001)
    assertEquals(0.7, Stride(ActivityType.WALK).meters, 0.001)
  }

  @Test
  fun learnsFromTheSameRecording() {
    val stride = Stride(ActivityType.RUN)
    repeat(100) { stride.learn(meters = 3.0, steps = 2) }
    assertEquals(1.5, stride.meters, 0.001)
  }

  @Test
  fun fewStepsAreNotEnough() {
    val stride = Stride(ActivityType.RUN)
    stride.learn(meters = 900.0, steps = 99)
    assertEquals(1.0, stride.meters, 0.001)
  }
}
