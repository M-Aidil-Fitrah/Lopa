package com.lopa.app.route

import kotlin.math.roundToInt

/** From one stop to the next. */
data class Leg(val from: RoutePoint, val to: RoutePoint)

/**
 * A route that someone draws by tapping the map. [ways] has the road of every leg that was looked
 * up, or null for a leg that no road serves.
 */
data class RoutePlan(
  val stops: List<RoutePoint> = emptyList(),
  val onRoads: Boolean = true,
  val loop: Boolean = false,
  val ways: Map<Leg, List<RoutePoint>?> = emptyMap(),
) {
  val legs: List<Leg> =
    (if (loop && stops.size > 1) stops + stops.first() else stops).zipWithNext(::Leg)

  /** The legs whose road still has to be found. They are straight for now. */
  val unknown: List<Leg> = if (onRoads) legs.filter { it !in ways } else emptyList()

  val route: List<RoutePoint> = buildList {
    legs.forEach { leg ->
      val way = ways[leg].takeIf { onRoads } ?: listOf(leg.from, leg.to)
      way.forEach { if (it != lastOrNull()) add(it) }
    }
  }

  val distanceM: Double = route.lengthM()

  /** Some of it could not follow a road. */
  val isPartlyStraight: Boolean = onRoads && legs.any { it in ways && ways[it] == null }

  fun with(leg: Leg, way: List<RoutePoint>?) = copy(ways = ways + (leg to way))

  fun undo() = copy(stops = stops.dropLast(1))

  /** Looks up the roads that were not found, such as without internet. */
  fun retry() = copy(ways = ways.filterValues { it != null })

  /** Puts a stop somewhere else, if it is still there. */
  fun move(stop: RoutePoint, to: RoutePoint) = copy(stops = stops.map { if (it == stop) to else it })
}

/** The length to repeat for a straight of [meters], in steps that are easy to say. */
fun intervalLength(meters: Double): Int = ((meters / 10).roundToInt() * 10).coerceIn(50, 5_000)
