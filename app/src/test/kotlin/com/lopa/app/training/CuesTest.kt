package com.lopa.app.training

import com.lopa.app.data.Lap
import com.lopa.app.data.LapKind
import com.lopa.app.data.Split
import com.lopa.app.record.RunState
import com.lopa.app.record.RunStatus
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class CuesTest {
  private val intervals = Intervals(1_000, 2, 400, 290, 90, 1_000)
  private val warmedUp = Lap(LapKind.WARM_UP, 1_000.0, 330_000)
  private val first = Lap(LapKind.REPEAT, 400.0, 115_000)
  private val rest = Lap(LapKind.REST, 50.0, 90_000)
  private val second = Lap(LapKind.REPEAT, 400.0, 117_000)

  private fun state(vararg laps: Lap, ms: Long = 0, meters: Double = 0.0): RunState {
    val tracker = LapTracker(intervals.parts, laps.toList())
    val distanceM = laps.sumOf { it.distanceM } + meters
    val movingMs = laps.sumOf { it.movingMs } + ms
    return RunState(
      status = RunStatus.RECORDING,
      distanceM = distanceM,
      movingMs = movingMs,
      workout = intervals,
      laps = laps.toList(),
      lap = tracker.current(distanceM, movingMs),
    )
  }

  private fun said(vararg states: RunState) = runBlocking {
    flowOf(RunState(), *states).cues().toList().map { it.sentence }
  }

  @Test
  fun everyPartIsAnnounced() {
    assertEquals(
      listOf(
        "Pemanasan, satu kilometer.",
        "Ulangan satu dari dua, empat ratus meter.",
        "Istirahat, satu menit tiga puluh detik.",
        "Ulangan dua dari dua, empat ratus meter.",
        "Pendinginan, satu kilometer.",
        "Interval selesai.",
      ),
      said(
        state(),
        state(ms = 1_000, meters = 3.0),
        state(warmedUp),
        state(warmedUp, first),
        state(warmedUp, first, rest),
        state(warmedUp, first, rest, second),
        state(warmedUp, first, rest, second, Lap(LapKind.COOL_DOWN, 1_000.0, 340_000)),
      ),
    )
  }

  @Test
  fun aRestoredSessionSaysWhereItIs() {
    assertEquals(listOf("Ulangan dua dari dua, empat ratus meter."), said(state(warmedUp, first, rest, ms = 20_000)))
  }

  @Test
  fun theEndOfARestComesWithAWarning() {
    val before = state(warmedUp, first, ms = 79_000)
    val after = state(warmedUp, first, ms = 80_500)
    assertEquals(listOf("Istirahat, satu menit tiga puluh detik.", "Sepuluh detik lagi."), said(before, after, state(warmedUp, first, ms = 81_500)))
  }

  @Test
  fun aPauseInBetweenRepeatsNothing() {
    val running = state(warmedUp, ms = 5_000)
    assertEquals(1, said(running, running.copy(status = RunStatus.PAUSED), running).size)
  }

  @Test
  fun markedLapsSayTheirTime() {
    val run = RunState(status = RunStatus.RECORDING)
    val marked = run.copy(laps = listOf(Lap(LapKind.MARKED, 400.0, 115_000)))
    assertEquals(listOf("Putaran satu, satu menit lima puluh lima detik."), said(run, marked))
  }

  private fun chasing(distanceM: Double, movingMs: Long, splits: List<Split> = emptyList()) =
    RunState(status = RunStatus.RECORDING, distanceM = distanceM, movingMs = movingMs, workout = Chase(300, 2_000), splits = splits)

  @Test
  fun overtakingIsSaidOnceAndNotForAFewMetres() {
    assertEquals(
      listOf("Kamu menyusul Kilo.", "Kilo menyusulmu."),
      said(
        chasing(180.0, 60_000),
        chasing(296.0, 90_000),
        chasing(303.0, 90_000),
        chasing(312.0, 90_000),
        chasing(399.0, 120_000),
        chasing(396.0, 120_000),
        chasing(480.0, 150_000),
      ),
    )
  }

  @Test
  fun theFinishTellsWhoWon() {
    val splits = listOf(Split(1, 300_000), Split(2, 288_000))
    assertEquals(
      listOf("Dua kilometer selesai, sembilan menit empat puluh delapan detik. Kamu dua belas detik lebih cepat dari Kilo."),
      said(chasing(1_990.0, 594_000, splits.take(1)), chasing(2_001.0, 588_300, splits)),
    )
    val slower = listOf(Split(1, 300_000), Split(2, 330_000))
    assertEquals(
      "Dua kilometer selesai, sepuluh menit tiga puluh detik. Kilo sampai tiga puluh detik lebih dulu.",
      said(chasing(1_990.0, 627_000, slower.take(1)), chasing(2_001.0, 630_300, slower)).last(),
    )
  }

  @Test
  fun aStepGoalIsCelebratedOnce() {
    val walk = RunState(status = RunStatus.RECORDING, workout = StepGoal(4_000))
    assertEquals(
      listOf("Target empat ribu langkah tercapai."),
      said(walk.copy(steps = 3_990), walk.copy(steps = 4_002), walk.copy(steps = 4_100)),
    )
    assertEquals(emptyList<String>(), said(walk.copy(steps = 4_300), walk.copy(steps = 4_400)))
  }

  @Test
  fun aKilometreComesWithTheGapToKilo() {
    fun atKilometre(distanceM: Double, movingMs: Long) =
      said(chasing(50.0, 15_000), chasing(distanceM, movingMs, listOf(Split(1, 303_000)))).last()
    val kilometre = "Kilometer satu, lima menit tiga detik."
    assertEquals("$kilometre Kilo dua belas meter di depan.", atKilometre(1_000.0, 303_600))
    assertEquals("$kilometre Kamu sepuluh meter di depan Kilo.", atKilometre(1_010.0, 300_000))
    assertEquals("$kilometre Kilo tepat di sampingmu.", atKilometre(1_000.0, 300_300))
  }

  @Test
  fun aPlainRunOnlyHearsItsKilometres() {
    val run = RunState(status = RunStatus.RECORDING)
    val states = arrayOf(run, run.copy(splits = listOf(Split(1, 360_000))))
    assertEquals(listOf("Kilometer satu, enam menit."), said(*states))
  }

  /** Parts are not whole kilometres, and two sentences at once would only cut each other off. */
  @Test
  fun intervalsLeaveOutTheKilometres() {
    val before = state(warmedUp, ms = 1_000)
    assertEquals(1, said(before, before.copy(splits = listOf(Split(1, 330_000)))).size)
    val finished =
      state(warmedUp, first, rest, second, Lap(LapKind.COOL_DOWN, 1_000.0, 340_000))
    val later = finished.copy(splits = listOf(Split(1, 330_000)))
    assertEquals("Kilometer satu, lima menit tiga puluh detik.", said(finished, later).last())
  }
}
