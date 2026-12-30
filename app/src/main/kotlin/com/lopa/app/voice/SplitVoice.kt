package com.lopa.app.voice

import com.lopa.app.data.Split
import com.lopa.app.format.paceSecPerKm
import com.lopa.app.record.RunState
import com.lopa.app.record.RunStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** What the voice says after each kilometre. */
fun splitSentence(split: Split): String {
  val pace = paceSecPerKm(meters = 1000.0, ms = split.movingMs) ?: 0
  val minutes = pace / 60
  val seconds = pace % 60
  val time =
    listOfNotNull(
      "${spell(minutes)} menit".takeIf { minutes > 0 },
      "${spell(seconds)} detik".takeIf { seconds > 0 },
    )
  return "Kilometer ${spell(split.km)}, ${time.joinToString(" ")}."
}

/** Spells out a number, so the voice never reads two numbers as one decimal. */
internal fun spell(n: Int): String =
  when {
    n < SMALL.size -> SMALL[n]
    n < 20 -> "${SMALL[n - 10]} belas"
    n < 100 -> "${SMALL[n / 10]} puluh${rest(n % 10)}"
    n < 200 -> "seratus${rest(n - 100)}"
    else -> "${spell(n / 100)} ratus${rest(n % 100)}"
  }

private fun rest(n: Int) = if (n == 0) "" else " ${spell(n)}"

private val SMALL =
  listOf(
    "nol",
    "satu",
    "dua",
    "tiga",
    "empat",
    "lima",
    "enam",
    "tujuh",
    "delapan",
    "sembilan",
    "sepuluh",
    "sebelas",
  )

/** The kilometres finished while recording, without those restored from an interrupted run. */
fun Flow<RunState>.finishedKilometres(): Flow<Split> = flow {
  var before = RunState()
  collect { now ->
    val wasRunning = before.status != RunStatus.IDLE
    if (wasRunning && now.splits.size > before.splits.size) emit(now.splits.last())
    before = now
  }
}
