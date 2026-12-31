package com.lopa.app.weather

import com.lopa.app.sync.FakePreferences
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherTest {

  private val zone = ZoneOffset.ofHours(7)
  private val day = LocalDate.of(2027, 1, 1)
  private val before = day.minusDays(1).atTime(12, 0).toInstant(zone)

  @Test
  fun theCoolestHourIsTheBest() {
    val best = bestHour(hours { if (it == 5 || it == 6) 24.0 else 30.0 }, day, zone, before)!!
    assertEquals(LocalTime.of(5, 0), best.time)
    assertEquals(24, best.temperature)
    assertEquals(Rain.DRY, best.rain)
  }

  @Test
  fun halfAnHourLiesBetweenTwoHours() {
    // It cools down until six, but rain comes after half past six.
    val best =
      bestHour(
        hours(rain = { if (it >= 8) 90 else 0 }) { if (it in 6..7) 24.0 else 28.0 },
        day,
        zone,
        before,
      )!!
    assertEquals(LocalTime.of(6, 0), best.time)
  }

  @Test
  fun rainIsWorseThanAFewDegrees() {
    // What rains between five and seven stands with the hours at the end of it.
    val best =
      bestHour(hours(rain = { if (it in 5..7) 80 else 5 }) { if (it <= 6) 23.0 else 26.0 }, day, zone, before)!!
    assertEquals(LocalTime.of(7, 0), best.time)
    assertEquals(Rain.DRY, best.rain)
  }

  @Test
  fun aWetDayIsCalledWet() {
    assertEquals(Rain.WET, bestHour(hours(rain = { 75 }) { 25.0 }, day, zone, before)!!.rain)
    assertEquals(Rain.MAYBE, bestHour(hours(rain = { 40 }) { 25.0 }, day, zone, before)!!.rain)
  }

  @Test
  fun nobodyRunsInTheNightOrInThePast() {
    val cold = hours { if (it <= 3 || it >= 22) 15.0 else 28.0 }
    assertEquals(LocalTime.of(4, 30), bestHour(cold, day, zone, before)!!.time)
    val noon = day.atTime(12, 10).toInstant(zone)
    assertEquals(LocalTime.of(12, 30), bestHour(hours { 28.0 }, day, zone, noon)!!.time)
    assertNull(bestHour(hours { 28.0 }, day, zone, day.atTime(20, 10).toInstant(zone)))
  }

  @Test
  fun aDayThatIsNotForecastHasNoBestHour() {
    assertNull(bestHour(hours { 25.0 }, day.plusDays(3), zone, before))
  }

  @Test
  fun theAnswerIsReadAndHolesAreLeftOut() {
    val hours = readWeather(ANSWER)!!
    assertEquals(1, hours.size)
    assertEquals(1_798_675_200_000, hours[0].atMs)
    assertEquals(24.5, hours[0].temperature, .001)
    assertEquals(27.0, hours[0].feels, .001)
    assertEquals(13, hours[0].rainPercent)
    assertNull(readWeather("""{"error":true,"reason":"Too many"}"""))
    assertNull(readWeather("<html>"))
  }

  @Test
  fun onlyARoughPlaceIsSent() {
    val address = weatherAddress(12.3456, -98.7654)
    assertTrue(address, "latitude=12.3&longitude=-98.8&" in address)
    assertFalse("345" in address || "765" in address)
  }

  private var nowMs = 1_798_675_200_000
  private val asked = mutableListOf<String>()
  private var answer: String? = ANSWER
  private val preferences = FakePreferences()

  private fun weather() =
    Weather(preferences, { nowMs }) {
      asked += it
      answer
    }

  @Test
  fun itAsksOncePerThreeHours(): Unit = runBlocking {
    val weather = weather()
    weather.refresh(12.31, 98.71)
    nowMs += 2 * HOUR
    weather.refresh(12.32, 98.72)
    weather().refresh(12.32, 98.72)
    assertEquals(1, asked.size)
    nowMs += 2 * HOUR
    weather.refresh(12.32, 98.72)
    assertEquals(2, asked.size)
  }

  @Test
  fun anotherTownHasItsOwnWeather(): Unit = runBlocking {
    val weather = weather()
    weather.refresh(12.3, 98.7)
    weather.refresh(13.4, 98.7)
    assertEquals(2, asked.size)
  }

  @Test
  fun withoutAnswerTheLastForecastStaysForADay(): Unit = runBlocking {
    weather().refresh(12.3, 98.7)
    answer = null
    nowMs += 5 * HOUR
    val later = weather()
    later.refresh(12.3, 98.7)
    assertEquals(1, later.hours.value.size)
    nowMs += 20 * HOUR
    assertEquals(0, weather().hours.value.size)
  }

  @Test
  fun forgettingLeavesNothingBehind(): Unit = runBlocking {
    val weather = weather()
    weather.refresh(12.3, 98.7)
    weather.forget()
    assertEquals(0, weather.hours.value.size)
    assertEquals(0, weather().hours.value.size)
  }

  private fun hours(rain: (Int) -> Int = { 0 }, degrees: (Int) -> Double) =
    (0..23).map {
      val at: Instant = day.atTime(it, 0).toInstant(zone)
      WeatherHour(at.toEpochMilli(), degrees(it), degrees(it) + 2, rain(it))
    }

  private companion object {
    const val HOUR = 3_600_000L
    const val ANSWER =
      """{"latitude":12.3,"hourly_units":{"time":"unixtime"},"hourly":{
        "time":[1798675200,1798678800,1798682400],
        "temperature_2m":[24.5,24.1,null],
        "apparent_temperature":[27.0,26.5,25.0],
        "precipitation_probability":[13,null,5]}}"""
  }
}
