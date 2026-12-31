package com.lopa.app.route

/** A route to follow while recording. */
data class FollowedRoute(val name: String, val route: List<RoutePoint>)

/** Watches whether someone is still on the [route] they wanted to follow. */
class Guide(private val route: List<RoutePoint>) {
  private var isOff = false
  private var wasOn = false
  private var pointsAway = 0

  /** True while the runner is off the route. The way to its start does not count. */
  fun see(point: RoutePoint): Boolean {
    val away = awayFrom(route, point)
    if (away <= BACK_M) {
      wasOn = true
      isOff = false
    }
    pointsAway = if (away > LEFT_M) pointsAway + 1 else 0
    if (wasOn && pointsAway >= SURE_AFTER) isOff = true
    return isOff
  }

  private companion object {
    const val LEFT_M = 40.0
    const val BACK_M = 25.0
    const val SURE_AFTER = 3
  }
}
