package com.lopa.app.history

import com.lopa.app.data.ActivityType
import com.lopa.app.data.ActivityType.RUN
import com.lopa.app.data.ActivityType.WALK
import com.lopa.app.data.RecordingEntity
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WeekTest {
  private val jakarta = ZoneId.of("Asia/Jakarta")
  private val wednesday = LocalDate.of(2026, 12, 30)

  private fun recording(day: Int, km: Double, minutes: Long = 30, activity: ActivityType = RUN) =
    RecordingEntity(
      id = "$day-$km",
      activity = activity,
      startedAtMs =
        LocalDateTime.of(2026, 12, day, 5, 30).atZone(jakarta).toInstant().toEpochMilli(),
      distanceM = km * 1000,
      movingMs = minutes * 60_000,
      updatedAtMs = 0,
    )

  private fun week(vararg recordings: RecordingEntity) =
    weekOf(recordings.toList(), wednesday, jakarta)

  @Test
  fun addsUpThisWeekAndLastWeekAndLeavesOutOlderOnes() {
    val week =
      week(
        recording(30, 8.0, 43),
        recording(28, 5.4, 29),
        recording(29, 3.1, 40, WALK),
        recording(27, 6.0, 35),
        recording(21, 4.0, 25, WALK),
        recording(20, 21.0, 120),
      )

    assertEquals(13_400.0, week.now.runM, 0.001)
    assertEquals(3_100.0, week.now.walkM, 0.001)
    assertEquals(112 * 60_000L, week.now.movingMs)
    assertEquals(6_000.0, week.before.runM, 0.001)
    assertEquals(4_000.0, week.before.walkM, 0.001)
    assertEquals(60 * 60_000L, week.before.movingMs)
  }

  @Test
  fun countsADayWithTwoRecordingsOnce() {
    assertEquals(2, week(recording(28, 2.0), recording(28, 3.0), recording(30, 1.0)).activeDays)
  }

  @Test
  fun aLaneIsFullAtTheDistanceOfLastWeek() {
    val week = week(recording(30, 8.0), recording(22, 20.0))

    assertEquals(0.4f, week.fill(RUN), 0.001f)
  }

  @Test
  fun aShortLastWeekDoesNotFillTheLaneAtOnce() {
    assertEquals(0.4f, week(recording(30, 2.0), recording(22, 1.0)).fill(RUN), 0.001f)
    assertEquals(0.4f, week(recording(30, 2.0)).fill(RUN), 0.001f)
  }

  @Test
  fun aLaneNeverPassesItsEnd() {
    assertEquals(1f, week(recording(30, 30.0), recording(22, 20.0)).fill(RUN), 0f)
  }

  @Test
  fun theTimeLaneIsFullAtTheTimeOfLastWeekOrHalfAnHour() {
    assertEquals(0.5f, week(recording(30, 8.0, 45), recording(22, 9.0, 90)).timeFill, 0.001f)
    assertEquals(0.5f, week(recording(30, 2.0, 15)).timeFill, 0.001f)
  }

  @Test
  fun theFlagStandsAtLastWeekOnlyWhenThereWasOne() {
    assertEquals(20_000.0, week(recording(22, 20.0)).flagM(RUN)!!, 0.001)
    assertNull(week(recording(22, 20.0)).flagM(WALK))
  }

  @Test
  fun showsEveryDayFromMondayToSundayWithItsLongerKind() {
    val days = week(recording(28, 2.0), recording(28, 3.0, activity = WALK), recording(30, 10.0)).days

    assertEquals((28..31).toList() + (1..3), days.map { it.date.dayOfMonth })
    assertEquals(WALK, days[0].activity)
    assertEquals(5_000.0, days[0].distanceM, 0.001)
    assertEquals(0.5f, days[0].share, 0.001f)
    assertEquals(1f, days[2].share, 0f)
    assertNull(days[3].activity)
  }
}
