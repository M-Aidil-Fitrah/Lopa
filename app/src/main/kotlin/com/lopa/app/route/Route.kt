package com.lopa.app.route

import com.lopa.app.record.distanceM
import kotlin.math.atan2
import kotlin.math.cos

/** One spot on a route. [segment] goes up after every pause. */
data class RoutePoint(val segment: Int, val lat: Double, val lon: Double)

/** The lines to draw. They do not join across a pause. */
fun List<RoutePoint>.lines(): List<List<RoutePoint>> {
  val lines = mutableListOf<MutableList<RoutePoint>>()
  for (point in this) {
    if (lines.lastOrNull()?.last()?.segment == point.segment) lines.last() += point
    else lines += mutableListOf(point)
  }
  return lines
}

/** Where the runner is going, in degrees from north, or null while standing still. */
fun headingOf(route: List<RoutePoint>): Float? {
  val now = route.lastOrNull() ?: return null
  val before =
    route.asReversed().take(LOOK_BACK_POINTS).firstOrNull {
      distanceM(it.lat, it.lon, now.lat, now.lon) >= LOOK_BACK_M
    } ?: return null
  val east = (now.lon - before.lon) * cos(Math.toRadians(now.lat))
  val degrees = Math.toDegrees(atan2(east, now.lat - before.lat))
  return ((degrees + 360) % 360).toFloat()
}

/** GPS wobbles by a few metres, so the direction comes from a somewhat longer stretch. */
private const val LOOK_BACK_M = 15.0
private const val LOOK_BACK_POINTS = 30
