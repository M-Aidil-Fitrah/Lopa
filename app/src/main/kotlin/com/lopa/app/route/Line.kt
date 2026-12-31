package com.lopa.app.route

import com.lopa.app.record.distanceM
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * The route as a short text, in the encoding that maps know as a polyline: a metre precise, with a
 * space for every pause.
 */
fun List<RoutePoint>.toText(): String = buildString {
  this@toText.lines().forEachIndexed { i, line ->
    if (i > 0) append(' ')
    var lat = 0
    var lon = 0
    for (point in line) {
      val toLat = (point.lat * PRECISION).roundToInt()
      val toLon = (point.lon * PRECISION).roundToInt()
      put(toLat - lat)
      put(toLon - lon)
      lat = toLat
      lon = toLon
    }
  }
}

/** Reads what [toText] wrote. A text that is not a route gives none. */
fun routeOf(text: String): List<RoutePoint> {
  val route = mutableListOf<RoutePoint>()
  text.split(' ').filter { it.isNotEmpty() }.forEachIndexed { segment, line ->
    var at = 0
    fun next(): Int? {
      var value = 0
      var shift = 0
      while (at < line.length && shift < 32) {
        val five = line[at++].code - FIRST_CHARACTER
        if (five !in 0..63) return null
        value = value or ((five and 31) shl shift)
        if (five < 32) return if (value and 1 == 1) (value shr 1).inv() else value shr 1
        shift += 5
      }
      return null
    }
    var lat = 0
    var lon = 0
    while (at < line.length) {
      lat += next() ?: return emptyList()
      lon += next() ?: return emptyList()
      if (lat !in -90 * PRECISION..90 * PRECISION || lon !in -180 * PRECISION..180 * PRECISION) {
        return emptyList()
      }
      route += RoutePoint(segment, lat.toDouble() / PRECISION, lon.toDouble() / PRECISION)
    }
  }
  return route
}

private fun StringBuilder.put(number: Int) {
  var rest = if (number < 0) (number shl 1).inv() else number shl 1
  while (rest >= 32) {
    append(((rest and 31 or 32) + FIRST_CHARACTER).toChar())
    rest = rest shr 5
  }
  append((rest + FIRST_CHARACTER).toChar())
}

private const val PRECISION = 100_000
private const val FIRST_CHARACTER = 63

/** The same route with only the points that it needs to stay within [toleranceM] of the original. */
fun List<RoutePoint>.thin(toleranceM: Double): List<RoutePoint> =
  lines().flatMap { line ->
    if (line.size < 3) return@flatMap line
    val keep = BooleanArray(line.size)
    keep[0] = true
    keep[line.lastIndex] = true
    val open = ArrayDeque(listOf(0 to line.lastIndex))
    while (open.isNotEmpty()) {
      val (from, to) = open.removeLast()
      var farthest = -1
      var away = toleranceM
      for (i in from + 1 until to) {
        val d = awayFrom(line[from], line[to], line[i])
        if (d > away) {
          away = d
          farthest = i
        }
      }
      if (farthest < 0) continue
      keep[farthest] = true
      open += from to farthest
      open += farthest to to
    }
    line.filterIndexed { i, _ -> keep[i] }
  }

/** Without the jumps across pauses. */
fun List<RoutePoint>.lengthM(): Double =
  zipWithNext { a, b -> if (a.segment == b.segment) distanceM(a.lat, a.lon, b.lat, b.lon) else 0.0 }.sum()

/** How far [point] is from the closest part of [route], in metres. */
fun awayFrom(route: List<RoutePoint>, point: RoutePoint): Double =
  route.lines().minOfOrNull { line ->
    if (line.size == 1) awayFrom(line[0], line[0], point)
    else line.zipWithNext { a, b -> awayFrom(a, b, point) }.min()
  } ?: Double.POSITIVE_INFINITY

private fun awayFrom(from: RoutePoint, to: RoutePoint, point: RoutePoint): Double {
  // On a small patch the earth is flat.
  val east = METRES_PER_DEGREE_LON * cos(Math.toRadians(point.lat))
  val ax = (from.lon - point.lon) * east
  val ay = (from.lat - point.lat) * METRES_PER_DEGREE_LAT
  val dx = (to.lon - from.lon) * east
  val dy = (to.lat - from.lat) * METRES_PER_DEGREE_LAT
  val square = dx * dx + dy * dy
  val share = if (square == 0.0) 0.0 else (-(ax * dx + ay * dy) / square).coerceIn(0.0, 1.0)
  return hypot(ax + share * dx, ay + share * dy)
}

internal const val METRES_PER_DEGREE_LAT = 110_574.0
internal const val METRES_PER_DEGREE_LON = 111_320.0
