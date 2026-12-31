package com.lopa.app.route

import kotlin.math.cos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Parts of the map with their roads. */
interface TileSource {
  /** Empty where there is nothing, and null when it cannot be had now, such as without internet. */
  suspend fun tile(x: Int, y: Int): ByteArray?
}

/** Finds ways along the roads of the map, on the phone itself. */
class Roads(private val source: TileSource) {
  private val one = Mutex()
  private var tiles = emptySet<Pair<Int, Int>>()
  private var graph: RoadGraph? = null

  /** The place on a road next to [spot], or null when there is no road or the map cannot be had. */
  suspend fun snap(spot: RoutePoint): RoutePoint? =
    look(listOf(spot)) { graph -> graph.at(spot)?.let { placeOf(it.x, it.y) } }

  /** The easiest way on foot, or null when no road goes there or the map cannot be had. */
  suspend fun way(from: RoutePoint, to: RoutePoint): List<RoutePoint>? =
    look(listOf(from, to)) { graph ->
      val start = graph.at(from) ?: return@look null
      val end = graph.at(to) ?: return@look null
      graph.way(start, end)?.map { (x, y) -> placeOf(x, y) }?.thin(THIN_M)
    }

  private fun RoadGraph.at(spot: RoutePoint) =
    closest(unitX(spot), unitY(spot), CLOSE_M / metresPerUnit(spot))

  private suspend fun <T> look(spots: List<RoutePoint>, find: (RoadGraph) -> T?): T? =
    withContext(Dispatchers.Default) {
      one.withLock {
        val needed = tilesAround(spots)
        if (needed.size > MOST_TILES) return@withLock null
        if (!tiles.containsAll(needed)) read((tiles + needed).takeIf { it.size <= MOST_TILES } ?: needed)
        graph?.let(find)
      }
    }

  private suspend fun read(wanted: Set<Pair<Int, Int>>) {
    val read = coroutineScope {
      wanted.map { (x, y) -> async { (x to y) to source.tile(x, y) } }.awaitAll()
    }
    val roads = read.flatMap { (at, tile) -> tile?.let { roadsIn(it, at.first, at.second) }.orEmpty() }
    graph = if (roads.isEmpty()) null else RoadGraph(roads)
    // What could not be had now is asked for again the next time.
    tiles = read.filter { it.second != null }.map { it.first }.toSet()
  }

  private fun tilesAround(spots: List<RoutePoint>): Set<Pair<Int, Int>> {
    val room = ROOM_M / metresPerUnit(spots.first())
    val x = spots.map(::unitX)
    val y = spots.map(::unitY)
    val across = tileOf(x.min() - room)..tileOf(x.max() + room)
    val down = tileOf(y.min() - room)..tileOf(y.max() + room)
    // Counted before they are listed, because two spots can be a world apart.
    if ((across.last - across.first + 1L) * (down.last - down.first + 1) > MOST_TILES) {
      return (0..MOST_TILES).map { it to -1 }.toSet()
    }
    return across.flatMap { tileX -> down.map { tileX to it } }.toSet()
  }

  private fun tileOf(unit: Double) = Math.floorDiv(unit.toInt(), TILE_UNITS)

  private fun metresPerUnit(spot: RoutePoint) = EQUATOR_M * cos(Math.toRadians(spot.lat)) / (1 shl TILE_ZOOM) / TILE_UNITS

  private companion object {
    const val EQUATOR_M = 40_075_016.7

    /** The way may leave the box around its ends by this much. */
    const val ROOM_M = 400.0
    const val CLOSE_M = 80.0
    const val MOST_TILES = 16
    const val THIN_M = 1.0
  }
}
