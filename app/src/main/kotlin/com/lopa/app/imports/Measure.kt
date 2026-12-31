package com.lopa.app.imports

import com.lopa.app.data.ActivityType
import com.lopa.app.data.Checkpoint
import com.lopa.app.data.PointEntity
import com.lopa.app.record.GpsPoint
import com.lopa.app.record.PointFilter
import com.lopa.app.record.SplitTracker
import com.lopa.app.record.distanceM
import kotlin.math.roundToInt

/** A foreign run in the figures of Lopa. [activity] is null when it is neither a run nor a walk. */
class MeasuredRun(
  val name: String?,
  val activity: ActivityType?,
  val startedAtMs: Long,
  val endedAtMs: Long,
  val totals: Checkpoint,
  /** Without the id of their recording. */
  val points: List<PointEntity>,
)

/**
 * Measures a run from another app the way Lopa measures its own: standing still and pauses do not
 * count, and are not kept. Null when there is no way in it.
 */
fun measure(run: ForeignRun): MeasuredRun? {
  val moments = run.points.inOrder()
  if (moments.size < 2) return null
  val moves = moves(moments)
  val distances = distances(moments)
  val steps = StepCount(moments)
  val filter = PointFilter()
  val splits = SplitTracker()
  val points = mutableListOf<PointEntity>()
  var distanceM = 0.0
  var movingMs = 0L
  var longestGapMs = 0L
  var segment = -1
  for (i in 1 until moments.size) {
    if (!moves[i - 1]) continue
    val from = moments[i - 1]
    val to = moments[i]
    if (i == 1 || !moves[i - 2]) {
      segment++
      filter.resetAnchor()
      from.toGpsPoint()?.let(filter::add)
      from.toPoint(segment, movingMs)?.let { points += it }
    }
    val tookMs = to.wallMs - from.wallMs
    longestGapMs = maxOf(longestGapMs, tookMs)
    steps.add(from, to, movingMs)
    movingMs += tookMs
    val filtered = to.toGpsPoint()?.let(filter::add) ?: 0.0
    distanceM += if (distances != null) distances[i] - distances[i - 1] else filtered
    splits.update(distanceM, movingMs, steps.total)
    to.toPoint(segment, movingMs)?.let { points += it }
  }
  if (distanceM < SHORTEST_M) return null
  val totals =
    Checkpoint(
      distanceM,
      movingMs,
      points.size,
      longestGapMs,
      steps.total ?: 0,
      splits.splits,
      rhythm = steps.minutes(),
    )
  return MeasuredRun(
    run.name,
    activity(run.sport, distanceM * 1_000 / movingMs),
    moments.first().wallMs,
    moments.last().wallMs,
    totals,
    points,
  )
}

private fun activity(sport: Sport?, metersPerSecond: Double): ActivityType? =
  when (sport) {
    Sport.RUN -> ActivityType.RUN
    Sport.WALK -> ActivityType.WALK
    Sport.OTHER -> null
    null ->
      when {
        metersPerSecond < WALKING_MPS -> ActivityType.WALK
        metersPerSecond < RUNNING_MPS -> ActivityType.RUN
        else -> null
      }
  }

private fun List<ForeignPoint>.inOrder(): List<ForeignPoint> {
  var lastMs = Long.MIN_VALUE
  return filter { point -> (point.wallMs > lastMs).also { if (it) lastMs = point.wallMs } }
}

/** What the watch measured by itself at every moment, or null when it did not. */
private fun distances(moments: List<ForeignPoint>): DoubleArray? {
  if (moments.none { (it.distanceM ?: 0.0) > 0 }) return null
  var known = moments.firstNotNullOf { it.distanceM }
  return DoubleArray(moments.size) {
    known = maxOf(known, moments[it].distanceM ?: known)
    known
  }
}

