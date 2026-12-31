package com.lopa.app.training

import com.lopa.app.data.ActivityType
import com.lopa.app.data.RaceDistance
import com.lopa.app.data.RecordingEntity
import com.lopa.app.history.date
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable

/**
 * Eight weeks towards a time over one distance. Only this lies in the database and on the server:
 * the sessions follow from it by fixed rules. [recordMs] and [longestM] are from the day it began.
 */
@Serializable
data class TrainingPlan(
  val distance: RaceDistance,
  val goalMs: Long,
  val recordMs: Long,
  val mondayEpochDay: Long,
  val longestM: Int,
) {
  val monday: LocalDate
    get() = LocalDate.ofEpochDay(mondayEpochDay)

  /** From 1 to [PLAN_WEEKS], or null before and after the plan. */
  fun weekOn(date: LocalDate): Int? =
    (Math.floorDiv(ChronoUnit.DAYS.between(monday, date), 7L).toInt() + 1).takeIf {
      it in 1..PLAN_WEEKS
    }

  /** What to do from Monday to Sunday. */
  fun sessions(week: Int): List<Session> {
    val rule = rules.getValue(distance)
    val longM = longRunM(rule, week)
    val racePace = racePace(week)
    val easyPace = nearest5(racePace * rule.easy)
    fun easy(meters: Int) = Session(SessionKind.EASY, meters, easyPace)
    fun walk(meters: Int) = Session(SessionKind.WALK, meters)
    val rest = Session(SessionKind.REST)
    fun intervals(repeats: Int): Session {
      val pace = nearest5(racePace * rule.fast)
      val workout =
        Intervals(repeats = repeats, repeatM = rule.repeatM, paceSecPerKm = pace, restSec = rule.restSec)
      return Session(SessionKind.INTERVALS, workout.distanceM, pace, workout)
    }
    val easyM = minOf(rule.easyM, half(longM * .7))
    if (week == PLAN_WEEKS) {
      val meters = (distance.meters / 1_000).roundToInt() * 1_000
      val pace = (goalMs / distance.meters).roundToInt()
      val race = Session(SessionKind.RACE, meters, pace, Chase(pace, meters))
      val short = half(easyM * .6)
      return listOf(easy(short), walk(3_000), intervals(3), rest, easy(short), rest, race)
    }
    val repeats = rule.repeats + MORE_REPEATS[week - 1]
    val tempoM = minOf(half(rule.tempoM * (1 + .05 * (week - 1)) * lighter(week)), half(longM * .7))
    val tempoPace = nearest5(racePace * rule.tempo)
    val tempo = Session(SessionKind.TEMPO, tempoM, tempoPace, Chase(tempoPace, whole(tempoM)))
    val long = Session(SessionKind.LONG, longM, easyPace)
    return listOf(easy(easyM), walk(4_000), long, rest, intervals(repeats), walk(4_000), tempo)
  }

  /** The pace over the distance goes evenly from the record to the goal. */
  private fun racePace(week: Int): Double {
    val from = recordMs / distance.meters
    val to = goalMs / distance.meters
    return from + (to - from) * (week - 1) / (PLAN_WEEKS - 1)
  }

  /** Starts from what the runner already does, and grows by a tenth in every week but the light one. */
  private fun longRunM(rule: Rule, week: Int): Int {
    val known = if (longestM > 0) longestM * 1.1 else rule.longFromM * .7
    val fromM = known.coerceIn(3_000.0, rule.longFromM.toDouble())
    val steps = if (week > LIGHT_WEEK) week - 2 else week - 1
    return half((fromM * 1.1.pow(steps)).coerceAtMost(rule.longToM.toDouble()) * lighter(week))
  }

  private fun lighter(week: Int) = if (week == LIGHT_WEEK) .75 else 1.0

  private companion object {
    const val LIGHT_WEEK = 4
    val MORE_REPEATS = listOf(0, 0, 1, -1, 1, 2, 2)
  }
}

const val PLAN_WEEKS = 8

enum class SessionKind {
  EASY,
  WALK,
  LONG,
  REST,
  INTERVALS,
  TEMPO,
  RACE,
}

data class Session(
  val kind: SessionKind,
  val distanceM: Int = 0,
  val paceSecPerKm: Int? = null,
  val workout: Workout? = null,
) {
  /** Hard sessions need a softer day after them. */
  val isHard: Boolean
    get() =
      kind == SessionKind.LONG ||
        kind == SessionKind.INTERVALS ||
        kind == SessionKind.TEMPO ||
        kind == SessionKind.RACE
}

enum class DayStatus {
  DONE,
  MISSED,
  TODAY,
  AHEAD,
}

