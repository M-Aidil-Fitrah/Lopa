package com.lopa.app.route

import androidx.collection.MutableFloatList
import androidx.collection.MutableIntList
import androidx.collection.MutableLongIntMap
import androidx.collection.MutableLongObjectMap
import java.util.PriorityQueue
import kotlin.math.hypot
import kotlin.math.roundToInt

/** A place on a road: on piece [edge], at [x] and [y] in units. */
internal class OnRoad(val edge: Int, val x: Double, val y: Double, val away: Double)

/**
 * Roads that are joined where they meet. A tile only has lines, and a line can end in the middle of
 * another one or cross it without a point there, so those places are found first.
 */
internal class RoadGraph(roads: List<Road>) {
  // Nodes.
  private val x = MutableIntList()
  private val y = MutableIntList()
  private val nodes = List(LEVELS) { MutableLongIntMap() }

  // Edges, each with the next edge of both its nodes.
  private val from = MutableIntList()
  private val to = MutableIntList()
  private val costs = MutableFloatList()
  private val edgesOf = MutableLongObjectMap<MutableIntList>()
  private val nearby = MutableLongObjectMap<MutableIntList>()
  private val island: IntArray
  private val mainland: Int

  init {
    val pieces = Pieces(roads)
    pieces.join()
    val ends = MutableLongObjectMap<MutableIntList>()
    roads.forEachIndexed { index, road ->
      val level = levelIndex(road.level)
      pieces.eachOf(index) { ax, ay, bx, by ->
        connect(node(ax, ay, level), node(bx, by, level), road.cost)
      }
      // A bridge starts where the road before it ends.
      val last = road.points.size - 2
      for (at in intArrayOf(0, last)) {
        val here = node(road.points[at], road.points[at + 1], level)
        ends.getOrPut(key(road.points[at], road.points[at + 1])) { MutableIntList() }.add(here)
      }
    }
    ends.forEachValue { all ->
      for (i in 1 until all.size) if (all[i] != all[0]) connect(all[0], all[i], 1f)
    }
    val island = IntArray(x.size) { it }
    fun find(node: Int): Int {
      var root = node
      while (island[root] != root) root = island[root]
      var at = node
      while (island[at] != root) at = island[at].also { island[at] = root }
      return root
    }
    for (edge in 0 until from.size) island[find(from[edge])] = find(to[edge])
    for (node in island.indices) island[node] = find(node)
    val size = DoubleArray(x.size)
    for (edge in 0 until from.size) size[island[from[edge]]] += length(edge)
    this.island = island
    mainland = size.indices.maxByOrNull { size[it] } ?: -1
    for (edge in 0 until from.size) {
      eachSquare(x[from[edge]], y[from[edge]], x[to[edge]], y[to[edge]]) {
        nearby.getOrPut(it) { MutableIntList() }.add(edge)
      }
    }
  }

  /** The closest road within [within] units, if possible one that leads somewhere. */
  fun closest(px: Double, py: Double, within: Double): OnRoad? {
    var best: OnRoad? = null
    var loose: OnRoad? = null
    val reach = (within / SQUARE).toInt() + 1
    val sx = Math.floorDiv(px.toInt(), SQUARE)
    val sy = Math.floorDiv(py.toInt(), SQUARE)
    for (ix in sx - reach..sx + reach) for (iy in sy - reach..sy + reach) {
      nearby[key(ix, iy)]?.forEach { edge ->
        val on = onto(edge, px, py)
        if (on.away <= within) {
          if (on.away < (loose?.away ?: Double.MAX_VALUE)) loose = on
          if (island[from[edge]] == mainland && on.away < (best?.away ?: Double.MAX_VALUE)) best = on
        }
      }
    }
    return best ?: loose
  }

