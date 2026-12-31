package com.lopa.app.route

import androidx.collection.MutableLongIntMap
import androidx.collection.MutableLongSet
import kotlin.math.ln
import kotlin.math.roundToInt

/** A stretch of road. [share] tells how often it was used, from 0 for once to 1 for the most. */
data class HeatLine(val route: List<RoutePoint>, val share: Float)

/**
 * All [routes] on one map. Every road is drawn once, however often it was used, because a pile of
 * lines a few metres apart says less than one line with a colour. Coldest first, so that a hot road
 * lies on top.
 */
fun heatOf(routes: List<List<RoutePoint>>): List<HeatLine> {
  val latitude = routes.firstOrNull { it.isNotEmpty() }?.first()?.lat ?: return emptyList()
  val grid = Grid(latitude, CELL_M)
  val sampled = routes.map { route -> route.lines().map { it.sampled(SAMPLE_M) } }

  val visits = MutableLongIntMap()
  for (lines in sampled) {
    val visited = MutableLongSet()
    for (line in lines) {
      var before = 0L
      for (point in line) {
        val cell = grid.cell(point)
        if (cell != before) grid.around(cell, visited::add)
        before = cell
      }
    }
    visited.forEach { visits[it] = visits.getOrDefault(it, 0) + 1 }
  }

  val drawn = MutableLongSet()
  val heat = mutableListOf<HeatLine>()
  var most = LEAST_FOR_FULL_HEAT
  visits.forEachValue { most = maxOf(most, it) }
  for (lines in sampled) {
    for (line in lines) {
      val cells = LongArray(line.size) { grid.cell(line[it]) }
      val isNew = BooleanArray(line.size)
      for (i in line.indices) {
        isNew[i] = cells[i] !in drawn
        // Behind the runner, so that a later lap or the way back is not drawn again.
        if (i >= BEHIND) grid.around(cells[i - BEHIND], drawn::add)
      }
      for (i in maxOf(0, line.size - BEHIND) until line.size) grid.around(cells[i], drawn::add)
      isNew.smooth(SHORT_GAP)
      val levels = IntArray(line.size) { levelOf(visits.getOrDefault(cells[it], 1), most) }
      levels.smooth(SHORT_CHANGE)
      heat += stretches(line, isNew, levels)
    }
  }
  return heat.sortedBy { it.share }
}

private fun stretches(
  line: List<RoutePoint>,
  isNew: BooleanArray,
  levels: IntArray,
): List<HeatLine> {
  val stretches = mutableListOf<HeatLine>()
  var from = 0
  while (from < line.size) {
    var to = from
    while (to < line.lastIndex && isNew[to + 1] == isNew[from] && levels[to + 1] == levels[from]) to++
    if (isNew[from]) {
      // One point more on both sides, so that it joins what it came from.
      val start = if (from > 0 && !isNew[from - 1]) from - 1 else from
      val end = minOf(to + 1, line.lastIndex)
      val stretch = line.subList(start, end + 1)
      if (stretch.size > 1) stretches += HeatLine(stretch.thin(THIN_M), levels[from].toFloat() / LEVELS)
    }
    from = to + 1
  }
  return stretches
}

private fun levelOf(visits: Int, most: Int) =
  (ln(visits.toDouble()) / ln(most.toDouble()) * LEVELS).roundToInt().coerceIn(0, LEVELS)

/** Drops changes that last at most [short], first the gaps and then the specks. */
private fun BooleanArray.smooth(short: Int) {
  for (value in listOf(false, true)) {
    var from = 0
    while (from < size) {
      var to = from
      while (to < lastIndex && this[to + 1] == this[from]) to++
      val inside = from > 0 && to < lastIndex
      if (this[from] == value && to - from < short && (inside || value) && to - from < lastIndex) {
        fill(!value, from, to + 1)
      }
      from = to + 1
    }
  }
}

/** A level that lasts at most [short] takes the one before it. */
private fun IntArray.smooth(short: Int) {
  var from = 0
  while (from < size) {
    var to = from
    while (to < lastIndex && this[to + 1] == this[from]) to++
    if (from > 0 && to - from < short) fill(this[from - 1], from, to + 1)
    from = to + 1
  }
}

private const val SAMPLE_M = 10.0
private const val CELL_M = 14.0

/** The runner has left the squares around a sample after this many more. */
private const val BEHIND = 5
private const val SHORT_GAP = 4
private const val SHORT_CHANGE = 5
private const val THIN_M = 2.0
private const val LEVELS = 8

/** Twice on the same road is not yet the hottest there can be. */
private const val LEAST_FOR_FULL_HEAT = 5
