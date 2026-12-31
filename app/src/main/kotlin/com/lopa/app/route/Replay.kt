package com.lopa.app.route

import com.lopa.app.data.PointEntity
import com.lopa.app.record.distanceM

/** Where the runner was at one moment of a recording. [after] is the last point before it. */
class Moment(val spot: RoutePoint, val distanceM: Double, val movingMs: Long, val after: Int)

/** Runs a recording again. Made with the function below, which knows whether there is a route. */
class Replay
internal constructor(
  private val route: List<RoutePoint>,
  private val times: LongArray,
  private val distances: DoubleArray,
  private val distanceM: Double,
  private val movingMs: Long,
) {
  /** The moment at [share] of the time, from 0 to 1. The end is exactly what was recorded. */
  fun at(share: Float): Moment {
    if (share >= 1f) return Moment(route.last(), distanceM, movingMs, route.lastIndex)
    val ms = (share.toDouble() * times.last()).toLong()
    val found = times.binarySearch(ms)
    // Of points at the same time, the ones after a pause are already the next stretch.
    val after = (if (found >= 0) found else -found - 2).coerceIn(0, route.lastIndex - 1)
    val a = route[after]
    val b = route[after + 1]
    val span = times[after + 1] - times[after]
    val part =
      when {
        a.segment != b.segment || span <= 0 -> 0.0
        else -> ((ms - times[after]).toDouble() / span).coerceIn(0.0, 1.0)
      }
    val spot = RoutePoint(a.segment, a.lat + (b.lat - a.lat) * part, a.lon + (b.lon - a.lon) * part)
    val meters = distances[after] + (distances[after + 1] - distances[after]) * part
    // Between the points of the route a little more was covered, such as without GPS.
    return Moment(spot, meters * distanceM / distances.last(), ms * movingMs / times.last(), after)
  }

  fun routeUntil(moment: Moment): List<RoutePoint> = route.subList(0, moment.after + 1) + moment.spot
}

/** Null when there is no route to follow. */
fun Replay(points: List<PointEntity>, distanceM: Double, movingMs: Long): Replay? {
  val route = points.map { RoutePoint(it.segment, it.lat, it.lon) }
  val times = LongArray(points.size) { points[it].movingMs - points[0].movingMs }
  val distances = DoubleArray(points.size)
  for (i in 1 until points.size) {
    val a = route[i - 1]
    val b = route[i]
    val step = if (a.segment == b.segment) distanceM(a.lat, a.lon, b.lat, b.lon) else 0.0
    distances[i] = distances[i - 1] + step
  }
  if (points.size < 2 || times.last() <= 0 || distances.last() <= 0) return null
  return Replay(route, times, distances, distanceM, movingMs)
}
