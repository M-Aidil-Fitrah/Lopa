package com.lopa.app.route

import com.lopa.app.data.ActivityType
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Test

class RegularRoutesTest {
  private val random = Random(3)
  private var day = 0L

  @Test
  fun theSameWayThreeTimesIsARegularRoute() {
    val tracks = List(3) { track(block(1_000, 600)) }
    val regular = regularRoutes(tracks).single()
    assertEquals(3, regular.tracks.size)
    assertEquals(tracks.map { it.recordingId }, regular.tracks.map { it.recordingId })
    assertEquals(3_200.0, regular.distanceM, 60.0)
  }

  @Test
  fun twiceIsNotRegularYet() {
    assertEquals(0, regularRoutes(List(2) { track(block(1_000, 600)) }).size)
  }

  @Test
  fun theOtherWayRoundIsTheSameRoute() {
    val tracks = listOf(track(block(1_000, 600)), track(block(1_000, 600).reversed()), track(block(1_000, 600)))
    assertEquals(3, regularRoutes(tracks).single().tracks.size)
  }

  @Test
  fun crossingWaysStayApart() {
    val north = List(3) { track((0..200).map { at(0, it * 10, 0) }) }
    val east = List(3) { track((0..200).map { at(0, 1_000, it * 10 - 1_000) }) }
    assertEquals(listOf(3, 3), regularRoutes(north + east).map { it.tracks.size })
  }

  @Test
  fun aLongerRunOverTheSameStreetIsAnotherRoute() {
    val short = List(3) { track((0..200).map { at(0, it * 10, 0) }) }
    val long = List(2) { track((0..300).map { at(0, it * 10, 0) }) }
    assertEquals(3, regularRoutes(short + long).single().tracks.size)
  }

  @Test
  fun halfTheSameWayIsAnotherRoute() {
    val one = List(3) { track((0..200).map { at(0, it * 10, 0) }) }
    val other = List(3) { track((0..100).map { at(0, it * 10, 0) } + (1..100).map { at(0, 1_000, it * 10) }) }
    assertEquals(2, regularRoutes(one + other).size)
  }

  @Test
  fun runningAndWalkingAreNotCompared() {
    val runs = List(3) { track(block(1_000, 600)) }
    val walks = List(3) { track(block(1_000, 600), ActivityType.WALK) }
    assertEquals(
      listOf(ActivityType.RUN, ActivityType.WALK),
      regularRoutes(runs + walks).map { it.activity }.sorted(),
    )
  }

  @Test
  fun theNameIsTheOneGivenMostOften() {
    val names = listOf(null, "Putaran taman", "Tempo", "Putaran taman")
    val regular = regularRoutes(names.map { track(block(1_000, 600), name = it) }).single()
    assertEquals("Putaran taman", regular.name)
  }

  @Test
  fun theMostUsedRouteComesFirst() {
    val few = List(3) { track(block(1_000, 600)) }
    val many = List(5) { track((0..200).map { at(0, it * 10, -900) }) }
    assertEquals(listOf(5, 3), regularRoutes(few + many).map { it.tracks.size })
  }

  @Test
  fun timesAreComparedWithTheLastOne() {
    val times = listOf(2_784_000L, 2_604_000L, 2_640_000L, 2_563_000L)
    val regular = regularRoutes(times.map { track(block(1_000, 600), movingMs = it) }).single()
    assertEquals(2_563_000L, regular.last.movingMs)
    assertEquals(2_563_000L, regular.fastest.movingMs)
    assertEquals(2_640_000L, regular.before?.movingMs)
    assertEquals(2_647_750L, regular.averageMs)
  }

  private fun block(north: Int, east: Int) =
    (0..north step 10).map { at(0, it, 0) } +
      (10..east step 10).map { at(0, north, it) } +
      (10..north step 10).map { at(0, north - it, east) } +
      (10..east step 10).map { at(0, 0, east - it) }

  /** The same way is never exactly the same twice. */
  private fun track(
    route: List<RoutePoint>,
    activity: ActivityType = ActivityType.RUN,
    name: String? = null,
    movingMs: Long = 1_000_000,
  ): Track {
    val wobbly =
      route.map {
        RoutePoint(0, it.lat + random.nextDouble(-6.0, 6.0) / 110_574, it.lon + random.nextDouble(-6.0, 6.0) / 111_320)
      }
    val thin = wobbly.thin(5.0)
    return Track("r${day++}", activity, day * 86_400_000, route.lengthM(), movingMs, name, thin)
  }
}
