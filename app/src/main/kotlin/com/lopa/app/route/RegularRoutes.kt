package com.lopa.app.route

import androidx.collection.MutableLongSet
import com.lopa.app.data.ActivityType
import kotlin.math.abs

/** A way that is taken again and again. [tracks] has every time, oldest first. */
data class RegularRoute(val tracks: List<Track>) {
  /** The first recording of this way, which stays the same while more are added. */
  val id = tracks.first().recordingId
  val activity: ActivityType = tracks.first().activity
  val route: List<RoutePoint> = tracks.last().route
  val distanceM = tracks.sumOf { it.distanceM } / tracks.size

  /** What the runner calls it most of the time, or null when it never got a name. */
  val name: String? =
    tracks.mapNotNull { it.name }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key

  val last = tracks.last()
  val fastest = tracks.minBy { it.movingMs }

  /** The time before the last one. */
  val before: Track? = tracks.getOrNull(tracks.lastIndex - 1)
  val averageMs = tracks.sumOf { it.movingMs } / tracks.size
}

/** The ways that were taken at least three times, the most used one first. */
fun regularRoutes(tracks: List<Track>): List<RegularRoute> {
  val grid = Grid(tracks.firstOrNull()?.route?.firstOrNull()?.lat ?: return emptyList(), CLOSE_M)
  val groups = mutableListOf<Pair<Trail, MutableList<Track>>>()
  for (track in tracks.sortedBy { it.startedAtMs }) {
    if (track.route.size < 2) continue
    val trail = Trail(track, grid)
    val group = groups.firstOrNull { (first, _) -> first.isLike(trail) }
    if (group != null) group.second += track else groups += trail to mutableListOf(track)
  }
  return groups
    .filter { it.second.size >= LEAST_TIMES }
    .map { RegularRoute(it.second) }
    .sortedWith(compareByDescending<RegularRoute> { it.tracks.size }.thenByDescending { it.last.startedAtMs })
}

/** Where a track goes, ready to compare with others. */
private class Trail(private val track: Track, grid: Grid) {
  private val cells: LongArray =
    track.route.lines().flatMap { it.sampled(SAMPLE_M) }.map { grid.cell(it) }.toLongArray()
  private val near = MutableLongSet().apply { cells.forEach { grid.around(it, ::add) } }

  fun isLike(other: Trail): Boolean {
    val longer = maxOf(track.distanceM, other.track.distanceM)
    return track.activity == other.track.activity &&
      abs(track.distanceM - other.track.distanceM) <= longer * OTHER_LENGTH &&
      other.liesOn(this) &&
      liesOn(other)
  }

  private fun liesOn(other: Trail) = cells.count { it in other.near } >= cells.size * SAME_WAY
}

private const val LEAST_TIMES = 3
private const val SAMPLE_M = 20.0
private const val CLOSE_M = 25.0
private const val OTHER_LENGTH = .12
private const val SAME_WAY = .85
