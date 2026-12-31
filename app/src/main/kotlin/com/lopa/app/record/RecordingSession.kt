package com.lopa.app.record

import com.lopa.app.route.RoutePoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The recording as the screens see it. */
class RecordingSession {
  private val current = MutableStateFlow(RunState())
  val state: StateFlow<RunState> = current.asStateFlow()

  fun publish(state: RunState) {
    current.value = state
  }

  private val way = MutableStateFlow(emptyList<RoutePoint>())

  /** The route so far, for the live map. */
  val route: StateFlow<List<RoutePoint>> = way.asStateFlow()

  private val latest = MutableStateFlow<GpsPoint?>(null)

  /** Where the phone is, also while the recording is paused. */
  val position: StateFlow<GpsPoint?> = latest.asStateFlow()

  fun showRoute(route: List<RoutePoint>) {
    way.value = route
  }

  fun moveTo(point: GpsPoint, addToSegment: Int?) {
    latest.value = point
    if (addToSegment != null) way.value += RoutePoint(addToSegment, point.lat, point.lon)
  }

  private val away = MutableStateFlow(false)

  /** The runner has left the route they wanted to follow. */
  val offRoute: StateFlow<Boolean> = away.asStateFlow()

  fun leaveRoute(isOff: Boolean) {
    away.value = isOff
  }

  private val finished = MutableStateFlow<String?>(null)

  /** The recording that was just finished and still waits for its name. */
  val justFinished: StateFlow<String?> = finished.asStateFlow()

  fun finished(id: String) {
    finished.value = id
  }

  /** Call once the save screen is open, so it does not open twice. */
  fun saveScreenOpened() {
    finished.value = null
  }

  fun reset() {
    current.value = RunState()
    way.value = emptyList()
    latest.value = null
    away.value = false
  }
}
