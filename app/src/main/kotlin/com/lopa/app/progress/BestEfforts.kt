package com.lopa.app.progress

import com.lopa.app.data.Checkpoint
import com.lopa.app.data.PointEntity
import com.lopa.app.data.RaceDistance
import com.lopa.app.record.GpsPoint
import com.lopa.app.record.MAX_ACCURACY_M
import com.lopa.app.record.PointFilter
import kotlin.math.roundToLong

/**
 * The shortest moving time over every race distance, anywhere in a recording. Parts with much rest
 * or without GPS do not count, and a recording with a kilometre that nobody can run has none.
 */
fun bestEfforts(points: List<PointEntity>, totals: Checkpoint): Map<RaceDistance, Long> {
  if (points.isEmpty()) return emptyMap()
  val seen = way(points, totals.movingMs.toDouble())
  val way = seen.matching(anchors(seen, totals))
  val best =
    RaceDistance.entries.mapNotNull { distance -> way.fastest(distance.meters)?.let { distance to it } }
  if (best.any { (distance, ms) -> ms < distance.meters * FASTEST_MS_PER_M }) return emptyMap()
  return best.associate { (distance, ms) -> distance to ms.roundToLong() }
}

/** A moment of the run. [lostMs] and [restMs] add up the time without GPS and the time standing. */
private class Moment(
  val movingMs: Double,
  val meters: Double,
  val lostMs: Double,
  val restMs: Double,
)

private fun between(a: Moment, b: Moment, part: Double) =
  Moment(
    a.movingMs + (b.movingMs - a.movingMs) * part,
    a.meters + (b.meters - a.meters) * part,
    a.lostMs + (b.lostMs - a.lostMs) * part,
    a.restMs + (b.restMs - a.restMs) * part,
  )

private class Way(val moments: List<Moment>) {

  private fun at(movingMs: Double): Moment {
    val next = moments.indexOfFirst { it.movingMs >= movingMs }
    if (next == -1) return moments.last()
    if (next == 0 || moments[next].movingMs == movingMs) return moments[next]
    val a = moments[next - 1]
    val b = moments[next]
    return between(a, b, (movingMs - a.movingMs) / (b.movingMs - a.movingMs))
  }

  /**
   * GPS alone measures a little differently than the tracker did. This makes the distance agree
   * with [anchors], where time and distance are known. What the tracker counted without GPS is
   * spread evenly over the time without GPS.
   */
  fun matching(anchors: List<Pair<Double, Double>>): Way {
    val matched = mutableListOf<Moment>()
    anchors.zipWithNext { (fromMs, fromM), (toMs, toM) ->
      val from = at(fromMs)
      val to = at(toMs)
      val total = toM - fromM
      val seen = to.meters - from.meters
      val lost = to.lostMs - from.lostMs
      val inside = moments.filter { it.movingMs > fromMs && it.movingMs < toMs }
      (listOf(from) + inside + to).forEach {
        val part =
          when {
            lost > 0 && total >= seen ->
              it.meters - from.meters + (total - seen) * (it.lostMs - from.lostMs) / lost
            seen > 0 -> (it.meters - from.meters) * total / seen
            else -> total * (it.movingMs - fromMs) / (toMs - fromMs).coerceAtLeast(1.0)
          }
        matched += Moment(it.movingMs, fromM + part, it.lostMs, it.restMs)
      }
    }
    return Way(matched)
  }

  /** The shortest time over [length] metres starts or ends at one of the moments. */
  fun fastest(length: Double): Double? {
    if (moments.last().meters < length - ROUNDING_M) return null
    var best: Double? = null
    fun consider(from: Moment, to: Moment) {
      val ms = to.movingMs - from.movingMs
      if (ms <= 0 || ms >= (best ?: Double.MAX_VALUE)) return
      if (to.lostMs - from.lostMs > ms * MOST_LOST) return
      if (to.restMs - from.restMs > ms * MOST_REST) return
      best = ms
    }
    var next = 0
    for (from in moments) {
      val target = from.meters + length - ROUNDING_M
      while (next < moments.size && moments[next].meters < target) next++
      if (next == moments.size) break
      consider(from, crossing(next, target))
    }
    var start = 0
    for (to in moments) {
      val target = to.meters - length + ROUNDING_M
      if (target < 0) continue
      while (start + 1 < moments.size && moments[start + 1].meters <= target) start++
      consider(if (start + 1 < moments.size) crossing(start + 1, target) else moments[start], to)
    }
    return best
  }

