package com.lopa.app.record

import com.lopa.app.data.ActivityType

/** How far one step goes, learned from the stretches where GPS is good. */
class Stride(activity: ActivityType) {
  private val typicalM = if (activity == ActivityType.RUN) 1.0 else 0.7
  private var learnedM = 0.0
  private var learnedSteps = 0

  val meters: Double
    get() =
      if (learnedM >= ENOUGH_M && learnedSteps >= ENOUGH_STEPS) learnedM / learnedSteps
      else typicalM

  fun learn(meters: Double, steps: Int) {
    learnedM += meters
    learnedSteps += steps
  }

  private companion object {
    const val ENOUGH_M = 200.0
    const val ENOUGH_STEPS = 100
  }
}
