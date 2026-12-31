package com.lopa.app.training

import com.lopa.app.data.LapKind
import com.lopa.app.data.Split
import com.lopa.app.format.paceSecPerKm
import com.lopa.wire.wireJson
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlinx.serialization.SerialName
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable

/**
 * What a recording is meant to be, besides a run or a walk. It is kept with the recording as JSON,
 * so a name never changes and a new one needs a default.
 */
@Serializable sealed interface Workout

/** Fast repeats with rests between them. Zero leaves a part out. */
@Serializable
@SerialName("intervals")
data class Intervals(
  val warmUpM: Int = 1_000,
  val repeats: Int = 6,
  val repeatM: Int = 400,
  val paceSecPerKm: Int = 290,
  val restSec: Int = 90,
  val coolDownM: Int = 1_000,
) : Workout {
  val parts: List<Part>
    get() = buildList {
      if (warmUpM > 0) add(Part(LapKind.WARM_UP, meters = warmUpM))
      for (repeat in 1..repeats) {
        if (repeat > 1 && restSec > 0) add(Part(LapKind.REST, ms = restSec * 1_000L))
        add(Part(LapKind.REPEAT, meters = repeatM, repeat = repeat))
      }
      if (coolDownM > 0) add(Part(LapKind.COOL_DOWN, meters = coolDownM))
    }

  /** Without what is covered while resting. */
  val distanceM: Int
    get() = warmUpM + repeats * repeatM + coolDownM

  val repeatMs: Long
    get() = repeatM.toLong() * paceSecPerKm

  val estimateMinutes: Int
    get() {
      val easyMs = (warmUpM + coolDownM).toLong() * (paceSecPerKm + EASIER_SEC)
      val ms = repeats * repeatMs + (repeats - 1) * restSec * 1_000L + easyMs
      return (ms / 60_000.0).roundToInt()
    }

  private companion object {
    /** How much slower than the repeats a warm-up usually is. */
    const val EASIER_SEC = 65
  }
}

/** A race against Kilo, who runs [distanceM] at an even pace. */
@Serializable
@SerialName("chase")
data class Chase(val paceSecPerKm: Int, val distanceM: Int) : Workout {
  /** Where Kilo is, who waits at the finish. */
  fun kiloM(movingMs: Long): Double =
    (movingMs.toDouble() / paceSecPerKm).coerceAtMost(distanceM.toDouble())

  /** How far Kilo is ahead, or below zero how far behind. */
  fun gapM(runnerM: Double, movingMs: Long): Int = (kiloM(movingMs) - runnerM).roundToInt()

  /** The pace for the rest of the way to finish together with Kilo, or null when that is over. */
  fun catchUpPace(runnerM: Double, movingMs: Long): Int? {
    val leftM = distanceM - runnerM
    val leftMs = distanceM.toLong() * paceSecPerKm - movingMs
    return if (leftM <= 0 || leftMs <= 0) null else (leftMs / leftM).roundToInt()
  }

  /** When the runner finishes at the pace so far. */
  fun forecastMs(runnerM: Double, movingMs: Long): Long? =
    if (paceSecPerKm(runnerM, movingMs) == null) null
    else (movingMs / runnerM * distanceM).roundToLong()

  /** What the runner needed for the whole way, or null while it goes on. */
  fun finishMs(splits: List<Split>): Long? {
    val kilometres = distanceM / 1_000
    return if (splits.size < kilometres) null else splits.take(kilometres).sumOf { it.movingMs }
  }
}

/** A walk of at least this many steps. */
@Serializable @SerialName("steps") data class StepGoal(val steps: Int) : Workout

/** One stretch of [Intervals], which ends after [meters] or after [ms]. */
data class Part(
  val kind: LapKind,
  val meters: Int? = null,
  val ms: Long? = null,
  /** Counts from one, or zero when this is no repeat. */
  val repeat: Int = 0,
)

val Workout?.parts: List<Part>
  get() = (this as? Intervals)?.parts.orEmpty()

fun Workout.toJson(): String = wireJson.encodeToString(Workout.serializer(), this)

/** Null for a plain recording, and for something that only a newer version of the app knows. */
fun workoutOf(json: String?): Workout? =
  try {
    json?.let { wireJson.decodeFromString(Workout.serializer(), it) }
  } catch (_: SerializationException) {
    null
  }