  private fun crossing(next: Int, meters: Double): Moment {
    if (next == 0) return moments[0]
    val a = moments[next - 1]
    val b = moments[next]
    return between(a, b, ((meters - a.meters) / (b.meters - a.meters)).coerceIn(0.0, 1.0))
  }
}

/** The distance that GPS saw, without what lies between two points that are far apart in time. */
private fun way(points: List<PointEntity>, movingMs: Double): Way {
  val filter = PointFilter()
  val moments = mutableListOf<Moment>()
  var segment = points.first().segment
  var last = Moment(0.0, 0.0, 0.0, 0.0)
  moments += last
  val firstRest = points.first().let { it.wallMs - it.movingMs }
  for (p in points) {
    if (p.accuracyM > MAX_ACCURACY_M) continue
    if (p.segment != segment) filter.resetAnchor()
    segment = p.segment
    val ms = maxOf(p.movingMs.toDouble(), last.movingMs)
    val rest = maxOf((p.wallMs - p.movingMs - firstRest).toDouble(), last.restMs)
    val lost = if (ms - last.movingMs > LOST_AFTER_MS) ms - last.movingMs else 0.0
    val added = filter.add(p.toGpsPoint())
    val here = Moment(ms, last.meters + if (lost > 0) 0.0 else added, last.lostMs + lost, rest)
    val broken = lost > 0 || rest - last.restMs > REST_MS
    if (broken && moments.last() !== last) moments += last
    // Small steps wait for the next one that counts, or the runner would seem to stand still.
    if (broken || added > 0) moments += here
    last = here
  }
  val rest = movingMs - last.movingMs
  if (rest > LOST_AFTER_MS && moments.last() !== last) moments += last
  if (rest > 0) {
    val lost = if (rest > LOST_AFTER_MS) rest else 0.0
    moments += Moment(movingMs, last.meters, last.lostMs + lost, last.restMs)
  }
  return Way(moments)
}

/** Moving time and distance at the start, after every kilometre and at the end. */
private fun anchors(way: Way, totals: Checkpoint): List<Pair<Double, Double>> {
  var ms = 0L
  val kilometres =
    totals.splits.map { split ->
      ms += split.movingMs
      ms.toDouble() to split.km * 1_000.0
    }
  // The tracker adds the rest of a gap at the moment GPS is back, so that time says little.
  val known = kilometres.filterNot { (at, _) -> way.isLostAt(at) }
  val end = maxOf(totals.movingMs, ms).toDouble() to totals.distanceM
  return listOf(0.0 to 0.0) + known.filter { it.first < end.first } + end
}

private fun Way.isLostAt(movingMs: Double) =
  moments.zipWithNext().any { (a, b) ->
    b.lostMs > a.lostMs && movingMs > a.movingMs && movingMs <= b.movingMs + JUST_BACK_MS
  }

private fun PointEntity.toGpsPoint() =
  GpsPoint(elapsedMs = wallMs, wallMs, lat, lon, altM, accuracyM, speedMps)

/** Raise this when the results change, so older recordings are looked at again. */
const val BEST_EFFORTS_VERSION = 1

private const val LOST_AFTER_MS = 10_000
private const val JUST_BACK_MS = 1_000
private const val REST_MS = 1_000
private const val ROUNDING_M = 0.01
internal const val MOST_REST = .15
private const val MOST_LOST = .15
/** 2:10 per kilometre. */
private const val FASTEST_MS_PER_M = 130.0
