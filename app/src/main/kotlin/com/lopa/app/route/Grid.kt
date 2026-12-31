package com.lopa.app.route

import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor

/** Divides the world in squares of [sizeM], good enough for comparing ways near [latitude]. */
internal class Grid(latitude: Double, private val sizeM: Double) {
  private val east = METRES_PER_DEGREE_LON * cos(Math.toRadians(latitude))

  fun cell(point: RoutePoint): Long =
    cell(
      floor(point.lat * METRES_PER_DEGREE_LAT / sizeM).toInt(),
      floor(point.lon * east / sizeM).toInt(),
    )

  /** Calls [each] with [cell] and the eight around it. */
  inline fun around(cell: Long, each: (Long) -> Unit) {
    val north = (cell shr 32).toInt()
    val east = cell.toInt()
    for (n in north - 1..north + 1) for (e in east - 1..east + 1) each(cell(n, e))
  }

  fun cell(north: Int, east: Int) = (north.toLong() shl 32) or (east.toLong() and 0xffffffffL)
}

/** Points at most [everyM] apart along one line, with the corners of the line among them. */
internal fun List<RoutePoint>.sampled(everyM: Double): List<RoutePoint> {
  val samples = mutableListOf(first())
  for (i in 1..lastIndex) {
    val from = this[i - 1]
    val to = this[i]
    val steps = ceil(listOf(from, to).lengthM() / everyM).toInt().coerceAtLeast(1)
    for (step in 1..steps) {
      val share = step.toDouble() / steps
      samples +=
        RoutePoint(
          from.segment,
          from.lat + (to.lat - from.lat) * share,
          from.lon + (to.lon - from.lon) * share,
        )
    }
  }
  return samples
}
