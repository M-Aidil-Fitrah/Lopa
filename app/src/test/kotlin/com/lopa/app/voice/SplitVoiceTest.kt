package com.lopa.app.voice

import com.lopa.app.data.Split
import com.lopa.app.record.RunState
import com.lopa.app.record.RunStatus
import com.lopa.app.training.cues
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class SplitVoiceTest {

  @Test
  fun sentenceMatchesTheDesign() {
    assertEquals(
      "Kilometer empat, lima menit delapan belas detik.",
      splitSentence(Split(4, 318_000)),
    )
  }

  @Test
  fun emptyPartsAreLeftOut() {
    assertEquals("Kilometer satu, enam menit.", splitSentence(Split(1, 360_000)))
    assertEquals("Kilometer dua, lima puluh sembilan detik.", splitSentence(Split(2, 59_000)))
  }

  @Test
  fun spokenTimeIsTheTimeOnScreen() {
    assertEquals("Kilometer satu, lima menit tiga belas detik.", splitSentence(Split(1, 312_600)))
  }

  @Test
  fun numbersAreSpelledInIndonesian() {
    val expected =
      mapOf(
        0 to "nol",
        9 to "sembilan",
        10 to "sepuluh",
        11 to "sebelas",
        12 to "dua belas",
        19 to "sembilan belas",
        20 to "dua puluh",
        42 to "empat puluh dua",
        99 to "sembilan puluh sembilan",
        100 to "seratus",
        111 to "seratus sebelas",
        250 to "dua ratus lima puluh",
      )
    assertEquals(expected, expected.mapValues { (n, _) -> spell(n) })
  }

  @Test
  fun speaksOncePerKilometre() = runBlocking {
    val states = flowOf(IDLE, recording(0), recording(0), recording(1), recording(1), recording(2))
    assertEquals(listOf(1, 2), spoken(states))
  }

  @Test
  fun restoredKilometresAreNotRepeated() = runBlocking {
    val states = flowOf(IDLE, recording(4), recording(4), recording(5))
    assertEquals(listOf(5), spoken(states))
  }

  @Test
  fun afterALongGapOnlyTheLastKilometreIsSpoken() = runBlocking {
    val states = flowOf(IDLE, recording(1), recording(4))
    assertEquals(listOf(4), spoken(states))
  }

  @Test
  fun nextRecordingStartsFromTheFirstKilometre() = runBlocking {
    val states = flowOf(IDLE, recording(0), recording(1), IDLE, recording(0), recording(1))
    assertEquals(listOf(1, 1), spoken(states))
  }

  private suspend fun spoken(states: Flow<RunState>) =
    states.cues().toList().map { cue -> (1..9).first { "Kilometer ${spell(it)}," in cue.sentence } }

  private fun recording(splits: Int) =
    RunState(status = RunStatus.RECORDING, splits = List(splits) { Split(it + 1, 300_000) })

  private companion object {
    val IDLE = RunState()
  }
}
