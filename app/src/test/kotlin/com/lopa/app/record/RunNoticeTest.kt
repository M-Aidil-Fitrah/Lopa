package com.lopa.app.record

import com.lopa.app.data.ActivityType
import com.lopa.app.data.LapKind
import com.lopa.app.training.CurrentLap
import com.lopa.app.training.Part
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RunNoticeTest {

  private val run =
    RunState(
      status = RunStatus.RECORDING,
      distanceM = 3_460.0,
      movingMs = 1_136_000,
      avgPaceSecPerKm = 328,
      kilometre = CurrentKilometre(4, 460.0, 312),
      steps = 3_300,
    )

  @Test
  fun aRunShowsTheKilometreThatGoesOn() {
    val notice = noticeOf(run)
    assertEquals("3,46", notice.distance)
    assertEquals("5:12", notice.pace)
    assertNull(notice.steps)
    assertEquals(46, notice.percent)
    assertTrue(notice.ticks)
  }

  @Test
  fun theAverageStandsInUntilTheKilometreHasAPace() {
    assertEquals("5:28", noticeOf(run.copy(kilometre = CurrentKilometre(4, 2.0, null))).pace)
  }

  @Test
  fun aWalkCountsStepsInsteadOfPace() {
    val notice = noticeOf(run.copy(activity = ActivityType.WALK))
    assertEquals("3.300", notice.steps)
    assertNull(notice.pace)
  }

  @Test
  fun anIntervalShowsThePartThatGoesOn() {
    val lap = CurrentLap(4, Part(LapKind.REPEAT, meters = 400, repeat = 3), meters = 220.0)
    assertEquals(55, noticeOf(run.copy(lap = lap)).percent)
  }

  @Test
  fun theClockStandsStillInAPause() {
    assertFalse(noticeOf(run.copy(status = RunStatus.PAUSED)).ticks)
    assertFalse(noticeOf(run.copy(status = RunStatus.AUTO_PAUSED)).ticks)
  }
}
