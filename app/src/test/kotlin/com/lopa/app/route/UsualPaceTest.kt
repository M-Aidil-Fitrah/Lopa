package com.lopa.app.route

import com.lopa.app.data.ActivityType
import org.junit.Assert.assertEquals
import org.junit.Test

class UsualPaceTest {
  private val day = 86_400_000L
  private val now = 100 * day

  private fun track(daysAgo: Int, km: Double, minutes: Int, activity: ActivityType = ActivityType.RUN) =
    Track("$daysAgo", activity, now - daysAgo * day, km * 1_000, minutes * 60_000L, null, emptyList())

  @Test
  fun aLongRunCountsForMoreThanAShortOne() {
    // 12 km in 72 minutes.
    val tracks = listOf(track(1, 10.0, 60), track(3, 2.0, 12))
    assertEquals(360, usualPace(tracks, ActivityType.RUN, now))
  }

  @Test
  fun onlyTheLastFourWeeksOfTheSameKindCount() {
    val tracks =
      listOf(track(2, 5.0, 30), track(29, 5.0, 60), track(1, 5.0, 60, ActivityType.WALK))
    assertEquals(360, usualPace(tracks, ActivityType.RUN, now))
    assertEquals(720, usualPace(tracks, ActivityType.WALK, now))
  }

  @Test
  fun withoutRecordingsThereIsAnOrdinaryPace() {
    assertEquals(390, usualPace(emptyList(), ActivityType.RUN, now))
    assertEquals(720, usualPace(listOf(track(1, .5, 30, ActivityType.WALK)), ActivityType.WALK, now))
  }
}
