package com.lopa.app.progress

import com.lopa.app.data.ActivityType
import com.lopa.app.data.Effort
import com.lopa.app.data.RaceDistance
import com.lopa.app.data.RecordingEntity
import kotlin.math.pow
import kotlin.math.roundToLong

/** The fastest effort over every distance that has one. A tie in whole seconds changes nothing. */
fun recordsOf(efforts: List<Effort>): Map<RaceDistance, Effort> =
  efforts
    .groupBy { it.distance }
    .mapValues { (_, all) -> all.minWith(compareBy({ it.movingMs / 1000 }, { it.startedAtMs })) }

/** A record that one run holds. [beforeMs] is the record it broke, or null when it was the first. */
data class HeldRecord(val distance: RaceDistance, val movingMs: Long, val beforeMs: Long?)

/** The records that [recordingId] holds, longest distance first. */
fun recordsOf(efforts: List<Effort>, recordingId: String): List<HeldRecord> =
  recordsOf(efforts)
    .values
    .filter { it.recordingId == recordingId }
    .sortedByDescending { it.distance }
    .map { held ->
      val before = efforts.filter { it.distance == held.distance && it.startedAtMs < held.startedAtMs }
      HeldRecord(held.distance, held.movingMs, before.minOfOrNull { it.movingMs })
    }

/** What the runs of the last four weeks say about racing 5 and 10 kilometres now. */
fun estimates(
  efforts: List<Effort>,
  runs: List<RecordingEntity>,
  nowMs: Long,
): Map<RaceDistance, Long> {
  val sinceMs = nowMs - ESTIMATE_FROM_MS
  val recent = efforts.filter { it.startedAtMs >= sinceMs }
  // A ride has no efforts, and says nothing about running.
  val running = recent.map { it.recordingId }.toSet()
  val whole = runs.filter { it.id in running && it.activity == ActivityType.RUN && !it.restedMuch() }
  val known =
    recent.map { it.distance.meters to it.movingMs } + whole.map { it.distanceM to it.movingMs }
  val telling = known.filter { (meters, _) -> meters >= SHORTEST_TELLING_M }
  if (telling.isEmpty()) return emptyMap()
  return listOf(RaceDistance.FIVE_KM, RaceDistance.TEN_KM).associateWith { distance ->
    telling.minOf { (meters, ms) -> ms * (distance.meters / meters).pow(FATIGUE) }.roundToLong()
  }
}

private fun RecordingEntity.restedMuch() =
  (endedAtMs ?: startedAtMs) - startedAtMs - movingMs > movingMs * MOST_REST

/** Riegel's formula: twice the distance takes a little more than twice the time. */
private const val FATIGUE = 1.06
private const val SHORTEST_TELLING_M = 3_000.0
private const val ESTIMATE_FROM_MS = 28 * 86_400_000L

/** The longest record that was broken in the last seven days. A first time breaks nothing. */
fun newRecord(efforts: List<Effort>, nowMs: Long): Effort? =
  recordsOf(efforts)
    .values
    .filter { nowMs - it.startedAtMs <= NEW_FOR_MS }
    .filter { new ->
      efforts.any { it.distance == new.distance && it.startedAtMs < new.startedAtMs }
    }
    .maxByOrNull { it.distance }

private const val NEW_FOR_MS = 7 * 86_400_000L
