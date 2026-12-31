package com.lopa.app.progress

import com.lopa.app.data.ActivityType
import com.lopa.app.data.Effort
import com.lopa.app.data.RaceDistance
import com.lopa.app.data.RecordingEntity
import java.time.Instant
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime

/** Something the runner did, or may do next. */
sealed interface Badge {
  /** The start of the recording that earned it. Null while it is still ahead. */
  val earnedAtMs: Long?

  /** How much of it is done. */
  val share: Double

  val isNear: Boolean
    get() = earnedAtMs == null && share >= NEAR

  /** The first run over [distance]. */
  data class First(
    val distance: RaceDistance,
    val farthestM: Double,
    override val earnedAtMs: Long?,
  ) : Badge {
    override val share = farthestM / distance.meters
  }

  /** The record over [distance]. */
  data class Best(
    val distance: RaceDistance,
    val movingMs: Long,
    override val earnedAtMs: Long,
  ) : Badge {
    override val share = 1.0
  }

  /** Runs that started before [EARLY]. */
  data class Early(val runs: Int, override val earnedAtMs: Long?) : Badge {
    override val share = runs.toDouble() / EARLY_RUNS
  }

  data class FirstWalk(val farthestM: Double, override val earnedAtMs: Long?) : Badge {
    override val share = farthestM / LONG_WALK_M
  }

  /** Running [BIG_MONTH_M] between the first and the last day of a month. */
  data class BigMonth(val bestM: Double, override val earnedAtMs: Long?) : Badge {
    override val share = bestM / BIG_MONTH_M
  }

  /** A goal of the runner. [leftMs] is null while the distance was never run. */
  data class Under(
    val goal: TimeGoal,
    val leftMs: Long?,
    override val earnedAtMs: Long?,
  ) : Badge {
    // The last seconds are the hardest ones.
    override val share = if (leftMs == null) 0.0 else 1 - 5.0 * leftMs / goal.movingMs
  }
}

val EARLY: LocalTime = LocalTime.of(5, 30)
const val EARLY_RUNS = 5
const val LONG_WALK_M = 10_000.0
const val BIG_MONTH_M = 100_000.0
private const val NEAR = .8

/**
 * Every badge, with the ones that were earned first. They are worked out again each time, so runs
 * that come from a watch count as well. [efforts] has the oldest run first.
 */
fun badgesOf(
  recordings: List<RecordingEntity>,
  efforts: List<Effort>,
  goals: List<TimeGoal>,
  zone: ZoneId,
): List<Badge> {
  val (runs, walks) = recordings.sortedBy { it.startedAtMs }.partition { it.activity == ActivityType.RUN }
  val farthestM = runs.maxOfOrNull { it.distanceM } ?: 0.0
  val records = recordsOf(efforts)
  val races = listOf(RaceDistance.FIVE_KM, RaceDistance.TEN_KM, RaceDistance.HALF_MARATHON)
  val early = runs.filter { it.start(zone).toLocalTime() < EARLY }
  val all =
    races.map { distance ->
      // A run without a track has no efforts, but it was run all the same.
      val timed = efforts.firstOrNull { it.distance == distance }?.startedAtMs
      val whole = runs.firstOrNull { it.distanceM >= distance.meters }?.startedAtMs
      Badge.First(distance, farthestM, listOfNotNull(timed, whole).minOrNull())
    } +
      (races + RaceDistance.ONE_KM).mapNotNull { distance ->
        records[distance]?.let { Badge.Best(distance, it.movingMs, it.startedAtMs) }
      } +
      Badge.Early(early.size, early.getOrNull(EARLY_RUNS - 1)?.startedAtMs) +
      Badge.FirstWalk(
        walks.maxOfOrNull { it.distanceM } ?: 0.0,
        walks.firstOrNull { it.distanceM >= LONG_WALK_M }?.startedAtMs,
      ) +
      bigMonth(runs, zone) +
      goals.map { goal ->
        val progress = progressOf(goal, efforts)
        val reached =
          efforts.firstOrNull { it.distance == goal.distance && it.movingMs / 1000 <= goal.movingMs / 1000 }
        Badge.Under(goal, progress.leftMs, reached?.startedAtMs)
      }
  return all.sortedBy { it.earnedAtMs == null }
}

/** [runs] has the oldest one first. */
private fun bigMonth(runs: List<RecordingEntity>, zone: ZoneId): Badge.BigMonth {
  val months = runs.groupBy { YearMonth.from(it.start(zone)) }.values
  val first =
    months.firstNotNullOfOrNull { month ->
      var meters = 0.0
      month.firstOrNull { run ->
        meters += run.distanceM
        meters >= BIG_MONTH_M
      }
    }
  return Badge.BigMonth(months.maxOfOrNull { month -> month.sumOf { it.distanceM } } ?: 0.0, first?.startedAtMs)
}

internal fun RecordingEntity.start(zone: ZoneId): ZonedDateTime = Instant.ofEpochMilli(startedAtMs).atZone(zone)
