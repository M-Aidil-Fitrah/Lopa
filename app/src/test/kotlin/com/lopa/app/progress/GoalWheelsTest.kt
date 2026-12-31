package com.lopa.app.progress

import com.lopa.app.data.RaceDistance
import com.lopa.app.data.RaceDistance.FIVE_KM
import com.lopa.app.data.RaceDistance.HALF_MARATHON
import com.lopa.app.data.RaceDistance.ONE_KM
import com.lopa.app.data.RaceDistance.TEN_KM
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GoalWheelsTest {
  private fun RaceDistance.time(ms: Long): Pair<Int, Int> {
    val (big, small) = wheels.positionOf(ms)
    return wheels.big[big] to wheels.small[small]
  }

  @Test
  fun fiveKilometresTurnsMinutesAndSeconds() {
    assertEquals(25 to 0, FIVE_KM.time(1_500_000))
    assertEquals(24 to 55, FIVE_KM.time(1_495_000))
  }

  @Test
  fun halfAMarathonTurnsHoursAndMinutes() {
    assertEquals(1 to 45, HALF_MARATHON.time(105 * 60_000))
  }

  @Test
  fun aTimeBetweenTwoStepsGoesToTheNearest() {
    assertEquals(25 to 0, FIVE_KM.time(1_502_000))
    assertEquals(26 to 0, FIVE_KM.time(1_558_000))
  }

  @Test
  fun aTimeOffTheWheelStopsAtItsEnd() {
    RaceDistance.entries.forEach {
      assertEquals(it.wheels.big.first(), it.time(0).first)
      assertEquals(it.wheels.big.last(), it.time(40 * 3_600_000L).first)
    }
  }

  @Test
  fun whatTheWheelsShowIsWhatIsSaved() {
    RaceDistance.entries.forEach { distance ->
      val wheels = distance.wheels
      wheels.big.indices.forEach { big ->
        wheels.small.indices.forEach { small ->
          assertEquals(big to small, wheels.positionOf(wheels.ms(big, small)))
        }
      }
    }
  }

  @Test
  fun suggestsARoundTimeALittleFasterThanTheRecord() {
    assertEquals(25 * 60_000L, FIVE_KM.suggestedMs(26 * 60_000L))
    assertEquals(275_000L, ONE_KM.suggestedMs(286_000))
    assertEquals(104 * 60_000L, HALF_MARATHON.suggestedMs(108 * 60_000L))
  }

  @Test
  fun aSuggestionIsAlwaysFasterAndOnTheWheels() {
    RaceDistance.entries.forEach { distance ->
      for (secPerKm in 200..600 step 7) {
        val record = (secPerKm * distance.meters).toLong()
        val suggested = distance.suggestedMs(record)
        val (big, small) = distance.wheels.positionOf(suggested)

        assertTrue("$distance $secPerKm", suggested < record)
        assertEquals("$distance $secPerKm", suggested, distance.wheels.ms(big, small))
      }
    }
  }

  @Test
  fun withoutARecordItSuggestsAnEasyPace() {
    assertEquals(30 * 60_000L, FIVE_KM.suggestedMs(null))
    assertEquals(60 * 60_000L, TEN_KM.suggestedMs(null))
  }
}