/** Whether the runner moved between every moment and the next. */
private fun moves(moments: List<ForeignPoint>): BooleanArray {
  val moves = BooleanArray(moments.size - 1) { !isPause(moments[it], moments[it + 1]) }
  var first = 0
  while (first < moments.size) {
    var last = first
    while (last < moves.size && moves[last] && metersBetween(moments[first], moments[last + 1]) <= SPOT_M) last++
    if (moments[last].wallMs - moments[first].wallMs >= STILL_MS) {
      val still = standing(moments, first, last)
      for (i in still.first until still.last) moves[i] = false
      first = last
    }
    first++
  }
  return moves
}

private fun isPause(from: ForeignPoint, to: ForeignPoint): Boolean {
  if (from.segment != to.segment) return true
  val tookMs = to.wallMs - from.wallMs
  if (tookMs <= STILL_MS) return false
  val meters = metersBetween(from, to).takeIf { it.isFinite() } ?: ((to.distanceM ?: return false) - (from.distanceM ?: return false))
  return meters * 1_000 / tookMs < SLOWEST_MPS
}

/** Leaves the last steps before stopping and the first ones after it out of a stay in one spot. */
private fun standing(moments: List<ForeignPoint>, first: Int, last: Int): IntRange {
  val stay = moments.subList(first, last + 1)
  val lat = stay.map { it.lat!! }.sorted()[stay.size / 2]
  val lon = stay.map { it.lon!! }.sorted()[stay.size / 2]
  val near = stay.indices.filter { distanceM(lat, lon, stay[it].lat!!, stay[it].lon!!) <= SPOT_M / 2 }
  return if (near.isEmpty()) first..first else first + near.first()..first + near.last()
}

/** Endlessly far when one of the places is not known, so that it is never the same spot. */
private fun metersBetween(a: ForeignPoint, b: ForeignPoint): Double {
  if (a.lat == null || a.lon == null || b.lat == null || b.lon == null) return Double.POSITIVE_INFINITY
  return distanceM(a.lat, a.lon, b.lat, b.lon)
}

/** Steps from the rhythm that a watch notes. */
private class StepCount(moments: List<ForeignPoint>) {
  private val known = moments.mapNotNull { it.cadence }.filter { it > 0 }
  /** Most watches count one leg. Nobody runs or walks with so few steps. */
  private val legs = if (known.isEmpty() || known.average() >= ONE_LEG_BELOW) 1 else 2
  private var counted = 0.0
  private val perMinute = mutableListOf<Double>()

  val total: Int?
    get() = if (known.isEmpty()) null else counted.roundToInt()

  fun add(from: ForeignPoint, to: ForeignPoint, movingMs: Long) {
    val steps = (to.cadence ?: from.cadence ?: 0) * legs * (to.wallMs - from.wallMs) / 60_000.0
    counted += steps
    val minute = (movingMs / 60_000).toInt()
    while (perMinute.size <= minute) perMinute += 0.0
    perMinute[minute] += steps
  }

  fun minutes(): List<Int> = if (known.isEmpty()) emptyList() else perMinute.map { it.roundToInt() }
}

private fun ForeignPoint.toGpsPoint(): GpsPoint? {
  if (lat == null || lon == null) return null
  return GpsPoint(wallMs, wallMs, lat, lon, altM, USUAL_ACCURACY_M, null)
}

private fun ForeignPoint.toPoint(segment: Int, movingMs: Long): PointEntity? {
  if (lat == null || lon == null) return null
  return PointEntity(0, "", segment, movingMs, wallMs, lat, lon, altM, USUAL_ACCURACY_M, null)
}

/** Files do not say how sure a place is. */
private const val USUAL_ACCURACY_M = 5f
private const val SPOT_M = 5.0
private const val STILL_MS = 10_000L
private const val SLOWEST_MPS = .5
private const val SHORTEST_M = 10.0
private const val WALKING_MPS = 2.0
private const val RUNNING_MPS = 6.0
private const val ONE_LEG_BELOW = 120
