package com.lopa.app.share

import com.lopa.app.data.PointEntity
import com.lopa.app.data.RecordingEntity
import com.lopa.app.record.distanceM
import com.lopa.app.route.RoutePoint

/** The points that may leave the phone. */
fun shareable(recording: RecordingEntity, points: List<PointEntity>): List<PointEntity> =
  if (!recording.hidesStart) points
  else points.slice(shownPart(points.map { RoutePoint(it.segment, it.lat, it.lon) }))

fun shareableRoute(recording: RecordingEntity, route: List<RoutePoint>): List<RoutePoint> =
  if (recording.hidesStart) route.withoutStart() else route

/** Without the first 200 metres, and without the end where it leads back to the same place. */
fun List<RoutePoint>.withoutStart(): List<RoutePoint> = slice(shownPart(this))

private fun shownPart(route: List<RoutePoint>): IntRange {
  val start = route.firstOrNull() ?: return IntRange.EMPTY
  fun isAway(at: RoutePoint) = distanceM(start.lat, start.lon, at.lat, at.lon) >= HIDDEN_M
  val firstAway = route.indexOfFirst(::isAway)
  if (firstAway >= 0) return firstAway..route.indexOfLast(::isAway)
  // On a small track every spot is close to the start. The laps between do not give it away.
  val first = route.firstAfter(HIDDEN_M) ?: return IntRange.EMPTY
  val last = route.asReversed().firstAfter(HIDDEN_M) ?: return IntRange.EMPTY
  return first..route.lastIndex - last
}

/** The first point that is at least [meters] along the way. */
private fun List<RoutePoint>.firstAfter(meters: Double): Int? {
  var gone = 0.0
  for (i in 1..lastIndex) {
    val a = this[i - 1]
    val b = this[i]
    if (a.segment == b.segment) gone += distanceM(a.lat, a.lon, b.lat, b.lon)
    if (gone >= meters) return i
  }
  return null
}

private const val HIDDEN_M = 200.0