/** One day of the plan. [recording] is the longest one that belongs to it. */
data class PlannedDay(
  val date: LocalDate,
  val week: Int,
  val session: Session,
  val status: DayStatus,
  val recording: RecordingEntity? = null,
)

/**
 * The seven days of [week], as they turned out until [today]. A hard session that was missed moves
 * to the next day, and pushes the ones behind it so that two of them never touch. What no longer
 * fits before Sunday is dropped instead of piled up.
 */
fun planWeek(
  plan: TrainingPlan,
  recordings: List<RecordingEntity>,
  today: LocalDate,
  zone: ZoneId,
  week: Int? = plan.weekOn(today),
): List<PlannedDay> {
  if (week == null) return emptyList()
  val monday = plan.monday.plusWeeks(week - 1L)
  val template = plan.sessions(week)
  val byDay = recordings.groupBy { it.date(zone) }
  val waiting = template.withIndex().filter { it.value.isHard }.toMutableList()
  var afterHard = false
  return template.mapIndexed { day, planned ->
    val date = monday.plusDays(day.toLong())
    val next = waiting.firstOrNull()?.takeIf { it.index <= day && !afterHard }
    val session =
      next?.value ?: if (planned.isHard) Session(SessionKind.REST) else planned
    val ofDay = byDay[date].orEmpty().filter { it.activity == session.activity }
    val done =
      if (session.kind == SessionKind.REST) date < today else session.isDoneBy(ofDay)
    val status =
      when {
        done -> DayStatus.DONE
        date < today -> DayStatus.MISSED
        date == today -> DayStatus.TODAY
        else -> DayStatus.AHEAD
      }
    if (next != null && status != DayStatus.MISSED) waiting.removeAt(0)
    afterHard = session.isHard && status != DayStatus.MISSED
    PlannedDay(date, week, session, status, ofDay.maxByOrNull { it.distanceM }.takeIf { done })
  }
}

/** The next run of the plan, today or later. */
fun nextSession(
  plan: TrainingPlan,
  recordings: List<RecordingEntity>,
  today: LocalDate,
  zone: ZoneId,
): PlannedDay? {
  val week = if (today < plan.monday) 1 else plan.weekOn(today) ?: return null
  return (week..minOf(week + 1, PLAN_WEEKS))
    .asSequence()
    .flatMap { planWeek(plan, recordings, today, zone, it) }
    .firstOrNull {
      (it.status == DayStatus.TODAY || it.status == DayStatus.AHEAD) &&
        it.session.kind != SessionKind.REST &&
        it.session.kind != SessionKind.WALK
    }
}

/** How many hard sessions of the week are done, and how many there are. */
fun hardDone(days: List<PlannedDay>): Pair<Int, Int> {
  val done = days.count { it.session.isHard && it.status == DayStatus.DONE }
  return done to if (days.firstOrNull()?.week == PLAN_WEEKS) 2 else 3
}

private val Session.activity: ActivityType
  get() = if (kind == SessionKind.WALK) ActivityType.WALK else ActivityType.RUN

private fun Session.isDoneBy(recordings: List<RecordingEntity>): Boolean =
  recordings.sumOf { it.distanceM } >= distanceM * MOSTLY ||
    (kind == SessionKind.INTERVALS && recordings.any { workoutOf(it.workout) is Intervals })

/** A session counts from this share of its distance. */
private const val MOSTLY = .6

/** Paces are the race pace times [easy], [tempo] and [fast]. */
private class Rule(
  val easyM: Int,
  val longFromM: Int,
  val longToM: Int,
  val tempoM: Int,
  val repeats: Int,
  val repeatM: Int,
  val restSec: Int,
  val easy: Double,
  val tempo: Double,
  val fast: Double,
)

private val rules =
  mapOf(
    RaceDistance.ONE_KM to Rule(3_000, 5_000, 7_000, 2_000, 6, 200, 60, 1.45, 1.25, 1.0),
    RaceDistance.FIVE_KM to Rule(5_000, 7_000, 10_000, 4_000, 5, 400, 90, 1.22, 1.05, .925),
    RaceDistance.TEN_KM to Rule(6_000, 9_000, 15_000, 5_000, 4, 800, 120, 1.18, 1.03, .93),
    RaceDistance.HALF_MARATHON to Rule(7_000, 12_000, 19_000, 6_000, 4, 1_000, 120, 1.12, .97, .92),
  )

private fun nearest5(value: Double): Int = (value / 5).roundToInt() * 5

private fun half(meters: Double): Int = (meters / 500).roundToInt() * 500

private fun whole(meters: Int): Int = (meters / 1_000.0).roundToInt().coerceAtLeast(1) * 1_000