  /** The easiest way between two places as x and y in turn, or null when no road joins them. */
  fun way(start: OnRoad, end: OnRoad): List<Pair<Double, Double>>? {
    val straight = listOf(start.x to start.y, end.x to end.y)
    val goals = intArrayOf(from[end.edge], to[end.edge])
    if (island[from[start.edge]] != island[goals[0]]) return null
    val cost = DoubleArray(x.size) { Double.MAX_VALUE }
    val before = IntArray(x.size) { -1 }
    val open = PriorityQueue<Open>()
    fun reach(node: Int, value: Double, via: Int) {
      if (value >= cost[node]) return
      cost[node] = value
      before[node] = via
      open += Open(node, value, value + hypot(x[node] - end.x, y[node] - end.y))
    }
    for (node in intArrayOf(from[start.edge], to[start.edge])) {
      reach(node, hypot(x[node] - start.x, y[node] - start.y) * costs[start.edge], -1)
    }
    var best =
      if (start.edge != end.edge) Double.MAX_VALUE
      else hypot(start.x - end.x, start.y - end.y) * costs[start.edge]
    var last = -1
    while (open.isNotEmpty()) {
      val here = open.poll()!!
      if (here.guess >= best) break
      if (here.cost > cost[here.node]) continue
      if (here.node in goals) {
        val whole = here.cost + hypot(x[here.node] - end.x, y[here.node] - end.y) * costs[end.edge]
        if (whole < best) {
          best = whole
          last = here.node
        }
      }
      edgesOf[here.node.toLong()]?.forEach { edge ->
        val next = if (from[edge] == here.node) to[edge] else from[edge]
        reach(next, here.cost + length(edge) * costs[edge], here.node)
      }
    }
    if (last < 0) return if (start.edge == end.edge) straight else null
    val way = mutableListOf(end.x to end.y)
    var node = last
    while (node >= 0) {
      way += x[node].toDouble() to y[node].toDouble()
      node = before[node]
    }
    way += start.x to start.y
    return way.asReversed()
  }

  private class Open(val node: Int, val cost: Double, val guess: Double) : Comparable<Open> {
    override fun compareTo(other: Open) = guess.compareTo(other.guess)
  }

  private fun onto(edge: Int, px: Double, py: Double): OnRoad {
    val ax = x[from[edge]].toDouble()
    val ay = y[from[edge]].toDouble()
    val dx = x[to[edge]] - ax
    val dy = y[to[edge]] - ay
    val square = dx * dx + dy * dy
    val share = if (square == 0.0) 0.0 else (((px - ax) * dx + (py - ay) * dy) / square).coerceIn(0.0, 1.0)
    val ox = ax + dx * share
    val oy = ay + dy * share
    return OnRoad(edge, ox, oy, hypot(px - ox, py - oy))
  }

  private fun length(edge: Int) =
    hypot((x[from[edge]] - x[to[edge]]).toDouble(), (y[from[edge]] - y[to[edge]]).toDouble())

  private fun node(px: Int, py: Int, level: Int): Int =
    nodes[level].getOrPut(key(px, py)) {
      x.add(px)
      y.add(py)
      x.size - 1
    }

  private fun connect(a: Int, b: Int, cost: Float) {
    if (a == b) return
    from.add(a)
    to.add(b)
    costs.add(cost)
    for (node in intArrayOf(a, b)) edgesOf.getOrPut(node.toLong()) { MutableIntList() }.add(from.size - 1)
  }
}

/** The straight pieces of all roads, and where they have to be cut because another one is there. */
private class Pieces(private val roads: List<Road>) {
  private val road = MutableIntList()
  private val at = MutableIntList()
  private val first = IntArray(roads.size + 1)
  private val cuts = MutableLongObjectMap<MutableList<Pair<Int, Int>>>()

  init {
    roads.forEachIndexed { index, it ->
      first[index] = road.size
      for (i in 0..it.points.size - 4 step 2) {
        road.add(index)
        at.add(i)
      }
    }
    first[roads.size] = road.size
  }

  fun join() {
    val squares = MutableLongObjectMap<MutableIntList>()
    for (piece in 0 until road.size) {
      eachSquare(ax(piece), ay(piece), bx(piece), by(piece)) {
        squares.getOrPut(it) { MutableIntList() }.add(piece)
      }
    }
    squares.forEachValue { near ->
      for (i in 0 until near.size) for (j in i + 1 until near.size) meet(near[i], near[j])
    }
  }

  /** Calls [each] with the ends of every part of road [index], in order. */
  inline fun eachOf(index: Int, each: (Int, Int, Int, Int) -> Unit) {
    for (piece in first[index] until first[index + 1]) {
      var x = ax(piece)
      var y = ay(piece)
      val here = cuts[piece.toLong()].orEmpty().sortedBy { (cx, cy) ->
        hypot((cx - ax(piece)).toDouble(), (cy - ay(piece)).toDouble())
      }
      for ((cx, cy) in here) {
        each(x, y, cx, cy)
        x = cx
        y = cy
      }
      each(x, y, bx(piece), by(piece))
    }
  }

