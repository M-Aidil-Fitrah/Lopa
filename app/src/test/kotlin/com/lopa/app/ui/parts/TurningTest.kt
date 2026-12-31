package com.lopa.app.ui.parts

import androidx.compose.runtime.BroadcastFrameClock
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TurningTest {
  private val clock = BroadcastFrameClock()

  /** Lets go the way a finger does: right after its last move, before anything else can run. */
  private fun TestScope.letGo(wheel: Turning, rowsPerSecond: Float = 0f): Job =
    launch(clock, CoroutineStart.UNDISPATCHED) { wheel.letGo(rowsPerSecond) }

  private fun wheelTest(test: suspend TestScope.() -> Unit) = runTest {
    backgroundScope.launch {
      while (true) {
        delay(16)
        clock.sendFrame(testScheduler.currentTime * 1_000_000)
      }
    }
    test()
  }

  @Test
  fun pulledPastItsFirstValueItComesBack() = wheelTest {
    val wheel = Turning(3, 48, loops = false)
    wheel.drag(-9f)
    letGo(wheel).join()
    assertEquals(0f, wheel.at, .001f)
  }

  @Test
  fun pulledPastItsLastValueItComesBack() = wheelTest {
    val wheel = Turning(46, 48, loops = false)
    wheel.drag(9f)
    letGo(wheel).join()
    assertEquals(48f, wheel.at, .001f)
  }

  @Test
  fun leftBetweenTwoValuesItGoesToTheNearest() = wheelTest {
    val wheel = Turning(10, 48, loops = false)
    wheel.drag(.2f)
    wheel.drag(.5f)
    letGo(wheel).join()
    assertEquals(11f, wheel.at, .001f)
  }

  @Test
  fun aLoopingWheelGoesOnPastItsLastValue() = wheelTest {
    val wheel = Turning(11, 11, loops = true)
    wheel.drag(1.3f)
    letGo(wheel).join()
    assertEquals(12f, wheel.at, .001f)
  }

  @Test
  fun aThrownWheelRollsOnAndStopsOnAValue() = wheelTest {
    val wheel = Turning(10, 48, loops = false)
    letGo(wheel, 20f).join()
    assertEquals(wheel.at.toInt().toFloat(), wheel.at, .001f)
    assert(wheel.at > 12f) { "at ${wheel.at}" }
  }

  @Test
  fun aFingerStopsAWheelThatIsStillTurning() = wheelTest {
    val wheel = Turning(10, 48, loops = false)
    val rolling = letGo(wheel, 20f)
    advanceTimeBy(100)
    val caught = wheel.at
    wheel.drag(1f)
    advanceTimeBy(1_000)
    assertEquals(caught + 1f, wheel.at, .001f)
    assert(rolling.isCompleted)
  }
}
