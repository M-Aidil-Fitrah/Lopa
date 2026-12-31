package com.lopa.app.training

import com.lopa.app.data.LapKind
import com.lopa.app.record.RunState
import com.lopa.app.record.RunStatus
import com.lopa.app.voice.spell
import com.lopa.app.voice.spellDistance
import com.lopa.app.voice.spellDuration
import com.lopa.app.voice.splitSentence
import kotlin.math.abs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** How the phone shakes, so a change can be felt without looking or hearing. */
enum class Buzz {
  GO,
  REST,
  SOON,
  DONE,
}

/** Something to tell the runner. Only a finished kilometre comes without a [buzz]. */
data class Cue(val sentence: String, val buzz: Buzz?)

/** What to say while recording. What happens at once is said in one go. */
fun Flow<RunState>.cues(): Flow<Cue> = flow {
  var before = RunState()
  var kiloLeads: Boolean? = null
  collect { now ->
    val wasRunning = before.status != RunStatus.IDLE
    if (now.status == RunStatus.IDLE) {
      kiloLeads = null
    } else {
      val said = mutableListOf<Cue>()
      val changed = now.laps.size > before.laps.size
      when (val workout = now.workout) {
        is Intervals ->
          if (!wasRunning || changed) partCue(workout, now.lap.part)?.let { said += it }
          else if (restEndsSoon(before.lap, now.lap)) said += Cue("Sepuluh detik lagi.", Buzz.SOON)
        is Chase -> {
          val finished = workout.finishMs(now.splits)
          if (finished != null) {
            if (wasRunning && workout.finishMs(before.splits) == null) said += finish(workout, finished)
          } else if (now.distanceM >= TELLING_FROM_M) {
            val gapM = workout.gapM(now.distanceM, now.movingMs)
            if (abs(gapM) > CLEARLY_AHEAD_M && kiloLeads != gapM > 0) {
              if (kiloLeads == true) said += Cue("Kamu menyusul Kilo.", Buzz.GO)
              if (kiloLeads == false) said += Cue("Kilo menyusulmu.", Buzz.REST)
              kiloLeads = gapM > 0
            }
          }
        }
        is StepGoal ->
          if (wasRunning && before.steps < workout.steps && now.steps >= workout.steps) {
            said += Cue("Target ${spell(workout.steps)} langkah tercapai.", Buzz.DONE)
          }
        null -> Unit
      }
      if (wasRunning && changed && now.workout !is Intervals) {
        val lap = now.laps.last()
        val time = spellDuration(lap.movingMs)
        said += Cue("Putaran ${spell(now.laps.size)}, $time.", Buzz.GO)
      }
      if (wasRunning && now.splits.size > before.splits.size) {
        val gap = (now.workout as? Chase)?.takeIf { it.finishMs(now.splits) == null }
        val told = now.lap.part != null || said.any { it.buzz == Buzz.DONE }
        val kilometre = splitSentence(now.splits.last())
        if (!told) said.add(0, Cue(listOfNotNull(kilometre, gap?.sentence(now)).joinToString(" "), null))
      }
      if (said.isNotEmpty()) {
        emit(Cue(said.joinToString(" ") { it.sentence }, said.firstNotNullOfOrNull { it.buzz }))
      }
    }
    before = now
  }
}

private fun Chase.sentence(run: RunState): String {
  val gapM = gapM(run.distanceM, run.movingMs)
  return when {
    abs(gapM) <= SIDE_BY_SIDE_M -> "Kilo tepat di sampingmu."
    gapM > 0 -> "Kilo ${spell(gapM)} meter di depan."
    else -> "Kamu ${spell(-gapM)} meter di depan Kilo."
  }
}

private fun partCue(workout: Intervals, part: Part?): Cue? =
  when (part?.kind) {
    LapKind.WARM_UP -> Cue("Pemanasan, ${spellDistance(workout.warmUpM)}.", Buzz.GO)
    LapKind.REPEAT ->
      Cue(
        "Ulangan ${spell(part.repeat)} dari ${spell(workout.repeats)}, ${spellDistance(workout.repeatM)}.",
        Buzz.GO,
      )
    LapKind.REST -> Cue("Istirahat, ${spellDuration(workout.restSec * 1_000L)}.", Buzz.REST)
    LapKind.COOL_DOWN -> Cue("Pendinginan, ${spellDistance(workout.coolDownM)}.", Buzz.REST)
    LapKind.MARKED -> null
    null -> Cue("Interval selesai.", Buzz.DONE)
  }

private fun restEndsSoon(before: CurrentLap, now: CurrentLap): Boolean {
  val restMs = now.part?.ms ?: return false
  val leftBefore = before.leftMs ?: return false
  return restMs >= WARN_FROM_MS && leftBefore > WARN_MS && now.leftMs!! <= WARN_MS
}

private fun finish(chase: Chase, runnerMs: Long): Cue {
  val aheadSec = chase.distanceM / 1_000 * chase.paceSecPerKm - (runnerMs / 1_000).toInt()
  val result =
    when {
      aheadSec > 0 -> "Kamu ${spellDuration(aheadSec * 1_000L)} lebih cepat dari Kilo."
      aheadSec < 0 -> "Kilo sampai ${spellDuration(-aheadSec * 1_000L)} lebih dulu."
      else -> "Kamu dan Kilo sampai bersamaan."
    }
  val distance = spellDistance(chase.distanceM).replaceFirstChar { it.uppercase() }
  return Cue("$distance selesai, ${spellDuration(runnerMs)}. $result", Buzz.DONE)
}

/** GPS is too rough at the start to say who leads. */
private const val TELLING_FROM_M = 100
private const val CLEARLY_AHEAD_M = 5
private const val SIDE_BY_SIDE_M = 2
private const val WARN_MS = 10_000L
private const val WARN_FROM_MS = 30_000L
