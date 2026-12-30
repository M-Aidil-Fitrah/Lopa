package com.lopa.app.history

import com.lopa.app.data.Split
import com.lopa.app.format.paceSecPerKm

/** One row of the pace chart. [km] is null for what is left after the last full kilometre. */
data class PaceBar(val km: Int?, val meters: Double, val paceSecPerKm: Int, val fill: Float)

/** The faster, the longer: the fastest kilometre fills the row. */
fun paceBars(splits: List<Split>, distanceM: Double, movingMs: Long): List<PaceBar> {
  val restM = distanceM - splits.size * KILOMETRE_M
  val restPace = paceSecPerKm(restM, movingMs - splits.sumOf { it.movingMs })
  val rows =
    splits.map { Triple(it.km as Int?, KILOMETRE_M, (it.movingMs / 1000).toInt()) } +
      listOfNotNull(restPace?.let { Triple(null, restM, it) })
  val fastest = rows.minOfOrNull { it.third } ?: return emptyList()
  val range = (rows.maxOf { it.third } - fastest).coerceAtLeast(SMALLEST_RANGE_S)
  return rows.map { (km, meters, pace) ->
    PaceBar(km, meters, pace, fill = 1f - (1f - SHORTEST_BAR) * (pace - fastest) / range)
  }
}

private const val KILOMETRE_M = 1000.0
/** The length of the bar of the slowest kilometre. */
const val SHORTEST_BAR = 0.25f

/** Differences of a few seconds stay small on screen. */
private const val SMALLEST_RANGE_S = 30