  private fun meet(p: Int, q: Int) {
    if (roads[road[p]].level != roads[road[q]].level) return
    if (road[p] == road[q] && q - p in -1..1) return
    // Not even their boxes touch, which is so for most of them.
    if (
      maxOf(ax(p), bx(p)) + CLOSE < minOf(ax(q), bx(q)) ||
        maxOf(ax(q), bx(q)) + CLOSE < minOf(ax(p), bx(p)) ||
        maxOf(ay(p), by(p)) + CLOSE < minOf(ay(q), by(q)) ||
        maxOf(ay(q), by(q)) + CLOSE < minOf(ay(p), by(p))
    ) {
      return
    }
    var touched = false
    for ((one, other) in arrayOf(p to q, q to p)) {
      if (cutIfClose(one, ax(other), ay(other))) touched = true
      if (cutIfClose(one, bx(other), by(other))) touched = true
    }
    if (!touched) cross(p, q)
  }

  /** Cuts [piece] at a point of another road that lies on it. */
  private fun cutIfClose(piece: Int, px: Int, py: Int): Boolean {
    val dx = (bx(piece) - ax(piece)).toDouble()
    val dy = (by(piece) - ay(piece)).toDouble()
    val square = dx * dx + dy * dy
    if (square == 0.0) return false
    val share = (((px - ax(piece)) * dx + (py - ay(piece)) * dy) / square).coerceIn(0.0, 1.0)
    val away = hypot(px - ax(piece) - dx * share, py - ay(piece) - dy * share)
    if (away > CLOSE) return false
    cut(piece, px, py)
    return true
  }

  private fun cross(p: Int, q: Int) {
    val px = (bx(p) - ax(p)).toDouble()
    val py = (by(p) - ay(p)).toDouble()
    val qx = (bx(q) - ax(q)).toDouble()
    val qy = (by(q) - ay(q)).toDouble()
    val turn = px * qy - py * qx
    if (turn == 0.0) return
    val ox = (ax(q) - ax(p)).toDouble()
    val oy = (ay(q) - ay(p)).toDouble()
    val onP = (ox * qy - oy * qx) / turn
    val onQ = (ox * py - oy * px) / turn
    if (onP !in 0.0..1.0 || onQ !in 0.0..1.0) return
    val x = (ax(p) + px * onP).roundToInt()
    val y = (ay(p) + py * onP).roundToInt()
    cut(p, x, y)
    cut(q, x, y)
  }

  private fun cut(piece: Int, x: Int, y: Int) {
    if (x == ax(piece) && y == ay(piece) || x == bx(piece) && y == by(piece)) return
    val here = cuts.getOrPut(piece.toLong()) { mutableListOf() }
    if (x to y !in here) here += x to y
  }

  private fun ax(piece: Int) = roads[road[piece]].points[at[piece]]

  private fun ay(piece: Int) = roads[road[piece]].points[at[piece] + 1]

  private fun bx(piece: Int) = roads[road[piece]].points[at[piece] + 2]

  private fun by(piece: Int) = roads[road[piece]].points[at[piece] + 3]
}

private fun key(x: Int, y: Int) = (x.toLong() shl 32) or (y.toLong() and 0xffffffffL)

private inline fun eachSquare(ax: Int, ay: Int, bx: Int, by: Int, each: (Long) -> Unit) {
  for (x in Math.floorDiv(minOf(ax, bx) - 1, SQUARE)..Math.floorDiv(maxOf(ax, bx) + 1, SQUARE)) {
    for (y in Math.floorDiv(minOf(ay, by) - 1, SQUARE)..Math.floorDiv(maxOf(ay, by) + 1, SQUARE)) {
      each(key(x, y))
    }
  }
}

/** The side of the squares that pieces are sorted into, about 60 m. */
private const val SQUARE = 96

/** Points this close are the same place, about a metre. */
private const val CLOSE = 2

private const val LEVELS = 11

/** Up to five bridges over each other, and as many tunnels. */
private fun levelIndex(level: Int) = (level + LEVELS / 2).coerceIn(0, LEVELS - 1)
